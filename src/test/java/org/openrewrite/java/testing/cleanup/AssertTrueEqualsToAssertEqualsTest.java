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
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.Issue;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class AssertTrueEqualsToAssertEqualsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "junit-jupiter-api-5"))
                .recipe(new AssertTrueEqualsToAssertEquals());
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/206")
    @SuppressWarnings({"ConstantConditions", "SimplifiableAssertion"})
    @Test
    void assertTrueToAssertEquals() {
        //language=java
        rewriteRun(
                java(
                        """
                                import static org.junit.jupiter.api.Assertions.assertTrue;

                                public class Test {
                                    void test() {
                                        String a = "a";
                                        String b = "b";
                                        assertTrue(a.equals(b));
                                        assertTrue(a.equals(b), "message");
                                    }
                                }
                                """,
                        """
                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                public class Test {
                                    void test() {
                                        String a = "a";
                                        String b = "b";
                                        assertEquals(a, b);
                                        assertEquals(a, b, "message");
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/206")
    @SuppressWarnings({"ConstantConditions", "SimplifiableAssertion"})
    @Test
    void preserveStyleOfStaticImportOrNot() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Assertions;

                                public class Test {
                                    void test() {
                                        String a = "a";
                                        String b = "b";
                                        Assertions.assertTrue(a.equals(b));
                                        Assertions.assertTrue(a.equals(b), "message");
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Assertions;

                                public class Test {
                                    void test() {
                                        String a = "a";
                                        String b = "b";
                                        Assertions.assertEquals(a, b);
                                        Assertions.assertEquals(a, b, "message");
                                    }
                                }
                                """
                )
        );
    }

    @Nested
    class NoChange {

        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/238")
        @SuppressWarnings("SimplifiableAssertion")
        @Test
        void retainArraysEquals() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import java.util.Arrays;
                                    import org.junit.jupiter.api.Assertions;

                                    public class Test {
                                        void test() {
                                            int[] a = {1, 2, 3};
                                            int[] b = {1, 2, 3};
                                            Assertions.assertTrue(Arrays.equals(a, b));
                                        }
                                    }
                                    """
                    )
            );
        }

        @SuppressWarnings("ConstantConditions")
        @Test
        void retainEqualsAndedWithSomethingElse() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import java.util.Arrays;
                                    import org.junit.jupiter.api.Assertions;

                                    public class Test {
                                        void test() {
                                            String a = "a";
                                            String b = "b";
                                            Assertions.assertTrue(a.equals(b) && a.length() > 0);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/1071")
        @SuppressWarnings({"ConstantConditions", "SimplifiableAssertion"})
        @Test
        void retainEqualsNull() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.jupiter.api.Assertions;

                                    import static org.junit.jupiter.api.Assertions.assertTrue;

                                    public class Test {
                                        void test() {
                                            String a = "a";
                                            assertTrue(a.equals(null));
                                            assertTrue(a.equals(null), "message");
                                            Assertions.assertTrue(a.equals((Object) null));
                                        }
                                    }
                                    """
                    )
            );
        }
    }
}
