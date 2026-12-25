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
package org.openrewrite.java.testing.testng;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class TestNgAssertThrowsToAssertThatTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "testng-7"))
                .recipe(new TestNgAssertThrowsToAssertThat());
    }

    @DocumentExample
    @Test
    void assertThrowsWithType() {
        rewriteRun(
                //language=java
                java(
                        """
                                import static org.testng.Assert.assertThrows;

                                class Test {
                                    void test() {
                                        assertThrows(RuntimeException.class, () -> {
                                            throw new RuntimeException();
                                        });
                                    }
                                }
                                """,
                        """
                                import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

                                class Test {
                                    void test() {
                                        assertThatExceptionOfType(RuntimeException.class).isThrownBy(() -> {
                                            throw new RuntimeException();
                                        });
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void assertThrowsWithoutType() {
        rewriteRun(
                //language=java
                java(
                        """
                                import static org.testng.Assert.assertThrows;

                                class Test {
                                    void test() {
                                        assertThrows(() -> {
                                            throw new RuntimeException();
                                        });
                                    }
                                }
                                """,
                        """
                                import static org.assertj.core.api.Assertions.assertThatThrownBy;

                                class Test {
                                    void test() {
                                        assertThatThrownBy(() -> {
                                            throw new RuntimeException();
                                        });
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void expectThrowsReturnsActual() {
        rewriteRun(
                //language=java
                java(
                        """
                                import static org.testng.Assert.expectThrows;

                                class Test {
                                    void test() {
                                        RuntimeException e = expectThrows(RuntimeException.class, () -> {
                                            throw new RuntimeException();
                                        });
                                    }
                                }
                                """,
                        """
                                import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

                                class Test {
                                    void test() {
                                        RuntimeException e = assertThatExceptionOfType(RuntimeException.class).isThrownBy(() -> {
                                            throw new RuntimeException();
                                        }).actual();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void assertThrowsWithMessage() {
        rewriteRun(
                //language=java
                java(
                        """
                                import static org.testng.Assert.assertThrows;

                                class Test {
                                    void test() {
                                        assertThrows("should throw", IllegalStateException.class, () -> {
                                            throw new IllegalStateException();
                                        });
                                    }
                                }
                                """,
                        """
                                import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

                                class Test {
                                    void test() {
                                        assertThatExceptionOfType(IllegalStateException.class).as("should throw").isThrownBy(() -> {
                                            throw new IllegalStateException();
                                        });
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void expectThrowsWithMessageReturnsActual() {
        rewriteRun(
                //language=java
                java(
                        """
                                import static org.testng.Assert.expectThrows;

                                class Test {
                                    void test() {
                                        IllegalStateException e = expectThrows("should throw", IllegalStateException.class, () -> {
                                            throw new IllegalStateException();
                                        });
                                    }
                                }
                                """,
                        """
                                import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

                                class Test {
                                    void test() {
                                        IllegalStateException e = assertThatExceptionOfType(IllegalStateException.class).as("should throw").isThrownBy(() -> {
                                            throw new IllegalStateException();
                                        }).actual();
                                    }
                                }
                                """
                )
        );
    }
}
