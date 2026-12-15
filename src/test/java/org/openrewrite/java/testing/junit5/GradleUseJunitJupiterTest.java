/*
 * Copyright 2024 the original author or authors.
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
package org.openrewrite.java.testing.junit5;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.jspecify.annotations.Nullable;
import org.openrewrite.DocumentExample;
import org.openrewrite.SourceFile;
import org.openrewrite.gradle.marker.GradleProject;
import org.openrewrite.test.UncheckedConsumer;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import java.util.List;
import java.util.Map;

import static org.openrewrite.gradle.Assertions.buildGradle;
import static org.openrewrite.gradle.Assertions.buildGradleKts;
import static org.openrewrite.gradle.toolingapi.Assertions.withToolingApi;

class GradleUseJunitJupiterTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new GradleUseJunitJupiter())
          .beforeRecipe(withToolingApi());
    }


    // Gradle only exposes the scripts under `buildSrc/src/main/groovy` as plugins when `buildSrc` applies this plugin
    private static final String BUILD_SRC = """
      plugins {
          id 'groovy-gradle-plugin'
      }
      tasks.withType(Test).configureEach {
          useJUnitPlatform()
      }
      """;

    @DocumentExample
    @Test
    void addWhenMissing() {
        rewriteRun(
          //language=groovy
          buildGradle(
            """
              plugins {
                  id 'java-library'
              }
              tasks.named('classes') { }
              tasks.withType(JavaCompile) { }
              tasks.withType(JavaCompile).configureEach { }
              """,
            """
              plugins {
                  id 'java-library'
              }
              tasks.named('classes') { }
              tasks.withType(JavaCompile) { }
              tasks.withType(JavaCompile).configureEach { }
              tasks.withType(Test).configureEach {
                  useJUnitPlatform()
              }
              """
          )
        );
    }

    @Test
    void otherTestTasks() {
        rewriteRun(
          //language=groovy
          buildGradle(
            """
              plugins {
                  id 'java'
              }
              test {
                  maxParallelForks = 2
              }
              tasks.register('integrationTest', Test)
              """,
            """
              plugins {
                  id 'java'
              }
              test {
                  maxParallelForks = 2
              }
              tasks.register('integrationTest', Test)
              tasks.withType(Test).configureEach {
                  useJUnitPlatform()
              }
              """
          )
        );
    }

    @Test
    void onlyTestTaskWhenBuildUsesTestNG() {
        rewriteRun(
          //language=groovy
          buildGradle(
            """
              plugins {
                  id 'java'
              }
              test {
              }
              tasks.register('testNG', Test) {
                  useTestNG()
              }
              """,
            """
              plugins {
                  id 'java'
              }
              test {
                  useJUnitPlatform()
              }
              tasks.register('testNG', Test) {
                  useTestNG()
              }
              """
          )
        );
    }

    @Test
    void addTestTaskWhenBuildUsesTestNG() {
        rewriteRun(
          //language=groovy
          buildGradle(
            """
              plugins {
                  id 'java'
              }
              tasks.withType(Test).configureEach {
                  maxParallelForks = 2
              }
              tasks.register('testNG', Test) {
                  useTestNG()
              }
              """,
            """
              plugins {
                  id 'java'
              }
              tasks.withType(Test).configureEach {
                  maxParallelForks = 2
              }
              tasks.register('testNG', Test) {
                  useTestNG()
              }
              test {
                  useJUnitPlatform()
              }
              """
          )
        );
    }

    @Test
    void namedTestTaskWhenBuildConfiguresJUnit4Options() {
        rewriteRun(
          //language=groovy
          buildGradle(
            """
              plugins {
                  id 'java'
              }
              tasks.named('test') {
              }
              tasks.register('slowTest', Test) {
                  useJUnit {
                      includeCategories 'org.example.Slow'
                  }
              }
              """,
            """
              plugins {
                  id 'java'
              }
              tasks.named('test') {
                  useJUnitPlatform()
              }
              tasks.register('slowTest', Test) {
                  useJUnit {
                      includeCategories 'org.example.Slow'
                  }
              }
              """
          )
        );
    }

    @Test
    void onlyTestTaskWhenTestSuiteUsesTestNG() {
        rewriteRun(
          //language=groovy
          buildGradle(
            """
              plugins {
                  id 'java'
              }
              testing {
                  suites {
                      integrationTest(JvmTestSuite) {
                          useTestNG()
                      }
                  }
              }
              test {
              }
              """,
            """
              plugins {
                  id 'java'
              }
              testing {
                  suites {
                      integrationTest(JvmTestSuite) {
                          useTestNG()
                      }
                  }
              }
              test {
                  useJUnitPlatform()
              }
              """
          )
        );
    }

    @Test
    void testSuiteUseJUnit() {
        rewriteRun(
          //language=groovy
          buildGradle(
            """
              plugins {
                  id 'java'
              }
              testing {
                  suites {
                      test {
                          useJUnit()
                      }
                  }
              }
              """,
            """
              plugins {
                  id 'java'
              }
              testing {
                  suites {
                      test {
                          useJUnitJupiter()
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void allTestTasksWhenUseTestNGIsNotGradle() {
        rewriteRun(
          //language=groovy
          buildGradle(
            """
              plugins {
                  id 'java'
              }
              def useTestNG() {
              }
              useTestNG()
              test {
              }
              """,
            """
              plugins {
                  id 'java'
              }
              def useTestNG() {
              }
              useTestNG()
              test {
              }
              tasks.withType(Test).configureEach {
                  useJUnitPlatform()
              }
              """
          )
        );
    }



    @Test
    void dslAlreadyExists() {
        rewriteRun(
          //language=groovy
          buildGradle(
            """
              plugins {
                  id 'java'
              }
              test {
                  useJUnit()
              }
              """,
            """
              plugins {
                  id 'java'
              }
              test {
                  useJUnitPlatform()
              }
              """
          )
        );
    }


    @Test
    void tasksWithTypeTest() {
        rewriteRun(
          //language=groovy
          buildGradle(
            """
              plugins {
                  id 'java'
              }
              tasks.withType(Test) {
              }
              """,
            """
              plugins {
                  id 'java'
              }
              tasks.withType(Test) {
                  useJUnitPlatform()
              }
              """
          )
        );
    }

    @Test
    void tasksWithTypeTestConfigureEach() {
        rewriteRun(
          //language=groovy
          buildGradle(
            """
              plugins {
                  id 'java'
              }
              tasks.withType(Test).configureEach {
              }
              """,
            """
              plugins {
                  id 'java'
              }
              tasks.withType(Test).configureEach {
                  useJUnitPlatform()
              }
              """
          )
        );
    }

    @Test
    void explicitUseJUnitPlatformIsNotDuplicated() {
        rewriteRun(
          //language=groovy
          buildGradle(
            """
              plugins {
                  id 'java'
              }
              tasks.withType(Test).configureEach {
                  useJUnitPlatform()
              }
              """
          )
        );
    }

    @Test
    void localConventionPluginAlreadyUsesJUnitPlatform() {
        rewriteRun(
          buildGradle(BUILD_SRC, spec -> spec.path("buildSrc/build.gradle")),
          //language=groovy
          buildGradle(
            """
              plugins {
                  id 'java'
              }
              tasks.withType(Test).configureEach {
                  useJUnitPlatform()
              }
              """,
            spec -> spec.path("buildSrc/src/main/groovy/my-conventions.gradle")
          ),
          //language=groovy
          buildGradle(
            """
              plugins {
                  id 'java'
                  id 'my-conventions'
              }
              """,
            spec -> spec.path("build.gradle")
          )
        );
    }

    @Test
    void conventionPluginAppliedFromKotlinDsl() {
        rewriteRun(
          buildGradle(BUILD_SRC, spec -> spec.path("buildSrc/build.gradle")),
          //language=groovy
          buildGradle(
            """
              tasks.withType(Test).configureEach {
                  useJUnitPlatform()
              }
              """,
            spec -> spec.path("buildSrc/src/main/groovy/my-conventions.gradle")
          ),
          //language=kotlin
          buildGradleKts(
            """
              plugins {
                  java
                  id("my-conventions")
              }
              """,
            spec -> spec.path("build.gradle.kts")
          )
        );
    }

    @Test
    void conventionPluginAppliedThroughAnotherConventionPlugin() {
        rewriteRun(
          spec -> spec.beforeRecipe(testFrameworks(null)),
          buildGradle(BUILD_SRC, spec -> spec.path("buildSrc/build.gradle")),
          //language=groovy
          buildGradle(
            """
              tasks.withType(Test).configureEach {
                  useJUnitPlatform()
              }
              """,
            spec -> spec.path("buildSrc/src/main/groovy/testing-conventions.gradle")
          ),
          //language=groovy
          buildGradle(
            """
              plugins {
                  id 'testing-conventions'
              }
              """,
            spec -> spec.path("buildSrc/src/main/groovy/java-conventions.gradle")
          ),
          //language=groovy
          buildGradle(
            """
              plugins {
                  id 'java'
                  id 'java-conventions'
              }
              """,
            spec -> spec.path("build.gradle")
          )
        );
    }

    @Test
    void appliedScriptAlreadyUsesJUnitPlatform() {
        rewriteRun(
          spec -> spec.beforeRecipe(testFrameworks(null)),
          //language=groovy
          buildGradle(
            """
              tasks.withType(Test).configureEach {
                  useJUnitPlatform()
              }
              """,
            spec -> spec.path("gradle/testing.gradle")
          ),
          //language=groovy
          buildGradle(
            """
              plugins {
                  id 'java'
              }
              apply from: "$rootDir/gradle/testing.gradle"
              """
          )
        );
    }

    @Test
    void conventionPluginWithoutJUnitPlatformStillAdds() {
        rewriteRun(
          buildGradle(BUILD_SRC, spec -> spec.path("buildSrc/build.gradle")),
          //language=groovy
          buildGradle(
            """
              plugins {
                  id 'java'
              }
              """,
            spec -> spec.path("buildSrc/src/main/groovy/my-conventions.gradle")
          ),
          //language=groovy
          buildGradle(
            """
              plugins {
                  id 'java'
                  id 'my-conventions'
              }
              """,
            """
              plugins {
                  id 'java'
                  id 'my-conventions'
              }
              tasks.withType(Test).configureEach {
                  useJUnitPlatform()
              }
              """,
            spec -> spec.path("build.gradle")
          )
        );
    }

    // The test frameworks Gradle resolved, as the marker records them, or null for an LST built without them
    private static UncheckedConsumer<List<SourceFile>> testFrameworks(@Nullable Map<String, String> testFrameworks) {
        return sourceFiles -> {
            for (int i = 0; i < sourceFiles.size(); i++) {
                SourceFile sourceFile = sourceFiles.get(i);
                GradleProject gradleProject = sourceFile.getMarkers().findFirst(GradleProject.class).orElse(null);
                if (gradleProject != null) {
                    sourceFiles.set(i, sourceFile.withMarkers(sourceFile.getMarkers().setByType(gradleProject.withTestFrameworks(testFrameworks))));
                }
            }
        };
    }

    // A made-up plugin from another repository; the guard keeps Gradle from resolving it while parsing
    private static final String EXTERNAL_PLUGIN = """
      plugins {
          id 'java'
      }
      if (false) {
          apply plugin: 'com.example.conventions'
      }
      """;

    @Test
    void conventionPluginInAnotherRepositoryEnablesJUnitPlatform() {
        rewriteRun(
          spec -> spec.beforeRecipe(testFrameworks(Map.of("test", "junit-platform"))),
          //language=groovy
          buildGradle(EXTERNAL_PLUGIN)
        );
    }

    @Test
    void conventionPluginInAnotherRepositoryDoesNotEnableJUnitPlatform() {
        rewriteRun(
          spec -> spec.beforeRecipe(testFrameworks(Map.of("test", "junit"))),
          //language=groovy
          buildGradle(
            EXTERNAL_PLUGIN,
            EXTERNAL_PLUGIN + """
              tasks.withType(Test).configureEach {
                  useJUnitPlatform()
              }
              """
          )
        );
    }

    @Test
    void addWhenOnlySomeTestTasksUseJUnitPlatform() {
        rewriteRun(
          spec -> spec.beforeRecipe(testFrameworks(Map.of("test", "junit-platform", "integrationTest", "junit"))),
          //language=groovy
          buildGradle(
            EXTERNAL_PLUGIN,
            EXTERNAL_PLUGIN + """
              tasks.withType(Test).configureEach {
                  useJUnitPlatform()
              }
              """
          )
        );
    }

    @Test
    void lstWithoutTestFrameworksCannotInspectExternalPlugin() {
        // An LST built before the test frameworks were recorded says nothing about a plugin from elsewhere
        rewriteRun(
          spec -> spec.beforeRecipe(testFrameworks(null)),
          //language=groovy
          buildGradle(
            EXTERNAL_PLUGIN,
            EXTERNAL_PLUGIN + """
              tasks.withType(Test).configureEach {
                  useJUnitPlatform()
              }
              """
          )
        );
    }

    @Test
    void leaveOtherTestDslAlone() {
        rewriteRun(
          //language=groovy
          buildGradle(
            """
              plugins {
                  id 'java'
              }
              sourceSets {
                  test {
                      java {
                          srcDir 'src/test/java'
                      }
                  }
              }
              tasks.register('testNG', Test) {
                  useTestNG()
              }
              """,
            """
              plugins {
                  id 'java'
              }
              sourceSets {
                  test {
                      java {
                          srcDir 'src/test/java'
                      }
                  }
              }
              tasks.register('testNG', Test) {
                  useTestNG()
              }
              test {
                  useJUnitPlatform()
              }
              """
          )
        );
    }

    @Nested
    class NoChange {
        @Test
        void testSuiteAlreadyUsesJUnitJupiter() {
            rewriteRun(
              //language=groovy
              buildGradle(
                """
                  plugins {
                      id 'java'
                  }
                  testing {
                      suites {
                          test {
                              useJUnitJupiter()
                          }
                      }
                  }
                  """
              )
            );
        }

        @Test
        void dslAlreadyExistsClosure() {
            rewriteRun(
              //language=groovy
              buildGradle(
                """
                  plugins {
                      id 'java'
                  }
                  test {
                      useJUnitPlatform { }
                  }
                  """
              )
            );
        }

        @Test
        void leaveTestTaskOnTestNGAlone() {
            rewriteRun(
              //language=groovy
              buildGradle(
                """
                  plugins {
                      id 'java'
                  }
                  test {
                      useTestNG()
                  }
                  """
              )
            );
        }

        @Test
        void leaveTestTaskOnJUnit4OptionsAlone() {
            rewriteRun(
              //language=groovy
              buildGradle(
                """
                  plugins {
                      id 'java'
                  }
                  tasks.named('test') {
                      useJUnit {
                          includeCategories 'org.example.Slow'
                      }
                  }
                  """
              )
            );
        }

        @Test
        void dontAddWhenMissingWhenNoBuildGradle() {
            rewriteRun(
              //language=groovy
              buildGradle(
                """
                  plugins {
                      id 'java-library'
                  }
                  tasks.named('classes') { }
                  tasks.withType(JavaCompile) { }
                  tasks.withType(JavaCompile).configureEach { }
                  """,
                sourceSpecs -> sourceSpecs.path("something.gradle")
              )
            );
        }
    }

    @Nested
    class KotlinDsl implements RewriteTest {

        @Override
        public void defaults(RecipeSpec spec) {
            spec.recipe(new GradleUseJunitJupiter())
              .beforeRecipe(withToolingApi("9.x"));
        }

        @Test
        void addWhenMissing() {
            rewriteRun(
              //language=kotlin
              buildGradleKts(
                """
                  plugins {
                      java
                  }
                  tasks.withType<JavaCompile>().configureEach { }
                  """,
                """
                  plugins {
                      java
                  }
                  tasks.withType<JavaCompile>().configureEach { }
                  tasks.withType<Test>().configureEach {
                      useJUnitPlatform()
                  }
                  """
              )
            );
        }

        @Test
        void tasksTest() {
            rewriteRun(
              //language=kotlin
              buildGradleKts(
                """
                  plugins {
                      java
                  }
                  tasks.test {
                      maxHeapSize = "1g"
                  }
                  """,
                """
                  plugins {
                      java
                  }
                  tasks.test {
                      maxHeapSize = "1g"
                  }
                  tasks.withType<Test>().configureEach {
                      useJUnitPlatform()
                  }
                  """
              )
            );
        }

        @Test
        void onlyTestTaskWhenBuildUsesTestNG() {
            rewriteRun(
              //language=kotlin
              buildGradleKts(
                """
                  plugins {
                      java
                  }
                  tasks.test {
                  }
                  tasks.register<Test>("testNG") {
                      useTestNG()
                  }
                  """,
                """
                  plugins {
                      java
                  }
                  tasks.test {
                      useJUnitPlatform()
                  }
                  tasks.register<Test>("testNG") {
                      useTestNG()
                  }
                  """
              )
            );
        }


        @Test
        void namedTestTaskWhenBuildUsesTestNG() {
            rewriteRun(
              //language=kotlin
              buildGradleKts(
                """
                  plugins {
                      java
                  }
                  tasks.named<Test>("test") {
                  }
                  tasks.register<Test>("testNG") {
                      useTestNG()
                  }
                  """,
                """
                  plugins {
                      java
                  }
                  tasks.named<Test>("test") {
                      useJUnitPlatform()
                  }
                  tasks.register<Test>("testNG") {
                      useTestNG()
                  }
                  """
              )
            );
        }

        @Test
        void tasksTestUseJUnit() {
            rewriteRun(
              //language=kotlin
              buildGradleKts(
                """
                  plugins {
                      java
                  }
                  tasks.test {
                      useJUnit()
                  }
                  """,
                """
                  plugins {
                      java
                  }
                  tasks.test {
                      useJUnitPlatform()
                  }
                  """
              )
            );
        }

        @Test
        void testSuiteUseJUnit() {
            rewriteRun(
              //language=kotlin
              buildGradleKts(
                """
                  plugins {
                      java
                  }
                  testing {
                      suites {
                          val test by getting(JvmTestSuite::class) {
                              useJUnit()
                          }
                      }
                  }
                  """,
                """
                  plugins {
                      java
                  }
                  testing {
                      suites {
                          val test by getting(JvmTestSuite::class) {
                              useJUnitJupiter()
                          }
                      }
                  }
                  """
              )
            );
        }

        @Test
        void tasksWithTypeTest() {
            rewriteRun(
              //language=kotlin
              buildGradleKts(
                """
                  plugins {
                      java
                  }
                  tasks.withType<Test> {
                  }
                  """,
                """
                  plugins {
                      java
                  }
                  tasks.withType<Test> {
                      useJUnitPlatform()
                  }
                  """
              )
            );
        }

        @Test
        void withTypeTestInTasksBlock() {
            rewriteRun(
              //language=kotlin
              buildGradleKts(
                """
                  plugins {
                      java
                  }
                  tasks {
                      withType<Test> {
                      }
                  }
                  """,
                """
                  plugins {
                      java
                  }
                  tasks {
                      withType<Test> {
                          useJUnitPlatform()
                      }
                  }
                  """
              )
            );
        }

        @Test
        void tasksWithTypeTestClass() {
            rewriteRun(
              //language=kotlin
              buildGradleKts(
                """
                  plugins {
                      java
                  }
                  tasks.withType(Test::class.java) {
                  }
                  """,
                """
                  plugins {
                      java
                  }
                  tasks.withType(Test::class.java) {
                      useJUnitPlatform()
                  }
                  """
              )
            );
        }

        @Test
        void tasksWithTypeTestConfigureEach() {
            rewriteRun(
              //language=kotlin
              buildGradleKts(
                """
                  plugins {
                      java
                  }
                  tasks.withType<Test>().configureEach {
                  }
                  """,
                """
                  plugins {
                      java
                  }
                  tasks.withType<Test>().configureEach {
                      useJUnitPlatform()
                  }
                  """
              )
            );
        }

        @Test
        void leaveSourceSetTestAlone() {
            rewriteRun(
              //language=kotlin
              buildGradleKts(
                """
                  plugins {
                      java
                  }
                  sourceSets.test {
                  }
                  tasks.register<Test>("testNG") {
                      useTestNG()
                  }
                  """,
                """
                  plugins {
                      java
                  }
                  sourceSets.test {
                  }
                  tasks.register<Test>("testNG") {
                      useTestNG()
                  }
                  tasks.test {
                      useJUnitPlatform()
                  }
                  """
              )
            );
        }

        @Nested
        class NoChange {
            @Test
            void leaveTestTaskOnTestNGAlone() {
                rewriteRun(
                  //language=kotlin
                  buildGradleKts(
                    """
                      plugins {
                          java
                      }
                      tasks.test {
                          useTestNG()
                      }
                      """
                  )
                );
            }

            @Test
            void alreadyUsesJUnitPlatform() {
                rewriteRun(
                  //language=kotlin
                  buildGradleKts(
                    """
                      plugins {
                          java
                      }
                      tasks.named<Test>("test") {
                          useJUnitPlatform {
                              includeTags("fast")
                          }
                      }
                      """
                  )
                );
            }

            @Test
            void dontAddToScriptPlugin() {
                rewriteRun(
                  //language=kotlin
                  buildGradleKts(
                    """
                      plugins {
                          java
                      }
                      """,
                    sourceSpecs -> sourceSpecs.path("something.gradle.kts")
                  )
                );
            }
        }
    }
}
