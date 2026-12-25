/*
 * Copyright 2026 the original author or authors.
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
package org.openrewrite.java.testing.awaitility;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.mavenProject;
import static org.openrewrite.java.Assertions.srcTestJava;
import static org.openrewrite.maven.Assertions.pomXml;

class AwaitilityBestPracticesTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(),
                        "awaitility-4",
                        "hamcrest-3",
                        "assertj-core-3"))
                .recipeFromResources("org.openrewrite.java.testing.awaitility.AwaitilityBestPractices");
    }

    @DocumentExample
    @Test
    void appliesDurationAndUntilThrownRecipes() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.util.concurrent.TimeUnit;

                                import static org.assertj.core.api.Assertions.assertThatThrownBy;
                                import static org.awaitility.Awaitility.await;

                                class A {
                                    void test() {
                                        await().atMost(5, TimeUnit.SECONDS).until(() -> true);
                                        await().untilAsserted(() -> assertThatThrownBy(() -> run()).isInstanceOf(IllegalStateException.class));
                                    }
                                    void run() {
                                    }
                                }
                                """,
                        """
                                import java.time.Duration;

                                import static org.awaitility.Awaitility.await;

                                class A {
                                    void test() {
                                        await().atMost(Duration.ofSeconds(5)).until(() -> true);
                                        await().untilThrown(() -> run(), IllegalStateException.class);
                                    }
                                    void run() {
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void upgradesAwaitilityForUntilThrown() {
        rewriteRun(
                mavenProject("project",
                        srcTestJava(
                                //language=java
                                java(
                                        """
                                                import static org.assertj.core.api.Assertions.assertThatThrownBy;
                                                import static org.awaitility.Awaitility.await;

                                                class A {
                                                    void test() {
                                                        await().untilAsserted(() -> assertThatThrownBy(() -> run()).isInstanceOf(IllegalStateException.class));
                                                    }
                                                    void run() {
                                                    }
                                                }
                                                """,
                                        """
                                                import static org.awaitility.Awaitility.await;

                                                class A {
                                                    void test() {
                                                        await().untilThrown(() -> run(), IllegalStateException.class);
                                                    }
                                                    void run() {
                                                    }
                                                }
                                                """
                                )
                        ),
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <groupId>com.example</groupId>
                                            <artifactId>project</artifactId>
                                            <version>1.0.0</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.awaitility</groupId>
                                                    <artifactId>awaitility</artifactId>
                                                    <version>4.3.0</version>
                                                    <scope>test</scope>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(actual -> assertThat(actual)
                                        .containsPattern("<version>4\\.(?:[4-9]|\\d{2,})\\.\\d+</version>")
                                        .actual())
                        )
                )
        );
    }
}
