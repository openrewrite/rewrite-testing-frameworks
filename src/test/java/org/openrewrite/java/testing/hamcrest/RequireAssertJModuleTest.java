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
package org.openrewrite.java.testing.hamcrest;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.test.SourceSpecs.text;

class RequireAssertJModuleTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "hamcrest-3", "assertj-core-3"))
                .recipeFromResources("org.openrewrite.java.testing.hamcrest.MigrateHamcrestToAssertJ");
    }

    private static final String HAMCREST_TEST = """
            package org.example.tests;

            import static org.hamcrest.MatcherAssert.assertThat;
            import static org.hamcrest.Matchers.equalTo;

            class ATest {
                void test() {
                    assertThat("Hello world!", equalTo("Hello world!"));
                }
            }
            """;

    private static final String ASSERTJ_TEST = """
            package org.example.tests;

            import static org.assertj.core.api.Assertions.assertThat;

            class ATest {
                void test() {
                    assertThat("Hello world!").isEqualTo("Hello world!");
                }
            }
            """;

    @DocumentExample
    @Test
    void assertjTakesThePlaceOfHamcrestThatNothingUses() {
        rewriteRun(
                // the module requires AssertJ in the cycle after its sources are migrated
                spec -> spec.expectedCyclesThatMakeChanges(2),
                java(HAMCREST_TEST, ASSERTJ_TEST, spec -> spec.path("src/test/java/org/example/tests/ATest.java")),
                text(
                        """
                                open module org.example.tests {
                                  requires junit;
                                  requires transitive org.hamcrest;
                                }
                                """,
                        """
                                open module org.example.tests {
                                  requires junit;
                                  requires transitive org.assertj.core;
                                }
                                """,
                        spec -> spec.path("src/test/java/module-info.java")
                )
        );
    }

    @Test
    void assertjIsRequiredBesideHamcrestThatIsStillUsed() {
        rewriteRun(
                // the module requires AssertJ in the cycle after its sources are migrated
                spec -> spec.expectedCyclesThatMakeChanges(2),
                java(HAMCREST_TEST, ASSERTJ_TEST, spec -> spec.path("src/test/java/org/example/tests/ATest.java")),
                java(
                        """
                                package org.example.tests;

                                import org.hamcrest.BaseMatcher;
                                import org.hamcrest.Description;

                                class Anything extends BaseMatcher<Object> {
                                    @Override
                                    public boolean matches(Object actual) {
                                        return true;
                                    }

                                    @Override
                                    public void describeTo(Description description) {
                                    }
                                }
                                """,
                        spec -> spec.path("src/test/java/org/example/tests/Anything.java")
                ),
                text(
                        """
                                open module org.example.tests {
                                    requires org.hamcrest;
                                }
                                """,
                        """
                                open module org.example.tests {
                                    requires org.hamcrest;
                                    requires org.assertj.core;
                                }
                                """,
                        spec -> spec.path("src/test/java/module-info.java")
                )
        );
    }

    @Test
    void moduleOfOtherSourcesIsLeftAlone() {
        rewriteRun(
                java(HAMCREST_TEST, ASSERTJ_TEST, spec -> spec.path("src/test/java/org/example/tests/ATest.java")),
                text(
                        """
                                module org.example {
                                    requires org.hamcrest;
                                }
                                """,
                        spec -> spec.path("src/main/java/module-info.java")
                )
        );
    }

    @Test
    void moduleThatRequiresAssertJIsLeftAlone() {
        rewriteRun(
                java(HAMCREST_TEST, ASSERTJ_TEST, spec -> spec.path("src/test/java/org/example/tests/ATest.java")),
                text(
                        """
                                open module org.example.tests {
                                    requires org.hamcrest;
                                    requires org.assertj.core;
                                }
                                """,
                        spec -> spec.path("src/test/java/module-info.java")
                )
        );
    }
}
