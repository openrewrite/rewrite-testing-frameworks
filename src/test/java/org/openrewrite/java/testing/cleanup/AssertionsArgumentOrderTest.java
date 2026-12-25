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

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.Issue;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class AssertionsArgumentOrderTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new AssertionsArgumentOrder())
                .parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(),
                                "junit-jupiter-api-5",
                                "testng-7",
                                "junit-4"));
    }

    @DocumentExample
    @Test
    void junitAssertEqualsHavingPrimitiveArg() {
        rewriteRun(
                //language=java
                java(
                        """
                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                class MyTest {
                                    void someMethod() {
                                        assertEquals(result(), "result");
                                        assertEquals(result(), "result", "message");
                                        assertEquals(0L, 1L);
                                    }
                                    String result() {
                                        return "result";
                                    }
                                }
                                """,
                        """
                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                class MyTest {
                                    void someMethod() {
                                        assertEquals("result", result());
                                        assertEquals("result", result(), "message");
                                        assertEquals(0L, 1L);
                                    }
                                    String result() {
                                        return "result";
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/636")
    @Test
    void junit4AssertEqualsHavingStringArg() {
        rewriteRun(
                //language=java
                java(
                        """
                                import static org.junit.Assert.assertEquals;

                                class MyTest {
                                    void someMethod() {
                                        assertEquals(result(), "result");
                                        assertEquals("result", result());
                                        assertEquals("message", result(), "result");
                                        assertEquals("message", "result", result());
                                    }
                                    String result() {
                                        return "result";
                                    }
                                }
                                """,
                        """
                                import static org.junit.Assert.assertEquals;

                                class MyTest {
                                    void someMethod() {
                                        assertEquals("result", result());
                                        assertEquals("result", result());
                                        assertEquals("message", "result", result());
                                        assertEquals("message", "result", result());
                                    }
                                    String result() {
                                        return "result";
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/636")
    @Test
    void junit4AssertEqualsHavingPrimitiveArg() {
        rewriteRun(
                //language=java
                java(
                        """
                                import static org.junit.Assert.assertEquals;

                                class MyTest {
                                    void someMethod() {
                                        assertEquals(0L, 1L);
                                        assertEquals(1L, 0L);
                                        assertEquals(longResult(), 0L);
                                        assertEquals(0L, longResult());
                                        assertEquals("message", 0L, longResult());
                                        assertEquals("message", longResult(), 0L);
                                    }
                                    long longResult() {
                                        return 0L;
                                    }
                                }
                                """,
                        """
                                import static org.junit.Assert.assertEquals;

                                class MyTest {
                                    void someMethod() {
                                        assertEquals(0L, 1L);
                                        assertEquals(1L, 0L);
                                        assertEquals(0L, longResult());
                                        assertEquals(0L, longResult());
                                        assertEquals("message", 0L, longResult());
                                        assertEquals("message", 0L, longResult());
                                    }
                                    long longResult() {
                                        return 0L;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void jupiterAssertNullAndAssertNotNull() {
        rewriteRun(
                //language=java
                java(
                        """
                                import static org.junit.jupiter.api.Assertions.assertNotNull;
                                import static org.junit.jupiter.api.Assertions.assertNull;

                                class MyTest {
                                    void someMethod() {
                                        assertNull(result(), "message");
                                        assertNull("message", result());
                                        assertNotNull(result(), "message");
                                        assertNotNull("message", result());
                                    }
                                    String result() {
                                        return "result";
                                    }
                                }
                                """,
                        """
                                import static org.junit.jupiter.api.Assertions.assertNotNull;
                                import static org.junit.jupiter.api.Assertions.assertNull;

                                class MyTest {
                                    void someMethod() {
                                        assertNull(result(), "message");
                                        assertNull(result(), "message");
                                        assertNotNull(result(), "message");
                                        assertNotNull(result(), "message");
                                    }
                                    String result() {
                                        return "result";
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/636")
    @Test
    void junitAssertNullAndAssertNotNull() {
        rewriteRun(
                //language=java
                java(
                        """
                                import static org.junit.Assert.assertNotNull;
                                import static org.junit.Assert.assertNull;

                                class MyTest {
                                    void someMethod() {
                                        assertNull(result(), "message");
                                        assertNull("message", result());
                                        assertNotNull(result(), "message");
                                        assertNotNull("message", result());
                                    }
                                    String result() {
                                        return "result";
                                    }
                                }
                                """,
                        """
                                import static org.junit.Assert.assertNotNull;
                                import static org.junit.Assert.assertNull;

                                class MyTest {
                                    void someMethod() {
                                        assertNull("message", result());
                                        assertNull("message", result());
                                        assertNotNull("message", result());
                                        assertNotNull("message", result());
                                    }
                                    String result() {
                                        return "result";
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void jupiterAssertSameNotSame() {
        rewriteRun(
                //language=java
                java(
                        """
                                import static org.junit.jupiter.api.Assertions.assertSame;
                                import static org.junit.jupiter.api.Assertions.assertNotSame;

                                class MyTest {
                                    private static final Integer LIMIT = 0;
                                    private static String MESSAGE = "";
                                    void someMethod() {
                                        assertSame(getCount(), LIMIT);
                                        assertSame(getCount(), MyTest.LIMIT);
                                        assertSame(LIMIT, getCount());

                                        assertNotSame(getMsg(), MESSAGE);
                                    }
                                    String getMsg() {
                                        return "";
                                    }
                                    Integer getCount() {
                                        return 1;
                                    }
                                }
                                """,
                        """
                                import static org.junit.jupiter.api.Assertions.assertSame;
                                import static org.junit.jupiter.api.Assertions.assertNotSame;

                                class MyTest {
                                    private static final Integer LIMIT = 0;
                                    private static String MESSAGE = "";
                                    void someMethod() {
                                        assertSame(LIMIT, getCount());
                                        assertSame(MyTest.LIMIT, getCount());
                                        assertSame(LIMIT, getCount());

                                        assertNotSame(getMsg(), MESSAGE);
                                    }
                                    String getMsg() {
                                        return "";
                                    }
                                    Integer getCount() {
                                        return 1;
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/636")
    @Test
    void junit4AssertSameNotSame() {
        rewriteRun(
                //language=java
                java(
                        """
                                import static org.junit.Assert.assertSame;
                                import static org.junit.Assert.assertNotSame;

                                class MyTest {
                                    private static final Integer LIMIT = 0;
                                    private static String MESSAGE = "";
                                    void someMethod() {
                                        assertSame(getCount(), LIMIT);
                                        assertSame(getCount(), MyTest.LIMIT);
                                        assertSame(LIMIT, getCount());

                                        assertNotSame(getMsg(), MESSAGE);
                                    }
                                    String getMsg() {
                                        return "";
                                    }
                                    Integer getCount() {
                                        return 1;
                                    }
                                }
                                """,
                        """
                                import static org.junit.Assert.assertSame;
                                import static org.junit.Assert.assertNotSame;

                                class MyTest {
                                    private static final Integer LIMIT = 0;
                                    private static String MESSAGE = "";
                                    void someMethod() {
                                        assertSame(LIMIT, getCount());
                                        assertSame(MyTest.LIMIT, getCount());
                                        assertSame(LIMIT, getCount());

                                        assertNotSame(getMsg(), MESSAGE);
                                    }
                                    String getMsg() {
                                        return "";
                                    }
                                    Integer getCount() {
                                        return 1;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void jupiterAssertArrayEquals() {
        rewriteRun(
                //language=java
                java(
                        """
                                import static org.junit.jupiter.api.Assertions.assertArrayEquals;

                                class MyTest {
                                    void someMethod() {
                                        assertArrayEquals(result(), new String[]{""});
                                        assertArrayEquals(result(), new String[]{""}, "message");
                                    }
                                    String[] result() {
                                        return null;
                                    }
                                }
                                """,
                        """
                                import static org.junit.jupiter.api.Assertions.assertArrayEquals;

                                class MyTest {
                                    void someMethod() {
                                        assertArrayEquals(new String[]{""}, result());
                                        assertArrayEquals(new String[]{""}, result(), "message");
                                    }
                                    String[] result() {
                                        return null;
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/636")
    @Test
    void junitAssertArrayEquals() {
        rewriteRun(
                //language=java
                java(
                        """
                                import static org.junit.Assert.assertArrayEquals;

                                class MyTest {
                                    void someMethod() {
                                        assertArrayEquals(result(), new String[]{""});
                                        assertArrayEquals(new String[]{""}, result());
                                        assertArrayEquals("message", new String[]{""}, result());
                                        assertArrayEquals("message", result(), new String[]{""});
                                    }
                                    String[] result() {
                                        return null;
                                    }
                                }
                                """,
                        """
                                import static org.junit.Assert.assertArrayEquals;

                                class MyTest {
                                    void someMethod() {
                                        assertArrayEquals(new String[]{""}, result());
                                        assertArrayEquals(new String[]{""}, result());
                                        assertArrayEquals("message", new String[]{""}, result());
                                        assertArrayEquals("message", new String[]{""}, result());
                                    }
                                    String[] result() {
                                        return null;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void junitIterableEquals() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.util.ArrayList;
                                import java.util.Collections;
                                import java.util.List;

                                import static org.junit.jupiter.api.Assertions.assertIterableEquals;

                                class MyTest {
                                    static final Iterable<Double> COSNT_LIST = new ArrayList<>();
                                    void someTest() {
                                        assertIterableEquals(COSNT_LIST, doubleList());
                                        assertIterableEquals(doubleList(), COSNT_LIST);
                                        assertIterableEquals(doubleList(), Collections.singleton(0));
                                    }
                                    List<Double> doubleList() {
                                        return null;
                                    }
                                }
                                """,
                        """
                                import java.util.ArrayList;
                                import java.util.Collections;
                                import java.util.List;

                                import static org.junit.jupiter.api.Assertions.assertIterableEquals;

                                class MyTest {
                                    static final Iterable<Double> COSNT_LIST = new ArrayList<>();
                                    void someTest() {
                                        assertIterableEquals(COSNT_LIST, doubleList());
                                        assertIterableEquals(COSNT_LIST, doubleList());
                                        assertIterableEquals(Collections.singleton(0), doubleList());
                                    }
                                    List<Double> doubleList() {
                                        return null;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void ngAssertions() {
        rewriteRun(
                //language=java
                java(
                        """
                                import static org.testng.Assert.assertEquals;

                                class MyTest {
                                    void someTest() {
                                        assertEquals("abc", someString());
                                        assertEquals("abc", someString(), "message");
                                    }
                                    String someString() {
                                        return null;
                                    }
                                }
                                """,
                        """
                                import static org.testng.Assert.assertEquals;

                                class MyTest {
                                    void someTest() {
                                        assertEquals(someString(), "abc");
                                        assertEquals(someString(), "abc", "message");
                                    }
                                    String someString() {
                                        return null;
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/1071")
    @Test
    void stillReorderNullLiteralArgumentOfReferenceAssertions() {
        rewriteRun(
                //language=java
                java(
                        """
                                import static org.junit.jupiter.api.Assertions.assertSame;

                                class MyTest {
                                    void someTest() {
                                        assertSame(someString(), null);
                                    }
                                    String someString() {
                                        return null;
                                    }
                                }
                                """,
                        """
                                import static org.junit.jupiter.api.Assertions.assertSame;

                                class MyTest {
                                    void someTest() {
                                        assertSame(null, someString());
                                    }
                                    String someString() {
                                        return null;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void junit4AssertSameNotSameWithMessage() {
        rewriteRun(
                //language=java
                java(
                        """
                                import static org.junit.Assert.assertNotSame;
                                import static org.junit.Assert.assertSame;

                                class MyTest {
                                    static final Object EXPECTED = new Object();
                                    void someMethod() {
                                        assertSame("is " + "expected", getValue(), EXPECTED);
                                        assertSame("is " + "expected", EXPECTED, getValue());
                                        assertNotSame("is " + "expected", getValue(), EXPECTED);
                                    }
                                    Object getValue() {
                                        return null;
                                    }
                                }
                                """,
                        """
                                import static org.junit.Assert.assertNotSame;
                                import static org.junit.Assert.assertSame;

                                class MyTest {
                                    static final Object EXPECTED = new Object();
                                    void someMethod() {
                                        assertSame("is " + "expected", EXPECTED, getValue());
                                        assertSame("is " + "expected", EXPECTED, getValue());
                                        assertNotSame("is " + "expected", EXPECTED, getValue());
                                    }
                                    Object getValue() {
                                        return null;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void swapBoxedAndPrimitiveArguments() {
        rewriteRun(
                //language=java
                java(
                        """
                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                class MyTest {
                                    void someMethod() {
                                        assertEquals(getCount(), 5);
                                        assertEquals(getId(), 1);
                                    }
                                    Integer getCount() {
                                        return 5;
                                    }
                                    Long getId() {
                                        return 1L;
                                    }
                                }
                                """,
                        """
                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                class MyTest {
                                    void someMethod() {
                                        assertEquals(5, getCount());
                                        assertEquals(1, getId());
                                    }
                                    Integer getCount() {
                                        return 5;
                                    }
                                    Long getId() {
                                        return 1L;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void junit4MessageWithDelta() {
        rewriteRun(
                //language=java
                java(
                        """
                                import static org.junit.Assert.assertArrayEquals;
                                import static org.junit.Assert.assertEquals;

                                class MyTest {
                                    void someMethod(String message) {
                                        assertEquals(message, getDouble(), 1.0, 0.1);
                                        assertArrayEquals(message, getDoubles(), new double[]{1.0}, 0.1);
                                    }
                                    double getDouble() {
                                        return 1.0;
                                    }
                                    double[] getDoubles() {
                                        return null;
                                    }
                                }
                                """,
                        """
                                import static org.junit.Assert.assertArrayEquals;
                                import static org.junit.Assert.assertEquals;

                                class MyTest {
                                    void someMethod(String message) {
                                        assertEquals(message, 1.0, getDouble(), 0.1);
                                        assertArrayEquals(message, new double[]{1.0}, getDoubles(), 0.1);
                                    }
                                    double getDouble() {
                                        return 1.0;
                                    }
                                    double[] getDoubles() {
                                        return null;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void jupiterMessageSupplier() {
        rewriteRun(
                //language=java
                java(
                        """
                                import static org.junit.jupiter.api.Assertions.assertSame;

                                class MyTest {
                                    static final Object EXPECTED = new Object();
                                    void someMethod() {
                                        assertSame(getValue(), EXPECTED, () -> "message");
                                    }
                                    Object getValue() {
                                        return null;
                                    }
                                }
                                """,
                        """
                                import static org.junit.jupiter.api.Assertions.assertSame;

                                class MyTest {
                                    static final Object EXPECTED = new Object();
                                    void someMethod() {
                                        assertSame(EXPECTED, getValue(), () -> "message");
                                    }
                                    Object getValue() {
                                        return null;
                                    }
                                }
                                """
                )
        );
    }

    @Nested
    class NoChange {

        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/1071")
        @Test
        void retainNullLiteralArgumentOfEqualityAssertions() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import static org.junit.jupiter.api.Assertions.assertEquals;
                                    import static org.junit.jupiter.api.Assertions.assertNotEquals;

                                    class MyTest {
                                        void someTest() {
                                            assertEquals(someString(), null);
                                            assertNotEquals(someString(), null);
                                            assertNotEquals(someString(), null, "message");
                                            assertNotEquals(someString(), (Object) null);
                                        }
                                        String someString() {
                                            return null;
                                        }
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/1071")
        @Test
        void retainNullLiteralArgumentOfJunit4AndTestNgEqualityAssertions() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    class MyTest {
                                        void someTest() {
                                            org.junit.Assert.assertEquals(someString(), null);
                                            org.junit.Assert.assertEquals("message", someString(), null);
                                            org.testng.Assert.assertEquals(null, someString());
                                            org.testng.Assert.assertNotEquals(null, someString());
                                        }
                                        String someString() {
                                            return null;
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void doNotSwapNonLiteralValueOfNullAssertions() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import static org.junit.Assert.assertNotNull;
                                    import static org.junit.Assert.assertNull;

                                    class MyTest {
                                        static final String NAME = "name";
                                        static final Integer LIMIT = 0;
                                        void someMethod(String message) {
                                            assertNotNull("value of " + message, NAME);
                                            assertNotNull("limit of " + message, LIMIT);
                                            assertNull(message, NAME);
                                            assertNull(message, null);
                                        }
                                    }
                                    """
                    ),
                    //language=java
                    java(
                            """
                                    import static org.junit.jupiter.api.Assertions.assertNotNull;
                                    import static org.junit.jupiter.api.Assertions.assertNull;

                                    class MyJupiterTest {
                                        static final String NAME = "name";
                                        static final Integer LIMIT = 0;
                                        void someMethod(String message) {
                                            assertNotNull(NAME, "value of " + message);
                                            assertNotNull(LIMIT, "limit of " + message);
                                            assertNull(NAME, message);
                                            assertNull(null, message);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void doNotSwapConstantMessageOfNullAssertions() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import static org.junit.Assert.assertNotNull;
                                    import static org.junit.Assert.assertNull;

                                    class MyTest {
                                        static final String MESSAGE = "message";
                                        void someMethod() {
                                            assertNull(MESSAGE, "value");
                                            assertNotNull(null, "value");
                                        }
                                    }
                                    """
                    ),
                    //language=java
                    java(
                            """
                                    import static org.junit.jupiter.api.Assertions.assertNull;

                                    class MyJupiterTest {
                                        static final String MESSAGE = "message";
                                        void someMethod() {
                                            assertNull("value", MESSAGE);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void doNotSwapWithoutMirroredOverload() {
            rewriteRun(
                    spec -> spec.parser(JavaParser.fromJavaVersion()),
                    //language=java
                    java(
                            """
                                    package org.testng;

                                    public class Assert {
                                        public static void assertEquals(Long actual, long expected, String message) {}
                                        public static void assertEquals(double actual, double expected, String message) {}
                                        public static void assertEquals(Object actual, Object expected, String message) {}
                                    }
                                    """
                    ),
                    //language=java
                    java(
                            """
                                    import static org.testng.Assert.assertEquals;

                                    class MyTest {
                                        static final Long EXPECTED = 1L;
                                        void someMethod() {
                                            assertEquals(EXPECTED, getId(), "message");
                                        }
                                        long getId() {
                                            return 1L;
                                        }
                                    }
                                    """
                    )
            );
        }
    }
}
