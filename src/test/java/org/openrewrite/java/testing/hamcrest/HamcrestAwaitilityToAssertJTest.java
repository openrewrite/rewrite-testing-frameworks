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

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.java.Assertions.java;

/// The migration of the Hamcrest matchers that tests pass to Awaitility's `until(..)` and `untilAtomic(..)`, run as
/// part of `MigrateHamcrestToAssertJ`.
class HamcrestAwaitilityToAssertJTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(),
                                "junit-jupiter-api-5",
                                "hamcrest-3",
                                "assertj-core-3",
                                "awaitility-4"))
                .recipeFromResources("org.openrewrite.java.testing.hamcrest.MigrateHamcrestToAssertJ");
    }

    @DocumentExample
    @Test
    void waitsAssertTheValue() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.io.File;
                                import java.util.List;
                                import java.util.concurrent.atomic.AtomicInteger;

                                import static org.awaitility.Awaitility.await;
                                import static org.hamcrest.Matchers.containsString;
                                import static org.hamcrest.Matchers.equalTo;
                                import static org.hamcrest.Matchers.is;

                                class A {
                                    StringBuilder output = new StringBuilder();

                                    void test(List<String> events, File directory, AtomicInteger counter) {
                                        await().until(() -> events.size(), is(4));
                                        await().until(directory::exists, is(false));
                                        await().until(this.output::toString, containsString("started"));
                                        await().untilAtomic(counter, equalTo(1));
                                    }
                                }
                                """,
                        """
                                import java.io.File;
                                import java.util.List;
                                import java.util.concurrent.atomic.AtomicInteger;

                                import static org.assertj.core.api.Assertions.assertThat;
                                import static org.awaitility.Awaitility.await;

                                class A {
                                    StringBuilder output = new StringBuilder();

                                    void test(List<String> events, File directory, AtomicInteger counter) {
                                        await().untilAsserted(() -> assertThat(events.size()).isEqualTo(4));
                                        await().untilAsserted(() -> assertThat(directory.exists()).isEqualTo(false));
                                        await().untilAsserted(() -> assertThat(this.output.toString()).contains("started"));
                                        await().untilAsserted(() -> assertThat(counter.get()).isEqualTo(1));
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void waitWhoseValueIsUsed() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.List;
                                import java.util.concurrent.Callable;

                                import static org.awaitility.Awaitility.await;
                                import static org.hamcrest.Matchers.equalTo;
                                import static org.hamcrest.Matchers.hasSize;

                                class A {
                                    interface Worker {
                                        boolean isRunning();
                                    }

                                    void test(Callable<List<String>> events, List<Worker> workers) {
                                        List<String> received = await().until(events, hasSize(1));
                                        await().until(workers.get(0)::isRunning, equalTo(true));
                                        await().until(() -> {
                                            return received.size();
                                        }, equalTo(1));
                                    }
                                }
                                """,
                        """
                                import java.util.List;
                                import java.util.concurrent.Callable;

                                import static org.assertj.core.api.Assertions.assertThat;
                                import static org.awaitility.Awaitility.await;

                                class A {
                                    interface Worker {
                                        boolean isRunning();
                                    }

                                    void test(Callable<List<String>> events, List<Worker> workers) {
                                        List<String> received = await().until(events, HamcrestAdapters.predicate((List<String> value) -> assertThat(value).hasSize(1)));
                                        await().until(workers.get(0)::isRunning, HamcrestAdapters.predicate((Boolean value) -> assertThat(value).isEqualTo(true)));
                                        await().until(() -> {
                                            return received.size();
                                        }, HamcrestAdapters.predicate((Integer value) -> assertThat(value).isEqualTo(1)));
                                    }
                                }
                                """
                ),
                java(null, spec -> spec.path("HamcrestAdapters.java").after(actual -> assertThat(actual)
                        .contains("public static <T> Predicate<T> predicate(Consumer<? super T> requirements)")
                        .actual()))
        );
    }

    @Test
    void valueOfATypeOfAnotherPackage() {
        //language=java
        rewriteRun(
                java(
                        """
                                package com.example.model;

                                public class Order {
                                }
                                """
                ),
                java(
                        """
                                package com.example.model;

                                public interface Orders {
                                    Order latest();
                                }
                                """
                ),
                java(
                        """
                                package com.example;

                                import com.example.model.Orders;

                                import static org.awaitility.Awaitility.await;
                                import static org.hamcrest.Matchers.notNullValue;

                                class A {
                                    Object test(Orders orders) {
                                        return await().until(orders::latest, notNullValue());
                                    }
                                }
                                """,
                        """
                                package com.example;

                                import com.example.model.Order;
                                import com.example.model.Orders;

                                import static org.assertj.core.api.Assertions.assertThat;
                                import static org.awaitility.Awaitility.await;

                                class A {
                                    Object test(Orders orders) {
                                        return await().until(orders::latest, HamcrestAdapters.predicate((Order value) -> assertThat(value).isNotNull()));
                                    }
                                }
                                """
                ),
                java(null, spec -> spec.path("com/example/HamcrestAdapters.java").after(actual -> actual))
        );
    }

    @Test
    void chainOfCallsOnLinesOfTheirOwn() {
        //language=java
        rewriteRun(
                java(
                        """
                                package com.example.model;

                                public interface Sessions {
                                    class Session {
                                    }
                                }
                                """
                ),
                java(
                        """
                                package com.example;

                                import com.example.model.Sessions;

                                import java.time.Duration;
                                import java.util.Collection;
                                import java.util.concurrent.Callable;
                                import java.util.concurrent.atomic.AtomicInteger;

                                import static org.awaitility.Awaitility.await;
                                import static org.hamcrest.Matchers.empty;
                                import static org.hamcrest.Matchers.equalTo;

                                class A {
                                    void test(Callable<Collection<Sessions.Session>> sessions, AtomicInteger counter) {
                                        await()
                                            .atMost(Duration.ofSeconds(1))
                                            .until(sessions, empty());
                                        await()
                                            .atMost(Duration.ofSeconds(1))
                                            .untilAtomic(counter, equalTo(1));
                                    }
                                }
                                """,
                        """
                                package com.example;

                                import com.example.model.Sessions;

                                import java.time.Duration;
                                import java.util.Collection;
                                import java.util.concurrent.Callable;
                                import java.util.concurrent.atomic.AtomicInteger;

                                import static org.assertj.core.api.Assertions.assertThat;
                                import static org.awaitility.Awaitility.await;

                                class A {
                                    void test(Callable<Collection<Sessions.Session>> sessions, AtomicInteger counter) {
                                        await()
                                            .atMost(Duration.ofSeconds(1))
                                            .untilAsserted(() -> assertThat(sessions.call()).isEmpty());
                                        await()
                                            .atMost(Duration.ofSeconds(1))
                                            .untilAsserted(() -> assertThat(counter.get()).isEqualTo(1));
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void valueOfANestedTypeOfAnotherPackage() {
        //language=java
        rewriteRun(
                java(
                        """
                                package com.example.model;

                                import java.util.Collection;

                                public interface Sessions {
                                    class Session {
                                    }

                                    Collection<Session> list();
                                }
                                """
                ),
                java(
                        """
                                package com.example;

                                import com.example.model.Sessions;

                                import static org.awaitility.Awaitility.await;
                                import static org.hamcrest.Matchers.empty;

                                class A {
                                    Object test(Sessions sessions) {
                                        return await()
                                            .until(sessions::list, empty());
                                    }
                                }
                                """,
                        """
                                package com.example;

                                import com.example.model.Sessions;

                                import java.util.Collection;

                                import static org.assertj.core.api.Assertions.assertThat;
                                import static org.awaitility.Awaitility.await;

                                class A {
                                    Object test(Sessions sessions) {
                                        return await()
                                            .until(sessions::list, HamcrestAdapters.predicate((Collection<Sessions.Session> value) -> assertThat(value).isEmpty()));
                                    }
                                }
                                """
                ),
                java(null, spec -> spec.path("com/example/HamcrestAdapters.java").after(actual -> actual))
        );
    }

    @Test
    void matcherOfTheProjectsOwnIsLeftAlone() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.hamcrest.BaseMatcher;
                                import org.hamcrest.Description;

                                import java.util.List;

                                import static org.awaitility.Awaitility.await;
                                import static org.hamcrest.Matchers.is;

                                class A {
                                    static class Empty extends BaseMatcher<Integer> {
                                        @Override
                                        public boolean matches(Object item) {
                                            return Integer.valueOf(0).equals(item);
                                        }

                                        @Override
                                        public void describeTo(Description description) {
                                        }
                                    }

                                    void test(List<String> events) {
                                        await().until(events::size, new Empty());
                                        await().until(events::size, is(new Empty()));
                                    }
                                }
                                """
                )
        );
    }

    /// Awaitility 2 has `until(Runnable)` where Awaitility 3 has `untilAsserted(..)`, and no
    /// `until(supplier, predicate)`.
    @Test
    void awaitility2WaitsWithUntilOfARunnable() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "hamcrest-3", "assertj-core-3")
                        //language=java
                        .dependsOn(
                                """
                                        package org.awaitility.core;

                                        import java.util.concurrent.Callable;
                                        import org.hamcrest.Matcher;

                                        public class ConditionFactory {
                                            public <T> T until(Callable<T> supplier, Matcher<? super T> matcher) { return null; }
                                            public void until(Runnable assertion) {}
                                            public void until(Callable<Boolean> condition) {}
                                        }
                                        """,
                                """
                                        package org.awaitility;

                                        import org.awaitility.core.ConditionFactory;

                                        public class Awaitility {
                                            public static ConditionFactory await() { return new ConditionFactory(); }
                                        }
                                        """
                        )),
                //language=java
                java(
                        """
                                import java.util.List;
                                import java.util.concurrent.atomic.AtomicBoolean;

                                import static org.awaitility.Awaitility.await;
                                import static org.hamcrest.Matchers.hasSize;
                                import static org.hamcrest.Matchers.is;

                                class A {
                                    void test(AtomicBoolean done, List<String> events) {
                                        await().until(done::get, is(true));
                                        List<String> received = await().until(() -> events, hasSize(1));
                                    }
                                }
                                """,
                        """
                                import java.util.List;
                                import java.util.concurrent.atomic.AtomicBoolean;

                                import static org.assertj.core.api.Assertions.assertThat;
                                import static org.awaitility.Awaitility.await;
                                import static org.hamcrest.Matchers.hasSize;

                                class A {
                                    void test(AtomicBoolean done, List<String> events) {
                                        await().until(() -> assertThat(done.get()).isEqualTo(true));
                                        List<String> received = await().until(() -> events, hasSize(1));
                                    }
                                }
                                """
                )
        );
    }
}
