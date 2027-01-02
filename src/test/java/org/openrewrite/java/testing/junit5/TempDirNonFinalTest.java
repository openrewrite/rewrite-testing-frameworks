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

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.Issue;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.SourceSpecs;

import static org.openrewrite.java.Assertions.java;

class TempDirNonFinalTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .parser(JavaParser.fromJavaVersion()
            .classpathFromResources(new InMemoryExecutionContext(), "junit-jupiter-api-5"))
          .recipe(new TempDirNonFinal());
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/241")
    @Test
    void tempDirStaticFinalFile() {
        //language=java
        rewriteRun(
          java(
            """
              import org.junit.jupiter.api.io.TempDir;

              import java.io.File;

              class MyTest {
                  @TempDir
                  static final File tempDir;
              }
              """,
            """
              import org.junit.jupiter.api.io.TempDir;

              import java.io.File;

              class MyTest {
                  @TempDir
                  static File tempDir;
              }
              """
          )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/241")
    @Test
    void tempDirStaticFinalPath() {
        //language=java
        rewriteRun(
          java(
            """
              import org.junit.jupiter.api.io.TempDir;

              import java.nio.file.Path;

              class MyTest {
                  @TempDir
                  static final Path tempDir;
              }
              """,
            """
              import org.junit.jupiter.api.io.TempDir;

              import java.nio.file.Path;

              class MyTest {
                  @TempDir
                  static Path tempDir;
              }
              """
          )
        );
    }

    @Nested
    class NoChange {

        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/241, https://github.com/openrewrite/rewrite-testing-frameworks/issues/483")
        @Test
        void tempDirFileParameter() {
            //language=java
            rewriteRun(
              java(
                """
                  import java.io.File;
                  import org.junit.jupiter.api.Test;
                  import org.junit.jupiter.api.io.TempDir;

                  import java.nio.file.Path;

                  class MyTest {
                      @Test
                      void fileTest(@TempDir final File tempDir) {
                      }
                  }
                  """
              )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/241")
        @Test
        void tempDirStaticFile() {
            //language=java
            rewriteRun(
              java(
                """
                  import org.junit.jupiter.api.io.TempDir;

                  import java.io.File;

                  class MyTest {
                      @TempDir
                      static File tempDir;
                  }
                  """
              )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/241")
        @Test
        void tempDirStaticPath() {
            //language=java
            rewriteRun(
              java(
                """
                  import org.junit.jupiter.api.io.TempDir;

                  import java.nio.file.Path;

                  class MyTest {
                      @TempDir
                      static Path tempDir;
                  }
                  """
              )
            );
        }
    }

    @Test
    void keepsFinalOnConstants() {
        rewriteRun(
          //language=java
          java(
            """
              import org.junit.jupiter.api.io.TempDir;

              class MyTest {
                  @TempDir
                  static final String NAME = "name";

                  @TempDir
                  static final int SIZE = 1;

                  boolean isName(String s) {
                      switch (s) {
                          case NAME:
                              return true;
                          default:
                              return false;
                      }
                  }

                  byte size() {
                      byte size = SIZE;
                      return size;
                  }
              }
              """
          )
        );
    }

    @Test
    void keepsFinalOnResources() {
        rewriteRun(
          //language=java
          java(
            """
              import org.junit.jupiter.api.io.TempDir;

              import java.nio.file.Path;

              class MyTest {
                  static class Resource implements AutoCloseable {
                      @Override
                      public void close() {
                      }
                  }

                  @TempDir
                  static final Resource RESOURCE = new Resource();

                  @TempDir
                  static final Path dir = null;

                  Path use() {
                      try (RESOURCE) {
                          return dir;
                      }
                  }
              }
              """,
            """
              import org.junit.jupiter.api.io.TempDir;

              import java.nio.file.Path;

              class MyTest {
                  static class Resource implements AutoCloseable {
                      @Override
                      public void close() {
                      }
                  }

                  @TempDir
                  static final Resource RESOURCE = new Resource();

                  @TempDir
                  static Path dir = null;

                  Path use() {
                      try (RESOURCE) {
                          return dir;
                      }
                  }
              }
              """
          )
        );
    }

    @CsvSource({
      "RequiredArgsConstructor, final Path tempDir;",
      "Data,                    final Path tempDir;",
      "AllArgsConstructor,      final Path tempDir = null;",
      "Builder,                 final Path tempDir = null;",
      "With,                    final Path tempDir = null;"
    })
    @ParameterizedTest
    void keepsFinalThatDecidesWhatLombokWrites(String annotation, String field) {
        rewriteRun(
          lombok(annotation),
          //language=java
          java(
            """
              import lombok.%1$s;
              import org.junit.jupiter.api.io.TempDir;

              import java.nio.file.Path;

              @%1$s
              class MyTest {
                  @TempDir
                  %2$s
              }
              """.formatted(annotation, field)
          )
        );
    }

    @Test
    void keepsFinalForLazyGetter() {
        rewriteRun(
          lombok("Getter"),
          //language=java
          java(
            """
              import lombok.Getter;
              import org.junit.jupiter.api.io.TempDir;

              import java.nio.file.Path;

              class MyTest {
                  @TempDir
                  @Getter(lazy = true)
                  private final Path tempDir = null;
              }
              """
          )
        );
    }

    @CsvSource({
      "AllArgsConstructor,      final Path tempDir;,             Path tempDir;",
      "Builder,                 final Path tempDir;,             Path tempDir;",
      "RequiredArgsConstructor, final Path tempDir = null;,      Path tempDir = null;",
      "RequiredArgsConstructor, static final Path DIR = null;,   static Path DIR = null;",
      "Data,                    final Path tempDir = null;,      Path tempDir = null;",
      "Data,                    final Path tempDir; MyTest() { tempDir = null; }, Path tempDir; MyTest() { tempDir = null; }",
      "Getter,                  final Path tempDir = null;,      Path tempDir = null;"
    })
    @ParameterizedTest
    void removesFinalThatDoesNotChangeWhatLombokWrites(String annotation, String before, String after) {
        //language=java
        String source = """
          import lombok.%1$s;
          import org.junit.jupiter.api.io.TempDir;

          import java.nio.file.Path;

          @%1$s
          class MyTest {
              @TempDir
              %2$s
          }
          """;
        rewriteRun(
          lombok(annotation),
          java(source.formatted(annotation, before), source.formatted(annotation, after))
        );
    }

    private static SourceSpecs lombok(String annotation) {
        return java(
          """
            package lombok;

            public @interface %s {
                boolean lazy() default false;
            }
            """.formatted(annotation)
        );
    }
}
