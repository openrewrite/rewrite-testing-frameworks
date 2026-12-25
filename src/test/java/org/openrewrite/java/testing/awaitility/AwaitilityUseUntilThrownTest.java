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

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.kotlin.KotlinParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.kotlin.Assertions.kotlin;

class AwaitilityUseUntilThrownTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(),
                        "awaitility-4",
                        "assertj-core-3"))
                .parser(KotlinParser.builder().classpathFromResources(new InMemoryExecutionContext(),
                        "awaitility-4",
                        "assertj-core-3"))
                .recipe(new AwaitilityUseUntilThrown());
    }

    @DocumentExample
    @Test
    void isInstanceOfToUntilThrown() {
        rewriteRun(
                //language=java
                java(
                        """
                                import static org.assertj.core.api.Assertions.assertThatThrownBy;
                                import static org.awaitility.Awaitility.await;

                                class A {
                                    void test() {
                                        await().untilAsserted(() -> assertThatThrownBy(() -> run()).isInstanceOf(IllegalStateException.class));
                                    }
                                    void run() {
                                    }
                                }
                                """,
                        """
                                import static org.awaitility.Awaitility.await;

                                class A {
                                    void test() {
                                        await().untilThrown(() -> run(), IllegalStateException.class);
                                    }
                                    void run() {
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void isExactlyInstanceOfToUntilThrownExactly() {
        rewriteRun(
                //language=java
                java(
                        """
                                import static org.assertj.core.api.Assertions.assertThatThrownBy;
                                import static org.awaitility.Awaitility.await;

                                class A {
                                    void test() {
                                        await().untilAsserted(() -> assertThatThrownBy(() -> run()).isExactlyInstanceOf(IllegalStateException.class));
                                    }
                                    void run() {
                                    }
                                }
                                """,
                        """
                                import static org.awaitility.Awaitility.await;

                                class A {
                                    void test() {
                                        await().untilThrownExactly(() -> run(), IllegalStateException.class);
                                    }
                                    void run() {
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void assertionsForClassTypes() {
        rewriteRun(
                //language=java
                java(
                        """
                                import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;
                                import static org.awaitility.Awaitility.await;

                                class A {
                                    void test() {
                                        await().untilAsserted(() -> assertThatThrownBy(() -> run()).isInstanceOf(IllegalStateException.class));
                                    }
                                    void run() {
                                    }
                                }
                                """,
                        """
                                import static org.awaitility.Awaitility.await;

                                class A {
                                    void test() {
                                        await().untilThrown(() -> run(), IllegalStateException.class);
                                    }
                                    void run() {
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void qualifiedCallInBlockLambdas() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.assertj.core.api.Assertions;

                                import static org.awaitility.Awaitility.await;

                                class A {
                                    void test() {
                                        await().untilAsserted(() -> {
                                            Assertions.assertThatThrownBy(() -> {
                                                run();
                                            }).isInstanceOf(IllegalStateException.class);
                                        });
                                    }
                                    void run() {
                                    }
                                }
                                """,
                        """
                                import static org.awaitility.Awaitility.await;

                                class A {
                                    void test() {
                                        await().untilThrown(() -> {
                                            run();
                                        }, IllegalStateException.class);
                                    }
                                    void run() {
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void kotlinSource() {
        rewriteRun(
                //language=kotlin
                kotlin(
                        """
                                import org.assertj.core.api.Assertions.assertThatThrownBy
                                import org.awaitility.Awaitility.await

                                class A {
                                    fun test() {
                                        await().untilAsserted { assertThatThrownBy { run() }.isInstanceOf(IllegalStateException::class.java) }
                                    }
                                    fun run() {
                                    }
                                }
                                """,
                        """
                                import org.awaitility.Awaitility.await

                                class A {
                                    fun test() {
                                        await().untilThrown({ run() }, IllegalStateException::class.java)
                                    }
                                    fun run() {
                                    }
                                }
                                """
                )
        );
    }

    @Nested
    class NoChange {
        @Test
        void leavesFurtherChainedAssertions() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import static org.assertj.core.api.Assertions.assertThatThrownBy;
                                    import static org.awaitility.Awaitility.await;

                                    class A {
                                        void test() {
                                            await().untilAsserted(() -> assertThatThrownBy(() -> run()).isInstanceOf(IllegalStateException.class).hasMessage("boom"));
                                        }
                                        void run() {
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void keepsAssertionDescription() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import static org.assertj.core.api.Assertions.assertThatThrownBy;
                                    import static org.awaitility.Awaitility.await;

                                    class A {
                                        void test() {
                                            await().untilAsserted(() -> assertThatThrownBy(() -> run(), "while %s", "running").isInstanceOf(IllegalStateException.class));
                                        }
                                        void run() {
                                        }
                                    }
                                    """
                    )
            );
        }
    }
}
