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

import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.template.Matcher;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;

import java.util.List;

/**
 * What the number rules ask of the assertion they rewrite. `isZero()`, `isOne()` and `isCloseTo(..)` compare numbers by
 * their natural order, whatever comparator the assertion was given, while `isEqualTo(..)` uses that comparator.
 */
class NumberAssertions {

    private static final MethodMatcher USING_COMPARATOR =
            new MethodMatcher("org.assertj.core.api.* usingComparator(..)", true);
    private static final MethodMatcher USING_DEFAULT_COMPARATOR =
            new MethodMatcher("org.assertj.core.api.* usingDefaultComparator()", true);
    private static final MethodMatcher ASSERT_THAT =
            new MethodMatcher("org.assertj.core.api.* assertThat(..)", true);

    private NumberAssertions() {
    }

    /**
     * The chain up to here sets no comparator of its own.
     */
    static class NaturalOrder implements Matcher<Expression> {
        @Override
        public boolean matches(Expression assertion) {
            for (Expression e = assertion; e instanceof J.MethodInvocation; e = ((J.MethodInvocation) e).getSelect()) {
                if (USING_DEFAULT_COMPARATOR.matches(e)) {
                    return true;
                }
                if (USING_COMPARATOR.matches(e)) {
                    return false;
                }
            }
            return true;
        }
    }

    /**
     * The chain sets no comparator, and it does not start from a boxed floating-point number. On a boxed `-0.0`,
     * `isEqualTo(0)` passes and `isZero()` fails, because only the latter tells the two zeros apart.
     */
    static class NaturalOrderOfPrimitive implements Matcher<Expression> {
        private final NaturalOrder naturalOrder = new NaturalOrder();

        @Override
        public boolean matches(Expression assertion) {
            if (!naturalOrder.matches(assertion)) {
                return false;
            }
            for (Expression e = assertion; e instanceof J.MethodInvocation; e = ((J.MethodInvocation) e).getSelect()) {
                if (ASSERT_THAT.matches(e)) {
                    JavaType.Method method = ((J.MethodInvocation) e).getMethodType();
                    List<JavaType> parameters = method.getParameterTypes();
                    return parameters.size() != 1 || parameters.get(0) instanceof JavaType.Primitive;
                }
            }
            return true;
        }
    }
}
