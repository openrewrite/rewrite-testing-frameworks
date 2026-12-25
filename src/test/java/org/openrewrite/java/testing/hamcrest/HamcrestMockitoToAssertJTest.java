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

/// The migration of the Hamcrest matchers that tests pass to Mockito's `MockitoHamcrest`, run as part of
/// `MigrateHamcrestToAssertJ`.
class HamcrestMockitoToAssertJTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(),
                                "junit-jupiter-api-5",
                                "hamcrest-3",
                                "assertj-core-3",
                                "mockito-core-3.12"))
                .recipeFromResources("org.openrewrite.java.testing.hamcrest.MigrateHamcrestToAssertJ");
    }

    @DocumentExample
    @Test
    void argumentsMatchedByHamcrest() {
        //language=java
        rewriteRun(
                java(
                        """
                                import static org.hamcrest.Matchers.containsString;
                                import static org.hamcrest.Matchers.hasItem;
                                import static org.hamcrest.Matchers.instanceOf;
                                import static org.mockito.Mockito.verify;
                                import static org.mockito.Mockito.when;
                                import static org.mockito.hamcrest.MockitoHamcrest.argThat;

                                class ServiceTest {
                                    interface Repository {
                                        String find(String name);

                                        void saveAll(Iterable<?> names);

                                        void save(Object entity);
                                    }

                                    Repository repository;

                                    void test() {
                                        when(repository.find(argThat(containsString("doe")))).thenReturn("john");
                                        verify(repository).saveAll(argThat(hasItem("john")));
                                        verify(repository).save(argThat(instanceOf(String.class)));
                                    }
                                }
                                """,
                        """
                                import org.mockito.ArgumentMatchers;

                                import static org.assertj.core.api.Assertions.assertThat;
                                import static org.mockito.Mockito.verify;
                                import static org.mockito.Mockito.when;

                                class ServiceTest {
                                    interface Repository {
                                        String find(String name);

                                        void saveAll(Iterable<?> names);

                                        void save(Object entity);
                                    }

                                    Repository repository;

                                    void test() {
                                        when(repository.find(ArgumentMatchers.contains("doe"))).thenReturn("john");
                                        verify(repository).saveAll(ArgumentMatchers.argThat(HamcrestAdapters.matching((Iterable<String> value) -> assertThat(value).contains("john"))));
                                        verify(repository).save(ArgumentMatchers.isA(String.class));
                                    }
                                }
                                """
                ),
                java(
                        null,
                        spec -> spec.path("HamcrestAdapters.java").after(actual -> assertThat(actual)
                                .contains("public static <T> ArgumentMatcher<T> matching(Consumer<? super T> requirements)",
                                        "import org.mockito.ArgumentMatcher;")
                                .doesNotContain("satisfying(", "jsonPath(")
                                .actual())
                )
        );
    }

    @Test
    void matchersMockitoHasItsOwnOf() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.hamcrest.Matchers;
                                import org.mockito.hamcrest.MockitoHamcrest;

                                import static org.mockito.Mockito.verify;

                                class A {
                                    interface Service {
                                        void call(String name, Object value, Object other, Object any);
                                    }

                                    Service service;
                                    Object expected;

                                    void test() {
                                        verify(service).call(MockitoHamcrest.argThat(Matchers.is("a")), MockitoHamcrest.argThat(Matchers.sameInstance(expected)),
                                            MockitoHamcrest.argThat(Matchers.nullValue()), MockitoHamcrest.argThat(Matchers.notNullValue()));
                                        verify(service).call(MockitoHamcrest.argThat(Matchers.startsWith("a")), MockitoHamcrest.argThat(Matchers.equalTo(1)),
                                            MockitoHamcrest.argThat(Matchers.is(Matchers.equalTo(expected))), MockitoHamcrest.argThat(Matchers.anything()));
                                    }
                                }
                                """,
                        """
                                import org.mockito.ArgumentMatchers;

                                import static org.mockito.Mockito.verify;

                                class A {
                                    interface Service {
                                        void call(String name, Object value, Object other, Object any);
                                    }

                                    Service service;
                                    Object expected;

                                    void test() {
                                        verify(service).call(ArgumentMatchers.eq("a"), ArgumentMatchers.same(expected),
                                            ArgumentMatchers.isNull(), ArgumentMatchers.notNull());
                                        verify(service).call(ArgumentMatchers.startsWith("a"), ArgumentMatchers.eq(1),
                                            ArgumentMatchers.eq(expected), ArgumentMatchers.any());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void primitiveArguments() {
        //language=java
        rewriteRun(
                java(
                        """
                                import static org.hamcrest.Matchers.greaterThan;
                                import static org.hamcrest.Matchers.lessThan;
                                import static org.mockito.Mockito.verify;
                                import static org.mockito.hamcrest.MockitoHamcrest.argThat;
                                import static org.mockito.hamcrest.MockitoHamcrest.intThat;

                                class A {
                                    interface Counter {
                                        void add(int amount);
                                    }

                                    Counter counter;

                                    void test() {
                                        verify(counter).add(intThat(greaterThan(5)));
                                        verify(counter).add(argThat(lessThan(10)));
                                    }
                                }
                                """,
                        """
                                import org.mockito.ArgumentMatchers;

                                import static org.assertj.core.api.Assertions.assertThat;
                                import static org.mockito.Mockito.verify;

                                class A {
                                    interface Counter {
                                        void add(int amount);
                                    }

                                    Counter counter;

                                    void test() {
                                        verify(counter).add(ArgumentMatchers.intThat(HamcrestAdapters.matching((Integer value) -> assertThat(value).isGreaterThan(5))));
                                        verify(counter).add(ArgumentMatchers.intThat(HamcrestAdapters.matching((Integer value) -> assertThat(value).isLessThan(10))));
                                    }
                                }
                                """
                ),
                java(null, spec -> spec.path("HamcrestAdapters.java").after(actual -> actual))
        );
    }

    @Test
    void castArgument() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.io.File;
                                import java.util.Collection;

                                import static org.hamcrest.Matchers.contains;
                                import static org.hamcrest.Matchers.hasItem;
                                import static org.mockito.Mockito.verify;
                                import static org.mockito.hamcrest.MockitoHamcrest.argThat;

                                class A {
                                    interface Accurev {
                                        void stat(Object files);
                                    }

                                    Accurev accurev;

                                    @SuppressWarnings("unchecked")
                                    void test(Collection<File> expected) {
                                        verify(accurev).stat((Collection<File>) argThat(hasItem(new File("dir"))));
                                        // the elements of an `Iterable<?>` can't be asserted on
                                        verify(accurev).stat((Collection<File>) argThat(contains(expected.toArray())));
                                    }
                                }
                                """,
                        """
                                import org.mockito.ArgumentMatchers;

                                import java.io.File;
                                import java.util.Collection;

                                import static org.assertj.core.api.Assertions.assertThat;
                                import static org.hamcrest.Matchers.contains;
                                import static org.mockito.Mockito.verify;
                                import static org.mockito.hamcrest.MockitoHamcrest.argThat;

                                class A {
                                    interface Accurev {
                                        void stat(Object files);
                                    }

                                    Accurev accurev;

                                    @SuppressWarnings("unchecked")
                                    void test(Collection<File> expected) {
                                        verify(accurev).stat((Collection<File>) ArgumentMatchers.argThat(HamcrestAdapters.matching((Iterable<File> value) -> assertThat(value).contains(new File("dir")))));
                                        // the elements of an `Iterable<?>` can't be asserted on
                                        verify(accurev).stat((Collection<File>) argThat(contains(expected.toArray())));
                                    }
                                }
                                """
                ),
                java(null, spec -> spec.path("HamcrestAdapters.java").after(actual -> actual))
        );
    }

    @Test
    void matcherThatNeedsAnotherAdapter() {
        //language=java
        rewriteRun(
                java(
                        """
                                package com.example;

                                import static org.hamcrest.Matchers.hasProperty;
                                import static org.hamcrest.Matchers.startsWith;
                                import static org.mockito.Mockito.verify;
                                import static org.mockito.hamcrest.MockitoHamcrest.argThat;

                                class A {
                                    public static class User {
                                        public String getName() {
                                            return "a";
                                        }
                                    }

                                    interface Repository {
                                        void save(User user);
                                    }

                                    Repository repository;

                                    void test() {
                                        verify(repository).save(argThat(hasProperty("name", startsWith("a"))));
                                    }
                                }
                                """,
                        """
                                package com.example;

                                import org.mockito.ArgumentMatchers;

                                import static org.assertj.core.api.Assertions.assertThat;
                                import static org.mockito.Mockito.verify;

                                class A {
                                    public static class User {
                                        public String getName() {
                                            return "a";
                                        }
                                    }

                                    interface Repository {
                                        void save(User user);
                                    }

                                    Repository repository;

                                    void test() {
                                        verify(repository).save(ArgumentMatchers.argThat(HamcrestAdapters.matching((A.User value) -> assertThat(value).satisfies(arg -> assertThat(HamcrestAdapters.<String>property(arg, "name")).startsWith("a")))));
                                    }
                                }
                                """
                ),
                java(null, spec -> spec.path("com/example/HamcrestAdapters.java").after(actual -> assertThat(actual)
                        .contains("public static <T> ArgumentMatcher<T> matching(", "public static <V> V property(Object bean, String name)")
                        .actual()))
        );
    }

    @Test
    void typeOfAnotherPackage() {
        //language=java
        rewriteRun(
                java(
                        """
                                package com.example.model;

                                public class Response {
                                    public boolean isReleased() {
                                        return true;
                                    }
                                }
                                """
                ),
                java(
                        """
                                package com.example.model;

                                public interface Communicator {
                                    void send(Response response);
                                }
                                """
                ),
                java(
                        """
                                package com.example;

                                import com.example.model.Communicator;

                                import static org.hamcrest.Matchers.hasToString;
                                import static org.mockito.Mockito.verify;
                                import static org.mockito.hamcrest.MockitoHamcrest.argThat;

                                class A {
                                    Communicator communicator;

                                    void test() {
                                        verify(communicator).send(argThat(hasToString("released")));
                                    }
                                }
                                """,
                        """
                                package com.example;

                                import com.example.model.Communicator;
                                import com.example.model.Response;
                                import org.mockito.ArgumentMatchers;

                                import static org.assertj.core.api.Assertions.assertThat;
                                import static org.mockito.Mockito.verify;

                                class A {
                                    Communicator communicator;

                                    void test() {
                                        verify(communicator).send(ArgumentMatchers.argThat(HamcrestAdapters.matching((Response value) -> assertThat(value).hasToString("released"))));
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

                                import static org.hamcrest.Matchers.is;
                                import static org.hamcrest.Matchers.not;
                                import static org.mockito.Mockito.verify;
                                import static org.mockito.hamcrest.MockitoHamcrest.argThat;

                                class A {
                                    interface Service {
                                        void call(String name);
                                    }

                                    static class NameMatcher extends BaseMatcher<String> {
                                        @Override
                                        public boolean matches(Object item) {
                                            return "a".equals(item);
                                        }

                                        @Override
                                        public void describeTo(Description description) {
                                        }
                                    }

                                    Service service;

                                    void test() {
                                        verify(service).call(argThat(new NameMatcher()));
                                        verify(service).call(argThat(is(new NameMatcher())));
                                        verify(service).call(argThat(not(new NameMatcher())));
                                    }
                                }
                                """
                )
        );
    }
}
