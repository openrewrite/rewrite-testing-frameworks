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
import org.openrewrite.Issue;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class RemoveTestPrefixTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(),
                        "junit-jupiter-api-5", "junit-jupiter-params-5"))
                .recipe(new RemoveTestPrefix());
    }

    @DocumentExample
    @Test
    void removeTestPrefixes() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Nested;
                                import org.junit.jupiter.api.Test;

                                class ATest {
                                    @Test
                                    void testMethod() {
                                    }

                                    @Test
                                    void test_snake_case() {
                                    }

                                    @Test
                                    void testRTFCharacters() {
                                    }

                                    @Nested
                                    class NestedTestClass {
                                        @Test
                                        void testAnotherTestMethod() {
                                        }
                                    }

                                    @Nested
                                    class AnotherNestedTestClass {
                                        @Test
                                        void testYetAnotherTestMethod() {
                                        }
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Nested;
                                import org.junit.jupiter.api.Test;

                                class ATest {
                                    @Test
                                    void method() {
                                    }

                                    @Test
                                    void snake_case() {
                                    }

                                    @Test
                                    void rtfCharacters() {
                                    }

                                    @Nested
                                    class NestedTestClass {
                                        @Test
                                        void anotherTestMethod() {
                                        }
                                    }

                                    @Nested
                                    class AnotherNestedTestClass {
                                        @Test
                                        void yetAnotherTestMethod() {
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/462")
    @Test
    void renameImpliedMethodSource() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Test;
                                import org.junit.jupiter.params.provider.Arguments;
                                import org.junit.jupiter.params.provider.MethodSource;
                                import java.util.stream.Stream;

                                class ATest {
                                    @Test
                                    @MethodSource
                                    void testMyDoSomethingLogic(Arguments args) {
                                    }

                                    static Stream<Arguments> testMyDoSomethingLogic() {
                                        return Stream.empty();
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;
                                import org.junit.jupiter.params.provider.Arguments;
                                import org.junit.jupiter.params.provider.MethodSource;
                                import java.util.stream.Stream;

                                class ATest {
                                    @Test
                                    @MethodSource
                                    void myDoSomethingLogic(Arguments args) {
                                    }

                                    static Stream<Arguments> myDoSomethingLogic() {
                                        return Stream.empty();
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/462")
    @Test
    void renameImpliedMethodSourceWithoutSourceMethod() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Test;
                                import org.junit.jupiter.params.provider.Arguments;
                                import org.junit.jupiter.params.provider.MethodSource;

                                class ATest {
                                    @Test
                                    @MethodSource
                                    void testMyDoSomethingLogic(Arguments args) {
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;
                                import org.junit.jupiter.params.provider.Arguments;
                                import org.junit.jupiter.params.provider.MethodSource;

                                class ATest {
                                    @Test
                                    @MethodSource
                                    void myDoSomethingLogic(Arguments args) {
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/258")
    @Test
    void removeOnQualifiedMethodDespiteConflict() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;
                                import java.util.List;

                                class FooTest {
                                    @Test
                                    void testOf() {
                                      List.of();
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;
                                import java.util.List;

                                class FooTest {
                                    @Test
                                    void of() {
                                      List.of();
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/258")
    @Test
    void removeTestPrefixWhenCalled() {
        rewriteRun(
                // language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                public class FooTest {
                                  @Test
                                  void bar() {
                                      testFoo();
                                  }

                                  @Test
                                  void testFoo() {}
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                public class FooTest {
                                  @Test
                                  void bar() {
                                      foo();
                                  }

                                  @Test
                                  void foo() {}
                                }
                                """
                )
        );
    }

    @Nested
    class NoChange {

        @Test
        void ignoreTooShortMethodName() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    class ATest {
                                        @Test
                                        void test() {
                                        }
                                    }
                                    """
                    )
            );
        }


        @Test
        void ignoreOverriddenMethod() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    abstract class AbstractTest {
                                        public abstract void testMethod();
                                    }

                                    class BTest extends AbstractTest {
                                        @Test
                                        @Override
                                        public void testMethod() {
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void ignoreInvalidName() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    class ATest {
                                        @Test
                                        void test1Method() {
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void ignoreKeyword() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    class ATest {
                                        @Test
                                        void testSwitch() {
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void ignoreNull() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    class ATest {
                                        @Test
                                        void testNull() {
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void ignoreUnderscoreOnly() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    class ATest {
                                        @Test
                                        void test_() {
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void ignoreNotAnnotatedMethods() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    class ATest {
                                        void testMethod() {
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void ignoreToString() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    class ATest {
                                        @Test
                                        void testToString() {
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void renamedMethodExists() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    class ATest {
                                        @Test
                                        void testMyDoSomethingLogic() {
                                        }

                                        void myDoSomethingLogic() {}
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/462")
        @Test
        void skipImpliedMethodSourceWhenSourceMethodConflicts() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.jupiter.api.Test;
                                    import org.junit.jupiter.params.provider.Arguments;
                                    import org.junit.jupiter.params.provider.MethodSource;
                                    import java.util.stream.Stream;

                                    class ATest {
                                        @Test
                                        @MethodSource
                                        void testMyDoSomethingLogic(Arguments args) {
                                        }

                                        static Stream<Arguments> testMyDoSomethingLogic() {
                                            return Stream.empty();
                                        }

                                        static Stream<Arguments> myDoSomethingLogic() {
                                            return Stream.empty();
                                        }
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/471")
        @Test
        void ignoreTestingAsPrefix() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    class ATest {
                                        @Test
                                        void testingEnvironment() {
                                        }

                                        @Test
                                        void tests() {
                                        }
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/258")
        @Test
        void ignoreWhenStaticImportConflicts() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.junit.jupiter.api.Test;
                                    import static java.util.List.of;

                                    class FooTest {
                                        @Test
                                        void testOf() {
                                          of();
                                        }
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/680")
        @Test
        void ignoreConflictingStaticImport() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import static java.lang.String.valueOf;

                                    import org.junit.jupiter.api.Test;

                                    class FooTest {
                                      @Test
                                      void testValueOf() {
                                      }

                                      @Test
                                      void foo() {
                                          // make sure the imported method is referenced
                                          valueOf(123);
                                      }
                                    }
                                    """
                    )
            );
        }

        @Test
        void ignoreMethodOverriddenInAnotherFile() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    class BaseTest {
                                        @Test
                                        void testFoo() {
                                        }
                                    }
                                    """
                    ),
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    class SubTest extends BaseTest {
                                        @Override
                                        @Test
                                        void testFoo() {
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void keepImpliedMethodSourceWhenTestRenameIsSkipped() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.junit.jupiter.params.ParameterizedTest;
                                    import org.junit.jupiter.params.provider.Arguments;
                                    import org.junit.jupiter.params.provider.MethodSource;
                                    import java.util.stream.Stream;
                                    import static java.util.List.of;

                                    class FooTest {
                                        @ParameterizedTest
                                        @MethodSource
                                        void testOf(Arguments args) {
                                        }

                                        static Stream<Arguments> testOf() {
                                            return Stream.of(Arguments.of(1));
                                        }
                                    }
                                    """
                    )
            );
        }
    }
}
