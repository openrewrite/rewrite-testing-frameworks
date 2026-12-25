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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class MockitoJUnitRunnerToExtensionTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(),
                                "junit-4",
                                "junit-jupiter-api-5",
                                "mockito-core-3.12",
                                "mockito-junit-jupiter-3.12"))
                .recipe(new MockitoJUnitRunnerToExtension());
    }

    @DocumentExample
    @Test
    void strictMockitoRunnerToExtension() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.runner.RunWith;
                                import org.mockito.junit.MockitoJUnitRunner;

                                @RunWith(MockitoJUnitRunner.Strict.class)
                                public class ExternalAPIServiceTest {
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                @ExtendWith(MockitoExtension.class)
                                public class ExternalAPIServiceTest {
                                }
                                """
                )
        );
    }

    @Test
    void strictStubsMockitoRunnerToExtension() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.runner.RunWith;
                                import org.mockito.junit.MockitoJUnitRunner;

                                @RunWith(MockitoJUnitRunner.StrictStubs.class)
                                public class ExternalAPIServiceTest {
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                @ExtendWith(MockitoExtension.class)
                                public class ExternalAPIServiceTest {
                                }
                                """
                )
        );
    }

    @CsvSource({
            "MockitoJUnitRunner.Silent.class,Strictness.LENIENT",
            "MockitoJUnitRunner.class,Strictness.WARN"
    })
    @ParameterizedTest
    void mockitoRunnerToExtension(String runnerName, String strictness) {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.runner.RunWith;
                                import org.mockito.junit.MockitoJUnitRunner;

                                @RunWith(%s)
                                public class ExternalAPIServiceTest {
                                }
                                """.formatted(runnerName),
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.junit.jupiter.MockitoExtension;
                                import org.mockito.junit.jupiter.MockitoSettings;
                                import org.mockito.quality.Strictness;

                                @MockitoSettings(strictness = %s)
                                @ExtendWith(MockitoExtension.class)
                                public class ExternalAPIServiceTest {
                                }
                                """.formatted(strictness)
                )
        );
    }

    @Test
    void noMockitoRunner() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.runner.RunWith;
                                import org.junit.runners.Parameterized;

                                @RunWith(Parameterized.class)
                                public class ExternalAPIServiceTest {
                                }
                                """
                )
        );
    }

    @Test
    void mockitoRunnerWithExtension() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.junit.runner.RunWith;
                                import org.mockito.junit.jupiter.MockitoExtension;
                                import org.mockito.junit.MockitoJUnitRunner;

                                @ExtendWith(MockitoExtension.class)
                                @RunWith(MockitoJUnitRunner.Strict.class)
                                public class ExternalAPIServiceTest {
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                @ExtendWith(MockitoExtension.class)
                                public class ExternalAPIServiceTest {
                                }
                                """
                )
        );
    }

    @Test
    void mockitoRunnerWithHigherExtensionStrictness() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.junit.runner.RunWith;
                                import org.mockito.junit.jupiter.MockitoExtension;
                                import org.mockito.junit.jupiter.MockitoSettings;
                                import org.mockito.junit.MockitoJUnitRunner;
                                import org.mockito.quality.Strictness;

                                @MockitoSettings(strictness = Strictness.STRICT_STUBS)
                                @ExtendWith(MockitoExtension.class)
                                @RunWith(MockitoJUnitRunner.class)
                                public class ExternalAPIServiceTest {
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.junit.jupiter.MockitoExtension;
                                import org.mockito.junit.jupiter.MockitoSettings;
                                import org.mockito.quality.Strictness;

                                @ExtendWith(MockitoExtension.class)
                                @MockitoSettings(strictness = Strictness.WARN)
                                public class ExternalAPIServiceTest {
                                }
                                """
                )
        );
    }

    @Test
    void mockitoRunnerWithLowerExtensionStrictness() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.junit.runner.RunWith;
                                import org.mockito.junit.jupiter.MockitoExtension;
                                import org.mockito.junit.jupiter.MockitoSettings;
                                import org.mockito.junit.MockitoJUnitRunner;
                                import org.mockito.quality.Strictness;

                                @MockitoSettings(strictness = Strictness.LENIENT)
                                @ExtendWith(MockitoExtension.class)
                                @RunWith(MockitoJUnitRunner.class)
                                public class ExternalAPIServiceTest {
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.junit.jupiter.MockitoExtension;
                                import org.mockito.junit.jupiter.MockitoSettings;
                                import org.mockito.quality.Strictness;

                                @MockitoSettings(strictness = Strictness.LENIENT)
                                @ExtendWith(MockitoExtension.class)
                                public class ExternalAPIServiceTest {
                                }
                                """
                )
        );
    }
}
