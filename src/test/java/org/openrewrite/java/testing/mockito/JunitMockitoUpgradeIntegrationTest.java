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
import org.openrewrite.config.Environment;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

/// Validates the recipes related to upgrading from Mockito 1 to Mockito 3
@SuppressWarnings({"NotNullFieldNotInitialized", "NewClassNamingConvention"})
class JunitMockitoUpgradeIntegrationTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(),
                                "mockito-all-1.10",
                                "junit-4",
                                "hamcrest-3",
                                "junit-jupiter-api-5"))
                .recipe(Environment.builder()
                        .scanRuntimeClasspath("org.openrewrite.java.testing.junit5")
                        .build()
                        .activateRecipes("org.openrewrite.java.testing.junit5.JUnit4to5Migration"));
    }

    /// Replace org.mockito.MockitoAnnotations.Mock with org.mockito.Mock
    @DocumentExample
    @Test
    void replaceMockAnnotation() {
        //language=java
        rewriteRun(
                spec -> spec
                        .parser(JavaParser.fromJavaVersion()
                                .classpathFromResources(new InMemoryExecutionContext(),
                                        "mockito-core-3",
                                        "junit-4",
                                        "hamcrest-3",
                                        "junit-jupiter-api-5")),
                java(
                        """
                                package org.openrewrite.java.testing.junit5;

                                import org.junit.Before;
                                import org.junit.Test;
                                import org.mockito.Mock;
                                import org.mockito.MockitoAnnotations;

                                import java.util.List;

                                import static org.mockito.Mockito.verify;

                                public class MockitoTests {
                                    @Mock
                                    List<String> mockedList;

                                    @Before
                                    public void initMocks() {
                                        MockitoAnnotations.initMocks(this);
                                    }

                                    @Test
                                    public void usingAnnotationBasedMock() {

                                        mockedList.add("one");
                                        mockedList.clear();

                                        verify(mockedList).add("one");
                                        verify(mockedList).clear();
                                    }
                                }
                                """,
                        """
                                package org.openrewrite.java.testing.junit5;

                                import org.junit.jupiter.api.AfterEach;
                                import org.junit.jupiter.api.BeforeEach;
                                import org.junit.jupiter.api.Test;
                                import org.mockito.Mock;
                                import org.mockito.MockitoAnnotations;

                                import java.util.List;

                                import static org.mockito.Mockito.verify;

                                public class MockitoTests {
                                    private AutoCloseable mocks;
                                    @Mock
                                    List<String> mockedList;

                                    @BeforeEach
                                    public void initMocks() {
                                        mocks = MockitoAnnotations.openMocks(this);
                                    }

                                    @Test
                                    public void usingAnnotationBasedMock() {

                                        mockedList.add("one");
                                        mockedList.clear();

                                        verify(mockedList).add("one");
                                        verify(mockedList).clear();
                                    }

                                    @AfterEach
                                    void tearDown() throws Exception {
                                        mocks.close();
                                    }
                                }
                                """
                )
        );
    }

    /// Mockito 1 used Matchers.anyVararg() to match the arguments to a variadic function.
    /// Mockito 2+ uses Matchers.any() to match anything including the arguments to a variadic function.
    @Test
    void replacesAnyVararg() {
        //language=java
        rewriteRun(
                java(
                        """
                                package mockito.example;

                                import static org.mockito.Matchers.anyVararg;
                                import static org.mockito.Mockito.mock;
                                import static org.mockito.Mockito.when;

                                public class MockitoVarargMatcherTest {
                                    public static class Foo {
                                        public boolean acceptsVarargs(String ... strings) { return true; }
                                    }
                                    public void usesVarargMatcher() {
                                        Foo mockFoo = mock(Foo.class);
                                        when(mockFoo.acceptsVarargs(anyVararg())).thenReturn(true);
                                    }
                                }
                                """,
                        """
                                package mockito.example;

                                import static org.mockito.ArgumentMatchers.any;
                                import static org.mockito.Mockito.mock;
                                import static org.mockito.Mockito.when;

                                public class MockitoVarargMatcherTest {
                                    public static class Foo {
                                        public boolean acceptsVarargs(String ... strings) { return true; }
                                    }
                                    public void usesVarargMatcher() {
                                        Foo mockFoo = mock(Foo.class);
                                        when(mockFoo.acceptsVarargs(any())).thenReturn(true);
                                    }
                                }
                                """
                )
        );
    }

    /// Mockito 1 has InvocationOnMock.getArgumentAt(int, Class)
    /// Mockito 3 has InvocationOnMock.getArgument(int, Class)
    /// swap 'em
    @Test
    void replacesGetArgumentAt() {
        //language=java
        rewriteRun(
                java(
                        """
                                package mockito.example;

                                import org.junit.jupiter.api.Test;

                                import static org.mockito.Matchers.any;
                                import static org.mockito.Mockito.mock;
                                import static org.mockito.Mockito.when;

                                public class MockitoDoAnswer {
                                    @Test
                                    public void aTest() {
                                        String foo = mock(String.class);
                                        when(foo.concat(any())).then(invocation -> invocation.getArgumentAt(0, String.class));
                                    }
                                }
                                """,
                        """
                                package mockito.example;

                                import org.junit.jupiter.api.Test;

                                import static org.mockito.ArgumentMatchers.any;
                                import static org.mockito.Mockito.mock;
                                import static org.mockito.Mockito.when;

                                public class MockitoDoAnswer {
                                    @Test
                                    public void aTest() {
                                        String foo = mock(String.class);
                                        when(foo.concat(any())).then(invocation -> invocation.getArgument(0, String.class));
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void removesRunWithJunit4() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.runner.RunWith;
                                import org.junit.runners.JUnit4;

                                @RunWith(JUnit4.class)
                                public class Foo {
                                }
                                """,
                        """
                                public class Foo {
                                }
                                """
                )
        );
    }

    @Test
    void replacesMockitoJUnitRunner() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.runner.RunWith;
                                import org.mockito.runners.MockitoJUnitRunner;

                                @RunWith(MockitoJUnitRunner.class)
                                public class ExampleTest {}
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.junit.jupiter.MockitoExtension;
                                import org.mockito.junit.jupiter.MockitoSettings;
                                import org.mockito.quality.Strictness;

                                @MockitoSettings(strictness = Strictness.WARN)
                                @ExtendWith(MockitoExtension.class)
                                public class ExampleTest {}
                                """
                )
        );
    }
}
