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
package org.openrewrite.java.testing.testng;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeQualityValidation;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.TypeValidation;

import static org.openrewrite.java.Assertions.java;

class TestNgAssertionToAssertJTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "testng-7"))
          .recipe(new TestNgAssertionToAssertJ());
    }

    @DocumentExample
    @Test
    void assertEqualsAllOverloads() {
        rewriteRun(
          //language=java
          java(
            """
              import org.testng.asserts.Assertion;

              class Test {
                  void test(Assertion assertion) {
                      assertion.assertEquals("a", "b");
                      assertion.assertEquals("a", "b", "msg");
                      assertion.assertEquals(1.0, 2.0, 0.1);
                      assertion.assertEquals(1.0, 2.0, 0.1, "msg");
                      assertion.assertNotEquals(3, 4);
                      assertion.assertNotEquals(1.0, 2.0, 0.1);
                  }
              }
              """,
            """
              import org.testng.asserts.Assertion;

              import static org.assertj.core.api.Assertions.assertThat;
              import static org.assertj.core.api.Assertions.within;

              class Test {
                  void test(Assertion assertion) {
                      assertThat("a").isEqualTo("b");
                      assertThat("a").as("msg").isEqualTo("b");
                      assertThat(1.0).isCloseTo(2.0, within(0.1));
                      assertThat(1.0).as("msg").isCloseTo(2.0, within(0.1));
                      assertThat(3).isNotEqualTo(4);
                      assertThat(1.0).isNotCloseTo(2.0, within(0.1));
                  }
              }
              """
          )
        );
    }

    @Test
    void booleanNullSameNoOrder() {
        rewriteRun(
          //language=java
          java(
            """
              import org.testng.asserts.Assertion;

              class Test {
                  void test(Assertion assertion, boolean c, Object a, Object b, Object[] xs, Object[] ys) {
                      assertion.assertTrue(c);
                      assertion.assertFalse(c, "msg");
                      assertion.assertNull(a);
                      assertion.assertNotNull(b, "msg");
                      assertion.assertSame(a, b);
                      assertion.assertNotSame(a, b, "msg");
                      assertion.assertEqualsNoOrder(xs, ys);
                      assertion.assertEqualsNoOrder(xs, ys, "msg");
                  }
              }
              """,
            """
              import org.testng.asserts.Assertion;

              import static org.assertj.core.api.Assertions.assertThat;

              class Test {
                  void test(Assertion assertion, boolean c, Object a, Object b, Object[] xs, Object[] ys) {
                      assertThat(c).isTrue();
                      assertThat(c).as("msg").isFalse();
                      assertThat(a).isNull();
                      assertThat(b).as("msg").isNotNull();
                      assertThat(a).isSameAs(b);
                      assertThat(a).as("msg").isNotSameAs(b);
                      assertThat(xs).containsExactlyInAnyOrder(ys);
                      assertThat(xs).as("msg").containsExactlyInAnyOrder(ys);
                  }
              }
              """
          )
        );
    }

    @Test
    void failVariants() {
        rewriteRun(
          //language=java
          java(
            """
              import org.testng.asserts.Assertion;

              class Test {
                  void test(Assertion assertion) {
                      assertion.fail();
                      assertion.fail("msg");
                      assertion.fail("msg", new IllegalStateException());
                  }
              }
              """,
            """
              import org.testng.asserts.Assertion;

              import static org.assertj.core.api.Assertions.fail;

              class Test {
                  void test(Assertion assertion) {
                      fail("");
                      fail("msg");
                      fail("msg", new IllegalStateException());
                  }
              }
              """
          )
        );
    }

    @Test
    void removesDeadLocalInstance() {
        rewriteRun(
          //language=java
          java(
            """
              import org.testng.asserts.Assertion;

              class Test {
                  void test() {
                      Assertion assertion = new Assertion();
                      assertion.assertEquals("a", "b");
                      assertion.assertTrue(true);
                  }
              }
              """,
            """
              import static org.assertj.core.api.Assertions.assertThat;

              class Test {
                  void test() {
                      assertThat("a").isEqualTo("b");
                      assertThat(true).isTrue();
                  }
              }
              """
          )
        );
    }

    @Test
    void keepsLocalWhenReferencedElsewhere() {
        rewriteRun(
          //language=java
          java(
            """
              import org.testng.asserts.Assertion;

              class Test {
                  Assertion sink;
                  void test() {
                      Assertion assertion = new Assertion();
                      assertion.assertEquals("a", "b");
                      sink = assertion;
                  }
              }
              """,
            """
              import org.testng.asserts.Assertion;

              import static org.assertj.core.api.Assertions.assertThat;

              class Test {
                  Assertion sink;
                  void test() {
                      Assertion assertion = new Assertion();
                      assertThat("a").isEqualTo("b");
                      sink = assertion;
                  }
              }
              """
          )
        );
    }

    @Test
    void doesNotRemoveField() {
        rewriteRun(
          //language=java
          java(
            """
              import org.testng.asserts.Assertion;

              class Test {
                  private final Assertion assertion = new Assertion();
                  void test() {
                      assertion.assertEquals("a", "b");
                  }
              }
              """,
            """
              import org.testng.asserts.Assertion;

              import static org.assertj.core.api.Assertions.assertThat;

              class Test {
                  private final Assertion assertion = new Assertion();
                  void test() {
                      assertThat("a").isEqualTo("b");
                  }
              }
              """
          )
        );
    }

    @Test
    void deltaTypeFollowsResolvedOverload() {
        rewriteRun(
          //language=java
          java(
            """
              import org.testng.asserts.Assertion;

              class Test {
                  void test(Assertion assertion, double d, long elapsed, int count, Integer boxed) {
                      assertion.assertEquals(d, 1.0, 0);
                      assertion.assertEquals(d, 1.0, 0, "msg");
                      assertion.assertEquals(d, 1.0, boxed);
                      assertion.assertEquals(elapsed, 100, 10);
                      assertion.assertEquals(count, 5, 0);
                      assertion.assertNotEquals(d, 1.0, count + 1);
                      assertion.assertNotEquals(count, 5, 1.0, "msg");
                  }
              }
              """,
            """
              import org.testng.asserts.Assertion;

              import static org.assertj.core.api.Assertions.assertThat;
              import static org.assertj.core.api.Assertions.within;

              class Test {
                  void test(Assertion assertion, double d, long elapsed, int count, Integer boxed) {
                      assertThat(d).isCloseTo(1.0, within((double) 0));
                      assertThat(d).as("msg").isCloseTo(1.0, within((double) 0));
                      assertThat(d).isCloseTo(1.0, within((double) boxed));
                      assertThat((float) elapsed).isCloseTo(100, within((float) 10));
                      assertThat((float) count).isCloseTo(5, within((float) 0));
                      assertThat(d).isNotCloseTo(1.0, within((double) (count + 1)));
                      assertThat((double) count).as("msg").isNotCloseTo(5, within(1.0));
                  }
              }
              """
          )
        );
    }

    @Test
    void floatActualWithDoubleDelta() {
        rewriteRun(
          // AssertJ has no `isCloseTo` for a `float` with an `Offset<Double>`
          spec -> spec
            .afterParser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "assertj-core-3", "testng-7"))
            .recipeQualityValidation(RecipeQualityValidation.builder().compilableOutput(true).build()),
          //language=java
          java(
            """
              import org.testng.asserts.Assertion;

              class Test {
                  void test(Assertion assertion, float actual) {
                      assertion.assertEquals(actual, 1.0f, 0.001);
                      assertion.assertNotEquals(actual, 1.0f, 0.001, "msg");
                  }
              }
              """,
            """
              import org.testng.asserts.Assertion;

              import static org.assertj.core.api.Assertions.assertThat;
              import static org.assertj.core.api.Assertions.within;

              class Test {
                  void test(Assertion assertion, float actual) {
                      assertThat((double) actual).isCloseTo(1.0f, within(0.001));
                      assertThat((double) actual).as("msg").isNotCloseTo(1.0f, within(0.001));
                  }
              }
              """
          )
        );
    }

    @Test
    void unresolvedOverloadIsNotChanged() {
        rewriteRun(
          // No overload takes these arguments, so the invocations have no method type to tell a delta from a message.
          spec -> spec.typeValidationOptions(TypeValidation.all().methodInvocations(false)),
          //language=java
          java(
            """
              import org.testng.asserts.Assertion;

              import java.math.BigDecimal;

              class Test {
                  void test(Assertion assertion, BigDecimal actual, BigDecimal expected, BigDecimal tolerance) {
                      assertion.assertEquals(actual, expected, tolerance);
                      assertion.assertNotEquals(actual, expected, tolerance, "msg");
                  }
              }
              """
          )
        );
    }
}
