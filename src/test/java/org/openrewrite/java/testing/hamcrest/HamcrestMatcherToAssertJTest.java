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
package org.openrewrite.java.testing.hamcrest;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.Issue;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.java.Assertions.java;

class HamcrestMatcherToAssertJTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(),
                                "junit-jupiter-api-5",
                                "hamcrest-3",
                                "assertj-core-3"));
    }

    @Nested
    class DoNotConvert {
        @Test
        void notMatcher() {
            rewriteRun(
                    spec -> spec.recipe(new HamcrestMatcherToAssertJ("not", "isNotEqualTo", null)),
                    //language=java
                    java(
                            """
                                    import org.junit.jupiter.api.Test;
                                    import static org.hamcrest.MatcherAssert.assertThat;
                                    import static org.hamcrest.Matchers.not;
                                    import static org.hamcrest.Matchers.containsString;

                                    class ATest {
                                        @Test
                                        void test() {
                                            String str1 = "Hello world!";
                                            String str2 = "Hello world!";
                                            assertThat(str1, not(containsString(str2)));
                                        }
                                    }
                                    """
                    ));
        }

        @Test
        void isMatcher() {
            rewriteRun(
                    spec -> spec.recipe(new HamcrestMatcherToAssertJ("is", "isEqualTo", null)),
                    //language=java
                    java(
                            """
                                    import org.junit.jupiter.api.Test;
                                    import static org.hamcrest.MatcherAssert.assertThat;
                                    import static org.hamcrest.Matchers.is;
                                    import static org.hamcrest.Matchers.equalTo;

                                    class ATest {
                                        @Test
                                        void test() {
                                            String str1 = "Hello world!";
                                            String str2 = "Hello world!";
                                            assertThat(str1, is(equalTo(str2)));
                                        }
                                    }
                                    """
                    ));
        }

        @Test
        void anyOfVarargsMatcher() {
            rewriteRun(
                    spec -> spec.recipe(new HamcrestMatcherToAssertJ("is", "isEqualTo", null)),
                    //language=java
                    java(
                            """
                                    import org.junit.jupiter.api.Test;
                                    import static org.hamcrest.MatcherAssert.assertThat;
                                    import static org.hamcrest.Matchers.anyOf;
                                    import static org.hamcrest.Matchers.equalTo;

                                    class ATest {
                                        @Test
                                        void test() {
                                            String str1 = "Hello world!";
                                            String str2 = "Hello world!";
                                            assertThat(str1, anyOf(equalTo(str2)));
                                        }
                                    }
                                    """
                    ));
        }

        @Test
        void anyOfIterableMatcher() {
            rewriteRun(
                    spec -> spec.recipe(new HamcrestMatcherToAssertJ("is", "isEqualTo", null)),
                    //language=java
                    java(
                            """
                                    import java.util.List;
                                    import org.junit.jupiter.api.Test;
                                    import static org.hamcrest.MatcherAssert.assertThat;
                                    import static org.hamcrest.Matchers.anyOf;
                                    import static org.hamcrest.Matchers.equalTo;

                                    class ATest {
                                        @Test
                                        void test() {
                                            String str1 = "Hello world!";
                                            String str2 = "Hello world!";
                                            assertThat(str1, anyOf(List.of(equalTo(str2))));
                                        }
                                    }
                                    """
                    ));
        }

        @Test
        void containsInAnyOrderWithObjectArray() {
            rewriteRun(
                    spec -> spec.recipe(new HamcrestMatcherToAssertJ("containsInAnyOrder", "containsExactlyInAnyOrder", null)),
                    //language=java
                    java(
                            """
                                    import java.util.List;
                                    import static org.hamcrest.MatcherAssert.assertThat;
                                    import static org.hamcrest.Matchers.containsInAnyOrder;

                                    class ATest {
                                        void test(List<String> list, List<String> states) {
                                            assertThat(list, containsInAnyOrder(states.toArray()));
                                        }
                                    }
                                    """
                    ));
        }

        @Test
        void containsVarargsMatchers() {
            rewriteRun(
                    spec -> spec.recipe(new HamcrestMatcherToAssertJ("contains", "containsExactly", null)),
                    //language=java
                    java(
                            """
                                    import java.util.List;
                                    import static org.hamcrest.MatcherAssert.assertThat;
                                    import static org.hamcrest.Matchers.contains;
                                    import static org.hamcrest.Matchers.equalTo;
                                    import static org.hamcrest.Matchers.startsWith;

                                    class ATest {
                                        void test(List<String> list) {
                                            assertThat(list, contains(equalTo("a"), startsWith("b")));
                                            assertThat("reason", list, contains(equalTo("a"), startsWith("b")));
                                        }
                                    }
                                    """
                    ));
        }

        @Test
        void containsListOfMatchers() {
            rewriteRun(
                    spec -> spec.recipe(new HamcrestMatcherToAssertJ("contains", "containsExactly", null)),
                    //language=java
                    java(
                            """
                                    import java.util.List;
                                    import org.hamcrest.Matcher;
                                    import static org.hamcrest.MatcherAssert.assertThat;
                                    import static org.hamcrest.Matchers.contains;

                                    class ATest {
                                        void test(List<String> list, List<Matcher<? super String>> matchers) {
                                            assertThat(list, contains(matchers));
                                        }
                                    }
                                    """
                    ));
        }

        @Test
        void arrayContainingMatchers() {
            rewriteRun(
                    spec -> spec.recipe(new HamcrestMatcherToAssertJ("arrayContaining", "containsExactly", null)),
                    //language=java
                    java(
                            """
                                    import static org.hamcrest.MatcherAssert.assertThat;
                                    import static org.hamcrest.Matchers.arrayContaining;
                                    import static org.hamcrest.Matchers.equalTo;

                                    class ATest {
                                        void test(String[] array) {
                                            assertThat(array, arrayContaining(equalTo("a"), equalTo("b")));
                                        }
                                    }
                                    """
                    ));
        }

        @Test
        void hasEntryMatchers() {
            rewriteRun(
                    spec -> spec.recipe(new HamcrestMatcherToAssertJ("hasEntry", "containsEntry", null)),
                    //language=java
                    java(
                            """
                                    import java.util.Map;
                                    import static org.hamcrest.MatcherAssert.assertThat;
                                    import static org.hamcrest.Matchers.equalTo;
                                    import static org.hamcrest.Matchers.hasEntry;

                                    class ATest {
                                        void test(Map<String, String> map) {
                                            assertThat(map, hasEntry(equalTo("a"), equalTo("b")));
                                        }
                                    }
                                    """
                    ));
        }
    }

    @Nested
    class NoArgument {
        @Test
        void isEmpty() {
            rewriteRun(
                    spec -> spec.recipe(new HamcrestMatcherToAssertJ("isEmptyString", "isEmpty", null)),
                    //language=java
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.hamcrest.MatcherAssert.assertThat;
                                    import static org.hamcrest.Matchers.isEmptyString;

                                    class ATest {
                                        @Test
                                        void test() {
                                            String str1 = "Hello world!";
                                            assertThat(str1, isEmptyString());
                                        }
                                    }
                                    """,
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.assertj.core.api.Assertions.assertThat;

                                    class ATest {
                                        @Test
                                        void test() {
                                            String str1 = "Hello world!";
                                            assertThat(str1).isEmpty();
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void coreMatchers() {
            rewriteRun(
                    spec -> spec.recipe(new HamcrestMatcherToAssertJ("startsWith", "startsWith", null)),
                    //language=java
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.hamcrest.MatcherAssert.assertThat;
                                    import static org.hamcrest.CoreMatchers.startsWith;

                                    class ATest {
                                        @Test
                                        void test() {
                                            String str1 = "Hello world!";
                                            assertThat(str1, startsWith("Hello"));
                                        }
                                    }
                                    """,
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.assertj.core.api.Assertions.assertThat;

                                    class ATest {
                                        @Test
                                        void test() {
                                            String str1 = "Hello world!";
                                            assertThat(str1).startsWith("Hello");
                                        }
                                    }
                                    """
                    )
            );
        }
    }

    @Nested
    class TwoArguments {
        @DocumentExample
        @Test
        void equalToString() {
            rewriteRun(
                    spec -> spec.recipe(new HamcrestMatcherToAssertJ("equalTo", "isEqualTo", null)),
                    //language=java
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.hamcrest.MatcherAssert.assertThat;
                                    import static org.hamcrest.Matchers.equalTo;

                                    class ATest {
                                        @Test
                                        void test() {
                                            String str1 = "Hello world!";
                                            String str2 = "Hello world!";
                                            assertThat(str1, equalTo(str2));
                                        }
                                    }
                                    """,
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.assertj.core.api.Assertions.assertThat;

                                    class ATest {
                                        @Test
                                        void test() {
                                            String str1 = "Hello world!";
                                            String str2 = "Hello world!";
                                            assertThat(str1).isEqualTo(str2);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void equalToStringLiteral() {
            rewriteRun(
                    spec -> spec.recipe(new HamcrestMatcherToAssertJ("equalTo", "isEqualTo", null)),
                    //language=java
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.hamcrest.MatcherAssert.assertThat;
                                    import static org.hamcrest.Matchers.equalTo;

                                    class ATest {
                                        @Test
                                        void test() {
                                            String str1 = "Hello world!";
                                            assertThat(str1, equalTo("Hello world!"));
                                        }
                                    }
                                    """,
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.assertj.core.api.Assertions.assertThat;

                                    class ATest {
                                        @Test
                                        void test() {
                                            String str1 = "Hello world!";
                                            assertThat(str1).isEqualTo("Hello world!");
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void equalToObject() {
            rewriteRun(
                    spec -> spec.recipe(new HamcrestMatcherToAssertJ("equalTo", "isEqualTo", null)),
                    //language=java
                    java(
                            """
                                    class Biscuit {
                                        String name;
                                        Biscuit(String name) {
                                            this.name = name;
                                        }
                                    }
                                    """
                    ),
                    //language=java
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.hamcrest.MatcherAssert.assertThat;
                                    import static org.hamcrest.Matchers.equalTo;

                                    class ATest {
                                        @Test
                                        void test() {
                                            Biscuit theBiscuit = new Biscuit("Ginger");
                                            Biscuit myBiscuit = new Biscuit("Ginger");
                                            assertThat(theBiscuit, equalTo(myBiscuit));
                                        }
                                    }
                                    """,
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.assertj.core.api.Assertions.assertThat;

                                    class ATest {
                                        @Test
                                        void test() {
                                            Biscuit theBiscuit = new Biscuit("Ginger");
                                            Biscuit myBiscuit = new Biscuit("Ginger");
                                            assertThat(theBiscuit).isEqualTo(myBiscuit);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void lessThanNumber() {
            rewriteRun(
                    spec -> spec.recipe(new HamcrestMatcherToAssertJ("lessThan", "isLessThan", null)),
                    //language=java
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.hamcrest.MatcherAssert.assertThat;
                                    import static org.hamcrest.Matchers.lessThan;

                                    class ATest {
                                        @Test
                                        void test() {
                                            int intA = 1;
                                            int intB = 1;
                                            assertThat(intA, lessThan(intB));
                                        }
                                    }
                                    """,
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.assertj.core.api.Assertions.assertThat;

                                    class ATest {
                                        @Test
                                        void test() {
                                            int intA = 1;
                                            int intB = 1;
                                            assertThat(intA).isLessThan(intB);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void containsInAnyOrderWithArray() {
            rewriteRun(
                    spec -> spec.recipe(new HamcrestMatcherToAssertJ("containsInAnyOrder", "containsExactlyInAnyOrder", null)),
                    //language=java
                    java(
                            """
                                    import java.util.List;
                                    import static org.hamcrest.MatcherAssert.assertThat;
                                    import static org.hamcrest.Matchers.containsInAnyOrder;

                                    class ATest {
                                        void test(List<String> list, List<String> states) {
                                            assertThat(list, containsInAnyOrder(states.toArray(new String[0])));
                                        }
                                    }
                                    """,
                            """
                                    import java.util.List;

                                    import static org.assertj.core.api.Assertions.assertThat;

                                    class ATest {
                                        void test(List<String> list, List<String> states) {
                                            assertThat(list).containsExactlyInAnyOrder(states.toArray(new String[0]));
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void closeToTest() {
            rewriteRun(
                    spec -> spec.recipe(new HamcrestMatcherToAssertJ("closeTo", "isCloseTo", null)),
                    //language=java
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.hamcrest.MatcherAssert.assertThat;
                                    import static org.hamcrest.Matchers.closeTo;

                                    class ATest {
                                        @Test
                                        void replaceCloseTo() {
                                            assertThat(1.0, closeTo(2.0, 1.0));
                                        }
                                    }
                                    """,
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.assertj.core.api.Assertions.assertThat;
                                    import static org.assertj.core.api.Assertions.within;

                                    class ATest {
                                        @Test
                                        void replaceCloseTo() {
                                            assertThat(1.0).isCloseTo(2.0, within(1.0));
                                        }
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/861")
        @Test
        void closeToWithIntTolerance() {
            rewriteRun(
                    spec -> spec.recipe(new HamcrestMatcherToAssertJ("closeTo", "isCloseTo", null)),
                    //language=java
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.hamcrest.MatcherAssert.assertThat;
                                    import static org.hamcrest.Matchers.closeTo;

                                    class ATest {
                                        @Test
                                        void replaceCloseTo() {
                                            assertThat(123.123, closeTo(123.123, 1));
                                        }
                                    }
                                    """,
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.assertj.core.api.Assertions.assertThat;
                                    import static org.assertj.core.api.Assertions.within;

                                    class ATest {
                                        @Test
                                        void replaceCloseTo() {
                                            assertThat(123.123).isCloseTo(123.123, within((double) 1));
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void closeToWorksWithBigDecimal() {
            rewriteRun(
                    spec -> spec.recipe(new HamcrestMatcherToAssertJ("closeTo", "isCloseTo", null)),
                    //language=java
                    java(
                            """
                                    import org.junit.jupiter.api.Test;
                                    import java.math.BigDecimal;

                                    import static org.hamcrest.MatcherAssert.assertThat;
                                    import static org.hamcrest.Matchers.closeTo;

                                    class ATest {
                                        @Test
                                        void replaceCloseTo() {
                                            BigDecimal x = new BigDecimal("1.000005");
                                            BigDecimal y = new BigDecimal("2.0");
                                            BigDecimal z = new BigDecimal("0.0005");
                                            assertThat(x, closeTo(y, z));
                                        }
                                    }
                                    """,
                            """
                                    import org.junit.jupiter.api.Test;
                                    import java.math.BigDecimal;

                                    import static org.assertj.core.api.Assertions.assertThat;
                                    import static org.assertj.core.api.Assertions.within;

                                    class ATest {
                                        @Test
                                        void replaceCloseTo() {
                                            BigDecimal x = new BigDecimal("1.000005");
                                            BigDecimal y = new BigDecimal("2.0");
                                            BigDecimal z = new BigDecimal("0.0005");
                                            assertThat(x).isCloseTo(y, within(z));
                                        }
                                    }
                                    """
                    )
            );
        }
    }

    @Nested
    class ThreeArguments {
        @Test
        void reasonAsLiteral() {
            rewriteRun(
                    spec -> spec.recipe(new HamcrestMatcherToAssertJ("equalTo", "isEqualTo", null)),
                    //language=java
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.hamcrest.MatcherAssert.assertThat;
                                    import static org.hamcrest.Matchers.equalTo;

                                    class ATest {
                                        @Test
                                        void test() {
                                            String str1 = "Hello world!";
                                            String str2 = "Hello world!";
                                            assertThat("Should match", str1, equalTo(str2));
                                        }
                                    }
                                    """,
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.assertj.core.api.Assertions.assertThat;

                                    class ATest {
                                        @Test
                                        void test() {
                                            String str1 = "Hello world!";
                                            String str2 = "Hello world!";
                                            assertThat(str1).as("Should match").isEqualTo(str2);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void reasonAsMethodCall() {
            rewriteRun(
                    spec -> spec.recipe(new HamcrestMatcherToAssertJ("equalTo", "isEqualTo", null)),
                    //language=java
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.hamcrest.MatcherAssert.assertThat;
                                    import static org.hamcrest.Matchers.equalTo;

                                    class ATest {
                                        @Test
                                        void test() {
                                            String str1 = "Hello world!";
                                            String str2 = "Hello world!";
                                            assertThat(reason(), str1, equalTo(str2));
                                        }

                                        String reason() {
                                            return "Should match";
                                        }
                                    }
                                    """,
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.assertj.core.api.Assertions.assertThat;

                                    class ATest {
                                        @Test
                                        void test() {
                                            String str1 = "Hello world!";
                                            String str2 = "Hello world!";
                                            assertThat(str1).as(reason()).isEqualTo(str2);
                                        }

                                        String reason() {
                                            return "Should match";
                                        }
                                    }
                                    """
                    )
            );
        }
    }

    @Nested
    class NoArguments {
        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/862")
        @Test
        void notNullValueWithClassArgument() {
            rewriteRun(
                    spec -> spec.recipe(new HamcrestMatcherToAssertJ("notNullValue", "isNotNull", null)),
                    //language=java
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.hamcrest.MatcherAssert.assertThat;
                                    import static org.hamcrest.Matchers.notNullValue;

                                    class ATest {
                                        @Test
                                        void test() {
                                            String str = "Hello world!";
                                            assertThat(str, notNullValue(String.class));
                                        }
                                    }
                                    """,
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.assertj.core.api.Assertions.assertThat;

                                    class ATest {
                                        @Test
                                        void test() {
                                            String str = "Hello world!";
                                            assertThat(str).isNotNull();
                                        }
                                    }
                                    """
                    )
            );
        }
    }

    @Test
    void instanceNameNamesMatcherAndAssertion() {
        assertThat(new HamcrestMatcherToAssertJ("equalTo", "isEqualTo", null).getInstanceName())
                .isEqualTo("Migrate from Hamcrest `Matcher` to AssertJ `equalTo` to `isEqualTo`");
    }

    @Test
    void instanceNameNamesArgumentType() {
        assertThat(new HamcrestMatcherToAssertJ("lessThan", "isBefore", "java.time.Instant").getInstanceName())
                .isEqualTo("Migrate from Hamcrest `Matcher` to AssertJ `lessThan` to `isBefore` for `Instant`");
    }

    @Test
    void instanceNameWithoutOptions() {
        assertThat(new HamcrestMatcherToAssertJ().getInstanceName())
                .isEqualTo("Migrate from Hamcrest `Matcher` to AssertJ");
    }

    @Test
    void entryOfTheEntriesOfARawMapIsAssertedOfTheMapAsAMapOfObjects() {
        rewriteRun(
                spec -> spec.recipe(new HamcrestMatcherToAssertJ("hasEntry", "containsEntry", null)),
                //language=java
                java(
                        """
                                import java.util.Map;

                                import static org.hamcrest.MatcherAssert.assertThat;
                                import static org.hamcrest.Matchers.hasEntry;

                                class ATest {
                                    void test(Map<String, Integer> expected, Map<String, Integer> actual) {
                                        for (Map.Entry entry : expected.entrySet()) {
                                            assertThat(actual, hasEntry(entry.getKey(), entry.getValue()));
                                        }
                                    }
                                }
                                """,
                        """
                                import java.util.Map;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class ATest {
                                    void test(Map<String, Integer> expected, Map<String, Integer> actual) {
                                        for (Map.Entry entry : expected.entrySet()) {
                                            assertThat((Map<Object, Object>) (Map<?, ?>) actual).containsEntry(entry.getKey(), entry.getValue());
                                        }
                                    }
                                }
                                """
                )
        );
    }
}
