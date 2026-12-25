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
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.config.Environment;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.java.Assertions.*;
import static org.openrewrite.maven.Assertions.pomXml;

class JUnit5BestPracticesTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "junit-4"))
                .recipe(Environment.builder()
                        .scanRuntimeClasspath("org.openrewrite.java.testing")
                        .build()
                        .activateRecipes("org.openrewrite.java.testing.junit5.JUnit5BestPractices"));
    }

    @DocumentExample
    @Test
    void changeBeforeToBeforeEach() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Before;

                                public class Example {
                                    @Before
                                    public void initialize() {
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.BeforeEach;

                                class Example {
                                    @BeforeEach
                                    void initialize() {
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void changeAfterToAfterEach() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.After;

                                public class Example {
                                    @After
                                    public void initialize() {
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.AfterEach;

                                class Example {
                                    @AfterEach
                                    void initialize() {
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void changeBeforeClassToBeforeAll() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.BeforeClass;

                                public class Example {
                                    @BeforeClass
                                    public static void initialize() {
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.BeforeAll;

                                class Example {
                                    @BeforeAll
                                    static void initialize() {
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void changeAfterClassToAfterAll() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.AfterClass;

                                public class Example {
                                    @AfterClass
                                    public static void initialize() {
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.AfterAll;

                                class Example {
                                    @AfterAll
                                    static void initialize() {
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void changeIgnoreToDisabled() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Ignore;
                                import org.junit.Test;

                                public class Example {
                                    @Ignore
                                    @Test
                                    public void something() {
                                    }

                                    @Ignore("not ready yet")
                                    @Test
                                    public void somethingElse() {
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Disabled;
                                import org.junit.jupiter.api.Test;

                                class Example {
                                    @Disabled
                                    @Test
                                    void something() {
                                    }

                                    @Disabled("not ready yet")
                                    @Test
                                    void somethingElse() {
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void changeThrowingRunnableToExecutable() {
        //language=java
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "junit-4", "junit-jupiter-api")),
                java(
                        """
                                import java.io.IOException;
                                import org.junit.function.ThrowingRunnable;
                                import org.junit.jupiter.api.Test;

                                public class Example {
                                    @Test
                                    public void testExpectedIOException() {
                                        ThrowingRunnable runnable = () -> throwsIOException("Simply throw an IOException");
                                    }

                                    void throwsIOException(String message) throws IOException {
                                        throw new IOException(message);
                                    }
                                }
                                """,
                        """
                                import java.io.IOException;
                                import org.junit.jupiter.api.Test;
                                import org.junit.jupiter.api.function.Executable;

                                class Example {
                                    @Test
                                    void expectedIOException() {
                                        Executable runnable = () -> throwsIOException("Simply throw an IOException");
                                    }

                                    void throwsIOException(String message) throws IOException {
                                        throw new IOException(message);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void keepsMigrationSupportAddedForExternalResourceRule() {
        rewriteRun(
                mavenProject("example",
                        srcTestJava(
                                //language=java
                                java(
                                        """
                                                import org.junit.Rule;
                                                import org.junit.Test;
                                                import org.junit.rules.ExternalResource;

                                                public class MyTest {
                                                    @Rule
                                                    public ExternalResource resource = new ExternalResource() {
                                                    };

                                                    @Test
                                                    public void someTest() {
                                                    }
                                                }
                                                """,
                                        spec -> spec.after(actual -> assertThat(actual)
                                                .contains("@ExtendWith(ExternalResourceSupport.class)")
                                                .actual())
                                )
                        ),
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>com.example</groupId>
                                            <artifactId>example</artifactId>
                                            <version>1.0.0</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>junit</groupId>
                                                    <artifactId>junit</artifactId>
                                                    <version>4.13.2</version>
                                                    <scope>test</scope>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(actual -> assertThat(actual)
                                        .contains("<artifactId>junit-jupiter-migrationsupport</artifactId>")
                                        .actual())
                        )
                )
        );
    }
}
