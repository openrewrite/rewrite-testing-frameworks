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
package org.openrewrite.java.testing.hamcrest;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.srcTestJava;

/// The matchers that a project declares which take other matchers.
class HamcrestMatchersOfMatchersToAssertJTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(),
                                "junit-4",
                                "hamcrest-3",
                                "assertj-core-3"))
                .recipeFromResources("org.openrewrite.java.testing.hamcrest.MigrateHamcrestToAssertJ")
                .expectedCyclesThatMakeChanges(2);
    }

    @DocumentExample
    @Test
    void matcherOfAMatcher() {
        //language=java
        rewriteRun(
                srcTestJava(
                        java(
                                """
                                        import org.hamcrest.Description;
                                        import org.hamcrest.Matcher;
                                        import org.hamcrest.TypeSafeMatcher;

                                        import java.util.Optional;

                                        import static org.hamcrest.MatcherAssert.assertThat;
                                        import static org.hamcrest.Matchers.anything;
                                        import static org.hamcrest.Matchers.equalTo;
                                        import static org.hamcrest.Matchers.startsWith;

                                        class OptionalTest {
                                            static class IsPresent<T> extends TypeSafeMatcher<Optional<T>> {
                                                private final Matcher<? super T> value;

                                                private IsPresent(Matcher<? super T> value) {
                                                    this.value = value;
                                                }

                                                static <T> IsPresent<T> presentThat(Matcher<? super T> value) {
                                                    return new IsPresent<>(value);
                                                }

                                                static <T> IsPresent<T> present() {
                                                    return presentThat(anything());
                                                }

                                                @Override
                                                protected boolean matchesSafely(Optional<T> actual) {
                                                    return actual.isPresent() && value.matches(actual.get());
                                                }

                                                @Override
                                                public void describeTo(Description description) {
                                                    description.appendText("present and ").appendDescriptionOf(value);
                                                }
                                            }

                                            void test(Optional<String> name, Optional<Integer> count, Optional<Optional<Integer>> nested) {
                                                assertThat(name, IsPresent.presentThat(startsWith("a")));
                                                assertThat(count, IsPresent.presentThat(equalTo(3)));
                                                assertThat(count, IsPresent.present());
                                                assertThat(nested, IsPresent.presentThat(IsPresent.presentThat(equalTo(3))));
                                            }
                                        }
                                        """,
                                """
                                        import java.util.Optional;
                                        import java.util.function.Consumer;

                                        import static org.assertj.core.api.Assertions.assertThat;

                                        class OptionalTest {
                                            static class IsPresent<T> implements Consumer<Optional<T>> {
                                                private final Consumer<? super T> value;

                                                private IsPresent(Consumer<? super T> value) {
                                                    this.value = value;
                                                }

                                                static <T> IsPresent<T> presentThat(Consumer<? super T> value) {
                                                    return new IsPresent<>(value);
                                                }

                                                static <T> IsPresent<T> present() {
                                                    return presentThat(value -> {});
                                                }

                                                protected boolean matchesSafely(Optional<T> actual) {
                                                    return actual.isPresent() && satisfies(value, actual.get());
                                                }

                                                /**
                                                 * Whether the value satisfies the requirements, as {@code matches(..)} of a matcher answered of any
                                                 * value.
                                                 */
                                                @SuppressWarnings("unchecked")
                                                private static boolean satisfies(Consumer<?> requirements, Object value) {
                                                    try {
                                                        ((Consumer<Object>) requirements).accept(value);
                                                        return true;
                                                    } catch (AssertionError e) {
                                                        return false;
                                                    }
                                                }

                                                @Override
                                                public void accept(Optional<T> actual) {
                                                    assertThat(matchesSafely(actual)).as("IsPresent").isTrue();
                                                }
                                            }

                                            void test(Optional<String> name, Optional<Integer> count, Optional<Optional<Integer>> nested) {
                                                assertThat(name).satisfies(IsPresent.presentThat(value -> assertThat(value).startsWith("a")));
                                                assertThat(count).satisfies(IsPresent.presentThat(value -> assertThat(value).isEqualTo(3)));
                                                assertThat(count).satisfies(IsPresent.present());
                                                assertThat(nested).satisfies(IsPresent.presentThat(IsPresent.presentThat(value -> assertThat(value).isEqualTo(3))));
                                            }
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void matcherOfAnyValueSetByAnotherConstructor() {
        //language=java
        rewriteRun(
                srcTestJava(
                        java(
                                """
                                        import org.hamcrest.Description;
                                        import org.hamcrest.Matcher;
                                        import org.hamcrest.Matchers;
                                        import org.hamcrest.TypeSafeMatcher;

                                        import static org.hamcrest.MatcherAssert.assertThat;

                                        class OutcomeTest {
                                            interface Outcome {
                                                boolean failed();

                                                String description();
                                            }

                                            static final class IsFailure extends TypeSafeMatcher<Outcome> {
                                                private final Matcher<?> description;

                                                IsFailure() {
                                                    this(Matchers.notNullValue());
                                                }

                                                IsFailure(String description) {
                                                    this(Matchers.is(description));
                                                }

                                                IsFailure(Matcher<?> description) {
                                                    this.description = description;
                                                }

                                                @Override
                                                public void describeTo(Description description) {
                                                    description.appendText("a failure and ").appendDescriptionOf(this.description);
                                                }

                                                @Override
                                                public boolean matchesSafely(Outcome item) {
                                                    return item.failed() && this.description.matches(item.description());
                                                }
                                            }

                                            void test(Outcome outcome) {
                                                assertThat(outcome, new IsFailure());
                                                assertThat(outcome, new IsFailure("timed out"));
                                            }
                                        }
                                        """,
                                """
                                        import java.util.function.Consumer;

                                        import static org.assertj.core.api.Assertions.assertThat;

                                        class OutcomeTest {
                                            interface Outcome {
                                                boolean failed();

                                                String description();
                                            }

                                            static final class IsFailure implements Consumer<Outcome> {
                                                private final Consumer<?> description;

                                                IsFailure() {
                                                    this(value -> assertThat(value).isNotNull());
                                                }

                                                IsFailure(String description) {
                                                    this(value -> assertThat(value).isEqualTo(description));
                                                }

                                                IsFailure(Consumer<?> description) {
                                                    this.description = description;
                                                }

                                                public boolean matchesSafely(Outcome item) {
                                                    return item.failed() && satisfies(this.description, item.description());
                                                }

                                                /**
                                                 * Whether the value satisfies the requirements, as {@code matches(..)} of a matcher answered of any
                                                 * value.
                                                 */
                                                @SuppressWarnings("unchecked")
                                                private static boolean satisfies(Consumer<?> requirements, Object value) {
                                                    try {
                                                        ((Consumer<Object>) requirements).accept(value);
                                                        return true;
                                                    } catch (AssertionError e) {
                                                        return false;
                                                    }
                                                }

                                                @Override
                                                public void accept(Outcome actual) {
                                                    assertThat(matchesSafely(actual)).as("IsFailure").isTrue();
                                                }
                                            }

                                            void test(Outcome outcome) {
                                                assertThat(outcome).satisfies(new IsFailure());
                                                assertThat(outcome).satisfies(new IsFailure("timed out"));
                                            }
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void matchersHeldInAnotherTypeAndUsedInALambda() {
        //language=java
        rewriteRun(
                srcTestJava(
                        java(
                                """
                                        import org.hamcrest.Description;
                                        import org.hamcrest.Matcher;
                                        import org.hamcrest.TypeSafeMatcher;

                                        import java.util.List;
                                        import java.util.Optional;

                                        import static org.hamcrest.MatcherAssert.assertThat;
                                        import static org.hamcrest.Matchers.greaterThan;

                                        class ListTest {
                                            static class FirstIs<T> extends TypeSafeMatcher<List<T>> {
                                                private final Optional<Matcher<? super T>> first;

                                                FirstIs(Optional<Matcher<? super T>> first) {
                                                    this.first = first;
                                                }

                                                static <T> FirstIs<T> firstThat(Matcher<? super T> first) {
                                                    return new FirstIs<>(Optional.of(first));
                                                }

                                                @Override
                                                protected boolean matchesSafely(List<T> actual) {
                                                    return first.map(m -> !actual.isEmpty() && m.matches(actual.get(0))).orElse(actual.isEmpty());
                                                }

                                                @Override
                                                public void describeTo(Description description) {
                                                    description.appendText("a list whose first element matches");
                                                }
                                            }

                                            void test(List<Integer> counts) {
                                                assertThat(counts, FirstIs.firstThat(greaterThan(2)));
                                            }
                                        }
                                        """,
                                """
                                        import java.util.List;
                                        import java.util.Optional;
                                        import java.util.function.Consumer;

                                        import static org.assertj.core.api.Assertions.assertThat;
                                        import static org.assertj.core.api.Assertions.assertThatObject;

                                        class ListTest {
                                            static class FirstIs<T> implements Consumer<List<T>> {
                                                private final Optional<Consumer<? super T>> first;

                                                FirstIs(Optional<Consumer<? super T>> first) {
                                                    this.first = first;
                                                }

                                                static <T> FirstIs<T> firstThat(Consumer<? super T> first) {
                                                    return new FirstIs<>(Optional.of(first));
                                                }

                                                protected boolean matchesSafely(List<T> actual) {
                                                    return first.map(m -> !actual.isEmpty() && satisfies(m, actual.get(0))).orElse(actual.isEmpty());
                                                }

                                                /**
                                                 * Whether the value satisfies the requirements, as {@code matches(..)} of a matcher answered of any
                                                 * value.
                                                 */
                                                @SuppressWarnings("unchecked")
                                                private static boolean satisfies(Consumer<?> requirements, Object value) {
                                                    try {
                                                        ((Consumer<Object>) requirements).accept(value);
                                                        return true;
                                                    } catch (AssertionError e) {
                                                        return false;
                                                    }
                                                }

                                                @Override
                                                public void accept(List<T> actual) {
                                                    assertThat(matchesSafely(actual)).as("a list whose first element matches").isTrue();
                                                }
                                            }

                                            void test(List<Integer> counts) {
                                                assertThatObject(counts).satisfies(FirstIs.firstThat(value -> assertThat(value).isGreaterThan(2)));
                                            }
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void anonymousMatcherOfAFactoryThatTakesMatchers() {
        //language=java
        rewriteRun(
                srcTestJava(
                        java(
                                """
                                        import org.hamcrest.Description;
                                        import org.hamcrest.Matcher;
                                        import org.hamcrest.TypeSafeMatcher;

                                        import java.util.Map;

                                        import static org.hamcrest.MatcherAssert.assertThat;
                                        import static org.hamcrest.Matchers.containsString;
                                        import static org.hamcrest.Matchers.equalTo;

                                        class AttributesTest {
                                            static Matcher<Map<String, Object>> hasEntry(Matcher<String> key, Matcher<Object> value) {
                                                return new TypeSafeMatcher<Map<String, Object>>() {
                                                    @Override
                                                    protected boolean matchesSafely(Map<String, Object> attributes) {
                                                        return attributes.entrySet().stream().anyMatch(e -> key.matches(e.getKey()) && value.matches(e.getValue()));
                                                    }

                                                    @Override
                                                    public void describeTo(Description description) {
                                                        description.appendText("an entry");
                                                    }
                                                };
                                            }

                                            void test(Map<String, Object> attributes) {
                                                assertThat(attributes, hasEntry(containsString("name"), equalTo("x")));
                                            }
                                        }
                                        """,
                                """
                                        import java.util.Map;
                                        import java.util.function.Consumer;

                                        import static org.assertj.core.api.Assertions.assertThat;

                                        class AttributesTest {
                                            static Consumer<Map<String, Object>> hasEntry(Consumer<String> key, Consumer<Object> value) {
                                                return (Map<String, Object> attributes) -> assertThat(attributes.entrySet().stream().anyMatch(e -> satisfies(key, e.getKey()) && satisfies(value, e.getValue()))).as("an entry").isTrue();
                                            }

                                            void test(Map<String, Object> attributes) {
                                                assertThat(attributes).satisfies(hasEntry(value -> assertThat(value).contains("name"), value -> assertThat(value).isEqualTo("x")));
                                            }

                                            /**
                                             * Whether the value satisfies the requirements, as {@code matches(..)} of a matcher answered of any
                                             * value.
                                             */
                                            @SuppressWarnings("unchecked")
                                            private static boolean satisfies(Consumer<?> requirements, Object value) {
                                                try {
                                                    ((Consumer<Object>) requirements).accept(value);
                                                    return true;
                                                } catch (AssertionError e) {
                                                    return false;
                                                }
                                            }
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void matcherVariableOfATestBecomesALambdaThatAssertsIt() {
        //language=java
        rewriteRun(
                spec -> spec.expectedCyclesThatMakeChanges(1),
                srcTestJava(
                        java(
                                """
                                        import org.hamcrest.Description;
                                        import org.hamcrest.Matcher;
                                        import org.hamcrest.TypeSafeMatcher;

                                        import java.util.Optional;

                                        import static org.hamcrest.MatcherAssert.assertThat;
                                        import static org.hamcrest.Matchers.equalTo;

                                        class OptionalTest {
                                            static class IsPresent<T> extends TypeSafeMatcher<Optional<T>> {
                                                private final Matcher<? super T> value;

                                                IsPresent(Matcher<? super T> value) {
                                                    this.value = value;
                                                }

                                                @Override
                                                protected boolean matchesSafely(Optional<T> actual) {
                                                    return actual.isPresent() && value.matches(actual.get());
                                                }

                                                @Override
                                                public void describeTo(Description description) {
                                                    description.appendText("present and ").appendDescriptionOf(value);
                                                }
                                            }

                                            void test(Optional<Integer> count) {
                                                Matcher<Integer> three = equalTo(3);
                                                assertThat(count, new IsPresent<>(three));
                                            }
                                        }
                                        """,
                                """
                                        import org.assertj.core.api.Assertions;
                                        import org.hamcrest.Matcher;

                                        import java.util.Optional;
                                        import java.util.function.Consumer;

                                        import static org.hamcrest.MatcherAssert.assertThat;
                                        import static org.hamcrest.Matchers.equalTo;

                                        class OptionalTest {
                                            static class IsPresent<T> implements Consumer<Optional<T>> {
                                                private final Consumer<? super T> value;

                                                IsPresent(Consumer<? super T> value) {
                                                    this.value = value;
                                                }

                                                protected boolean matchesSafely(Optional<T> actual) {
                                                    return actual.isPresent() && satisfies(value, actual.get());
                                                }

                                                /**
                                                 * Whether the value satisfies the requirements, as {@code matches(..)} of a matcher answered of any
                                                 * value.
                                                 */
                                                @SuppressWarnings("unchecked")
                                                private static boolean satisfies(Consumer<?> requirements, Object value) {
                                                    try {
                                                        ((Consumer<Object>) requirements).accept(value);
                                                        return true;
                                                    } catch (AssertionError e) {
                                                        return false;
                                                    }
                                                }

                                                @Override
                                                public void accept(Optional<T> actual) {
                                                    Assertions.assertThat(matchesSafely(actual)).as("IsPresent").isTrue();
                                                }
                                            }

                                            void test(Optional<Integer> count) {
                                                Matcher<Integer> three = equalTo(3);
                                                Assertions.assertThat(count).satisfies(new IsPresent<>(value -> assertThat(value, three)));
                                            }
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void listOfMatchersPassedAsVariableArgumentsAndReferenced() {
        //language=java
        rewriteRun(
                srcTestJava(
                        java(
                                """
                                        import org.hamcrest.Description;
                                        import org.hamcrest.Matcher;
                                        import org.hamcrest.TypeSafeDiagnosingMatcher;

                                        import java.util.Arrays;
                                        import java.util.List;

                                        import static org.hamcrest.MatcherAssert.assertThat;
                                        import static org.hamcrest.Matchers.endsWith;
                                        import static org.hamcrest.Matchers.startsWith;

                                        class NamesTest {
                                            static class EachMatched extends TypeSafeDiagnosingMatcher<List<String>> {
                                                private final List<Matcher<String>> matchers;

                                                EachMatched(List<Matcher<String>> matchers) {
                                                    this.matchers = matchers;
                                                }

                                                @SafeVarargs
                                                static EachMatched names(Matcher<String>... matchers) {
                                                    return new EachMatched(Arrays.asList(matchers));
                                                }

                                                @Override
                                                protected boolean matchesSafely(List<String> actual, Description description) {
                                                    return actual.size() == matchers.size() && matchers.stream().allMatch(matcher -> actual.stream().anyMatch(matcher::matches));
                                                }

                                                @Override
                                                public void describeTo(Description description) {
                                                }
                                            }

                                            void test(List<String> names) {
                                                assertThat(names, EachMatched.names(startsWith("a"), endsWith("z")));
                                            }
                                        }
                                        """,
                                """
                                        import java.util.Arrays;
                                        import java.util.List;
                                        import java.util.function.Consumer;

                                        import static org.assertj.core.api.Assertions.assertThat;
                                        import static org.assertj.core.api.Assertions.assertThatObject;

                                        class NamesTest {
                                            static class EachMatched implements Consumer<List<String>> {
                                                private final List<Consumer<String>> matchers;

                                                EachMatched(List<Consumer<String>> matchers) {
                                                    this.matchers = matchers;
                                                }

                                                @SafeVarargs
                                                static EachMatched names(Consumer<String>... matchers) {
                                                    return new EachMatched(Arrays.asList(matchers));
                                                }

                                                protected boolean matchesSafely(List<String> actual) {
                                                    return actual.size() == matchers.size() && matchers.stream().allMatch(matcher -> actual.stream().anyMatch(value -> satisfies(matcher, value)));
                                                }

                                                /**
                                                 * Whether the value satisfies the requirements, as {@code matches(..)} of a matcher answered of any
                                                 * value.
                                                 */
                                                @SuppressWarnings("unchecked")
                                                private static boolean satisfies(Consumer<?> requirements, Object value) {
                                                    try {
                                                        ((Consumer<Object>) requirements).accept(value);
                                                        return true;
                                                    } catch (AssertionError e) {
                                                        return false;
                                                    }
                                                }

                                                @Override
                                                public void accept(List<String> actual) {
                                                    assertThat(matchesSafely(actual)).as("EachMatched").isTrue();
                                                }
                                            }

                                            void test(List<String> names) {
                                                assertThatObject(names).satisfies(EachMatched.names(value -> assertThat(value).startsWith("a"), value -> assertThat(value).endsWith("z")));
                                            }
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void matchersOfAPairOfAnyVarianceAndAnonymousMatchersPassedToFactories() {
        //language=java
        rewriteRun(
                srcTestJava(
                        java(
                                """
                                        import org.hamcrest.Description;
                                        import org.hamcrest.Matcher;
                                        import org.hamcrest.TypeSafeMatcher;

                                        import java.util.List;

                                        import static org.hamcrest.MatcherAssert.assertThat;
                                        import static org.hamcrest.Matchers.equalTo;

                                        class PairTest {
                                            static final class Pair<A, B> {
                                                private final A first;
                                                private final B second;

                                                Pair(A first, B second) {
                                                    this.first = first;
                                                    this.second = second;
                                                }

                                                A first() {
                                                    return first;
                                                }

                                                B second() {
                                                    return second;
                                                }
                                            }

                                            static final class Ends<T> extends TypeSafeMatcher<List<T>> {
                                                private final Pair<Matcher<? extends T>, Matcher<? extends T>> ends;

                                                private Ends(Pair<Matcher<? extends T>, Matcher<? extends T>> ends) {
                                                    this.ends = ends;
                                                }

                                                static <T> Ends<T> endsWith(Matcher<? extends T> first, Matcher<? extends T> last) {
                                                    return new Ends<>(new Pair<>(first, last));
                                                }

                                                static Ends<Integer> endsPositive() {
                                                    return endsWith(new TypeSafeMatcher<Integer>() {
                                                        @Override
                                                        protected boolean matchesSafely(Integer item) {
                                                            return item > 0;
                                                        }

                                                        @Override
                                                        public void describeTo(Description description) {
                                                            description.appendText("positive");
                                                        }
                                                    }, equalTo(1));
                                                }

                                                @Override
                                                protected boolean matchesSafely(List<T> list) {
                                                    return !list.isEmpty() && ends.first().matches(list.get(0)) && ends.second().matches(list.get(list.size() - 1));
                                                }

                                                @Override
                                                public void describeTo(Description description) {
                                                    description.appendText("ends");
                                                }
                                            }

                                            void test(List<Integer> counts) {
                                                assertThat(counts, Ends.endsWith(equalTo(3), equalTo(4)));
                                                assertThat(counts, Ends.endsPositive());
                                            }
                                        }
                                        """,
                                """
                                        import java.util.List;
                                        import java.util.function.Consumer;

                                        import static org.assertj.core.api.Assertions.assertThat;
                                        import static org.assertj.core.api.Assertions.assertThatObject;

                                        class PairTest {
                                            static final class Pair<A, B> {
                                                private final A first;
                                                private final B second;

                                                Pair(A first, B second) {
                                                    this.first = first;
                                                    this.second = second;
                                                }

                                                A first() {
                                                    return first;
                                                }

                                                B second() {
                                                    return second;
                                                }
                                            }

                                            static final class Ends<T> implements Consumer<List<T>> {
                                                private final Pair<Consumer<? extends T>, Consumer<? extends T>> ends;

                                                private Ends(Pair<Consumer<? extends T>, Consumer<? extends T>> ends) {
                                                    this.ends = ends;
                                                }

                                                static <T> Ends<T> endsWith(Consumer<? extends T> first, Consumer<? extends T> last) {
                                                    return new Ends<>(new Pair<>(first, last));
                                                }

                                                static Ends<Integer> endsPositive() {
                                                    return endsWith((Integer item) -> assertThat(item > 0).as("positive").isTrue(), value -> assertThat(value).isEqualTo(1));
                                                }

                                                protected boolean matchesSafely(List<T> list) {
                                                    return !list.isEmpty() && satisfies(ends.first(), list.get(0)) && satisfies(ends.second(), list.get(list.size() - 1));
                                                }

                                                /**
                                                 * Whether the value satisfies the requirements, as {@code matches(..)} of a matcher answered of any
                                                 * value.
                                                 */
                                                @SuppressWarnings("unchecked")
                                                private static boolean satisfies(Consumer<?> requirements, Object value) {
                                                    try {
                                                        ((Consumer<Object>) requirements).accept(value);
                                                        return true;
                                                    } catch (AssertionError e) {
                                                        return false;
                                                    }
                                                }

                                                @Override
                                                public void accept(List<T> actual) {
                                                    assertThat(matchesSafely(actual)).as("ends").isTrue();
                                                }
                                            }

                                            void test(List<Integer> counts) {
                                                assertThatObject(counts).satisfies(Ends.endsWith(value -> assertThat(value).isEqualTo(3), value -> assertThat(value).isEqualTo(4)));
                                                assertThatObject(counts).satisfies(Ends.endsPositive());
                                            }
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void valueWhoseTypeTheAssertionInfersIsToldItsType() {
        //language=java
        rewriteRun(
                srcTestJava(
                        java(
                                """
                                        package com.example;

                                        import java.util.function.Supplier;

                                        public final class Box<A> {
                                            private final A value;

                                            private Box(A value) {
                                                this.value = value;
                                            }

                                            public static <A> Box<A> of(Supplier<A> supplier) {
                                                return new Box<>(supplier.get());
                                            }

                                            public A get() {
                                                return value;
                                            }
                                        }
                                        """
                        ),
                        java(
                                """
                                        import com.example.Box;
                                        import org.hamcrest.Description;
                                        import org.hamcrest.Matcher;
                                        import org.hamcrest.TypeSafeMatcher;

                                        import static org.hamcrest.MatcherAssert.assertThat;
                                        import static org.hamcrest.Matchers.equalTo;

                                        class BoxTest {
                                            static final class Holds<A> extends TypeSafeMatcher<Box<A>> {
                                                private final Matcher<? super A> value;

                                                private Holds(Matcher<? super A> value) {
                                                    this.value = value;
                                                }

                                                static <A> Holds<A> holds(Matcher<? super A> value) {
                                                    return new Holds<>(value);
                                                }

                                                @Override
                                                protected boolean matchesSafely(Box<A> box) {
                                                    return value.matches(box.get());
                                                }

                                                @Override
                                                public void describeTo(Description description) {
                                                    description.appendText("a box holding ").appendDescriptionOf(value);
                                                }
                                            }

                                            void test() {
                                                assertThat(Box.of(() -> 1), Holds.holds(equalTo(1)));
                                            }
                                        }
                                        """,
                                """
                                        import com.example.Box;
                                        import org.assertj.core.api.Assertions;

                                        import java.util.function.Consumer;

                                        import static org.assertj.core.api.Assertions.assertThat;

                                        class BoxTest {
                                            static final class Holds<A> implements Consumer<Box<A>> {
                                                private final Consumer<? super A> value;

                                                private Holds(Consumer<? super A> value) {
                                                    this.value = value;
                                                }

                                                static <A> Holds<A> holds(Consumer<? super A> value) {
                                                    return new Holds<>(value);
                                                }

                                                protected boolean matchesSafely(Box<A> box) {
                                                    return satisfies(value, box.get());
                                                }

                                                /**
                                                 * Whether the value satisfies the requirements, as {@code matches(..)} of a matcher answered of any
                                                 * value.
                                                 */
                                                @SuppressWarnings("unchecked")
                                                private static boolean satisfies(Consumer<?> requirements, Object value) {
                                                    try {
                                                        ((Consumer<Object>) requirements).accept(value);
                                                        return true;
                                                    } catch (AssertionError e) {
                                                        return false;
                                                    }
                                                }

                                                @Override
                                                public void accept(Box<A> actual) {
                                                    assertThat(matchesSafely(actual)).as("Holds").isTrue();
                                                }
                                            }

                                            void test() {
                                                Assertions.<Box<Integer>>assertThatObject(Box.of(() -> 1)).satisfies(Holds.holds(value -> assertThat(value).isEqualTo(1)));
                                            }
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void assertionThatAMatcherDoesNotMatchAssertsThatTheRequirementFails() {
        //language=java
        rewriteRun(
                // the assertion of each item that the migration writes in the first cycle migrates in the second, and the
                // Hamcrest assertThat it leaves no longer hides AssertJ's in the third
                spec -> spec.expectedCyclesThatMakeChanges(3),
                java(
                        """
                                import org.hamcrest.Description;
                                import org.hamcrest.TypeSafeMatcher;

                                import java.util.List;

                                import static org.hamcrest.MatcherAssert.assertThat;
                                import static org.hamcrest.Matchers.everyItem;
                                import static org.hamcrest.Matchers.is;
                                import static org.hamcrest.Matchers.not;

                                class GroupsTest {
                                    static final class Sized extends TypeSafeMatcher<List<Integer>> {
                                        private final int size;

                                        private Sized(int size) {
                                            this.size = size;
                                        }

                                        static Sized sized(int size) {
                                            return new Sized(size);
                                        }

                                        @Override
                                        protected boolean matchesSafely(List<Integer> list) {
                                            return list.size() == size;
                                        }

                                        @Override
                                        public void describeTo(Description description) {
                                            description.appendText("of size " + size);
                                        }
                                    }

                                    void test(List<Integer> group, List<List<Integer>> groups) {
                                        assertThat(group, Sized.sized(2));
                                        assertThat(group, not(Sized.sized(0)));
                                        assertThat("not empty", group, is(not(Sized.sized(0))));
                                        assertThat(groups, everyItem(not(Sized.sized(0))));
                                    }
                                }
                                """,
                        """
                                import java.util.List;
                                import java.util.function.Consumer;

                                import static org.assertj.core.api.Assertions.*;

                                class GroupsTest {
                                    static final class Sized implements Consumer<List<Integer>> {
                                        private final int size;

                                        private Sized(int size) {
                                            this.size = size;
                                        }

                                        static Sized sized(int size) {
                                            return new Sized(size);
                                        }

                                        protected boolean matchesSafely(List<Integer> list) {
                                            return list.size() == size;
                                        }

                                        @Override
                                        public void accept(List<Integer> actual) {
                                            assertThat(matchesSafely(actual)).as("of size " + size).isTrue();
                                        }
                                    }

                                    void test(List<Integer> group, List<List<Integer>> groups) {
                                        assertThatObject(group).satisfies(Sized.sized(2));
                                        assertThatExceptionOfType(AssertionError.class).isThrownBy(() -> assertThatObject(group).satisfies(Sized.sized(0)));
                                        assertThatExceptionOfType(AssertionError.class).as("not empty").isThrownBy(() -> assertThatObject(group).satisfies(Sized.sized(0)));
                                        assertThat(groups).allSatisfy(arg -> assertThatExceptionOfType(AssertionError.class).isThrownBy(() -> assertThatObject(arg).satisfies(Sized.sized(0))));
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void methodThatReturnsAMatcherNegatedReturnsARequirementThatItFails() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.hamcrest.Description;
                                import org.hamcrest.Matcher;
                                import org.hamcrest.MatcherAssert;
                                import org.hamcrest.TypeSafeMatcher;

                                import static org.hamcrest.CoreMatchers.not;

                                class GlobTest {
                                    void test() {
                                        MatcherAssert.assertThat("*.txt", matches("a.txt"));
                                        MatcherAssert.assertThat("*.txt", doesNotMatch("a.md"));
                                    }

                                    private Matcher<String> matches(String path) {
                                        return new TypeSafeMatcher<String>() {
                                            @Override
                                            public void describeTo(Description description) {
                                                description.appendText("a glob matching ").appendValue(path);
                                            }

                                            @Override
                                            protected boolean matchesSafely(String glob) {
                                                return path.endsWith(glob.substring(1));
                                            }
                                        };
                                    }

                                    private Matcher<String> doesNotMatch(String path) {
                                        return not(matches(path));
                                    }
                                }
                                """,
                        """
                                import java.util.function.Consumer;

                                import static org.assertj.core.api.Assertions.*;

                                class GlobTest {
                                    void test() {
                                        assertThat("*.txt").satisfies(matches("a.txt"));
                                        assertThat("*.txt").satisfies(doesNotMatch("a.md"));
                                    }

                                    private Consumer<String> matches(String path) {
                                        return (String glob) -> assertThat(path.endsWith(glob.substring(1))).as("a glob matching " + path).isTrue();
                                    }

                                    private Consumer<String> doesNotMatch(String path) {
                                        return (String value) -> assertThatExceptionOfType(AssertionError.class).isThrownBy(() -> assertThatObject(value).satisfies(matches(path)));
                                    }
                                }
                                """
                )
        );
    }
}
