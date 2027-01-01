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

import com.google.errorprone.refaster.annotation.AfterTemplate;
import com.google.errorprone.refaster.annotation.BeforeTemplate;
import org.openrewrite.java.template.Matcher;
import org.openrewrite.java.template.Matches;
import org.openrewrite.java.template.RecipeDescriptor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.Flag;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@RecipeDescriptor(
        name = "Remove JUnit `assertTrue(true)` and `assertFalse(false)`",
        description = "These assertions are redundant and do not provide any value. They can be safely removed."
)
public class AssertLiteralBooleanRemoved {

    @BeforeTemplate
    void assertFalseBefore(@Matches(WithoutSideEffects.class) String message) {
        assertFalse(false, message);
    }

    @BeforeTemplate
    void assertTrueBefore(@Matches(WithoutSideEffects.class) String message) {
        assertTrue(true, message);
    }

    @BeforeTemplate
    void assertFalseBefore() {
        assertFalse(false);
    }

    @BeforeTemplate
    void assertTrueBefore() {
        assertTrue(true);
    }

    @AfterTemplate
    void after() {
    }

    /**
     * Removing the assertion removes its message too, so computing the message must neither do anything else nor throw.
     */
    public static class WithoutSideEffects implements Matcher<Expression> {
        @Override
        public boolean matches(Expression message) {
            return message.getSideEffects().isEmpty() && neverThrows(message);
        }

        private static boolean neverThrows(Expression parenthesized) {
            Expression e = parenthesized.unwrap();
            if (e instanceof J.Literal || e instanceof J.Identifier) {
                return true;
            }
            if (e instanceof J.FieldAccess) {
                // Reading `a.b` throws when `a` is null, unless `b` is static
                J.FieldAccess access = (J.FieldAccess) e;
                JavaType.Variable field = access.getName().getFieldType();
                return field != null && field.hasFlags(Flag.Static) ||
                        access.getTarget() instanceof J.Identifier && "this".equals(((J.Identifier) access.getTarget()).getSimpleName());
            }
            if (e instanceof J.TypeCast) {
                Expression cast = ((J.TypeCast) e).getExpression();
                return neverThrows(cast) && (isPrimitive(e) ? isPrimitive(cast) :
                        cast.getType() == JavaType.Primitive.Null || TypeUtils.isString(e.getType()) && TypeUtils.isString(cast.getType()));
            }
            if (e instanceof J.InstanceOf) {
                return neverThrows(((J.InstanceOf) e).getExpression());
            }
            if (e instanceof J.Unary) {
                Expression operand = ((J.Unary) e).getExpression();
                return isPrimitive(operand) && neverThrows(operand);
            }
            if (e instanceof J.Ternary) {
                J.Ternary ternary = (J.Ternary) e;
                return isPrimitive(ternary.getCondition()) &&
                        isPrimitive(ternary.getTruePart()) == isPrimitive(ternary.getFalsePart()) &&
                        neverThrows(ternary.getCondition()) && neverThrows(ternary.getTruePart()) && neverThrows(ternary.getFalsePart());
            }
            if (e instanceof J.Binary) {
                J.Binary binary = (J.Binary) e;
                return neverThrows(binary.getLeft()) && neverThrows(binary.getRight()) && operatorNeverThrows(binary);
            }
            return false;
        }

        private static boolean operatorNeverThrows(J.Binary binary) {
            Expression left = binary.getLeft();
            Expression right = binary.getRight();
            switch (binary.getOperator()) {
                case Addition:
                    // Concatenation calls the `toString()` of an object
                    return TypeUtils.isString(binary.getType()) ? isText(left) && isText(right) : isPrimitive(left) && isPrimitive(right);
                case Equal:
                case NotEqual:
                    // Comparing a primitive with an object unboxes the object, which may be null
                    return isPrimitive(left) == isPrimitive(right);
                case Division:
                case Modulo:
                    return isPrimitive(left) && isPrimitive(right) &&
                            (binary.getType() == JavaType.Primitive.Double || binary.getType() == JavaType.Primitive.Float);
                default:
                    return isPrimitive(left) && isPrimitive(right);
            }
        }

        private static boolean isText(Expression e) {
            JavaType type = e.getType();
            JavaType.FullyQualified boxed = TypeUtils.asFullyQualified(type);
            return type instanceof JavaType.Primitive || TypeUtils.isString(type) ||
                    boxed != null && JavaType.Primitive.fromClassName(boxed.getFullyQualifiedName()) != null;
        }

        private static boolean isPrimitive(Expression e) {
            JavaType type = e.getType();
            return type instanceof JavaType.Primitive && type != JavaType.Primitive.Null && type != JavaType.Primitive.String;
        }
    }
}
