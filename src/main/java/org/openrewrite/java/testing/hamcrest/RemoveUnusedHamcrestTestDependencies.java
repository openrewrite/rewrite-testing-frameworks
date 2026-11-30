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
import org.openrewrite.groovy.tree.G;
import org.openrewrite.java.dependencies.RemoveDependency;
import org.openrewrite.kotlin.tree.K;
import org.openrewrite.maven.tree.Dependency;
import org.openrewrite.maven.tree.MavenResolutionResult;
import org.openrewrite.xml.tree.Xml;

public class RemoveUnusedHamcrestTestDependencies extends ScanningRecipe<RemoveDependency.Accumulator> {

    private static final String GROUP_ID = "org.hamcrest";
    private static final String UNLESS_USING = "org.hamcrest..*";
    private static final RemoveDependency ANY_HAMCREST = new RemoveDependency(GROUP_ID, "*", UNLESS_USING, null, null);

    @Getter
    final String displayName = "Remove unused Hamcrest test dependencies";

    @Getter
    final String description = "Remove the Hamcrest dependencies of modules that don't use Hamcrest, from Maven's " +
            "`test` scope and from the Gradle configurations of test source sets. Other dependencies on Hamcrest stay, " +
            "such as Gradle's `api` and `compileOnly` or Maven's `compile` scope, as the module may export them to its " +
            "consumers or use them in sources that aren't Java.";

    @Override
    public RemoveDependency.Accumulator getInitialValue(ExecutionContext ctx) {
        return ANY_HAMCREST.getInitialValue(ctx);
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getScanner(RemoveDependency.Accumulator acc) {
        return ANY_HAMCREST.getScanner(acc);
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(RemoveDependency.Accumulator acc) {
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (tree instanceof Xml.Document) {
                    MavenResolutionResult maven = ((SourceFile) tree).getMarkers().findFirst(MavenResolutionResult.class).orElse(null);
                    if (maven == null) {
                        return tree;
                    }
                    Tree t = tree;
                    for (Dependency dependency : maven.getPom().getRequested().getDependencies()) {
                        if (GROUP_ID.equals(dependency.getGroupId()) && "test".equals(dependency.getScope())) {
                            t = new RemoveDependency(GROUP_ID, dependency.getArtifactId(), UNLESS_USING, null, "test")
                                    .getVisitor(acc).visit(t, ctx);
                        }
                    }
                    return t;
                }
                if (!(tree instanceof G.CompilationUnit) && !(tree instanceof K.CompilationUnit)) {
                    return tree;
                }
                GradleProject gradleProject = ((SourceFile) tree).getMarkers().findFirst(GradleProject.class).orElse(null);
                if (gradleProject == null) {
                    return tree;
                }
                Tree t = tree;
                for (GradleDependencyConfiguration configuration : gradleProject.getConfigurations()) {
                    if (isTestConfiguration(configuration.getName()) && declaresHamcrest(configuration)) {
                        t = new RemoveDependency(GROUP_ID, "*", UNLESS_USING, configuration.getName(), null)
                                .getVisitor(acc).visit(t, ctx);
                    }
                }
                return t;
            }
        };
    }

    private static boolean isTestConfiguration(String name) {
        return (name.startsWith("test") || name.contains("Test")) && !name.endsWith("Api");
    }

    private static boolean declaresHamcrest(GradleDependencyConfiguration configuration) {
        for (Dependency dependency : configuration.getRequested()) {
            if (GROUP_ID.equals(dependency.getGroupId())) {
                return true;
            }
        }
        return false;
    }
}
