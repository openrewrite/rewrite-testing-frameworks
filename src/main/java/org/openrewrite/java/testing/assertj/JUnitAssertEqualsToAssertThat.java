/*
 * Copyright 2024 the original author or authors.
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
import org.openrewrite.*;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static java.util.Objects.requireNonNull;
import static org.openrewrite.java.testing.assertj.JUnitDelta.*;

public class JUnitAssertEqualsToAssertThat extends Recipe {

    private static final String JUNIT = "org.junit.jupiter.api.Assertions";
    private static final String ASSERTJ = "org.assertj.core.api.Assertions";
    private static final MethodMatcher ASSERT_EQUALS_MATCHER = new MethodMatcher(JUNIT + " assertEquals(..)", true);

    @Getter
    final String displayName = "JUnit `assertEquals` to AssertJ";

    @Getter
    final String description = "Convert JUnit-style `assertEquals()` to AssertJ's `assertThat().isEqualTo()`.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesMethod<>(ASSERT_EQUALS_MATCHER), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public boolean isAcceptable(SourceFile sourceFile, ExecutionContext ctx) {
                return sourceFile instanceof J.CompilationUnit;
            }

            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation mi = super.visitMethodInvocation(method, ctx);
                if (!ASSERT_EQUALS_MATCHER.matches(mi) || JavaAssertToAssertJ.hidesAssertThat(getCursor())) {
                    return mi;
                }
                if (mi.getArguments().get(0).getType() instanceof JavaType.Array ||
                    mi.getArguments().get(1).getType() instanceof JavaType.Array) {
                    // JUnit calls `equals`, which is identity for an array, where `isEqualTo` compares the elements
                    return mi;
                }

                maybeRemoveImport(JUNIT);
                maybeAddImport(ASSERTJ, "assertThat");

                List<Expression> args = mi.getArguments();
                Expression expected = args.get(0);
                Expression actual = args.get(1);
                if (isNullLiteral(actual) && !isNullLiteral(expected)) {
                    // `assertThat(null)` is an ambiguous method call; asserting on the other argument calls the same `equals`
                    expected = actual;
                    actual = args.get(0);
                }
                if (args.size() == 2) {
                    JavaTemplate.Builder template = JavaTemplate.builder("assertThat(" + comparedActual(mi, actual) + ").isEqualTo(#{any()});")
                            .staticImports(ASSERTJ + ".assertThat")
                            .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "assertj-core-3"));
                    if (needsContext(actual.getType()) || needsContext(expected.getType())) {
                        // Only the surrounding code can type a class declared in this file, such as a record nested
                        // in the test. Compiling with that context is far more expensive and is not cached, so it is
                        // kept for the arguments that need it.
                        template.contextSensitive();
                    }
                    return template.build()
                            .apply(getCursor(), mi.getCoordinates().replace(), actual, expected);
                }
                JavaType.Primitive deltaType = floatingPointDeltaType(mi);
                if (args.size() == 3 && deltaType == null) {
                    Expression message = args.get(2);
                    return JavaTemplate.builder("assertThat(" + comparedActual(mi, actual) + ").as(#{any()}).isEqualTo(#{any()});")
                            .staticImports(ASSERTJ + ".assertThat")
                            .imports("java.util.function.Supplier")
                            .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "assertj-core-3"))
                            .build()
                            .apply(getCursor(), mi.getCoordinates().replace(), actual, message, expected);
                }
                Expression delta = args.get(2);
                boolean dropDelta = isLiteralZero(delta) && isIntegralType(actual) && isIntegralType(expected);
                if (args.size() == 3) {
                    if (dropDelta) {
                        return JavaTemplate.builder("assertThat(#{any()}).isEqualTo(#{any()});")
                                .staticImports(ASSERTJ + ".assertThat")
                                .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "assertj-core-3"))
                                .build()
                                .apply(getCursor(), mi.getCoordinates().replace(), actual, expected);
                    }
                    maybeAddImport(ASSERTJ, "within");
                    return JavaTemplate.builder("assertThat(" + widenedTo(deltaType, actual) + ").isCloseTo(#{any()}, within(" + widenedTo(deltaType, delta) + "));")
                            .staticImports(ASSERTJ + ".assertThat", ASSERTJ + ".within")
                            .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "assertj-core-3"))
                            .build()
                            .apply(getCursor(), mi.getCoordinates().replace(), actual, expected, delta);
                }

                Expression message = args.get(3);
                if (dropDelta) {
                    return JavaTemplate.builder("assertThat(#{any()}).as(#{any()}).isEqualTo(#{any()});")
                            .staticImports(ASSERTJ + ".assertThat")
                            .imports("java.util.function.Supplier")
                            .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "assertj-core-3"))
                            .build()
                            .apply(getCursor(), mi.getCoordinates().replace(), actual, message, expected);
                }
                maybeAddImport(ASSERTJ, "within");
                return JavaTemplate.builder("assertThat(" + widenedTo(deltaType, actual) + ").as(#{any()}).isCloseTo(#{any()}, within(" + widenedTo(deltaType, delta) + "));")
                        .staticImports(ASSERTJ + ".assertThat", ASSERTJ + ".within")
                        .imports("java.util.function.Supplier")
                        .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "assertj-core-3"))
                        .build()
                        .apply(getCursor(), mi.getCoordinates().replace(), actual, message, expected, delta);
            }

            private String comparedActual(J.MethodInvocation mi, Expression actual) {
                // AssertJ has an `isEqualTo(long)` for an `int`, which a `Long` doesn't select
                List<JavaType> parameterTypes = requireNonNull(mi.getMethodType()).getParameterTypes();
                return TypeUtils.asPrimitive(actual.getType()) == JavaType.Primitive.Int &&
                       TypeUtils.asPrimitive(parameterTypes.get(0)) == JavaType.Primitive.Long &&
                       TypeUtils.asPrimitive(parameterTypes.get(1)) == JavaType.Primitive.Long ?
                        "#{any()}" : widenedActual(mi, actual);
            }

            private boolean isNullLiteral(Expression expression) {
                return J.Literal.isLiteralValue(expression.unwrap(), null);
            }

            /**
             * Whether typing this argument in the template needs the surrounding code: the template's own parser has
             * only the JDK and AssertJ on its classpath, and the surrounding code adds only what this file declares.
             */
            private boolean needsContext(@Nullable JavaType type) {
                if (type instanceof JavaType.Array) {
                    return needsContext(((JavaType.Array) type).getElemType());
                }
                if (type instanceof JavaType.Parameterized) {
                    JavaType.Parameterized parameterized = (JavaType.Parameterized) type;
                    if (needsContext(parameterized.getType())) {
                        return true;
                    }
                    for (JavaType typeParameter : parameterized.getTypeParameters()) {
                        if (needsContext(typeParameter)) {
                            return true;
                        }
                    }
                    return false;
                }
                if (type instanceof JavaType.Class) {
                    return declaredInThisFile().contains(((JavaType.Class) type).getFullyQualifiedName());
                }
                // A type variable is declared by the enclosing method or class
                return type instanceof JavaType.GenericTypeVariable;
            }

            private Set<String> declaredInThisFile() {
                Cursor cuCursor = getCursor().dropParentUntil(J.CompilationUnit.class::isInstance);
                J.CompilationUnit cu = cuCursor.getValue();
                return cuCursor.computeMessageIfAbsent("DECLARED_TYPES", k -> new JavaIsoVisitor<Set<String>>() {
                        @Override
                        public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, Set<String> fqns) {
                            if (classDecl.getType() != null) {
                                fqns.add(classDecl.getType().getFullyQualifiedName());
                            }
                            return super.visitClassDeclaration(classDecl, fqns);
                        }
                    }.reduce(cu, new HashSet<>()));
            }
        });
    }
}
