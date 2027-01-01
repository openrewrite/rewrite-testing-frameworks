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
import org.openrewrite.java.tree.J;

public class AssertFalseNegationToAssertTrue extends Recipe {
    private static final MethodMatcher ASSERT_FALSE = new MethodMatcher(
            "org.junit.jupiter.api.Assertions assertFalse(..)");

    @Getter
    final String displayName = "Replace JUnit `assertFalse(!<boolean>)` to `assertTrue(<boolean>)`";

    @Getter
    final String description = "Using `assertTrue` is simpler and more clear.";


    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesMethod<>(ASSERT_FALSE), new JavaVisitor<ExecutionContext>() {

            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation mi = (J.MethodInvocation) super.visitMethodInvocation(method, ctx);
                if (ASSERT_FALSE.matches(method) && isUnaryOperatorNot(method)) {
                    StringBuilder sb = new StringBuilder();
                    boolean unqualified = mi.getSelect() == null && !isHidden("assertTrue");
                    if (unqualified) {
                        maybeRemoveImport("org.junit.jupiter.api.Assertions");
                        maybeAddImport("org.junit.jupiter.api.Assertions", "assertTrue");
                    } else {
                        maybeRemoveImport("org.junit.jupiter.api.Assertions.assertFalse");
                        maybeAddImport("org.junit.jupiter.api.Assertions");
                        sb.append("Assertions.");
                    }
                    sb.append("assertTrue(#{any(java.lang.Boolean)}");
                    J.Unary unary = (J.Unary) method.getArguments().get(0);

                    Object[] args;
                    if (method.getArguments().size() == 2) {
                        args = new Object[]{unary.getExpression(), mi.getArguments().get(1)};
                        sb.append(", #{any()}");
                    } else {
                        args = new Object[]{unary.getExpression()};
                    }
                    sb.append(")");
                    JavaTemplate t;
                    if (unqualified) {
                        t = JavaTemplate.builder(sb.toString())
                                .staticImports("org.junit.jupiter.api.Assertions.assertTrue")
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

            private boolean isUnaryOperatorNot(J.MethodInvocation method) {
                if (!method.getArguments().isEmpty() && method.getArguments().get(0) instanceof J.Unary) {
                    J.Unary unary = (J.Unary) method.getArguments().get(0);
                    return unary.getOperator() == J.Unary.Type.Not;
                }

                return false;
            }
        });
    }
}
