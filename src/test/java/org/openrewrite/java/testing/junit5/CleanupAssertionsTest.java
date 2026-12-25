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
import org.openrewrite.Issue;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

@SuppressWarnings({"SimplifiableAssertion", "ConstantConditions", "ObviousNullCheck", "EqualsWithItself"})
class CleanupAssertionsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "junit-jupiter-api-5"))
                .recipeFromResources("org.openrewrite.java.testing.junit5.CleanupAssertions");
    }

    @DocumentExample
    @Test
    void assertTrueComparisonNullToAssertNull() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Assertions;
                                import org.junit.jupiter.api.Test;

                                class ExampleTest {
                                    @Test
                                    void test() {
                                        Assertions.assertTrue("" == null);
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Assertions;
                                import org.junit.jupiter.api.Test;

                                class ExampleTest {
                                    @Test
                                    void test() {
                                        Assertions.assertNull("");
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void assertFalseNegatedEqualsToAssertEquals() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Assertions;
                                import org.junit.jupiter.api.Test;

                                class ExampleTest {
                                    @Test
                                    void test() {
                                        Assertions.assertFalse(!"".equals(""));
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Assertions;
                                import org.junit.jupiter.api.Test;

                                class ExampleTest {
                                    @Test
                                    void test() {
                                        Assertions.assertEquals("", "");
                                    }
                                }
                                """
                ));
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/1071")
    @Test
    void assertFalseNegatedEqualsNullToAssertTrue() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Assertions;
                                import org.junit.jupiter.api.Test;

                                class ExampleTest {
                                    @Test
                                    void test() {
                                        Assertions.assertFalse(!"".equals(null));
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Assertions;
                                import org.junit.jupiter.api.Test;

                                class ExampleTest {
                                    @Test
                                    void test() {
                                        Assertions.assertTrue("".equals(null));
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/1071")
    @Test
    void assertNotEqualsNullRetained() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Assertions;
                                import org.junit.jupiter.api.Test;

                                class A {
                                    class B {}

                                    @Test
                                    public void FlippedParams(){
                                        B myVariable = new B();

                                        Assertions.assertNotEquals(myVariable, null);
                                    }
                                }
                                """
                )
        );
    }
}
