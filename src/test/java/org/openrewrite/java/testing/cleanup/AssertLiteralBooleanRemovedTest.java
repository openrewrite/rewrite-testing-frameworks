/*
 * Copyright 2025 the original author or authors.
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
package org.openrewrite.java.testing.cleanup;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class AssertLiteralBooleanRemovedTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "junit-jupiter-api-5"))
          .recipe(new AssertLiteralBooleanRemovedRecipe());
    }

    @DocumentExample
    @Test
    void assertWithStaticImports() {
        //language=java
        rewriteRun(
          java(
            """
              import static org.junit.jupiter.api.Assertions.assertFalse;
              import static org.junit.jupiter.api.Assertions.assertTrue;

              class Test {
                  void test() {
                      assertFalse(false, "message");
                      assertTrue(true, "message");
                      assertFalse(false);
                      assertTrue(true);
                  }
              }
              """,
            """
              class Test {
                  void test() {
                  }
              }
              """
          )
        );
    }

    @Test
    void assertWithAssertionsImport() {
        //language=java
        rewriteRun(
          java(
            """
              import org.junit.jupiter.api.Assertions;

              class Test {
                  void test() {
                      Assertions.assertFalse(false, "message");
                      Assertions.assertTrue(true, "message");
                      Assertions.assertFalse(false);
                      Assertions.assertTrue(true);
                  }
              }
              """,
            """
              class Test {
                  void test() {
                  }
              }
              """
          )
        );
    }

    @Test
    void noChangeWhenNotLiteral() {
        //language=java
        rewriteRun(
          java(
            """
              import static org.junit.jupiter.api.Assertions.assertFalse;
              import static org.junit.jupiter.api.Assertions.assertTrue;

              class Test {
                  void test(boolean a, Object b) {
                      assertTrue(a, "message");
                      assertFalse(b.equals("foo"), "message");
                  }
              }
              """
          )
        );
    }

    @Test
    void keepMessageWithSideEffects() {
        //language=java
        rewriteRun(
          java(
            """
              import static org.junit.jupiter.api.Assertions.assertFalse;
              import static org.junit.jupiter.api.Assertions.assertTrue;

              class Test {
                  int n;

                  String next() {
                      return "n" + n++;
                  }

                  void test() {
                      assertTrue(true, next());
                      assertTrue(true, "n" + n++);
                      assertFalse(false, "n is " + next());
                  }
              }
              """
          )
        );
    }

    @Test
    void messageWithoutSideEffects() {
        //language=java
        rewriteRun(
          java(
            """
              import static org.junit.jupiter.api.Assertions.assertTrue;

              class Test {
                  void test(String s) {
                      assertTrue(true, s);
                      assertTrue(true, "s is " + s);
                  }
              }
              """,
            """
              class Test {
                  void test(String s) {
                  }
              }
              """
          )
        );
    }

    @Test
    void keepMessageThatMayThrow() {
        //language=java
        rewriteRun(
          java(
            """
              import static org.junit.jupiter.api.Assertions.assertFalse;
              import static org.junit.jupiter.api.Assertions.assertTrue;

              class Test {
                  String name;

                  void test(String[] names, Object o, int a, int b, Integer boxed, Boolean flag, Test other) {
                      assertTrue(true, names[0]);
                      assertTrue(true, other.name);
                      assertTrue(true, (String) o);
                      assertTrue(true, "o is " + o);
                      assertFalse(false, "quotient " + a / b);
                      assertFalse(false, "remainder " + a % b);
                      assertFalse(false, "next " + (boxed + 1));
                      assertFalse(false, "negative " + -boxed);
                      assertFalse(false, "one " + (boxed == 1));
                      assertFalse(false, flag ? "yes" : "no");
                  }
              }
              """
          )
        );
    }

    @Test
    void messageThatNeverThrows() {
        //language=java
        rewriteRun(
          java(
            """
              import java.io.File;

              import static org.junit.jupiter.api.Assertions.assertTrue;

              class Test {
                  String name;

                  void test(Object o, int a, double d, Integer boxed, boolean flag) {
                      assertTrue(true, this.name);
                      assertTrue(true, File.separator);
                      assertTrue(true, (String) null);
                      assertTrue(true, "a is " + a + ", boxed is " + boxed);
                      assertTrue(true, "sum " + (a + 1) + " quotient " + d / 2);
                      assertTrue(true, flag ? "yes" : null);
                      assertTrue(true, "null " + (o == null) + (o instanceof String) + !flag);
                  }
              }
              """,
            """
              class Test {
                  String name;

                  void test(Object o, int a, double d, Integer boxed, boolean flag) {
                  }
              }
              """
          )
        );
    }
}
