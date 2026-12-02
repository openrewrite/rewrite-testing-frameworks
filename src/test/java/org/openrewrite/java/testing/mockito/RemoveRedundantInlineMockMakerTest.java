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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.gradle.Assertions.buildGradle;
import static org.openrewrite.gradle.toolingapi.Assertions.withToolingApi;
import static org.openrewrite.java.Assertions.mavenProject;
import static org.openrewrite.maven.Assertions.pomXml;
import static org.openrewrite.test.SourceSpecs.text;

class RemoveRedundantInlineMockMakerTest {

    private static final String MOCK_MAKER_PATH = "src/test/resources/mockito-extensions/org.mockito.plugins.MockMaker";

    private static String pom(String mockitoVersion) {
        return pom("mockito-core", mockitoVersion);
    }

    private static String pom(String artifactId, String mockitoVersion) {
        //language=xml
        return """
          <project>
              <modelVersion>4.0.0</modelVersion>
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
          """.formatted(artifactId, mockitoVersion);
    }

    @Nested
    class WithMockitoVersionPrecondition implements RewriteTest {
        @Override
        public void defaults(RecipeSpec spec) {
            spec.recipeFromResources("org.openrewrite.java.testing.mockito.RemoveRedundantInlineMockMaker");
        }

        @DocumentExample
        @Test
        void deleteFileOnMockito5() {
            rewriteRun(
              mavenProject("foo",
                pomXml(pom("5.24.0")),
                text("mock-maker-inline\n", null, spec -> spec.path(MOCK_MAKER_PATH))
              )
            );
        }

        @Test
        void deleteFileInMainResources() {
            rewriteRun(
              mavenProject("foo",
                pomXml(pom("5.24.0")),
                text("mock-maker-inline\n", null,
                  spec -> spec.path("src/main/resources/mockito-extensions/org.mockito.plugins.MockMaker"))
              )
            );
        }

        @Test
        void stabilizesAfterOneCycle() {
            rewriteRun(
              spec -> spec.cycles(2).expectedCyclesThatMakeChanges(1),
              mavenProject("foo",
                pomXml(pom("5.24.0")),
                text("mock-maker-inline\n", null, spec -> spec.path(MOCK_MAKER_PATH))
              )
            );
        }

        @Test
        void keepFileOnMockito4() {
            rewriteRun(
              mavenProject("foo",
                pomXml(pom("4.11.0")),
                text("mock-maker-inline\n", spec -> spec.path(MOCK_MAKER_PATH))
              )
            );
        }

        @Test
        void keepSubclassMockMakerOnMockito5() {
            rewriteRun(
              mavenProject("foo",
                pomXml(pom("5.24.0")),
                text("mock-maker-subclass\n", spec -> spec.path(MOCK_MAKER_PATH))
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
                pomXml(pom("5.24.0")),
                text("mock-maker-inline\n", null, spec -> spec.path("modern/" + MOCK_MAKER_PATH))
              ),
              mavenProject("legacy",
                pomXml(pom("4.11.0")),
                text("mock-maker-inline\n", spec -> spec.path("legacy/" + MOCK_MAKER_PATH))
              )
            );
        }
    }

    @Nested
    class GradleBuild implements RewriteTest {
        @Override
        public void defaults(RecipeSpec spec) {
            spec
              .beforeRecipe(withToolingApi())
              .recipeFromResources("org.openrewrite.java.testing.mockito.RemoveRedundantInlineMockMaker");
        }

        @Test
        void deleteFileOnMockito5() {
            rewriteRun(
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

        @Test
        void keepFileOnMockito4() {
            rewriteRun(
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

    @Nested
    class AlongsideTheMockito5Upgrade implements RewriteTest {
        @Override
        public void defaults(RecipeSpec spec) {
            spec
              .beforeRecipe(withToolingApi())
              .recipeFromResources("org.openrewrite.java.testing.mockito.MockitoBestPractices")
              .expectedCyclesThatMakeChanges(2);
        }

        @Test
        void deleteFileOnceMockito4IsUpgraded() {
            rewriteRun(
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
                    """,
                  spec -> spec.after(after -> assertThat(after)
                    .containsPattern("org\\.mockito:mockito-core:5\\.\\d+\\.\\d+")
                    .actual())),
                text("mock-maker-inline\n", null, spec -> spec.path(MOCK_MAKER_PATH))
              )
            );
        }
    }

    @Nested
    class DeleteInlineMockMakerFileOnly implements RewriteTest {
        @Override
        public void defaults(RecipeSpec spec) {
            spec.recipe(new DeleteInlineMockMakerFile());
        }

        @ParameterizedTest
        @ValueSource(strings = {
          "mock-maker-inline",
          "mock-maker-inline\n",
          "  mock-maker-inline  \r\n",
          "# use inline\nmock-maker-inline\n",
          "mock-maker-inline # trailing comment\n",
          "\n\nmock-maker-inline\n\n",
          "org.mockito.internal.creation.bytebuddy.InlineByteBuddyMockMaker\n"
        })
        void deleteWhenOnlyInline(String content) {
            rewriteRun(
              text(content, null, spec -> spec.path(MOCK_MAKER_PATH))
            );
        }

        @ParameterizedTest
        @ValueSource(strings = {
          "mock-maker-subclass\n",
          "com.example.CustomMockMaker\n",
          "mock-maker-inline\nmock-maker-subclass\n",
          "# mock-maker-inline\n",
          ""
        })
        void keepOtherContent(String content) {
            rewriteRun(
              text(content, spec -> spec.path(MOCK_MAKER_PATH))
            );
        }

        @Test
        void keepSimilarlyNamedFiles() {
            rewriteRun(
              text("mock-maker-inline\n", spec -> spec.path("src/test/resources/mockito-extensions/org.mockito.plugins.StackTraceCleanerProvider")),
              text("mock-maker-inline\n", spec -> spec.path("src/test/resources/other/org.mockito.plugins.MockMaker"))
            );
        }
    }
}
