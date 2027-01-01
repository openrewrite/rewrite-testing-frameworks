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
package org.openrewrite.java.testing.testng;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeQualityValidation;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class TestNgAssertNotEqualsToAssertThatTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "testng-7"))
          .recipe(new TestNgAssertNotEqualsToAssertThat());
    }

    @DocumentExample
    @Test
    void floatingPointDeltaOrMessage() {
        rewriteRun(
          //language=java
          java(
            """
              import static org.testng.Assert.assertNotEquals;

              class Test {
                  void test(double d, Double boxed, Double delta, String message) {
                      assertNotEquals(d, 1.0, 0.1);
                      assertNotEquals(d, 1.0, 0.1, message);
                      assertNotEquals(boxed, 1.0, delta);
                      assertNotEquals(d, 1.0, message);
                  }
              }
              """,
            """
              import static org.assertj.core.api.Assertions.assertThat;
              import static org.assertj.core.api.Assertions.within;

              class Test {
                  void test(double d, Double boxed, Double delta, String message) {
                      assertThat(d).isNotCloseTo(1.0, within(0.1));
                      assertThat(d).as(message).isNotCloseTo(1.0, within(0.1));
                      assertThat(boxed).isNotCloseTo(1.0, within(delta));
                      assertThat(d).as(message).isNotEqualTo(1.0);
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
              import static org.testng.Assert.assertNotEquals;

              class Test {
                  void test(double d, float f, long l, Integer boxed) {
                      assertNotEquals(d, 1.0, 0);
                      assertNotEquals(d, 1.0, 0, "foo");
                      assertNotEquals(f, 2f, 0);
                      assertNotEquals(d, 1.0, l);
                      assertNotEquals(d, 1.0, boxed);
                      assertNotEquals(d, 1.0, l + 1);
                  }
              }
              """,
            """
              import static org.assertj.core.api.Assertions.assertThat;
              import static org.assertj.core.api.Assertions.within;

              class Test {
                  void test(double d, float f, long l, Integer boxed) {
                      assertThat(d).isNotCloseTo(1.0, within((double) 0));
                      assertThat(d).as("foo").isNotCloseTo(1.0, within((double) 0));
                      assertThat(f).isNotCloseTo(2f, within((float) 0));
                      assertThat(d).isNotCloseTo(1.0, within((double) l));
                      assertThat(d).isNotCloseTo(1.0, within((double) boxed));
                      assertThat(d).isNotCloseTo(1.0, within((double) (l + 1)));
                  }
              }
              """
          )
        );
    }

    @Test
    void integralActualKeepsDelta() {
        rewriteRun(
          // `isNotEqualTo(5L)` would compare an `Integer` with a `Long`, and always pass
          //language=java
          java(
            """
              import static org.testng.Assert.assertNotEquals;

              class Test {
                  void test(long elapsed, int count) {
                      assertNotEquals(elapsed, 100, 10);
                      assertNotEquals(count, 5, 1.0);
                      assertNotEquals(count, 5, 1.0, "Should differ");
                      assertNotEquals(count, 5L, 0);
                      assertNotEquals(count, 5L, 0.0, "Should differ");
                  }
              }
              """,
            """
              import static org.assertj.core.api.Assertions.assertThat;
              import static org.assertj.core.api.Assertions.within;

              class Test {
                  void test(long elapsed, int count) {
                      assertThat((float) elapsed).isNotCloseTo(100, within((float) 10));
                      assertThat((double) count).isNotCloseTo(5, within(1.0));
                      assertThat((double) count).as("Should differ").isNotCloseTo(5, within(1.0));
                      assertThat((float) count).isNotCloseTo(5L, within((float) 0));
                      assertThat((double) count).as("Should differ").isNotCloseTo(5L, within(0.0));
                  }
              }
              """
          )
        );
    }

    @Test
    void floatActualWithDoubleDelta() {
        rewriteRun(
          // AssertJ has no `isNotCloseTo` for a `float` with an `Offset<Double>`
          spec -> spec
            .afterParser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "assertj-core-3"))
            .recipeQualityValidation(RecipeQualityValidation.builder().compilableOutput(true).build()),
          //language=java
          java(
            """
              import static org.testng.Assert.assertNotEquals;

              class Test {
                  void test(float actual) {
                      assertNotEquals(actual, 1.0f, 0.001);
                      assertNotEquals(actual, 1.0f, 0.001, "foo");
                  }
              }
              """,
            """
              import static org.assertj.core.api.Assertions.assertThat;
              import static org.assertj.core.api.Assertions.within;

              class Test {
                  void test(float actual) {
                      assertThat((double) actual).isNotCloseTo(1.0f, within(0.001));
                      assertThat((double) actual).as("foo").isNotCloseTo(1.0f, within(0.001));
                  }
              }
              """
          )
        );
    }
}
