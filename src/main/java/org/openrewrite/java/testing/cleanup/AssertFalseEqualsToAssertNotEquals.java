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
import org.jspecify.annotations.Nullable;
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

public class AssertFalseEqualsToAssertNotEquals extends Recipe {
    private static final MethodMatcher ASSERT_FALSE = new MethodMatcher(
            "org.junit.jupiter.api.Assertions assertFalse(..)");
    private static final MethodMatcher EQUALS = new MethodMatcher("java.lang.Object equals(java.lang.Object)", true);

    @Getter
    final String displayName = "Replace JUnit `assertFalse(a.equals(b))` to `assertNotEquals(a,b)`";

    @Getter
    final String description = "Using `assertNotEquals(a,b)` is simpler and more clear.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesMethod<>(ASSERT_FALSE), new JavaVisitor<ExecutionContext>() {
            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation mi = (J.MethodInvocation) super.visitMethodInvocation(method, ctx);
                if (ASSERT_FALSE.matches(method) && isEquals(method.getArguments().get(0))) {
                    StringBuilder sb = new StringBuilder();
                    boolean unqualified = mi.getSelect() == null && !isHidden("assertNotEquals");
                    Object[] args;
                    if (unqualified) {
                        maybeRemoveImport("org.junit.jupiter.api.Assertions");
                        maybeAddImport("org.junit.jupiter.api.Assertions", "assertNotEquals");
                    } else {
                        maybeRemoveImport("org.junit.jupiter.api.Assertions.assertFalse");
                        maybeAddImport("org.junit.jupiter.api.Assertions");
                        sb.append("Assertions.");
                    }
                    sb.append("assertNotEquals(#{any(java.lang.Object)}, #{any(java.lang.Object)}");
                    if (mi.getArguments().size() == 2) {
                        sb.append(", #{any()}");
                    }
                    sb.append(")");

                    J.MethodInvocation s = (J.MethodInvocation) method.getArguments().get(0);
                    args = method.getArguments().size() == 2 ? new Object[]{s.getSelect(), s.getArguments().get(0), mi.getArguments().get(1)} : new Object[]{s.getSelect(), s.getArguments().get(0)};
                    JavaTemplate t;
                    if (unqualified) {
                        t = JavaTemplate.builder(sb.toString())
                                .staticImports("org.junit.jupiter.api.Assertions.assertNotEquals")
                                .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "junit-jupiter-api-5"))
                                .build();
                    } else {
                        t = JavaTemplate.builder(sb.toString())
                                .imports("org.junit.jupiter.api.Assertions")
                                .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "junit-jupiter-api-5"))
                                .build();
                    }
                    return  t.apply(updateCursor(mi), mi.getCoordinates().replace(), args);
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

            private boolean isEquals(Expression expr) {
                if (!(expr instanceof J.MethodInvocation)) {
                    return false;
                }

                J.MethodInvocation methodInvocation = (J.MethodInvocation) expr;

                return EQUALS.matches(methodInvocation) &&
                        isValue(methodInvocation.getSelect()) &&
                        !isNullLiteral(methodInvocation.getArguments().get(0)) &&
                        !isOtherPrimitive(methodInvocation.getSelect(), methodInvocation.getArguments().get(0));
            }

            private boolean isValue(@Nullable Expression select) {
                return select != null && !(select instanceof J.Identifier && "super".equals(((J.Identifier) select).getSimpleName()));
            }

            /**
             * A `Long` never equals the `Integer` that an `int` is boxed to, but `assertNotEquals(Long, int)` compares them as `long`.
             */
            private boolean isOtherPrimitive(Expression wrapper, Expression argument) {
                JavaType.FullyQualified boxed = TypeUtils.asFullyQualified(wrapper.getType());
                JavaType.Primitive unboxed = boxed == null ? null : JavaType.Primitive.fromClassName(boxed.getFullyQualifiedName());
                return unboxed != null && unboxed != JavaType.Primitive.String &&
                        argument.getType() instanceof JavaType.Primitive && argument.getType() != unboxed;
            }

            private boolean isNullLiteral(Expression expr) {
                Expression unwrapped = expr.unwrap();
                while (unwrapped instanceof J.TypeCast) {
                    unwrapped = ((J.TypeCast) unwrapped).getExpression().unwrap();
                }
                return J.Literal.isLiteralValue(unwrapped, null);
            }
        });
    }
}
