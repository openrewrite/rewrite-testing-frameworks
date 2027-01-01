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
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.Issue;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class AssertFalseEqualToAssertNotEqualsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "junit-jupiter-api-5"))
          .recipe(new AssertFalseEqualsToAssertNotEquals());
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/206")
    @SuppressWarnings({"ConstantConditions", "SimplifiableAssertion"})
    @Test
    void assertFalseToAssertNotEquals() {
        //language=java
        rewriteRun(
          java(
            """
              import static org.junit.jupiter.api.Assertions.assertFalse;

              public class Test {
                  void test() {
                      String a = "a";
                      String c = "c";
                      assertFalse(a.equals(c));
                      assertFalse(a.equals(c), "message");
                  }
              }
              """,
            """
              import static org.junit.jupiter.api.Assertions.assertNotEquals;

              public class Test {
                  void test() {
                      String a = "a";
                      String c = "c";
                      assertNotEquals(a, c);
                      assertNotEquals(a, c, "message");
                  }
              }
              """
          )
        );
    }

    @Test
    void keepWhereAssertNotEqualsComparesOtherwise() {
        //language=java
        rewriteRun(
          java(
            """
              import static org.junit.jupiter.api.Assertions.assertFalse;

              class Test {
                  boolean equals(String name) {
                      return !name.isEmpty();
                  }

                  @Override
                  public boolean equals(Object o) {
                      assertFalse(super.equals(o));
                      return false;
                  }

                  void test(Long boxed, Byte small, Double floating, int i, Test other, Object o) {
                      assertFalse(boxed.equals(5));
                      assertFalse(small.equals(i));
                      assertFalse(floating.equals(i));
                      assertFalse(other.equals("name"));
                      assertFalse(equals(o));
                  }
              }
              """
          )
        );
    }

    @Test
    void wrapperAndItsOwnPrimitive() {
        //language=java
        rewriteRun(
          java(
            """
              import static org.junit.jupiter.api.Assertions.assertFalse;

              class Test {
                  void test(Integer boxed, Object o, int i, Long l) {
                      assertFalse(boxed.equals(i));
                      assertFalse(boxed.equals(l));
                      assertFalse(o.equals(i));
                  }
              }
              """,
            """
              import static org.junit.jupiter.api.Assertions.assertNotEquals;

              class Test {
                  void test(Integer boxed, Object o, int i, Long l) {
                      assertNotEquals(boxed, i);
                      assertNotEquals(boxed, l);
                      assertNotEquals(o, i);
                  }
              }
              """
          )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/206")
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
                      String a = "a";
                      String c = "c";
                      Assertions.assertFalse(a.equals(c), "message");
                  }
              }
              """,
            """
              import org.junit.jupiter.api.Assertions;

              public class Test {
                  void test() {
                      String a = "a";
                      String c = "c";
                      Assertions.assertNotEquals(a, c, "message");
                  }
              }
              """
          )
        );
    }

    @SuppressWarnings("ConstantConditions")
    @Test
    void retainEqualsAndedWithSomethingElse() {
        //language=java
        rewriteRun(
          java(
            """
              import java.util.Arrays;
              import org.junit.jupiter.api.Assertions;

              public class Test {
                  void test() {
                      String a = "a";
                      String b = "b";
                      Assertions.assertFalse(a.equals(b) && a.length() > 0);
                  }
              }
              """
          )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/1071")
    @SuppressWarnings({"ConstantConditions", "SimplifiableAssertion"})
    @Test
    void retainEqualsNull() {
        //language=java
        rewriteRun(
          java(
            """
              import org.junit.jupiter.api.Assertions;

              import static org.junit.jupiter.api.Assertions.assertFalse;

              public class Test {
                  void test() {
                      String a = "a";
                      assertFalse(a.equals(null));
                      assertFalse(a.equals(null), "message");
                      Assertions.assertFalse(a.equals((Object) null));
                  }
              }
              """
          )
        );
    }

    @Test
    void qualifyWhereInheritedMethodHidesTheImport() {
        //language=java
        rewriteRun(
          java(
            """
              class Base {
                  static void assertNotEquals(Object unexpected, Object actual) {
                  }
              }
              """
          ),
          java(
            """
              import static org.junit.jupiter.api.Assertions.assertFalse;

              class Test extends Base {
                  void test(String a, String b) {
                      assertFalse(a.equals(b));
                  }
              }
              """,
            """
              import org.junit.jupiter.api.Assertions;

              class Test extends Base {
                  void test(String a, String b) {
                      Assertions.assertNotEquals(a, b);
                  }
              }
              """
          )
        );
    }
}
