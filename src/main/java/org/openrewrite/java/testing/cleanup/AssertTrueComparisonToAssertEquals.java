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
package org.openrewrite.java.testing.cleanup;

import lombok.Getter;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.trait.Scope;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

public class AssertTrueComparisonToAssertEquals extends Recipe {
    private static final MethodMatcher ASSERT_TRUE = new MethodMatcher(
            "org.junit.jupiter.api.Assertions assertTrue(..)");

    @Getter
    final String displayName = "Replace JUnit `assertTrue(a == b)` with `assertEquals(a, b)`";

    @Getter
    final String description = "Using `assertEquals(a, b)` is simpler and more clear.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesMethod<>(ASSERT_TRUE), new JavaVisitor<ExecutionContext>() {

            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation mi = (J.MethodInvocation) super.visitMethodInvocation(method, ctx);
                if (ASSERT_TRUE.matches(mi) && isEqualBinary(mi)) {
                    J.Binary binary = (J.Binary) mi.getArguments().get(0);
                    StringBuilder sb = new StringBuilder();
                    boolean unqualified = mi.getSelect() == null && !isHidden("assertEquals");
                    Object[] args;
                    if (!unqualified) {
                        maybeRemoveImport("org.junit.jupiter.api.Assertions.assertTrue");
                        maybeAddImport("org.junit.jupiter.api.Assertions");
                        sb.append("Assertions.");
                    }
                    sb.append("assertEquals(#{any(java.lang.Object)}, #{any(java.lang.Object)}");
                    if (mi.getArguments().size() == 2) {
                        sb.append(", #{any()}");
                        args = new Object[]{binary.getLeft(), binary.getRight(), mi.getArguments().get(1)};
                    } else {
                        args = new Object[]{binary.getLeft(), binary.getRight()};
                    }
                    sb.append(")");
                    JavaTemplate t;
                    if (unqualified) {
                        maybeRemoveImport("org.junit.jupiter.api.Assertions");
                        maybeAddImport("org.junit.jupiter.api.Assertions", "assertEquals");
                        t = JavaTemplate.builder(sb.toString())
                                .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "junit-jupiter-api-5"))
                                .staticImports("org.junit.jupiter.api.Assertions.assertEquals")
                                .build();
                    } else {
                        t = JavaTemplate.builder(sb.toString())
                                .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "junit-jupiter-api-5"))
                                .imports("org.junit.jupiter.api.Assertions")
                                .build();

                    }
                    return t.apply(updateCursor(mi), mi.getCoordinates().replace(), args);
                }
                return mi;
            }

            /**
             * Whether an enclosing class declares or inherits a method of this name, which hides a statically imported one.
             */
            private boolean isHidden(String assertion) {
                return Scope.at(getCursor()).lookup(assertion, Scope.Namespace.METHOD)
                        .filter(method -> method.getKind() != Scope.Kind.IMPORTED)
                        .isPresent();
            }

            private boolean isEqualBinary(J.MethodInvocation method) {

                if (method.getArguments().isEmpty()) {
                    return false;
                }

                final Expression firstArgument = method.getArguments().get(0);
                if (!(firstArgument instanceof J.Binary)) {
                    return false;
                }

                J.Binary binary = (J.Binary) firstArgument;
                J.Binary.Type operator = binary.getOperator();

                if (operator != J.Binary.Type.Equal) {
                    return false;
                }

                // Prevent breaking identity comparison: wrapper-wrapper and reference-reference == are
                // reference equality and belong to UseAssertSame, not assertEquals. We rewrite when:
                //   - both operands are primitive (excluding String == String, which is reference identity), OR
                //   - one operand is primitive and the other a numeric wrapper (Java unboxes; == is value).
                JavaType leftType = binary.getLeft().getType();
                JavaType rightType = binary.getRight().getType();
                if (leftType instanceof JavaType.Primitive && rightType instanceof JavaType.Primitive) {
                    return !(leftType == JavaType.Primitive.String && rightType == JavaType.Primitive.String);
                }
                return widensToUnboxed(leftType, rightType) || widensToUnboxed(rightType, leftType);
            }
        });
    }

    /**
     * No overload of `assertEquals` fits a wrapper and a primitive that doesn't widen to what the wrapper holds,
     * such as an `Integer` and a `long`, so that call wouldn't compile.
     */
    private static boolean widensToUnboxed(JavaType primitive, JavaType wrapper) {
        JavaType.FullyQualified boxed = TypeUtils.asFullyQualified(wrapper);
        return boxed != null && isNumericWrapper(wrapper) && isPrimitiveValueType(primitive) &&
               TypeUtils.isAssignableTo(JavaType.Primitive.fromClassName(boxed.getFullyQualifiedName()), primitive);
    }

    private static boolean isPrimitiveValueType(JavaType type) {
        return type instanceof JavaType.Primitive &&
               type != JavaType.Primitive.Null &&
               type != JavaType.Primitive.String &&
               type != JavaType.Primitive.None;
    }

    private static boolean isNumericWrapper(JavaType type) {
        return TypeUtils.isOfClassType(type, "java.lang.Boolean") ||
               TypeUtils.isOfClassType(type, "java.lang.Byte") ||
               TypeUtils.isOfClassType(type, "java.lang.Character") ||
               TypeUtils.isOfClassType(type, "java.lang.Short") ||
               TypeUtils.isOfClassType(type, "java.lang.Integer") ||
               TypeUtils.isOfClassType(type, "java.lang.Long") ||
               TypeUtils.isOfClassType(type, "java.lang.Float") ||
               TypeUtils.isOfClassType(type, "java.lang.Double");
    }
}
