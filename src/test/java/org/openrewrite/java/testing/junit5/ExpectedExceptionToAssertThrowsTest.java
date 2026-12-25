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

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.Issue;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

@SuppressWarnings({"deprecation", "JUnitMalformedDeclaration", "JUnit3StyleTestMethodInJUnit4Class", "Convert2MethodRef"})
class ExpectedExceptionToAssertThrowsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion()
                        .logCompilationWarningsAndErrors(true)
                        .classpathFromResources(new InMemoryExecutionContext(), "junit-4", "hamcrest-3"))
                .recipe(new ExpectedExceptionToAssertThrows());
    }

    @DocumentExample
    @Test
    void expectedExceptionRule() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Rule;
                                import org.junit.Test;
                                import org.junit.rules.ExpectedException;

                                class MyTest {

                                    @Rule
                                    ExpectedException thrown = ExpectedException.none();

                                    @Test
                                    public void testEmptyPath() {
                                        this.thrown.expect(IllegalArgumentException.class);
                                        this.thrown.expectMessage("Invalid location: gs://");
                                        foo();
                                    }
                                    void foo() {
                                    }
                                }
                                """,
                        """
                                import org.junit.Test;

                                import static org.hamcrest.CoreMatchers.containsString;
                                import static org.hamcrest.MatcherAssert.assertThat;
                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {

                                    @Test
                                    public void testEmptyPath() {
                                        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () ->
                                            foo());
                                        assertThat(exception.getMessage(), containsString("Invalid location: gs://"));
                                    }
                                    void foo() {
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void doesNotClashWithExistingLocalNamedException() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Rule;
                                import org.junit.Test;
                                import org.junit.rules.ExpectedException;

                                class MyTest {
                                    @Rule
                                    public ExpectedException thrown = ExpectedException.none();

                                    @Test
                                    public void t() {
                                        RuntimeException exception = new RuntimeException("boom");
                                        thrown.expectMessage("boom");
                                        throw exception;
                                    }
                                }
                                """,
                        """
                                import org.junit.Test;

                                import static org.hamcrest.CoreMatchers.containsString;
                                import static org.hamcrest.MatcherAssert.assertThat;
                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {

                                    @Test
                                    public void t() {
                                        RuntimeException exception = new RuntimeException("boom");
                                        Exception exception1 = assertThrows(Exception.class, () -> {
                                            throw exception;
                                        });
                                        assertThat(exception1.getMessage(), containsString("boom"));
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void doesNotShadowInheritedFieldNamedException() {
        //language=java
        rewriteRun(
                java(
                        """
                                class BaseTest {
                                    protected RuntimeException exception = new RuntimeException("boom");
                                }
                                """
                ),
                java(
                        """
                                import org.junit.Rule;
                                import org.junit.Test;
                                import org.junit.rules.ExpectedException;

                                class MyTest extends BaseTest {
                                    @Rule
                                    public ExpectedException thrown = ExpectedException.none();

                                    @Test
                                    public void t() {
                                        thrown.expectMessage("boom");
                                        throw exception;
                                    }
                                }
                                """,
                        """
                                import org.junit.Test;

                                import static org.hamcrest.CoreMatchers.containsString;
                                import static org.hamcrest.MatcherAssert.assertThat;
                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest extends BaseTest {

                                    @Test
                                    public void t() {
                                        Exception exception1 = assertThrows(Exception.class, () -> {
                                            throw exception;
                                        });
                                        assertThat(exception1.getMessage(), containsString("boom"));
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void keepsThrowsForImplicitCloseOfTryWithResources() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Rule;
                                import org.junit.Test;
                                import org.junit.rules.ExpectedException;

                                import java.io.ByteArrayInputStream;
                                import java.io.IOException;
                                import java.io.InputStream;

                                class MyTest {
                                    @Rule
                                    public ExpectedException thrown = ExpectedException.none();

                                    @Test
                                    public void t() throws IOException {
                                        try (InputStream in = new ByteArrayInputStream(new byte[0])) {
                                            in.hashCode();
                                        }
                                        thrown.expect(IllegalStateException.class);
                                        foo();
                                    }

                                    void foo() {
                                    }
                                }
                                """,
                        """
                                import org.junit.Test;

                                import java.io.ByteArrayInputStream;
                                import java.io.IOException;
                                import java.io.InputStream;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {

                                    @Test
                                    public void t() throws IOException {
                                        try (InputStream in = new ByteArrayInputStream(new byte[0])) {
                                            in.hashCode();
                                        }
                                        assertThrows(IllegalStateException.class, () ->
                                            foo());
                                    }

                                    void foo() {
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void leavesExpectationInBeforeMethodAlone() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Before;
                                import org.junit.Rule;
                                import org.junit.Test;
                                import org.junit.rules.ExpectedException;

                                class MyTest {
                                    @Rule
                                    public ExpectedException thrown = ExpectedException.none();

                                    @Before
                                    public void setUp() {
                                        thrown.expect(IllegalStateException.class);
                                    }

                                    @Test
                                    public void t() {
                                        foo();
                                    }

                                    void foo() {
                                    }
                                }
                                """,
                        """
                                import org.junit.Before;
                                import org.junit.Rule;
                                import org.junit.Test;
                                import org.junit.rules.ExpectedException;

                                class MyTest {
                                    // TODO Migrate by hand and remove this rule: a setup or teardown method sets an expectation, which applies to the test as a whole and can not be wrapped in `assertThrows(..)`.
                                    @Rule
                                    public ExpectedException thrown = ExpectedException.none();

                                    @Before
                                    public void setUp() {
                                        thrown.expect(IllegalStateException.class);
                                    }

                                    @Test
                                    public void t() {
                                        foo();
                                    }

                                    void foo() {
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void leavesOtherRulesAlone() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Rule;
                                import org.junit.rules.TemporaryFolder;
                                import org.junit.rules.ExpectedException;

                                class MyTest {

                                    @Rule
                                    TemporaryFolder tempDir = new TemporaryFolder();

                                    @Rule
                                    ExpectedException thrown = ExpectedException.none();
                                }
                                """,
                        """
                                import org.junit.Rule;
                                import org.junit.rules.TemporaryFolder;

                                class MyTest {

                                    @Rule
                                    TemporaryFolder tempDir = new TemporaryFolder();
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/72")
    @Test
    void removeExpectedExceptionAndLeaveMethodAlone() {
        //language=java
        rewriteRun(
                java(
                        """
                                package org.openrewrite.java.testing.junit5;

                                import org.junit.Rule;
                                import org.junit.rules.ExpectedException;

                                public class SimpleExpectedExceptionTest {
                                    @Rule
                                    public ExpectedException thrown = ExpectedException.none();

                                    public void doNotChange() {
                                        final String noChanges = "atAll";
                                    }
                                }
                                """,
                        """
                                package org.openrewrite.java.testing.junit5;

                                public class SimpleExpectedExceptionTest {

                                    public void doNotChange() {
                                        final String noChanges = "atAll";
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void refactorExceptClass() {
        //language=java
        rewriteRun(
                java(
                        """
                                package org.openrewrite.java.testing.junit5;

                                import org.junit.Rule;
                                import org.junit.rules.ExpectedException;

                                public class SimpleExpectedExceptionTest {
                                    @Rule
                                    public ExpectedException thrown = ExpectedException.none();

                                    public void throwsExceptionWithSpecificType() {
                                        thrown.expect(NullPointerException.class);
                                        throw new NullPointerException();
                                    }
                                }
                                """,
                        """
                                package org.openrewrite.java.testing.junit5;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                public class SimpleExpectedExceptionTest {

                                    public void throwsExceptionWithSpecificType() {
                                        assertThrows(NullPointerException.class, () -> {
                                            throw new NullPointerException();
                                        });
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/72")
    @Test
    void refactorExceptWithMatcher() {
        //language=java
        rewriteRun(
                java(
                        """
                                package org.openrewrite.java.testing.junit5;

                                import org.junit.Rule;
                                import org.junit.rules.ExpectedException;

                                import static org.hamcrest.Matchers.isA;

                                public class SimpleExpectedExceptionTest {
                                    @Rule
                                    public ExpectedException thrown = ExpectedException.none();

                                    public void throwsExceptionWithSpecificType() {
                                        thrown.expect(isA(NullPointerException.class));
                                        throw new NullPointerException();
                                    }
                                }
                                """,
                        """
                                package org.openrewrite.java.testing.junit5;

                                import static org.hamcrest.MatcherAssert.assertThat;
                                import static org.hamcrest.Matchers.isA;
                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                public class SimpleExpectedExceptionTest {

                                    public void throwsExceptionWithSpecificType() {
                                        Exception exception = assertThrows(Exception.class, () -> {
                                            throw new NullPointerException();
                                        });
                                        assertThat(exception, isA(NullPointerException.class));
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/77")
    @SuppressWarnings("ConstantConditions")
    @Test
    void refactorExpectMessageString() {
        //language=java
        rewriteRun(
                java(
                        """
                                package org.openrewrite.java.testing.junit5;

                                import org.junit.Rule;
                                import org.junit.rules.ExpectedException;

                                public class SimpleExpectedExceptionTest {
                                    @Rule
                                    public ExpectedException thrown = ExpectedException.none();

                                    public void statementsBeforeExpected() {
                                        int[] a = new int[] { 1 };
                                        thrown.expect(IndexOutOfBoundsException.class);
                                        thrown.expectMessage("Index 1 out of bounds for length " + a.length);
                                        int b = a[1];
                                    }
                                }
                                """,
                        """
                                package org.openrewrite.java.testing.junit5;

                                import static org.hamcrest.CoreMatchers.containsString;
                                import static org.hamcrest.MatcherAssert.assertThat;
                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                public class SimpleExpectedExceptionTest {

                                    public void statementsBeforeExpected() {
                                        int[] a = new int[] { 1 };
                                        IndexOutOfBoundsException exception = assertThrows(IndexOutOfBoundsException.class, () -> {
                                            int b = a[1];
                                        });
                                        assertThat(exception.getMessage(), containsString("Index 1 out of bounds for length " + a.length));
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/72")
    @Test
    void refactorExpectMessageWithMatcher() {
        //language=java
        rewriteRun(
                java(
                        """
                                package org.openrewrite.java.testing.junit5;

                                import org.junit.Rule;
                                import org.junit.rules.ExpectedException;

                                import static org.hamcrest.Matchers.containsString;

                                public class ExampleTests {
                                    @Rule
                                    public ExpectedException thrown = ExpectedException.none();

                                    public void expectMessageWithMatcher() {
                                        this.thrown.expectMessage(containsString("rewrite expectMessage"));
                                        throw new NullPointerException("rewrite expectMessage with hamcrest matcher.");
                                    }
                                }
                                """,
                        """
                                package org.openrewrite.java.testing.junit5;

                                import static org.hamcrest.MatcherAssert.assertThat;
                                import static org.hamcrest.Matchers.containsString;
                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                public class ExampleTests {

                                    public void expectMessageWithMatcher() {
                                        Exception exception = assertThrows(Exception.class, () -> {
                                            throw new NullPointerException("rewrite expectMessage with hamcrest matcher.");
                                        });
                                        assertThat(exception.getMessage(), containsString("rewrite expectMessage"));
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/72")
    @Test
    void refactorExpectCauseWithMatchers() {
        //language=java
        rewriteRun(
                java(
                        """
                                package org.openrewrite.java.testing.junit5;

                                import org.junit.Rule;
                                import org.junit.rules.ExpectedException;

                                import static org.hamcrest.Matchers.nullValue;

                                public class ExampleTests {
                                    @Rule
                                    public ExpectedException thrown = ExpectedException.none();

                                    public void expectCause() {
                                        this.thrown.expectCause(nullValue());
                                        throw new NullPointerException("rewrite expectMessage with hamcrest matcher.");
                                    }
                                }
                                """,
                        """
                                package org.openrewrite.java.testing.junit5;

                                import static org.hamcrest.MatcherAssert.assertThat;
                                import static org.hamcrest.Matchers.nullValue;
                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                public class ExampleTests {

                                    public void expectCause() {
                                        Exception exception = assertThrows(Exception.class, () -> {
                                            throw new NullPointerException("rewrite expectMessage with hamcrest matcher.");
                                        });
                                        assertThat(exception.getCause(), nullValue());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void refactorExpectCauseWithIsAMatcherToAssertInstanceOf() {
        //language=java
        rewriteRun(
                java(
                        """
                                package org.openrewrite.java.testing.junit5;

                                import org.junit.Rule;
                                import org.junit.rules.ExpectedException;

                                import static org.hamcrest.Matchers.isA;

                                public class ExampleTests {
                                    @Rule
                                    public ExpectedException thrown = ExpectedException.none();

                                    public void expectCause() {
                                        this.thrown.expectCause(isA(IllegalStateException.class));
                                        throw new RuntimeException(new IllegalStateException());
                                    }
                                }
                                """,
                        """
                                package org.openrewrite.java.testing.junit5;

                                import static org.junit.jupiter.api.Assertions.assertInstanceOf;
                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                public class ExampleTests {

                                    public void expectCause() {
                                        Exception exception = assertThrows(Exception.class, () -> {
                                            throw new RuntimeException(new IllegalStateException());
                                        });
                                        assertInstanceOf(IllegalStateException.class, exception.getCause());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void refactorExpectCauseWithInstanceOfMatcherToAssertInstanceOf() {
        //language=java
        rewriteRun(
                java(
                        """
                                package org.openrewrite.java.testing.junit5;

                                import org.junit.Rule;
                                import org.junit.rules.ExpectedException;

                                import static org.hamcrest.Matchers.instanceOf;

                                public class ExampleTests {
                                    @Rule
                                    public ExpectedException thrown = ExpectedException.none();

                                    public void expectCause() {
                                        this.thrown.expectCause(instanceOf(IllegalStateException.class));
                                        throw new RuntimeException(new IllegalStateException());
                                    }
                                }
                                """,
                        """
                                package org.openrewrite.java.testing.junit5;

                                import static org.junit.jupiter.api.Assertions.assertInstanceOf;
                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                public class ExampleTests {

                                    public void expectCause() {
                                        Exception exception = assertThrows(Exception.class, () -> {
                                            throw new RuntimeException(new IllegalStateException());
                                        });
                                        assertInstanceOf(IllegalStateException.class, exception.getCause());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void refactorExpectCauseWithIsClassMatcherToAssertInstanceOf() {
        //language=java
        rewriteRun(
                java(
                        """
                                package org.openrewrite.java.testing.junit5;

                                import org.junit.Rule;
                                import org.junit.rules.ExpectedException;

                                import static org.hamcrest.CoreMatchers.is;

                                public class ExampleTests {
                                    @Rule
                                    public ExpectedException thrown = ExpectedException.none();

                                    public void expectCause() {
                                        this.thrown.expectCause(is(IllegalStateException.class));
                                        throw new RuntimeException(new IllegalStateException());
                                    }
                                }
                                """,
                        """
                                package org.openrewrite.java.testing.junit5;

                                import static org.junit.jupiter.api.Assertions.assertInstanceOf;
                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                public class ExampleTests {

                                    public void expectCause() {
                                        Exception exception = assertThrows(Exception.class, () -> {
                                            throw new RuntimeException(new IllegalStateException());
                                        });
                                        assertInstanceOf(IllegalStateException.class, exception.getCause());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void expectCauseWithIsMatcherDecoratorIsNotTreatedAsInstanceOfCheck() {
        //language=java
        rewriteRun(
                java(
                        """
                                package org.openrewrite.java.testing.junit5;

                                import org.junit.Rule;
                                import org.junit.rules.ExpectedException;

                                import static org.hamcrest.CoreMatchers.is;
                                import static org.hamcrest.Matchers.nullValue;

                                public class ExampleTests {
                                    @Rule
                                    public ExpectedException thrown = ExpectedException.none();

                                    public void expectCause() {
                                        this.thrown.expectCause(is(nullValue()));
                                        throw new RuntimeException();
                                    }
                                }
                                """,
                        """
                                package org.openrewrite.java.testing.junit5;

                                import static org.hamcrest.CoreMatchers.is;
                                import static org.hamcrest.MatcherAssert.assertThat;
                                import static org.hamcrest.Matchers.nullValue;
                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                public class ExampleTests {

                                    public void expectCause() {
                                        Exception exception = assertThrows(Exception.class, () -> {
                                            throw new RuntimeException();
                                        });
                                        assertThat(exception.getCause(), is(nullValue()));
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/72")
    @Test
    void refactorExpectException() {
        //language=java
        rewriteRun(
                java(
                        """
                                package org.openrewrite.java.testing.junit5;

                                import org.junit.Rule;
                                import org.junit.rules.ExpectedException;

                                import static org.hamcrest.Matchers.*;

                                public class ExampleTests {
                                    @Rule
                                    public ExpectedException thrown = ExpectedException.none();

                                    public void expectExceptionUseCases() {
                                        this.thrown.expect(isA(NullPointerException.class));
                                        this.thrown.expectMessage(containsString("rewrite expectMessage"));
                                        this.thrown.expectCause(nullValue());
                                        throw new NullPointerException("rewrite expectMessage with hamcrest matcher.");
                                    }
                                }
                                """,
                        """
                                package org.openrewrite.java.testing.junit5;

                                import static org.hamcrest.MatcherAssert.assertThat;
                                import static org.hamcrest.Matchers.*;
                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                public class ExampleTests {

                                    public void expectExceptionUseCases() {
                                        Exception exception = assertThrows(Exception.class, () -> {
                                            throw new NullPointerException("rewrite expectMessage with hamcrest matcher.");
                                        });
                                        assertThat(exception, isA(NullPointerException.class));
                                        assertThat(exception.getMessage(), containsString("rewrite expectMessage"));
                                        assertThat(exception.getCause(), nullValue());
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/55")
    @Test
    void preserveThrowsWhenCodeBeforeExpectThrowsCheckedException() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Rule;
                                import org.junit.Test;
                                import org.junit.rules.ExpectedException;

                                class MyTest {

                                    @Rule
                                    ExpectedException thrown = ExpectedException.none();

                                    @Test
                                    public void testMethod() throws InterruptedException {
                                        setup();
                                        this.thrown.expect(IllegalArgumentException.class);
                                        doSomething();
                                    }

                                    void setup() throws InterruptedException {
                                        Thread.sleep(100);
                                    }

                                    void doSomething() {
                                        throw new IllegalArgumentException();
                                    }
                                }
                                """,
                        """
                                import org.junit.Test;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {

                                    @Test
                                    public void testMethod() throws InterruptedException {
                                        setup();
                                        assertThrows(IllegalArgumentException.class, () ->
                                            doSomething());
                                    }

                                    void setup() throws InterruptedException {
                                        Thread.sleep(100);
                                    }

                                    void doSomething() {
                                        throw new IllegalArgumentException();
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/563")
    @Test
    void expectedCheckedExceptionThrowsRemoved() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.io.IOException;

                                import org.junit.Rule;
                                import org.junit.Test;
                                import org.junit.rules.ExpectedException;

                                class MyTest {

                                    @Rule
                                    ExpectedException thrown = ExpectedException.none();

                                    @Test
                                    public void testEmptyPath() throws IOException{
                                        this.thrown.expect(IOException.class);
                                        foo();
                                    }
                                    void foo() throws IOException {
                                        throw new IOException();
                                    }
                                }
                                """,
                        """
                                import java.io.IOException;

                                import static org.junit.jupiter.api.Assertions.assertThrows;
                                import org.junit.Test;

                                class MyTest {

                                    @Test
                                    public void testEmptyPath() {
                                        assertThrows(IOException.class, () ->
                                            foo());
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
    void refactorExpectExceptionWithConditionalStatement() {
        //language=java
        rewriteRun(
                java(
                        """
                                package org.openrewrite.java.testing.junit5;

                                import org.junit.Rule;
                                import org.junit.Test;
                                import org.junit.rules.ExpectedException;

                                public class BranchingExpectedExceptionTest {
                                    @Rule
                                    public ExpectedException thrown = ExpectedException.none();

                                    @Test
                                    public void testWithBranch() {
                                        boolean condition = true;
                                        this.thrown.expect(IllegalArgumentException.class);
                                        this.thrown.expectMessage("Error message");

                                        if (condition) {
                                            throw new IllegalArgumentException("Error message");
                                        } else {
                                            throw new IllegalArgumentException("Different message");
                                        }
                                    }
                                }
                                """,
                        """
                                package org.openrewrite.java.testing.junit5;

                                import org.junit.Test;

                                import static org.hamcrest.CoreMatchers.containsString;
                                import static org.hamcrest.MatcherAssert.assertThat;
                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                public class BranchingExpectedExceptionTest {

                                    @Test
                                    public void testWithBranch() {
                                        boolean condition = true;
                                        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> {

                                            if (condition) {
                                                throw new IllegalArgumentException("Error message");
                                            } else {
                                                throw new IllegalArgumentException("Different message");
                                            }
                                        });
                                        assertThat(exception.getMessage(), containsString("Error message"));
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void refactorExpectExceptionWithConditionalThrow() {
        //language=java
        rewriteRun(
                java(
                        """
                                package org.openrewrite.java.testing.junit5;

                                import static org.hamcrest.MatcherAssert.assertThat;
                                import static org.hamcrest.Matchers.equalTo;

                                import org.junit.Rule;
                                import org.junit.Test;
                                import org.junit.rules.ExpectedException;

                                public class ConditionalThrowTest {
                                    @Rule
                                    public ExpectedException thrown = ExpectedException.none();

                                    @Test
                                    public void testConditionalThrow() {
                                        boolean shouldThrow = true;
                                        if (shouldThrow) {
                                            this.thrown.expect(IllegalArgumentException.class);
                                            this.thrown.expectMessage("input must be greater than or equal to zero");
                                            foo(-1);
                                        } else {
                                            assertThat(foo(2), equalTo(4));
                                        }
                                    }
                                    public int foo(int x) {
                                        if (x < 0) {
                                            throw new IllegalArgumentException("input must be greater than or equal to zero");
                                        } else {
                                            return 2 * x;
                                        }
                                    }
                                }
                                """,
                        """
                                package org.openrewrite.java.testing.junit5;

                                import static org.hamcrest.CoreMatchers.containsString;
                                import static org.hamcrest.MatcherAssert.assertThat;
                                import static org.hamcrest.Matchers.equalTo;
                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                import org.junit.Test;

                                public class ConditionalThrowTest {

                                    @Test
                                    public void testConditionalThrow() {
                                        boolean shouldThrow = true;
                                        if (shouldThrow) {
                                            IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () ->
                                                foo(-1));
                                            assertThat(exception.getMessage(), containsString("input must be greater than or equal to zero"));
                                        } else {
                                            assertThat(foo(2), equalTo(4));
                                        }
                                    }
                                    public int foo(int x) {
                                        if (x < 0) {
                                            throw new IllegalArgumentException("input must be greater than or equal to zero");
                                        } else {
                                            return 2 * x;
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void refactorExpectExceptionWithConditionalThrowNoElse() {
        //language=java
        rewriteRun(
                java(
                        """
                                package org.openrewrite.java.testing.junit5;

                                import static org.hamcrest.MatcherAssert.assertThat;
                                import static org.hamcrest.Matchers.equalTo;

                                import org.junit.Rule;
                                import org.junit.Test;
                                import org.junit.rules.ExpectedException;

                                public class ConditionalThrowTest {
                                    @Rule
                                    public ExpectedException thrown = ExpectedException.none();

                                    @Test
                                    public void testConditionalThrow() {
                                        int x = 2;
                                        if (x < 0) {
                                            this.thrown.expect(IllegalArgumentException.class);
                                            this.thrown.expectMessage("input must be greater than or equal to zero");
                                        }
                                        int y = foo(x);
                                        assertThat(y, equalTo(4));
                                    }
                                    public int foo(int x) {
                                        if (x < 0) {
                                            throw new IllegalArgumentException("input must be greater than or equal to zero");
                                        } else {
                                            return 2 * x;
                                        }
                                    }
                                }
                                """,
                        """
                                package org.openrewrite.java.testing.junit5;

                                import static org.hamcrest.CoreMatchers.containsString;
                                import static org.hamcrest.MatcherAssert.assertThat;
                                import static org.hamcrest.Matchers.equalTo;
                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                import org.junit.Test;

                                public class ConditionalThrowTest {

                                    @Test
                                    public void testConditionalThrow() {
                                        int x = 2;
                                        if (x < 0) {
                                            IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> {
                                                int y = foo(x);
                                                assertThat(y, equalTo(4));
                                            });
                                            assertThat(exception.getMessage(), containsString("input must be greater than or equal to zero"));
                                            return;
                                        }
                                        int y = foo(x);
                                        assertThat(y, equalTo(4));
                                    }
                                    public int foo(int x) {
                                        if (x < 0) {
                                            throw new IllegalArgumentException("input must be greater than or equal to zero");
                                        } else {
                                            return 2 * x;
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void inlinesSingleUseReassignedLocalBeforeExpect() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Rule;
                                import org.junit.Test;
                                import org.junit.rules.ExpectedException;

                                public class MyTest {
                                    @Rule
                                    public ExpectedException thrown = ExpectedException.none();

                                    @Test
                                    public void testMapping() throws Exception {
                                        String input = "valid";
                                        map(input);

                                        input = "invalid";
                                        thrown.expect(NullPointerException.class);
                                        map(input);
                                    }

                                    void map(String s) {
                                        if (s.equals("invalid")) {
                                            throw new NullPointerException();
                                        }
                                    }
                                }
                                """,
                        """
                                import org.junit.Test;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                public class MyTest {

                                    @Test
                                    public void testMapping() {
                                        String input = "valid";
                                        map(input);
                                        assertThrows(NullPointerException.class, () ->
                                            map("invalid"));
                                    }

                                    void map(String s) {
                                        if (s.equals("invalid")) {
                                            throw new NullPointerException();
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void capturesEffectivelyFinalLocalNamedLikeAnEarlierLoopCounter() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Rule;
                                import org.junit.Test;
                                import org.junit.rules.ExpectedException;

                                import java.util.ArrayList;
                                import java.util.List;

                                public class MyTest {
                                    @Rule
                                    public ExpectedException thrown = ExpectedException.none();

                                    @Test
                                    public void outOfBounds() {
                                        List<Integer> list = new ArrayList<>();
                                        for (int i = 0; i < 3; i++) {
                                            list.add(i);
                                        }
                                        int i = list.size();
                                        thrown.expect(IndexOutOfBoundsException.class);
                                        list.get(i);
                                    }
                                }
                                """,
                        """
                                import org.junit.Test;

                                import java.util.ArrayList;
                                import java.util.List;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                public class MyTest {

                                    @Test
                                    public void outOfBounds() {
                                        List<Integer> list = new ArrayList<>();
                                        for (int i = 0; i < 3; i++) {
                                            list.add(i);
                                        }
                                        int i = list.size();
                                        assertThrows(IndexOutOfBoundsException.class, () ->
                                            list.get(i));
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void inlinedValueRetainsTypeAttribution() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.hamcrest.CoreMatchers;
                                import org.hamcrest.Matcher;
                                import org.junit.Rule;
                                import org.junit.Test;
                                import org.junit.rules.ExpectedException;

                                public class MyTest {
                                    @Rule
                                    public ExpectedException thrown = ExpectedException.none();

                                    @Test
                                    public void testMapping() {
                                        Matcher<String> matcher = null;
                                        map(matcher);
                                        matcher = CoreMatchers.is("invalid");
                                        thrown.expect(NullPointerException.class);
                                        map(matcher);
                                    }

                                    void map(Matcher<String> m) {
                                        throw new NullPointerException();
                                    }
                                }
                                """,
                        """
                                import org.hamcrest.CoreMatchers;
                                import org.hamcrest.Matcher;
                                import org.junit.Test;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                public class MyTest {

                                    @Test
                                    public void testMapping() {
                                        Matcher<String> matcher = null;
                                        map(matcher);
                                        assertThrows(NullPointerException.class, () ->
                                            map(CoreMatchers.is("invalid")));
                                    }

                                    void map(Matcher<String> m) {
                                        throw new NullPointerException();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void parenthesizesInlinedValueWhenNeeded() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Rule;
                                import org.junit.Test;
                                import org.junit.rules.ExpectedException;

                                public class MyTest {
                                    @Rule
                                    public ExpectedException thrown = ExpectedException.none();

                                    @Test
                                    public void testMapping() {
                                        String input = "valid";
                                        map(input);
                                        input = "a" + "b";
                                        thrown.expect(NullPointerException.class);
                                        map(input.trim());
                                    }

                                    void map(String s) {
                                        throw new NullPointerException();
                                    }
                                }
                                """,
                        """
                                import org.junit.Test;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                public class MyTest {

                                    @Test
                                    public void testMapping() {
                                        String input = "valid";
                                        map(input);
                                        assertThrows(NullPointerException.class, () ->
                                            map(("a" + "b").trim()));
                                    }

                                    void map(String s) {
                                        throw new NullPointerException();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void doesNotInlineFieldAssignment() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Rule;
                                import org.junit.Test;
                                import org.junit.rules.ExpectedException;

                                public class MyTest {
                                    @Rule
                                    public ExpectedException thrown = ExpectedException.none();

                                    private String input;

                                    @Test
                                    public void testMapping() {
                                        input = "invalid";
                                        thrown.expect(NullPointerException.class);
                                        map(input);
                                    }

                                    void map(String s) {
                                        throw new NullPointerException();
                                    }
                                }
                                """,
                        """
                                import org.junit.Test;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                public class MyTest {

                                    private String input;

                                    @Test
                                    public void testMapping() {
                                        input = "invalid";
                                        assertThrows(NullPointerException.class, () ->
                                            map(input));
                                    }

                                    void map(String s) {
                                        throw new NullPointerException();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void doesNotInlineIntoSameNamedMethodOrField() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Rule;
                                import org.junit.Test;
                                import org.junit.rules.ExpectedException;

                                public class MyTest {
                                    @Rule
                                    public ExpectedException thrown = ExpectedException.none();

                                    static class Holder {
                                        String value = "x";
                                    }

                                    @Test
                                    public void testMapping() {
                                        Holder holder = new Holder();
                                        String value = "valid";
                                        map(value);
                                        value = "invalid";
                                        thrown.expect(NullPointerException.class);
                                        value(holder.value);
                                    }

                                    void value(String s) {
                                        throw new NullPointerException();
                                    }

                                    void map(String s) {
                                    }
                                }
                                """,
                        """
                                import org.junit.Test;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                public class MyTest {

                                    static class Holder {
                                        String value = "x";
                                    }

                                    @Test
                                    public void testMapping() {
                                        Holder holder = new Holder();
                                        String value = "valid";
                                        map(value);
                                        value = "invalid";
                                        assertThrows(NullPointerException.class, () ->
                                            value(holder.value));
                                    }

                                    void value(String s) {
                                        throw new NullPointerException();
                                    }

                                    void map(String s) {
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void keepsRuleWhenOnlySomeMethodsMigrate() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Rule;
                                import org.junit.Test;
                                import org.junit.rules.ExpectedException;

                                public class MyTest {
                                    @Rule
                                    public ExpectedException thrown = ExpectedException.none();

                                    @Test
                                    public void capturesReassignedLocal() throws Exception {
                                        String input = "valid";
                                        map(input);
                                        input = "invalid";
                                        thrown.expect(NullPointerException.class);
                                        map(input);
                                        map(input);
                                    }

                                    @Test
                                    public void migrates() throws Exception {
                                        thrown.expect(NullPointerException.class);
                                        map("valid");
                                    }

                                    void map(String s) {
                                        throw new NullPointerException();
                                    }
                                }
                                """,
                        """
                                import org.junit.Rule;
                                import org.junit.Test;
                                import org.junit.rules.ExpectedException;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                public class MyTest {
                                    // TODO Migrate by hand and remove this rule: a test below reads a reassigned local, which the `assertThrows(..)` lambda can not capture.
                                    @Rule
                                    public ExpectedException thrown = ExpectedException.none();

                                    @Test
                                    public void capturesReassignedLocal() throws Exception {
                                        String input = "valid";
                                        map(input);
                                        input = "invalid";
                                        thrown.expect(NullPointerException.class);
                                        map(input);
                                        map(input);
                                    }

                                    @Test
                                    public void migrates() {
                                        assertThrows(NullPointerException.class, () ->
                                            map("valid"));
                                    }

                                    void map(String s) {
                                        throw new NullPointerException();
                                    }
                                }
                                """
                )
        );
    }

    @Nested
    class CannotMigrate {

        @Test
        void selfReferencingReassignment() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.Rule;
                                    import org.junit.Test;
                                    import org.junit.rules.ExpectedException;

                                    public class MyTest {
                                        @Rule
                                        public ExpectedException thrown = ExpectedException.none();

                                        @Test
                                        public void testMapping() throws Exception {
                                            int counter = 0;
                                            counter = counter + 1;

                                            thrown.expect(NullPointerException.class);
                                            map(counter);
                                        }

                                        void map(int i) {
                                            throw new NullPointerException();
                                        }
                                    }
                                    """,
                            """
                                    import org.junit.Rule;
                                    import org.junit.Test;
                                    import org.junit.rules.ExpectedException;

                                    public class MyTest {
                                        // TODO Migrate by hand and remove this rule: a test below reads a reassigned local, which the `assertThrows(..)` lambda can not capture.
                                        @Rule
                                        public ExpectedException thrown = ExpectedException.none();

                                        @Test
                                        public void testMapping() throws Exception {
                                            int counter = 0;
                                            counter = counter + 1;

                                            thrown.expect(NullPointerException.class);
                                            map(counter);
                                        }

                                        void map(int i) {
                                            throw new NullPointerException();
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void whenReassignedLocalReadAgainBeforeExpect() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.Rule;
                                    import org.junit.Test;
                                    import org.junit.rules.ExpectedException;

                                    public class MyTest {
                                        @Rule
                                        public ExpectedException thrown = ExpectedException.none();

                                        @Test
                                        public void testMapping() throws Exception {
                                            String input = "valid";
                                            input = "invalid";
                                            System.out.println(input);

                                            thrown.expect(NullPointerException.class);
                                            map(input);
                                        }

                                        void map(String s) {
                                            throw new NullPointerException();
                                        }
                                    }
                                    """,
                            """
                                    import org.junit.Rule;
                                    import org.junit.Test;
                                    import org.junit.rules.ExpectedException;

                                    public class MyTest {
                                        // TODO Migrate by hand and remove this rule: a test below reads a reassigned local, which the `assertThrows(..)` lambda can not capture.
                                        @Rule
                                        public ExpectedException thrown = ExpectedException.none();

                                        @Test
                                        public void testMapping() throws Exception {
                                            String input = "valid";
                                            input = "invalid";
                                            System.out.println(input);

                                            thrown.expect(NullPointerException.class);
                                            map(input);
                                        }

                                        void map(String s) {
                                            throw new NullPointerException();
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void whenUsedMultipleTimesAfterExpect() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.Rule;
                                    import org.junit.Test;
                                    import org.junit.rules.ExpectedException;

                                    public class MyTest {
                                        @Rule
                                        public ExpectedException thrown = ExpectedException.none();

                                        @Test
                                        public void testMapping() throws Exception {
                                            String input = "valid";
                                            input = "invalid";

                                            thrown.expect(NullPointerException.class);
                                            map(input);
                                            map(input);
                                        }

                                        void map(String s) {
                                            throw new NullPointerException();
                                        }
                                    }
                                    """,
                            """
                                    import org.junit.Rule;
                                    import org.junit.Test;
                                    import org.junit.rules.ExpectedException;

                                    public class MyTest {
                                        // TODO Migrate by hand and remove this rule: a test below reads a reassigned local, which the `assertThrows(..)` lambda can not capture.
                                        @Rule
                                        public ExpectedException thrown = ExpectedException.none();

                                        @Test
                                        public void testMapping() throws Exception {
                                            String input = "valid";
                                            input = "invalid";

                                            thrown.expect(NullPointerException.class);
                                            map(input);
                                            map(input);
                                        }

                                        void map(String s) {
                                            throw new NullPointerException();
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void chainedReassignment() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.Rule;
                                    import org.junit.Test;
                                    import org.junit.rules.ExpectedException;

                                    public class MyTest {
                                        @Rule
                                        public ExpectedException thrown = ExpectedException.none();

                                        @Test
                                        public void testMapping() throws Exception {
                                            String input = "valid";
                                            input = update(input);
                                            input = update(input);

                                            thrown.expect(NullPointerException.class);
                                            map(input);
                                        }

                                        String update(String s) {
                                            return s;
                                        }

                                        void map(String s) {
                                            throw new NullPointerException();
                                        }
                                    }
                                    """,
                            """
                                    import org.junit.Rule;
                                    import org.junit.Test;
                                    import org.junit.rules.ExpectedException;

                                    public class MyTest {
                                        // TODO Migrate by hand and remove this rule: a test below reads a reassigned local, which the `assertThrows(..)` lambda can not capture.
                                        @Rule
                                        public ExpectedException thrown = ExpectedException.none();

                                        @Test
                                        public void testMapping() throws Exception {
                                            String input = "valid";
                                            input = update(input);
                                            input = update(input);

                                            thrown.expect(NullPointerException.class);
                                            map(input);
                                        }

                                        String update(String s) {
                                            return s;
                                        }

                                        void map(String s) {
                                            throw new NullPointerException();
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void whenAssignedAgainAfterExpect() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.Rule;
                                    import org.junit.Test;
                                    import org.junit.rules.ExpectedException;

                                    public class MyTest {
                                        @Rule
                                        public ExpectedException thrown = ExpectedException.none();

                                        @Test
                                        public void testMapping() {
                                            String input = "valid";
                                            map(input);
                                            input = "invalid";
                                            thrown.expect(NullPointerException.class);
                                            input = "other";
                                        }

                                        void map(String s) {
                                        }
                                    }
                                    """,
                            """
                                    import org.junit.Rule;
                                    import org.junit.Test;
                                    import org.junit.rules.ExpectedException;

                                    public class MyTest {
                                        // TODO Migrate by hand and remove this rule: a test below reads a reassigned local, which the `assertThrows(..)` lambda can not capture.
                                        @Rule
                                        public ExpectedException thrown = ExpectedException.none();

                                        @Test
                                        public void testMapping() {
                                            String input = "valid";
                                            map(input);
                                            input = "invalid";
                                            thrown.expect(NullPointerException.class);
                                            input = "other";
                                        }

                                        void map(String s) {
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void whenBlankLocalAssignedAfterExpect() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.Rule;
                                    import org.junit.Test;
                                    import org.junit.rules.ExpectedException;

                                    public class MyTest {
                                        @Rule
                                        public ExpectedException thrown = ExpectedException.none();

                                        @Test
                                        public void testMapping() {
                                            String result;
                                            thrown.expect(NullPointerException.class);
                                            result = map("invalid");
                                        }

                                        String map(String s) {
                                            return s;
                                        }
                                    }
                                    """,
                            """
                                    import org.junit.Rule;
                                    import org.junit.Test;
                                    import org.junit.rules.ExpectedException;

                                    public class MyTest {
                                        // TODO Migrate by hand and remove this rule: a test below reads a reassigned local, which the `assertThrows(..)` lambda can not capture.
                                        @Rule
                                        public ExpectedException thrown = ExpectedException.none();

                                        @Test
                                        public void testMapping() {
                                            String result;
                                            thrown.expect(NullPointerException.class);
                                            result = map("invalid");
                                        }

                                        String map(String s) {
                                            return s;
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void valueThatCouldChangeBeforeExpect() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import java.util.ArrayList;
                                    import java.util.List;

                                    import org.junit.Rule;
                                    import org.junit.Test;
                                    import org.junit.rules.ExpectedException;

                                    public class MyTest {
                                        @Rule
                                        public ExpectedException thrown = ExpectedException.none();

                                        @Test
                                        public void testMapping() {
                                            List<String> list = new ArrayList<>();
                                            list.add("invalid");
                                            String input = "valid";
                                            map(input);
                                            input = list.get(0);
                                            list.clear();
                                            thrown.expect(NullPointerException.class);
                                            map(input);
                                        }

                                        void map(String s) {
                                            throw new NullPointerException();
                                        }
                                    }
                                    """,
                            """
                                    import java.util.ArrayList;
                                    import java.util.List;

                                    import org.junit.Rule;
                                    import org.junit.Test;
                                    import org.junit.rules.ExpectedException;

                                    public class MyTest {
                                        // TODO Migrate by hand and remove this rule: a test below reads a reassigned local, which the `assertThrows(..)` lambda can not capture.
                                        @Rule
                                        public ExpectedException thrown = ExpectedException.none();

                                        @Test
                                        public void testMapping() {
                                            List<String> list = new ArrayList<>();
                                            list.add("invalid");
                                            String input = "valid";
                                            map(input);
                                            input = list.get(0);
                                            list.clear();
                                            thrown.expect(NullPointerException.class);
                                            map(input);
                                        }

                                        void map(String s) {
                                            throw new NullPointerException();
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void valueThatCouldChangeAfterExpect() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import java.util.ArrayList;
                                    import java.util.List;

                                    import org.junit.Rule;
                                    import org.junit.Test;
                                    import org.junit.rules.ExpectedException;

                                    public class MyTest {
                                        @Rule
                                        public ExpectedException thrown = ExpectedException.none();

                                        @Test
                                        public void testMapping() {
                                            List<String> list = new ArrayList<>();
                                            list.add("a");
                                            int size = 0;
                                            size = list.size();
                                            thrown.expect(NullPointerException.class);
                                            list.add("b");
                                            map(size);
                                        }

                                        void map(int i) {
                                            throw new NullPointerException();
                                        }
                                    }
                                    """,
                            """
                                    import java.util.ArrayList;
                                    import java.util.List;

                                    import org.junit.Rule;
                                    import org.junit.Test;
                                    import org.junit.rules.ExpectedException;

                                    public class MyTest {
                                        // TODO Migrate by hand and remove this rule: a test below reads a reassigned local, which the `assertThrows(..)` lambda can not capture.
                                        @Rule
                                        public ExpectedException thrown = ExpectedException.none();

                                        @Test
                                        public void testMapping() {
                                            List<String> list = new ArrayList<>();
                                            list.add("a");
                                            int size = 0;
                                            size = list.size();
                                            thrown.expect(NullPointerException.class);
                                            list.add("b");
                                            map(size);
                                        }

                                        void map(int i) {
                                            throw new NullPointerException();
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void fieldReadThatCouldChangeAfterExpect() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.Rule;
                                    import org.junit.Test;
                                    import org.junit.rules.ExpectedException;

                                    public class MyTest {
                                        @Rule
                                        public ExpectedException thrown = ExpectedException.none();

                                        private int counter = 1;

                                        @Test
                                        public void testMapping() {
                                            int size = 0;
                                            size = counter;
                                            thrown.expect(NullPointerException.class);
                                            counter = 5;
                                            map(size);
                                        }

                                        void map(int i) {
                                            throw new NullPointerException();
                                        }
                                    }
                                    """,
                            """
                                    import org.junit.Rule;
                                    import org.junit.Test;
                                    import org.junit.rules.ExpectedException;

                                    public class MyTest {
                                        // TODO Migrate by hand and remove this rule: a test below reads a reassigned local, which the `assertThrows(..)` lambda can not capture.
                                        @Rule
                                        public ExpectedException thrown = ExpectedException.none();

                                        private int counter = 1;

                                        @Test
                                        public void testMapping() {
                                            int size = 0;
                                            size = counter;
                                            thrown.expect(NullPointerException.class);
                                            counter = 5;
                                            map(size);
                                        }

                                        void map(int i) {
                                            throw new NullPointerException();
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void unrelatedLambdaLeftAloneWhenNothingMigrates() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.Rule;
                                    import org.junit.Test;
                                    import org.junit.rules.ExpectedException;

                                    public class MyTest {
                                        @Rule
                                        public ExpectedException thrown = ExpectedException.none();

                                        @Test
                                        public void testMapping() throws Exception {
                                            Runnable r = () -> {
                                                System.out.println("hi");
                                            };
                                            String input = "valid";
                                            input = "invalid";
                                            thrown.expect(NullPointerException.class);
                                            map(input);
                                            map(input);
                                        }

                                        void map(String s) {
                                            throw new NullPointerException();
                                        }
                                    }
                                    """,
                            """
                                    import org.junit.Rule;
                                    import org.junit.Test;
                                    import org.junit.rules.ExpectedException;

                                    public class MyTest {
                                        // TODO Migrate by hand and remove this rule: a test below reads a reassigned local, which the `assertThrows(..)` lambda can not capture.
                                        @Rule
                                        public ExpectedException thrown = ExpectedException.none();

                                        @Test
                                        public void testMapping() throws Exception {
                                            Runnable r = () -> {
                                                System.out.println("hi");
                                            };
                                            String input = "valid";
                                            input = "invalid";
                                            thrown.expect(NullPointerException.class);
                                            map(input);
                                            map(input);
                                        }

                                        void map(String s) {
                                            throw new NullPointerException();
                                        }
                                    }
                                    """
                    )
            );
        }
    }
}
