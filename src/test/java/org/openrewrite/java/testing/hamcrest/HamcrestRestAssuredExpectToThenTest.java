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

class HamcrestRestAssuredExpectToThenTest implements RewriteTest {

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
    void checksDeclaredBeforeTheRequest() {
        //language=java
        rewriteRun(
                java(
                        """
                                import io.restassured.specification.RequestSpecification;
                                import org.hamcrest.Matchers;

                                class UpdateDocumentIT {
                                    void updatesTheTtl(RequestSpecification request, String url, String ttl) {
                                        request
                                            .contentType("application/json")
                                            .expect()
                                            .statusCode(200)
                                            .body("ttl", Matchers.equalTo(ttl))
                                            .when()
                                            .patch(url);
                                    }
                                }
                                """,
                        """
                                import io.restassured.response.ValidatableResponse;
                                import io.restassured.specification.RequestSpecification;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class UpdateDocumentIT {
                                    void updatesTheTtl(RequestSpecification request, String url, String ttl) {
                                        ValidatableResponse response = request
                                                .contentType("application/json")
                                                .when()
                                                .patch(url)
                                                .then()
                                                .statusCode(200);
                                        assertThat(response.extract().<String>path("ttl")).isEqualTo(ttl);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void staticExpectAndAResponseThatIsUsed() {
        //language=java
        rewriteRun(
                java(
                        """
                                import io.restassured.response.Response;

                                import static io.restassured.RestAssured.expect;
                                import static org.hamcrest.Matchers.equalTo;
                                import static org.hamcrest.Matchers.is;
                                import static org.hamcrest.Matchers.nullValue;

                                class CharsetTest {
                                    byte[] test() {
                                        expect().statusCode(200).and().body(equalTo("GET asd")).when().get("/asd");
                                        Response response = expect().header("Content-Type", is(nullValue()))
                                                .when().get("/default-charset");
                                        return response.body().asByteArray();
                                    }
                                }
                                """,
                        """
                                import io.restassured.RestAssured;
                                import io.restassured.response.Response;
                                import io.restassured.response.ValidatableResponse;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class CharsetTest {
                                    byte[] test() {
                                        ValidatableResponse response1 = RestAssured.given().when().get("/asd").then().statusCode(200);
                                        assertThat(response1.extract().asString()).isEqualTo("GET asd");
                                        ValidatableResponse response2 = RestAssured.given()
                                                .when().get("/default-charset").then();
                                        assertThat(response2.extract().header("Content-Type")).isNull();
                                        Response response = response2.extract().response();
                                        return response.body().asByteArray();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void thenOfTheRequestSpecification() {
        //language=java
        rewriteRun(
                java(
                        """
                                import static io.restassured.RestAssured.given;
                                import static org.hamcrest.Matchers.notNullValue;

                                class TopologyTest {
                                    void test(String url) {
                                        given()
                                            .auth().basic("guest", "secret")
                                            .then()
                                            //.log().all()
                                            .statusCode(200)
                                            .body("topologies.topology[0].name", notNullValue())
                                            .when().get(url);
                                    }
                                }
                                """,
                        """
                                import io.restassured.response.ValidatableResponse;

                                import static io.restassured.RestAssured.given;
                                import static org.assertj.core.api.Assertions.assertThat;

                                class TopologyTest {
                                    void test(String url) {
                                        ValidatableResponse response = given()
                                                .auth().basic("guest", "secret")
                                                .when().get(url)
                                                .then()
                                                //.log().all()
                                                .statusCode(200);
                                        assertThat(response.extract().<Object>path("topologies.topology[0].name")).isNotNull();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void checksOfNoMatcherAreLeftAlone() {
        //language=java
        rewriteRun(
                java(
                        """
                                import static io.restassured.RestAssured.expect;
                                import static io.restassured.RestAssured.given;

                                class StubServerTest {
                                    void test() {
                                        expect().statusCode(200).when().get("/");
                                        given().param("a", "b").expect().statusCode(404).when().get("/missing");
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void connectorsThatAValidatableResponseDoesNotHaveAreDropped() {
        //language=java
        rewriteRun(
                java(
                        """
                                import static io.restassured.RestAssured.given;
                                import static org.hamcrest.Matchers.equalTo;

                                class GrivetApiClientIT {
                                    void deregisterType() {
                                        given().contentType("application/json")
                                            .request()
                                            .then()
                                            .expect()
                                            .statusCode(equalTo(204))
                                            .when()
                                            .delete("/definition/TestType");
                                    }
                                }
                                """,
                        """
                                import io.restassured.response.ValidatableResponse;

                                import static io.restassured.RestAssured.given;
                                import static org.assertj.core.api.Assertions.assertThat;

                                class GrivetApiClientIT {
                                    void deregisterType() {
                                        ValidatableResponse response = given().contentType("application/json")
                                                .request()
                                                .when()
                                                .delete("/definition/TestType")
                                                .then();
                                        assertThat(response.extract().statusCode()).isEqualTo(204);
                                    }
                                }
                                """
                )
        );
    }
}
