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
package org.openrewrite.java.testing.junit5;

import org.junit.jupiter.api.Test;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.Issue;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

@SuppressWarnings("JUnitMalformedDeclaration")
class LifecycleNonPrivateTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion()
            .classpathFromResources(new InMemoryExecutionContext(), "junit-jupiter-api-5"))
          .recipe(new LifecycleNonPrivate());
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/241")
    @Test
    void beforeEachPrivate() {
        //language=java
        rewriteRun(
          java(
            """
              import org.junit.jupiter.api.BeforeEach;

              class MyTest {
                  @BeforeEach
                  private void beforeEach() {
                  }
                  private void unaffected() {
                  }
              }
              """,
            """
              import org.junit.jupiter.api.BeforeEach;

              class MyTest {
                  @BeforeEach
                  void beforeEach() {
                  }
                  private void unaffected() {
                  }
              }
              """
          )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/241")
    @Test
    void afterAllPrivate() {
        //language=java
        rewriteRun(
          java(
            """
              import org.junit.jupiter.api.AfterAll;

              class MyTest {
                  @AfterAll
                  private static void afterAll() {
                  }
                  private void unaffected() {
                  }
              }
              """,
            """
              import org.junit.jupiter.api.AfterAll;

              class MyTest {
                  @AfterAll
                  static void afterAll() {
                  }
                  private void unaffected() {
                  }
              }
              """
          )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/241")
    @Test
    void beforeEachAfterAllUnchanged() {
        //language=java
        rewriteRun(
          java(
            """
              import org.junit.jupiter.api.AfterAll;
              import org.junit.jupiter.api.BeforeEach;

              class MyTest {
                  @BeforeEach
                  void beforeEach() {
                  }
                  @AfterAll
                  static void afterAll() {
                  }
                  private void unaffected() {
                  }
              }
              """
          )
        );
    }

    @Test
    void keepPrivateWhereASubclassHasTheSameMethod() {
        //language=java
        rewriteRun(
          java(
            """
              import org.junit.jupiter.api.BeforeEach;

              class BaseTest {
                  private int value;

                  @BeforeEach
                  private void setUp() {
                      value = 1;
                  }

                  int value() {
                      setUp();
                      return value;
                  }
              }
              """
          ),
          java(
            """
              class MyTest extends BaseTest {
                  void setUp() {
                  }
              }
              """
          )
        );
    }

    @Test
    void subclassInAnotherPackageOrWithOtherParameters() {
        //language=java
        rewriteRun(
          java(
            """
              package a;

              import org.junit.jupiter.api.BeforeEach;

              public class BaseTest {
                  @BeforeEach
                  private void setUp() {
                  }
              }
              """,
            """
              package a;

              import org.junit.jupiter.api.BeforeEach;

              public class BaseTest {
                  @BeforeEach
                  void setUp() {
                  }
              }
              """
          ),
          java(
            """
              package a;

              class OverloadTest extends BaseTest {
                  void setUp(int value) {
                  }
              }
              """
          ),
          java(
            """
              package b;

              class MyTest extends a.BaseTest {
                  void setUp() {
                  }
              }
              """
          )
        );
    }

    @Test
    void keepPrivateWhereASubclassImplementsTheSameMethod() {
        //language=java
        rewriteRun(
          java(
            """
              import org.junit.jupiter.api.BeforeEach;

              class OuterTest {
                  interface SetUp {
                      default void setUp() {
                      }
                  }

                  static class BaseTest {
                      @BeforeEach
                      private void setUp() {
                      }
                  }

                  static class MyTest extends BaseTest implements SetUp {
                  }
              }
              """
          )
        );
    }

    @Test
    void keepPrivateWhereASubclassCallsAnotherMethodOfTheSameName() {
        //language=java
        rewriteRun(
          java(
            """
              import org.junit.jupiter.api.BeforeEach;

              class OuterTest {
                  static void setUp() {
                  }

                  static class BaseTest {
                      @BeforeEach
                      private void setUp() {
                      }
                  }

                  static class MyTest extends BaseTest {
                      void reset() {
                          setUp();
                      }
                  }
              }
              """
          )
        );
    }

    @Test
    void keepPrivateWhereAnotherClassCallsAnOverload() {
        //language=java
        rewriteRun(
          java(
            """
              import org.junit.jupiter.api.BeforeEach;
              import org.junit.jupiter.api.TestInfo;

              class MyTest {
                  @BeforeEach
                  private void setUp(TestInfo info) {
                  }

                  void setUp(Object value) {
                  }
              }

              class Caller {
                  void call(MyTest test) {
                      test.setUp(null);
                  }
              }
              """
          )
        );
    }

    @Test
    void staticMethodThatASubclassHides() {
        //language=java
        rewriteRun(
          java(
            """
              import org.junit.jupiter.api.BeforeAll;

              class BaseTest {
                  @BeforeAll
                  private static void init() {
                  }
              }

              class MyTest extends BaseTest {
                  static void init() {
                  }

                  void call() {
                      init();
                  }
              }
              """,
            """
              import org.junit.jupiter.api.BeforeAll;

              class BaseTest {
                  @BeforeAll
                  static void init() {
                  }
              }

              class MyTest extends BaseTest {
                  static void init() {
                  }

                  void call() {
                      init();
                  }
              }
              """
          )
        );
    }
}
