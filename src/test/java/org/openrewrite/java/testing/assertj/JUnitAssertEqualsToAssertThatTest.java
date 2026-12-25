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
import org.openrewrite.Issue;
import org.openrewrite.java.JavaParser;
import org.openrewrite.kotlin.KotlinParser;
import org.openrewrite.test.RecipeQualityValidation;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.TypeValidation;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.kotlin.Assertions.kotlin;

@SuppressWarnings({"UnnecessaryBoxing", "ExcessiveLambdaUsage"})
class JUnitAssertEqualsToAssertThatTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "junit-jupiter-api-5"))
                .recipe(new JUnitAssertEqualsToAssertThat());
    }

    @DocumentExample
    @Test
    void singleStaticMethodNoMessage() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                public class MyTest {
                                    @Test
                                    public void test() {
                                        assertEquals(1, notification());
                                    }
                                    private Integer notification() {
                                        return 1;
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.assertj.core.api.Assertions.assertThat;

                                public class MyTest {
                                    @Test
                                    public void test() {
                                        assertThat(notification()).isEqualTo(1);
                                    }
                                    private Integer notification() {
                                        return 1;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void singleStaticMethodWithMessage() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                public class MyTest {
                                    @Test
                                    public void test() {
                                        assertEquals("fred", notification(), () -> "These should be equal");
                                    }
                                    private String notification() {
                                        return "fred";
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.assertj.core.api.Assertions.assertThat;

                                public class MyTest {
                                    @Test
                                    public void test() {
                                        assertThat(notification()).as(() -> "These should be equal").isEqualTo("fred");
                                    }
                                    private String notification() {
                                        return "fred";
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void doubleCloseToWithNoMessage() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                public class MyTest {
                                    @Test
                                    public void test() {
                                        assertEquals(0.0d, notification(), 0.2d);
                                    }
                                    private Double notification() {
                                        return 0.1d;
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.assertj.core.api.Assertions.assertThat;
                                import static org.assertj.core.api.Assertions.within;

                                public class MyTest {
                                    @Test
                                    public void test() {
                                        assertThat(notification()).isCloseTo(0.0d, within(0.2d));
                                    }
                                    private Double notification() {
                                        return 0.1d;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void doubleCloseToWithMessage() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                public class MyTest {
                                    @Test
                                    public void test() {
                                        assertEquals(0.0d, notification(), 0.2d, "These should be close.");
                                    }
                                    private double notification() {
                                        return 0.1d;
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.assertj.core.api.Assertions.assertThat;
                                import static org.assertj.core.api.Assertions.within;

                                public class MyTest {
                                    @Test
                                    public void test() {
                                        assertThat(notification()).as("These should be close.").isCloseTo(0.0d, within(0.2d));
                                    }
                                    private double notification() {
                                        return 0.1d;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void doubleObjectsCloseToWithMessage() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                public class MyTest {
                                    @Test
                                    public void test() {
                                        assertEquals(Double.valueOf(0.0d), notification(), Double.valueOf(0.2d), () -> "These should be close.");
                                    }
                                    private double notification() {
                                        return Double.valueOf(0.1d);
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.assertj.core.api.Assertions.assertThat;
                                import static org.assertj.core.api.Assertions.within;

                                public class MyTest {
                                    @Test
                                    public void test() {
                                        assertThat(notification()).as(() -> "These should be close.").isCloseTo(Double.valueOf(0.0d), within(Double.valueOf(0.2d)));
                                    }
                                    private double notification() {
                                        return Double.valueOf(0.1d);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void floatCloseToWithNoMessage() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                public class MyTest {
                                    @Test
                                    public void test() {
                                        assertEquals(0.0f, notification(), 0.2f);
                                    }
                                    private Float notification() {
                                        return 0.1f;
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.assertj.core.api.Assertions.assertThat;
                                import static org.assertj.core.api.Assertions.within;

                                public class MyTest {
                                    @Test
                                    public void test() {
                                        assertThat(notification()).isCloseTo(0.0f, within(0.2f));
                                    }
                                    private Float notification() {
                                        return 0.1f;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void floatCloseToWithMessage() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                public class MyTest {
                                    @Test
                                    public void test() {
                                        assertEquals(0.0f, notification(), 0.2f, "These should be close.");
                                    }
                                    private float notification() {
                                        return 0.1f;
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.assertj.core.api.Assertions.assertThat;
                                import static org.assertj.core.api.Assertions.within;

                                public class MyTest {
                                    @Test
                                    public void test() {
                                        assertThat(notification()).as("These should be close.").isCloseTo(0.0f, within(0.2f));
                                    }
                                    private float notification() {
                                        return 0.1f;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void fullyQualifiedMethodWithMessage() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Test;
                                import java.io.File;

                                public class MyTest {
                                    @Test
                                    public void test() {
                                        org.junit.jupiter.api.Assertions.assertEquals(new File("someFile"), notification(), "These should be equal");
                                    }
                                    private File notification() {
                                        return new File("someFile");
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;
                                import java.io.File;

                                import static org.assertj.core.api.Assertions.assertThat;

                                public class MyTest {
                                    @Test
                                    public void test() {
                                        assertThat(notification()).as("These should be equal").isEqualTo(new File("someFile"));
                                    }
                                    private File notification() {
                                        return new File("someFile");
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/479")
    @Test
    void customClassFromAnotherFile() {
        //language=java
        rewriteRun(
                // The template's parser sees neither this file's imports' classes nor other files, with or without
                // .contextSensitive(), so the method type of isEqualTo(..) stays missing for a class declared elsewhere
                spec -> spec.recipeQualityValidation(RecipeQualityValidation.all().types(TypeValidation.all().methodInvocations(false))),
                java(
                        """
                                package a;
                                public class Foo {}
                                """
                ),
                java(
                        """
                                import a.Foo;
                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                class T {
                                    void t(Foo foo) {
                                        assertEquals(new Foo(), foo);
                                    }
                                }
                                """,
                        """
                                import a.Foo;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class T {
                                    void t(Foo foo) {
                                        assertThat(foo).isEqualTo(new Foo());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void typeVariableArguments() {
        //language=java
        rewriteRun(
                java(
                        """
                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                class T {
                                    <V> void check(V expected, V actual) {
                                        assertEquals(expected, actual);
                                    }
                                }
                                """,
                        """
                                import static org.assertj.core.api.Assertions.assertThat;

                                class T {
                                    <V> void check(V expected, V actual) {
                                        assertThat(actual).isEqualTo(expected);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void shouldImportWhenCustomClassIsUsed() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Assertions;
                                import org.junit.jupiter.api.Test;

                                class ATest {
                                    @Test
                                    void testEquals() {
                                        Assertions.assertEquals(new OwnClass(), new OwnClass());
                                    }

                                    public record OwnClass(String a) {
                                        public OwnClass() {this("1");}
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class ATest {
                                    @Test
                                    void testEquals() {
                                        assertThat(new OwnClass()).isEqualTo(new OwnClass());
                                    }

                                    public record OwnClass(String a) {
                                        public OwnClass() {this("1");}
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void assertEqualsWithObjectReturnType() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                public class MyTest {
                                    @Test
                                    public void test() {
                                        assertEquals("expected", getObject());
                                    }
                                    private Object getObject() {
                                        return "expected";
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.assertj.core.api.Assertions.assertThat;

                                public class MyTest {
                                    @Test
                                    public void test() {
                                        assertThat(getObject()).isEqualTo("expected");
                                    }
                                    private Object getObject() {
                                        return "expected";
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void floatWithIntegerLiteralDelta() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Assertions;
                                import org.junit.jupiter.api.Test;

                                public class MyTest {
                                    @Test
                                    public void test() {
                                        Assertions.assertEquals(7f, getHeight(), 0);
                                    }
                                    private float getHeight() {
                                        return 7f;
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.assertj.core.api.Assertions.assertThat;
                                import static org.assertj.core.api.Assertions.within;

                                public class MyTest {
                                    @Test
                                    public void test() {
                                        assertThat(getHeight()).isCloseTo(7f, within((float) 0));
                                    }
                                    private float getHeight() {
                                        return 7f;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void longActualWithDoubleDelta() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                public class MyTest {
                                    @Test
                                    public void test() {
                                        assertEquals(50L, getSummation(), 0.0);
                                    }
                                    private long getSummation() {
                                        return 50L;
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.assertj.core.api.Assertions.assertThat;

                                public class MyTest {
                                    @Test
                                    public void test() {
                                        assertThat(getSummation()).isEqualTo(50L);
                                    }
                                    private long getSummation() {
                                        return 50L;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void integralActualKeepsNonZeroDelta() {
        //language=java
        rewriteRun(
                java(
                        """
                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                class MyTest {
                                    void test(long elapsed, int count, int offset) {
                                        assertEquals(100, elapsed, 10);
                                        assertEquals(100, elapsed, 10, "Took too long");
                                        assertEquals(1.5, count, 0.5);
                                        assertEquals(5, count + offset, 1.0);
                                    }
                                }
                                """,
                        """
                                import static org.assertj.core.api.Assertions.assertThat;
                                import static org.assertj.core.api.Assertions.within;

                                class MyTest {
                                    void test(long elapsed, int count, int offset) {
                                        assertThat((float) elapsed).isCloseTo(100, within((float) 10));
                                        assertThat((float) elapsed).as("Took too long").isCloseTo(100, within((float) 10));
                                        assertThat((double) count).isCloseTo(1.5, within(0.5));
                                        assertThat((double) (count + offset)).isCloseTo(5, within(1.0));
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/492")
    @Test
    void nullArgumentAssertedOnNonNullArgument() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                public class MyTest {
                                    @Test
                                    public void test() {
                                        assertEquals(notification(), null);
                                        assertEquals(notification(), null, "These should be equal");
                                    }
                                    private String notification() {
                                        return "joe";
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.assertj.core.api.Assertions.assertThat;

                                public class MyTest {
                                    @Test
                                    public void test() {
                                        assertThat(notification()).isEqualTo(null);
                                        assertThat(notification()).as("These should be equal").isEqualTo(null);
                                    }
                                    private String notification() {
                                        return "joe";
                                    }
                                }
                                """
                )
        );
    }

    @Nested
    class NoChange {

        @Test
        void kotlinAfterOtherStatementsUnchanged() {
            rewriteRun(
                    spec -> spec.parser(KotlinParser.builder()
                            .classpathFromResources(new InMemoryExecutionContext(), "junit-jupiter-api-5")),
                    //language=kotlin
                    kotlin(
                            """
                                    import org.junit.jupiter.api.Assertions.assertEquals
                                    import org.junit.jupiter.api.Test
                                    import java.util.concurrent.atomic.AtomicInteger

                                    class GateClientTest {
                                        @Test
                                        fun `a save that times out is sent again`() {
                                            val posts = AtomicInteger(2)
                                            val refreshed = "A-NEW"
                                            assertEquals(2, posts.get())
                                            assertEquals(listOf("python3", "python"), listOf("python3", "python"))
                                            assertEquals(0, emptyList<String>().size)
                                            assertEquals("A-NEW", refreshed)
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void kotlinSingleStatementUnchanged() {
            rewriteRun(
                    spec -> spec.parser(KotlinParser.builder()
                            .classpathFromResources(new InMemoryExecutionContext(), "junit-jupiter-api-5")),
                    //language=kotlin
                    kotlin(
                            """
                                    import org.junit.jupiter.api.Assertions.assertEquals
                                    import org.junit.jupiter.api.Test
                                    import java.util.concurrent.atomic.AtomicInteger

                                    class GateClientTest {
                                        private val posts = AtomicInteger(2)

                                        @Test
                                        fun `a save that times out is sent again`() {
                                            assertEquals(2, posts.get())
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void kotlinTrailingCommaUnchanged() {
            rewriteRun(
                    spec -> spec.parser(KotlinParser.builder()
                            .classpathFromResources(new InMemoryExecutionContext(), "junit-jupiter-api-5")),
                    //language=kotlin
                    kotlin(
                            """
                                    import org.junit.jupiter.api.Assertions.assertEquals
                                    import org.junit.jupiter.api.Test

                                    class LiveIndexTest {
                                        @Test
                                        fun `augmentLiveIndex merges them`() {
                                            val result = mapOf("all" to mapOf("clean-all" to "uuid-clean-all"))
                                            assertEquals(
                                                mapOf("clean-all" to "uuid-clean-all"),
                                                result["all"],
                                                "must resolve the pass-2-only `all` application's live UUIDs",
                                            )
                                        }
                                    }
                                    """
                    )
            );
        }
    }
}
