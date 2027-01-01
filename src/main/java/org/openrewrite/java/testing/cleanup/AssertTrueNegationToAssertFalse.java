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
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.trait.Scope;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Space;
import org.openrewrite.java.tree.TypeUtils;

import java.util.stream.IntStream;
import org.openrewrite.marker.Markers;

import static java.util.Collections.emptyList;
import static org.openrewrite.Tree.randomId;

public class AssertTrueNegationToAssertFalse extends Recipe {
    private static final MethodMatcher ASSERT_TRUE = new MethodMatcher(
            "org.junit.jupiter.api.Assertions assertTrue(..)");

    @Getter
    final String displayName = "Replace JUnit `assertTrue(!<boolean>)` to `assertFalse(<boolean>)`";

    @Getter
    final String description = "Using `assertFalse` is simpler and more clear.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesMethod<>(ASSERT_TRUE), new JavaIsoVisitor<ExecutionContext>() {

            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation mi = super.visitMethodInvocation(method, ctx);
                if (!ASSERT_TRUE.matches(mi) || !isUnaryOperatorNot(mi)) {
                    return mi;
                }

                if (mi.getSelect() == null) {
                    maybeRemoveImport("org.junit.jupiter.api.Assertions.assertTrue");
                    if (isHidden("assertFalse")) {
                        maybeAddImport("org.junit.jupiter.api.Assertions");
                        mi = mi.withSelect(new J.Identifier(randomId(), Space.EMPTY, Markers.EMPTY, emptyList(),
                                "Assertions", mi.getMethodType().getDeclaringType(), null));
                    } else {
                        maybeAddImport("org.junit.jupiter.api.Assertions", "assertFalse");
                    }
                }

                JavaType.Method newType = assertFalseMethodType(mi.getMethodType());
                return mi.withName(mi.getName().withSimpleName("assertFalse").withType(newType))
                        .withMethodType(newType)
                        .withArguments(ListUtils.mapFirst(mi.getArguments(),
                                arg -> ((J.Unary) arg).getExpression().withPrefix(arg.getPrefix())));
            }

            /**
             * Whether an enclosing class declares or inherits a method of this name, which hides a statically imported one.
             */
            private boolean isHidden(String assertion) {
                return Scope.at(getCursor()).lookup(assertion, Scope.Namespace.METHOD)
                        .filter(method -> method.getKind() != Scope.Kind.IMPORTED)
                        .isPresent();
            }

            private JavaType.Method assertFalseMethodType(JavaType.Method assertTrue) {
                for (JavaType.Method method : assertTrue.getDeclaringType().getMethods()) {
                    if ("assertFalse".equals(method.getName()) &&
                            method.getParameterTypes().size() == assertTrue.getParameterTypes().size() &&
                            IntStream.range(0, method.getParameterTypes().size()).allMatch(i -> TypeUtils.isOfType(
                                    method.getParameterTypes().get(i), assertTrue.getParameterTypes().get(i)))) {
                        return method;
                    }
                }
                // fallback when type attribution was stubbed
                return assertTrue.withName("assertFalse");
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
