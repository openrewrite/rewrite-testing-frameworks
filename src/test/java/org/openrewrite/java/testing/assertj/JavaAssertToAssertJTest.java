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

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.*;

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
}
