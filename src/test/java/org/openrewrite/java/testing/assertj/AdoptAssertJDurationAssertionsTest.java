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
package org.openrewrite.java.testing.assertj;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class AdoptAssertJDurationAssertionsTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .recipe(new AdoptAssertJDurationAssertions())
                .parser(JavaParser.fromJavaVersion()
                        .logCompilationWarningsAndErrors(true)
                        .classpathFromResources(new InMemoryExecutionContext(), "assertj-core-3"));
    }

    @DocumentExample
    @Test
    void getSecondsToHasSeconds() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.time.Duration;
                                import java.time.temporal.Temporal;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class Foo {
                                    void testMethod(Temporal timestampA, Temporal timestampB) {
                                        assertThat(Duration.between(timestampA, timestampB).getSeconds()).isEqualTo(1);
                                    }
                                }
                                """,
                        """
                                import java.time.Duration;
                                import java.time.temporal.Temporal;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class Foo {
                                    void testMethod(Temporal timestampA, Temporal timestampB) {
                                        assertThat(Duration.between(timestampA, timestampB)).hasSeconds(1);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void fullyQualifiedAssertThat() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.time.Duration;

                                class Foo {
                                    void testMethod(Duration duration) {
                                        org.assertj.core.api.Assertions.assertThat(duration.getSeconds()).isEqualTo(1);
                                    }
                                }
                                """,
                        """
                                import java.time.Duration;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class Foo {
                                    void testMethod(Duration duration) {
                                        assertThat(duration).hasSeconds(1);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void isEqualToZeroToIsZero() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.time.Duration;
                                import java.time.temporal.Temporal;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class Foo {
                                    void testMethod(Temporal timestampA, Temporal timestampB) {
                                        assertThat(Duration.between(timestampA, timestampB).getNano()).isEqualTo(0);
                                    }
                                }
                                """,
                        """
                                import java.time.Duration;
                                import java.time.temporal.Temporal;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class Foo {
                                    void testMethod(Temporal timestampA, Temporal timestampB) {
                                        assertThat(Duration.between(timestampA, timestampB).getNano()).isZero();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void isEqualToVariable() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.time.Duration;
                                import java.time.temporal.Temporal;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class Foo {
                                    void testMethod(Temporal timestampA, Temporal timestampB) {
                                        int zero = 0;
                                        assertThat(Duration.between(timestampA, timestampB).getSeconds()).isEqualTo(zero);
                                    }
                                }
                                """,
                        """
                                import java.time.Duration;
                                import java.time.temporal.Temporal;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class Foo {
                                    void testMethod(Temporal timestampA, Temporal timestampB) {
                                        int zero = 0;
                                        assertThat(Duration.between(timestampA, timestampB)).hasSeconds(zero);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void isGreaterThanZeroToIsPositive() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.time.Duration;
                                import java.time.temporal.Temporal;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class Foo {
                                    void testMethod(Temporal timestampA, Temporal timestampB) {
                                        assertThat(Duration.between(timestampA, timestampB).getSeconds()).isGreaterThan(0);
                                    }
                                }
                                """,
                        """
                                import java.time.Duration;
                                import java.time.temporal.Temporal;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class Foo {
                                    void testMethod(Temporal timestampA, Temporal timestampB) {
                                        assertThat(Duration.between(timestampA, timestampB).getSeconds()).isPositive();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void isLessThanZeroToIsNegative() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.time.Duration;
                                import java.time.temporal.Temporal;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class Foo {
                                    void testMethod(Temporal timestampA, Temporal timestampB) {
                                        assertThat(Duration.between(timestampA, timestampB).getSeconds()).isLessThan(0);
                                    }
                                }
                                """,
                        """
                                import java.time.Duration;
                                import java.time.temporal.Temporal;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class Foo {
                                    void testMethod(Temporal timestampA, Temporal timestampB) {
                                        assertThat(Duration.between(timestampA, timestampB).getSeconds()).isNegative();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void shouldRetainAsDescription() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.time.Duration;
                                import java.time.temporal.Temporal;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class Foo {
                                    void testMethod(Temporal timestampA, Temporal timestampB) {
                                        assertThat(Duration.between(timestampA, timestampB).getSeconds()).as("description").isEqualTo(1);
                                    }
                                }
                                """,
                        """
                                import java.time.Duration;
                                import java.time.temporal.Temporal;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class Foo {
                                    void testMethod(Temporal timestampA, Temporal timestampB) {
                                        assertThat(Duration.between(timestampA, timestampB)).as("description").hasSeconds(1);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void shouldRetainWhiteSpace() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.time.Duration;
                                import java.time.temporal.Temporal;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class Foo {
                                    void testMethod(Temporal timestampA, Temporal timestampB) {
                                        assertThat(Duration.between(timestampA, timestampB).getSeconds())
                                          .isEqualTo(1);
                                    }
                                }
                                """,
                        """
                                import java.time.Duration;
                                import java.time.temporal.Temporal;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class Foo {
                                    void testMethod(Temporal timestampA, Temporal timestampB) {
                                        assertThat(Duration.between(timestampA, timestampB))
                                          .hasSeconds(1);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void isGreaterThanZeroOnDurationVariableToIsPositive() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.time.Duration;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class Foo {
                                    void testMethod(Duration duration) {
                                        assertThat(duration.getSeconds()).isGreaterThan(0);
                                        assertThat(duration.getSeconds()).isLessThan(0);
                                        assertThat(duration.getSeconds()).isEqualTo(0);
                                    }
                                }
                                """,
                        """
                                import java.time.Duration;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class Foo {
                                    void testMethod(Duration duration) {
                                        assertThat(duration.getSeconds()).isPositive();
                                        assertThat(duration.getSeconds()).isNegative();
                                        assertThat(duration.getSeconds()).isZero();
                                    }
                                }
                                """
                )
        );
    }

    @Nested
    class NoChange {

        @Test
        void keepDurationUnits() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import java.time.Duration;

                                    import static org.assertj.core.api.Assertions.assertThat;

                                    class Foo {
                                        void testMethod(Duration time) {
                                            assertThat(time).hasNanos(6000000L);
                                            assertThat(time).hasMillis(5000);
                                            assertThat(time).hasSeconds(600);
                                            assertThat(time).hasMinutes(120);
                                            assertThat(time).hasHours(24 * 2);
                                            assertThat(time).hasMillis(0);
                                            assertThat(time).hasNanos(4_000_000_000_000L);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void doNotConvertComparisonsToEquality() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import java.time.Duration;

                                    import static org.assertj.core.api.Assertions.assertThat;

                                    class Foo {
                                        void testMethod(Duration duration) {
                                            assertThat(duration.getSeconds()).isGreaterThan(5);
                                            assertThat(duration.getSeconds()).isLessThan(5);
                                            assertThat(duration.getSeconds()).as("description").isGreaterThan(5);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void doNotConvertNanoOfSecondToHasNanos() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import java.time.Duration;

                                    import static org.assertj.core.api.Assertions.assertThat;

                                    class Foo {
                                        void testMethod(Duration duration) {
                                            assertThat(duration.getNano()).isEqualTo(1);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void shouldNotMatchUnrelatedToDurations() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import static org.assertj.core.api.Assertions.assertThat;

                                    class Foo {
                                        void testMethod() {
                                            assertThat(bar()).isEqualTo(0);
                                        }
                                        int bar() {
                                            return 0;
                                        }
                                    }
                                    """
                    )
            );
        }
    }
}
