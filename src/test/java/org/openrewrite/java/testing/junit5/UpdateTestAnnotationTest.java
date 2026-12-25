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
import org.openrewrite.java.marker.JavaSourceSet;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.kotlin.KotlinParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import java.util.List;
import java.util.Map;

import static org.openrewrite.Tree.randomId;
import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.kotlin.Assertions.kotlin;

class UpdateTestAnnotationTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "junit-4"))
                .parser(KotlinParser.builder()
                        .classpathFromResources(new InMemoryExecutionContext(), "junit-4"))
                .recipe(new UpdateTestAnnotation());
    }

    @DocumentExample
    @Test
    void expectedNoneToAssertDoesNotThrow() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Test;

                                public class MyTest {

                                    @Test(expected = Test.None.class)
                                    public void test_printLine() {
                                        int arr = new int[]{0}[0];
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

                                public class MyTest {

                                    @Test
                                    public void test_printLine() {
                                        assertDoesNotThrow(() -> {
                                            int arr = new int[]{0}[0];
                                        });
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void expectedExceptionLeftUnchangedOnKotlin() {
        rewriteRun(
                //language=kotlin
                kotlin(
                        """
                                import org.junit.Test

                                class MyTest {
                                    @Test(expected = IllegalArgumentException::class)
                                    fun test() {
                                        throw IllegalArgumentException()
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void assertThrowsSingleLine() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Test;

                                public class MyTest {

                                    @Test(expected = IllegalArgumentException.class)
                                    public void test() {
                                        throw new IllegalArgumentException("boom");
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                public class MyTest {

                                    @Test
                                    public void test() {
                                        assertThrows(IllegalArgumentException.class, () -> {
                                            throw new IllegalArgumentException("boom");
                                        });
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void assertThrowsSingleLineInlined() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Test;

                                class MyTest {

                                    @Test(expected = IllegalArgumentException.class)
                                    public void test() {
                                        foo();
                                    }
                                    private void foo() {
                                        throw new IllegalArgumentException("boom");
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {

                                    @Test
                                    public void test() {
                                        assertThrows(IllegalArgumentException.class, () ->
                                            foo());
                                    }
                                    private void foo() {
                                        throw new IllegalArgumentException("boom");
                                    }
                                }
                                """
                )
        );
    }

    @SuppressWarnings("ConstantConditions")
    @Test
    void assertThrowsSingleStatement() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Test;

                                public class MyTest {

                                    @Test(expected = IndexOutOfBoundsException.class)
                                    public void test() {
                                        int arr = new int[]{}[0];
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                public class MyTest {

                                    @Test
                                    public void test() {
                                        assertThrows(IndexOutOfBoundsException.class, () -> {
                                            int arr = new int[]{}[0];
                                        });
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void assertThrowsMultiLine() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Test;

                                public class MyTest {

                                    @Test(expected = IllegalArgumentException.class)
                                    public void test() {
                                        String foo = "foo";
                                        throw new IllegalArgumentException("boom");
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                public class MyTest {

                                    @Test
                                    public void test() {
                                        assertThrows(IllegalArgumentException.class, () -> {
                                            String foo = "foo";
                                            throw new IllegalArgumentException("boom");
                                        });
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void noTestAnnotationValues() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Test;

                                public class MyTest {

                                    @Test
                                    public void test() {
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                public class MyTest {

                                    @Test
                                    public void test() {
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void preservesComments() {
        //language=java
        rewriteRun(
                java(
                        """
                                package org.openrewrite;
                                public @interface Issue {
                                    String value();
                                }
                                """
                ),
                java(
                        """
                                import org.junit.Test;
                                import org.openrewrite.Issue;

                                public class MyTest {

                                    // some comments
                                    @Issue("some issue")
                                    @Test
                                    public void test() {
                                    }

                                    // some comments
                                    @Test
                                    public void test1() {
                                    }

                                    @Test
                                    // some comments
                                    public void test2() {
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;
                                import org.openrewrite.Issue;

                                public class MyTest {

                                    // some comments
                                    @Issue("some issue")
                                    @Test
                                    public void test() {
                                    }

                                    // some comments
                                    @Test
                                    public void test1() {
                                    }

                                    @Test
                                    // some comments
                                    public void test2() {
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/450")
    @Test
    void annotationWithTimeout() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Test;

                                public class MyTest {

                                    @Test(timeout = 500)
                                    public void test() {
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;
                                import org.junit.jupiter.api.Timeout;

                                import java.util.concurrent.TimeUnit;

                                public class MyTest {

                                    @Test
                                    @Timeout(value = 500, unit = TimeUnit.MILLISECONDS, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
                                    public void test() {
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void annotationWithImportedException() {
        //language=java
        rewriteRun(
                java(
                        """
                                package com.abc;
                                public class MyException extends Exception {
                                      public MyException(String message) {
                                          super(message);
                                      }
                                }
                                """
                ),
                java(
                        """
                                import com.abc.MyException;
                                import org.junit.Test;

                                public class MyTest {

                                    @Test(expected = MyException.class)
                                    public void test() {
                                        throw new MyException("my exception");
                                    }
                                }
                                """,
                        """
                                import com.abc.MyException;
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                public class MyTest {

                                    @Test
                                    public void test() {
                                        assertThrows(MyException.class, () -> {
                                            throw new MyException("my exception");
                                        });
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void annotationWithTimeoutAndException() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Test;

                                public class MyTest {

                                    @Test(expected = IllegalArgumentException.class, timeout = 500)
                                    public void test() {
                                        throw new IllegalArgumentException("boom");
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;
                                import org.junit.jupiter.api.Timeout;

                                import java.util.concurrent.TimeUnit;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                public class MyTest {

                                    @Test
                                    @Timeout(value = 500, unit = TimeUnit.MILLISECONDS, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
                                    public void test() {
                                        assertThrows(IllegalArgumentException.class, () -> {
                                            throw new IllegalArgumentException("boom");
                                        });
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void preservesVisibilityOnTestMethodThatIsAnOverride() {
        //language=java
        rewriteRun(
                java(
                        """
                                package com.test;

                                public interface Foo {
                                    void foo();
                                }
                                """
                ),
                java(
                        """
                                package com.test;

                                import org.junit.Test;

                                public class FooTest implements Foo {

                                    @Test
                                    public void foo() {
                                    }
                                }
                                """,
                        """
                                package com.test;

                                import org.junit.jupiter.api.Test;

                                public class FooTest implements Foo {

                                    @Test
                                    public void foo() {
                                    }
                                }
                                """
                )
        );
    }


    @Test
    void migrateDotClass() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Test;
                                public class MyTest {
                                    Object o = Test.class;
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                public class MyTest {
                                    Object o = Test.class;
                                }
                                """
                )
        );
    }

    @Test
    void usedInJavadoc() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Test;

                                /** @see org.junit.Test */
                                public class MyTest {
                                    @Test
                                    public void test() {
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                /** @see org.junit.jupiter.api.Test */
                                public class MyTest {
                                    @Test
                                    public void test() {
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void fullyQualified() {
        rewriteRun(
                //language=java
                java(
                        """
                                public class MyTest {
                                    @org.junit.Test
                                    public void feature1() {
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                public class MyTest {
                                    @Test
                                    public void feature1() {
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void mixedFullyQualifiedAndNot() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.Test;
                                public class MyTest {
                                    @org.junit.Test
                                    public void feature1() {
                                    }

                                    @Test
                                    public void feature2() {
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                public class MyTest {
                                    @Test
                                    public void feature1() {
                                    }

                                    @Test
                                    public void feature2() {
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/754")
    @Test
    void preserveThrowsClauseForOtherExceptions() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Test;
                                import java.io.IOException;

                                public class MyTest {

                                    @Test(expected = IllegalArgumentException.class)
                                    public void testWithMultipleThrows() throws IOException, Exception {
                                        foo();
                                        bar();
                                    }

                                    void foo() throws IOException {
                                        // might throw IOException
                                    }

                                    void bar() throws IllegalArgumentException {
                                        throw new IllegalArgumentException("boom");
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import java.io.IOException;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                public class MyTest {

                                    @Test
                                    public void testWithMultipleThrows() throws IOException, Exception {
                                        assertThrows(IllegalArgumentException.class, () -> {
                                            foo();
                                            bar();
                                        });
                                    }

                                    void foo() throws IOException {
                                        // might throw IOException
                                    }

                                    void bar() throws IllegalArgumentException {
                                        throw new IllegalArgumentException("boom");
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/563")
    @Test
    void removeThrowsCheckedException() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Test;
                                import java.io.IOException;

                                public class MyTest {

                                    @Test(expected = IOException.class)
                                    public void testWithThrows() throws IOException {
                                        foo();
                                        // Second call shows why we wrap the entire method body in the lambda
                                        foo();
                                    }

                                    void foo() throws IOException {
                                        throw new IOException();
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import java.io.IOException;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                public class MyTest {

                                    @Test
                                    public void testWithThrows() {
                                        assertThrows(IOException.class, () -> {
                                            foo();
                                            // Second call shows why we wrap the entire method body in the lambda
                                            foo();
                                        });
                                    }

                                    void foo() throws IOException {
                                        throw new IOException();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void timeoutWithoutThreadModeWhenJupiterPredatesIt() {
        // Jupiter before 5.9 has `@Timeout` but no `Timeout.ThreadMode`
        var jupiter57 = new JavaSourceSet(randomId(), "test", List.of(
                JavaType.ShallowClass.build("org.junit.jupiter.api.Timeout")), Map.of());
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Test;

                                public class MyTest {

                                    @Test(timeout = 500)
                                    public void test() {
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;
                                import org.junit.jupiter.api.Timeout;

                                import java.util.concurrent.TimeUnit;

                                public class MyTest {

                                    @Test
                                    @Timeout(value = 500, unit = TimeUnit.MILLISECONDS)
                                    public void test() {
                                    }
                                }
                                """,
                        spec -> spec.markers(jupiter57)
                )
        );
    }
}
