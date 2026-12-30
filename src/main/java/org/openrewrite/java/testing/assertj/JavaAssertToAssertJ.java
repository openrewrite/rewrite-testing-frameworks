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
import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.ScanningRecipe;
import org.openrewrite.Tree;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.dependencies.AddDependency;
import org.openrewrite.java.marker.JavaSourceSet;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaSourceFile;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.openrewrite.java.testing.hamcrest.CastAmbiguousActualValue.returnsItsOwnTypeVariable;

public class JavaAssertToAssertJ extends ScanningRecipe<AddDependency.Accumulator> {
    private static final String ASSERTIONS = "org.assertj.core.api.Assertions";

    @Getter
    final String displayName = "Java `assert` statement to AssertJ";

    @Getter
    final String description = "Convert Java `assert` statements in test sources to AssertJ's `assertThat(..).isTrue()`, and add AssertJ where it is missing. " +
            "Unlike `assert`, which only runs when the JVM is started with `-ea`, the AssertJ assertion always runs. " +
            "Main sources are left unchanged, as `assert` there documents invariants rather than test expectations. " +
            "So are statements with a detail message that calls a method or could otherwise fail, as `assert` only evaluates the message when the condition is false.";

    @Override
    public AddDependency.Accumulator getInitialValue(ExecutionContext ctx) {
        return addAssertJ(ASSERTIONS).getInitialValue(ctx);
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getScanner(AddDependency.Accumulator acc) {
        TreeVisitor<?, ExecutionContext> buildFiles = addAssertJ(ASSERTIONS).getScanner(acc);
        // Scanning precedes the edits, so no source uses AssertJ yet; without `onlyIfUsing` every source counts as a use
        TreeVisitor<?, ExecutionContext> convertedSources = addAssertJ(null).getScanner(acc);
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                // Not `JavaSourceFile`, as that includes the Gradle build scripts that `AddDependency` has to see
                if (tree instanceof J.CompilationUnit) {
                    if (isTestSource((JavaSourceFile) tree) && hasConvertibleAssert(tree)) {
                        convertedSources.visit(tree, ctx);
                    }
                } else {
                    buildFiles.visit(tree, ctx);
                }
                return tree;
            }
        };
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(AddDependency.Accumulator acc) {
        TreeVisitor<?, ExecutionContext> addAssertJ = addAssertJ(ASSERTIONS).getVisitor(acc);
        TreeVisitor<?, ExecutionContext> assertToAssertThat = new AssertToAssertThatVisitor();
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                // Only Java, as Groovy's `assert` takes any value and Kotlin's is a function call
                if (tree instanceof J.CompilationUnit) {
                    return isTestSource((JavaSourceFile) tree) ? assertToAssertThat.visit(tree, ctx) : tree;
                }
                return addAssertJ.visit(tree, ctx);
            }
        };
    }

    private static class AssertToAssertThatVisitor extends JavaVisitor<ExecutionContext> {
        @Override
        public J visitAssert(J.Assert _assert, ExecutionContext ctx) {
            J.Assert an = (J.Assert) super.visitAssert(_assert, ctx);
            if (!isConvertible(an, getCursor())) {
                return an;
            }

            maybeAddImport(ASSERTIONS, "assertThat");
            Expression condition = an.getCondition().unwrap();
            Expression detail = an.getDetail() == null ? null : an.getDetail().getElement();
            // `as(String, Object...)` takes a String; any other detail is converted the way `assert` would
            String as = detail == null ? "" :
                    TypeUtils.isString(detail.getType()) ? ".as(#{any(String)})" : ".as(String.valueOf(#{any()}))";
            Object[] parameters = detail == null ? new Object[]{condition} : new Object[]{condition, detail};
            return JavaTemplate.builder("assertThat(#{any(boolean)})" + as + ".isTrue();")
                    .staticImports(ASSERTIONS + ".assertThat")
                    .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "assertj-core-3"))
                    .build()
                    .apply(getCursor(), an.getCoordinates().replace(), parameters);
        }
    }

    private static AddDependency addAssertJ(@Nullable String onlyIfUsing) {
        return new AddDependency("org.assertj", "assertj-core", "3.x", null,
                onlyIfUsing, null, null, null, null, null, null, null, null, true);
    }

    private static boolean hasConvertibleAssert(Tree tree) {
        return new JavaIsoVisitor<AtomicBoolean>() {
            @Override
            public @Nullable J visit(@Nullable Tree t, AtomicBoolean found) {
                return found.get() ? (J) t : super.visit(t, found);
            }

            @Override
            public J.Assert visitAssert(J.Assert _assert, AtomicBoolean found) {
                if (isConvertible(_assert, getCursor())) {
                    found.set(true);
                }
                return super.visitAssert(_assert, found);
            }
        }.reduce(tree, new AtomicBoolean()).get();
    }

    private static boolean isConvertible(J.Assert _assert, Cursor cursor) {
        Expression condition = _assert.getCondition().unwrap();
        // The result of `<T> T read()` fits several overloads of `assertThat`, which does not compile
        if (condition instanceof J.MethodInvocation && returnsItsOwnTypeVariable((J.MethodInvocation) condition) ||
                hidesAssertThat(cursor)) {
            return false;
        }
        if (_assert.getDetail() == null) {
            return true;
        }
        Expression detail = _assert.getDetail().getElement();
        // `String.valueOf(null)` and `String.valueOf(char[])` pick the overload that throws on null
        return detail.getType() != JavaType.Primitive.Null &&
                !(detail.getType() instanceof JavaType.Array) &&
                isSafeToEvaluateEagerly(detail);
    }

    /**
     * A method that a class declares or inherits hides a static import of the same name.
     */
    private static boolean hidesAssertThat(Cursor cursor) {
        return cursor.getPathAsStream(J.ClassDeclaration.class::isInstance)
                .map(c -> ((J.ClassDeclaration) c).getType())
                .anyMatch(JavaAssertToAssertJ::hasAssertThat);
    }

    private static boolean hasAssertThat(JavaType.@Nullable FullyQualified type) {
        for (JavaType.FullyQualified t = type; t != null; t = t.getSupertype()) {
            if (t.getMethods().stream().anyMatch(m -> "assertThat".equals(m.getName()))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isSafeToEvaluateEagerly(Expression expression) {
        Expression e = expression.unwrap();
        if (e instanceof J.Binary) {
            J.Binary binary = (J.Binary) e;
            return binary.getOperator() == J.Binary.Type.Addition &&
                    isSafeToEvaluateEagerly(binary.getLeft()) &&
                    isSafeToEvaluateEagerly(binary.getRight());
        }
        return e instanceof J.Literal || e instanceof J.Identifier;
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
