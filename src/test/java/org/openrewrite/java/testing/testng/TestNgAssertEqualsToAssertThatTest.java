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
package org.openrewrite.java.testing.testng;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeQualityValidation;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class TestNgAssertEqualsToAssertThatTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "testng-7"))
          .recipe(new TestNgAssertEqualsToAssertThat());
    }

    @DocumentExample
    @Test
    void collectionsUseElementWiseAssertion() {
        rewriteRun(
          //language=java
          java(
            """
              import java.util.List;

              import static org.testng.Assert.assertEquals;

              class Test {
                  void test(List<String> actual, List<String> expected) {
                      assertEquals(actual, expected);
                      assertEquals(actual, expected, "foo");
                  }
              }
              """,
            """
              import java.util.List;

              import static org.assertj.core.api.Assertions.assertThat;

              class Test {
                  void test(List<String> actual, List<String> expected) {
                      assertThat(actual).containsExactlyElementsOf(expected);
                      assertThat(actual).as("foo").containsExactlyElementsOf(expected);
                  }
              }
              """
          )
        );
    }

    @Test
    void arraysUseContainsExactly() {
        rewriteRun(
          //language=java
          java(
            """
              import static org.testng.Assert.assertEquals;

              class Test {
                  void test(String[] actual, String[] expected) {
                      assertEquals(actual, expected);
                      assertEquals(actual, expected, "foo");
                  }
              }
              """,
            """
              import static org.assertj.core.api.Assertions.assertThat;

              class Test {
                  void test(String[] actual, String[] expected) {
                      assertThat(actual).containsExactly(expected);
                      assertThat(actual).as("foo").containsExactly(expected);
                  }
              }
              """
          )
        );
    }

    @Test
    void setsUseInAnyOrder() {
        rewriteRun(
          //language=java
          java(
            """
              import java.util.Set;

              import static org.testng.Assert.assertEquals;

              class Test {
                  void test(Set<String> actual, Set<String> expected) {
                      assertEquals(actual, expected);
                  }
              }
              """,
            """
              import java.util.Set;

              import static org.assertj.core.api.Assertions.assertThat;

              class Test {
                  void test(Set<String> actual, Set<String> expected) {
                      assertThat(actual).containsExactlyInAnyOrderElementsOf(expected);
                  }
              }
              """
          )
        );
    }

    @Test
    void mapsKeepIsEqualTo() {
        rewriteRun(
          //language=java
          java(
            """
              import java.util.Map;

              import static org.testng.Assert.assertEquals;

              class Test {
                  void test(Map<String, String> actual, Map<String, String> expected) {
                      assertEquals(actual, expected);
                  }
              }
              """,
            """
              import java.util.Map;

              import static org.assertj.core.api.Assertions.assertThat;

              class Test {
                  void test(Map<String, String> actual, Map<String, String> expected) {
                      assertThat(actual).isEqualTo(expected);
                  }
              }
              """
          )
        );
    }

    @Test
    void iteratorsUseToIterable() {
        rewriteRun(
          //language=java
          java(
            """
              import java.util.Iterator;

              import static org.testng.Assert.assertEquals;

              class Test {
                  void test(Iterator<String> actual, Iterator<String> expected) {
                      assertEquals(actual, expected);
                  }
              }
              """,
            """
              import java.util.Iterator;

              import static org.assertj.core.api.Assertions.assertThat;

              class Test {
                  void test(Iterator<String> actual, Iterator<String> expected) {
                      assertThat(actual).toIterable().containsExactlyElementsOf(() -> expected);
                  }
              }
              """
          )
        );
    }

    @Test
    void scalarsKeepIsEqualTo() {
        rewriteRun(
          //language=java
          java(
            """
              import static org.testng.Assert.assertEquals;

              class Test {
                  void test() {
                      assertEquals(1, 1);
                      assertEquals("a", "a", "foo");
                  }
              }
              """,
            """
              import static org.assertj.core.api.Assertions.assertThat;

              class Test {
                  void test() {
                      assertThat(1).isEqualTo(1);
                      assertThat("a").as("foo").isEqualTo("a");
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
              import static org.testng.Assert.assertEquals;

              class Test {
                  void test(double d, float f, int i, long l, char c, Integer boxedInt, Long boxedLong) {
                      assertEquals(d, 1.0, 0);
                      assertEquals(d, 1.0, 0, "foo");
                      assertEquals(f, 2f, 0);
                      assertEquals(d, 1.0, i);
                      assertEquals(d, 1.0, l);
                      assertEquals(d, 1.0, c);
                      assertEquals(d, 1.0, boxedInt);
                      assertEquals(d, 1.0, boxedLong, "foo");
                      assertEquals(d, 1.0, i + 1);
                  }
              }
              """,
            """
              import static org.assertj.core.api.Assertions.assertThat;
              import static org.assertj.core.api.Assertions.within;

              class Test {
                  void test(double d, float f, int i, long l, char c, Integer boxedInt, Long boxedLong) {
                      assertThat(d).isCloseTo(1.0, within((double) 0));
                      assertThat(d).as("foo").isCloseTo(1.0, within((double) 0));
                      assertThat(f).isCloseTo(2f, within((float) 0));
                      assertThat(d).isCloseTo(1.0, within((double) i));
                      assertThat(d).isCloseTo(1.0, within((double) l));
                      assertThat(d).isCloseTo(1.0, within((double) c));
                      assertThat(d).isCloseTo(1.0, within((double) boxedInt));
                      assertThat(d).as("foo").isCloseTo(1.0, within((double) boxedLong));
                      assertThat(d).isCloseTo(1.0, within((double) (i + 1)));
                  }
              }
              """
          )
        );
    }

    @Test
    void integralActualKeepsDelta() {
        rewriteRun(
          //language=java
          java(
            """
              import static org.testng.Assert.assertEquals;

              class Test {
                  void test(long elapsed, int count, int offset, Integer boxed) {
                      assertEquals(elapsed, 100, 10);
                      assertEquals(elapsed, 100, 10, "Took too long");
                      assertEquals(count, 1.5, 0.5);
                      assertEquals(count + offset, 5, 1.0);
                      assertEquals(boxed, 5, 0.0);
                  }
              }
              """,
            """
              import static org.assertj.core.api.Assertions.assertThat;
              import static org.assertj.core.api.Assertions.within;

              class Test {
                  void test(long elapsed, int count, int offset, Integer boxed) {
                      assertThat((float) elapsed).isCloseTo(100, within((float) 10));
                      assertThat((float) elapsed).as("Took too long").isCloseTo(100, within((float) 10));
                      assertThat((double) count).isCloseTo(1.5, within(0.5));
                      assertThat((double) (count + offset)).isCloseTo(5, within(1.0));
                      assertThat((double) boxed).isCloseTo(5, within(0.0));
                  }
              }
              """
          )
        );
    }

    @Test
    void integralValuesDropZeroDelta() {
        rewriteRun(
          //language=java
          java(
            """
              import static org.testng.Assert.assertEquals;

              class Test {
                  void test(int count, long total) {
                      assertEquals(count, 5, 0);
                      assertEquals(count, 5, 0, "foo");
                      assertEquals(total, 5L, 0.0);
                      assertEquals(count, 5L, 0);
                  }
              }
              """,
            """
              import static org.assertj.core.api.Assertions.assertThat;

              class Test {
                  void test(int count, long total) {
                      assertThat(count).isEqualTo(5);
                      assertThat(count).as("foo").isEqualTo(5);
                      assertThat(total).isEqualTo(5L);
                      assertThat(count).isEqualTo(5L);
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
            .afterParser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "assertj-core-3"))
            .recipeQualityValidation(RecipeQualityValidation.builder().compilableOutput(true).build()),
          //language=java
          java(
            """
              import static org.testng.Assert.assertEquals;

              class Test {
                  void test(float actual) {
                      assertEquals(actual, 1.0f, 0.001);
                      assertEquals(actual, 1.0f, 0.001, "foo");
                  }
              }
              """,
            """
              import static org.assertj.core.api.Assertions.assertThat;
              import static org.assertj.core.api.Assertions.within;

              class Test {
                  void test(float actual) {
                      assertThat((double) actual).isCloseTo(1.0f, within(0.001));
                      assertThat((double) actual).as("foo").isCloseTo(1.0f, within(0.001));
                  }
              }
              """
          )
        );
    }

    @Test
    void arraysWithIntegerDelta() {
        rewriteRun(
          //language=java
          java(
            """
              import static org.testng.Assert.assertEquals;

              class Test {
                  void test(double[] doubles, float[] floats) {
                      assertEquals(doubles, new double[]{1.0}, 0);
                      assertEquals(doubles, new double[]{1.0}, 0, "foo");
                      assertEquals(floats, new float[]{1f}, 0);
                  }
              }
              """,
            """
              import static org.assertj.core.api.Assertions.assertThat;
              import static org.assertj.core.api.Assertions.within;

              class Test {
                  void test(double[] doubles, float[] floats) {
                      assertThat(doubles).containsExactly(new double[]{1.0}, within((double) 0));
                      assertThat(doubles).as("foo").containsExactly(new double[]{1.0}, within((double) 0));
                      assertThat(floats).containsExactly(new float[]{1f}, within((float) 0));
                  }
              }
              """
          )
        );
    }

    @Test
    void floatingPointDeltaOrMessage() {
        rewriteRun(
          //language=java
          java(
            """
              import static org.testng.Assert.assertEquals;

              class Test {
                  void test(double d, Double boxed, Double delta, double[] doubles, String message) {
                      assertEquals(d, 1.0, 0.1);
                      assertEquals(d, 1.0, 0.1, message);
                      assertEquals(boxed, 1.0, delta);
                      assertEquals(doubles, new double[]{1.0}, 0.1);
                      assertEquals(d, 1.0, message);
                      assertEquals(doubles, new double[]{1.0}, message);
                  }
              }
              """,
            """
              import static org.assertj.core.api.Assertions.assertThat;
              import static org.assertj.core.api.Assertions.within;

              class Test {
                  void test(double d, Double boxed, Double delta, double[] doubles, String message) {
                      assertThat(d).isCloseTo(1.0, within(0.1));
                      assertThat(d).as(message).isCloseTo(1.0, within(0.1));
                      assertThat(boxed).isCloseTo(1.0, within(delta));
                      assertThat(doubles).containsExactly(new double[]{1.0}, within(0.1));
                      assertThat(d).as(message).isEqualTo(1.0);
                      assertThat(doubles).as(message).containsExactly(new double[]{1.0});
                  }
              }
              """
          )
        );
    }
}
