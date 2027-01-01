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

import org.openrewrite.Cursor;
import org.openrewrite.java.trait.Scope;
import org.jspecify.annotations.Nullable;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

import static java.util.Collections.singletonList;

final class TestNgAsserts {

    private TestNgAsserts() {
    }

    /**
     * AssertJ's element assertions take expected elements of the actual value's element type, where TestNG takes elements
     * of any type. They take an {@code Iterable}, so an expected {@code Iterator} has to go into a lambda.
     */
    static boolean canAssertElements(Expression actual, Expression expected, Cursor invocation) {
        JavaType actualType = actual.getType();
        JavaType.Array actualArray = TypeUtils.asArray(actualType);
        JavaType.Array expectedArray = TypeUtils.asArray(expected.getType());
        if (actualArray != null && expectedArray != null) {
            return TypeUtils.isAssignableTo(actualArray.getElemType(), expectedArray.getElemType());
        }

        boolean iterator = TypeUtils.isAssignableTo("java.util.Iterator", actualType);
        if (iterator && !Scope.lambdaCanCapture(singletonList(new Cursor(invocation, expected)))) {
            return false;
        }

        JavaType.Parameterized actualIterable = TypeUtils.asParameterized(actualType);
        if (!iterator && !TypeUtils.isAssignableTo("java.lang.Iterable", actualType) ||
            actualIterable == null || actualIterable.getTypeParameters().size() != 1) {
            return true;
        }
        JavaType element = actualIterable.getTypeParameters().get(0);
        if (element instanceof JavaType.GenericTypeVariable && "?".equals(((JavaType.GenericTypeVariable) element).getName())) {
            return false;
        }
        JavaType.Parameterized expectedIterable = TypeUtils.asParameterized(expected.getType());
        return expectedIterable == null || expectedIterable.getTypeParameters().size() != 1 ||
               TypeUtils.isAssignableTo(element, expectedIterable.getTypeParameters().get(0));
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
        JavaType.Primitive type = unboxed(argument);
        JavaType.Method methodType = mi.getMethodType();
        JavaType.Primitive parameter = methodType == null ? null : TypeUtils.asPrimitive(methodType.getParameterTypes().get(index));
        if (type == null || parameter == null || parameter == type || parameter == JavaType.Primitive.String) {
            return "#{any()}";
        }
        boolean bindsLooserThanCast = argument instanceof J.Binary || argument instanceof J.Ternary ||
                argument instanceof J.Assignment || argument instanceof J.AssignmentOperation;
        return "(" + parameter.getKeyword() + ") " + (bindsLooserThanCast ? "(#{any()})" : "#{any()}");
    }

    /**
     * The primitive type of an expression, also where it is boxed. Java casts a boxed value to a wider primitive type too.
     */
    static JavaType.@Nullable Primitive unboxed(Expression expression) {
        JavaType.FullyQualified boxed = TypeUtils.asFullyQualified(expression.getType());
        return boxed == null ? TypeUtils.asPrimitive(expression.getType()) : JavaType.Primitive.fromClassName(boxed.getFullyQualifiedName());
    }

    static boolean isLiteralZero(Expression expression) {
        Object value = expression.unwrap() instanceof J.Literal ? ((J.Literal) expression.unwrap()).getValue() : null;
        return value instanceof Number && ((Number) value).doubleValue() == 0;
    }
}
