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
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.openrewrite.java.testing.hamcrest.CastAmbiguousActualValue.returnsItsOwnTypeVariable;

public class JavaAssertToAssertJ extends ScanningRecipe<AddDependency.Accumulator> {
    private static final String ASSERTIONS = "org.assertj.core.api.Assertions";
    private static final String WITH_ASSERTIONS = "org.assertj.core.api.WithAssertions";
    private static final List<String> BOXED_TYPES = Arrays.asList(
            "java.lang.Boolean", "java.lang.Byte", "java.lang.Character", "java.lang.Short",
            "java.lang.Integer", "java.lang.Long", "java.lang.Float", "java.lang.Double");

    @Getter
    final String displayName = "Java `assert` statement to AssertJ";

    @Getter
    final String description = "Convert Java `assert` statements in test sources to AssertJ's `assertThat(..).isTrue()`, and add AssertJ where it is missing. " +
            "Unlike `assert`, which only runs when the JVM is started with `-ea`, the AssertJ assertion always runs. " +
            "Main sources are left unchanged, as `assert` there documents invariants rather than test expectations. " +
            "As `assert` only evaluates its detail message when the condition is false, a message that calls a method or converts an object to text is passed as a lambda, so it too is only evaluated on failure. " +
            "Statements whose message cannot be put in a lambda, because it throws a checked exception or reads a local variable that is reassigned, are left unchanged.";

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
            // `as(String, Object...)` takes a String; any other detail is converted the way `assert` would.
            // A detail that could fail, have side effects or take time goes in a `Supplier`, so it is only evaluated on failure
            String as = "";
            if (detail != null) {
                String text = TypeUtils.isString(detail.getType()) ? "#{any(String)}" : "String.valueOf(#{any()})";
                as = isSafeToEvaluateEagerly(detail) ? ".as(" + text + ")" : ".as(() -> " + text + ")";
            }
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
        // `String.valueOf(null)` and `String.valueOf(char[])` pick the overload that throws on null,
        // and so does the result of `<T> T read()`, as it fits `char[]` too
        return detail.getType() != JavaType.Primitive.Null &&
                !(detail.getType() instanceof JavaType.Array) &&
                !(detail.unwrap() instanceof J.MethodInvocation && returnsItsOwnTypeVariable((J.MethodInvocation) detail.unwrap())) &&
                (isSafeToEvaluateEagerly(detail) || isSafeToEvaluateLazily(detail, cursor));
    }

    /**
     * A method that a class declares or inherits hides a static import of the same name,
     * and so does one that an anonymous class declares or inherits.
     */
    private static boolean hidesAssertThat(Cursor cursor) {
        return cursor.getPathAsStream().anyMatch(t -> {
            if (t instanceof J.ClassDeclaration) {
                return hasAssertThat(((J.ClassDeclaration) t).getType(), new HashSet<>());
            }
            if (t instanceof J.NewClass && ((J.NewClass) t).getBody() != null) {
                J.NewClass newClass = (J.NewClass) t;
                //noinspection DataFlowIssue
                return newClass.getBody().getStatements().stream().anyMatch(s ->
                        s instanceof J.MethodDeclaration && "assertThat".equals(((J.MethodDeclaration) s).getSimpleName())) ||
                        newClass.getClazz() != null &&
                        hasAssertThat(TypeUtils.asFullyQualified(newClass.getClazz().getType()), new HashSet<>());
            }
            return false;
        });
    }

    private static boolean hasAssertThat(JavaType.@Nullable FullyQualified type, Set<String> visited) {
        if (type == null || !visited.add(type.getFullyQualifiedName())) {
            return false;
        }
        // These take a boolean just like the static import, unlike that of `SoftAssertions`, which doesn't fail right away
        if (!ASSERTIONS.equals(type.getFullyQualifiedName()) &&
                !WITH_ASSERTIONS.equals(type.getFullyQualifiedName()) &&
                type.getMethods().stream().anyMatch(m -> "assertThat".equals(m.getName()))) {
            return true;
        }
        if (hasAssertThat(type.getSupertype(), visited)) {
            return true;
        }
        for (JavaType.FullyQualified i : type.getInterfaces()) {
            if (hasAssertThat(i, visited)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether the detail can be moved into a {@code Supplier<String>} lambda: it may throw no checked exception,
     * and every local variable it reads must be effectively final.
     */
    private static boolean isSafeToEvaluateLazily(Expression detail, Cursor cursor) {
        Set<JavaType.Variable> locals = new HashSet<>();
        AtomicBoolean unsafe = new AtomicBoolean();
        new JavaIsoVisitor<Integer>() {
            @Override
            public J.Identifier visitIdentifier(J.Identifier identifier, Integer p) {
                Object parent = getCursor().getParentTreeCursor().getValue();
                boolean isMemberName = parent instanceof J.MethodInvocation && ((J.MethodInvocation) parent).getName() == identifier ||
                        parent instanceof J.FieldAccess && ((J.FieldAccess) parent).getName() == identifier;
                JavaType.Variable variable = identifier.getFieldType();
                if (variable != null) {
                    if (variable.getOwner() instanceof JavaType.Method) {
                        locals.add(variable);
                    }
                } else if (!isMemberName && !(identifier.getType() instanceof JavaType.FullyQualified)) {
                    // Without type attribution there is no telling whether this is a local variable
                    unsafe.set(true);
                }
                return identifier;
            }

            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, Integer p) {
                if (throwsCheckedException(method.getMethodType())) {
                    unsafe.set(true);
                }
                return super.visitMethodInvocation(method, p);
            }

            @Override
            public J.NewClass visitNewClass(J.NewClass newClass, Integer p) {
                if (newClass.getBody() != null || throwsCheckedException(newClass.getMethodType())) {
                    unsafe.set(true);
                }
                return super.visitNewClass(newClass, p);
            }

            @Override
            public J.MemberReference visitMemberReference(J.MemberReference memberRef, Integer p) {
                unsafe.set(true);
                return memberRef;
            }
        }.visit(detail, 0, cursor);
        if (unsafe.get()) {
            return false;
        }
        if (locals.isEmpty()) {
            return true;
        }

        // A local of an enclosing method that the assertion's own scope captures is already effectively final
        J scope = cursor.firstEnclosing(J.MethodDeclaration.class);
        if (scope == null) {
            scope = cursor.firstEnclosing(J.ClassDeclaration.class);
        }
        if (scope == null) {
            return false;
        }
        return !new JavaIsoVisitor<AtomicBoolean>() {
            private void check(Expression target, AtomicBoolean reassigned) {
                Expression t = target.unwrap();
                if (t instanceof J.Identifier && locals.contains(((J.Identifier) t).getFieldType())) {
                    reassigned.set(true);
                }
            }

            @Override
            public J.Assignment visitAssignment(J.Assignment assignment, AtomicBoolean reassigned) {
                check(assignment.getVariable(), reassigned);
                return super.visitAssignment(assignment, reassigned);
            }

            @Override
            public J.AssignmentOperation visitAssignmentOperation(J.AssignmentOperation assignOp, AtomicBoolean reassigned) {
                check(assignOp.getVariable(), reassigned);
                return super.visitAssignmentOperation(assignOp, reassigned);
            }

            @Override
            public J.Unary visitUnary(J.Unary unary, AtomicBoolean reassigned) {
                if (unary.getOperator().isModifying()) {
                    check(unary.getExpression(), reassigned);
                }
                return super.visitUnary(unary, reassigned);
            }
        }.reduce(scope, new AtomicBoolean()).get();
    }

    private static boolean throwsCheckedException(JavaType.@Nullable Method method) {
        if (method == null) {
            return true;
        }
        for (JavaType thrown : method.getThrownExceptions()) {
            if (!TypeUtils.isAssignableTo("java.lang.RuntimeException", thrown) &&
                    !TypeUtils.isAssignableTo("java.lang.Error", thrown)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isSafeToEvaluateEagerly(Expression expression) {
        Expression e = expression.unwrap();
        if (e instanceof J.Binary) {
            J.Binary binary = (J.Binary) e;
            // Adding boxed numbers unboxes them, which fails on null
            return binary.getOperator() == J.Binary.Type.Addition &&
                    (TypeUtils.isString(binary.getType()) ||
                            binary.getLeft().getType() instanceof JavaType.Primitive &&
                                    binary.getRight().getType() instanceof JavaType.Primitive) &&
                    isSafeToEvaluateEagerly(binary.getLeft()) &&
                    isSafeToEvaluateEagerly(binary.getRight());
        }
        if (e instanceof J.Literal) {
            return true;
        }
        // Turning any other object into text calls its `toString()`, which could fail or take time
        return e instanceof J.Identifier && isPrimitiveStringOrBoxed(e.getType());
    }

    private static boolean isPrimitiveStringOrBoxed(@Nullable JavaType type) {
        return type instanceof JavaType.Primitive ||
                type instanceof JavaType.FullyQualified &&
                        (TypeUtils.isString(type) || BOXED_TYPES.contains(((JavaType.FullyQualified) type).getFullyQualifiedName()));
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
