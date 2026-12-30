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
package org.openrewrite.java.testing.assertj;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.gradle.Assertions.buildGradle;
import static org.openrewrite.gradle.toolingapi.Assertions.withToolingApi;
import static org.openrewrite.groovy.Assertions.groovy;
import static org.openrewrite.groovy.Assertions.srcTestGroovy;
import static org.openrewrite.java.Assertions.*;
import static org.openrewrite.maven.Assertions.pomXml;

@SuppressWarnings({"ConstantConditions", "ConstantValue", "PointlessBooleanExpression"})
class JavaAssertToAssertJTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion()
            .classpathFromResources(new InMemoryExecutionContext(), "junit-jupiter-api-5", "assertj-core-3"))
          .recipe(new JavaAssertToAssertJ());
    }

    @DocumentExample
    @Test
    void parenthesizedEquality() {
        rewriteRun(
          srcTestJava(
            //language=java
            java(
              """
                import org.junit.jupiter.api.Test;

                class MyTest {
                    @Test
                    void test() {
                        int x = 1;
                        int y = 1;
                        assert(x == y);
                    }
                }
                """,
              """
                import org.junit.jupiter.api.Test;

                import static org.assertj.core.api.Assertions.assertThat;

                class MyTest {
                    @Test
                    void test() {
                        int x = 1;
                        int y = 1;
                        assertThat(x == y).isTrue();
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void withoutParentheses() {
        rewriteRun(
          srcTestJava(
            //language=java
            java(
              """
                class MyTest {
                    void test(String s) {
                        assert s != null;
                    }
                }
                """,
              """
                import static org.assertj.core.api.Assertions.assertThat;

                class MyTest {
                    void test(String s) {
                        assertThat(s != null).isTrue();
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void stringDetail() {
        rewriteRun(
          srcTestJava(
            //language=java
            java(
              """
                class MyTest {
                    void test(boolean ready) {
                        assert ready : "should be ready";
                    }
                }
                """,
              """
                import static org.assertj.core.api.Assertions.assertThat;

                class MyTest {
                    void test(boolean ready) {
                        assertThat(ready).as("should be ready").isTrue();
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void nonStringDetail() {
        rewriteRun(
          srcTestJava(
            //language=java
            java(
              """
                class MyTest {
                    void test(int count) {
                        assert count > 0 : count;
                    }
                }
                """,
              """
                import static org.assertj.core.api.Assertions.assertThat;

                class MyTest {
                    void test(int count) {
                        assertThat(count > 0).as(String.valueOf(count)).isTrue();
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void existingStaticImport() {
        rewriteRun(
          srcTestJava(
            //language=java
            java(
              """
                import static org.assertj.core.api.Assertions.assertThat;

                class MyTest {
                    void test(String s) {
                        assertThat(s).isNotEmpty();
                        assert s.length() > 1;
                    }
                }
                """,
              """
                import static org.assertj.core.api.Assertions.assertThat;

                class MyTest {
                    void test(String s) {
                        assertThat(s).isNotEmpty();
                        assertThat(s.length() > 1).isTrue();
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void customTestSourceSet() {
        rewriteRun(
          srcSmokeTestJava(
            //language=java
            java(
              """
                class MySmokeTest {
                    void test(boolean b) {
                        assert b;
                    }
                }
                """,
              """
                import static org.assertj.core.api.Assertions.assertThat;

                class MySmokeTest {
                    void test(boolean b) {
                        assertThat(b).isTrue();
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void conditionThatReadsTheTypeParameterOfAClass() {
        rewriteRun(
          srcTestJava(
            //language=java
            java(
              """
                import java.util.Map;

                class MyTest {
                    void test(Map<String, Boolean> flags) {
                        assert flags.get("ready");
                    }
                }
                """,
              """
                import java.util.Map;

                import static org.assertj.core.api.Assertions.assertThat;

                class MyTest {
                    void test(Map<String, Boolean> flags) {
                        assertThat(flags.get("ready")).isTrue();
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void concatenatedDetail() {
        rewriteRun(
          srcTestJava(
            //language=java
            java(
              """
                class MyTest {
                    void test(boolean ready, int count) {
                        assert ready : "not ready after " + count;
                    }
                }
                """,
              """
                import static org.assertj.core.api.Assertions.assertThat;

                class MyTest {
                    void test(boolean ready, int count) {
                        assertThat(ready).as("not ready after " + count).isTrue();
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void addsAssertJWhenMissing() {
        rewriteRun(
          mavenProject("example",
            //language=xml
            pomXml(
              """
                <project>
                    <groupId>org.example</groupId>
                    <artifactId>example</artifactId>
                    <version>1.0</version>
                </project>
                """,
              spec -> spec.after(pom -> assertThat(pom)
                .containsPattern("<artifactId>assertj-core</artifactId>\\s*<version>3\\.[^<]+</version>\\s*<scope>test</scope>")
                .actual())
            ),
            srcTestJava(
              //language=java
              java(
                """
                  class MyTest {
                      void test(boolean ready) {
                          assert ready;
                      }
                  }
                  """,
                """
                  import static org.assertj.core.api.Assertions.assertThat;

                  class MyTest {
                      void test(boolean ready) {
                          assertThat(ready).isTrue();
                      }
                  }
                  """
              )
            )
          )
        );
    }

    @Test
    void addsAssertJToGradleWhenMissing() {
        rewriteRun(
          spec -> spec.beforeRecipe(withToolingApi()),
          mavenProject("example",
            //language=groovy
            buildGradle(
              """
                plugins {
                    id 'java'
                }
                repositories {
                    mavenCentral()
                }
                """,
              spec -> spec.after(gradle -> assertThat(gradle)
                .containsPattern("testImplementation \"org.assertj:assertj-core:3\\.[^\"]+\"")
                .actual())
            ),
            srcTestJava(
              //language=java
              java(
                """
                  class MyTest {
                      void test(boolean ready) {
                          assert ready;
                      }
                  }
                  """,
                """
                  import static org.assertj.core.api.Assertions.assertThat;

                  class MyTest {
                      void test(boolean ready) {
                          assertThat(ready).isTrue();
                      }
                  }
                  """
              )
            )
          )
        );
    }

    @Nested
    class NoChange {
        @Test
        void mainSourceUnchanged() {
            rewriteRun(
              srcMainJava(
                //language=java
                java(
                  """
                    class Service {
                        void run(String s) {
                            assert s != null : "s must not be null";
                        }
                    }
                    """
                )
              )
            );
        }

        @Test
        void noSourceSetOutsideTestDirectoryUnchanged() {
            rewriteRun(
              //language=java
              java(
                """
                  class Service {
                      void run(String s) {
                          assert s != null;
                      }
                  }
                  """
              )
            );
        }

        @Test
        void detailThatOnlyWorksWhenTheConditionIsFalse() {
            rewriteRun(
              srcTestJava(
                //language=java
                java(
                  """
                    class MyTest {
                        void test(Exception e) {
                            assert e == null : e.getMessage();
                            assert e == null : "Unexpected " + e.getMessage();
                        }
                    }
                    """
                )
              )
            );
        }

        @Test
        void nullAndArrayDetail() {
            rewriteRun(
              srcTestJava(
                //language=java
                java(
                  """
                    class MyTest {
                        void test(boolean ready, char[] state) {
                            assert ready : null;
                            assert ready : state;
                        }
                    }
                    """
                )
              )
            );
        }

        @Test
        void conditionThatFitsSeveralOverloads() {
            rewriteRun(
              srcTestJava(
                //language=java
                java(
                  """
                    class MyTest {
                        void test() {
                            assert read();
                        }

                        static <T> T read() {
                            return null;
                        }
                    }
                    """
                )
              )
            );
        }

        @Test
        void inheritedAssertThat() {
            rewriteRun(
              srcTestJava(
                //language=java
                java(
                  """
                    class Base {
                        void assertThat(String s) {
                        }
                    }

                    class MyTest extends Base {
                        void test(boolean ready) {
                            assert ready;
                        }
                    }
                    """
                )
              )
            );
        }

        @Test
        void groovyAssert() {
            rewriteRun(
              srcTestGroovy(
                //language=groovy
                groovy(
                  """
                    class MyTest {
                        void test(List<String> list) {
                            assert list
                        }
                    }
                    """
                )
              ),
              //language=groovy
              buildGradle(
                """
                  plugins { id 'java' }
                  assert project.name != null
                  """
              )
            );
        }

        @Test
        void addsNoDependencyWhenNothingIsConverted() {
            rewriteRun(
              mavenProject("example",
                //language=xml
                pomXml(
                  """
                    <project>
                        <groupId>org.example</groupId>
                        <artifactId>example</artifactId>
                        <version>1.0</version>
                    </project>
                    """
                ),
                srcMainJava(
                  //language=java
                  java(
                    """
                      class Service {
                          void run(boolean ready) {
                              assert ready;
                          }
                      }
                      """
                  )
                )
              )
            );
        }
    }
}
