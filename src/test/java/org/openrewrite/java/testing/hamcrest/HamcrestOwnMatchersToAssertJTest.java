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
import static org.openrewrite.java.Assertions.srcMainJava;
import static org.openrewrite.java.Assertions.srcTestJava;

class HamcrestOwnMatchersToAssertJTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(),
                                "junit-4",
                                "hamcrest-3",
                                "assertj-core-3"))
                .recipeFromResources("org.openrewrite.java.testing.hamcrest.MigrateHamcrestToAssertJ")
                // a later cycle shortens the assertions the requirements make
                .expectedCyclesThatMakeChanges(2);
    }

    @DocumentExample
    @Test
    void anonymousMatcherOfAFactory() {
        //language=java
        rewriteRun(
                srcTestJava(
                        java(
                                """
                                        import java.util.Date;

                                        import org.hamcrest.Description;
                                        import org.hamcrest.Matcher;
                                        import org.hamcrest.TypeSafeMatcher;

                                        import static org.hamcrest.MatcherAssert.assertThat;

                                        class EventTest {
                                            void test(Date created, Date now) {
                                                assertThat(created, beforeOrEqual(now));
                                            }

                                            private static Matcher<Date> beforeOrEqual(Date date) {
                                                return new TypeSafeMatcher<Date>() {
                                                    @Override
                                                    protected boolean matchesSafely(Date item) {
                                                        return !item.after(date);
                                                    }

                                                    @Override
                                                    public void describeTo(Description description) {
                                                        description.appendText("before or at ").appendValue(date);
                                                    }
                                                };
                                            }
                                        }
                                        """,
                                """
                                        import java.util.Date;
                                        import java.util.function.Consumer;

                                        import static org.assertj.core.api.Assertions.assertThat;

                                        class EventTest {
                                            void test(Date created, Date now) {
                                                assertThat(created).satisfies(beforeOrEqual(now));
                                            }

                                            private static Consumer<Date> beforeOrEqual(Date date) {
                                                return (Date item) -> assertThat(!item.after(date)).as("before or at " + date).isTrue();
                                            }
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void classOfAMatcherUsedInAnotherFile() {
        //language=java
        rewriteRun(
                srcTestJava(
                        java(
                                """
                                        package com.acme;

                                        import java.util.Iterator;

                                        import org.hamcrest.BaseMatcher;
                                        import org.hamcrest.Description;
                                        import org.hamcrest.Matcher;

                                        public class IterableMatcher<E> extends BaseMatcher<Iterable<E>> {
                                            private final Iterable<E> expected;

                                            private IterableMatcher(Iterable<E> expected) {
                                                this.expected = expected;
                                            }

                                            @Override
                                            public boolean matches(Object actual) {
                                                if (!(actual instanceof Iterable)) {
                                                    return false;
                                                }
                                                Iterator<?> a = ((Iterable<?>) actual).iterator();
                                                for (E e : expected) {
                                                    if (!a.hasNext() || !e.equals(a.next())) {
                                                        return false;
                                                    }
                                                }
                                                return !a.hasNext();
                                            }

                                            @Override
                                            public void describeTo(Description description) {
                                                description.appendValue(expected);
                                            }

                                            @Override
                                            public void describeMismatch(Object item, Description description) {
                                                description.appendText("was ").appendValue(item);
                                            }

                                            public static <E> IterableMatcher<E> iterates(Iterable<E> expected) {
                                                return new IterableMatcher<>(expected);
                                            }

                                            public static <E> Matcher<Iterable<E>> isEmpty() {
                                                return new IterableMatcher<>(java.util.Collections.<E>emptyList());
                                            }
                                        }
                                        """,
                                """
                                        package com.acme;

                                        import java.util.Iterator;
                                        import java.util.function.Consumer;

                                        import static org.assertj.core.api.Assertions.assertThat;

                                        public class IterableMatcher<E> implements Consumer<Iterable<E>> {
                                            private final Iterable<E> expected;

                                            private IterableMatcher(Iterable<E> expected) {
                                                this.expected = expected;
                                            }

                                            public boolean matches(Object actual) {
                                                if (!(actual instanceof Iterable)) {
                                                    return false;
                                                }
                                                Iterator<?> a = ((Iterable<?>) actual).iterator();
                                                for (E e : expected) {
                                                    if (!a.hasNext() || !e.equals(a.next())) {
                                                        return false;
                                                    }
                                                }
                                                return !a.hasNext();
                                            }

                                            public static <E> IterableMatcher<E> iterates(Iterable<E> expected) {
                                                return new IterableMatcher<>(expected);
                                            }

                                            public static <E> Consumer<Iterable<E>> isEmpty() {
                                                return new IterableMatcher<>(java.util.Collections.<E>emptyList());
                                            }

                                            @Override
                                            public void accept(Iterable<E> actual) {
                                                assertThat(matches(actual)).as("" + expected).isTrue();
                                            }
                                        }
                                        """
                        ),
                        java(
                                """
                                        package com.acme;

                                        import java.util.List;

                                        import static com.acme.IterableMatcher.isEmpty;
                                        import static com.acme.IterableMatcher.iterates;
                                        import static org.hamcrest.MatcherAssert.assertThat;
                                        import static org.hamcrest.Matchers.is;

                                        class SlideTest {
                                            void test(List<Integer> slid, List<Integer> none) {
                                                assertThat(slid, iterates(List.of(1, 2)));
                                                assertThat("nothing slides", none, is(isEmpty()));
                                            }
                                        }
                                        """,
                                """
                                        package com.acme;

                                        import java.util.List;

                                        import static com.acme.IterableMatcher.isEmpty;
                                        import static com.acme.IterableMatcher.iterates;
                                        import static org.assertj.core.api.Assertions.assertThatObject;

                                        class SlideTest {
                                            void test(List<Integer> slid, List<Integer> none) {
                                                assertThatObject(slid).satisfies(iterates(List.of(1, 2)));
                                                assertThatObject(none).as("nothing slides").satisfies(isEmpty());
                                            }
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void diagnosingMatcherWithAConstructor() {
        //language=java
        rewriteRun(
                srcTestJava(
                        java(
                                """
                                        import org.hamcrest.Description;
                                        import org.hamcrest.TypeSafeDiagnosingMatcher;

                                        import static org.hamcrest.MatcherAssert.assertThat;

                                        class StatusTest {
                                            static class HasStatus extends TypeSafeDiagnosingMatcher<Integer> {
                                                private final int status;

                                                HasStatus(int status) {
                                                    this.status = status;
                                                }

                                                @Override
                                                protected boolean matchesSafely(Integer actual, Description mismatch) {
                                                    if (actual != status) {
                                                        mismatch.appendText("status was ").appendValue(actual);
                                                        return false;
                                                    }
                                                    return true;
                                                }

                                                @Override
                                                public void describeTo(Description description) {
                                                    description.appendText("status ").appendValue(status);
                                                }
                                            }

                                            void test(int status) {
                                                assertThat(status, new HasStatus(200));
                                            }
                                        }
                                        """,
                                """
                                        import java.util.function.Consumer;

                                        import static org.assertj.core.api.Assertions.assertThat;

                                        class StatusTest {
                                            static class HasStatus implements Consumer<Integer> {
                                                private final int status;

                                                HasStatus(int status) {
                                                    this.status = status;
                                                }

                                                protected boolean matchesSafely(Integer actual) {
                                                    if (actual != status) {
                                                        return false;
                                                    }
                                                    return true;
                                                }

                                                @Override
                                                public void accept(Integer actual) {
                                                    assertThat(matchesSafely(actual)).as("status " + status).isTrue();
                                                }
                                            }

                                            void test(int status) {
                                                assertThat(status).satisfies(new HasStatus(200));
                                            }
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void matchersUsedOutsideAnAssertionOrInMainSourcesAreLeftAlone() {
        //language=java
        rewriteRun(
                spec -> spec.expectedCyclesThatMakeChanges(0),
                srcTestJava(
                        java(
                                """
                                        import org.hamcrest.Description;
                                        import org.hamcrest.Matcher;
                                        import org.hamcrest.TypeSafeMatcher;

                                        import static org.hamcrest.MatcherAssert.assertThat;

                                        class KeptTest {
                                            static class Positive extends TypeSafeMatcher<Integer> {
                                                @Override
                                                protected boolean matchesSafely(Integer item) {
                                                    return item > 0;
                                                }

                                                @Override
                                                public void describeTo(Description description) {
                                                    description.appendText("positive");
                                                }
                                            }

                                            void test(int count) {
                                                Matcher<Integer> positive = new Positive();
                                                assertThat(count, positive);
                                            }
                                        }
                                        """
                        )
                ),
                srcMainJava(
                        java(
                                """
                                        import org.hamcrest.Description;
                                        import org.hamcrest.TypeSafeMatcher;

                                        public class Even extends TypeSafeMatcher<Integer> {
                                            @Override
                                            protected boolean matchesSafely(Integer item) {
                                                return item % 2 == 0;
                                            }

                                            @Override
                                            public void describeTo(Description description) {
                                                description.appendText("even");
                                            }
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void anonymousMatchersWithABlockAndOfObjects() {
        //language=java
        rewriteRun(
                srcTestJava(
                        java(
                                """
                                        import org.hamcrest.BaseMatcher;
                                        import org.hamcrest.Description;
                                        import org.hamcrest.Matcher;
                                        import org.hamcrest.TypeSafeMatcher;

                                        import static org.hamcrest.MatcherAssert.assertThat;

                                        class CauseTest {
                                            void test(Throwable thrown, Exception expected, String name) {
                                                assertThat(thrown, deepCause(expected));
                                                assertThat(name, new BaseMatcher<String>() {
                                                    @Override
                                                    public boolean matches(Object item) {
                                                        return item instanceof String && !((String) item).isEmpty();
                                                    }

                                                    @Override
                                                    public void describeTo(Description description) {
                                                        description.appendText("a name");
                                                    }
                                                });
                                            }

                                            private static Matcher<Throwable> deepCause(Exception expected) {
                                                return new TypeSafeMatcher<Throwable>() {
                                                    @Override
                                                    protected boolean matchesSafely(Throwable exception) {
                                                        Throwable cause = exception.getCause();
                                                        while (cause != null) {
                                                            if (expected.equals(cause)) {
                                                                return true;
                                                            }
                                                            cause = cause.getCause();
                                                        }
                                                        return false;
                                                    }

                                                    @Override
                                                    public void describeTo(Description description) {
                                                        description.appendText("caused by ").appendValue(expected);
                                                    }
                                                };
                                            }
                                        }
                                        """,
                                """
                                        import java.util.function.Consumer;

                                        import static org.assertj.core.api.Assertions.assertThat;

                                        class CauseTest {
                                            void test(Throwable thrown, Exception expected, String name) {
                                                assertThat(thrown).satisfies(deepCause(expected));
                                                assertThat(name).satisfies((String item) -> assertThat(item instanceof String && !((String) item).isEmpty()).as("a name").isTrue());
                                            }

                                            private static Consumer<Throwable> deepCause(Exception expected) {
                                                return new Consumer<Throwable>() {
                                                    @Override
                                                    public void accept(Throwable exception) {
                                                        assertThat(matches(exception)).as("caused by " + expected).isTrue();
                                                    }

                                                    private boolean matches(Throwable exception) {
                                                        Throwable cause = exception.getCause();
                                                        while (cause != null) {
                                                            if (expected.equals(cause)) {
                                                                return true;
                                                            }
                                                            cause = cause.getCause();
                                                        }
                                                        return false;
                                                    }
                                                };
                                            }
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void lambdaParameterTakesANameTheMethodHasNotDeclared() {
        //language=java
        rewriteRun(
                srcTestJava(
                        java(
                                """
                                        import java.util.List;

                                        import org.hamcrest.Description;
                                        import org.hamcrest.TypeSafeMatcher;

                                        import static org.hamcrest.MatcherAssert.assertThat;

                                        class ParserTest {
                                            void test(List<String> lines) {
                                                final List<String> metadata = lines;
                                                assertThat(metadata, new TypeSafeMatcher<List<String>>() {
                                                    @Override
                                                    protected boolean matchesSafely(List<String> metadata) {
                                                        return metadata.size() == 2;
                                                    }

                                                    @Override
                                                    public void describeTo(Description description) {
                                                    }
                                                });
                                            }
                                        }
                                        """,
                                """
                                        import java.util.List;

                                        import static org.assertj.core.api.Assertions.assertThat;
                                        import static org.assertj.core.api.Assertions.assertThatObject;

                                        class ParserTest {
                                            void test(List<String> lines) {
                                                final List<String> metadata = lines;
                                                assertThatObject(metadata).satisfies((List<String> actual) -> assertThat(actual.size() == 2).isTrue());
                                            }
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void requirementOfASubtypeAcceptsTheType() {
        //language=java
        rewriteRun(
                // the expected exception migrates first
                spec -> spec.expectedCyclesThatMakeChanges(3),
                srcTestJava(
                        java(
                                """
                                        import org.hamcrest.BaseMatcher;
                                        import org.hamcrest.Description;
                                        import org.hamcrest.Matcher;
                                        import org.junit.Rule;
                                        import org.junit.Test;
                                        import org.junit.rules.ExpectedException;

                                        public class CauseTest {
                                            @Rule
                                            public ExpectedException thrown = ExpectedException.none();

                                            @Test
                                            public void test() {
                                                thrown.expectCause(deeply(IllegalStateException.class));
                                                throw new RuntimeException(new IllegalStateException());
                                            }

                                            private Matcher<? extends Throwable> deeply(Class<? extends Throwable> expected) {
                                                return new BaseMatcher<Throwable>() {
                                                    @Override
                                                    public boolean matches(Object item) {
                                                        return expected.isInstance(item);
                                                    }

                                                    @Override
                                                    public void describeTo(Description description) {
                                                        description.appendValue(expected);
                                                    }
                                                };
                                            }
                                        }
                                        """,
                                """
                                        import org.junit.Test;

                                        import java.util.function.Consumer;

                                        import static org.assertj.core.api.Assertions.assertThat;
                                        import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

                                        public class CauseTest {

                                            @Test
                                            public void test() {
                                                Exception exception = assertThatExceptionOfType(Exception.class).isThrownBy(() -> {
                                                    throw new RuntimeException(new IllegalStateException());
                                                }).actual();
                                                assertThat(exception.getCause()).satisfies(deeply(IllegalStateException.class));
                                            }

                                            private Consumer<Throwable> deeply(Class<? extends Throwable> expected) {
                                                return (Throwable item) -> assertThat(expected.isInstance(item)).as("" + expected).isTrue();
                                            }
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void valueWhoseTypeTheAssertionInfersIsCastToIt() {
        //language=java
        rewriteRun(
                srcTestJava(
                        java(
                                """
                                        import java.util.Map;

                                        import org.hamcrest.Description;
                                        import org.hamcrest.Matcher;
                                        import org.hamcrest.TypeSafeMatcher;

                                        import static org.hamcrest.MatcherAssert.assertThat;

                                        class LookupTest {
                                            @SuppressWarnings("unchecked")
                                            static <T> T lookup(Map<String, Object> values, String key) {
                                                return (T) values.get(key);
                                            }

                                            void test(Map<String, Object> values) {
                                                assertThat(lookup(values, "count"), positive());
                                            }

                                            private static Matcher<Integer> positive() {
                                                return new TypeSafeMatcher<Integer>() {
                                                    @Override
                                                    protected boolean matchesSafely(Integer item) {
                                                        return item > 0;
                                                    }

                                                    @Override
                                                    public void describeTo(Description description) {
                                                        description.appendText("positive");
                                                    }
                                                };
                                            }
                                        }
                                        """,
                                """
                                        import java.util.Map;
                                        import java.util.function.Consumer;

                                        import static org.assertj.core.api.Assertions.assertThat;

                                        class LookupTest {
                                            @SuppressWarnings("unchecked")
                                            static <T> T lookup(Map<String, Object> values, String key) {
                                                return (T) values.get(key);
                                            }

                                            void test(Map<String, Object> values) {
                                                assertThat((Integer) lookup(values, "count")).satisfies(positive());
                                            }

                                            private static Consumer<Integer> positive() {
                                                return (Integer item) -> assertThat(item > 0).as("positive").isTrue();
                                            }
                                        }
                                        """
                        )
                )
        );
    }
}
