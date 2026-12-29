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
package org.openrewrite.java.testing.assertj;

import lombok.Getter;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.marker.JavaSourceSet;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaSourceFile;
import org.openrewrite.java.tree.TypeUtils;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;

public class JavaAssertToAssertJ extends Recipe {

    @Getter
    final String displayName = "Java `assert` statement to AssertJ";

    @Getter
    final String description = "Convert Java `assert` statements in test sources to AssertJ's `assertThat(..).isTrue()`. " +
            "Unlike `assert`, which only runs when the JVM is started with `-ea`, the AssertJ assertion always runs. " +
            "Main sources are left unchanged, as `assert` there documents invariants rather than test expectations.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new JavaVisitor<ExecutionContext>() {
            @Override
            public J visitCompilationUnit(J.CompilationUnit cu, ExecutionContext ctx) {
                return isTestSource(cu) ? super.visitCompilationUnit(cu, ctx) : cu;
            }

            @Override
            public J visitAssert(J.Assert _assert, ExecutionContext ctx) {
                J.Assert an = (J.Assert) super.visitAssert(_assert, ctx);
                Expression condition = an.getCondition();
                while (condition instanceof J.Parentheses) {
                    condition = (Expression) ((J.Parentheses<?>) condition).getTree();
                }

                maybeAddImport("org.assertj.core.api.Assertions", "assertThat");
                JavaParser.Builder<?, ?> parser = JavaParser.fromJavaVersion().classpathFromResources(ctx, "assertj-core-3");

                if (an.getDetail() == null) {
                    return JavaTemplate.builder("assertThat(#{any(boolean)}).isTrue();")
                            .staticImports("org.assertj.core.api.Assertions.assertThat")
                            .javaParser(parser)
                            .build()
                            .apply(getCursor(), an.getCoordinates().replace(), condition);
                }

                Expression detail = an.getDetail().getElement();
                // `as(String, Object...)` takes a String; any other detail is converted the way `assert` would
                String description = TypeUtils.isString(detail.getType()) ?
                        "#{any(String)}" : "String.valueOf(#{any()})";
                return JavaTemplate.builder("assertThat(#{any(boolean)}).as(" + description + ").isTrue();")
                        .staticImports("org.assertj.core.api.Assertions.assertThat")
                        .javaParser(parser)
                        .build()
                        .apply(getCursor(), an.getCoordinates().replace(), condition, detail);
            }
        };
    }

    private static boolean isTestSource(JavaSourceFile sourceFile) {
        Optional<JavaSourceSet> sourceSet = sourceFile.getMarkers().findFirst(JavaSourceSet.class);
        if (sourceSet.isPresent()) {
            return sourceSet.get().getName().toLowerCase(Locale.ROOT).contains("test");
        }
        // Without a source set marker, fall back to the conventional Maven and Gradle layout
        Path path = sourceFile.getSourcePath();
        for (int i = 0; i < path.getNameCount() - 1; i++) {
            if ("src".equals(path.getName(i).toString()) &&
                    path.getName(i + 1).toString().toLowerCase(Locale.ROOT).contains("test")) {
                return true;
            }
        }
        return false;
    }
}
