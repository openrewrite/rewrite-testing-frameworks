/*
 * Copyright 2025 the original author or authors.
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
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.SemanticallyEqual;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.*;
import org.openrewrite.staticanalysis.LambdaBlockToExpression;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static java.util.Arrays.asList;

import static java.util.Objects.requireNonNull;

public class ReturnActual extends Recipe {
    private static final MethodMatcher ASSERT_THAT = new MethodMatcher("org.assertj.core.api.Assertions assertThat(..)");

    // These return an assertion of the same type on another object, such as the cause or some of the elements
    private static final Set<String> NAVIGATION = new HashSet<>(asList(
            "cause", "elements", "filteredOn", "filteredOnAssertions", "filteredOnNull", "getCause", "getRootCause", "rootCause"));

    @Getter
    final String displayName = "Collapse `assertThat` followed by `return` into single statement";

    @Getter
    final String description = "Collapse an `assertThat` statement followed by a `return` of the same object into a single `return assertThat(...).assertions().actual()` statement.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesMethod<>(ASSERT_THAT), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.Block visitBlock(J.Block block, ExecutionContext ctx) {
                J.Block bl = super.visitBlock(block, ctx);

                // Quick checks to avoid unnecessary processing: we need at least two statements and the last one must be a return
                int numberOfStatements = bl.getStatements().size();
                if (numberOfStatements < 2) {
                    return bl;
                }
                Statement maybeReturn = bl.getStatements().get(numberOfStatements - 1);
                if (!(maybeReturn instanceof J.Return)) {
                    return bl;
                }
                J.Return returnStatement = (J.Return) maybeReturn;
                if (returnStatement.getExpression() == null) {
                    return bl;
                }
                Statement maybeAssertion = bl.getStatements().get(numberOfStatements - 2);
                if (!(maybeAssertion instanceof J.MethodInvocation)) {
                    return bl;
                }
                J.MethodInvocation assertion = (J.MethodInvocation) maybeAssertion;
                if (!isAssertThatChainWithCompatibleArgument(assertion)) {
                    return bl;
                }
                Expression assertThatArg = getAssertThatArgument(assertion);
                if (assertThatArg == null || !SemanticallyEqual.areEqual(assertThatArg, returnStatement.getExpression())) {
                    return bl;
                }

                doAfterVisit(new LambdaBlockToExpression().getVisitor());

                // Build the new block with the collapsed return statement
                List<Statement> withoutReturn = ListUtils.mapLast(bl.getStatements(), stmt -> null);
                return bl.withStatements(ListUtils.mapLast(withoutReturn, stmt -> {
                    // Build the collapsed return statement
                    J.MethodInvocation withActual = JavaTemplate.builder("#{any()}.actual()")
                            .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "assertj-core-3"))
                            .build()
                            .apply(new Cursor(getCursor(), assertion), assertion.getCoordinates().replace(), assertion)
                            .withPrefix(Space.SINGLE_SPACE);
                    return returnStatement
                            .withExpression(withActual)
                            .withPrefix(assertion.getPrefix());
                }));
            }

            private boolean isAssertThatChainWithCompatibleArgument(J.MethodInvocation mi) {
                J.MethodInvocation current = mi;
                while (current.getSelect() instanceof J.MethodInvocation) {
                    J.MethodInvocation select = (J.MethodInvocation) current.getSelect();
                    if (NAVIGATION.contains(current.getSimpleName())) {
                        return false;
                    }
                    if (ASSERT_THAT.matches(select)) {
                        return !(select.getArguments().get(0) instanceof MethodCall) &&
                               !hasWildcardParameter(select) &&
                               isActualReturnable(select) &&
                               isTypeCompatible(select, mi);
                    }
                    current = select;
                }
                return false;
            }

            /**
             * Overloads such as `assertThat(List<? extends E>)` have a wildcard `ACTUAL` type, so `actual()` would
             * return `List<? extends E>`, which can't be returned as `List<E>`.
             */
            private boolean hasWildcardParameter(J.MethodInvocation assertThat) {
                JavaType.Method methodType = assertThat.getMethodType();
                if (methodType == null || methodType.getParameterTypes().isEmpty()) {
                    return true;
                }
                JavaType.Parameterized parameterized = TypeUtils.asParameterized(methodType.getParameterTypes().get(0));
                if (parameterized == null) {
                    return false;
                }
                for (JavaType typeParameter : parameterized.getTypeParameters()) {
                    if (typeParameter instanceof JavaType.GenericTypeVariable &&
                        ((JavaType.GenericTypeVariable) typeParameter).getVariance() != JavaType.GenericTypeVariable.Variance.INVARIANT) {
                        return true;
                    }
                }
                return false;
            }

            /**
             * Overloads such as `assertThat(Map<K, V>)` have `actual()` return a `Map`, which can't be returned as the
             * `HashMap` it was called with.
             */
            private boolean isActualReturnable(J.MethodInvocation assertThat) {
                // `assertThat(StringBuilder)` has `actual()` return a `CharSequence`
                JavaType.FullyQualified actual = TypeUtils.isOfClassType(assertThat.getType(), "org.assertj.core.api.AbstractCharSequenceAssert") ?
                        JavaType.ShallowClass.build("java.lang.CharSequence") :
                        TypeUtils.asFullyQualified(requireNonNull(assertThat.getMethodType()).getParameterTypes().get(0));
                if (actual == null || TypeUtils.isOfClassType(assertThat.getArguments().get(0).getType(), actual.getFullyQualifiedName())) {
                    return true;
                }
                Object enclosing = getCursor().dropParentUntil(it -> it instanceof J.MethodDeclaration || it instanceof J.Lambda || it == Cursor.ROOT_VALUE).getValue();
                if (!(enclosing instanceof J.MethodDeclaration) || ((J.MethodDeclaration) enclosing).getReturnTypeExpression() == null) {
                    return false;
                }
                JavaType.FullyQualified returned = TypeUtils.asFullyQualified(((J.MethodDeclaration) enclosing).getReturnTypeExpression().getType());
                return returned != null && TypeUtils.isAssignableTo(returned.getFullyQualifiedName(), actual);
            }

            private boolean isTypeCompatible(J.MethodInvocation assertThat, J.MethodInvocation outermost) {
                JavaType assertThatType = assertThat.getType();
                JavaType assertionType = outermost.getType();

                if (assertThatType != null && assertionType != null) {
                    if (TypeUtils.isOfType(assertThatType, assertionType)) {
                        return true;
                    }

                    JavaType.Parameterized assertThatFq = TypeUtils.asParameterized(assertThatType);
                    if (assertThatFq == null) {
                        return false;
                    }

                    JavaType.Parameterized assertionFq = TypeUtils.asParameterized(assertionType);
                    if (assertionFq == null && assertionType instanceof JavaType.GenericTypeVariable) {
                        JavaType.GenericTypeVariable genericType = (JavaType.GenericTypeVariable) assertionType;
                        if (!genericType.getBounds().isEmpty()) {
                            assertionFq = TypeUtils.asParameterized(genericType.getBounds().get(0));
                        }
                    }
                    if (assertionFq != null) {
                        return TypeUtils.isOfType(assertThatFq.getType(), assertionFq.getType());
                    }
                }
                return false;
            }

            private @Nullable Expression getAssertThatArgument(J.MethodInvocation mi) {
                J.MethodInvocation current = mi;
                while (current.getSelect() instanceof J.MethodInvocation) {
                    J.MethodInvocation select = (J.MethodInvocation) current.getSelect();
                    if (ASSERT_THAT.matches(select)) {
                        return select.getArguments().get(0);
                    }
                    current = select;
                }
                return null;
            }
        });
    }
}
