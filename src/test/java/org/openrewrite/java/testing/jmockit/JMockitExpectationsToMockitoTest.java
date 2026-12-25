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
package org.openrewrite.java.testing.jmockit;

import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.Issue;
import org.openrewrite.test.RecipeQualityValidation;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.TypeValidation;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.testing.jmockit.JMockitTestUtils.setDefaultParserSettings;

@SuppressWarnings({"SpellCheckingInspection", "ResultOfMethodCallIgnored", "EmptyClassInitializer"})
class JMockitExpectationsToMockitoTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        setDefaultParserSettings(spec);
    }

    @DocumentExample
    @Test
    void whenTimesAndResult() {
        //language=java
        rewriteRun(
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    Object myObject;

                                    void test() {
                                        new Expectations() {{
                                            myObject.toString();
                                            result = "foo";
                                            times = 2;
                                        }};
                                        assertEquals("foo", myObject.toString());
                                        assertEquals("foo", myObject.toString());
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.junit.jupiter.api.Assertions.assertEquals;
                                import static org.mockito.Mockito.*;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    Object myObject;

                                    void test() {
                                        when(myObject.toString()).thenReturn("foo");
                                        assertEquals("foo", myObject.toString());
                                        assertEquals("foo", myObject.toString());
                                        verify(myObject, times(2)).toString();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void whenNoResultNoTimes() {
        //language=java
        rewriteRun(
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    Object myObject;

                                    void test() {
                                        new Expectations() {{
                                            myObject.wait(anyLong, anyInt);
                                        }};
                                        myObject.wait(10L, 10);
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.mockito.Mockito.*;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    Object myObject;

                                    void test() {
                                        myObject.wait(10L, 10);
                                        verify(myObject).wait(anyLong(), anyInt());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void whenNoResultNoTimesNoArgs() {
        //language=java
        rewriteRun(
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    Object myObject;

                                    void test() {
                                        new Expectations() {{
                                            myObject.wait();
                                        }};
                                        myObject.wait(10L, 10);
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.mockito.Mockito.verify;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    Object myObject;

                                    void test() {
                                        myObject.wait(10L, 10);
                                        verify(myObject).wait();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void whenHasResultNoTimes() {
        //language=java
        rewriteRun(
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    Object myObject;

                                    void test() {
                                        new Expectations() {{
                                            myObject.toString();
                                            result = "foo";
                                        }};
                                        assertEquals("foo", myObject.toString());
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.junit.jupiter.api.Assertions.assertEquals;
                                import static org.mockito.Mockito.when;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    Object myObject;

                                    void test() {
                                        when(myObject.toString()).thenReturn("foo");
                                        assertEquals("foo", myObject.toString());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void whenNullResult() {
        //language=java
        rewriteRun(
                java(
                        """
                                class MyObject {
                                    public String getSomeField() {
                                        return "X";
                                    }
                                }
                                """
                ),
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                import static org.junit.jupiter.api.Assertions.assertNull;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    MyObject myObject;

                                    void test() {
                                        new Expectations() {{
                                            myObject.getSomeField();
                                            result = null;
                                        }};
                                        assertNull(myObject.getSomeField());
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.junit.jupiter.api.Assertions.assertNull;
                                import static org.mockito.Mockito.when;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    MyObject myObject;

                                    void test() {
                                        when(myObject.getSomeField()).thenReturn(null);
                                        assertNull(myObject.getSomeField());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void whenIntResult() {
        //language=java
        rewriteRun(
                java(
                        """
                                class MyObject {
                                    public int getSomeField() {
                                        return 0;
                                    }
                                }
                                """
                ),
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    MyObject myObject;

                                    void test() {
                                        new Expectations() {{
                                            myObject.getSomeField();
                                            result = 10;
                                        }};
                                        assertEquals(10, myObject.getSomeField());
                                        new Expectations() {{
                                            myObject.getSomeField();
                                            this.result = 100;
                                        }};
                                        assertEquals(100, myObject.getSomeField());
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.junit.jupiter.api.Assertions.assertEquals;
                                import static org.mockito.Mockito.when;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    MyObject myObject;

                                    void test() {
                                        when(myObject.getSomeField()).thenReturn(10);
                                        assertEquals(10, myObject.getSomeField());
                                        when(myObject.getSomeField()).thenReturn(100);
                                        assertEquals(100, myObject.getSomeField());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void whenStringResult() {
        //language=java
        rewriteRun(
                java(
                        """
                                class MyObject {
                                    public String getSomeField(String s) {
                                        return "X";
                                    }
                                }
                                """
                ),
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    MyObject myObject;

                                    void test() {
                                        new Expectations() {{
                                            myObject.getSomeField(anyString);
                                            result = "foo";
                                        }};
                                        assertEquals("foo", myObject.getSomeField("bar"));
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.junit.jupiter.api.Assertions.assertEquals;
                                import static org.mockito.Mockito.anyString;
                                import static org.mockito.Mockito.when;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    MyObject myObject;

                                    void test() {
                                        when(myObject.getSomeField(anyString())).thenReturn("foo");
                                        assertEquals("foo", myObject.getSomeField("bar"));
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void whenVariableResult() {
        //language=java
        rewriteRun(
                java(
                        """
                                class MyObject {
                                    public String getSomeField() {
                                        return "X";
                                    }
                                }
                                """
                ),
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    MyObject myObject;

                                    String expected = "expected";

                                    void test() {
                                        new Expectations() {{
                                            myObject.getSomeField();
                                            result = expected;
                                        }};
                                        assertEquals(expected, myObject.getSomeField());
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.junit.jupiter.api.Assertions.assertEquals;
                                import static org.mockito.Mockito.when;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    MyObject myObject;

                                    String expected = "expected";

                                    void test() {
                                        when(myObject.getSomeField()).thenReturn(expected);
                                        assertEquals(expected, myObject.getSomeField());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void whenNewClassResult() {
        //language=java
        rewriteRun(
                java(
                        """
                                class MyObject {
                                    public Object getSomeField() {
                                        return null;
                                    }
                                }
                                """
                ),
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                import static org.junit.jupiter.api.Assertions.assertNotNull;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    MyObject myObject;

                                    void test() {
                                        new Expectations() {{
                                            myObject.getSomeField();
                                            result = new Object();
                                        }};
                                        assertNotNull(myObject.getSomeField());
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.junit.jupiter.api.Assertions.assertNotNull;
                                import static org.mockito.Mockito.when;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    MyObject myObject;

                                    void test() {
                                        when(myObject.getSomeField()).thenReturn(new Object());
                                        assertNotNull(myObject.getSomeField());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void whenExceptionResult() {
        //language=java
        rewriteRun(
                java(
                        """
                                class MyObject {
                                    public String getSomeField() {
                                        return "X";
                                    }
                                }
                                """
                ),
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    MyObject myObject;

                                    void test() throws RuntimeException {
                                        new Expectations() {{
                                            myObject.getSomeField();
                                            result = new RuntimeException();
                                        }};
                                        myObject.getSomeField();
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.mockito.Mockito.when;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    MyObject myObject;

                                    void test() throws RuntimeException {
                                        when(myObject.getSomeField()).thenThrow(new RuntimeException());
                                        myObject.getSomeField();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void whenReturns() {
        //language=java
        rewriteRun(
                java(
                        """
                                class MyObject {
                                    public String getSomeField() {
                                        return "X";
                                    }
                                }
                                """
                ),
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    MyObject myObject;

                                    void test() throws RuntimeException {
                                        new Expectations() {{
                                            myObject.getSomeField();
                                            returns("foo", "bar");
                                        }};
                                        assertEquals("foo", myObject.getSomeField());
                                        assertEquals("bar", myObject.getSomeField());
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.junit.jupiter.api.Assertions.assertEquals;
                                import static org.mockito.Mockito.when;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    MyObject myObject;

                                    void test() throws RuntimeException {
                                        when(myObject.getSomeField()).thenReturn("foo", "bar");
                                        assertEquals("foo", myObject.getSomeField());
                                        assertEquals("bar", myObject.getSomeField());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void whenClassArgumentMatcher() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.List;

                                class MyObject {
                                    public String getSomeField(List<String> input) {
                                        return "X";
                                    }
                                    public String getSomeOtherField(Object input) {
                                        return "Y";
                                    }
                                    public String getSomeArrayField(Object input) {
                                        return "Z";
                                    }
                                }
                                """
                ),
                java(
                        """
                                import java.util.ArrayList;
                                import java.util.List;

                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                import static org.junit.jupiter.api.Assertions.assertNull;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    MyObject myObject;

                                    void test() {
                                        new Expectations() {{
                                            myObject.getSomeField((List<String>) any);
                                            result = null;
                                            myObject.getSomeOtherField((Object) any);
                                            result = null;
                                            myObject.getSomeArrayField((byte[]) any);
                                            result = null;
                                        }};
                                        assertNull(myObject.getSomeField(new ArrayList<>()));
                                        assertNull(myObject.getSomeOtherField(new Object()));
                                        assertNull(myObject.getSomeArrayField(new byte[0]));
                                    }
                                }
                                """,
                        """
                                import java.util.ArrayList;

                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.junit.jupiter.api.Assertions.assertNull;
                                import static org.mockito.Mockito.*;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    MyObject myObject;

                                    void test() {
                                        when(myObject.getSomeField(anyList())).thenReturn(null);
                                        when(myObject.getSomeOtherField(any(Object.class))).thenReturn(null);
                                        when(myObject.getSomeArrayField(any(byte[].class))).thenReturn(null);
                                        assertNull(myObject.getSomeField(new ArrayList<>()));
                                        assertNull(myObject.getSomeOtherField(new Object()));
                                        assertNull(myObject.getSomeArrayField(new byte[0]));
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void whenNoArguments() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.List;

                                class MyObject {
                                    public String getSomeField() {
                                        return "X";
                                    }
                                }
                                """
                ),
                java(
                        """
                                import java.util.ArrayList;
                                import java.util.List;

                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                import static org.junit.jupiter.api.Assertions.assertNull;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    MyObject myObject;

                                    void test() {
                                        new Expectations() {{
                                            myObject.getSomeField();
                                            result = null;
                                        }};
                                        assertNull(myObject.getSomeField());
                                    }
                                }
                                """,
                        """
                                import java.util.ArrayList;
                                import java.util.List;

                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.junit.jupiter.api.Assertions.assertNull;
                                import static org.mockito.Mockito.when;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    MyObject myObject;

                                    void test() {
                                        when(myObject.getSomeField()).thenReturn(null);
                                        assertNull(myObject.getSomeField());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void whenMixedArgumentMatcher() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.List;

                                class MyObject {
                                    public String getSomeField(String s, String s2, String s3, long l1) {
                                        return "X";
                                    }
                                }
                                """
                ),
                java(
                        """
                                import java.util.ArrayList;
                                import java.util.List;

                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                import static org.junit.jupiter.api.Assertions.assertNull;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    MyObject myObject;

                                    void test() {
                                        String bazz = "bazz";
                                        new Expectations() {{
                                            myObject.getSomeField("foo", anyString, bazz, 10L);
                                            result = null;
                                        }};
                                        assertNull(myObject.getSomeField("foo", "bar", bazz, 10L));
                                    }
                                }
                                """,
                        """
                                import java.util.ArrayList;
                                import java.util.List;

                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.junit.jupiter.api.Assertions.assertNull;
                                import static org.mockito.Mockito.*;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    MyObject myObject;

                                    void test() {
                                        String bazz = "bazz";
                                        when(myObject.getSomeField(eq("foo"), anyString(), eq(bazz), eq(10L))).thenReturn(null);
                                        assertNull(myObject.getSomeField("foo", "bar", bazz, 10L));
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void whenSetupStatements() {
        //language=java
        rewriteRun(
                java(
                        """
                                class MyObject {

                                    public String getSomeField(String s) {
                                        return "X";
                                    }
                                    public String getString() {
                                        return "Y";
                                    }
                                }
                                """
                ),
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    MyObject myObject;

                                    void test() {
                                        String a = "a";
                                        String s = "s";

                                        new Expectations() {{
                                            myObject.getSomeField(anyString);
                                            result = s;

                                            myObject.getString();
                                            result = a;
                                        }};

                                        assertEquals("s", myObject.getSomeField("foo"));
                                        assertEquals("a", myObject.getString());
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.junit.jupiter.api.Assertions.assertEquals;
                                import static org.mockito.Mockito.anyString;
                                import static org.mockito.Mockito.when;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    MyObject myObject;

                                    void test() {
                                        String a = "a";
                                        String s = "s";
                                        when(myObject.getSomeField(anyString())).thenReturn(s);
                                        when(myObject.getString()).thenReturn(a);

                                        assertEquals("s", myObject.getSomeField("foo"));
                                        assertEquals("a", myObject.getString());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void whenSetupStatements2() {
        //language=java
        rewriteRun(
                java(
                        """
                                class MyObject {
                                    public String getSomeField(String s) {
                                        return "X";
                                    }
                                }
                                """
                ),
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    MyObject myObject;

                                    void test() {
                                        String a = "a";
                                        new Expectations() {{
                                            myObject.getSomeField(anyString);
                                            String s = "s";
                                            String b = "b";
                                            result = s;
                                        }};

                                        assertEquals("s", myObject.getSomeField("foo"));
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.junit.jupiter.api.Assertions.assertEquals;
                                import static org.mockito.Mockito.anyString;
                                import static org.mockito.Mockito.when;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    MyObject myObject;

                                    void test() {
                                        String a = "a";
                                        String s = "s";
                                        String b = "b";
                                        when(myObject.getSomeField(anyString())).thenReturn(s);

                                        assertEquals("s", myObject.getSomeField("foo"));
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void whenTimes() {
        //language=java
        rewriteRun(
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    Object myObject;

                                    void test() {
                                        new Expectations() {{
                                            myObject.wait(anyLong, anyInt);
                                            times = 3;
                                        }};
                                        myObject.wait(10L, 10);
                                        myObject.wait(10L, 10);
                                        myObject.wait(10L, 10);
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.mockito.Mockito.*;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    Object myObject;

                                    void test() {
                                        myObject.wait(10L, 10);
                                        myObject.wait(10L, 10);
                                        myObject.wait(10L, 10);
                                        verify(myObject, times(3)).wait(anyLong(), anyInt());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void whenMinTimes() {
        //language=java
        rewriteRun(
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    Object myObject;

                                    void test() {
                                        new Expectations() {{
                                            myObject.wait(anyLong, anyInt);
                                            minTimes = 2;
                                        }};
                                        myObject.wait(10L, 10);
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.mockito.Mockito.*;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    Object myObject;

                                    void test() {
                                        myObject.wait(10L, 10);
                                        verify(myObject, atLeast(2)).wait(anyLong(), anyInt());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void whenMaxTimes() {
        //language=java
        rewriteRun(
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    Object myObject;

                                    void test() {
                                        new Expectations() {{
                                            myObject.wait(anyLong, anyInt);
                                            maxTimes = 5;
                                        }};
                                        myObject.wait(10L, 10);
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.mockito.Mockito.*;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    Object myObject;

                                    void test() {
                                        myObject.wait(10L, 10);
                                        verify(myObject, atMost(5)).wait(anyLong(), anyInt());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void whenMinTimesMaxTimes() {
        //language=java
        rewriteRun(
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    Object myObject;

                                    void test() {
                                        new Expectations() {{
                                            myObject.wait(anyLong, anyInt);
                                            minTimes = 1;
                                            maxTimes = 3;
                                        }};
                                        myObject.wait(10L, 10);
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.mockito.Mockito.*;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    Object myObject;

                                    void test() {
                                        myObject.wait(10L, 10);
                                        verify(myObject, atLeast(1)).wait(anyLong(), anyInt());
                                        verify(myObject, atMost(3)).wait(anyLong(), anyInt());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void whenSpy() {
        //language=java
        rewriteRun(
                java(
                        """
                                class MyObject {
                                    public String getSomeField() {
                                        return "X";
                                    }
                                }
                                """
                ),
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Tested;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Tested
                                    MyObject myObject;

                                    void test() {
                                        new Expectations(myObject) {{
                                            myObject.getSomeField();
                                            result = "foo";
                                        }};
                                        assertEquals("foo", myObject.getSomeField());
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.InjectMocks;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.junit.jupiter.api.Assertions.assertEquals;
                                import static org.mockito.Mockito.when;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @InjectMocks
                                    MyObject myObject;

                                    void test() {
                                        when(myObject.getSomeField()).thenReturn("foo");
                                        assertEquals("foo", myObject.getSomeField());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void whenMultipleStatements() {
        //language=java
        rewriteRun(
                java(
                        """
                                class MyObject {
                                    public String getSomeStringField(String input, long otherInput) {
                                        return "X";
                                    }
                                    public int getSomeIntField() {
                                        return 0;
                                    }
                                    public Object getSomeObjectField() {
                                        return new Object();
                                    }
                                    public void doSomething() {}
                                }
                                """
                ),
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                import static org.junit.jupiter.api.Assertions.assertEquals;
                                import static org.junit.jupiter.api.Assertions.assertNull;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    Object myObject;

                                    @Mocked
                                    MyObject myOtherObject;

                                    void test() {
                                        new Expectations() {{
                                            myObject.hashCode();
                                            result = 10;
                                            myOtherObject.getSomeObjectField();
                                            result = null;
                                            myObject.wait(anyLong, anyInt);
                                            myOtherObject.getSomeStringField(anyString, anyLong);
                                            result = "foo";
                                        }};
                                        assertEquals(10, myObject.hashCode());
                                        assertNull(myOtherObject.getSomeObjectField());
                                        myObject.wait(10L, 10);
                                        assertEquals("foo", myOtherObject.getSomeStringField("bar", 10L));
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.junit.jupiter.api.Assertions.assertEquals;
                                import static org.junit.jupiter.api.Assertions.assertNull;
                                import static org.mockito.Mockito.*;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    Object myObject;

                                    @Mock
                                    MyObject myOtherObject;

                                    void test() {
                                        when(myObject.hashCode()).thenReturn(10);
                                        when(myOtherObject.getSomeObjectField()).thenReturn(null);
                                        when(myOtherObject.getSomeStringField(anyString(), anyLong())).thenReturn("foo");
                                        assertEquals(10, myObject.hashCode());
                                        assertNull(myOtherObject.getSomeObjectField());
                                        myObject.wait(10L, 10);
                                        assertEquals("foo", myOtherObject.getSomeStringField("bar", 10L));
                                        verify(myObject).wait(anyLong(), anyInt());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void whenMultipleExpectations() {
        //language=java
        rewriteRun(
                java(
                        """
                                class MyObject {
                                    public String getSomeStringField() {
                                        return "X";
                                    }
                                }
                                """
                ),
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                import static org.junit.jupiter.api.Assertions.assertEquals;
                                import static org.junit.jupiter.api.Assertions.assertNull;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    MyObject myObject;

                                    void test() {
                                        new Expectations() {{
                                            myObject.getSomeStringField();
                                            result = "a";
                                        }};
                                        assertEquals("a", myObject.getSomeStringField());
                                        new Expectations() {{
                                            myObject.getSomeStringField();
                                            result = "b";
                                        }};
                                        assertEquals("b", myObject.getSomeStringField());
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.junit.jupiter.api.Assertions.assertEquals;
                                import static org.junit.jupiter.api.Assertions.assertNull;
                                import static org.mockito.Mockito.when;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    MyObject myObject;

                                    void test() {
                                        when(myObject.getSomeStringField()).thenReturn("a");
                                        assertEquals("a", myObject.getSomeStringField());
                                        when(myObject.getSomeStringField()).thenReturn("b");
                                        assertEquals("b", myObject.getSomeStringField());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void whenMultipleBlockInSingleExpectation() {
        //language=java
        rewriteRun(
                java(
                        """
                                class MyObject {
                                    public String getX() {
                                        return "X";
                                    }
                                    public String getY() {
                                        return "Y";
                                    }
                                }
                                """
                ),
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                import static org.junit.jupiter.api.Assertions.assertEquals;
                                import static org.junit.jupiter.api.Assertions.assertNull;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    MyObject myObject;

                                    void test() {
                                        new Expectations() {
                                          {
                                            myObject.getX();
                                            result = "x1";
                                          }
                                          {
                                            myObject.getY();
                                            result = "y1";
                                          }
                                        };
                                        assertEquals("x1", myObject.getX());
                                        assertEquals("y1", myObject.getY());
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.junit.jupiter.api.Assertions.assertEquals;
                                import static org.junit.jupiter.api.Assertions.assertNull;
                                import static org.mockito.Mockito.when;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    MyObject myObject;

                                    void test() {
                                        when(myObject.getX()).thenReturn("x1");
                                        when(myObject.getY()).thenReturn("y1");
                                        assertEquals("x1", myObject.getX());
                                        assertEquals("y1", myObject.getY());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void whenMultipleExpectationsNoResults() {
        //language=java
        rewriteRun(
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                import static org.junit.jupiter.api.Assertions.assertEquals;
                                import static org.junit.jupiter.api.Assertions.assertNull;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    Object myObject;

                                    void test() {
                                        new Expectations() {{
                                            myObject.wait(anyLong);
                                        }};
                                        myObject.wait(1L);
                                        new Expectations() {{
                                            myObject.wait();
                                        }};
                                        myObject.wait();
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.junit.jupiter.api.Assertions.assertEquals;
                                import static org.junit.jupiter.api.Assertions.assertNull;
                                import static org.mockito.Mockito.anyLong;
                                import static org.mockito.Mockito.verify;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    Object myObject;

                                    void test() {
                                        myObject.wait(1L);
                                        myObject.wait();
                                        verify(myObject).wait(anyLong());
                                        verify(myObject).wait();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void whenWithRedundantThisModifier() {
        //language=java
        rewriteRun(
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                import static org.junit.jupiter.api.Assertions.assertEquals;
                                import static org.junit.jupiter.api.Assertions.assertNull;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    Object myObject;

                                    void test() {
                                        new Expectations() {{
                                            myObject.wait(this.anyLong, anyInt);
                                        }};
                                        myObject.wait();
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.junit.jupiter.api.Assertions.assertEquals;
                                import static org.junit.jupiter.api.Assertions.assertNull;
                                import static org.mockito.Mockito.*;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    Object myObject;

                                    void test() {
                                        myObject.wait();
                                        verify(myObject).wait(anyLong(), anyInt());
                                    }
                                }
                                """
                )
        );
    }

    @Disabled("Comments inside an `Expectations` block are not migrated yet")
    @Test
    void whenComments() {
        //language=java
        rewriteRun(
                java(
                        """
                                class MyObject {
                                    public String getSomeStringField() {
                                        return "X";
                                    }
                                }
                                """
                ),
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                import static org.junit.jupiter.api.Assertions.assertEquals;
                                import static org.junit.jupiter.api.Assertions.assertNull;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    MyObject myObject;

                                    void test() {
                                        new Expectations() {{
                                            // comments for this line below
                                            myObject.getSomeStringField();
                                            result = "a";
                                        }};
                                        assertEquals("a", myObject.getSomeStringField());
                                        new Expectations() {{
                                            myObject.getSomeStringField();
                                            result = "b";
                                        }};
                                        assertEquals("b", myObject.getSomeStringField());
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.junit.jupiter.api.Assertions.assertEquals;
                                import static org.junit.jupiter.api.Assertions.assertNull;
                                import static org.mockito.Mockito.when;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    MyObject myObject;

                                    void test() {
                                        // comments for this line below
                                        when(myObject.getSomeStringField()).thenReturn("a");
                                        assertEquals("a", myObject.getSomeStringField());
                                        when(myObject.getSomeStringField()).thenReturn("b");
                                        assertEquals("b", myObject.getSomeStringField());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void whenEmptyBlock() {
        //language=java
        rewriteRun(
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    Object myObject;

                                    void test() {
                                        new Expectations() {{
                                        }};
                                        myObject.wait(1L);
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    Object myObject;

                                    void test() {
                                        myObject.wait(1L);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void setupStatementVariableNameConflict() {
        //language=java
        rewriteRun(
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    Object myObject;

                                    void test() {
                                        new Expectations() {{
                                            String s = "setup";
                                            myObject.toString();
                                            result = "foo";
                                        }};
                                        String s = "test";
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.mockito.Mockito.when;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    Object myObject;

                                    void test() {
                                        {
                                            String s = "setup";
                                            when(myObject.toString()).thenReturn("foo");
                                        }
                                        String s = "test";
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void setupStatementNamedLikeALaterLoopVariable() {
        //language=java
        rewriteRun(
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                import java.util.List;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    Object myObject;

                                    void test(List<String> list) {
                                        new Expectations() {{
                                            String s = "setup";
                                            myObject.toString();
                                            result = s;
                                        }};
                                        for (String s : list) {
                                            System.out.println(s);
                                        }
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import java.util.List;

                                import static org.mockito.Mockito.when;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    Object myObject;

                                    void test(List<String> list) {
                                        {
                                            String s = "setup";
                                            when(myObject.toString()).thenReturn(s);
                                        }
                                        for (String s : list) {
                                            System.out.println(s);
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void setupStatementNamedLikeOneInALaterExpectations() {
        //language=java
        rewriteRun(
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    Object myObject;

                                    void test() {
                                        new Expectations() {{
                                            String s = "first";
                                            myObject.toString();
                                            result = s;
                                        }};
                                        myObject.toString();
                                        new Expectations() {{
                                            String s = "second";
                                            myObject.toString();
                                            result = s;
                                        }};
                                        myObject.toString();
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.mockito.Mockito.when;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    Object myObject;

                                    void test() {
                                        {
                                            String s = "first";
                                            when(myObject.toString()).thenReturn(s);
                                        }
                                        myObject.toString();
                                        String s = "second";
                                        when(myObject.toString()).thenReturn(s);
                                        myObject.toString();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void stubReadingAnArgumentMatcherStaysInItsBlock() {
        //language=java
        rewriteRun(
                // The static stub becomes mockStatic in a second cycle, whose template parser cannot see `Collaborator` in
                // the other file, so the identifier it writes has no type
                spec -> spec.expectedCyclesThatMakeChanges(2)
                        .recipeQualityValidation(RecipeQualityValidation.all().types(TypeValidation.all().identifiers(false))),
                java(
                        """
                                class Collaborator {
                                    static String staticMethod(int i) {
                                        return "";
                                    }
                                }
                                """
                ),
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    Collaborator collaborator;

                                    void test() {
                                        new Expectations() {{
                                            Collaborator.staticMethod(anyInt);
                                            result = "x";
                                        }};
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.MockedStatic;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.mockito.Mockito.mockStatic;
                                import static org.mockito.Mockito.anyInt;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    Collaborator collaborator;

                                    void test() {
                                        try (MockedStatic<Collaborator> mockCollaborator1 = mockStatic(Collaborator.class)) {
                                            mockCollaborator1.when(() -> Collaborator.staticMethod(anyInt())).thenReturn("x");
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void setupStatementNamedLikeAFieldReadLater() {
        //language=java
        rewriteRun(
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    Object myObject;
                                    String s = "field";

                                    void test() {
                                        new Expectations() {{
                                            String s = "setup";
                                            myObject.toString();
                                            result = s;
                                        }};
                                        System.out.println(s);
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.mockito.Mockito.when;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    Object myObject;
                                    String s = "field";

                                    void test() {
                                        {
                                            String s = "setup";
                                            when(myObject.toString()).thenReturn(s);
                                        }
                                        System.out.println(s);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void setupStatementNamedLikeAParameterOrAnEarlierLocal() {
        //language=java
        rewriteRun(
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    Object myObject;

                                    void test(String a) {
                                        String b = "test";
                                        new Expectations() {{
                                            String a = "setupA";
                                            String b = "setupB";
                                            myObject.toString();
                                            result = a + b;
                                        }};
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.mockito.Mockito.when;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    Object myObject;

                                    void test(String a) {
                                        String b = "test";
                                        String a1 = "setupA";
                                        String b1 = "setupB";
                                        when(myObject.toString()).thenReturn(a1 + b1);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void setupStatementNamedLikeOneInASiblingBlock() {
        //language=java
        rewriteRun(
                java(
                        """
                                class MyObject {
                                    public String getX() {
                                        return "X";
                                    }
                                    public String getY() {
                                        return "Y";
                                    }
                                }
                                """
                ),
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    MyObject myObject;

                                    void test() {
                                        new Expectations() {
                                          {
                                            String s = "x";
                                            myObject.getX();
                                            result = s;
                                          }
                                          {
                                            String s = "y";
                                            myObject.getY();
                                            result = s;
                                          }
                                        };
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.mockito.Mockito.when;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    MyObject myObject;

                                    void test() {
                                        String s = "x";
                                        String s1 = "y";
                                        when(myObject.getX()).thenReturn(s);
                                        when(myObject.getY()).thenReturn(s1);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void setupStatementNamedLikeAParameterKeptInItsBlock() {
        //language=java
        rewriteRun(
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                import java.util.List;

                                @ExtendWith(JMockitExtension.class)
                                class MyTest {
                                    @Mocked
                                    Object myObject;

                                    void test(String a, List<String> list) {
                                        new Expectations() {{
                                            String a = "setupA";
                                            String s = "setupS";
                                            myObject.toString();
                                            result = a + s;
                                        }};
                                        for (String s : list) {
                                            System.out.println(s);
                                        }
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import java.util.List;

                                import static org.mockito.Mockito.when;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    Object myObject;

                                    void test(String a, List<String> list) {
                                        {
                                            String a1 = "setupA";
                                            String s = "setupS";
                                            when(myObject.toString()).thenReturn(a1 + s);
                                        }
                                        for (String s : list) {
                                            System.out.println(s);
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void emptyExpectationsBlockDoesNotCrash() {
        // Regression test for issue #687 - empty Expectations block caused IndexOutOfBoundsException
        //language=java
        rewriteRun(
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import org.junit.jupiter.api.Test;

                                class MyTest {
                                    @Mocked
                                    private MyInterface myMock;

                                    @Test
                                    void test() {
                                        new Expectations() {{}};
                                    }

                                    interface MyInterface {
                                        String doSomething();
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                @ExtendWith(MockitoExtension.class)
                                class MyTest {
                                    @Mock
                                    private MyInterface myMock;

                                    @Test
                                    void test() {
                                    }

                                    interface MyInterface {
                                        String doSomething();
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/844")
    @Test
    void setupStatementVariableUsedInResultAndTestCode() {
        // Regression test for issue #844 - variables declared in Expectations block should be accessible
        // to when() calls when there's a variable name conflict with test code
        //language=java
        rewriteRun(
                java(
                        """
                                class Config {
                                    private String value;
                                    private String name;

                                    public String getValue() {
                                        return value;
                                    }

                                    public void setValue(String value) {
                                        this.value = value;
                                    }

                                    public String getName() {
                                        return name;
                                    }

                                    public void setName(String name) {
                                        this.name = name;
                                    }
                                }
                                """
                ),
                java(
                        """
                                import mockit.Expectations;
                                import mockit.Mocked;
                                import mockit.integration.junit5.JMockitExtension;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                @ExtendWith(JMockitExtension.class)
                                public class SameNameTest {
                                    @Mocked
                                    Config config;

                                    void testFoo() {
                                        new Expectations() {{
                                            String res = "mockedValue";
                                            config.getValue();
                                            result = res;

                                            String name = "mockedName";
                                            config.getName();
                                            result = name;
                                        }};

                                        String res = config.getValue();
                                        assertEquals("mockedValue", res);

                                        String name = config.getName();
                                        assertEquals("mockedName", name);
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.extension.ExtendWith;
                                import org.mockito.Mock;
                                import org.mockito.junit.jupiter.MockitoExtension;

                                import static org.junit.jupiter.api.Assertions.assertEquals;
                                import static org.mockito.Mockito.when;

                                @ExtendWith(MockitoExtension.class)
                                public class SameNameTest {
                                    @Mock
                                    Config config;

                                    void testFoo() {
                                        {
                                            String res = "mockedValue";
                                            when(config.getValue()).thenReturn(res);

                                            String name = "mockedName";
                                            when(config.getName()).thenReturn(name);
                                        }

                                        String res = config.getValue();
                                        assertEquals("mockedValue", res);

                                        String name = config.getName();
                                        assertEquals("mockedName", name);
                                    }
                                }
                                """
                )
        );
    }
}
