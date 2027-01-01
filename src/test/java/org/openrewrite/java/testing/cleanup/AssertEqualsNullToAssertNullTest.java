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
package org.openrewrite.java.testing.cleanup;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.Issue;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.kotlin.Assertions.kotlin;

class AssertEqualsNullToAssertNullTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "junit-jupiter-api-5"))
          .recipe(new AssertEqualsNullToAssertNull());
    }

    @DocumentExample
    @Test
    void simplifyToAssertNullKotlin() {
        rewriteRun(
          //language=kotlin
          kotlin(
            """
              import org.junit.jupiter.api.Assertions.assertEquals

              class FooTest {
                  fun test(values: List<String?>) {
                      assertEquals(values[0], null)
                      assertEquals(null, values[0])
                      assertEquals(values[0], null, "message")
                      assertEquals(null, values[0], "message")
                  }
              }
              """,
            """
              import org.junit.jupiter.api.Assertions.assertNull

              class FooTest {
                  fun test(values: List<String?>) {
                      assertNull(values[0])
                      assertNull(values[0])
                      assertNull(values[0], "message")
                      assertNull(values[0], "message")
                  }
              }
              """
          )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/200")
    @SuppressWarnings({"ConstantConditions", "SimplifiableAssertion"})
    @Test
    void simplifyToAssertNull() {
        //language=java
        rewriteRun(
          java(
            """
              import static org.junit.jupiter.api.Assertions.assertEquals;

              public class Test {
                  void test() {
                      String s = null;
                      assertEquals(s, null);
                      assertEquals(null, s);
                      assertEquals(s, null, "message");
                      assertEquals(null, s, "message");
                  }
              }
              """,
            """
              import static org.junit.jupiter.api.Assertions.assertNull;

              public class Test {
                  void test() {
                      String s = null;
                      assertNull(s);
                      assertNull(s);
                      assertNull(s, "message");
                      assertNull(s, "message");
                  }
              }
              """
            )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/200")
    @SuppressWarnings({"ConstantConditions", "SimplifiableAssertion"})
    @Test
    void preserveStyleOfStaticImportOrNot() {
        //language=java
        rewriteRun(
          java(
            """
              import org.junit.jupiter.api.Assertions;

              public class Test {
                  void test() {
                      String s = null;
                      Assertions.assertEquals(s, null);
                      Assertions.assertEquals(null, s);
                      Assertions.assertEquals(s, null, "message");
                      Assertions.assertEquals(null, s, "message");
                  }
              }
              """,
            """
              import org.junit.jupiter.api.Assertions;

              public class Test {
                  void test() {
                      String s = null;
                      Assertions.assertNull(s);
                      Assertions.assertNull(s);
                      Assertions.assertNull(s, "message");
                      Assertions.assertNull(s, "message");
                  }
              }
              """
            )
        );
    }

    @Test
    void keepOneOfTwoNulls() {
        rewriteRun(
          // JUnit Jupiter 5.0 to 5.3 accept these calls. Later versions have more overloads, and the calls are ambiguous.
          spec -> spec.parser(JavaParser.fromJavaVersion().dependsOn(
            """
              package org.junit.jupiter.api;

              public class Assertions {
                  public static void assertEquals(Object expected, Object actual) {}
                  public static void assertEquals(Object expected, Object actual, String message) {}
                  public static void assertNull(Object actual) {}
                  public static void assertNull(Object actual, String message) {}
              }
              """
          )),
          //language=java
          java(
            """
              import static org.junit.jupiter.api.Assertions.assertEquals;

              public class Test {
                  void test() {
                      assertEquals(null, null);
                      assertEquals(null, null, "message");
                  }
              }
              """,
            """
              import static org.junit.jupiter.api.Assertions.assertNull;

              public class Test {
                  void test() {
                      assertNull(null);
                      assertNull(null, "message");
                  }
              }
              """
          )
        );
    }

    @Test
    void qualifyWhereAnotherAssertNullIsInScope() {
        //language=java
        rewriteRun(
          java(
            """
              class Base {
                  static void assertNull(Object o) {
                  }
              }
              """
          ),
          java(
            """
              import static org.junit.jupiter.api.Assertions.assertEquals;

              class InheritedTest extends Base {
                  void test(String s) {
                      assertEquals(null, s);
                  }
              }
              """,
            """
              import org.junit.jupiter.api.Assertions;

              class InheritedTest extends Base {
                  void test(String s) {
                      Assertions.assertNull(s);
                  }
              }
              """
          ),
          java(
            """
              import static org.junit.jupiter.api.Assertions.assertEquals;

              class OuterTest {
                  void assertNull(String s) {
                  }

                  class Inner {
                      void test(String s) {
                          assertEquals(null, s, "message");
                      }
                  }
              }
              """,
            """
              import org.junit.jupiter.api.Assertions;

              class OuterTest {
                  void assertNull(String s) {
                  }

                  class Inner {
                      void test(String s) {
                          Assertions.assertNull(s, "message");
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void qualifiedCallWhereAnotherAssertNullIsInScope() {
        //language=java
        rewriteRun(
          java(
            """
              import org.junit.jupiter.api.Assertions;

              class QualifiedTest {
                  void assertNull(Object o) {
                  }

                  void test(String s) {
                      Assertions.assertEquals(null, s);
                  }
              }
              """,
            """
              import org.junit.jupiter.api.Assertions;

              class QualifiedTest {
                  void assertNull(Object o) {
                  }

                  void test(String s) {
                      Assertions.assertNull(s);
                  }
              }
              """
          )
        );
    }
}
