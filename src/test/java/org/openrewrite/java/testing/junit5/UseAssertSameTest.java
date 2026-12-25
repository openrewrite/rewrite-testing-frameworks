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
package org.openrewrite.java.testing.junit5;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.SourceFile;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.kotlin.KotlinParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.kotlin.Assertions.kotlin;

class UseAssertSameTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "junit-jupiter-api-5"))
                .recipe(new UseAssertSame());
    }

    @DocumentExample
    @Test
    void assertSameForSimpleBooleanComparison() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertTrue;

                                class MyTest {

                                    @Test
                                    public void test() {
                                        String number = "thirty-six";
                                        String otherNumber = number;
                                        assertTrue(number == otherNumber);
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertSame;

                                class MyTest {

                                    @Test
                                    public void test() {
                                        String number = "thirty-six";
                                        String otherNumber = number;
                                        assertSame(number, otherNumber);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void usingStringMessage() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertTrue;

                                class MyTest {

                                    @Test
                                    public void test() {
                                        String number = "thirty-six";
                                        String otherNumber = number;
                                        assertTrue(number == otherNumber, "Something is not right");
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertSame;

                                class MyTest {

                                    @Test
                                    public void test() {
                                        String number = "thirty-six";
                                        String otherNumber = number;
                                        assertSame(number, otherNumber, "Something is not right");
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void assertFalse() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertFalse;

                                class MyTest {

                                    @Test
                                    public void test() {
                                        String number = "thirty-six";
                                        String otherNumber = "thirty-seven";
                                        assertFalse(number == otherNumber);
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertNotSame;

                                class MyTest {

                                    @Test
                                    public void test() {
                                        String number = "thirty-six";
                                        String otherNumber = "thirty-seven";
                                        assertNotSame(number, otherNumber);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void notEqual() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertTrue;

                                class MyTest {

                                    @Test
                                    public void test() {
                                        String number = "thirty-six";
                                        String otherNumber = "thirty-seven";
                                        assertTrue(number != otherNumber);
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertNotSame;

                                class MyTest {

                                    @Test
                                    public void test() {
                                        String number = "thirty-six";
                                        String otherNumber = "thirty-seven";
                                        assertNotSame(number, otherNumber);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void onlyConvertsReferenceComparisons() {
        // Wrappers are reference types so == is reference equality (assertSame).
        // With a primitive operand Java unboxes, so defer to AssertTrueComparisonToAssertEquals.
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertTrue;

                                class MyTest {

                                    @Test
                                    public void test() {
                                        int primitive = 5;
                                        Integer a = 5;
                                        Integer b = a;
                                        assertTrue(primitive == a);
                                        assertTrue(a == b);
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertSame;
                                import static org.junit.jupiter.api.Assertions.assertTrue;

                                class MyTest {

                                    @Test
                                    public void test() {
                                        int primitive = 5;
                                        Integer a = 5;
                                        Integer b = a;
                                        assertTrue(primitive == a);
                                        assertSame(a, b);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void methodTypeIsTheDeclaredOverloadWhenDeclaredParameterNamesAreMissing() {
        rewriteRun(
                spec -> spec.beforeRecipe(UseAssertSameTest::dropParameterNamesOfDeclaredMethods),
                //language=java
                java(
                        """
                                import static org.junit.jupiter.api.Assertions.assertFalse;
                                import static org.junit.jupiter.api.Assertions.assertTrue;

                                class MyTest {
                                    void test(String a, String b) {
                                        assertTrue(a == b);
                                        assertTrue(a == b, "message");
                                        assertFalse(a == b);
                                    }
                                }
                                """,
                        """
                                import static org.junit.jupiter.api.Assertions.assertNotSame;
                                import static org.junit.jupiter.api.Assertions.assertSame;

                                class MyTest {
                                    void test(String a, String b) {
                                        assertSame(a, b);
                                        assertSame(a, b, "message");
                                        assertNotSame(a, b);
                                    }
                                }
                                """,
                        spec -> spec.afterRecipe(cu -> new JavaIsoVisitor<Integer>() {
                            @Override
                            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, Integer p) {
                                JavaType.Method type = method.getMethodType();
                                assertThat(type).isNotNull();
                                assertThat(type.getName()).isEqualTo(method.getSimpleName());
                                assertThat(type.getParameterTypes()).hasSameSizeAs(method.getArguments());
                                return method;
                            }
                        }.visit(cu, 0))
                )
        );
    }

    @Nested
    class NoChange {

        @Test
        void assertTrueNotNullShouldNotConvert() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.junit.jupiter.api.Assertions.assertTrue;

                                    class MyTest {

                                        @Test
                                        public void test(Object obj) {
                                            assertTrue(obj != null);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void primitiveComparisonShouldNotConvert() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.junit.jupiter.api.Assertions.assertTrue;

                                    class MyTest {

                                        @Test
                                        public void test() {
                                            assertTrue(123L == 123);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void assertFalseNullShouldNotConvert() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.junit.jupiter.api.Assertions.assertFalse;

                                    class MyTest {

                                        @Test
                                        public void test(Object obj) {
                                            assertFalse(obj == null);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void kotlinEqualityIsNotIdentity() {
            rewriteRun(
                    spec -> spec.parser(KotlinParser.builder()
                            .classpathFromResources(new InMemoryExecutionContext(), "junit-jupiter-api-5")),
                    //language=kotlin
                    kotlin(
                            """
                                    import org.junit.jupiter.api.Assertions.assertTrue
                                    import org.junit.jupiter.api.Test

                                    class MyTest {
                                        @Test
                                        fun test() {
                                            assertTrue(listOf(1) == listOf(1))
                                        }
                                    }
                                    """
                    )
            );
        }
    }

    /// Serialized LSTs can leave out the parameter names of methods a type declares, while the
    /// method type at the call site keeps them.
    private static void dropParameterNamesOfDeclaredMethods(List<SourceFile> sourceFiles) {
        for (SourceFile sourceFile : sourceFiles) {
            new JavaIsoVisitor<Integer>() {
                @Override
                public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, Integer p) {
                    if (method.getMethodType() != null) {
                        for (JavaType.Method declared : method.getMethodType().getDeclaringType().getMethods()) {
                            declared.unsafeSet(declared.getName(), declared.getFlagsBitMap(), declared.getDeclaringType(),
                                    declared.getReturnType(), new String[0],
                                    declared.getParameterTypes().toArray(new JavaType[0]),
                                    declared.getThrownExceptions().toArray(new JavaType[0]),
                                    declared.getAnnotations().toArray(new JavaType.FullyQualified[0]),
                                    declared.getDefaultValue(),
                                    declared.getDeclaredFormalTypeNames().toArray(new String[0]));
                        }
                    }
                    return super.visitMethodInvocation(method, p);
                }
            }.visit(sourceFile, 0);
        }
    }
}
