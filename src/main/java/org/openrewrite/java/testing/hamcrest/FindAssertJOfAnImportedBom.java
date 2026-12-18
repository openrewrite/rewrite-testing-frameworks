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

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.*;
import org.openrewrite.marker.SearchResult;
import org.openrewrite.maven.MavenExecutionContextView;
import org.openrewrite.maven.tree.Dependency;
import org.openrewrite.maven.tree.ResolvedManagedDependency;
import org.openrewrite.maven.tree.ResolvedPom;

import java.util.Optional;

/**
 * Finds the Maven poms whose AssertJ an imported BOM manages, such as {@code spring-boot-dependencies}, which
 * {@code UpgradeDependencyVersion} with {@code overrideManagedVersion} upgrades to the version of the BOM that manages
 * the newer AssertJ, a change of far more than AssertJ. Or, with {@code imported} false, every other source file.
 */
@Value
@EqualsAndHashCode(callSuper = false)
public class FindAssertJOfAnImportedBom extends Recipe {

    @Option(displayName = "Imported",
            description = "Whether to find the poms whose AssertJ an imported BOM manages, or every other source file.",
            required = false)
    @Nullable
    Boolean imported;

    @Getter
    final String displayName = "Find the Maven poms whose AssertJ an imported BOM manages";

    @Getter
    final String description = "Finds the Maven poms that depend on `org.assertj:assertj-core`, directly without a " +
            "version of their own or through another dependency, whose version a BOM they import manages. With " +
            "`imported` false, finds every other source file.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        boolean findImported = !Boolean.FALSE.equals(imported);
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (!(tree instanceof SourceFile)) {
                    return tree;
                }
                SourceFile sourceFile = (SourceFile) tree;
                boolean managedByImportedBom = MavenExecutionContextView.view(ctx).getResolutionResult(sourceFile)
                        .map(mrr -> managedByImportedBom(mrr.getPom()))
                        .orElse(false);
                return managedByImportedBom == findImported ? SearchResult.found(sourceFile) : sourceFile;
            }
        };
    }

    private static boolean managedByImportedBom(ResolvedPom pom) {
        Optional<Dependency> requested = pom.getRequestedDependencies().stream()
                .filter(d -> "org.assertj".equals(d.getGroupId()) && "assertj-core".equals(d.getArtifactId()))
                .findFirst();
        if (requested.isPresent() && requested.get().getVersion() != null) {
            // a version of its own takes precedence over any that is managed
            return false;
        }
        ResolvedManagedDependency managed = pom.getManagedDependency("org.assertj", "assertj-core", null, null);
        return managed != null && managed.getBomGav() != null;
    }
}
