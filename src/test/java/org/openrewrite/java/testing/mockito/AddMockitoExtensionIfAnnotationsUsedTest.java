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

package org.openrewrite.java.testing.mockito;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.kotlin.KotlinParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.kotlin.Assertions.kotlin;

class AddMockitoExtensionIfAnnotationsUsedTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new AddMockitoExtensionIfAnnotationsUsed())
                .parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(),
                                "junit-4",
                                "junit-jupiter-api",
                                "mockito-junit-jupiter",
                                "mockito-core-3")
                        .dependsOn("public class Service {}"))
                .parser(KotlinParser.builder()
                        .classpathFromResources(new InMemoryExecutionContext(), "junit-jupiter-api", "mockito-junit-jupiter", "mockito-core-3")
                        .dependsOn("class Service"));
    }

    @DocumentExample
    @Test
    void addForMockWithJUnit5() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;
                                import org.mockito.Mock;

                                class Test {
                                    @Mock
                                    Service service;
                                    @Test
                                    void test() {}
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                @ExtendWith(MockitoExtension.class)
                                class Test {
                                    @Mock
                                    Service service;
                                    @Test
                                    void test() {}
                                }
                                """
                )
        );
    }

    @Test
    void addForCaptorWithJUnit5() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;
                                import org.mockito.Captor;

                                class Test {
                                    @Captor
                                    Service service;
                                    @Test
                                    void test() {}
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Captor;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                @ExtendWith(MockitoExtension.class)
                                class Test {
                                    @Captor
                                    Service service;
                                    @Test
                                    void test() {}
                                }
                                """
                )
        );
    }

    @Test
    void addForMockWithJUnit4() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.Test;
                                import org.mockito.Mock;

                                public class MyTest {
                                    @Mock
                                    Service service;
                                    @Test
                                    public void test() {}
                                }
                                """,
                        """
                                import org.junit.Test;
                                import org.junit.runner.RunWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.MockitoJUnitRunner;

                                @RunWith(MockitoJUnitRunner.class)
                                public class MyTest {
                                    @Mock
                                    Service service;
                                    @Test
                                    public void test() {}
                                }
                                """
                )
        );
    }

    @Test
    void addWithExistingAnnotationsWithJUnit5() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Disabled;
                                import org.mockito.Captor;
                                import org.mockito.Mock;

                                @Disabled
                                class Test {
                                    @Mock
                                    Service service;
                                    @Test
                                    void test() {}
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Disabled;
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Captor;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                @Disabled
                                @ExtendWith(MockitoExtension.class)
                                class Test {
                                    @Mock
                                    Service service;
                                    @Test
                                    void test() {}
                                }
                                """
                )
        );
    }

    @Test
    void doNotAddToInterfaceOrClassWithoutOwnMockitoAnnotations() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;
                                import org.mockito.Mock;

                                interface MyService {}

                                class HelperWithoutMocks {
                                    @Test
                                    void test() {}
                                }

                                class MyTest {
                                    @Mock
                                    MyService service;
                                    @Test
                                    void test() {}
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                interface MyService {}

                                class HelperWithoutMocks {
                                    @Test
                                    void test() {}
                                }

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    MyService service;
                                    @Test
                                    void test() {}
                                }
                                """
                )
        );
    }

    @Test
    void addToEnclosingClassForNestedMock() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Nested;
                                import org.junit.jupiter.api.Test;
                                import org.mockito.Mock;

                                class OuterTest {
                                    @Nested
                                    class InnerTest {
                                        @Mock
                                        Service service;

                                        @Test
                                        void test() {}
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Nested;
                                import org.junit.jupiter.api.Test;
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                @ExtendWith(MockitoExtension.class)
                                class OuterTest {
                                    @Nested
                                    class InnerTest {
                                        @Mock
                                        Service service;

                                        @Test
                                        void test() {}
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void addForMockKotlinWithJUnit5() {
        rewriteRun(
                //language=kotlin
                kotlin(
                        """
                                import org.junit.jupiter.api.Test
                                import org.mockito.Mock

                                class Test {
                                    @Mock
                                    lateinit var service: Service

                                    @Test
                                    fun test() {}
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test
                                import org.junit.jupiter.api.extension.ExtendWith
                                import org.mockito.Mock
                                import org.mockito.junit.jupiter.MockitoExtension

                                @ExtendWith(MockitoExtension::class)
                                class Test {
                                    @Mock
                                    lateinit var service: Service

                                    @Test
                                    fun test() {}
                                }
                                """
                )
        );
    }

    @Nested
    class NoChange {

        @Test
        void doNotAddIfPresentWithJUnit5() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.junit.jupiter.api.extension.ExtendWith;
                                    import org.mockito.Captor;
                                    import org.mockito.Mock;
                                    import org.mockito.junit.jupiter.MockitoExtension;

                                    @ExtendWith(MockitoExtension.class)
                                    class Test {
                                        @Captor
                                        Service service;
                                        @Mock
                                        Service service;
                                    }
                                    """
                    )
            );
        }

        @Test
        void doNotAddIfPresentWithJUnit4() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.junit.Test;
                                    import org.junit.runner.RunWith;
                                    import org.mockito.Mock;
                                    import org.mockito.junit.MockitoJUnitRunner;

                                    @RunWith(MockitoJUnitRunner.class)
                                    public class MyTest {
                                        @Mock
                                        Service service;
                                        @Test
                                        public void test() {}
                                    }
                                    """
                    )
            );
        }

        @Test
        void doNotAddIfOtherRunnerPresentWithJUnit4() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.junit.Test;
                                    import org.junit.runner.RunWith;
                                    import org.junit.runners.JUnit4;
                                    import org.mockito.Mock;

                                    @RunWith(JUnit4.class)
                                    public class MyTest {
                                        @Mock
                                        Service service;
                                        @Test
                                        public void test() {}
                                    }
                                    """
                    )
            );
        }

        @Test
        void doNotAddWhenSpringExtensionPresent() {
            rewriteRun(
                    spec -> spec.parser(JavaParser.fromJavaVersion()
                            .classpathFromResources(new InMemoryExecutionContext(),
                                    "junit-jupiter-api",
                                    "mockito-junit-jupiter",
                                    "mockito-core-3",
                                    "spring-test-6.1")
                            .dependsOn("public class Service {}")),
                    //language=java
                    java(
                            """
                                    import org.junit.jupiter.api.Test;
                                    import org.junit.jupiter.api.extension.ExtendWith;
                                    import org.mockito.Mock;
                                    import org.springframework.test.context.junit.jupiter.SpringExtension;

                                    @ExtendWith(SpringExtension.class)
                                    class MyTest {
                                        @Mock
                                        Service service;
                                        @Test
                                        void test() {}
                                    }
                                    """
                    )
            );
        }

        @Test
        void doNotAddToAbstractClass() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.junit.jupiter.api.Test;
                                    import org.mockito.Mock;

                                    abstract class BaseTest {
                                        @Mock
                                        Service service;
                                        @Test
                                        void test() {}
                                    }
                                    """
                    )
            );
        }

        @Test
        void doNotAddIfPresentInKotlinWithJUnit5() {
            rewriteRun(
                    spec -> spec.parser(KotlinParser.builder()
                            .classpathFromResources(new InMemoryExecutionContext(), "junit-jupiter-api", "mockito-junit-jupiter", "mockito-core-3")),
                    //language=kotlin
                    kotlin(
                            """
                                    import org.junit.jupiter.api.Test
                                    import org.junit.jupiter.api.extension.ExtendWith
                                    import org.mockito.Mock
                                    import org.mockito.junit.jupiter.MockitoExtension

                                    @ExtendWith(MockitoExtension::class)
                                    internal class MyTest {
                                        @Mock
                                        lateinit var service: String

                                        @Test
                                        fun test() {}
                                    }
                                    """
                    )
            );
        }
    }
}
