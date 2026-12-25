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
import org.openrewrite.kotlin.KotlinParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.TypeValidation;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.kotlin.Assertions.kotlin;

class AssertThrowsOnLastStatementTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion()
                        //.logCompilationWarningsAndErrors(true)
                        .classpathFromResources(new InMemoryExecutionContext(), "junit-jupiter-api-5"))
                .parser(KotlinParser.builder()
                        .classpathFromResources(new InMemoryExecutionContext(), "junit-jupiter-api-5"))
                .recipe(new AssertThrowsOnLastStatement());
    }

    @DocumentExample
    @Test
    void applyToLastStatementWithDeclaringVariableThreeLines() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertEquals;
                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {

                                    @Test
                                    public void test() {
                                        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> {
                                            foo();
                                            System.out.println("foo");
                                            foo();
                                        });
                                        assertEquals("Error message", exception.getMessage());
                                    }
                                    void foo() {
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertEquals;
                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {

                                    @Test
                                    public void test() {
                                        foo();
                                        System.out.println("foo");
                                        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () ->
                                            foo());
                                        assertEquals("Error message", exception.getMessage());
                                    }
                                    void foo() {
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void kotlinExtractsArgumentAsInferredVal() {
        rewriteRun(
                //language=kotlin
                kotlin(
                        """
                                import org.junit.jupiter.api.Assertions.assertThrows

                                class MyTest {
                                    fun test() {
                                        val exception = assertThrows(IllegalArgumentException::class.java) {
                                            foo()
                                            bar(baz())
                                        }
                                    }
                                    fun foo() {}
                                    fun bar(s: String) {}
                                    fun baz(): String = ""
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Assertions.assertThrows

                                class MyTest {
                                    fun test() {
                                        foo()
                                        val baz = baz()
                                        val exception = assertThrows(IllegalArgumentException::class.java) {
                                            bar(baz)
                                        }
                                    }
                                    fun foo() {}
                                    fun bar(s: String) {}
                                    fun baz(): String = ""
                                }
                                """
                )
        );
    }

    @Test
    void kotlinHoistsLeadingStatements() {
        rewriteRun(
                //language=kotlin
                kotlin(
                        """
                                import org.junit.jupiter.api.Assertions.assertThrows

                                class MyTest {
                                    fun test() {
                                        assertThrows(IllegalArgumentException::class.java) {
                                            foo()
                                            foo()
                                        }
                                    }
                                    fun foo() {}
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Assertions.assertThrows

                                class MyTest {
                                    fun test() {
                                        foo()
                                        assertThrows(IllegalArgumentException::class.java) {
                                            foo()
                                        }
                                    }
                                    fun foo() {}
                                }
                                """
                )
        );
    }

    @Test
    void kotlinMultipleExtractedArgumentsGetUniqueNames() {
        rewriteRun(
                //language=kotlin
                kotlin(
                        """
                                import org.junit.jupiter.api.Assertions.assertThrows

                                class MyTest {
                                    fun test() {
                                        assertThrows(IllegalArgumentException::class.java) {
                                            foo()
                                            bar(baz(), baz())
                                        }
                                    }
                                    fun foo() {}
                                    fun bar(a: String, b: String) {}
                                    fun baz(): String = ""
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Assertions.assertThrows

                                class MyTest {
                                    fun test() {
                                        foo()
                                        val baz = baz()
                                        val baz1 = baz()
                                        assertThrows(IllegalArgumentException::class.java) {
                                            bar(baz, baz1)
                                        }
                                    }
                                    fun foo() {}
                                    fun bar(a: String, b: String) {}
                                    fun baz(): String = ""
                                }
                                """
                )
        );
    }

    @Test
    void javaNestedAssertThrows() {
        // Only assertThrows calls that are direct method-body statements are rewritten; the inner nested one is left untouched
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {

                                    @Test
                                    void test() {
                                        assertThrows(RuntimeException.class, () -> {
                                            foo();
                                            assertThrows(IllegalArgumentException.class, () -> {
                                                foo();
                                                bar(baz());
                                            });
                                        });
                                    }
                                    void foo() {}
                                    void bar(String s) {}
                                    String baz() { return ""; }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {

                                    @Test
                                    void test() {
                                        foo();
                                        assertThrows(RuntimeException.class, () ->
                                            assertThrows(IllegalArgumentException.class, () -> {
                                                foo();
                                                bar(baz());
                                            }));
                                    }
                                    void foo() {}
                                    void bar(String s) {}
                                    String baz() { return ""; }
                                }
                                """
                )
        );
    }

    @Test
    void javaFactoryMethodArgumentUsesTypeBasedName() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import java.util.List;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {

                                    @Test
                                    void test() {
                                        assertThrows(RuntimeException.class, () -> {
                                            doA();
                                            testThing(List.of("a"));
                                        });
                                    }
                                    void doA() {}
                                    void testThing(List<String> values) {}
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import java.util.List;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {

                                    @Test
                                    void test() {
                                        doA();
                                        List<String> list = List.of("a");
                                        assertThrows(RuntimeException.class, () ->
                                            testThing(list));
                                    }
                                    void doA() {}
                                    void testThing(List<String> values) {}
                                }
                                """
                )
        );
    }

    @Test
    void leadingStatementsStayInLambdaWhereALaterStatementDeclaresTheirName() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import java.util.Properties;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {

                                    @Test
                                    void test() {
                                        assertThrows(IllegalStateException.class, () -> {
                                            Properties props = new Properties();
                                            props.put(1, "value");
                                            check(props);
                                        });
                                        assertThrows(IllegalStateException.class, () -> {
                                            Properties props = new Properties();
                                            props.put(true, "value");
                                            check(props);
                                        });
                                    }
                                    void check(Properties props) {}
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import java.util.Properties;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {

                                    @Test
                                    void test() {
                                        assertThrows(IllegalStateException.class, () -> {
                                            Properties props = new Properties();
                                            props.put(1, "value");
                                            check(props);
                                        });
                                        Properties props = new Properties();
                                        props.put(true, "value");
                                        assertThrows(IllegalStateException.class, () ->
                                            check(props));
                                    }
                                    void check(Properties props) {}
                                }
                                """
                )
        );
    }

    @Test
    void javaFactoryMethodOfNestedTypeUsesItsSimpleName() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {
                                    static class Inner {
                                        static Inner of() {
                                            return new Inner();
                                        }
                                    }

                                    @Test
                                    void test() {
                                        assertThrows(RuntimeException.class, () -> {
                                            doA();
                                            testThing(Inner.of());
                                        });
                                    }
                                    void doA() {}
                                    void testThing(Inner inner) {}
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {
                                    static class Inner {
                                        static Inner of() {
                                            return new Inner();
                                        }
                                    }

                                    @Test
                                    void test() {
                                        doA();
                                        MyTest.Inner inner = Inner.of();
                                        assertThrows(RuntimeException.class, () ->
                                            testThing(inner));
                                    }
                                    void doA() {}
                                    void testThing(Inner inner) {}
                                }
                                """
                )
        );
    }

    @Test
    void applyToLastStatementWithDeclaringVariableThreeLinesHasLineBefore() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertEquals;
                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {

                                    @Test
                                    public void test() {
                                        System.out.println("bla");
                                        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> {
                                            foo();
                                            System.out.println("foo");
                                            foo();
                                        });
                                        assertEquals("Error message", exception.getMessage());
                                    }
                                    void foo() {
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertEquals;
                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {

                                    @Test
                                    public void test() {
                                        System.out.println("bla");
                                        foo();
                                        System.out.println("foo");
                                        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () ->
                                            foo());
                                        assertEquals("Error message", exception.getMessage());
                                    }
                                    void foo() {
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void applyToLastStatementNoDeclaringVariableTwoLinesNoLinesAfter() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {

                                    @Test
                                    public void test() {
                                        assertThrows(IllegalArgumentException.class, () -> {
                                            System.out.println("foo");
                                            foo();
                                        });
                                    }
                                    void foo() {
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {

                                    @Test
                                    public void test() {
                                        System.out.println("foo");
                                        assertThrows(IllegalArgumentException.class, () ->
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
    void applyToLastStatementHasMessage() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {

                                    @Test
                                    public void test() {
                                        assertThrows(IllegalArgumentException.class, () -> {
                                            System.out.println("foo");
                                            foo();
                                        }, "message");
                                    }
                                    void foo() {
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {

                                    @Test
                                    public void test() {
                                        System.out.println("foo");
                                        assertThrows(IllegalArgumentException.class, () ->
                                            foo(), "message");
                                    }
                                    void foo() {
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void lastStatementHasArgumentWhichIsMethodCall() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.*;

                                class MyTest {

                                    @Test
                                    void test() {
                                        assertThrows(Exception.class, () -> {
                                            doA();
                                            doB();
                                            testThing(getC());
                                        });
                                    }

                                    void doA();
                                    void doB();
                                    String getC();
                                    void testThing(String c);
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.*;

                                class MyTest {

                                    @Test
                                    void test() {
                                        doA();
                                        doB();
                                        String c = getC();
                                        assertThrows(Exception.class, () ->
                                            testThing(c));
                                    }

                                    void doA();
                                    void doB();
                                    String getC();
                                    void testThing(String c);
                                }
                                """
                )
        );
    }

    @Test
    void siblingAssertThrowsHoistDistinctNames() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.*;

                                class MyTest {

                                    @Test
                                    void test() {
                                        assertThrows(Exception.class, () -> {
                                            doA();
                                            testThing(getC());
                                        });
                                        assertThrows(Exception.class, () -> {
                                            doB();
                                            testThing(getC());
                                        });
                                    }

                                    void doA();
                                    void doB();
                                    String getC();
                                    void testThing(String c);
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.*;

                                class MyTest {

                                    @Test
                                    void test() {
                                        doA();
                                        String c = getC();
                                        assertThrows(Exception.class, () ->
                                            testThing(c));
                                        doB();
                                        String c1 = getC();
                                        assertThrows(Exception.class, () ->
                                            testThing(c1));
                                    }

                                    void doA();
                                    void doB();
                                    String getC();
                                    void testThing(String c);
                                }
                                """
                )
        );
    }

    @Test
    void lastStatementHasArgumentWhichIsChainedMethodCall() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;
                                import java.lang.StringBuilder;

                                import static org.junit.jupiter.api.Assertions.*;

                                class MyTest {

                                    @Test
                                    void test() {
                                        assertThrows(Exception.class, () -> {
                                            doA();
                                            doB();
                                            testThing(getC().toString());
                                        });
                                    }

                                    void doA();
                                    void doB();
                                    StringBuilder getC();
                                    void testThing(String c);
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;
                                import java.lang.StringBuilder;

                                import static org.junit.jupiter.api.Assertions.*;

                                class MyTest {

                                    @Test
                                    void test() {
                                        doA();
                                        doB();
                                        String toString = getC().toString();
                                        assertThrows(Exception.class, () ->
                                            testThing(toString));
                                    }

                                    void doA();
                                    void doB();
                                    StringBuilder getC();
                                    void testThing(String c);
                                }
                                """
                )
        );
    }

    @Test
    void lastStatementHasArgumentWhichIsExpression() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.*;

                                class MyTest {

                                    @Test
                                    void test() {
                                        assertThrows(Exception.class, () -> {
                                            doA();
                                            doB();
                                            testThing(getC() == 1);
                                        });
                                    }

                                    void doA();
                                    void doB();
                                    int getC();
                                    void testThing(boolean c);
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.*;

                                class MyTest {

                                    @Test
                                    void test() {
                                        doA();
                                        doB();
                                        boolean x = getC() == 1;
                                        assertThrows(Exception.class, () ->
                                            testThing(x));
                                    }

                                    void doA();
                                    void doB();
                                    int getC();
                                    void testThing(boolean c);
                                }
                                """
                )
        );
    }

    @Test
    void lastStatementHasArgumentWhichNeedImport() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.nio.file.Path;

                                class Tester {
                                    public static void testThing(Path path) {}
                                }
                                """
                ),
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import java.nio.file.Paths;

                                import static org.junit.jupiter.api.Assertions.*;

                                class MyTest {

                                    @Test
                                    void test() {
                                        assertThrows(Exception.class, () -> {
                                            doA();
                                            doB();
                                            Tester.testThing(Paths.get("file.txt"));
                                        });
                                    }

                                    void doA();
                                    void doB();
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import java.nio.file.Path;
                                import java.nio.file.Paths;

                                import static org.junit.jupiter.api.Assertions.*;

                                class MyTest {

                                    @Test
                                    void test() {
                                        doA();
                                        doB();
                                        Path x = Paths.get("file.txt");
                                        assertThrows(Exception.class, () ->
                                            Tester.testThing(x));
                                    }

                                    void doA();
                                    void doB();
                                }
                                """
                )
        );
    }

    @Test
    void lastStatementHasArgumentWhichNeedImportFromSource() {
        rewriteRun(
                //language=java
                java(
                        """
                                package org.test.other;
                                public class SomeObject {}
                                public class SomeObjectProvider {
                                    public static SomeObject getSomeObject() {
                                        return null;
                                    }
                                    public static void testThing(SomeObject someObject) {}
                                }
                                """
                ),
                //language=java
                java(
                        """
                                package org.test;

                                import org.junit.jupiter.api.Test;
                                import org.test.other.SomeObjectProvider;

                                import static org.junit.jupiter.api.Assertions.*;

                                class MyTest {

                                    @Test
                                    void test() {
                                        assertThrows(Exception.class, () -> {
                                            doA();
                                            doB();
                                            SomeObjectProvider.testThing(SomeObjectProvider.getSomeObject());
                                        });
                                    }

                                    void doA();
                                    void doB();
                                }
                                """,
                        """
                                package org.test;

                                import org.junit.jupiter.api.Test;
                                import org.test.other.SomeObject;
                                import org.test.other.SomeObjectProvider;

                                import static org.junit.jupiter.api.Assertions.*;

                                class MyTest {

                                    @Test
                                    void test() {
                                        doA();
                                        doB();
                                        SomeObject someObject = SomeObjectProvider.getSomeObject();
                                        assertThrows(Exception.class, () ->
                                            SomeObjectProvider.testThing(someObject));
                                    }

                                    void doA();
                                    void doB();
                                }
                                """
                )
        );
    }

    @Test
    void uniqueVariableNames() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.*;

                                class MyTest {

                                    @Test
                                    void test() {
                                        assertThrows(Exception.class, () -> {
                                            getA();
                                            testThing(getB(), getC());
                                        });
                                    }

                                    String getA() { return "A"; }
                                    String getB() { return "B"; }
                                    String getC() { return "C"; }
                                    void testThing(String one, String two) {}
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.*;

                                class MyTest {

                                    @Test
                                    void test() {
                                        getA();
                                        String b = getB();
                                        String c = getC();
                                        assertThrows(Exception.class, () ->
                                            testThing(b, c));
                                    }

                                    String getA() { return "A"; }
                                    String getB() { return "B"; }
                                    String getC() { return "C"; }
                                    void testThing(String one, String two) {}
                                }
                                """
                )
        );
    }

    @Test
    void variableNameAlreadyExists() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.*;

                                class MyTest {

                                    String b2,b3, b4, b5, b6, b7, b8, b9, b10, b11, b12, b13, b14, b15;

                                    @Test
                                    void test() {
                                        getA();
                                        String b = getB();
                                        String b1 = getB();
                                        String b17 = getB();
                                        assertThrows(Exception.class, () -> {
                                            testThing(getB(), getB());
                                        });
                                    }

                                    String getA() { return "A"; }
                                    String getB() { return "B"; }
                                    void testThing(String one, String two) {}
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.*;

                                class MyTest {

                                    String b2,b3, b4, b5, b6, b7, b8, b9, b10, b11, b12, b13, b14, b15;

                                    @Test
                                    void test() {
                                        getA();
                                        String b = getB();
                                        String b1 = getB();
                                        String b17 = getB();
                                        String b16 = getB();
                                        String b18 = getB();
                                        assertThrows(Exception.class, () ->
                                            testThing(b16, b18));
                                    }

                                    String getA() { return "A"; }
                                    String getB() { return "B"; }
                                    void testThing(String one, String two) {}
                                }
                                """
                )
        );
    }

    @Test
    void duplicateVariableNames() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.*;

                                class MyTest {

                                    @Test
                                    void test() {
                                        assertThrows(Exception.class, () -> {
                                            getA();
                                            testThing(getB(), getB(), getB(), getB());
                                        });
                                    }

                                    String getA() { return "A"; }
                                    String getB() { return "B"; }
                                    void testThing(String one, String two, String three, String four) {}
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.*;

                                class MyTest {

                                    @Test
                                    void test() {
                                        getA();
                                        String b = getB();
                                        String b1 = getB();
                                        String b2 = getB();
                                        String b3 = getB();
                                        assertThrows(Exception.class, () ->
                                            testThing(b, b1, b2, b3));
                                    }

                                    String getA() { return "A"; }
                                    String getB() { return "B"; }
                                    void testThing(String one, String two, String three, String four) {}
                                }
                                """
                )
        );
    }

    @Test
    void lambdaWithSingleStatementStillExtractsVariable() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.*;

                                class MyTest {

                                    @Test
                                    void test() {
                                        assertThrows(Exception.class, () -> {
                                            testThing(getA());
                                        });
                                    }

                                    String getA() { return "A"; }
                                    void testThing(String one) {}
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.*;

                                class MyTest {

                                    @Test
                                    void test() {
                                        String a = getA();
                                        assertThrows(Exception.class, () ->
                                            testThing(a));
                                    }

                                    String getA() { return "A"; }
                                    void testThing(String one) {}
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/858")
    @Test
    void lastStatementWithLambdaArguments() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "junit-jupiter-api-5", "assertj-core-3")),
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.assertj.core.api.Assertions.assertThat;
                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {

                                    @Test
                                    void test() {
                                        assertThrows(Exception.class, () -> {
                                            doA();
                                            assertThat(getB()).satisfies(
                                                arg -> assertThat(arg).isNotNull(),
                                                arg -> assertThat(arg).isEqualTo("expected")
                                            );
                                        });
                                    }

                                    void doA() {}
                                    String getB() { return "B"; }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.assertj.core.api.Assertions.assertThat;
                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {

                                    @Test
                                    void test() {
                                        doA();
                                        assertThrows(Exception.class, () ->
                                            assertThat(getB()).satisfies(
                                                arg -> assertThat(arg).isNotNull(),
                                                arg -> assertThat(arg).isEqualTo("expected")
                                            ));
                                    }

                                    void doA() {}
                                    String getB() { return "B"; }
                                }
                                """
                )
        );
    }

    @Test
    void lastStatementWithStaticFactoryMethodArguments() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import java.util.Map;
                                import java.util.Set;
                                import java.util.List;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {

                                    @Test
                                    void test() {
                                        assertThrows(Exception.class, () -> {
                                            doA();
                                            testThing(Map.of(), List.of(), Set.of("value"));
                                        });
                                    }

                                    void doA() {}
                                    void testThing(Map<String, String> map, List<String> list, Set<String> set) {}
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import java.util.Map;
                                import java.util.Set;
                                import java.util.List;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {

                                    @Test
                                    void test() {
                                        doA();
                                        Map<String, String> map = Map.of();
                                        List<String> list = List.of();
                                        Set<String> set = Set.of("value");
                                        assertThrows(Exception.class, () ->
                                            testThing(map, list, set));
                                    }

                                    void doA() {}
                                    void testThing(Map<String, String> map, List<String> list, Set<String> set) {}
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/867")
    @Test
    void lastStatementWithFieldAccessArgument() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {

                                    static final String HANDLE_FINISHED = "handle_finished";

                                    @Test
                                    void test() {
                                        assertThrows(Exception.class, () -> {
                                            doA();
                                            doB(MyTest.HANDLE_FINISHED);
                                        });
                                    }

                                    void doA() {}
                                    void doB(String arg) {}
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {

                                    static final String HANDLE_FINISHED = "handle_finished";

                                    @Test
                                    void test() {
                                        doA();
                                        assertThrows(Exception.class, () ->
                                            doB(MyTest.HANDLE_FINISHED));
                                    }

                                    void doA() {}
                                    void doB(String arg) {}
                                }
                                """
                )
        );
    }

    @Test
    void lastStatementArgumentWithUnattributedTypeIsLeftInline() {
        // A freshly-migrated `assertThrows` lambda (e.g. from `@Test(expected = ...)`) can carry arguments whose type
        // is not attributed yet; those must be left inline rather than crashing while rendering a variable declaration
        rewriteRun(
                // The input deliberately uses variables of an unknown type (`unknownA`, `unknownB`).
                spec -> spec.typeValidationOptions(TypeValidation.builder().identifiers(false).build()),
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {
                                    @Test
                                    void test() {
                                        assertThrows(RuntimeException.class, () -> {
                                            setup();
                                            consume(unknownA + unknownB);
                                        });
                                    }
                                    void setup() {}
                                    void consume(Object o) {}
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {
                                    @Test
                                    void test() {
                                        setup();
                                        assertThrows(RuntimeException.class, () ->
                                            consume(unknownA + unknownB));
                                    }
                                    void setup() {}
                                    void consume(Object o) {}
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite/issues/7082")
    @Test
    void lastStatementWithTypeCastArgument() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {

                                    @Test
                                    void test() throws Exception {
                                        assertThrows(AssertionError.class, () -> {
                                            java.lang.reflect.Constructor<MyTest> constructor = MyTest.class.getDeclaredConstructor();
                                            constructor.setAccessible(true);
                                            constructor.newInstance((Object[]) null);
                                        });
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {

                                    @Test
                                    void test() throws Exception {
                                        java.lang.reflect.Constructor<MyTest> constructor = MyTest.class.getDeclaredConstructor();
                                        constructor.setAccessible(true);
                                        assertThrows(AssertionError.class, () ->
                                            constructor.newInstance((Object[]) null));
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void argumentWithAnonymousClassTypeIsLeftInline() {
        // An anonymous (or local) class type renders to an invalid variable declaration (e.g. `MyTest.1 x = ...`);
        // the argument must be left inline rather than crashing while extracting preceding variables.
        rewriteRun(
                //language=java
                java(
                        """
                                import java.util.concurrent.Callable;
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {
                                    @Test
                                    void test() {
                                        assertThrows(RuntimeException.class, () -> {
                                            setup();
                                            consume(new Callable<String>() {
                                                @Override
                                                public String call() {
                                                    return "x";
                                                }
                                            });
                                        });
                                    }
                                    void setup() {}
                                    void consume(Object o) {}
                                }
                                """,
                        """
                                import java.util.concurrent.Callable;
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertThrows;

                                class MyTest {
                                    @Test
                                    void test() {
                                        setup();
                                        assertThrows(RuntimeException.class, () ->
                                            consume(new Callable<String>() {
                                                @Override
                                                public String call() {
                                                    return "x";
                                                }
                                            }));
                                    }
                                    void setup() {}
                                    void consume(Object o) {}
                                }
                                """
                )
        );
    }

    @Test
    void argumentDeclaringExpectedExceptionStaysInline() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.io.IOException;
                                import java.io.UnsupportedEncodingException;
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.*;

                                class MyTest {
                                    @Test
                                    void test() {
                                        assertThrows(UnsupportedEncodingException.class, () -> {
                                            String probe = "A string";
                                            assertArrayEquals(probe.getBytes(), decode(probe.getBytes(), "junk").getBytes());
                                        });
                                    }
                                    static String decode(byte[] bytes, String encoding) throws IOException {
                                        return new String(bytes, encoding);
                                    }
                                }
                                """,
                        """
                                import java.io.IOException;
                                import java.io.UnsupportedEncodingException;
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.*;

                                class MyTest {
                                    @Test
                                    void test() {
                                        String probe = "A string";
                                        byte[] bytes = probe.getBytes();
                                        assertThrows(UnsupportedEncodingException.class, () ->
                                            assertArrayEquals(bytes, decode(probe.getBytes(), "junk").getBytes()));
                                    }
                                    static String decode(byte[] bytes, String encoding) throws IOException {
                                        return new String(bytes, encoding);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void argumentDeclaringUnhandledCheckedExceptionStaysInline() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.io.IOException;
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.*;

                                class MyTest {
                                    @Test
                                    void test() {
                                        assertThrows(IllegalArgumentException.class, () -> {
                                            testThing(read(), getA());
                                        });
                                    }
                                    String read() throws IOException { return ""; }
                                    String getA() { return "A"; }
                                    void testThing(String one, String two) {}
                                }
                                """,
                        """
                                import java.io.IOException;
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.*;

                                class MyTest {
                                    @Test
                                    void test() {
                                        String a = getA();
                                        assertThrows(IllegalArgumentException.class, () ->
                                            testThing(read(), a));
                                    }
                                    String read() throws IOException { return ""; }
                                    String getA() { return "A"; }
                                    void testThing(String one, String two) {}
                                }
                                """
                )
        );
    }

    @Test
    void argumentDeclaringCheckedExceptionHandledByTestMethodIsExtracted() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.io.IOException;
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.*;

                                class MyTest {
                                    @Test
                                    void test() throws Exception {
                                        assertThrows(IllegalArgumentException.class, () -> {
                                            testThing(read());
                                        });
                                    }
                                    String read() throws IOException { return ""; }
                                    void testThing(String one) {}
                                }
                                """,
                        """
                                import java.io.IOException;
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.*;

                                class MyTest {
                                    @Test
                                    void test() throws Exception {
                                        String read = read();
                                        assertThrows(IllegalArgumentException.class, () ->
                                            testThing(read));
                                    }
                                    String read() throws IOException { return ""; }
                                    void testThing(String one) {}
                                }
                                """
                )
        );
    }

    @Test
    void unrelatedBlockLambdaIsKept() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.*;

                                class MyTest {
                                    @Test
                                    void test() {
                                        Runnable runnable = () -> {
                                            foo();
                                        };
                                        assertThrows(RuntimeException.class, () -> {
                                            foo();
                                            runnable.run();
                                        });
                                    }
                                    void foo() {}
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.*;

                                class MyTest {
                                    @Test
                                    void test() {
                                        Runnable runnable = () -> {
                                            foo();
                                        };
                                        foo();
                                        assertThrows(RuntimeException.class, () ->
                                            runnable.run());
                                    }
                                    void foo() {}
                                }
                                """
                )
        );
    }

    @Nested
    class NoChange {

        @Test
        void kotlinReifiedAssertThrowsIsNotChanged() {
            rewriteRun(
                    //language=kotlin
                    kotlin(
                            """
                                    import org.junit.jupiter.api.assertThrows

                                    class MyTest {
                                        fun test() {
                                            assertThrows<IllegalArgumentException> {
                                                foo()
                                                bar(baz())
                                            }
                                        }
                                        fun foo() {}
                                        fun bar(s: String) {}
                                        fun baz(): String = ""
                                    }
                                    """
                    )
            );
        }

        @Test
        void leadingStatementsStayInLambdaWhereAnotherArgumentReadsAFieldOfTheirName() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.junit.jupiter.api.Assertions.assertThrows;

                                    class MyTest {
                                        String message = "boom";

                                        @Test
                                        void test() {
                                            assertThrows(IllegalStateException.class, () -> {
                                                String message = "x";
                                                check(message);
                                            }, message);
                                        }
                                        void check(String s) {}
                                    }
                                    """
                    )
            );
        }

        @Test
        void makeNoChangesAsOneLine() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.junit.jupiter.api.Assertions.assertEquals;
                                    import static org.junit.jupiter.api.Assertions.assertThrows;

                                    class MyTest {

                                        @Test
                                        public void test() {
                                            IllegalArgumentException exception = assertThrows(IllegalArgumentException.class, () -> foo());
                                            assertEquals("Error message", exception.getMessage());
                                        }
                                        void foo() {
                                        }
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/618")
        @Test
        void bodyNull() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.junit.jupiter.api.Assertions.*;

                                    class MyTest {

                                        @Test
                                        void test() {
                                            assertThrows(IllegalStateException.class, () -> System.out.println("foo"));
                                        }

                                        interface InnerInterface {
                                            String createParser(String input);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void leadingStatementDeclaringExpectedExceptionIsNotChanged() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import java.io.IOException;
                                    import org.junit.jupiter.api.Test;

                                    import static org.junit.jupiter.api.Assertions.*;

                                    class MyTest {
                                        @Test
                                        void test() throws IOException {
                                            assertThrows(IOException.class, () -> {
                                                read();
                                                close();
                                            });
                                        }
                                        void read() throws IOException {}
                                        void close() {}
                                    }
                                    """
                    )
            );
        }

        @Test
        void emptyLambdaIsNotChanged() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.junit.jupiter.api.Assertions.*;

                                    class MyTest {
                                        @Test
                                        void test() {
                                            assertThrows(RuntimeException.class, () -> {});
                                        }
                                    }
                                    """
                    )
            );
        }
    }
}
