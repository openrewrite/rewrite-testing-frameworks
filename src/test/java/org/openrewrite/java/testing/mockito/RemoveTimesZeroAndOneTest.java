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
package org.openrewrite.java.testing.mockito;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.Issue;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class RemoveTimesZeroAndOneTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "mockito-core-5"))
          .recipe(new RemoveTimesZeroAndOne());
    }


    @DocumentExample
    @Test
    void replaceTimesZero() {
        rewriteRun(
          //language=Java
          java(
            """
              import static org.mockito.Mockito.times;
              import static org.mockito.Mockito.verify;

              class MyTest {
                  void test(Object myObject) {
                      myObject.wait();
                      verify(myObject, times(0)).wait();
                  }
              }
              """,
            """
              import static org.mockito.Mockito.never;
              import static org.mockito.Mockito.verify;

              class MyTest {
                  void test(Object myObject) {
                      myObject.wait();
                      verify(myObject, never()).wait();
                  }
              }
              """
          )
        );
    }

    @Test
    void removeTimesOne() {
        rewriteRun(
          //language=Java
          java(
            """
              import static org.mockito.Mockito.times;
              import static org.mockito.Mockito.verify;

              class MyTest {
                  void test(Object myObject) {
                      myObject.wait();
                      verify(myObject, times(1)).wait();
                  }
              }
              """,
            """
              import static org.mockito.Mockito.verify;

              class MyTest {
                  void test(Object myObject) {
                      myObject.wait();
                      verify(myObject).wait();
                  }
              }
              """
          )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/968")
    @Test
    void retainVerificationModeIdentifier() {
        rewriteRun(
          //language=Java
          java(
            """
              import static org.mockito.Mockito.times;
              import static org.mockito.Mockito.verify;
              import org.mockito.verification.VerificationMode;

              class MyTest {
                  void test(Object myObject, VerificationMode verificationMode) {
                      myObject.wait();
                      verify(myObject, verificationMode).wait();
                  }
              }
              """
          )
        );
    }

    @Test
    void retainTimesTwo() {
        rewriteRun(
          //language=Java
          java(
            """
              import static org.mockito.Mockito.times;
              import static org.mockito.Mockito.verify;

              class MyTest {
                  void test(Object myObject) {
                      myObject.wait();
                      verify(myObject, times(2)).wait();
                  }
              }
              """
          )
        );
    }

    @Test
    void qualifyNeverWhereInheritedMethodHidesTheImport() {
        //language=java
        rewriteRun(
          java(
            """
              import org.mockito.Mockito;
              import org.mockito.verification.VerificationMode;

              class Base {
                  static VerificationMode never() {
                      return Mockito.atLeastOnce();
                  }
              }
              """
          ),
          java(
            """
              import static org.mockito.Mockito.times;
              import static org.mockito.Mockito.verify;

              class Test extends Base {
                  void test(Runnable runnable) {
                      verify(runnable, times(0)).run();
                  }
              }
              """,
            """
              import org.mockito.Mockito;

              import static org.mockito.Mockito.verify;

              class Test extends Base {
                  void test(Runnable runnable) {
                      verify(runnable, Mockito.never()).run();
                  }
              }
              """
          )
        );
    }
}
