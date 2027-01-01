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
package org.openrewrite.java.testing.testng;

import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

final class TestNgAsserts {

    private TestNgAsserts() {
    }

    /**
     * A TestNG {@code assertEquals(actual, expected, delta)} overload uses a floating-point delta; distinguish it from
     * the {@code assertEquals(actual, expected, message)} String overload by the third argument's type.
     */
    static boolean isFloatingPointType(Expression expression) {
        JavaType.FullyQualified fullyQualified = TypeUtils.asFullyQualified(expression.getType());
        if (fullyQualified != null) {
            String typeName = fullyQualified.getFullyQualifiedName();
            return "java.lang.Double".equals(typeName) || "java.lang.Float".equals(typeName);
        }

        JavaType.Primitive parameterType = TypeUtils.asPrimitive(expression.getType());
        return parameterType == JavaType.Primitive.Double || parameterType == JavaType.Primitive.Float;
    }

    /**
     * The template for the argument at this index as TestNG compares it, cast to the type of the primitive parameter that
     * it is widened to. AssertJ would compare a {@code Byte} with an {@code Integer}, which are never equal.
     */
    static String widened(J.MethodInvocation mi, int index) {
        Expression argument = mi.getArguments().get(index);
        JavaType.Primitive type = TypeUtils.asPrimitive(argument.getType());
        JavaType.Method methodType = mi.getMethodType();
        JavaType.Primitive parameter = methodType == null ? null : TypeUtils.asPrimitive(methodType.getParameterTypes().get(index));
        if (type == null || parameter == null || parameter == type || parameter == JavaType.Primitive.String) {
            return "#{any()}";
        }
        boolean bindsLooserThanCast = argument instanceof J.Binary || argument instanceof J.Ternary ||
                argument instanceof J.Assignment || argument instanceof J.AssignmentOperation;
        return "(" + parameter.getKeyword() + ") " + (bindsLooserThanCast ? "(#{any()})" : "#{any()}");
    }

    static boolean isLiteralZero(Expression expression) {
        Object value = expression.unwrap() instanceof J.Literal ? ((J.Literal) expression.unwrap()).getValue() : null;
        return value instanceof Number && ((Number) value).doubleValue() == 0;
    }
}
