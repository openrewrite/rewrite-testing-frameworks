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
package org.openrewrite.java.testing.mockito;

import lombok.Getter;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.MethodCall;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static java.util.Collections.singleton;

public class SimplifyMockitoVerifyWhenGiven extends Recipe {

    private static final MethodMatcher WHEN_MATCHER = new MethodMatcher("org.mockito.Mockito when(..)");
    private static final MethodMatcher GIVEN_MATCHER = new MethodMatcher("org.mockito.BDDMockito given(..)");
    private static final MethodMatcher VERIFY_MATCHER = new MethodMatcher("org.mockito.Mockito verify(..)");
    private static final MethodMatcher STUBBER_MATCHER = new MethodMatcher("org.mockito.stubbing.Stubber when(..)");
    private static final MethodMatcher INORDER_VERIFY_MATCHER = new MethodMatcher("org.mockito.InOrder verify(..)");
    private static final MethodMatcher BDD_SHOULD_MATCHER = new MethodMatcher("org.mockito.BDDMockito$Then should(..)");
    private static final MethodMatcher BDD_STUBBER_GIVEN_MATCHER = new MethodMatcher("org.mockito.BDDMockito$BDDStubber given(..)");
    private static final MethodMatcher MOCKED_STATIC_WHEN_MATCHER = new MethodMatcher("org.mockito.MockedStatic when(..)");
    private static final MethodMatcher MOCKED_STATIC_VERIFY_MATCHER = new MethodMatcher("org.mockito.MockedStatic verify(..)");
    private static final MethodMatcher EQ_MATCHER = new MethodMatcher("org.mockito.ArgumentMatchers eq(..)");
    private static final MethodMatcher MOCKITO_EQ_MATCHER = new MethodMatcher("org.mockito.Mockito eq(..)");

    @Getter
    final String displayName = "Remove `eq()` matchers from Mockito `verify`, `when` and `given` calls";

    @Getter
    final String description = "Fixes Sonar issue `java:S6068`: Call to Mockito method \"verify\", \"when\" or \"given\" should be simplified.";

    @Getter
    final Set<String> tags = singleton("RSPEC-6068");

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(Preconditions.or(new UsesMethod<>(EQ_MATCHER), new UsesMethod<>(MOCKITO_EQ_MATCHER)),
                new JavaIsoVisitor<ExecutionContext>() {
                    @Override
                    public J.MethodInvocation visitMethodInvocation(J.MethodInvocation methodInvocation, ExecutionContext ctx) {
                        J.MethodInvocation mi = super.visitMethodInvocation(methodInvocation, ctx);

                        if ((WHEN_MATCHER.matches(mi) || GIVEN_MATCHER.matches(mi)) && mi.getArguments().get(0) instanceof J.MethodInvocation) {
                            List<Expression> updatedArguments = new ArrayList<>(mi.getArguments());
                            updatedArguments.set(0, checkAndUpdateEq((J.MethodInvocation) mi.getArguments().get(0)));
                            mi = mi.withArguments(updatedArguments);
                        } else if (VERIFY_MATCHER.matches(mi.getSelect()) ||
                                   STUBBER_MATCHER.matches(mi.getSelect()) ||
                                   INORDER_VERIFY_MATCHER.matches(mi.getSelect()) ||
                                   BDD_SHOULD_MATCHER.matches(mi.getSelect()) ||
                                   BDD_STUBBER_GIVEN_MATCHER.matches(mi.getSelect())) {
                            mi = checkAndUpdateEq(mi);
                        } else if (MOCKED_STATIC_WHEN_MATCHER.matches(mi) || MOCKED_STATIC_VERIFY_MATCHER.matches(mi)) {
                            Expression firstArg = mi.getArguments().get(0);
                            if (firstArg instanceof J.Lambda) {
                                J.Lambda lambda = (J.Lambda) firstArg;
                                if (lambda.getBody() instanceof J.MethodInvocation) {
                                    J.MethodInvocation updated = checkAndUpdateEq((J.MethodInvocation) lambda.getBody());
                                    if (updated != lambda.getBody()) {
                                        List<Expression> updatedArgs = new ArrayList<>(mi.getArguments());
                                        updatedArgs.set(0, lambda.withBody(updated));
                                        mi = mi.withArguments(updatedArgs);
                                    }
                                }
                            }
                        }

                        maybeRemoveImport("org.mockito.ArgumentMatchers.eq");
                        maybeRemoveImport("org.mockito.Mockito.eq");
                        return mi;
                    }

                    /**
                     * `eq(1)` matches an `Integer`, which never equals the `Long` that a `long` parameter receives. The
                     * plain argument `1` is widened first, and does match.
                     */
                    private boolean widensArgument(J.MethodInvocation methodInvocation) {
                        if (methodInvocation.getMethodType() == null) {
                            return false;
                        }
                        List<JavaType> parameterTypes = methodInvocation.getMethodType().getParameterTypes();
                        List<Expression> arguments = methodInvocation.getArguments();
                        for (int i = 0; i < arguments.size() && !parameterTypes.isEmpty(); i++) {
                            JavaType parameterType = parameterTypes.get(Math.min(i, parameterTypes.size() - 1));
                            if (i >= parameterTypes.size() - 1 && parameterType instanceof JavaType.Array && arguments.get(i).getType() instanceof JavaType.Primitive) {
                                parameterType = ((JavaType.Array) parameterType).getElemType();
                            }
                            if (!(arguments.get(i) instanceof MethodCall) || !(parameterType instanceof JavaType.Primitive)) {
                                continue;
                            }
                            JavaType matched = ((MethodCall) arguments.get(i)).getArguments().get(0).getType();
                            String matchedClass = matched instanceof JavaType.Primitive ? ((JavaType.Primitive) matched).getClassName() :
                                    matched instanceof JavaType.FullyQualified ? ((JavaType.FullyQualified) matched).getFullyQualifiedName() : null;
                            if (matchedClass != null && !matchedClass.equals(((JavaType.Primitive) parameterType).getClassName())) {
                                return true;
                            }
                        }
                        return false;
                    }

                    private J.MethodInvocation checkAndUpdateEq(J.MethodInvocation methodInvocation) {
                        if (methodInvocation.getArguments().stream().allMatch(arg -> EQ_MATCHER.matches(arg) ||
                                                                                     MOCKITO_EQ_MATCHER.matches(arg)) &&
                            !widensArgument(methodInvocation)) {
                            return methodInvocation.withArguments(ListUtils.map(methodInvocation.getArguments(), invocation ->
                                    ((MethodCall) invocation).getArguments().get(0).withPrefix(invocation.getPrefix())));
                        }
                        return methodInvocation;
                    }
                });
    }

}
