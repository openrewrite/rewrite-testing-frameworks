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
package org.openrewrite.java.testing.cleanup;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.Issue;
import org.openrewrite.java.JavaParser;
import org.openrewrite.kotlin.KotlinParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.kotlin.Assertions.kotlin;

@SuppressWarnings("JUnitMalformedDeclaration")
class TestMethodsShouldBeVoidTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(),
                        "junit-jupiter-api-5", "junit-jupiter-params-5"))
                .parser(KotlinParser.builder().classpathFromResources(new InMemoryExecutionContext(),
                        "junit-jupiter-api-5", "junit-jupiter-params-5"))
                .recipe(new TestMethodsShouldBeVoid());
    }

    @DocumentExample
    @Test
    void changeReturnTypeToVoid() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                class ATest {
                                    @Test
                                    int testMethod() {
                                        int i = 42;
                                        return i;
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                class ATest {
                                    @Test
                                    void testMethod() {
                                        int i = 42;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void removeReturnStatementOnly() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                class ATest {
                                    @Test
                                    String testMethod() {
                                        System.out.println("test");
                                        return "done";
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                class ATest {
                                    @Test
                                    void testMethod() {
                                        System.out.println("test");
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void preserveReturnInLambda() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Test;
                                import java.util.function.Supplier;

                                class ATest {
                                    @Test
                                    int testMethod() {
                                        Supplier<Integer> supplier = () -> {
                                            return 42;
                                        };
                                        return supplier.get();
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;
                                import java.util.function.Supplier;

                                class ATest {
                                    @Test
                                    void testMethod() {
                                        Supplier<Integer> supplier = () -> {
                                            return 42;
                                        };
                                        supplier.get();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void preserveReturnInAnonymousClass() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                class ATest {
                                    @Test
                                    String testMethod() {
                                        Runnable r = new Runnable() {
                                            @Override
                                            public void run() {
                                                System.out.println("running");
                                            }

                                            public String getValue() {
                                                return "value";
                                            }
                                        };
                                        r.run();
                                        return "done";
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                class ATest {
                                    @Test
                                    void testMethod() {
                                        Runnable r = new Runnable() {
                                            @Override
                                            public void run() {
                                                System.out.println("running");
                                            }

                                            public String getValue() {
                                                return "value";
                                            }
                                        };
                                        r.run();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void handleParameterizedTest() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.params.ParameterizedTest;
                                import org.junit.jupiter.params.provider.ValueSource;

                                class ATest {
                                    @ParameterizedTest
                                    @ValueSource(strings = {"test1", "test2"})
                                    boolean testMethod(String value) {
                                        System.out.println(value);
                                        return value.length() > 0;
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.params.ParameterizedTest;
                                import org.junit.jupiter.params.provider.ValueSource;

                                class ATest {
                                    @ParameterizedTest
                                    @ValueSource(strings = {"test1", "test2"})
                                    void testMethod(String value) {
                                        System.out.println(value);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void handleRepeatedTest() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.RepeatedTest;

                                class ATest {
                                    @RepeatedTest(3)
                                    String testMethod() {
                                        return "repeated";
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.RepeatedTest;

                                class ATest {
                                    @RepeatedTest(3)
                                    void testMethod() {
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void handleMultipleReturns() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                class ATest {
                                    @Test
                                    int testMethod() {
                                        if (true) {
                                            return 1;
                                        } else {
                                            return 2;
                                        }
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                class ATest {
                                    @Test
                                    void testMethod() {
                                        if (true) {
                                            return;
                                        } else {
                                            return;
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void keepEarlyReturnAsGuard() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.fail;

                                class ATest {
                                    @Test
                                    int testMethod() {
                                        if (System.getenv("SKIP") != null) {
                                            return 0;
                                        }
                                        fail();
                                        return 1;
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.fail;

                                class ATest {
                                    @Test
                                    void testMethod() {
                                        if (System.getenv("SKIP") != null) {
                                            return;
                                        }
                                        fail();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void preserveReturnInLocalClass() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                class ATest {
                                    @Test
                                    int testMethod() {
                                        class Local {
                                            int value() {
                                                return 42;
                                            }
                                        }
                                        return new Local().value();
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                class ATest {
                                    @Test
                                    void testMethod() {
                                        class Local {
                                            int value() {
                                                return 42;
                                            }
                                        }
                                        new Local().value();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void preserveExpressionFromReturn() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                class ATest {
                                    @Test
                                    int testMethod() {
                                        return calculateValue();
                                    }

                                    private int calculateValue() {
                                        return 42;
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                class ATest {
                                    @Test
                                    void testMethod() {
                                        calculateValue();
                                    }

                                    private int calculateValue() {
                                        return 42;
                                    }
                                }
                                """
                )
        );
    }

    @Nested
    class NoChange {

        @Test
        void doNotChangeVoidMethods() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    class ATest {
                                        @Test
                                        void testMethod() {
                                            System.out.println("already void");
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void doNotChangeNonTestMethods() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    class ATest {
                                        int notATestMethod() {
                                            return 42;
                                        }

                                        String helperMethod() {
                                            return "helper";
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void doNotChangeEarlyReturnWithSideEffects() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    class ATest {
                                        @Test
                                        int testMethod() {
                                            if (System.getenv("SKIP") != null) {
                                                return cleanUp();
                                            }
                                            return 1;
                                        }

                                        private int cleanUp() {
                                            return 0;
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void doNotChangeTestInvokedAsHelper() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.junit.jupiter.api.Assertions.assertEquals;

                                    class ATest {
                                        @Test
                                        int compute() {
                                            return 42;
                                        }

                                        @Test
                                        void reuse() {
                                            assertEquals(42, compute());
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void doNotChangeOverride() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import java.util.concurrent.Callable;

                                    import org.junit.jupiter.api.Test;

                                    class ATest implements Callable<Integer> {
                                        @Override
                                        @Test
                                        public Integer call() {
                                            return 42;
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void doNotChangeAbstractTestMethod() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    abstract class ATest {
                                        @Test
                                        abstract int testMethod();
                                    }
                                    """
                    )
            );
        }

        @Test
        void doNotChangeKotlin() {
            rewriteRun(
                    //language=kotlin
                    kotlin(
                            """
                                    import org.junit.jupiter.api.Test

                                    class ATest {
                                        @Test
                                        fun testMethod(): Int {
                                            return 42
                                        }
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/874")
        @Test
        void doesNotMatchNullableAnnotation() {
            rewriteRun(
                    spec -> spec.parser(JavaParser.fromJavaVersion().classpath("jspecify")),
                    //language=java
                    java(
                            """
                                    import org.jspecify.annotations.Nullable;

                                    public interface Doer {
                                        @Nullable
                                        String getFile(String input);
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/934")
        @Test
        void factoryMustReturnAValueInKotlin() {
            rewriteRun(
                    //language=kotlin
                    kotlin(
                            """
                                    import org.junit.jupiter.api.DynamicTest
                                    import org.junit.jupiter.api.TestFactory

                                    class Doer {
                                        @TestFactory
                                        fun createSomeTests() : List<DynamicTest> {return listOf<DynamicTest>()}
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/934")
        @Test
        void factoryMustReturnAValueInJava() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.junit.jupiter.api.DynamicTest;
                                    import org.junit.jupiter.api.TestFactory;
                                    import java.util.List;
                                    import java.util.ArrayList;

                                    class Doer {
                                        @TestFactory
                                        List<DynamicTest> createSomeTests() {
                                            return new ArrayList<DynamicTest>();
                                        }
                                    }
                                    """
                    )
            );
        }
    }
}
