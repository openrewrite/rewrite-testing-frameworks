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
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.Issue;
import org.openrewrite.java.JavaParser;
import org.openrewrite.kotlin.KotlinParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.TypeValidation;

import static org.openrewrite.groovy.Assertions.groovy;
import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.kotlin.Assertions.kotlin;

class PowerMockitoMockStaticToMockitoTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion()
                        .logCompilationWarningsAndErrors(true)
                        .classpathFromResources(new InMemoryExecutionContext(),
                                "apiguardian-api-1.1",
                                "junit-4",
                                "junit-jupiter-api-5",
                                "mockito-core-3.12",
                                "powermock-api-mockito-1",
                                "powermock-core-1",
                                "testng-7"
                        ))
                .parser(KotlinParser.builder()
                        .classpathFromResources(new InMemoryExecutionContext(),
                                "junit-jupiter-api-5",
                                "mockito-core-5"
                        ))
                .recipe(new PowerMockitoMockStaticToMockito());
    }

    @DocumentExample
    @Test
    void prepareForTestAnnotationIsReplacedBySingleField() {
        //language=java
        rewriteRun(
                java(
                        """
                                import static org.mockito.Mockito.mockStatic;

                                import java.util.Calendar;

                                import org.junit.jupiter.api.Test;
                                import org.powermock.core.classloader.annotations.PrepareForTest;

                                @PrepareForTest({Calendar.class})
                                public class MyTest {

                                    @Test
                                    void testStaticMethod() {
                                        mockStatic(Calendar.class);
                                    }
                                }
                                """,
                        """
                                import static org.mockito.Mockito.mockStatic;

                                import java.util.Calendar;

                                import org.junit.jupiter.api.AfterEach;
                                import org.junit.jupiter.api.Test;
                                import org.mockito.MockedStatic;

                                public class MyTest {
                                    private MockedStatic<Calendar> mockedCalendar;

                                    @AfterEach
                                    void tearDownStaticMocks() {
                                        if (mockedCalendar != null) {
                                            mockedCalendar.closeOnDemand();
                                        }
                                    }

                                    @Test
                                    void testStaticMethod() {
                                        mockedCalendar = mockStatic(Calendar.class);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void prepareForTestAnnotationIsReplacedByFields() {
        //language=java
        rewriteRun(
                java(
                        """
                                import static org.mockito.Mockito.mockStatic;

                                import java.util.Calendar;
                                import java.util.Currency;

                                import org.junit.jupiter.api.Test;
                                import org.powermock.core.classloader.annotations.PrepareForTest;

                                @PrepareForTest({Calendar.class, Currency.class})
                                class MyTest {

                                    @Test
                                    void testStaticMethod() {
                                        mockStatic(Calendar.class);
                                        mockStatic(Currency.class);
                                    }
                                }
                                """,
                        """
                                import static org.mockito.Mockito.mockStatic;

                                import java.util.Calendar;
                                import java.util.Currency;

                                import org.junit.jupiter.api.AfterEach;
                                import org.junit.jupiter.api.Test;
                                import org.mockito.MockedStatic;

                                class MyTest {
                                    private MockedStatic<Calendar> mockedCalendar;
                                    private MockedStatic<Currency> mockedCurrency;

                                    @AfterEach
                                    void tearDownStaticMocks() {
                                        if (mockedCalendar != null) {
                                            mockedCalendar.closeOnDemand();
                                        }
                                        if (mockedCurrency != null) {
                                            mockedCurrency.closeOnDemand();
                                        }
                                    }

                                    @Test
                                    void testStaticMethod() {
                                        mockedCalendar = mockStatic(Calendar.class);
                                        mockedCurrency = mockStatic(Currency.class);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void tearDownMethodHasCorrectPositionIfNoTestMethodIsPresent() {
        //language=java
        rewriteRun(
                java(
                        """
                                import static org.mockito.Mockito.mockStatic;

                                import java.util.Calendar;

                                import org.junit.jupiter.api.BeforeEach;
                                import org.powermock.core.classloader.annotations.PrepareForTest;

                                @PrepareForTest({Calendar.class})
                                class MyTest {

                                    @BeforeEach
                                    void testStaticMethod() {
                                        mockStatic(Calendar.class);
                                    }
                                }
                                """,
                        """
                                import static org.mockito.Mockito.mockStatic;

                                import java.util.Calendar;

                                import org.junit.jupiter.api.AfterEach;
                                import org.junit.jupiter.api.BeforeEach;
                                import org.mockito.MockedStatic;

                                class MyTest {
                                    private MockedStatic<Calendar> mockedCalendar;

                                    @BeforeEach
                                    void testStaticMethod() {
                                        mockedCalendar = mockStatic(Calendar.class);
                                    }

                                    @AfterEach
                                    void tearDownStaticMocks() {
                                        mockedCalendar.closeOnDemand();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void tearDownMethodOfTestNGHasAnnotationWithArgument() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.Calendar;

                                import org.testng.annotations.Test;
                                import org.powermock.core.classloader.annotations.PrepareForTest;

                                @PrepareForTest({Calendar.class})
                                public class MyTest {

                                    @Test
                                    void testSomething() { }

                                }
                                """,
                        """
                                import org.testng.annotations.Test;

                                public class MyTest {

                                    @Test
                                    void testSomething() { }

                                }
                                """
                )
        );
    }

    @Test
    void tearDownMethodOfTestNGWithAnnotationRemainsUntouched() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.Calendar;

                                import org.testng.annotations.AfterMethod;
                                import org.testng.annotations.Test;
                                import org.powermock.core.classloader.annotations.PrepareForTest;

                                @PrepareForTest({Calendar.class})
                                public class MyTest {

                                    @AfterMethod(groups = "irrelevant")
                                    void tearDown() {}

                                    @Test
                                    void testSomething() { }

                                }
                                """,
                        """
                                import org.testng.annotations.AfterMethod;
                                import org.testng.annotations.Test;

                                public class MyTest {

                                    @AfterMethod(groups = "irrelevant")
                                    void tearDown() {}

                                    @Test
                                    void testSomething() { }

                                }
                                """
                )
        );
    }

    @Test
    void tearDownMethodOfTestNGHasAnnotationWithSameArgumentsAsTheTestThatCallsMockStatic() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.Calendar;

                                import static org.mockito.Mockito.*;

                                import org.testng.annotations.AfterMethod;
                                import org.testng.annotations.BeforeMethod;
                                import org.testng.annotations.Test;
                                import org.powermock.core.classloader.annotations.PrepareForTest;

                                @PrepareForTest({Calendar.class})
                                public class MyTest {

                                    private Calendar calendarMock;

                                    @Test(groups = "irrelevant")
                                    void testSomethingIrrelevantForCheckin() { }

                                    @Test(groups = "checkin")
                                    void testStaticMethod() {
                                        calendarMock = mock(Calendar.class);
                                        mockStatic(Calendar.class);
                                        when(Calendar.getInstance()).thenReturn(calendarMock);
                                    }
                                }
                                """,
                        """
                                import java.util.Calendar;

                                import static org.mockito.Mockito.*;

                                import org.mockito.MockedStatic;
                                import org.testng.annotations.AfterMethod;
                                import org.testng.annotations.BeforeMethod;
                                import org.testng.annotations.Test;

                                public class MyTest {
                                    private MockedStatic<Calendar> mockedCalendar;

                                    private Calendar calendarMock;

                                    @AfterMethod(groups = "checkin", alwaysRun = true)
                                    void tearDownStaticMocks() {
                                        if (mockedCalendar != null) {
                                            mockedCalendar.closeOnDemand();
                                        }
                                    }

                                    @Test(groups = "irrelevant")
                                    void testSomethingIrrelevantForCheckin() { }

                                    @Test(groups = "checkin")
                                    void testStaticMethod() {
                                        calendarMock = mock(Calendar.class);
                                        mockedCalendar = mockStatic(Calendar.class);
                                        mockedCalendar.when(Calendar::getInstance).thenReturn(calendarMock);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void argumentOfWhenOnStaticMethodWithParametersIsReplacedByLambda() {
        //language=java
        rewriteRun(
                java(
                        """
                                import static org.mockito.Mockito.*;

                                import java.util.Calendar;
                                import java.util.Locale;

                                import org.junit.jupiter.api.Test;
                                import org.mockito.MockedStatic;
                                import org.powermock.core.classloader.annotations.PrepareForTest;

                                @PrepareForTest({Calendar.class})
                                public class MyTest {

                                    private MockedStatic<Calendar> mockedCalendar;

                                    private Calendar calendarMock = mock(Calendar.class);

                                    @Test
                                    void testStaticMethod() {
                                        when(Calendar.getInstance(Locale.ENGLISH)).thenReturn(calendarMock);
                                    }
                                }
                                """,
                        """
                                import static org.mockito.Mockito.*;

                                import java.util.Calendar;
                                import java.util.Locale;

                                import org.junit.jupiter.api.Test;
                                import org.mockito.MockedStatic;

                                public class MyTest {

                                    private MockedStatic<Calendar> mockedCalendar;

                                    private Calendar calendarMock = mock(Calendar.class);

                                    @Test
                                    void testStaticMethod() {
                                        mockedCalendar.when(() -> Calendar.getInstance(Locale.ENGLISH)).thenReturn(calendarMock);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void argumentOfVerifyOnParameterlessStaticMethodIsReplacedBySimpleLambda() {
        //language=java
        rewriteRun(
                java(
                        """
                                import static org.mockito.Mockito.*;

                                import java.util.Currency;
                                import java.util.Locale;

                                import org.junit.jupiter.api.Test;
                                import org.mockito.MockedStatic;
                                import org.powermock.core.classloader.annotations.PrepareForTest;

                                @PrepareForTest({Currency.class})
                                public class MyTest {

                                    private MockedStatic<Currency> mockedCurrency;

                                    private Currency currencyMock = mock(Currency.class);

                                    @Test
                                    void testStaticMethod() {
                                        verify(Currency.getInstance(Locale.ENGLISH), never());
                                        verify(Currency.getAvailableCurrencies(), atLeastOnce());
                                    }
                                }
                                """,
                        """
                                import static org.mockito.Mockito.*;

                                import java.util.Currency;
                                import java.util.Locale;

                                import org.junit.jupiter.api.Test;
                                import org.mockito.MockedStatic;

                                public class MyTest {

                                    private MockedStatic<Currency> mockedCurrency;

                                    private Currency currencyMock = mock(Currency.class);

                                    @Test
                                    void testStaticMethod() {
                                        mockedCurrency.verify(() -> Currency.getInstance(Locale.ENGLISH), never());
                                        mockedCurrency.verify(Currency::getAvailableCurrencies, atLeastOnce());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void shouldNotDuplicateVarsAndMethods() {
        //language=java
        rewriteRun(
                java(
                        """
                                package test;

                                public class A {
                                  public static class B {
                                      public static String helloWorld() {
                                          return "Hello World";
                                      }
                                  }
                                }
                                """
                ),
                java(
                        """
                                import org.junit.Before;
                                import org.junit.Test;
                                import org.mockito.Mockito;
                                import org.powermock.core.classloader.annotations.PrepareForTest;
                                import test.A;

                                @PrepareForTest({ A.B.class })
                                public class MyTest {

                                    private static final String TEST_MESSAGE = "this is a test message";

                                    @Before
                                    void setUp() {
                                        Mockito.mockStatic(A.B.class);
                                    }

                                    @Test
                                    public void testStaticMethod() {
                                    }
                                }
                                """,

                        """
                                import org.junit.After;
                                import org.junit.Before;
                                import org.junit.Test;
                                import org.mockito.MockedStatic;
                                import org.mockito.Mockito;
                                import test.A;

                                public class MyTest {
                                    private MockedStatic<A.B> mockedA_B;

                                    private static final String TEST_MESSAGE = "this is a test message";

                                    @Before
                                    void setUp() {
                                        mockedA_B = Mockito.mockStatic(A.B.class);
                                    }

                                    @After
                                    public void tearDownStaticMocks() {
                                        mockedA_B.closeOnDemand();
                                    }

                                    @Test
                                    public void testStaticMethod() {
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/moderneinc/customer-requests/issues/1925")
    @Test
    void junit4PrepareForTestUsesBeforeAndAfter() {
        //language=java
        rewriteRun(
                java(
                        """
                                import static org.mockito.Mockito.mockStatic;

                                import java.util.Calendar;

                                import org.junit.Test;
                                import org.powermock.core.classloader.annotations.PrepareForTest;

                                @PrepareForTest({Calendar.class})
                                public class MyTest {

                                    @Test
                                    public void testStaticMethod() {
                                        mockStatic(Calendar.class);
                                    }
                                }
                                """,
                        """
                                import static org.mockito.Mockito.mockStatic;

                                import java.util.Calendar;

                                import org.junit.After;
                                import org.junit.Test;
                                import org.mockito.MockedStatic;

                                public class MyTest {
                                    private MockedStatic<Calendar> mockedCalendar;

                                    @After
                                    public void tearDownStaticMocks() {
                                        if (mockedCalendar != null) {
                                            mockedCalendar.closeOnDemand();
                                        }
                                    }

                                    @Test
                                    public void testStaticMethod() {
                                        mockedCalendar = mockStatic(Calendar.class);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void noSetUpOrTearDownWhenNoMockStaticInvocations() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.Calendar;

                                import org.junit.jupiter.api.Test;
                                import org.powermock.core.classloader.annotations.PrepareForTest;

                                @PrepareForTest({Calendar.class})
                                public class MyTest {

                                    @Test
                                    void testSomething() { }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                public class MyTest {

                                    @Test
                                    void testSomething() { }
                                }
                                """
                )
        );
    }

    @Test
    void junit4GeneratedMethodsArePublic() {
        //language=java
        rewriteRun(
                java(
                        """
                                package test;

                                public class A {
                                  public static class B {
                                      public static String helloWorld() {
                                          return "Hello World";
                                      }
                                  }
                                }
                                """
                ),
                java(
                        """
                                import org.junit.Before;
                                import org.junit.Test;
                                import org.mockito.Mockito;
                                import org.powermock.core.classloader.annotations.PrepareForTest;
                                import test.A;

                                @PrepareForTest({ A.B.class })
                                public class MyTest {

                                    @Before
                                    public void setUp() {
                                        Mockito.mockStatic(A.B.class);
                                    }

                                    @Test
                                    public void testStaticMethod() {
                                    }
                                }
                                """,
                        """
                                import org.junit.After;
                                import org.junit.Before;
                                import org.junit.Test;
                                import org.mockito.MockedStatic;
                                import org.mockito.Mockito;
                                import test.A;

                                public class MyTest {
                                    private MockedStatic<A.B> mockedA_B;

                                    @Before
                                    public void setUp() {
                                        mockedA_B = Mockito.mockStatic(A.B.class);
                                    }

                                    @After
                                    public void tearDownStaticMocks() {
                                        mockedA_B.closeOnDemand();
                                    }

                                    @Test
                                    public void testStaticMethod() {
                                    }
                                }
                                """
                )
        );
    }

    private static final String POWER_MOCK_2 = "powermock-api-mockito2-2";

    private static void powerMock1(RecipeSpec spec) {
        spec.parser(JavaParser.fromJavaVersion()
                .logCompilationWarningsAndErrors(true)
                .classpathFromResources(new InMemoryExecutionContext(),
                        "junit-4",
                        "mockito-core-3.12",
                        "powermock-api-mockito-1",
                        "powermock-api-support-1",
                        "powermock-core-1",
                        "powermock-reflect-1"
                ));
    }

    private static void powerMock2(RecipeSpec spec) {
        spec.parser(JavaParser.fromJavaVersion()
                .logCompilationWarningsAndErrors(true)
                .classpathFromResources(new InMemoryExecutionContext(),
                        "junit-4",
                        "mockito-core-3.12",
                        POWER_MOCK_2,
                        "powermock-api-support-2",
                        "powermock-core-2",
                        "powermock-reflect-2"
                ));
    }

    @Test
    void mockStaticInTestMethodStaysInThatTest() {
        //language=java
        rewriteRun(
                PowerMockitoMockStaticToMockitoTest::powerMock2,
                java(
                        """
                                import java.util.Calendar;

                                import org.junit.Test;
                                import org.powermock.api.mockito.PowerMockito;
                                import org.powermock.core.classloader.annotations.PrepareForTest;

                                @PrepareForTest(Calendar.class)
                                public class MyTest {
                                    @Test
                                    public void usesMock() {
                                        PowerMockito.mockStatic(Calendar.class);
                                    }

                                    @Test
                                    public void usesRealCalendar() {
                                        Calendar.getInstance();
                                    }
                                }
                                """,
                        """
                                import java.util.Calendar;

                                import org.junit.After;
                                import org.junit.Test;
                                import org.mockito.MockedStatic;
                                import org.mockito.Mockito;

                                public class MyTest {
                                    private MockedStatic<Calendar> mockedCalendar;

                                    @After
                                    public void tearDownStaticMocks() {
                                        if (mockedCalendar != null) {
                                            mockedCalendar.closeOnDemand();
                                        }
                                    }

                                    @Test
                                    public void usesMock() {
                                        mockedCalendar = Mockito.mockStatic(Calendar.class);
                                    }

                                    @Test
                                    public void usesRealCalendar() {
                                        Calendar.getInstance();
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/697")
    @Test
    void mockStaticOfMultipleClasses() {
        //language=java
        rewriteRun(
                PowerMockitoMockStaticToMockitoTest::powerMock2,
                java(
                        """
                                import java.util.Calendar;
                                import java.util.Currency;

                                import org.junit.Before;
                                import org.junit.Test;
                                import org.powermock.api.mockito.PowerMockito;
                                import org.powermock.core.classloader.annotations.PrepareForTest;

                                @PrepareForTest({Calendar.class, Currency.class})
                                public class MyTest {
                                    @Before
                                    public void setUp() {
                                        PowerMockito.mockStatic(Calendar.class, Currency.class);
                                    }

                                    @Test
                                    public void test() {
                                    }
                                }
                                """,
                        """
                                import java.util.Calendar;
                                import java.util.Currency;

                                import org.junit.After;
                                import org.junit.Before;
                                import org.junit.Test;
                                import org.mockito.MockedStatic;
                                import org.mockito.Mockito;

                                public class MyTest {
                                    private MockedStatic<Calendar> mockedCalendar;
                                    private MockedStatic<Currency> mockedCurrency;

                                    @Before
                                    public void setUp() {
                                        mockedCalendar = Mockito.mockStatic(Calendar.class);
                                        mockedCurrency = Mockito.mockStatic(Currency.class);
                                    }

                                    @After
                                    public void tearDownStaticMocks() {
                                        mockedCalendar.closeOnDemand();
                                        mockedCurrency.closeOnDemand();
                                    }

                                    @Test
                                    public void test() {
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void verifyStaticBeforeCapturedArguments() {
        //language=java
        rewriteRun(
                PowerMockitoMockStaticToMockitoTest::powerMock1,
                java(
                        """
                                import java.util.Locale;

                                import org.junit.Test;
                                import org.mockito.ArgumentCaptor;
                                import org.powermock.api.mockito.PowerMockito;
                                import org.powermock.core.classloader.annotations.PrepareForTest;

                                import static org.mockito.Mockito.times;

                                @PrepareForTest(Locale.class)
                                public class MyTest {
                                    @Test
                                    public void test() {
                                        PowerMockito.mockStatic(Locale.class);
                                        Locale.setDefault(Locale.ENGLISH);

                                        PowerMockito.verifyStatic(times(1));
                                        ArgumentCaptor<Locale> captor = ArgumentCaptor.forClass(Locale.class);
                                        Locale.setDefault(captor.capture());
                                        System.out.println(captor.getValue());
                                    }
                                }
                                """,
                        """
                                import java.util.Locale;

                                import org.junit.After;
                                import org.junit.Test;
                                import org.mockito.ArgumentCaptor;
                                import org.mockito.MockedStatic;
                                import org.mockito.Mockito;

                                import static org.mockito.Mockito.times;

                                public class MyTest {
                                    private MockedStatic<Locale> mockedLocale;

                                    @After
                                    public void tearDownStaticMocks() {
                                        if (mockedLocale != null) {
                                            mockedLocale.closeOnDemand();
                                        }
                                    }

                                    @Test
                                    public void test() {
                                        mockedLocale = Mockito.mockStatic(Locale.class);
                                        Locale.setDefault(Locale.ENGLISH);

                                        ArgumentCaptor<Locale> captor = ArgumentCaptor.forClass(Locale.class);
                                        mockedLocale.verify(() -> Locale.setDefault(captor.capture()), times(1));
                                        System.out.println(captor.getValue());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void verifyStaticWithoutVerifiedCallAtEndOfTestIsRemoved() {
        //language=java
        rewriteRun(
                PowerMockitoMockStaticToMockitoTest::powerMock1,
                java(
                        """
                                import java.util.Locale;

                                import org.junit.Test;
                                import org.powermock.api.mockito.PowerMockito;
                                import org.powermock.core.classloader.annotations.PrepareForTest;

                                import static org.mockito.Mockito.times;

                                @PrepareForTest(Locale.class)
                                public class MyTest {
                                    @Test
                                    public void test() {
                                        PowerMockito.mockStatic(Locale.class);
                                        Locale.setDefault(Locale.ENGLISH);
                                        PowerMockito.verifyStatic(times(1));
                                    }
                                }
                                """,
                        """
                                import java.util.Locale;

                                import org.junit.After;
                                import org.junit.Test;
                                import org.mockito.MockedStatic;
                                import org.mockito.Mockito;

                                public class MyTest {
                                    private MockedStatic<Locale> mockedLocale;

                                    @After
                                    public void tearDownStaticMocks() {
                                        if (mockedLocale != null) {
                                            mockedLocale.closeOnDemand();
                                        }
                                    }

                                    @Test
                                    public void test() {
                                        mockedLocale = Mockito.mockStatic(Locale.class);
                                        Locale.setDefault(Locale.ENGLISH);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void verifyStaticWithClassAndVerificationMode() {
        //language=java
        rewriteRun(
                PowerMockitoMockStaticToMockitoTest::powerMock2,
                java(
                        """
                                import java.util.Locale;

                                import org.junit.Test;
                                import org.powermock.api.mockito.PowerMockito;
                                import org.powermock.core.classloader.annotations.PrepareForTest;

                                import static org.mockito.Mockito.times;

                                @PrepareForTest(Locale.class)
                                public class MyTest {
                                    @Test
                                    public void test() {
                                        PowerMockito.mockStatic(Locale.class);
                                        Locale.setDefault(Locale.ENGLISH);
                                        PowerMockito.verifyStatic(Locale.class, times(1));
                                        Locale.setDefault(Locale.ENGLISH);
                                        PowerMockito.verifyStatic(Locale.class);
                                        Locale.getDefault();
                                    }
                                }
                                """,
                        """
                                import java.util.Locale;

                                import org.junit.After;
                                import org.junit.Test;
                                import org.mockito.MockedStatic;
                                import org.mockito.Mockito;

                                import static org.mockito.Mockito.times;

                                public class MyTest {
                                    private MockedStatic<Locale> mockedLocale;

                                    @After
                                    public void tearDownStaticMocks() {
                                        if (mockedLocale != null) {
                                            mockedLocale.closeOnDemand();
                                        }
                                    }

                                    @Test
                                    public void test() {
                                        mockedLocale = Mockito.mockStatic(Locale.class);
                                        Locale.setDefault(Locale.ENGLISH);
                                        mockedLocale.verify(() -> Locale.setDefault(Locale.ENGLISH), times(1));
                                        mockedLocale.verify(Locale::getDefault);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void staticSpyBecomesMockStaticCallingRealMethods() {
        //language=java
        rewriteRun(
                PowerMockitoMockStaticToMockitoTest::powerMock2,
                java(
                        """
                                import java.util.Locale;

                                import org.junit.Test;
                                import org.powermock.api.mockito.PowerMockito;
                                import org.powermock.core.classloader.annotations.PrepareForTest;

                                @PrepareForTest(Locale.class)
                                public class MyTest {
                                    @Test
                                    public void test() {
                                        PowerMockito.spy(Locale.class);
                                        PowerMockito.when(Locale.getDefault()).thenReturn(Locale.ENGLISH);
                                    }
                                }
                                """,
                        """
                                import java.util.Locale;

                                import org.junit.After;
                                import org.junit.Test;
                                import org.mockito.MockedStatic;
                                import org.mockito.Mockito;

                                public class MyTest {
                                    private MockedStatic<Locale> mockedLocale;

                                    @After
                                    public void tearDownStaticMocks() {
                                        if (mockedLocale != null) {
                                            mockedLocale.closeOnDemand();
                                        }
                                    }

                                    @Test
                                    public void test() {
                                        mockedLocale = Mockito.mockStatic(Locale.class, Mockito.CALLS_REAL_METHODS);
                                        mockedLocale.when(Locale::getDefault).thenReturn(Locale.ENGLISH);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void remockingSameClassClosesPreviousMock() {
        //language=java
        rewriteRun(
                PowerMockitoMockStaticToMockitoTest::powerMock2,
                java(
                        """
                                import java.util.Locale;

                                import org.junit.Before;
                                import org.junit.Test;
                                import org.powermock.api.mockito.PowerMockito;
                                import org.powermock.core.classloader.annotations.PrepareForTest;

                                @PrepareForTest(Locale.class)
                                public class MyTest {
                                    @Before
                                    public void setUp() {
                                        PowerMockito.mockStatic(Locale.class);
                                    }

                                    @Test
                                    public void test() {
                                        PowerMockito.mockStatic(Locale.class);
                                    }
                                }
                                """,
                        """
                                import java.util.Locale;

                                import org.junit.After;
                                import org.junit.Before;
                                import org.junit.Test;
                                import org.mockito.MockedStatic;
                                import org.mockito.Mockito;

                                public class MyTest {
                                    private MockedStatic<Locale> mockedLocale;

                                    @Before
                                    public void setUp() {
                                        mockedLocale = Mockito.mockStatic(Locale.class);
                                    }

                                    @After
                                    public void tearDownStaticMocks() {
                                        if (mockedLocale != null) {
                                            mockedLocale.closeOnDemand();
                                        }
                                    }

                                    @Test
                                    public void test() {
                                        mockedLocale.closeOnDemand();
                                        mockedLocale = Mockito.mockStatic(Locale.class);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void mockStaticInStaticMethodUsesStaticFieldClosedAfterEachTest() {
        //language=java
        rewriteRun(
                PowerMockitoMockStaticToMockitoTest::powerMock2,
                java(
                        """
                                import java.util.Locale;

                                import org.junit.BeforeClass;
                                import org.junit.Test;
                                import org.powermock.api.mockito.PowerMockito;
                                import org.powermock.core.classloader.annotations.PrepareForTest;

                                @PrepareForTest(Locale.class)
                                public class MyTest {
                                    @BeforeClass
                                    public static void setUpClass() {
                                        PowerMockito.mockStatic(Locale.class);
                                    }

                                    @Test
                                    public void test() {
                                    }
                                }
                                """,
                        """
                                import java.util.Locale;

                                import org.junit.After;
                                import org.junit.BeforeClass;
                                import org.junit.Test;
                                import org.mockito.MockedStatic;
                                import org.mockito.Mockito;

                                public class MyTest {
                                    private static MockedStatic<Locale> mockedLocale;

                                    @BeforeClass
                                    public static void setUpClass() {
                                        mockedLocale = Mockito.mockStatic(Locale.class);
                                    }

                                    @After
                                    public void tearDownStaticMocks() {
                                        if (mockedLocale != null) {
                                            mockedLocale.closeOnDemand();
                                        }
                                    }

                                    @Test
                                    public void test() {
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void remockingAfterConditionalMockClosesWhenSet() {
        //language=java
        rewriteRun(
                PowerMockitoMockStaticToMockitoTest::powerMock2,
                java(
                        """
                                import java.util.Locale;

                                import org.junit.Test;
                                import org.powermock.api.mockito.PowerMockito;
                                import org.powermock.core.classloader.annotations.PrepareForTest;

                                @PrepareForTest(Locale.class)
                                public class MyTest {
                                    @Test
                                    public void test() {
                                        if (Locale.getDefault() == null) {
                                            PowerMockito.mockStatic(Locale.class);
                                        }
                                        // mock again
                                        PowerMockito.mockStatic(Locale.class);
                                    }
                                }
                                """,
                        """
                                import java.util.Locale;

                                import org.junit.After;
                                import org.junit.Test;
                                import org.mockito.MockedStatic;
                                import org.mockito.Mockito;

                                public class MyTest {
                                    private MockedStatic<Locale> mockedLocale;

                                    @After
                                    public void tearDownStaticMocks() {
                                        if (mockedLocale != null) {
                                            mockedLocale.closeOnDemand();
                                        }
                                    }

                                    @Test
                                    public void test() {
                                        if (Locale.getDefault() == null) {
                                            mockedLocale = Mockito.mockStatic(Locale.class);
                                        }
                                        // mock again
                                        if (mockedLocale != null) {
                                            mockedLocale.closeOnDemand();
                                        }
                                        mockedLocale = Mockito.mockStatic(Locale.class);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void remockingKeepsLeadingComment() {
        //language=java
        rewriteRun(
                PowerMockitoMockStaticToMockitoTest::powerMock2,
                java(
                        """
                                import java.util.Locale;

                                import org.junit.Before;
                                import org.junit.Test;
                                import org.powermock.api.mockito.PowerMockito;
                                import org.powermock.core.classloader.annotations.PrepareForTest;

                                @PrepareForTest(Locale.class)
                                public class MyTest {
                                    @Before
                                    public void setUp() {
                                        PowerMockito.mockStatic(Locale.class);
                                    }

                                    @Test
                                    public void test() {
                                        // mock again
                                        PowerMockito.mockStatic(Locale.class);
                                    }
                                }
                                """,
                        """
                                import java.util.Locale;

                                import org.junit.After;
                                import org.junit.Before;
                                import org.junit.Test;
                                import org.mockito.MockedStatic;
                                import org.mockito.Mockito;

                                public class MyTest {
                                    private MockedStatic<Locale> mockedLocale;

                                    @Before
                                    public void setUp() {
                                        mockedLocale = Mockito.mockStatic(Locale.class);
                                    }

                                    @After
                                    public void tearDownStaticMocks() {
                                        if (mockedLocale != null) {
                                            mockedLocale.closeOnDemand();
                                        }
                                    }

                                    @Test
                                    public void test() {
                                        // mock again
                                        mockedLocale.closeOnDemand();
                                        mockedLocale = Mockito.mockStatic(Locale.class);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void existingFieldAssignedByMigrationIsClosedAfterEachTest() {
        //language=java
        rewriteRun(
                PowerMockitoMockStaticToMockitoTest::powerMock2,
                java(
                        """
                                import java.util.Locale;

                                import org.junit.Test;
                                import org.mockito.MockedStatic;
                                import org.powermock.api.mockito.PowerMockito;
                                import org.powermock.core.classloader.annotations.PrepareForTest;

                                @PrepareForTest(Locale.class)
                                public class MyTest {
                                    private MockedStatic<Locale> mockedLocale;

                                    @Test
                                    public void test() {
                                        PowerMockito.mockStatic(Locale.class);
                                    }
                                }
                                """,
                        """
                                import java.util.Locale;

                                import org.junit.After;
                                import org.junit.Test;
                                import org.mockito.MockedStatic;
                                import org.mockito.Mockito;

                                public class MyTest {
                                    private MockedStatic<Locale> mockedLocale;

                                    @After
                                    public void tearDownStaticMocks() {
                                        if (mockedLocale != null) {
                                            mockedLocale.closeOnDemand();
                                        }
                                    }

                                    @Test
                                    public void test() {
                                        mockedLocale = Mockito.mockStatic(Locale.class);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void stubbingFromStaticHelperUsesStaticField() {
        //language=java
        rewriteRun(
                PowerMockitoMockStaticToMockitoTest::powerMock2,
                java(
                        """
                                import java.util.Locale;

                                import org.junit.Test;
                                import org.powermock.api.mockito.PowerMockito;
                                import org.powermock.core.classloader.annotations.PrepareForTest;

                                @PrepareForTest(Locale.class)
                                public class MyTest {
                                    @Test
                                    public void test() {
                                        PowerMockito.mockStatic(Locale.class);
                                        stubLocale();
                                    }

                                    private static void stubLocale() {
                                        PowerMockito.when(Locale.getDefault()).thenReturn(Locale.ENGLISH);
                                    }
                                }
                                """,
                        """
                                import java.util.Locale;

                                import org.junit.After;
                                import org.junit.Test;
                                import org.mockito.MockedStatic;
                                import org.mockito.Mockito;

                                public class MyTest {
                                    private static MockedStatic<Locale> mockedLocale;

                                    @After
                                    public void tearDownStaticMocks() {
                                        if (mockedLocale != null) {
                                            mockedLocale.closeOnDemand();
                                        }
                                    }

                                    @Test
                                    public void test() {
                                        mockedLocale = Mockito.mockStatic(Locale.class);
                                        stubLocale();
                                    }

                                    private static void stubLocale() {
                                        mockedLocale.when(Locale::getDefault).thenReturn(Locale.ENGLISH);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void fieldNameAvoidsLocalVariable() {
        //language=java
        rewriteRun(
                PowerMockitoMockStaticToMockitoTest::powerMock2,
                java(
                        """
                                import java.util.Locale;

                                import org.junit.Test;
                                import org.powermock.api.mockito.PowerMockito;
                                import org.powermock.core.classloader.annotations.PrepareForTest;

                                @PrepareForTest(Locale.class)
                                public class MyTest {
                                    @Test
                                    public void test() {
                                        String mockedLocale = "en";
                                        PowerMockito.mockStatic(Locale.class);
                                    }
                                }
                                """,
                        """
                                import java.util.Locale;

                                import org.junit.After;
                                import org.junit.Test;
                                import org.mockito.MockedStatic;
                                import org.mockito.Mockito;

                                public class MyTest {
                                    private MockedStatic<Locale> mockedLocale_;

                                    @After
                                    public void tearDownStaticMocks() {
                                        if (mockedLocale_ != null) {
                                            mockedLocale_.closeOnDemand();
                                        }
                                    }

                                    @Test
                                    public void test() {
                                        String mockedLocale = "en";
                                        mockedLocale_ = Mockito.mockStatic(Locale.class);
                                    }
                                }
                                """
                )
        );
    }

    @Nested
    class NoChange {

        @Test
        void argumentOfWhenOnInstanceMethodsAreNotReplaced() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import static org.mockito.Mockito.*;

                                    import java.util.Calendar;
                                    import java.util.Locale;

                                    import org.junit.jupiter.api.Test;

                                    public class MyTest {

                                        private Calendar calendarMock = mock(Calendar.class);

                                        @Test
                                        void testStaticMethod() {
                                          when(calendarMock.toString()).thenReturn(null);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void interfacesAndAbstractClassesWithEmptyMethodBodiesRemainsUntouched() {
            //language=java
            rewriteRun(java(
                    """
                            public interface MyInterface {

                                void checkThis();

                            }
                            """)
            , java(
                    """
                            public abstract class MyAbstractClass {

                                public boolean isItTrue() { return true; }

                                public abstract boolean isItImplemented();

                            }
                            """
            ));
        }

        @Test
        void mockStaticInTryWithResources() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.jupiter.api.Test;
                                    import org.mockito.MockedStatic;

                                    import java.nio.file.Files;

                                    import static org.mockito.Mockito.mockStatic;

                                    class A {
                                      @Test
                                      void testTryWithResource() {
                                        try (MockedStatic<Files> mocked = mockStatic(Files.class)) {
                                          // test logic that uses mocked
                                        }
                                      }
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/980")
        @Test
        void mockitoOnlyFileWithoutPowerMockitoIsLeftUntouched() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import static org.mockito.Mockito.mockStatic;

                                    import java.util.Calendar;

                                    import org.junit.jupiter.api.Test;

                                    class MyTest {

                                        @Test
                                        void testStaticMethod() {
                                            mockStatic(Calendar.class);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/611")
        @Test
        void existingMockitoMockStaticShouldNotBeTouched() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import static org.mockito.Mockito.mockStatic;

                                    import org.mockito.MockedStatic;

                                    class TestClass {
                                        MockedStatic<String> mocked = mockStatic(String.class);
                                    }
                                    """
                    )
            );
        }

        @Test
        void mockStaticReturnedFromHelperMethodShouldNotBeRemoved() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import static org.mockito.Mockito.mockStatic;

                                    import org.mockito.MockedStatic;

                                    class TestClass {
                                        @SuppressWarnings("rawtypes")
                                        private static MockedStatic<String> mockStringStatic() {
                                            return mockStatic(String.class);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/358")
        @Test
        void doesNotExplodeOnTopLevelMethodDeclaration() {
            rewriteRun(
                    groovy(
                            "def myFun() { }"
                    )
            );
        }

        @Test
        void shouldNotModifyKotlinFilesUsingMockitoStatic() {
            rewriteRun(
                    spec -> spec.typeValidationOptions(TypeValidation.all().methodInvocations(false)),
                    //language=kotlin
                    kotlin(
                            """
                                    import org.junit.jupiter.api.Test
                                    import org.mockito.Mockito.mock
                                    import org.mockito.Mockito.`when`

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

        @Issue("https://github.com/moderneinc/customer-requests/issues/1703")
        @Test
        void shouldNotModifyKotlinFilesWithMockStatic() {
            // Kotlin files are skipped because Kotlin's .use { } blocks don't map to J.Try.Resource
            // in the AST, causing the recipe to incorrectly delete mockStatic() calls
            rewriteRun(
                    spec -> spec.typeValidationOptions(TypeValidation.all().methodInvocations(false)),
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
                                            mockStatic(Calendar::class.java).use { mockedCalendar ->
                                                mockedCalendar.`when`<Calendar>(Calendar::getInstance).thenReturn(calendarMock)
                                            }
                                        }
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/982")
        @Test
        void prepareForTestWithFullyQualifiedNamesStringLiteralIsLeftUnchanged() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.Test;
                                    import org.powermock.core.classloader.annotations.PrepareForTest;

                                    @PrepareForTest(fullyQualifiedNames = "com.example.SomeClass")
                                    public class MyTest {

                                        @Test
                                        public void testSomething() {
                                        }
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/982")
        @Test
        void prepareForTestWithFullyQualifiedNamesStringArrayIsLeftUnchanged() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.Test;
                                    import org.powermock.core.classloader.annotations.PrepareForTest;

                                    @PrepareForTest(fullyQualifiedNames = {"com.example.Foo", "com.example.Bar"})
                                    public class MyTest {

                                        @Test
                                        public void testSomething() {
                                        }
                                    }
                                    """
                    )
            );
        }
    }
}
