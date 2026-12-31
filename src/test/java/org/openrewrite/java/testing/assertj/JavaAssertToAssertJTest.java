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
                """,
              """
                import static org.assertj.core.api.Assertions.assertThat;

                class MyTest {
                    void test(Exception e) {
                        assertThat(e == null).as(() -> e.getMessage()).isTrue();
                        assertThat(e == null).as(() -> "Unexpected " + e.getMessage()).isTrue();
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void objectDetailOnlyConvertedToTextOnFailure() {
        rewriteRun(
          srcTestJava(
            //language=java
            java(
              """
                class MyTest {
                    void test(Object state, Integer count) {
                        assert state == null : state;
                        assert state == null : "Unexpected " + state;
                        assert count > 0 : "count is " + count;
                    }
                }
                """,
              """
                import static org.assertj.core.api.Assertions.assertThat;

                class MyTest {
                    void test(Object state, Integer count) {
                        assertThat(state == null).as(() -> String.valueOf(state)).isTrue();
                        assertThat(state == null).as(() -> "Unexpected " + state).isTrue();
                        assertThat(count > 0).as("count is " + count).isTrue();
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void sumOfBoxedNumbersOnlyEvaluatedOnFailure() {
        rewriteRun(
          srcTestJava(
            //language=java
            java(
              """
                class MyTest {
                    void test(boolean ready, Integer a, Integer b, int c, int d) {
                        assert ready : "sum is " + (a + b);
                        assert ready : a + b;
                        assert ready : "sum is " + (c + d);
                    }
                }
                """,
              """
                import static org.assertj.core.api.Assertions.assertThat;

                class MyTest {
                    void test(boolean ready, Integer a, Integer b, int c, int d) {
                        assertThat(ready).as(() -> "sum is " + (a + b)).isTrue();
                        assertThat(ready).as(() -> String.valueOf(a + b)).isTrue();
                        assertThat(ready).as("sum is " + (c + d)).isTrue();
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void detailThatReadsALocalAssignedInALoop() {
        rewriteRun(
          srcTestJava(
            //language=java
            java(
              """
                import java.util.List;

                class MyTest {
                    void test(List<Object> items) {
                        for (Object item : items) {
                            assert item != null : "null at " + items.indexOf(item);
                        }
                    }
                }
                """,
              """
                import java.util.List;

                import static org.assertj.core.api.Assertions.assertThat;

                class MyTest {
                    void test(List<Object> items) {
                        for (Object item : items) {
                            assertThat(item != null).as(() -> "null at " + items.indexOf(item)).isTrue();
                        }
                    }
                }
                """
            )
          )
        );
    }

    @Test
    void assertJsOwnInheritedAssertThat() {
        rewriteRun(
          srcTestJava(
            //language=java
            java(
              """
                import org.assertj.core.api.WithAssertions;

                class MyTest implements WithAssertions {
                    void test(boolean ready) {
                        assert ready;
                    }
                }
                """,
              """
                import org.assertj.core.api.WithAssertions;

                import static org.assertj.core.api.Assertions.assertThat;

                class MyTest implements WithAssertions {
                    void test(boolean ready) {
                        assertThat(ready).isTrue();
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
        void detailThatThrowsACheckedException() {
            rewriteRun(
              srcTestJava(
                //language=java
                java(
                  """
                    class MyTest {
                        void test(boolean ready) {
                            assert ready : describe();
                        }

                        String describe() throws Exception {
                            return "state";
                        }
                    }
                    """
                )
              )
            );
        }

        @Test
        void detailThatReadsAReassignedLocal() {
            rewriteRun(
              srcTestJava(
                //language=java
                java(
                  """
                    import java.util.List;

                    class MyTest {
                        void test(List<String> items) {
                            for (int i = 0; i < items.size(); i++) {
                                assert !items.get(i).isEmpty() : "empty at " + items.get(i);
                            }
                            Object last = null;
                            for (String item : items) {
                                last = item;
                            }
                            assert last != null : last;
                        }
                    }
                    """
                )
              )
            );
        }

        @Test
        void assertThatInheritedByAnAnonymousClass() {
            rewriteRun(
              srcTestJava(
                //language=java
                java(
                  """
                    class Base {
                        void assertThat(String s) {
                        }
                    }

                    class MyTest {
                        void test(boolean ready) {
                            new Base() {
                                void run() {
                                    assert ready;
                                }
                            };
                            new Object() {
                                void assertThat(String s) {
                                }

                                void run() {
                                    assert ready;
                                }
                            };
                        }
                    }
                    """
                )
              )
            );
        }

        @Test
        void assertThatInheritedFromAnInterface() {
            rewriteRun(
              srcTestJava(
                //language=java
                java(
                  """
                    interface Checks {
                        default void assertThat(String s) {
                        }
                    }

                    interface MoreChecks extends Checks {
                    }

                    class MyTest implements MoreChecks {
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
        void detailThatFitsSeveralOverloads() {
            rewriteRun(
              srcTestJava(
                //language=java
                java(
                  """
                    class MyTest {
                        void test(boolean ready) {
                            assert ready : read();
                            assert ready : (read());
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
        void softAssertThatInheritedFromAssertJ() {
            rewriteRun(
              srcTestJava(
                //language=java
                java(
                  """
                    import org.assertj.core.api.SoftAssertions;

                    class MyTest extends SoftAssertions {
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
