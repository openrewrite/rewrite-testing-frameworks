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

/// The migration of the Hamcrest matchers that Spring's MockMvc takes, run as part of `MigrateHamcrestToAssertJ`.
class HamcrestMockMvcToAssertJTest implements RewriteTest {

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

    @DocumentExample
    @Test
    void jsonPathMatchersOfAJHipsterResourceTest() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.springframework.test.web.servlet.MockMvc;

                                import static org.hamcrest.Matchers.containsInAnyOrder;
                                import static org.hamcrest.Matchers.hasItem;
                                import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
                                import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

                                class UserResourceIT {
                                    private static final String DEFAULT_LOGIN = "johndoe";
                                    MockMvc restUserMockMvc;

                                    void getAllUsers(Long id) throws Exception {
                                        restUserMockMvc.perform(get("/api/users"))
                                            .andExpect(jsonPath("$.[*].id").value(hasItem(id.intValue())))
                                            .andExpect(jsonPath("$.[*].login").value(hasItem(DEFAULT_LOGIN)));
                                    }

                                    void getAuthorities() throws Exception {
                                        restUserMockMvc.perform(get("/api/authorities"))
                                            .andExpect(jsonPath("$").value(containsInAnyOrder("ROLE_USER", "ROLE_ADMIN")));
                                    }
                                }
                                """,
                        """
                                import org.springframework.test.web.servlet.MockMvc;

                                import java.util.List;

                                import static org.assertj.core.api.Assertions.assertThat;
                                import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

                                class UserResourceIT {
                                    private static final String DEFAULT_LOGIN = "johndoe";
                                    MockMvc restUserMockMvc;

                                    void getAllUsers(Long id) throws Exception {
                                        restUserMockMvc.perform(get("/api/users"))
                                            .andExpect(HamcrestAdapters.jsonPath("$.[*].id", (List<Integer> value) -> assertThat(value).contains(id.intValue())))
                                            .andExpect(HamcrestAdapters.jsonPath("$.[*].login", (List<String> value) -> assertThat(value).contains(DEFAULT_LOGIN)));
                                    }

