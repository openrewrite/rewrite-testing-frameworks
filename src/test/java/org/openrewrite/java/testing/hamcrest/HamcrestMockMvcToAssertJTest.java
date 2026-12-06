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
              .contains("public static ResultMatcher header(String name, Consumer<String> requirements)",
                "public static ResultMatcher content(Consumer<String> requirements)")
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
