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
package org.openrewrite.java.testing.mockito;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.gradle.Assertions.buildGradle;
import static org.openrewrite.gradle.toolingapi.Assertions.withToolingApi;
import static org.openrewrite.java.Assertions.mavenProject;
import static org.openrewrite.maven.Assertions.pomXml;
import static org.openrewrite.test.SourceSpecs.text;

class RemoveRedundantInlineMockMakerTest implements RewriteTest {

    private static final String MOCK_MAKER_PATH = "src/test/resources/mockito-extensions/org.mockito.plugins.MockMaker";

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipeFromResources("org.openrewrite.java.testing.mockito.RemoveRedundantInlineMockMaker");
    }

    private static String pom(String artifactId, String version) {
        //language=xml
        return """
                <project>
                    <groupId>com.example</groupId>
                    <artifactId>foo</artifactId>
                    <version>1.0.0</version>
                    <dependencies>
                        <dependency>
                            <groupId>org.mockito</groupId>
                            <artifactId>%s</artifactId>
                            <version>%s</version>
                            <scope>test</scope>
                        </dependency>
                    </dependencies>
                </project>
                """.formatted(artifactId, version);
    }

    @DocumentExample
    @Test
    void deleteFileOnMockito5() {
        rewriteRun(
                mavenProject("foo",
                        pomXml(pom("mockito-core", "5.24.0")),
                        text("mock-maker-inline\n", null, spec -> spec.path(MOCK_MAKER_PATH))
                )
        );
    }

    @Test
    void deleteFileWhenMockito5IsOnlyTransitive() {
        rewriteRun(
                mavenProject("foo",
                        pomXml(pom("mockito-junit-jupiter", "5.24.0")),
                        text("mock-maker-inline\n", null, spec -> spec.path(MOCK_MAKER_PATH))
                )
        );
    }

    @Test
    void decidePerModuleInMultiModuleBuild() {
        rewriteRun(
                mavenProject("modern",
                        pomXml(pom("mockito-core", "5.24.0")),
                        text("mock-maker-inline\n", null, spec -> spec.path("modern/" + MOCK_MAKER_PATH))
                ),
                mavenProject("legacy",
                        pomXml(pom("mockito-core", "4.11.0")),
                        text("mock-maker-inline\n", spec -> spec.path("legacy/" + MOCK_MAKER_PATH))
                )
        );
    }

    @Test
    void deleteFileAsPartOfMockito4to5Only() {
        rewriteRun(
                spec -> spec.recipeFromResources("org.openrewrite.java.testing.mockito.Mockito4to5Only"),
                mavenProject("foo",
                        pomXml(
                                pom("mockito-core", "5.0.0"),
                                spec -> spec.after(pom -> assertThat(pom).containsPattern("<version>5\\.\\d+\\.\\d+</version>").actual())
                        ),
                        text("mock-maker-inline\n", null, spec -> spec.path(MOCK_MAKER_PATH))
                )
        );
    }

    @Test
    void deleteFileOnMockito5WithGradle() {
        rewriteRun(
                spec -> spec.beforeRecipe(withToolingApi()),
                mavenProject("foo",
                        buildGradle(
                                //language=groovy
                                """
                                        plugins {
                                            id 'java-library'
                                        }
                                        repositories {
                                            mavenCentral()
                                        }
                                        dependencies {
                                            testImplementation("org.mockito:mockito-core:5.24.0")
                                        }
                                        """
                        ),
                        text("mock-maker-inline\n", null, spec -> spec.path(MOCK_MAKER_PATH))
                )
        );
    }

    @Nested
    class NoChange {

        @Test
        void keepFileOnMockito4() {
            rewriteRun(
                    mavenProject("foo",
                            pomXml(pom("mockito-core", "4.11.0")),
                            text("mock-maker-inline\n", spec -> spec.path(MOCK_MAKER_PATH))
                    )
            );
        }

        @Test
        void keepFileWithoutMockitoDependency() {
            rewriteRun(
                    mavenProject("foo",
                            text("mock-maker-inline\n", spec -> spec.path(MOCK_MAKER_PATH))
                    )
            );
        }

        @Test
        void keepFileOnMockito4WithGradle() {
            rewriteRun(
                    spec -> spec.beforeRecipe(withToolingApi()),
                    mavenProject("foo",
                            buildGradle(
                                    //language=groovy
                                    """
                                            plugins {
                                                id 'java-library'
                                            }
                                            repositories {
                                                mavenCentral()
                                            }
                                            dependencies {
                                                testImplementation("org.mockito:mockito-core:4.11.0")
                                            }
                                            """
                            ),
                            text("mock-maker-inline\n", spec -> spec.path(MOCK_MAKER_PATH))
                    )
            );
        }
    }
}
