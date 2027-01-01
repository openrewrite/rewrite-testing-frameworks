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
    void nestedArraysAndNulls() {
        //language=java
        rewriteRun(
          java(
            """
              import java.util.*;

              import static org.testng.Assert.assertEquals;

              class MyTest {
                  void test(int[][] matrix, int[][] otherMatrix, List<String> list, String string) {
                      assertEquals(matrix, otherMatrix);
                      assertEquals(matrix, otherMatrix, "message");
                      assertEquals(list, null);
                      assertEquals(null, string);
                  }
              }
              """,
            """
              import java.util.*;

              import static org.assertj.core.api.Assertions.assertThat;

              class MyTest {
                  void test(int[][] matrix, int[][] otherMatrix, List<String> list, String string) {
                      assertThat(matrix).isDeepEqualTo(otherMatrix);
                      assertThat(matrix).as("message").isDeepEqualTo(otherMatrix);
                      assertThat(list).isEqualTo(null);
                      assertThat(string).isEqualTo(null);
                  }
              }
              """
          )
        );
    }

    @Test
    void keepPaths() {
        //language=java
        rewriteRun(
          java(
            """
              import java.nio.file.Path;

              import static org.testng.Assert.assertEquals;

              class MyTest {
                  void test(Path path, Path otherPath) {
                      assertEquals(path, otherPath);
                      assertEquals(path, otherPath, "message");
                  }
              }
              """
          )
        );
    }

    @Test
    void keepElementsOfOtherTypes() {
        //language=java
        rewriteRun(
          java(
            """
              import java.util.*;

              import static org.testng.Assert.assertEquals;

              class MyTest {
                  void test(List<? extends Number> numbers, List<Integer> integers, List<String> strings, Collection<Object> objects, int[][][] cube, int[][][] otherCube, String[] array, Object[] otherArray) {
                      assertEquals(numbers, integers);
                      assertEquals(strings, objects);
                      assertEquals(cube, otherCube);
                      assertEquals(array, otherArray);
                      Iterator<String> iterator = strings.iterator();
                      iterator = strings.iterator();
                      assertEquals(strings.iterator(), iterator);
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
    void widenBoxedActualAsTestNgDoes() {
        //language=java
        rewriteRun(
          java(
            """
              import static org.testng.Assert.assertEquals;

              class MyTest {
                  void test(Integer count, Long total, Float ratio, Integer expected) {
                      assertEquals(count, 10.0, 2.0);
                      assertEquals(total, 10.0, 2.0, "message");
                      assertEquals(ratio, 1.0, 0.1);
                      assertEquals(count, expected, 2.0);
                  }
              }
              """,
            """
              import static org.assertj.core.api.Assertions.assertThat;
              import static org.assertj.core.api.Assertions.within;

              class MyTest {
                  void test(Integer count, Long total, Float ratio, Integer expected) {
                      assertThat((double) count).isCloseTo(10.0, within(2.0));
                      assertThat((double) total).as("message").isCloseTo(10.0, within(2.0));
                      assertThat((double) ratio).isCloseTo(1.0, within(0.1));
                      assertThat((double) count).isCloseTo(expected, within(2.0));
                  }
              }
              """
          )
        );
    }

    @Test
    void widenActualAsTestNgDoes() {
        //language=java
        rewriteRun(
          java(
            """
              import static org.testng.Assert.assertEquals;

              class MyTest {
                  void test(byte[] bytes, short s, char c, int i, long l, float f, Long boxed) {
                      assertEquals(bytes[0], 1);
                      assertEquals(c, 97);
                      assertEquals(s, 1, "message");
                      assertEquals(i, 1L);
                      assertEquals(i, boxed);
                      assertEquals(l, 1);
                      assertEquals(i, 10.0, 2.0);
                      assertEquals(i + 1, 10, 2.0);
                      assertEquals(l, 10, 2.0, "message");
                      assertEquals(f, 1.0, 0.1);
                      assertEquals(i, 10, 0.0);
                  }
              }
              """,
            """
              import static org.assertj.core.api.Assertions.assertThat;
              import static org.assertj.core.api.Assertions.within;

              class MyTest {
                  void test(byte[] bytes, short s, char c, int i, long l, float f, Long boxed) {
                      assertThat((int) bytes[0]).isEqualTo(1);
                      assertThat((int) c).isEqualTo(97);
                      assertThat((int) s).as("message").isEqualTo(1);
                      assertThat(i).isEqualTo(1L);
                      assertThat((long) i).isEqualTo(boxed);
                      assertThat(l).isEqualTo(1);
                      assertThat((double) i).isCloseTo(10.0, within(2.0));
                      assertThat((double) (i + 1)).isCloseTo(10, within(2.0));
                      assertThat((double) l).as("message").isCloseTo(10, within(2.0));
                      assertThat((double) f).isCloseTo(1.0, within(0.1));
                      assertThat(i).isEqualTo(10);
                  }
              }
              """
          )
        );
    }
}
