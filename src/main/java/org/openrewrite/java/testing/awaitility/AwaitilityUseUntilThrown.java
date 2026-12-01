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
package org.openrewrite.java.testing.awaitility;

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
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Statement;

import java.util.List;

public class AwaitilityUseUntilThrown extends Recipe {

    private static final MethodMatcher UNTIL_ASSERTED = new MethodMatcher("org.awaitility.core.ConditionFactory untilAsserted(org.awaitility.core.ThrowingRunnable)");
    private static final MethodMatcher THROWN_BY = new MethodMatcher("org.assertj.core.api.* assertThatThrownBy(..)");
    private static final MethodMatcher IS_INSTANCE_OF = new MethodMatcher("org.assertj.core.api.AbstractAssert isInstanceOf(java.lang.Class)");
    private static final MethodMatcher IS_EXACTLY_INSTANCE_OF = new MethodMatcher("org.assertj.core.api.AbstractAssert isExactlyInstanceOf(java.lang.Class)");

    @Getter
    final String displayName = "Use `untilThrown` instead of `untilAsserted` with `assertThatThrownBy`";

    @Getter
    final String description = "Replace Awaitility `untilAsserted(() -> assertThatThrownBy(...).isInstanceOf(X.class))` with `untilThrown(..., X.class)`, and `isExactlyInstanceOf` with `untilThrownExactly`. " +
            "Both wait until the code throws the expected exception, but the replacement is more direct and returns the exception. " +
            "Requires Awaitility 4.4.0 or later and only applies when that version is on the classpath.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(Preconditions.and(new UsesMethod<>(UNTIL_ASSERTED), new UsesMethod<>(THROWN_BY)), new JavaVisitor<ExecutionContext>() {
            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = (J.MethodInvocation) super.visitMethodInvocation(method, ctx);
                if (m.getSelect() == null || !UNTIL_ASSERTED.matches(m) || !supportsUntilThrown(m) ||
                        !(m.getArguments().get(0) instanceof J.Lambda)) {
                    return m;
                }
                Expression body = unwrapLambdaBody((J.Lambda) m.getArguments().get(0));
                if (!(body instanceof J.MethodInvocation)) {
                    return m;
                }
                J.MethodInvocation check = (J.MethodInvocation) body;
                boolean exact = IS_EXACTLY_INSTANCE_OF.matches(check);
                if (!exact && !IS_INSTANCE_OF.matches(check)) {
                    return m;
                }
                if (!(check.getSelect() instanceof J.MethodInvocation)) {
                    return m;
                }
                J.MethodInvocation thrownBy = (J.MethodInvocation) check.getSelect();
                if (!THROWN_BY.matches(thrownBy) || thrownBy.getArguments().size() != 1 ||
                        !(thrownBy.getArguments().get(0) instanceof J.Lambda)) {
                    return m;
                }
                String assertions = thrownBy.getMethodType().getDeclaringType().getFullyQualifiedName();
                maybeRemoveImport(assertions + ".assertThatThrownBy");
                maybeRemoveImport(assertions);
                return JavaTemplate.builder("#{any(org.awaitility.core.ConditionFactory)}." +
                                (exact ? "untilThrownExactly" : "untilThrown") +
                                "(#{any(org.awaitility.core.ThrowingRunnable)}, #{any(java.lang.Class)})")
                        .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "awaitility-4", "hamcrest-3"))
                        .build()
                        .apply(updateCursor(m), m.getCoordinates().replace(),
                                m.getSelect(), thrownBy.getArguments().get(0), check.getArguments().get(0));
            }

            private boolean supportsUntilThrown(J.MethodInvocation m) {
                JavaType.Method type = m.getMethodType();
                return type != null && type.getDeclaringType().getMethods().stream()
                        .anyMatch(each -> "untilThrown".equals(each.getName()));
            }

            private @Nullable Expression unwrapLambdaBody(J.Lambda lambda) {
                J body = lambda.getBody();
                if (body instanceof J.Block) {
                    List<Statement> statements = ((J.Block) body).getStatements();
                    if (statements.size() != 1 || !(statements.get(0) instanceof Expression)) {
                        return null;
                    }
                    return ((Expression) statements.get(0)).unwrap();
                }
                return body instanceof Expression ? ((Expression) body).unwrap() : null;
            }
        });
    }
}
