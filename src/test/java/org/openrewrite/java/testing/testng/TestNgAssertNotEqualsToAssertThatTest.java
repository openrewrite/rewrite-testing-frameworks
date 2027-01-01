/*
 * Copyright 2027 the original author or authors.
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
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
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

    @Test
    void integralActualWithDelta() {
        //language=java
        rewriteRun(
          java(
            """
              import static org.testng.Assert.assertNotEquals;

              class MyTest {
                  void test(int i, long l) {
                      assertNotEquals(i, 10.0, 2.0);
                      assertNotEquals(l, 10, 2.0, "message");
                      assertNotEquals(i, 10, 0.0);
                  }
              }
              """,
            """
              import static org.assertj.core.api.Assertions.assertThat;
              import static org.assertj.core.api.Assertions.within;

              class MyTest {
                  void test(int i, long l) {
                      assertThat((double) i).isNotCloseTo(10.0, within(2.0));
                      assertThat((double) l).as("message").isNotCloseTo(10, within(2.0));
                      assertThat(i).isNotEqualTo(10);
                  }
              }
              """
          )
        );
    }
}
