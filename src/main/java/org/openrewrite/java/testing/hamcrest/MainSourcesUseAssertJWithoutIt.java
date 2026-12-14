/*
 * Copyright 2026 the original author or authors.
 * <p>
 * Licensed under the Moderne Source Available License (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * <p>
 * https://docs.moderne.io/licensing/moderne-source-available-license
 * <p>
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.openrewrite.java.testing.hamcrest;

import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.ScanningRecipe;
import org.openrewrite.SourceFile;
import org.openrewrite.Tree;
import org.openrewrite.TreeVisitor;
import org.openrewrite.gradle.marker.GradleDependencyConfiguration;
import org.openrewrite.gradle.marker.GradleProject;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.marker.JavaProject;
import org.openrewrite.java.marker.JavaSourceSet;
import org.openrewrite.java.tree.JavaSourceFile;
import org.openrewrite.marker.SearchResult;
import org.openrewrite.maven.MavenExecutionContextView;
import org.openrewrite.maven.tree.MavenResolutionResult;
import org.openrewrite.maven.tree.Scope;

import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/**
 * The migration of Hamcrest writes AssertJ wherever Hamcrest was used, which includes the main sources of a module
 * that provides test utilities. A module that has AssertJ only for its tests then no longer compiles. This finds the
 * build files of such modules, for the scope of their AssertJ to be widened.
 */
public class MainSourcesUseAssertJWithoutIt extends ScanningRecipe<Set<JavaProject>> {

    private static final String GROUP_ID = "org.assertj";
    private static final String ARTIFACT_ID = "assertj-core";

    @Getter
    final String displayName = "Find the build files of modules whose main sources use AssertJ without depending on it";

    @Getter
    final String description = "Find the Maven and Gradle build files of the modules whose main sources use AssertJ, " +
            "while AssertJ is not on the classpath that the main sources compile with.";

    @Override
    public Set<JavaProject> getInitialValue(ExecutionContext ctx) {
        return new HashSet<>();
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getScanner(Set<JavaProject> projects) {
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (tree instanceof JavaSourceFile) {
                    SourceFile sourceFile = (SourceFile) tree;
                    Optional<JavaProject> project = sourceFile.getMarkers().findFirst(JavaProject.class);
                    if (project.isPresent() && !projects.contains(project.get()) &&
                        sourceFile.getMarkers().findFirst(JavaSourceSet.class)
                                .filter(sourceSet -> "main".equals(sourceSet.getName())).isPresent() &&
                        new UsesType<>("org.assertj..*", true).visit(tree, ctx) != tree) {
                        projects.add(project.get());
                    }
                }
                return tree;
            }
        };
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(Set<JavaProject> projects) {
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (!(tree instanceof SourceFile) || tree instanceof JavaSourceFile && !isGradleBuildScript(tree)) {
                    return tree;
                }
                SourceFile sourceFile = (SourceFile) tree;
                Optional<JavaProject> project = sourceFile.getMarkers().findFirst(JavaProject.class);
                if (!project.isPresent() || !projects.contains(project.get())) {
                    return tree;
                }
                Optional<MavenResolutionResult> maven = MavenExecutionContextView.view(ctx).getResolutionResult(sourceFile);
                if (maven.isPresent()) {
                    return maven.get().findDependencies(GROUP_ID, ARTIFACT_ID, Scope.Compile).isEmpty() ?
                            SearchResult.found(sourceFile) : tree;
                }
                Optional<GradleProject> gradle = sourceFile.getMarkers().findFirst(GradleProject.class);
                if (gradle.isPresent()) {
                    GradleDependencyConfiguration compileClasspath = gradle.get().getConfiguration("compileClasspath");
                    return compileClasspath != null &&
                           compileClasspath.findResolvedDependency(GROUP_ID, ARTIFACT_ID) == null ?
                            SearchResult.found(sourceFile) : tree;
                }
                return tree;
            }
        };
    }

    private static boolean isGradleBuildScript(Tree tree) {
        return ((SourceFile) tree).getMarkers().findFirst(GradleProject.class).isPresent();
    }
}