                                    void getAuthorities() throws Exception {
                                        restUserMockMvc.perform(get("/api/authorities"))
                                            .andExpect(HamcrestAdapters.jsonPath("$", (List<String> value) -> assertThat(value).containsExactlyInAnyOrder("ROLE_USER", "ROLE_ADMIN")));
                                    }
                                }
                                """
                ),
                java(
                        null,
                        spec -> spec.path("HamcrestAdapters.java").after(actual -> assertThat(actual)
                                .contains("public static <T> ResultMatcher jsonPath(String expression, Consumer<T> requirements)",
                                        "import com.jayway.jsonpath.JsonPath;")
                                .doesNotContain("satisfying(", "header(", "content(")
                                .actual())
                )
        );
    }

    @Test
    void equalityOfAJsonPathUsesMockMvcsOwnValue() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.springframework.test.web.servlet.ResultActions;

                                import static org.hamcrest.Matchers.equalTo;
                                import static org.hamcrest.Matchers.is;
                                import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

                                class A {
                                    void test(ResultActions result) throws Exception {
                                        result.andExpect(jsonPath("$.page.size", is(20)))
                                            .andExpect(jsonPath("$.name").value(equalTo("a")));
                                    }
                                }
                                """,
                        """
                                import org.springframework.test.web.servlet.ResultActions;

                                import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

                                class A {
                                    void test(ResultActions result) throws Exception {
                                        result.andExpect(jsonPath("$.page.size").value(20))
                                            .andExpect(jsonPath("$.name").value("a"));
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void headersAndContent() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.springframework.test.web.servlet.ResultActions;

                                import static org.hamcrest.Matchers.containsString;
                                import static org.hamcrest.Matchers.emptyString;
                                import static org.hamcrest.Matchers.not;
                                import static org.hamcrest.Matchers.nullValue;
                                import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
                                import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

                                class A {
                                    void test(ResultActions result) throws Exception {
                                        result.andExpect(header().string("Authorization", not(nullValue())))
                                            .andExpect(header().string("Authorization", not(emptyString())))
                                            .andExpect(content().string(containsString("token")));
                                    }
                                }
                                """,
                        """
                                import org.springframework.test.web.servlet.ResultActions;

                                import static org.assertj.core.api.Assertions.assertThat;
                                import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

                                class A {
                                    void test(ResultActions result) throws Exception {
                                        result.andExpect(header().exists("Authorization"))
                                            .andExpect(HamcrestAdapters.header("Authorization", (String value) -> assertThat(value).isNotEmpty()))
                                            .andExpect(HamcrestAdapters.content((String value) -> assertThat(value).contains("token")));
                                    }
                                }
                                """
                ),
                java(
                        null,
                        spec -> spec.path("HamcrestAdapters.java").after(actual -> assertThat(actual)
                                .contains("public static ResultMatcher header(String name, Requirements requirements)",
                                        "public static ResultMatcher content(Requirements requirements)",
                                        "void accept(String value) throws Exception;")
                                .doesNotContain("jsonPath(")
                                .actual())
                )
        );
    }

    @Test
    void jsonPathWithArgumentsAndSize() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.springframework.test.web.servlet.ResultActions;

                                import static org.hamcrest.Matchers.hasSize;
                                import static org.hamcrest.Matchers.startsWith;
                                import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

                                class A {
                                    void test(ResultActions result, int i) throws Exception {
                                        result.andExpect(jsonPath("$.content", hasSize(2)))
                                            .andExpect(jsonPath("$.content[%d].name", i).value(startsWith("a")));
                                    }
                                }
                                """,
                        """
                                import org.springframework.test.web.servlet.ResultActions;

                                import java.util.List;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class A {
                                    void test(ResultActions result, int i) throws Exception {
                                        result.andExpect(HamcrestAdapters.jsonPath("$.content", (List<Object> value) -> assertThat(value).hasSize(2)))
                                            .andExpect(HamcrestAdapters.jsonPath(String.format("$.content[%d].name", i), (String value) -> assertThat(value).startsWith("a")));
                                    }
                                }
                                """
                ),
                java(null, spec -> spec.path("HamcrestAdapters.java").after(actual -> actual))
        );
    }

    @Test
    void nestedMatchersOfJsonPathItems() {
        // a matcher of the project's own stays in a Hamcrest assertion, which compiles next to AssertJ's
        //language=java
        rewriteRun(
                java(
                        """
                                import java.math.BigDecimal;
                                import org.hamcrest.Matcher;
                                import org.hamcrest.Matchers;
                                import org.springframework.test.web.servlet.ResultActions;

                                import static org.hamcrest.Matchers.containsString;
                                import static org.hamcrest.Matchers.hasItem;
                                import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

                                class A {
                                    static Matcher<Number> sameNumber(BigDecimal number) {
                                        return Matchers.any(Number.class);
                                    }

                                    void test(ResultActions result, String date, BigDecimal balance) throws Exception {
                                        result.andExpect(jsonPath("$.[*].tokenDate").value(hasItem(containsString(date))))
                                            .andExpect(jsonPath("$.[*].balance").value(hasItem(sameNumber(balance))));
                                    }
                                }
                                """,
                        """
                                import java.math.BigDecimal;
                                import java.util.List;

                                import org.hamcrest.Matcher;
                                import org.hamcrest.MatcherAssert;
                                import org.hamcrest.Matchers;
                                import org.springframework.test.web.servlet.ResultActions;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class A {
                                    static Matcher<Number> sameNumber(BigDecimal number) {
                                        return Matchers.any(Number.class);
                                    }

                                    void test(ResultActions result, String date, BigDecimal balance) throws Exception {
                                        result.andExpect(HamcrestAdapters.jsonPath("$.[*].tokenDate", (List<String> value) -> assertThat(value).anySatisfy(arg -> assertThat(arg).contains(date))))
                                            .andExpect(HamcrestAdapters.jsonPath("$.[*].balance", (List<Number> value) -> assertThat(value).anySatisfy(arg -> MatcherAssert.assertThat(arg, sameNumber(balance)))));
                                    }
                                }
                                """
                ),
                java(null, spec -> spec.path("HamcrestAdapters.java").after(actual -> actual))
        );
    }

    @Test
    void negatedAndCombinedMatchersOfAJsonPath() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.springframework.test.web.servlet.ResultActions;

                                import static org.hamcrest.Matchers.*;
                                import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

                                class A {
                                    void test(ResultActions result) throws Exception {
                                        result.andExpect(jsonPath("$.[*].name").value(not(hasItem("deleted"))))
                                            .andExpect(jsonPath("$.content", allOf(notNullValue(), hasSize(2))))
                                            .andExpect(jsonPath("$.labels", hasEntry("env", "prod")))
                                            .andExpect(jsonPath("$.count", greaterThan(0)));
                                    }
                                }
                                """,
                        """
                                import org.assertj.core.api.Assertions;
                                import org.springframework.test.web.servlet.ResultActions;

                                import java.util.List;
                                import java.util.Map;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class A {
                                    void test(ResultActions result) throws Exception {
                                        result.andExpect(HamcrestAdapters.jsonPath("$.[*].name", (List<String> value) -> assertThat(value).doesNotContain("deleted")))
                                            .andExpect(HamcrestAdapters.jsonPath("$.content", (List<Object> value) -> Assertions.<List<Object>>assertThat(value).isNotNull().hasSize(2)))
                                            .andExpect(HamcrestAdapters.jsonPath("$.labels", (Map<String, String> value) -> assertThat(value).containsEntry("env", "prod")))
                                            .andExpect(HamcrestAdapters.jsonPath("$.count", (Integer value) -> assertThat(value).isGreaterThan(0)));
                                    }
                                }
                                """
                ),
                java(null, spec -> spec.path("HamcrestAdapters.java").after(actual -> actual))
        );
    }

    @Test
    void headerWithoutExistsInSpring4() {
        //language=java
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(),
                                "hamcrest-3",
                                "assertj-core-3",
                                "spring-test-4")),
                java(
                        """
                                import org.springframework.test.web.servlet.ResultActions;

                                import static org.hamcrest.Matchers.notNullValue;
                                import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

                                class A {
                                    void test(ResultActions result) throws Exception {
                                        result.andExpect(header().string("Authorization", notNullValue()));
                                    }
                                }
                                """,
                        """
                                import org.springframework.test.web.servlet.ResultActions;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class A {
                                    void test(ResultActions result) throws Exception {
                                        result.andExpect(HamcrestAdapters.header("Authorization", (String value) -> assertThat(value).isNotNull()));
                                    }
                                }
                                """
                ),
                java(null, spec -> spec.path("HamcrestAdapters.java").after(actual -> actual))
        );
    }

    @Test
    void expectedValueThatMayThrow() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.springframework.test.web.servlet.ResultActions;

                                import static org.hamcrest.Matchers.equalToIgnoringCase;
                                import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;

                                class A {
                                    String json(Object o) throws java.io.IOException {
                                        return o.toString();
                                    }

                                    void test(ResultActions result, Object user) throws Exception {
                                        result.andExpect(content().string(equalToIgnoringCase(json(user))));
                                    }
                                }
                                """,
                        """
                                import org.springframework.test.web.servlet.ResultActions;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class A {
                                    String json(Object o) throws java.io.IOException {
                                        return o.toString();
                                    }

                                    void test(ResultActions result, Object user) throws Exception {
                                        result.andExpect(HamcrestAdapters.content((String value) -> assertThat(value).isEqualToIgnoringCase(json(user))));
                                    }
                                }
                                """
                ),
                java(null, spec -> spec.path("HamcrestAdapters.java").after(actual -> actual))
        );
    }

    @Test
    void jsonPathWhoseExpectedValueMayThrowStays() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.springframework.test.web.servlet.ResultActions;

                                import static org.hamcrest.Matchers.hasItem;
                                import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

                                class A {
                                    String json(Object o) throws java.io.IOException {
                                        return o.toString();
                                    }

                                    void test(ResultActions result, Object user) throws Exception {
                                        result.andExpect(jsonPath("$.[*].user").value(hasItem(json(user))));
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void customMatcherStays() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.hamcrest.Matcher;
                                import org.springframework.test.web.servlet.ResultActions;

                                import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

                                class A {
                                    void test(ResultActions result, Matcher<Object> custom) throws Exception {
                                        result.andExpect(jsonPath("$.name", custom));
                                    }
                                }
                                """
                )
        );
    }
}
