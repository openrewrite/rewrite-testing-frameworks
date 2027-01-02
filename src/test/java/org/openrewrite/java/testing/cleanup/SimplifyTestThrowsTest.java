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

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class SimplifyTestThrowsTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(),
            "junit-jupiter-api-5", "junit-jupiter-params-5"))
          .recipe(new SimplifyTestThrows());
    }

    @DocumentExample
    @Test
    void simplifyExceptions() {
        //language=java
        rewriteRun(
          java(
            """
              import java.io.IOException;
              import org.junit.jupiter.api.Test;

              class ATest {
                  @Test
                  void throwsMultiple() throws IOException, ArrayIndexOutOfBoundsException, ClassCastException {
                  }
              }
              """,
            """
              import org.junit.jupiter.api.Test;

              class ATest {
                  @Test
                  void throwsMultiple() throws Exception {
                  }
              }
              """
          )
        );
    }

    @Test
    void callersThatTakeAnException() {
        //language=java
        rewriteRun(
          java(
            """
              import java.io.IOException;
              import org.junit.jupiter.api.Assertions;
              import org.junit.jupiter.api.Test;

              class ATest {
                  @Test
                  void called() throws IOException {
                  }

                  @Test
                  void callingTest() throws IOException {
                      called();
                  }

                  void declares() throws Exception {
                      called();
                  }

                  void catches() {
                      try {
                          called();
                      } catch (Exception e) {
                      }
                      Assertions.assertDoesNotThrow(() -> called());
                      Assertions.assertDoesNotThrow(this::called);
                  }
              }
              """,
            """
              import org.junit.jupiter.api.Assertions;
              import org.junit.jupiter.api.Test;

              class ATest {
                  @Test
                  void called() throws Exception {
                  }

                  @Test
                  void callingTest() throws Exception {
                      called();
                  }

                  void declares() throws Exception {
                      called();
                  }

                  void catches() {
                      try {
                          called();
                      } catch (Exception e) {
                      }
                      Assertions.assertDoesNotThrow(() -> called());
                      Assertions.assertDoesNotThrow(this::called);
                  }
              }
              """
          )
        );
    }

    @Nested
    class NoChange {

        @Test
        void anotherTypeCalledException() {
            //language=java
            rewriteRun(
              java(
                """
                  import java.io.IOException;
                  import org.junit.jupiter.api.Test;

                  class ATest {
                      static class Exception extends RuntimeException {
                      }

                      @Test
                      void throwsIOException() throws IOException {
                          throw new IOException();
                      }
                  }
                  """
              )
            );
        }

        @Test
        void exceptionFromAnotherFile() {
            //language=java
            rewriteRun(
              java(
                """
                  package a;

                  public class BaseTest {
                      public static class Exception extends RuntimeException {
                      }
                  }
                  """
              ),
              java(
                """
                  package b;

                  class Exception extends RuntimeException {
                  }
                  """
              ),
              java(
                """
                  import a.BaseTest;
                  import org.junit.jupiter.api.Test;

                  import java.io.IOException;

                  class InheritingTest extends BaseTest {
                      @Test
                      void throwsIOException() throws IOException {
                          throw new IOException();
                      }
                  }
                  """
              ),
              java(
                """
                  package b;

                  import org.junit.jupiter.api.Test;

                  import java.io.IOException;

                  class SamePackageTest {
                      @Test
                      void throwsIOException() throws IOException {
                          throw new IOException();
                      }
                  }
                  """
              )
            );
        }

        @Test
        void callersThatDoNotTakeAnException() {
            //language=java
            rewriteRun(
              java(
                """
                  import java.io.IOException;
                  import org.junit.jupiter.api.Test;

                  class ATest {
                      @Test
                      void called() throws IOException {
                      }

                      @Test
                      void calledByATest() throws IOException {
                          called();
                      }

                      void declares() throws IOException {
                          calledByATest();
                      }

                      @Test
                      void referenced() throws IllegalStateException {
                      }

                      Runnable reference() {
                          return this::referenced;
                      }
                  }
                  """
              ),
              java(
                """
                  import java.io.IOException;
                  import org.junit.jupiter.api.Test;

                  class BaseTest {
                      @Test
                      void overridden() throws IOException {
                      }
                  }
                  """
              ),
              java(
                """
                  import java.io.IOException;

                  class SubTest extends BaseTest {
                      @Override
                      void overridden() throws IOException {
                          super.overridden();
                      }
                  }
                  """
              )
            );
        }

        @Test
        void normalMethodNoChanges() {
            //language=java
            rewriteRun(
              java(
                """
                  import java.io.IOException;
                  import org.junit.jupiter.api.Test;

                  class ATest {
                      void noTest() throws IOException {
                      }
                  }
                  """
              )
            );
        }

        @Test
        void noThrowsDeclaration() {
            //language=java
            rewriteRun(
              java(
                """
                  import org.junit.jupiter.api.Test;

                  class ATest {
                      @Test
                      void noThrows() {
                      }
                  }
                  """
              )
            );
        }

        @Test
        void usesGeneralExceptionAlready() {
            //language=java
            rewriteRun(
              java(
                """
                  import org.junit.jupiter.api.Test;

                  class ATest {
                      @Test
                      void throwsEx() throws Exception {
                      }
                  }
                  """
              )
            );
        }


        @Test
        void subclassImplementsAnInterface() {
            //language=java
            rewriteRun(
              java(
                """
                  import java.io.IOException;
                  import org.junit.jupiter.api.Test;

                  interface Loader {
                      void load() throws IOException;
                  }

                  class ATest {
                      @Test
                      public void load() throws IOException {
                      }
                  }

                  class LoaderTest extends ATest implements Loader {
                  }
                  """
              )
            );
        }

        @Test
        void callerRethrows() {
            //language=java
            rewriteRun(
              java(
                """
                  import java.io.IOException;
                  import org.junit.jupiter.api.Test;

                  class ATest {
                      @Test
                      void load() throws IOException {
                      }

                      void reload() throws IOException {
                          try {
                              load();
                          } catch (Exception e) {
                              throw e;
                          }
                      }
                  }
                  """
              )
            );
        }

        @Test
        void retainThrowable() {
            //language=java
            rewriteRun(
              java(
                """
                  import org.junit.jupiter.api.Test;

                  class ATest {
                      @Test
                      void throwsMultiple() throws Throwable {
                      }
                  }
                  """
              )
            );
        }
    }
}
