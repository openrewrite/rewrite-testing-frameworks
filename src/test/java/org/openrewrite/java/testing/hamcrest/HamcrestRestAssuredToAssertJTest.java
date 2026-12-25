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

class HamcrestRestAssuredToAssertJTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(),
                                "junit-jupiter-api-5",
                                "hamcrest-3",
                                "assertj-core-3",
                                "rest-assured-5"))
                .recipeFromResources("org.openrewrite.java.testing.hamcrest.MigrateHamcrestToAssertJ");
    }

    @DocumentExample
    @Test
    void checksOfMatchersBecomeAssertionsOfTheExtractedValues() {
        //language=java
        rewriteRun(
                java(
                        """
                                import static io.restassured.RestAssured.given;
                                import static org.hamcrest.Matchers.equalTo;
                                import static org.hamcrest.Matchers.hasItem;

                                class UserTest {
                                    void getsTheUser() {
                                        given()
                                            .when()
                                            .get("/users/1")
                                            .then()
                                            .statusCode(200)
                                            .body("name", equalTo("john"))
                                            .body("roles", hasItem("admin"));
                                    }
                                }
                                """,
                        """
                                import io.restassured.response.ValidatableResponse;

                                import static io.restassured.RestAssured.given;
                                import static org.assertj.core.api.Assertions.assertThat;

                                class UserTest {
                                    void getsTheUser() {
                                        ValidatableResponse response = given()
                                                .when()
                                                .get("/users/1")
                                                .then()
                                                .statusCode(200);
                                        assertThat(response.extract().<String>path("name")).isEqualTo("john");
                                        assertThat(response.extract().<Iterable<String>>path("roles")).contains("admin");
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void valueExtractedAfterTheChecksIsExtractedFromTheVariable() {
        //language=java
        rewriteRun(
                java(
                        """
                                import static io.restassured.RestAssured.given;
                                import static org.hamcrest.Matchers.is;

                                class UserTest {
                                    String createsTheUser() {
                                        String id = given().when().post("/users").then().statusCode(201).body("name", is("john")).extract().path("id");
                                        return id;
                                    }
                                }
                                """,
                        """
                                import io.restassured.response.ValidatableResponse;

                                import static io.restassured.RestAssured.given;
                                import static org.assertj.core.api.Assertions.assertThat;

                                class UserTest {
                                    String createsTheUser() {
                                        ValidatableResponse response = given().when().post("/users").then().statusCode(201);
                                        assertThat(response.extract().<String>path("name")).isEqualTo("john");
                                        String id = response.extract().path("id");
                                        return id;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void wholeBodyStatusCodeAndHeaderAndPairs() {
        //language=java
        rewriteRun(
                java(
                        """
                                import static io.restassured.RestAssured.get;
                                import static org.hamcrest.Matchers.containsString;
                                import static org.hamcrest.Matchers.equalTo;
                                import static org.hamcrest.Matchers.is;

                                class UserTest {
                                    void test() {
                                        get("/users")
                                            .then()
                                            .statusCode(equalTo(200))
                                            .header("Content-Type", containsString("json"))
                                            .body(containsString("john"))
                                            .body("size()", is(2), "[0].age", is(30));
                                    }
                                }
                                """,
                        """
                                import io.restassured.response.ValidatableResponse;

                                import static io.restassured.RestAssured.get;
                                import static org.assertj.core.api.Assertions.assertThat;

                                class UserTest {
                                    void test() {
                                        ValidatableResponse response = get("/users")
                                                .then();
                                        assertThat(response.extract().statusCode()).isEqualTo(200);
                                        assertThat(response.extract().header("Content-Type")).contains("json");
                                        assertThat(response.extract().asString()).contains("john");
                                        assertThat(response.extract().<Integer>path("size()")).isEqualTo(2);
                                        assertThat(response.extract().<Integer>path("[0].age")).isEqualTo(30);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void chainWithARootPathIsLeftAlone() {
        //language=java
        rewriteRun(
                java(
                        """
                                import static io.restassured.RestAssured.get;
                                import static org.hamcrest.Matchers.equalTo;

                                class UserTest {
                                    void test() {
                                        get("/users/1").then().rootPath("user").body("name", equalTo("john"));
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void assignedAndReturnedValues() {
        //language=java
        rewriteRun(
                java(
                        """
                                import io.restassured.response.Response;

                                import static io.restassured.RestAssured.get;
                                import static org.hamcrest.Matchers.equalTo;

                                class UserTest {
                                    Response response;

                                    String test(String doc) {
                                        response = get("/env").then().statusCode(201).body(equalTo(doc)).extract().response();
                                        return get("/env").then().body("name", equalTo("name1")).extract().header("Location");
                                    }
                                }
                                """,
                        """
                                import io.restassured.response.Response;
                                import io.restassured.response.ValidatableResponse;

                                import static io.restassured.RestAssured.get;
                                import static org.assertj.core.api.Assertions.assertThat;

                                class UserTest {
                                    Response response;

                                    String test(String doc) {
                                        ValidatableResponse response1 = get("/env").then().statusCode(201);
                                        assertThat(response1.extract().asString()).isEqualTo(doc);
                                        response = response1.extract().response();
                                        ValidatableResponse response2 = get("/env").then();
                                        assertThat(response2.extract().<String>path("name")).isEqualTo("name1");
                                        return response2.extract().header("Location");
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void namesDoNotClash() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.Map;

                                import static io.restassured.RestAssured.get;
                                import static org.hamcrest.Matchers.containsString;

                                class UserTest {
                                    void test(Map<String, Object> status) {
                                        get("/health").then().statusCode(200).and().body(containsString("OK"));
                                        get("/ready").then().assertThat().body(containsString("OK"));
                                        Object response = status.get("status");
                                    }
                                }
                                """,
                        """
                                import io.restassured.response.ValidatableResponse;

                                import java.util.Map;

                                import static io.restassured.RestAssured.get;
                                import static org.assertj.core.api.Assertions.assertThat;

                                class UserTest {
                                    void test(Map<String, Object> status) {
                                        ValidatableResponse response1 = get("/health").then().statusCode(200);
                                        assertThat(response1.extract().asString()).contains("OK");
                                        ValidatableResponse response2 = get("/ready").then();
                                        assertThat(response2.extract().asString()).contains("OK");
                                        Object response = status.get("status");
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void chainsThatCantBeSplitAreLeftAlone() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.hamcrest.BaseMatcher;
                                import org.hamcrest.Description;
                                import org.hamcrest.Matcher;

                                import static io.restassured.RestAssured.get;
                                import static org.hamcrest.Matchers.equalTo;

                                class UserTest {
                                    static Matcher<Object> anything() {
                                        return new BaseMatcher<Object>() {
                                            @Override
                                            public boolean matches(Object actual) {
                                                return true;
                                            }

                                            @Override
                                            public void describeTo(Description description) {
                                            }
                                        };
                                    }

                                    void test() {
                                        // a matcher of the project's own
                                        get("/users/1").then().body("name", anything());
                                        // a check before `log().all()` would stay in the chain
                                        get("/users/1").then().body("name", equalTo("john")).log().all().statusCode(200);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void wildcardsOfTheMatchersTypeAreReplacedByTheirBounds() {
        //language=java
        rewriteRun(
                java(
                        """
                                import static io.restassured.RestAssured.get;
                                import static org.hamcrest.Matchers.hasKey;
                                import static org.hamcrest.Matchers.not;

                                class ModuleTest {
                                    void test() {
                                        get("/modules/1").then().body("consumesEvents[1]", not(hasKey("optional")));
                                    }
                                }
                                """,
                        """
                                import io.restassured.response.ValidatableResponse;

                                import java.util.Map;

                                import static io.restassured.RestAssured.get;
                                import static org.assertj.core.api.Assertions.assertThat;

                                class ModuleTest {
                                    void test() {
                                        ValidatableResponse response = get("/modules/1").then();
                                        assertThat(response.extract().<Map<String, Object>>path("consumesEvents[1]")).doesNotContainKey("optional");
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void commentOfTheStatementIsKept() {
        //language=java
        rewriteRun(
                java(
                        """
                                import static io.restassured.RestAssured.expect;
                                import static io.restassured.RestAssured.get;
                                import static org.hamcrest.Matchers.containsString;

                                class UserTest {
                                    void test() {
                                        // checked after the request
                                        get("/users/1").then().body(containsString("john"));
                                        // checked when the request is sent
                                        expect().body(containsString("john")).when().get("/users/1");
                                    }
                                }
                                """,
                        """
                                import io.restassured.RestAssured;
                                import io.restassured.response.ValidatableResponse;

                                import static io.restassured.RestAssured.get;
                                import static org.assertj.core.api.Assertions.assertThat;

                                class UserTest {
                                    void test() {
                                        // checked after the request
                                        ValidatableResponse response = get("/users/1").then();
                                        assertThat(response.extract().asString()).contains("john");
                                        // checked when the request is sent
                                        ValidatableResponse response1 = RestAssured.given().when().get("/users/1").then();
                                        assertThat(response1.extract().asString()).contains("john");
                                    }
                                }
                                """
                )
        );
    }
}
