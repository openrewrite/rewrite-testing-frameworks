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

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledForJreRange;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.kotlin.KotlinParser;
import org.openrewrite.test.RecipeQualityValidation;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.TypeValidation;

import static org.junit.jupiter.api.condition.JRE.JAVA_25;
import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.kotlin.Assertions.kotlin;

class MockitoWhenOnStaticToMockStaticTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .recipe(new MockitoWhenOnStaticToMockStatic())
                .parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(),
                                "junit-4",
                                "junit-jupiter-api-5",
                                "mockito-core-3.12",
                                "mockito-junit-jupiter-3.12",
                                "testng"
                        )
                        //language=java
                        .dependsOn(
                                """
                                        package org.example;
                                        public class A {
                                            public static Integer getNumber() {
                                                return 42;
                                            }
                                        }
                                        """,
                                """
                                        package org.example;
                                        public class B {
                                            public static String getString() {
                                                return "";
                                            }
                                            public String getStringNonStatic() {
                                                return "non-static";
                                            }
                                        }
                                        """
                        ))
                .parser(KotlinParser.builder()
                        .classpathFromResources(new InMemoryExecutionContext(),
                                "junit-jupiter-api-5",
                                "mockito-core-5"
                        ))
                // `A` is declared in another file, which the recipe's template parser cannot see, so the `A` and `mockA1` identifiers
                // it writes have no type. Fixing it needs the recipe to stub the mocked class.
                .recipeQualityValidation(RecipeQualityValidation.all().types(TypeValidation.all().identifiers(false)));
    }

    @DocumentExample
    @Test
    void shouldRefactorMockito_When() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.example.A;

                                import static org.junit.Assert.assertEquals;
                                import static org.mockito.Mockito.*;

                                class Test {
                                    void test() {
                                        System.out.println("some statement");
                                        when(A.getNumber()).thenReturn(-1);
                                        assertEquals(A.getNumber(), -1);
                                    }
                                }
                                """,
                        """
                                import org.example.A;
                                import org.mockito.MockedStatic;

                                import static org.junit.Assert.assertEquals;
                                import static org.mockito.Mockito.*;

                                class Test {
                                    void test() {
                                        System.out.println("some statement");
                                        try (MockedStatic<A> mockA1 = mockStatic(A.class)) {
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void namesStartOverInEachFile() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.example.A;

                                import static org.mockito.Mockito.*;

                                class Test1 {
                                    void test() {
                                        when(A.getNumber()).thenReturn(-1);
                                    }
                                }
                                """,
                        """
                                import org.example.A;
                                import org.mockito.MockedStatic;

                                import static org.mockito.Mockito.*;

                                class Test1 {
                                    void test() {
                                        try (MockedStatic<A> mockA1 = mockStatic(A.class)) {
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                        }
                                    }
                                }
                                """
                ),
                //language=java
                java(
                        """
                                import org.example.A;

                                import static org.mockito.Mockito.*;

                                class Test2 {
                                    void test() {
                                        when(A.getNumber()).thenReturn(-1);
                                    }
                                }
                                """,
                        """
                                import org.example.A;
                                import org.mockito.MockedStatic;

                                import static org.mockito.Mockito.*;

                                class Test2 {
                                    void test() {
                                        try (MockedStatic<A> mockA1 = mockStatic(A.class)) {
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void shouldMockNestedClassRatherThanItsOuterClass() {
        //language=java
        rewriteRun(
                java(
                        """
                                package org.example;
                                public class Outer {
                                    public static class Inner {
                                        public static Integer value() {
                                            return 1;
                                        }
                                    }
                                }
                                """
                ),
                java(
                        """
                                import org.example.Outer;
                                import static org.mockito.Mockito.*;

                                class Test {
                                    void test() {
                                        when(Outer.Inner.value()).thenReturn(2);
                                    }
                                }
                                """,
                        """
                                import org.example.Outer;
                                import org.mockito.MockedStatic;

                                import static org.mockito.Mockito.*;

                                class Test {
                                    void test() {
                                        try (MockedStatic<Outer.Inner> mockOuter_Inner1 = mockStatic(Outer.Inner.class)) {
                                            mockOuter_Inner1.when(() -> Outer.Inner.value()).thenReturn(2);
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void shouldMockNestedClassInBefore() {
        //language=java
        rewriteRun(
                java(
                        """
                                package org.example;
                                public class Outer {
                                    public static class Inner {
                                        public static Integer value() {
                                            return 1;
                                        }
                                    }
                                }
                                """
                ),
                java(
                        """
                                import org.example.Outer;
                                import org.junit.jupiter.api.BeforeEach;
                                import static org.mockito.Mockito.*;

                                class Test {
                                    @BeforeEach
                                    void setUp() {
                                        when(Outer.Inner.value()).thenReturn(2);
                                    }
                                }
                                """,
                        """
                                import org.example.Outer;
                                import org.junit.jupiter.api.AfterEach;
                                import org.junit.jupiter.api.BeforeEach;
                                import org.mockito.MockedStatic;

                                import static org.mockito.Mockito.*;

                                class Test {
                                    private MockedStatic<Outer.Inner> mockOuter_Inner1;

                                    @BeforeEach
                                    void setUp() {
                                        mockOuter_Inner1 = mockStatic(Outer.Inner.class);
                                        mockOuter_Inner1.when(() -> Outer.Inner.value()).thenReturn(2);
                                    }

                                    @AfterEach
                                    public void tearDown() {
                                        mockOuter_Inner1.close();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void shouldOptForUsageOfMockedStatic_WhenAlreadyScopedInside() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.example.A;
                                import org.example.B;
                                import org.mockito.MockedStatic;

                                import static org.junit.Assert.assertEquals;
                                import static org.mockito.Mockito.*;

                                class Test {
                                    void test() {
                                        try (MockedStatic<A> mockA = mockStatic(A.class)) {
                                            try (MockedStatic<B> mockB = mockStatic(B.class)) {
                                                when(A.getNumber()).thenReturn(-1);
                                                when(B.getString()).thenReturn("hi there");
                                                assertEquals(A.getNumber(), -1);
                                                assertEquals(B.getString(), "hi there");
                                            }
                                        }
                                    }
                                }
                                """,
                        """
                                import org.example.A;
                                import org.example.B;
                                import org.mockito.MockedStatic;

                                import static org.junit.Assert.assertEquals;
                                import static org.mockito.Mockito.*;

                                class Test {
                                    void test() {
                                        try (MockedStatic<A> mockA = mockStatic(A.class)) {
                                            try (MockedStatic<B> mockB = mockStatic(B.class)) {
                                                mockA.when(() -> A.getNumber()).thenReturn(-1);
                                                mockB.when(() -> B.getString()).thenReturn("hi there");
                                                assertEquals(A.getNumber(), -1);
                                                assertEquals(B.getString(), "hi there");
                                            }
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @EnabledForJreRange(min = JAVA_25)
    @Test
    void shouldRenameUnnamedVariableWhenReusingWrappingMockedStatic() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.example.A;
                                import org.mockito.Mockito;
                                import org.mockito.MockedStatic;

                                import static org.junit.Assert.assertEquals;
                                import static org.mockito.Mockito.when;

                                class Test {
                                    void test() {
                                        try (var _ = Mockito.mockStatic(A.class)) {
                                            when(A.getNumber()).thenReturn(-1);
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                }
                                """,
                        """
                                import org.example.A;
                                import org.mockito.Mockito;
                                import org.mockito.MockedStatic;

                                import static org.junit.Assert.assertEquals;
                                import static org.mockito.Mockito.when;

                                class Test {
                                    void test() {
                                        try (var mockA1 = Mockito.mockStatic(A.class)) {
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @EnabledForJreRange(min = JAVA_25)
    @Test
    void renamedUnnamedVariableAvoidsANameDeclaredOutsideTheStubbingBlock() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.example.A;
                                import org.mockito.Mockito;
                                import org.mockito.MockedStatic;

                                import static org.mockito.Mockito.when;

                                class Test {
                                    void test(boolean flag) {
                                        try (var _ = Mockito.mockStatic(A.class)) {
                                            if (flag) {
                                                when(A.getNumber()).thenReturn(-1);
                                            }
                                            String mockA1 = "local";
                                        }
                                    }
                                }
                                """,
                        """
                                import org.example.A;
                                import org.mockito.Mockito;
                                import org.mockito.MockedStatic;

                                import static org.mockito.Mockito.when;

                                class Test {
                                    void test(boolean flag) {
                                        try (var mockA2 = Mockito.mockStatic(A.class)) {
                                            if (flag) {
                                                mockA2.when(() -> A.getNumber()).thenReturn(-1);
                                            }
                                            String mockA1 = "local";
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @EnabledForJreRange(min = JAVA_25)
    @Test
    void shouldRenameMultipleUnnamedVariablesIndividually() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.example.A;
                                import org.example.B;
                                import org.mockito.Mockito;
                                import org.mockito.MockedStatic;

                                import static org.junit.Assert.assertEquals;
                                import static org.mockito.Mockito.when;

                                class Test {
                                    void test() {
                                        try (var _ = Mockito.mockStatic(A.class)) {
                                            try (var _ = Mockito.mockStatic(B.class)) {
                                                when(A.getNumber()).thenReturn(-1);
                                                when(B.getString()).thenReturn("hi there");
                                                assertEquals(A.getNumber(), -1);
                                                assertEquals(B.getString(), "hi there");
                                            }
                                        }
                                    }
                                }
                                """,
                        """
                                import org.example.A;
                                import org.example.B;
                                import org.mockito.Mockito;
                                import org.mockito.MockedStatic;

                                import static org.junit.Assert.assertEquals;
                                import static org.mockito.Mockito.when;

                                class Test {
                                    void test() {
                                        try (var mockA1 = Mockito.mockStatic(A.class)) {
                                            try (var mockB1 = Mockito.mockStatic(B.class)) {
                                                mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                                mockB1.when(() -> B.getString()).thenReturn("hi there");
                                                assertEquals(A.getNumber(), -1);
                                                assertEquals(B.getString(), "hi there");
                                            }
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void doNotConvertIfScopeOfChangeWouldHaveToBeBroadened() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.example.B;
                                import org.mockito.MockedConstruction;
                                import org.mockito.MockedStatic;

                                import static org.mockito.Mockito.*;

                                class Test {
                                    void method() {
                                        // Would have to be changed starting here
                                        try (MockedConstruction<B> bMockConstruction = mockConstruction(B.class,
                                            (mock, context) -> {
                                                // Rather than just here
                                                when(mock.getString()).thenReturn("first");
                                            }
                                        )) {
                                            // Nothing here
                                        }
                                        // Doesn't require a change
                                        try (MockedConstruction<B> bMockConstruction = mockConstruction(B.class,
                                            (mock, context) -> {
                                                when(mock.getStringNonStatic()).thenReturn("second");
                                            }
                                        )) {
                                            // Nothing here
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void shouldHandleMultipleStaticMocksAndNestedStatements() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.example.A;

                                import static org.junit.Assert.assertEquals;
                                import static org.mockito.Mockito.*;

                                class Test {
                                    void test() {
                                        when(A.getNumber()).thenReturn(-1);
                                        assertEquals(A.getNumber(), -1);

                                        when(A.getNumber()).thenReturn(-2);
                                        assertEquals(A.getNumber(), -2);

                                        if (true) {
                                            when(A.getNumber()).thenReturn(-3);
                                            assertEquals(A.getNumber(), -3);

                                            when(A.getNumber()).thenReturn(-4);
                                            assertEquals(A.getNumber(), -4);
                                        }

                                        assertEquals(A.getNumber(), -2);
                                    }
                                }
                                """,
                        """
                                import org.example.A;
                                import org.mockito.MockedStatic;

                                import static org.junit.Assert.assertEquals;
                                import static org.mockito.Mockito.*;

                                class Test {
                                    void test() {
                                        try (MockedStatic<A> mockA1 = mockStatic(A.class)) {
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                            assertEquals(A.getNumber(), -1);

                                            mockA1.when(() -> A.getNumber()).thenReturn(-2);
                                            assertEquals(A.getNumber(), -2);

                                            if (true) {
                                                mockA1.when(() -> A.getNumber()).thenReturn(-3);
                                                assertEquals(A.getNumber(), -3);

                                                mockA1.when(() -> A.getNumber()).thenReturn(-4);
                                                assertEquals(A.getNumber(), -4);
                                            }

                                            assertEquals(A.getNumber(), -2);
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void nestedMockAvoidsANameDeclaredLaterInItsBlock() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.example.A;
                                import org.example.B;

                                import static org.mockito.Mockito.*;

                                class Test {
                                    void test() {
                                        when(A.getNumber()).thenReturn(-1);
                                        when(B.getString()).thenReturn("hi");
                                        String mockB1 = B.getString();
                                    }
                                }
                                """,
                        """
                                import org.example.A;
                                import org.example.B;
                                import org.mockito.MockedStatic;

                                import static org.mockito.Mockito.*;

                                class Test {
                                    void test() {
                                        try (MockedStatic<A> mockA1 = mockStatic(A.class)) {
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                            try (MockedStatic<B> mockB2 = mockStatic(B.class)) {
                                                mockB2.when(() -> B.getString()).thenReturn("hi");
                                                String mockB1 = B.getString();
                                            }
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void shouldShareSingleMockedStaticForConsecutiveStubbingsOfSameClass() {
        // https://github.com/openrewrite/rewrite-testing-frameworks/issues/1004
        rewriteRun(
                //language=java
                java(
                        """
                                import org.example.A;

                                import static org.mockito.Mockito.when;

                                class Test {
                                    void test() {
                                        when(A.getNumber()).thenReturn(1);
                                        when(A.getNumber()).thenReturn(2);
                                    }
                                }
                                """,
                        """
                                import org.example.A;
                                import org.mockito.MockedStatic;

                                import static org.mockito.Mockito.mockStatic;
                                import static org.mockito.Mockito.when;

                                class Test {
                                    void test() {
                                        try (MockedStatic<A> mockA1 = mockStatic(A.class)) {
                                            mockA1.when(() -> A.getNumber()).thenReturn(1);
                                            mockA1.when(() -> A.getNumber()).thenReturn(2);
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void handlesNamingAfterMethodSafely() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.example.A;
                                import org.junit.Before;

                                import static org.junit.Assert.assertEquals;
                                import static org.mockito.Mockito.*;

                                class Test {
                                    @Before
                                    public void setUp() {
                                        when(A.getNumber()).thenReturn(-1);
                                    }

                                    void tearDown() {
                                        assertEquals(A.getNumber(), -1);
                                    }
                                }
                                """,
                        """
                                import org.example.A;
                                import org.junit.After;
                                import org.junit.Before;
                                import org.mockito.MockedStatic;

                                import static org.junit.Assert.assertEquals;
                                import static org.mockito.Mockito.*;

                                class Test {
                                    private MockedStatic<A> mockA1;

                                    @Before
                                    public void setUp() {
                                        mockA1 = mockStatic(A.class);
                                        mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                    }

                                    @After
                                    public void tearDown1() {
                                        mockA1.close();
                                    }

                                    void tearDown() {
                                        assertEquals(A.getNumber(), -1);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void retainsThenAnswer() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.example.A;

                                import static org.mockito.Mockito.*;

                                class Test {
                                    void test() {
                                        when(A.getNumber()).thenAnswer(invocation -> -1);
                                    }
                                }
                                """,
                        """
                                import org.example.A;
                                import org.mockito.MockedStatic;

                                import static org.mockito.Mockito.*;

                                class Test {
                                    void test() {
                                        try (MockedStatic<A> mockA1 = mockStatic(A.class)) {
                                            mockA1.when(() -> A.getNumber()).thenAnswer(invocation -> -1);
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void retainsThenThrow() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.example.A;

                                import static org.mockito.Mockito.*;

                                class Test {
                                    void test() {
                                        when(A.getNumber()).thenThrow(new IllegalStateException());
                                    }
                                }
                                """,
                        """
                                import org.example.A;
                                import org.mockito.MockedStatic;

                                import static org.mockito.Mockito.*;

                                class Test {
                                    void test() {
                                        try (MockedStatic<A> mockA1 = mockStatic(A.class)) {
                                            mockA1.when(() -> A.getNumber()).thenThrow(new IllegalStateException());
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void retainsAllConsecutiveReturnValues() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.example.A;

                                import static org.mockito.Mockito.*;

                                class Test {
                                    void test() {
                                        when(A.getNumber()).thenReturn(-1, -2, -3);
                                    }
                                }
                                """,
                        """
                                import org.example.A;
                                import org.mockito.MockedStatic;

                                import static org.mockito.Mockito.*;

                                class Test {
                                    void test() {
                                        try (MockedStatic<A> mockA1 = mockStatic(A.class)) {
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1, -2, -3);
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void retainsThenCallRealMethodWithoutArguments() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.example.A;

                                import static org.mockito.Mockito.*;

                                class Test {
                                    void test() {
                                        when(A.getNumber()).thenCallRealMethod();
                                    }
                                }
                                """,
                        """
                                import org.example.A;
                                import org.mockito.MockedStatic;

                                import static org.mockito.Mockito.*;

                                class Test {
                                    void test() {
                                        try (MockedStatic<A> mockA1 = mockStatic(A.class)) {
                                            mockA1.when(() -> A.getNumber()).thenCallRealMethod();
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void retainsStubbingMethodWhenReusingMockedStatic() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.example.A;

                                import static org.mockito.Mockito.*;

                                class Test {
                                    void test() {
                                        when(A.getNumber()).thenReturn(-1);
                                        when(A.getNumber()).thenThrow(new IllegalStateException());
                                    }
                                }
                                """,
                        """
                                import org.example.A;
                                import org.mockito.MockedStatic;

                                import static org.mockito.Mockito.*;

                                class Test {
                                    void test() {
                                        try (MockedStatic<A> mockA1 = mockStatic(A.class)) {
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                            mockA1.when(() -> A.getNumber()).thenThrow(new IllegalStateException());
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void importsClassOfStaticallyImportedMethod() {
        rewriteRun(
                //language=java
                java(
                        """
                                import static org.example.A.getNumber;
                                import static org.mockito.Mockito.*;

                                class Test {
                                    void test() {
                                        when(getNumber()).thenReturn(-1);
                                    }
                                }
                                """,
                        """
                                import org.example.A;
                                import org.mockito.MockedStatic;

                                import static org.example.A.getNumber;
                                import static org.mockito.Mockito.*;

                                class Test {
                                    void test() {
                                        try (MockedStatic<A> mockA1 = mockStatic(A.class)) {
                                            mockA1.when(() -> getNumber()).thenReturn(-1);
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void importsClassOfStaticallyImportedMethodStubbedInBefore() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.Before;

                                import static org.example.A.getNumber;
                                import static org.mockito.Mockito.*;

                                class Test {
                                    @Before
                                    public void setUp() {
                                        when(getNumber()).thenReturn(-1);
                                    }
                                }
                                """,
                        """
                                import org.example.A;
                                import org.junit.After;
                                import org.junit.Before;
                                import org.mockito.MockedStatic;

                                import static org.example.A.getNumber;
                                import static org.mockito.Mockito.*;

                                class Test {
                                    private MockedStatic<A> mockA1;

                                    @Before
                                    public void setUp() {
                                        mockA1 = mockStatic(A.class);
                                        mockA1.when(() -> getNumber()).thenReturn(-1);
                                    }

                                    @After
                                    public void tearDown() {
                                        mockA1.close();
                                    }
                                }
                                """
                )
        );
    }

    @Nested
    class UsingJunit4 {
        @Test
        void handlesStaticMocks_inBefore() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.example.A;
                                    import org.junit.Before;

                                    import static org.junit.Assert.assertEquals;
                                    import static org.mockito.Mockito.*;

                                    class Test {
                                        @Before
                                        public void setUp() {
                                            when(A.getNumber()).thenReturn(-1);
                                        }

                                        void test1() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """,
                            """
                                    import org.example.A;
                                    import org.junit.After;
                                    import org.junit.Before;
                                    import org.mockito.MockedStatic;

                                    import static org.junit.Assert.assertEquals;
                                    import static org.mockito.Mockito.*;

                                    class Test {
                                        private MockedStatic<A> mockA1;

                                        @Before
                                        public void setUp() {
                                            mockA1 = mockStatic(A.class);
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                        }

                                        @After
                                        public void tearDown() {
                                            mockA1.close();
                                        }

                                        void test1() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void handlesStaticMocks_inBefore_withExistingAfter() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.example.A;
                                    import org.junit.Before;
                                    import org.junit.After;

                                    import static org.mockito.Mockito.*;
                                    import static org.junit.Assert.assertEquals;

                                    class Test {
                                        @Before
                                        public void setUp() {
                                            when(A.getNumber()).thenReturn(-1);
                                        }

                                        @After
                                        public void tearDown() {
                                            System.out.println("some statement");
                                        }

                                        void test() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """,
                            """
                                    import org.example.A;
                                    import org.junit.Before;
                                    import org.mockito.MockedStatic;
                                    import org.junit.After;

                                    import static org.mockito.Mockito.*;
                                    import static org.junit.Assert.assertEquals;

                                    class Test {
                                        private MockedStatic<A> mockA1;

                                        @Before
                                        public void setUp() {
                                            mockA1 = mockStatic(A.class);
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                        }

                                        @After
                                        public void tearDown() {
                                            System.out.println("some statement");
                                            mockA1.close();
                                        }

                                        void test() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void fieldAvoidsANameTheAfterMethodDeclares() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.example.A;
                                    import org.junit.Before;
                                    import org.junit.After;

                                    import static org.mockito.Mockito.*;

                                    class Test {
                                        @Before
                                        public void setUp() {
                                            when(A.getNumber()).thenReturn(-1);
                                        }

                                        @After
                                        public void tearDown() {
                                            String mockA1 = "local";
                                            System.out.println(mockA1);
                                        }
                                    }
                                    """,
                            """
                                    import org.example.A;
                                    import org.junit.Before;
                                    import org.mockito.MockedStatic;
                                    import org.junit.After;

                                    import static org.mockito.Mockito.*;

                                    class Test {
                                        private MockedStatic<A> mockA2;

                                        @Before
                                        public void setUp() {
                                            mockA2 = mockStatic(A.class);
                                            mockA2.when(() -> A.getNumber()).thenReturn(-1);
                                        }

                                        @After
                                        public void tearDown() {
                                            String mockA1 = "local";
                                            System.out.println(mockA1);
                                            mockA2.close();
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void handlesStaticMocks_InBeforeClass() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.example.A;
                                    import org.junit.BeforeClass;

                                    import static org.mockito.Mockito.*;
                                    import static org.junit.Assert.assertEquals;

                                    class Test {
                                        @BeforeClass
                                        public static void setUp() {
                                            when(A.getNumber()).thenReturn(-1);
                                        }

                                        void test1() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """,
                            """
                                    import org.example.A;
                                    import org.junit.AfterClass;
                                    import org.junit.BeforeClass;
                                    import org.mockito.MockedStatic;

                                    import static org.mockito.Mockito.*;
                                    import static org.junit.Assert.assertEquals;

                                    class Test {
                                        private static MockedStatic<A> mockA1;

                                        @BeforeClass
                                        public static void setUp() {
                                            mockA1 = mockStatic(A.class);
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                        }

                                        @AfterClass
                                        public static void tearDown() {
                                            mockA1.close();
                                        }

                                        void test1() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void handlesStaticMocks_inBeforeClass_withExistingAfterClass() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.example.A;
                                    import org.junit.AfterClass;
                                    import org.junit.BeforeClass;

                                    import static org.junit.Assert.assertEquals;
                                    import static org.mockito.Mockito.*;

                                    class Test {
                                        @BeforeClass
                                        public static void setUp() {
                                            when(A.getNumber()).thenReturn(-1);
                                        }

                                        @AfterClass
                                        public static void tearDown() {
                                            System.out.println("some statement");
                                        }

                                        void test() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """,
                            """
                                    import org.example.A;
                                    import org.junit.AfterClass;
                                    import org.junit.BeforeClass;
                                    import org.mockito.MockedStatic;

                                    import static org.junit.Assert.assertEquals;
                                    import static org.mockito.Mockito.*;

                                    class Test {
                                        private static MockedStatic<A> mockA1;

                                        @BeforeClass
                                        public static void setUp() {
                                            mockA1 = mockStatic(A.class);
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                        }

                                        @AfterClass
                                        public static void tearDown() {
                                            System.out.println("some statement");
                                            mockA1.close();
                                        }

                                        void test() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void usingBothBeforeClassAndAfter_attachesCloseToCorrectMethod() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.example.A;
                                    import org.junit.After;
                                    import org.junit.BeforeClass;

                                    import static org.junit.Assert.assertEquals;
                                    import static org.mockito.Mockito.*;

                                    class Test {
                                        @After
                                        public void blah() {
                                            System.out.println("some statement");
                                        }

                                        @BeforeClass
                                        public static void setUp() {
                                            when(A.getNumber()).thenReturn(-1);
                                        }

                                        void test1() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """,
                            """
                                    import org.example.A;
                                    import org.junit.After;
                                    import org.junit.AfterClass;
                                    import org.junit.BeforeClass;
                                    import org.mockito.MockedStatic;

                                    import static org.junit.Assert.assertEquals;
                                    import static org.mockito.Mockito.*;

                                    class Test {
                                        private static MockedStatic<A> mockA1;

                                        @After
                                        public void blah() {
                                            System.out.println("some statement");
                                        }

                                        @BeforeClass
                                        public static void setUp() {
                                            mockA1 = mockStatic(A.class);
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                        }

                                        @AfterClass
                                        public static void tearDown() {
                                            mockA1.close();
                                        }

                                        void test1() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void usingBothBeforeAndAfterClass_attachesCloseToCorrectMethod() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.example.A;
                                    import org.junit.AfterClass;
                                    import org.junit.Before;

                                    import static org.junit.Assert.assertEquals;
                                    import static org.mockito.Mockito.*;

                                    class Test {
                                        @AfterClass
                                        public static void blah() {
                                            System.out.println("some statement");
                                        }

                                        @Before
                                        public void setUp() {
                                            when(A.getNumber()).thenReturn(-1);
                                        }

                                        void test1() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """,
                            """
                                    import org.example.A;
                                    import org.junit.After;
                                    import org.junit.AfterClass;
                                    import org.junit.Before;
                                    import org.mockito.MockedStatic;

                                    import static org.junit.Assert.assertEquals;
                                    import static org.mockito.Mockito.*;

                                    class Test {
                                        private MockedStatic<A> mockA1;

                                        @AfterClass
                                        public static void blah() {
                                            System.out.println("some statement");
                                        }

                                        @Before
                                        public void setUp() {
                                            mockA1 = mockStatic(A.class);
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                        }

                                        @After
                                        public void tearDown() {
                                            mockA1.close();
                                        }

                                        void test1() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void usesLambda_whenStaticMockIsAssignedAlready() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.example.A;
                                    import org.junit.AfterClass;
                                    import org.junit.BeforeClass;
                                    import org.mockito.MockedStatic;

                                    import static org.junit.Assert.assertEquals;
                                    import static org.mockito.Mockito.*;

                                    class Test {
                                        private MockedStatic<String> mockedString;
                                        private MockedStatic<A> mockA1;
                                        private MockedStatic<Boolean> mockedBoolean;

                                        @BeforeClass
                                        public static void setUp() {
                                            mockA1 = mockStatic(A.class);
                                            mockedString = mockStatic(String.class);
                                            mockedBoolean = mockStatic(Boolean.class);
                                        }

                                        @AfterClass
                                        public static void tearDown() {
                                            mockA1.close();
                                            mockedString.close();
                                            mockedBoolean.close();
                                        }

                                        void test() {
                                            when(A.getNumber()).thenReturn(-1);
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """,
                            """
                                    import org.example.A;
                                    import org.junit.AfterClass;
                                    import org.junit.BeforeClass;
                                    import org.mockito.MockedStatic;

                                    import static org.junit.Assert.assertEquals;
                                    import static org.mockito.Mockito.*;

                                    class Test {
                                        private MockedStatic<String> mockedString;
                                        private MockedStatic<A> mockA1;
                                        private MockedStatic<Boolean> mockedBoolean;

                                        @BeforeClass
                                        public static void setUp() {
                                            mockA1 = mockStatic(A.class);
                                            mockedString = mockStatic(String.class);
                                            mockedBoolean = mockStatic(Boolean.class);
                                        }

                                        @AfterClass
                                        public static void tearDown() {
                                            mockA1.close();
                                            mockedString.close();
                                            mockedBoolean.close();
                                        }

                                        void test() {
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """
                    )
            );
        }
    }

    @Nested
    class UsingJunit5 {
        @Test
        void handlesStaticMocks_inBeforeEach() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.example.A;
                                    import org.junit.jupiter.api.BeforeEach;

                                    import static org.junit.jupiter.api.Assertions.assertEquals;
                                    import static org.mockito.Mockito.*;

                                    class Test {
                                        @BeforeEach
                                        public void setUp() {
                                            when(A.getNumber()).thenReturn(-1);
                                        }

                                        void test1() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """,
                            """
                                    import org.example.A;
                                    import org.junit.jupiter.api.AfterEach;
                                    import org.junit.jupiter.api.BeforeEach;
                                    import org.mockito.MockedStatic;

                                    import static org.junit.jupiter.api.Assertions.assertEquals;
                                    import static org.mockito.Mockito.*;

                                    class Test {
                                        private MockedStatic<A> mockA1;

                                        @BeforeEach
                                        public void setUp() {
                                            mockA1 = mockStatic(A.class);
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                        }

                                        @AfterEach
                                        public void tearDown() {
                                            mockA1.close();
                                        }

                                        void test1() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void retainsThenThrow_inBeforeEach() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.example.A;
                                    import org.junit.jupiter.api.BeforeEach;

                                    import static org.mockito.Mockito.*;

                                    class Test {
                                        @BeforeEach
                                        public void setUp() {
                                            when(A.getNumber()).thenThrow(new IllegalStateException());
                                        }
                                    }
                                    """,
                            """
                                    import org.example.A;
                                    import org.junit.jupiter.api.AfterEach;
                                    import org.junit.jupiter.api.BeforeEach;
                                    import org.mockito.MockedStatic;

                                    import static org.mockito.Mockito.*;

                                    class Test {
                                        private MockedStatic<A> mockA1;

                                        @BeforeEach
                                        public void setUp() {
                                            mockA1 = mockStatic(A.class);
                                            mockA1.when(() -> A.getNumber()).thenThrow(new IllegalStateException());
                                        }

                                        @AfterEach
                                        public void tearDown() {
                                            mockA1.close();
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void handlesStaticMocks_inBeforeEach_withExistingAfterEach() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.example.A;
                                    import org.junit.jupiter.api.AfterEach;
                                    import org.junit.jupiter.api.BeforeEach;

                                    import static org.junit.jupiter.api.Assertions.assertEquals;
                                    import static org.mockito.Mockito.*;

                                    class Test {
                                        @BeforeEach
                                        public void setUp() {
                                            when(A.getNumber()).thenReturn(-1);
                                        }

                                        @AfterEach
                                        public void tearDown() {
                                            System.out.println("some statement");
                                        }

                                        void test() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """,
                            """
                                    import org.example.A;
                                    import org.junit.jupiter.api.AfterEach;
                                    import org.junit.jupiter.api.BeforeEach;
                                    import org.mockito.MockedStatic;

                                    import static org.junit.jupiter.api.Assertions.assertEquals;
                                    import static org.mockito.Mockito.*;

                                    class Test {
                                        private MockedStatic<A> mockA1;

                                        @BeforeEach
                                        public void setUp() {
                                            mockA1 = mockStatic(A.class);
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                        }

                                        @AfterEach
                                        public void tearDown() {
                                            System.out.println("some statement");
                                            mockA1.close();
                                        }

                                        void test() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void handlesStaticMocks_InBeforeAll() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.example.A;
                                    import org.junit.jupiter.api.BeforeAll;

                                    import static org.junit.jupiter.api.Assertions.assertEquals;
                                    import static org.mockito.Mockito.*;

                                    class Test {
                                        @BeforeAll
                                        public static void setUp() {
                                            when(A.getNumber()).thenReturn(-1);
                                        }

                                        void test1() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """,
                            """
                                    import org.example.A;
                                    import org.junit.jupiter.api.AfterAll;
                                    import org.junit.jupiter.api.BeforeAll;
                                    import org.mockito.MockedStatic;

                                    import static org.junit.jupiter.api.Assertions.assertEquals;
                                    import static org.mockito.Mockito.*;

                                    class Test {
                                        private static MockedStatic<A> mockA1;

                                        @BeforeAll
                                        public static void setUp() {
                                            mockA1 = mockStatic(A.class);
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                        }

                                        @AfterAll
                                        public static void tearDown() {
                                            mockA1.close();
                                        }

                                        void test1() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void handlesStaticMocks_inBeforeAll_withExistingAfterAll() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.example.A;
                                    import org.junit.jupiter.api.AfterAll;
                                    import org.junit.jupiter.api.BeforeAll;

                                    import static org.junit.jupiter.api.Assertions.assertEquals;
                                    import static org.mockito.Mockito.*;

                                    class Test {
                                        @BeforeAll
                                        public static void setUp() {
                                            when(A.getNumber()).thenReturn(-1);
                                        }

                                        @AfterAll
                                        public static void tearDown() {
                                            System.out.println("some statement");
                                        }

                                        void test() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """,
                            """
                                    import org.example.A;
                                    import org.junit.jupiter.api.AfterAll;
                                    import org.junit.jupiter.api.BeforeAll;
                                    import org.mockito.MockedStatic;

                                    import static org.junit.jupiter.api.Assertions.assertEquals;
                                    import static org.mockito.Mockito.*;

                                    class Test {
                                        private static MockedStatic<A> mockA1;

                                        @BeforeAll
                                        public static void setUp() {
                                            mockA1 = mockStatic(A.class);
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                        }

                                        @AfterAll
                                        public static void tearDown() {
                                            System.out.println("some statement");
                                            mockA1.close();
                                        }

                                        void test() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void usingBothBeforeAllAndAfterEach_attachesCloseToCorrectMethod() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.example.A;
                                    import org.junit.jupiter.api.AfterEach;
                                    import org.junit.jupiter.api.BeforeAll;

                                    import static org.junit.jupiter.api.Assertions.assertEquals;
                                    import static org.mockito.Mockito.*;

                                    class Test {
                                        @AfterEach
                                        public void blah() {
                                            System.out.println("some statement");
                                        }

                                        @BeforeAll
                                        public static void setUp() {
                                            when(A.getNumber()).thenReturn(-1);
                                        }

                                        void test1() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """,
                            """
                                    import org.example.A;
                                    import org.junit.jupiter.api.AfterAll;
                                    import org.junit.jupiter.api.AfterEach;
                                    import org.junit.jupiter.api.BeforeAll;
                                    import org.mockito.MockedStatic;

                                    import static org.junit.jupiter.api.Assertions.assertEquals;
                                    import static org.mockito.Mockito.*;

                                    class Test {
                                        private static MockedStatic<A> mockA1;

                                        @AfterEach
                                        public void blah() {
                                            System.out.println("some statement");
                                        }

                                        @BeforeAll
                                        public static void setUp() {
                                            mockA1 = mockStatic(A.class);
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                        }

                                        @AfterAll
                                        public static void tearDown() {
                                            mockA1.close();
                                        }

                                        void test1() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void usingBothBeforeEachAndAfterAll_attachesCloseToCorrectMethod() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.example.A;
                                    import org.junit.jupiter.api.AfterAll;
                                    import org.junit.jupiter.api.BeforeEach;

                                    import static org.junit.jupiter.api.Assertions.assertEquals;
                                    import static org.mockito.Mockito.*;

                                    class Test {
                                        @AfterAll
                                        public static void blah() {
                                            System.out.println("some statement");
                                        }

                                        @BeforeEach
                                        public void setUp() {
                                            when(A.getNumber()).thenReturn(-1);
                                        }

                                        void test1() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """,
                            """
                                    import org.example.A;
                                    import org.junit.jupiter.api.AfterAll;
                                    import org.junit.jupiter.api.AfterEach;
                                    import org.junit.jupiter.api.BeforeEach;
                                    import org.mockito.MockedStatic;

                                    import static org.junit.jupiter.api.Assertions.assertEquals;
                                    import static org.mockito.Mockito.*;

                                    class Test {
                                        private MockedStatic<A> mockA1;

                                        @AfterAll
                                        public static void blah() {
                                            System.out.println("some statement");
                                        }

                                        @BeforeEach
                                        public void setUp() {
                                            mockA1 = mockStatic(A.class);
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                        }

                                        @AfterEach
                                        public void tearDown() {
                                            mockA1.close();
                                        }

                                        void test1() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void usesLambda_whenStaticMockIsAssignedAlready() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.example.A;
                                    import org.junit.jupiter.api.AfterAll;
                                    import org.junit.jupiter.api.BeforeAll;
                                    import org.mockito.MockedStatic;

                                    import static org.junit.jupiter.api.Assertions.assertEquals;
                                    import static org.mockito.Mockito.*;

                                    class Test {
                                        private MockedStatic<String> mockedString;
                                        private MockedStatic<A> mockA1;
                                        private MockedStatic<Boolean> mockedBoolean;

                                        @BeforeAll
                                        public static void setUp() {
                                            mockA1 = mockStatic(A.class);
                                            mockedString = mockStatic(String.class);
                                            mockedBoolean = mockStatic(Boolean.class);
                                        }

                                        @AfterAll
                                        public static void tearDown() {
                                            mockA1.close();
                                            mockedString.close();
                                            mockedBoolean.close();
                                        }

                                        void test() {
                                            when(A.getNumber()).thenReturn(-1);
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """,
                            """
                                    import org.example.A;
                                    import org.junit.jupiter.api.AfterAll;
                                    import org.junit.jupiter.api.BeforeAll;
                                    import org.mockito.MockedStatic;

                                    import static org.junit.jupiter.api.Assertions.assertEquals;
                                    import static org.mockito.Mockito.*;

                                    class Test {
                                        private MockedStatic<String> mockedString;
                                        private MockedStatic<A> mockA1;
                                        private MockedStatic<Boolean> mockedBoolean;

                                        @BeforeAll
                                        public static void setUp() {
                                            mockA1 = mockStatic(A.class);
                                            mockedString = mockStatic(String.class);
                                            mockedBoolean = mockStatic(Boolean.class);
                                        }

                                        @AfterAll
                                        public static void tearDown() {
                                            mockA1.close();
                                            mockedString.close();
                                            mockedBoolean.close();
                                        }

                                        void test() {
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """
                    )
            );
        }
    }

    @Nested
    class UsingTestng {
        @Test
        void handlesStaticMocks_inBeforeMethod() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.example.A;
                                    import org.testng.annotations.BeforeMethod;

                                    import static org.mockito.Mockito.*;
                                    import static org.testng.Assert.assertEquals;

                                    class Test {
                                        @BeforeMethod
                                        public void setUp() {
                                            when(A.getNumber()).thenReturn(-1);
                                        }

                                        void test1() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """,
                            """
                                    import org.example.A;
                                    import org.mockito.MockedStatic;
                                    import org.testng.annotations.AfterMethod;
                                    import org.testng.annotations.BeforeMethod;

                                    import static org.mockito.Mockito.*;
                                    import static org.testng.Assert.assertEquals;

                                    class Test {
                                        private MockedStatic<A> mockA1;

                                        @BeforeMethod
                                        public void setUp() {
                                            mockA1 = mockStatic(A.class);
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                        }

                                        @AfterMethod
                                        public void tearDown() {
                                            mockA1.close();
                                        }

                                        void test1() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void handlesStaticMocks_inBeforeMethod_withExistingAfter() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.example.A;
                                    import org.testng.annotations.AfterMethod;
                                    import org.testng.annotations.BeforeMethod;

                                    import static org.mockito.Mockito.*;
                                    import static org.testng.Assert.assertEquals;

                                    class Test {
                                        @BeforeMethod
                                        public void setUp() {
                                            when(A.getNumber()).thenReturn(-1);
                                        }

                                        @AfterMethod
                                        public void tearDown() {
                                            System.out.println("some statement");
                                        }

                                        void test() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """,
                            """
                                    import org.example.A;
                                    import org.mockito.MockedStatic;
                                    import org.testng.annotations.AfterMethod;
                                    import org.testng.annotations.BeforeMethod;

                                    import static org.mockito.Mockito.*;
                                    import static org.testng.Assert.assertEquals;

                                    class Test {
                                        private MockedStatic<A> mockA1;

                                        @BeforeMethod
                                        public void setUp() {
                                            mockA1 = mockStatic(A.class);
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                        }

                                        @AfterMethod
                                        public void tearDown() {
                                            System.out.println("some statement");
                                            mockA1.close();
                                        }

                                        void test() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void handlesStaticMocks_inBeforeClass() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.example.A;
                                    import org.testng.annotations.BeforeClass;

                                    import static org.mockito.Mockito.*;
                                    import static org.testng.Assert.assertEquals;

                                    class Test {
                                        @BeforeClass
                                        public static void setUp() {
                                            when(A.getNumber()).thenReturn(-1);
                                        }

                                        void test1() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """,
                            """
                                    import org.example.A;
                                    import org.mockito.MockedStatic;
                                    import org.testng.annotations.AfterClass;
                                    import org.testng.annotations.BeforeClass;

                                    import static org.mockito.Mockito.*;
                                    import static org.testng.Assert.assertEquals;

                                    class Test {
                                        private static MockedStatic<A> mockA1;

                                        @BeforeClass
                                        public static void setUp() {
                                            mockA1 = mockStatic(A.class);
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                        }

                                        @AfterClass
                                        public static void tearDown() {
                                            mockA1.close();
                                        }

                                        void test1() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """
                    )
            );
        }

        // Similar situations:
        // Existing `@BeforeMethod` and `@AfterClass`
        // Possibly something including `@BeforeTest`/`@AfterTest`, `@BeforeSuite`/`@AfterSuite`, `@BeforeGroups`/`@AfterGroups`
        @Test
        void usingBothBeforeClassAndAfterMethod_attachesCloseToCorrectMethod() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.example.A;
                                    import org.testng.annotations.AfterMethod;
                                    import org.testng.annotations.BeforeClass;

                                    import static org.mockito.Mockito.*;
                                    import static org.testng.Assert.assertEquals;

                                    class Test {
                                        @BeforeClass
                                        public static void setUp() {
                                            when(A.getNumber()).thenReturn(-1);
                                        }

                                        @AfterMethod
                                        public void blah() {
                                            System.out.println("some statement");
                                        }

                                        void test1() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """,
                            """
                                    import org.example.A;
                                    import org.mockito.MockedStatic;
                                    import org.testng.annotations.AfterClass;
                                    import org.testng.annotations.AfterMethod;
                                    import org.testng.annotations.BeforeClass;

                                    import static org.mockito.Mockito.*;
                                    import static org.testng.Assert.assertEquals;

                                    class Test {
                                        private static MockedStatic<A> mockA1;

                                        @BeforeClass
                                        public static void setUp() {
                                            mockA1 = mockStatic(A.class);
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                        }

                                        @AfterClass
                                        public static void tearDown() {
                                            mockA1.close();
                                        }

                                        @AfterMethod
                                        public void blah() {
                                            System.out.println("some statement");
                                        }

                                        void test1() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void usingBothBeforeMethodAndAfterClass_attachesCloseToCorrectMethod() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.example.A;
                                    import org.testng.annotations.AfterClass;
                                    import org.testng.annotations.BeforeMethod;

                                    import static org.mockito.Mockito.*;
                                    import static org.testng.Assert.assertEquals;

                                    class Test {
                                        @AfterClass
                                        public static void blah() {
                                            System.out.println("some statement");
                                        }

                                        @BeforeMethod
                                        public void setUp() {
                                            when(A.getNumber()).thenReturn(-1);
                                        }

                                        void test1() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """,
                            """
                                    import org.example.A;
                                    import org.mockito.MockedStatic;
                                    import org.testng.annotations.AfterClass;
                                    import org.testng.annotations.AfterMethod;
                                    import org.testng.annotations.BeforeMethod;

                                    import static org.mockito.Mockito.*;
                                    import static org.testng.Assert.assertEquals;

                                    class Test {
                                        private MockedStatic<A> mockA1;

                                        @AfterClass
                                        public static void blah() {
                                            System.out.println("some statement");
                                        }

                                        @BeforeMethod
                                        public void setUp() {
                                            mockA1 = mockStatic(A.class);
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                        }

                                        @AfterMethod
                                        public void tearDown() {
                                            mockA1.close();
                                        }

                                        void test1() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void handlesStaticMocks_inBeforeClass_withExistingAfterClass() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.example.A;
                                    import org.testng.annotations.AfterClass;
                                    import org.testng.annotations.BeforeClass;

                                    import static org.mockito.Mockito.*;
                                    import static org.testng.Assert.assertEquals;

                                    class Test {
                                        @BeforeClass
                                        public static void setUp() {
                                            when(A.getNumber()).thenReturn(-1);
                                        }

                                        @AfterClass
                                        public static void tearDown() {
                                            System.out.println("some statement");
                                        }

                                        void test() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """,
                            """
                                    import org.example.A;
                                    import org.mockito.MockedStatic;
                                    import org.testng.annotations.AfterClass;
                                    import org.testng.annotations.BeforeClass;

                                    import static org.mockito.Mockito.*;
                                    import static org.testng.Assert.assertEquals;

                                    class Test {
                                        private static MockedStatic<A> mockA1;

                                        @BeforeClass
                                        public static void setUp() {
                                            mockA1 = mockStatic(A.class);
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                        }

                                        @AfterClass
                                        public static void tearDown() {
                                            System.out.println("some statement");
                                            mockA1.close();
                                        }

                                        void test() {
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void usesLambda_whenStaticMockIsAssignedAlready() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.example.A;
                                    import org.mockito.MockedStatic;
                                    import org.testng.annotations.AfterClass;
                                    import org.testng.annotations.BeforeClass;

                                    import static org.mockito.Mockito.*;
                                    import static org.testng.Assert.assertEquals;

                                    class Test {
                                        private MockedStatic<String> mockedString;
                                        private MockedStatic<A> mockA1;
                                        private MockedStatic<Boolean> mockedBoolean;

                                        @BeforeClass
                                        public static void setUp() {
                                            mockA1 = mockStatic(A.class);
                                            mockedString = mockStatic(String.class);
                                            mockedBoolean = mockStatic(Boolean.class);
                                        }

                                        @AfterClass
                                        public static void tearDown() {
                                            mockA1.close();
                                            mockedString.close();
                                            mockedBoolean.close();
                                        }

                                        void test() {
                                            when(A.getNumber()).thenReturn(-1);
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """,
                            """
                                    import org.example.A;
                                    import org.mockito.MockedStatic;
                                    import org.testng.annotations.AfterClass;
                                    import org.testng.annotations.BeforeClass;

                                    import static org.mockito.Mockito.*;
                                    import static org.testng.Assert.assertEquals;

                                    class Test {
                                        private MockedStatic<String> mockedString;
                                        private MockedStatic<A> mockA1;
                                        private MockedStatic<Boolean> mockedBoolean;

                                        @BeforeClass
                                        public static void setUp() {
                                            mockA1 = mockStatic(A.class);
                                            mockedString = mockStatic(String.class);
                                            mockedBoolean = mockStatic(Boolean.class);
                                        }

                                        @AfterClass
                                        public static void tearDown() {
                                            mockA1.close();
                                            mockedString.close();
                                            mockedBoolean.close();
                                        }

                                        void test() {
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }
                                    """
                    )
            );
        }
    }

    @Test
    void usesLambda_whenStaticMockIsAssignedAlready_inSameBlock() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.example.A;
                                import org.mockito.MockedStatic;

                                import static org.mockito.Mockito.*;
                                import static org.junit.Assert.assertEquals;

                                class Test {
                                    void test() {
                                        MockedStatic<A> mockA1 = mockStatic(A.class);
                                        when(A.getNumber()).thenReturn(-1);
                                        assertEquals(A.getNumber(), -1);
                                        mockA1.close();
                                    }
                                }
                                """,
                        """
                                import org.example.A;
                                import org.mockito.MockedStatic;

                                import static org.mockito.Mockito.*;
                                import static org.junit.Assert.assertEquals;

                                class Test {
                                    void test() {
                                        MockedStatic<A> mockA1 = mockStatic(A.class);
                                        mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                        assertEquals(A.getNumber(), -1);
                                        mockA1.close();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void refactors_whenStaticMockIsAssignedInAnotherBlock() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.example.A;
                                import org.mockito.MockedStatic;

                                import static org.mockito.Mockito.*;
                                import static org.junit.Assert.assertEquals;

                                class Test {
                                    void test() {
                                        when(A.getNumber()).thenReturn(-1);
                                        assertEquals(A.getNumber(), -1);
                                    }

                                    void anotherTest() {
                                        MockedStatic<A> mockA1 = mockStatic(A.class);
                                        mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                        assertEquals(A.getNumber(), -1);
                                        mockA1.close();
                                    }
                                }
                                """,
                        """
                                import org.example.A;
                                import org.mockito.MockedStatic;

                                import static org.mockito.Mockito.*;
                                import static org.junit.Assert.assertEquals;

                                class Test {
                                    void test() {
                                        try (MockedStatic<A> mockA1 = mockStatic(A.class)) {
                                            mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                            assertEquals(A.getNumber(), -1);
                                        }
                                    }

                                    void anotherTest() {
                                        MockedStatic<A> mockA1 = mockStatic(A.class);
                                        mockA1.when(() -> A.getNumber()).thenReturn(-1);
                                        assertEquals(A.getNumber(), -1);
                                        mockA1.close();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void shouldNotRefactorMockito_WhenMockIsAssigned() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.example.A;
                                import org.junit.Before;
                                import org.mockito.stubbing.OngoingStubbing;
                                import static org.mockito.Mockito.*;

                                class Test {
                                    OngoingStubbing<Integer> x = null;

                                    @Before
                                    public void setUp() {
                                        x = when(A.getNumber()).thenReturn(1);
                                    }

                                    void test1() { x.thenReturn(2); }
                                    void test2() { x.thenReturn(3); }
                                }
                                """
                )
        );
    }

    @Test
    void shouldNotModifyKotlinFilesUsingMockitoWhen() {
        rewriteRun(
                //language=kotlin
                kotlin(
                        """
                                import org.junit.jupiter.api.Test
                                import org.mockito.Mockito.`when`
                                import org.mockito.Mockito.mock

                                class MyTest {
                                    @Test
                                    fun testSomething() {
                                        val mockList = mock(MutableList::class.java)
                                        `when`(mockList.size).thenReturn(100)
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void shouldRefactorKotlinMockitoWhenOnStaticMethod() {
        rewriteRun(
                spec -> spec
                        .typeValidationOptions(TypeValidation.all().methodInvocations(false)),
                //language=kotlin
                kotlin(
                        """
                                import org.junit.jupiter.api.Test
                                import org.mockito.MockedStatic
                                import org.mockito.Mockito.mock
                                import org.mockito.Mockito.mockStatic
                                import java.util.Calendar

                                class MyTest {
                                    @Test
                                    fun testStaticMethod() {
                                        val calendarMock: Calendar = mock(Calendar::class.java)
                                        mockStatic(Calendar::class.java).use { mockA1 ->
                                            mockA1.`when`<Calendar>(Calendar::getInstance).thenReturn(calendarMock)
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void shouldRewriteKotlinMockitoWhenInsideMockStaticUseWithImplicitIt() {
        rewriteRun(
                spec -> spec.recipeQualityValidation(RecipeQualityValidation.all().types(TypeValidation.all().methodInvocations(false))),
                //language=kotlin
                kotlin(
                        """
                                import org.junit.jupiter.api.Test
                                import org.mockito.Mockito.`when`
                                import org.mockito.Mockito.mock
                                import org.mockito.Mockito.mockStatic
                                import java.util.Calendar

                                class MyTest {
                                    @Test
                                    fun testStaticMethod() {
                                        val calendarMock: Calendar = mock(Calendar::class.java)
                                        mockStatic(Calendar::class.java).use {
                                            `when`(Calendar.getInstance()).thenReturn(calendarMock)
                                        }
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test
                                import org.mockito.Mockito.mock
                                import org.mockito.Mockito.mockStatic
                                import java.util.Calendar

                                class MyTest {
                                    @Test
                                    fun testStaticMethod() {
                                        val calendarMock: Calendar = mock(Calendar::class.java)
                                        mockStatic(Calendar::class.java).use {
                                            it.`when`<Calendar> { Calendar.getInstance() }.thenReturn(calendarMock)
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void shouldRewriteKotlinMockitoWhenInsideMockStaticUseWithNamedParam() {
        rewriteRun(
                spec -> spec.recipeQualityValidation(RecipeQualityValidation.all().types(TypeValidation.all().methodInvocations(false))),
                //language=kotlin
                kotlin(
                        """
                                import org.junit.jupiter.api.Test
                                import org.mockito.Mockito.`when`
                                import org.mockito.Mockito.mock
                                import org.mockito.Mockito.mockStatic
                                import java.util.Calendar

                                class MyTest {
                                    @Test
                                    fun testStaticMethod() {
                                        val calendarMock: Calendar = mock(Calendar::class.java)
                                        mockStatic(Calendar::class.java).use { mockCal ->
                                            `when`(Calendar.getInstance()).thenReturn(calendarMock)
                                        }
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test
                                import org.mockito.Mockito.mock
                                import org.mockito.Mockito.mockStatic
                                import java.util.Calendar

                                class MyTest {
                                    @Test
                                    fun testStaticMethod() {
                                        val calendarMock: Calendar = mock(Calendar::class.java)
                                        mockStatic(Calendar::class.java).use { mockCal ->
                                            mockCal.`when`<Calendar> { Calendar.getInstance() }.thenReturn(calendarMock)
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void shouldRewriteKotlinMockitoWhenWithMultipleStatementsInUseBlock() {
        rewriteRun(
                spec -> spec.recipeQualityValidation(RecipeQualityValidation.all().types(TypeValidation.all().methodInvocations(false))),
                //language=kotlin
                kotlin(
                        """
                                import org.junit.jupiter.api.Test
                                import org.mockito.Mockito.`when`
                                import org.mockito.Mockito.mock
                                import org.mockito.Mockito.mockStatic
                                import java.util.Calendar

                                class MyTest {
                                    @Test
                                    fun testStaticMethod() {
                                        val calendarMock1: Calendar = mock(Calendar::class.java)
                                        val calendarMock2: Calendar = mock(Calendar::class.java)
                                        mockStatic(Calendar::class.java).use {
                                            `when`(Calendar.getInstance()).thenReturn(calendarMock1)
                                            `when`(Calendar.getInstance()).thenReturn(calendarMock2)
                                        }
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test
                                import org.mockito.Mockito.mock
                                import org.mockito.Mockito.mockStatic
                                import java.util.Calendar

                                class MyTest {
                                    @Test
                                    fun testStaticMethod() {
                                        val calendarMock1: Calendar = mock(Calendar::class.java)
                                        val calendarMock2: Calendar = mock(Calendar::class.java)
                                        mockStatic(Calendar::class.java).use {
                                            it.`when`<Calendar> { Calendar.getInstance() }.thenReturn(calendarMock1)
                                            it.`when`<Calendar> { Calendar.getInstance() }.thenReturn(calendarMock2)
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void shouldRewriteKotlinMockitoWhenWithClassLevelMockedStaticProperty() {
        rewriteRun(
                spec -> spec.recipeQualityValidation(RecipeQualityValidation.all().types(TypeValidation.all().methodInvocations(false))),
                //language=kotlin
                kotlin(
                        """
                                import org.junit.jupiter.api.BeforeEach
                                import org.junit.jupiter.api.Test
                                import org.mockito.MockedStatic
                                import org.mockito.Mockito.`when`
                                import org.mockito.Mockito.mock
                                import org.mockito.Mockito.mockStatic
                                import java.util.Calendar

                                class MyTest {
                                    private lateinit var mockCal: MockedStatic<Calendar>

                                    @BeforeEach
                                    fun setUp() {
                                        mockCal = mockStatic(Calendar::class.java)
                                    }

                                    @Test
                                    fun testStaticMethod() {
                                        val calendarMock: Calendar = mock(Calendar::class.java)
                                        `when`(Calendar.getInstance()).thenReturn(calendarMock)
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.BeforeEach
                                import org.junit.jupiter.api.Test
                                import org.mockito.MockedStatic
                                import org.mockito.Mockito.mock
                                import org.mockito.Mockito.mockStatic
                                import java.util.Calendar

                                class MyTest {
                                    private lateinit var mockCal: MockedStatic<Calendar>

                                    @BeforeEach
                                    fun setUp() {
                                        mockCal = mockStatic(Calendar::class.java)
                                    }

                                    @Test
                                    fun testStaticMethod() {
                                        val calendarMock: Calendar = mock(Calendar::class.java)
                                        mockCal.`when`<Calendar> { Calendar.getInstance() }.thenReturn(calendarMock)
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void shouldRetainKotlinStubbingMethodOtherThanThenReturn() {
        rewriteRun(
                spec -> spec.recipeQualityValidation(RecipeQualityValidation.all().types(TypeValidation.all().methodInvocations(false))),
                //language=kotlin
                kotlin(
                        """
                                import org.junit.jupiter.api.Test
                                import org.mockito.Mockito.`when`
                                import org.mockito.Mockito.mockStatic
                                import java.util.Calendar

                                class MyTest {
                                    @Test
                                    fun testStaticMethod() {
                                        mockStatic(Calendar::class.java).use {
                                            `when`(Calendar.getInstance()).thenThrow(IllegalStateException())
                                        }
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test
                                import org.mockito.Mockito.mockStatic
                                import java.util.Calendar

                                class MyTest {
                                    @Test
                                    fun testStaticMethod() {
                                        mockStatic(Calendar::class.java).use {
                                            it.`when`<Calendar> { Calendar.getInstance() }.thenThrow(IllegalStateException())
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void shouldNotRewriteKotlinMockitoWhenWhenStaticClassDoesNotMatchUseReceiver() {
        rewriteRun(
                //language=kotlin
                kotlin(
                        """
                                import org.junit.jupiter.api.Test
                                import org.mockito.Mockito.`when`
                                import org.mockito.Mockito.mockStatic
                                import java.util.Calendar
                                import java.util.UUID

                                class MyTest {
                                    @Test
                                    fun testStaticMethod() {
                                        mockStatic(Calendar::class.java).use {
                                            `when`(UUID.randomUUID()).thenReturn(UUID.randomUUID())
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void leavesStaticStubbingOnPowerMockStaticMocksAlone() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(),
                                "junit-4",
                                "mockito-core-3.12",
                                "powermock-api-mockito-1",
                                "powermock-core-1",
                                "powermock-module-junit4",
                                "powermock-module-junit4-common")
                        //language=java
                        .dependsOn(
                                """
                                        package org.example;
                                        public class A {
                                            public static Integer getNumber() {
                                                return 42;
                                            }
                                        }
                                        """
                        )),
                //language=java
                java(
                        """
                                import org.example.A;
                                import org.junit.Test;
                                import org.junit.runner.RunWith;
                                import org.powermock.core.classloader.annotations.PrepareForTest;
                                import org.powermock.modules.junit4.PowerMockRunner;

                                import static org.mockito.Mockito.when;
                                import static org.powermock.api.mockito.PowerMockito.mockStatic;

                                @RunWith(PowerMockRunner.class)
                                @PrepareForTest(A.class)
                                public class MyTest {
                                    @Test
                                    public void test() {
                                        mockStatic(A.class);
                                        when(A.getNumber()).thenReturn(-1);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void keepsWhenOnExistingStaticMockOfMethodThrowingCheckedException() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.io.IOException;

                                import org.mockito.MockedStatic;

                                import static org.mockito.Mockito.when;

                                class Test {
                                    static class Files {
                                        static String read() throws IOException {
                                            return "";
                                        }
                                    }

                                    private MockedStatic<Files> mockedFiles;

                                    void test() {
                                        try {
                                            when(Files.read()).thenThrow(new IOException());
                                        } catch (IOException e) {
                                            throw new AssertionError(e);
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void keepsWhenInsideTryWithResourcesStaticMockOfMethodThrowingCheckedException() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.io.IOException;

                                import org.mockito.MockedStatic;

                                import static org.mockito.Mockito.mockStatic;
                                import static org.mockito.Mockito.when;

                                class Test {
                                    static class Files {
                                        static String read() throws IOException {
                                            return "";
                                        }
                                    }

                                    void test() {
                                        try (MockedStatic<Files> mockedFiles = mockStatic(Files.class)) {
                                            try {
                                                when(Files.read()).thenThrow(new IOException());
                                            } catch (IOException e) {
                                                throw new AssertionError(e);
                                            }
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void keepsWhenInBeforeOnExistingStaticMockOfMethodThrowingCheckedException() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.io.IOException;

                                import org.junit.After;
                                import org.junit.Before;
                                import org.mockito.MockedStatic;
                                import org.mockito.Mockito;

                                import static org.mockito.Mockito.mockStatic;

                                class Test {
                                    static class Files {
                                        static String read() throws IOException {
                                            return "";
                                        }
                                    }

                                    private MockedStatic<Files> mockedFiles;

                                    @Before
                                    public void setUp() throws Exception {
                                        mockedFiles = mockStatic(Files.class);
                                        Mockito.when(Files.read()).thenReturn("stubbed");
                                    }

                                    @After
                                    public void tearDown() {
                                        mockedFiles.close();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void reusesExistingStaticMockInBefore() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.example.A;
                                import org.junit.After;
                                import org.junit.Before;
                                import org.mockito.MockedStatic;
                                import org.mockito.Mockito;

                                import static org.mockito.Mockito.mockStatic;

                                class Test {
                                    private MockedStatic<A> mockedA;

                                    @Before
                                    public void setUp() {
                                        mockedA = mockStatic(A.class);
                                        Mockito.when(A.getNumber()).thenReturn(-1);
                                    }

                                    @After
                                    public void tearDown() {
                                        mockedA.close();
                                    }
                                }
                                """,
                        """
                                import org.example.A;
                                import org.junit.After;
                                import org.junit.Before;
                                import org.mockito.MockedStatic;

                                import static org.mockito.Mockito.mockStatic;

                                class Test {
                                    private MockedStatic<A> mockedA;

                                    @Before
                                    public void setUp() {
                                        mockedA = mockStatic(A.class);
                                        mockedA.when(() -> A.getNumber()).thenReturn(-1);
                                    }

                                    @After
                                    public void tearDown() {
                                        mockedA.close();
                                    }
                                }
                                """
                )
        );
    }
}
