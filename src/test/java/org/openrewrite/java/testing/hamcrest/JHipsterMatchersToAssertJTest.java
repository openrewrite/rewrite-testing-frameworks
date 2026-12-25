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

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.java.Assertions.java;

/// The migration of the matchers JHipster generates in its `TestUtil`, run as part of `MigrateHamcrestToAssertJ`.
class JHipsterMatchersToAssertJTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(),
                                "junit-jupiter-api-5",
                                "hamcrest-3",
                                "assertj-core-3",
                                "spring-test-6"))
                .recipeFromResources("org.openrewrite.java.testing.hamcrest.MigrateHamcrestToAssertJ");
    }

    @Language("java")
    private static final String TEST_UTIL = """
            package com.example.web.rest;

            import static org.assertj.core.api.Assertions.assertThat;

            import java.math.BigDecimal;
            import java.time.ZonedDateTime;
            import java.time.format.DateTimeParseException;
            import org.hamcrest.Description;
            import org.hamcrest.TypeSafeDiagnosingMatcher;
            import org.hamcrest.TypeSafeMatcher;

            /**
             * Utility class for testing REST controllers.
             */
            public final class TestUtil {

                /**
                 * A matcher that tests that the examined string represents the same instant as the reference datetime.
                 */
                public static class ZonedDateTimeMatcher extends TypeSafeDiagnosingMatcher<String> {

                    private final ZonedDateTime date;

                    public ZonedDateTimeMatcher(ZonedDateTime date) {
                        this.date = date;
                    }

                    @Override
                    protected boolean matchesSafely(String item, Description mismatchDescription) {
                        try {
                            if (!date.isEqual(ZonedDateTime.parse(item))) {
                                mismatchDescription.appendText("was ").appendValue(item);
                                return false;
                            }
                            return true;
                        } catch (DateTimeParseException e) {
                            mismatchDescription.appendText("was ").appendValue(item).appendText(", which could not be parsed as a ZonedDateTime");
                            return false;
                        }
                    }

                    @Override
                    public void describeTo(Description description) {
                        description.appendText("a String representing the same Instant as ").appendValue(date);
                    }
                }

                /**
                 * Creates a matcher that matches when the examined string represents the same instant as the reference datetime.
                 *
                 * @param date the reference datetime against which the examined string is checked.
                 */
                public static ZonedDateTimeMatcher sameInstant(ZonedDateTime date) {
                    return new ZonedDateTimeMatcher(date);
                }

                /**
                 * A matcher that tests that the examined number represents the same value - it can be Long, Double, etc - as the reference BigDecimal.
                 */
                public static class NumberMatcher extends TypeSafeMatcher<Number> {

                    final BigDecimal value;

                    public NumberMatcher(BigDecimal value) {
                        this.value = value;
                    }

                    @Override
                    public void describeTo(Description description) {
                        description.appendText("a numeric value is ").appendValue(value);
                    }

                    @Override
                    protected boolean matchesSafely(Number item) {
                        BigDecimal bigDecimal = asDecimal(item);
                        return bigDecimal != null && value.compareTo(bigDecimal) == 0;
                    }

                    private static BigDecimal asDecimal(Number item) {
                        if (item == null) {
                            return null;
                        }
                        if (item instanceof BigDecimal) {
                            return (BigDecimal) item;
                        } else if (item instanceof Long) {
                            return BigDecimal.valueOf((Long) item);
                        } else if (item instanceof Integer) {
                            return BigDecimal.valueOf((Integer) item);
                        }
                        return BigDecimal.valueOf(item.doubleValue());
                    }
                }

                /**
                 * Creates a matcher that matches when the examined number represents the same value as the reference BigDecimal.
                 *
                 * @param number the reference BigDecimal against which the examined number is checked.
                 */
                public static NumberMatcher sameNumber(BigDecimal number) {
                    return new NumberMatcher(number);
                }

                public static <T> void equalsVerifier(Class<T> clazz) throws Exception {
                    T domainObject1 = clazz.getConstructor().newInstance();
                    assertThat(domainObject1).isEqualTo(domainObject1);
                }

                private TestUtil() {}
            }
            """;

    @Language("java")
    private static final String TEST_UTIL_AFTER = """
            package com.example.web.rest;

            import static org.assertj.core.api.Assertions.assertThat;

            import java.math.BigDecimal;
            import java.time.ZonedDateTime;
            import java.util.function.Consumer;

            /**
             * Utility class for testing REST controllers.
             */
            public final class TestUtil {

                /**
                 * Creates a requirement that the examined string represents the same instant as the reference datetime.
                 *
                 * @param date the reference datetime against which the examined string is checked.
                 */
                public static Consumer<String> sameInstant(ZonedDateTime date) {
                    return item -> assertThat(ZonedDateTime.parse(item).toInstant()).isEqualTo(date.toInstant());
                }

                /**
                 * Creates a requirement that the examined number represents the same value as the reference BigDecimal.
                 *
                 * @param number the reference BigDecimal against which the examined number is checked.
                 */
                public static Consumer<Number> sameNumber(BigDecimal number) {
                    return item -> assertThat(asDecimal(item)).isEqualByComparingTo(number);
                }

                private static BigDecimal asDecimal(Number item) {
                    if (item == null) {
                        return null;
                    }
                    if (item instanceof BigDecimal) {
                        return (BigDecimal) item;
                    } else if (item instanceof Long) {
                        return BigDecimal.valueOf((Long) item);
                    } else if (item instanceof Integer) {
                        return BigDecimal.valueOf((Integer) item);
                    }
                    return BigDecimal.valueOf(item.doubleValue());
                }

                public static <T> void equalsVerifier(Class<T> clazz) throws Exception {
                    T domainObject1 = clazz.getConstructor().newInstance();
                    assertThat(domainObject1).isEqualTo(domainObject1);
                }

                private TestUtil() {}
            }
            """;

    private static final String TEST_UTIL_PATH = "com/example/web/rest/TestUtil.java";

    @DocumentExample
    @Test
    void jhipsterMatchersBecomeRequirements() {
        //language=java
        rewriteRun(
                // the matchers become requirements once the cycle before has made each use the matcher of an assertion
                spec -> spec.expectedCyclesThatMakeChanges(2),
                java(TEST_UTIL, TEST_UTIL_AFTER, spec -> spec.path(TEST_UTIL_PATH)),
                java(
                        """
                                package com.example.web.rest;

                                import java.math.BigDecimal;
                                import java.time.ZonedDateTime;
                                import org.springframework.test.web.servlet.MockMvc;

                                import static com.example.web.rest.TestUtil.sameInstant;
                                import static com.example.web.rest.TestUtil.sameNumber;
                                import static org.hamcrest.Matchers.hasItem;
                                import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
                                import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

                                class OperationResourceIT {
                                    private static final ZonedDateTime DEFAULT_DATE = ZonedDateTime.now();
                                    private static final BigDecimal DEFAULT_AMOUNT = new BigDecimal(1);
                                    MockMvc restOperationMockMvc;

                                    void getAllOperations() throws Exception {
                                        restOperationMockMvc.perform(get("/api/operations"))
                                            .andExpect(jsonPath("$.[*].date").value(hasItem(sameInstant(DEFAULT_DATE))))
                                            .andExpect(jsonPath("$.[*].amount").value(hasItem(sameNumber(DEFAULT_AMOUNT))));
                                    }

                                    void getOperation() throws Exception {
                                        restOperationMockMvc.perform(get("/api/operations/1"))
                                            .andExpect(jsonPath("$.date").value(sameInstant(DEFAULT_DATE)))
                                            .andExpect(jsonPath("$.amount").value(sameNumber(DEFAULT_AMOUNT)));
                                    }
                                }
                                """,
                        """
                                package com.example.web.rest;

                                import java.math.BigDecimal;
                                import java.time.ZonedDateTime;
                                import java.util.List;

                                import org.springframework.test.web.servlet.MockMvc;

                                import static com.example.web.rest.TestUtil.sameInstant;
                                import static com.example.web.rest.TestUtil.sameNumber;
                                import static org.assertj.core.api.Assertions.assertThat;
                                import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

                                class OperationResourceIT {
                                    private static final ZonedDateTime DEFAULT_DATE = ZonedDateTime.now();
                                    private static final BigDecimal DEFAULT_AMOUNT = new BigDecimal(1);
                                    MockMvc restOperationMockMvc;

                                    void getAllOperations() throws Exception {
                                        restOperationMockMvc.perform(get("/api/operations"))
                                            .andExpect(HamcrestAdapters.jsonPath("$.[*].date", (List<String> value) -> assertThat(value).anySatisfy(sameInstant(DEFAULT_DATE))))
                                            .andExpect(HamcrestAdapters.jsonPath("$.[*].amount", (List<Number> value) -> assertThat(value).anySatisfy(sameNumber(DEFAULT_AMOUNT))));
                                    }

                                    void getOperation() throws Exception {
                                        restOperationMockMvc.perform(get("/api/operations/1"))
                                            .andExpect(HamcrestAdapters.jsonPath("$.date", sameInstant(DEFAULT_DATE)))
                                            .andExpect(HamcrestAdapters.jsonPath("$.amount", sameNumber(DEFAULT_AMOUNT)));
                                    }
                                }
                                """
                ),
                java(
                        null,
                        spec -> spec.path("com/example/web/rest/HamcrestAdapters.java").after(actual -> assertThat(actual)
                                .contains("public static <T> ResultMatcher jsonPath(String expression, Consumer<T> requirements)")
                                .doesNotContain("org.hamcrest")
                                .actual())
                )
        );
    }

    @Test
    void unusedJHipsterMatchersBecomeRequirements() {
        // most JHipster applications never call the matchers their TestUtil declares
        rewriteRun(
                java(TEST_UTIL, TEST_UTIL_AFTER, spec -> spec.path(TEST_UTIL_PATH))
        );
    }

    @Test
    void aJHipsterMatcherUsedOtherwiseStaysAMatcher() {
        //language=java
        rewriteRun(
                // `sameNumber` isn't used, so it becomes a requirement on its own
                java(TEST_UTIL,
                        """
                                package com.example.web.rest;

                                import static org.assertj.core.api.Assertions.assertThat;

                                import java.math.BigDecimal;
                                import java.time.ZonedDateTime;
                                import java.time.format.DateTimeParseException;
                                import java.util.function.Consumer;

                                import org.hamcrest.Description;
                                import org.hamcrest.TypeSafeDiagnosingMatcher;

                                /**
                                 * Utility class for testing REST controllers.
                                 */
                                public final class TestUtil {

                                    /**
                                     * A matcher that tests that the examined string represents the same instant as the reference datetime.
                                     */
                                    public static class ZonedDateTimeMatcher extends TypeSafeDiagnosingMatcher<String> {

                                        private final ZonedDateTime date;

                                        public ZonedDateTimeMatcher(ZonedDateTime date) {
                                            this.date = date;
                                        }

                                        @Override
                                        protected boolean matchesSafely(String item, Description mismatchDescription) {
                                            try {
                                                if (!date.isEqual(ZonedDateTime.parse(item))) {
                                                    mismatchDescription.appendText("was ").appendValue(item);
                                                    return false;
                                                }
                                                return true;
                                            } catch (DateTimeParseException e) {
                                                mismatchDescription.appendText("was ").appendValue(item).appendText(", which could not be parsed as a ZonedDateTime");
                                                return false;
                                            }
                                        }

                                        @Override
                                        public void describeTo(Description description) {
                                            description.appendText("a String representing the same Instant as ").appendValue(date);
                                        }
                                    }

                                    /**
                                     * Creates a matcher that matches when the examined string represents the same instant as the reference datetime.
                                     *
                                     * @param date the reference datetime against which the examined string is checked.
                                     */
                                    public static ZonedDateTimeMatcher sameInstant(ZonedDateTime date) {
                                        return new ZonedDateTimeMatcher(date);
                                    }

                                    /**
                                     * Creates a requirement that the examined number represents the same value as the reference BigDecimal.
                                     *
                                     * @param number the reference BigDecimal against which the examined number is checked.
                                     */
                                    public static Consumer<Number> sameNumber(BigDecimal number) {
                                        return item -> assertThat(asDecimal(item)).isEqualByComparingTo(number);
                                    }

                                    private static BigDecimal asDecimal(Number item) {
                                        if (item == null) {
                                            return null;
                                        }
                                        if (item instanceof BigDecimal) {
                                            return (BigDecimal) item;
                                        } else if (item instanceof Long) {
                                            return BigDecimal.valueOf((Long) item);
                                        } else if (item instanceof Integer) {
                                            return BigDecimal.valueOf((Integer) item);
                                        }
                                        return BigDecimal.valueOf(item.doubleValue());
                                    }

                                    public static <T> void equalsVerifier(Class<T> clazz) throws Exception {
                                        T domainObject1 = clazz.getConstructor().newInstance();
                                        assertThat(domainObject1).isEqualTo(domainObject1);
                                    }

                                    private TestUtil() {}
                                }
                                """,
                        spec -> spec.path(TEST_UTIL_PATH)),
                java(
                        """
                                package com.example.web.rest;

                                import java.time.ZonedDateTime;
                                import org.hamcrest.Matcher;

                                class A {
                                    Matcher<String> now = TestUtil.sameInstant(ZonedDateTime.now());
                                }
                                """
                )
        );
    }

    @Test
    void matchersThatOnlyLookLikeJHipstersStayMatchers() {
        //language=java
        rewriteRun(
                java(
                        """
                                package com.example.web.rest;

                                import java.time.ZonedDateTime;
                                import org.hamcrest.Description;
                                import org.hamcrest.TypeSafeDiagnosingMatcher;

                                public final class TestUtil {
                                    public static class ZonedDateTimeMatcher extends TypeSafeDiagnosingMatcher<String> {
                                        private final ZonedDateTime date;

                                        public ZonedDateTimeMatcher(ZonedDateTime date) {
                                            this.date = date;
                                        }

                                        @Override
                                        protected boolean matchesSafely(String item, Description mismatchDescription) {
                                            return date.equals(ZonedDateTime.parse(item));
                                        }

                                        @Override
                                        public void describeTo(Description description) {
                                            description.appendText("the same date and zone as ").appendValue(date);
                                        }
                                    }

                                    public static ZonedDateTimeMatcher sameInstant(ZonedDateTime date) {
                                        return new ZonedDateTimeMatcher(date);
                                    }
                                }
                                """,
                        spec -> spec.path(TEST_UTIL_PATH)
                )
        );
    }

    @Test
    void numberMatcherOfNewerJHipster() {
        //language=java
        rewriteRun(
                java(
                        """
                                package com.example.web.rest;

                                import java.math.BigDecimal;
                                import org.hamcrest.Description;
                                import org.hamcrest.TypeSafeMatcher;

                                public final class TestUtil {
                                    public static class NumberMatcher extends TypeSafeMatcher<Number> {

                                        final BigDecimal value;

                                        public NumberMatcher(BigDecimal value) {
                                            this.value = value;
                                        }

                                        @Override
                                        public void describeTo(Description description) {
                                            description.appendText("a numeric value is ").appendValue(value);
                                        }

                                        @Override
                                        protected boolean matchesSafely(Number item) {
                                            BigDecimal bigDecimal = asDecimal(item);
                                            return bigDecimal != null && value.compareTo(bigDecimal) == 0;
                                        }

                                        private static BigDecimal asDecimal(Number item) {
                                            return switch (item) {
                                                case null -> null;
                                                case BigDecimal bigDecimal -> bigDecimal;
                                                case Long l -> BigDecimal.valueOf(l);
                                                case Integer i -> BigDecimal.valueOf(i);
                                                case Double v -> BigDecimal.valueOf(v);
                                                case Float v -> BigDecimal.valueOf(v);
                                                default -> BigDecimal.valueOf(item.doubleValue());
                                            };
                                        }
                                    }

                                    public static NumberMatcher sameNumber(BigDecimal number) {
                                        return new NumberMatcher(number);
                                    }
                                }
                                """,
                        """
                                package com.example.web.rest;

                                import java.math.BigDecimal;
                                import java.util.function.Consumer;

                                import static org.assertj.core.api.Assertions.assertThat;

                                public final class TestUtil {

                                    public static Consumer<Number> sameNumber(BigDecimal number) {
                                        return item -> assertThat(asDecimal(item)).isEqualByComparingTo(number);
                                    }

                                    private static BigDecimal asDecimal(Number item) {
                                        return switch (item) {
                                            case null -> null;
                                            case BigDecimal bigDecimal -> bigDecimal;
                                            case Long l -> BigDecimal.valueOf(l);
                                            case Integer i -> BigDecimal.valueOf(i);
                                            case Double v -> BigDecimal.valueOf(v);
                                            case Float v -> BigDecimal.valueOf(v);
                                            default -> BigDecimal.valueOf(item.doubleValue());
                                        };
                                    }
                                }
                                """,
                        spec -> spec.path(TEST_UTIL_PATH)
                )
        );
    }
}
