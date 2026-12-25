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
import org.openrewrite.test.TypeValidation;

import static org.openrewrite.java.Assertions.java;

class ParameterizedRunnerToParameterizedTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "junit-4", "hamcrest-3"))
                .recipe(new ParameterizedRunnerToParameterized());
    }

    @DocumentExample
    @Test
    void parameterizedTestToParameterizedTestsWithMethodSource() {
        //language=java
        rewriteRun(
                spec -> spec.typeValidationOptions(TypeValidation.none()),
                java(
                        """
                                import org.junit.Test;
                                import org.junit.runner.RunWith;
                                import org.junit.runners.Parameterized;
                                import org.junit.runners.Parameterized.Parameters;

                                import java.util.Arrays;
                                import java.util.List;

                                @RunWith(Parameterized.class)
                                public class VetTests {

                                    private String firstName;
                                    private String lastName;
                                    private Integer id;

                                    public VetTests(String firstName, String lastName, Integer id) {
                                        this.firstName = firstName;
                                        this.lastName = lastName;
                                        this.id = id;
                                    }

                                    @Test
                                    public void testSerialization() {
                                        Vet vet = new Vet();
                                        vet.setFirstName(firstName);
                                        vet.setLastName(lastName);
                                        vet.setId(id);
                                    }

                                    @Parameters
                                    public static List<Object[]> parameters() {
                                        return Arrays.asList(
                                            new Object[] { "Otis", "TheDog", 124 },
                                            new Object[] { "Garfield", "TheBoss", 126 });
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.params.ParameterizedTest;
                                import org.junit.jupiter.params.provider.MethodSource;

                                import java.util.Arrays;
                                import java.util.List;

                                public class VetTests {

                                    private String firstName;
                                    private String lastName;
                                    private Integer id;

                                    public void initVetTests(String firstName, String lastName, Integer id) {
                                        this.firstName = firstName;
                                        this.lastName = lastName;
                                        this.id = id;
                                    }

                                    @MethodSource("parameters")
                                    @ParameterizedTest
                                    public void testSerialization(String firstName, String lastName, Integer id) {
                                        initVetTests(firstName, lastName, id);
                                        Vet vet = new Vet();
                                        vet.setFirstName(firstName);
                                        vet.setLastName(lastName);
                                        vet.setId(id);
                                    }

                                    public static List<Object[]> parameters() {
                                        return Arrays.asList(
                                            new Object[] { "Otis", "TheDog", 124 },
                                            new Object[] { "Garfield", "TheBoss", 126 });
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void parametersNameHasParameters() {
        //language=java
        rewriteRun(
                spec -> spec.typeValidationOptions(TypeValidation.none()),
                java(
                        """
                                package abc;
                                public class Vet {
                                    private Integer id;
                                    private String firstName;
                                    private String lastName;
                                    public void setId(Integer id) {
                                        this.id = id;
                                    }
                                    public void setFirstName(String firstName) {
                                        this.firstName = firstName;
                                    }
                                    public void setLastName(String lastName) {
                                        this.lastName = lastName;
                                    }
                                }
                                """
                ),
                java(
                        """
                                package abc;

                                import org.junit.Test;
                                import org.junit.runner.RunWith;
                                import org.junit.runners.*;
                                import org.junit.runners.Parameterized.Parameters;

                                import java.util.Arrays;
                                import java.util.List;

                                @RunWith(Parameterized.class)
                                public class VetTests {

                                    private String firstName;
                                    private String lastName;
                                    private Integer id;

                                    public VetTests(String firstName, String lastName, Integer id) {
                                        this.firstName = firstName;
                                        this.lastName = lastName;
                                        this.id = id;
                                    }

                                    @Test
                                    public void testSerialization() {
                                        Vet vet = new Vet();
                                        vet.setFirstName(firstName);
                                        vet.setLastName(lastName);
                                        vet.setId(id);
                                    }

                                    @Parameters(name="{index}: {0} {1} - {2}")
                                    public static List<Object[]> parameters() {
                                        return Arrays.asList(
                                            new Object[] { "Otis", "TheDog", 124 },
                                            new Object[] { "Garfield", "TheBoss", 126 });
                                    }
                                }
                                """,
                        """
                                package abc;

                                import org.junit.jupiter.params.ParameterizedTest;
                                import org.junit.jupiter.params.provider.MethodSource;

                                import java.util.Arrays;
                                import java.util.List;

                                public class VetTests {

                                    private String firstName;
                                    private String lastName;
                                    private Integer id;

                                    public void initVetTests(String firstName, String lastName, Integer id) {
                                        this.firstName = firstName;
                                        this.lastName = lastName;
                                        this.id = id;
                                    }

                                    @MethodSource("parameters")
                                    @ParameterizedTest(name = "{index}: {0} {1} - {2}")
                                    public void testSerialization(String firstName, String lastName, Integer id) {
                                        initVetTests(firstName, lastName, id);
                                        Vet vet = new Vet();
                                        vet.setFirstName(firstName);
                                        vet.setLastName(lastName);
                                        vet.setId(id);
                                    }

                                    public static List<Object[]> parameters() {
                                        return Arrays.asList(
                                            new Object[] { "Otis", "TheDog", 124 },
                                            new Object[] { "Garfield", "TheBoss", 126 });
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void parameterizedFieldInjectionToParameterizedTest() {
        //language=java
        rewriteRun(
                spec -> spec.typeValidationOptions(TypeValidation.none()),
                java(
                        """
                                import org.junit.Before;
                                import org.junit.Test;
                                import org.junit.runner.RunWith;
                                import org.junit.runners.Parameterized;
                                import org.junit.runners.Parameterized.Parameter;
                                import org.junit.runners.Parameterized.Parameters;

                                import java.util.Arrays;
                                import java.util.List;
                                import java.util.Map;

                                @RunWith(Parameterized.class)
                                public class RewriteTests {
                                    @Parameter(value = 1)
                                    public String name;
                                    @Parameter(2)
                                    public String nickName;
                                    @Parameter()
                                    public Integer id;
                                    @Parameter(3)
                                    public Map<String, String> stuff;

                                    @Parameterized.Parameters(name = "{index}: {0} {1} - {2}")
                                    public static List<Object[]> parameters() {
                                        return Arrays.asList(new Object[]{124, "Otis", "TheDog", Map.of("toys", "ball", "treats", "bacon")}, new Object[]{126, "Garfield", "TheBoss", Map.of("toys", "yarn", "treats", "fish")});
                                    }

                                    @Before
                                    public void setUp() {}

                                    @Test
                                    public void checkName() {
                                    }
                                }
                                """,
                        """
                                import org.junit.Before;
                                import org.junit.jupiter.params.ParameterizedTest;
                                import org.junit.jupiter.params.provider.MethodSource;

                                import java.util.Arrays;
                                import java.util.List;
                                import java.util.Map;

                                public class RewriteTests {
                                    public String name;
                                    public String nickName;
                                    public Integer id;
                                    public Map<String, String> stuff;

                                    public static List<Object[]> parameters() {
                                        return Arrays.asList(new Object[]{124, "Otis", "TheDog", Map.of("toys", "ball", "treats", "bacon")}, new Object[]{126, "Garfield", "TheBoss", Map.of("toys", "yarn", "treats", "fish")});
                                    }

                                    @Before
                                    public void setUp() {}

                                    @MethodSource("parameters")
                                    @ParameterizedTest(name = "{index}: {0} {1} - {2}")
                                    public void checkName(Integer id, String name, String nickName, Map<String, String> stuff) {
                                        initRewriteTests(id, name, nickName, stuff);
                                    }

                                    public void initRewriteTests(Integer id, String name, String nickName, Map<String, String> stuff) {
                                        this.id = id;
                                        this.name = name;
                                        this.nickName = nickName;
                                        this.stuff = stuff;
                                        this.setUp();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void paramsAreFinalFields() {
        //language=java
        rewriteRun(
                spec -> spec.typeValidationOptions(TypeValidation.none()),
                java(
                        """
                                import java.util.ArrayList;
                                import java.util.List;

                                import org.junit.Test;
                                import org.junit.runner.RunWith;
                                import org.junit.runners.Parameterized;
                                import org.junit.runners.Parameterized.Parameters;

                                @RunWith(Parameterized.class)
                                public class DateFormatTests {
                                    private static final String DATE_FORMAT = "yyyy-MM-dd HH:mm:ss.S z";
                                    private final String input;
                                    private final String output;
                                    private final int hour;

                                    public DateFormatTests(String pattern, String input, String output, int hourForTest) {
                                        this.output = output;
                                        this.input = input;
                                        hour = hourForTest;
                                    }

                                    @Test
                                    public void testDateFormat() {
                                    }

                                    @Parameters
                                    public static List<Object[]> data() {
                                        List<Object[]> params = new ArrayList<>();
                                        params.add(new Object[]{DATE_FORMAT, "1970-01-01 11:20:34.0 GMT", "1970-01-01 11:20:34.0 GMT", 11});
                                        return params;
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.params.ParameterizedTest;
                                import org.junit.jupiter.params.provider.MethodSource;

                                import java.util.ArrayList;
                                import java.util.List;

                                public class DateFormatTests {
                                    private static final String DATE_FORMAT = "yyyy-MM-dd HH:mm:ss.S z";
                                    private String input;
                                    private String output;
                                    private int hour;

                                    public void initDateFormatTests(String pattern, String input, String output, int hourForTest) {
                                        this.output = output;
                                        this.input = input;
                                        hour = hourForTest;
                                    }

                                    @MethodSource("data")
                                    @ParameterizedTest
                                    public void testDateFormat(String pattern, String input, String output, int hourForTest) {
                                        initDateFormatTests(pattern, input, output, hourForTest);
                                    }

                                    public static List<Object[]> data() {
                                        List<Object[]> params = new ArrayList<>();
                                        params.add(new Object[]{DATE_FORMAT, "1970-01-01 11:20:34.0 GMT", "1970-01-01 11:20:34.0 GMT", 11});
                                        return params;
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/163")
    @SuppressWarnings("NewClassNamingConvention")
    @Test
    void nestedRunners() {
        //language=java
        rewriteRun(
                spec -> spec.typeValidationOptions(TypeValidation.none()),
                java(
                        """
                                import java.util.Collection;
                                import java.util.ArrayList;
                                import java.util.List;
                                import org.junit.Assert;
                                import org.junit.BeforeClass;
                                import org.junit.Test;
                                import org.junit.runner.RunWith;
                                import org.junit.runners.Parameterized;

                                public class NestedTests {
                                    @BeforeClass
                                    public static void setup() {
                                    }

                                    public static abstract class T1 extends NestedTests {
                                        final String path;
                                        public T1(String path) {
                                            this.path = path;
                                        }
                                        @Test
                                        public void test() {
                                            Assert.assertNotNull(path);
                                        }
                                    }

                                    static List<Object[]> valuesDataProvider() {
                                        List<Object[]> params = new ArrayList<>();
                                            params.add(new Object[] { "1", "2" });
                                            return params;
                                    }

                                    @RunWith(Parameterized.class)
                                    public static class I1 extends T1 {
                                        @Parameterized.Parameters(name = "{index}: {0}[{1}] = {2}")
                                        public static Collection<Object[]> data1() {
                                            return valuesDataProvider();
                                        }
                                        public I1(String path) {
                                            super(path);
                                        }
                                        @Test
                                        public void testI() {
                                            Assert.assertNotNull(path);
                                        }
                                    }

                                    @RunWith(Parameterized.class)
                                    public static class I2 extends NestedTests {
                                        @Parameterized.Parameters(name = "{index}: {0}[{1}] = {2}")
                                        public static Collection<Object[]> data2() {
                                            return valuesDataProvider();
                                        }
                                        final String path;
                                        public I2(String path) {
                                            this.path = path;
                                        }
                                        @Test
                                        public void testI2() {
                                            Assert.assertNotNull(path);
                                        }
                                    }
                                }
                                """,
                        """
                                import java.util.Collection;
                                import java.util.ArrayList;
                                import java.util.List;
                                import org.junit.Assert;
                                import org.junit.BeforeClass;
                                import org.junit.Test;
                                import org.junit.jupiter.params.ParameterizedTest;
                                import org.junit.jupiter.params.provider.MethodSource;

                                public class NestedTests {
                                    @BeforeClass
                                    public static void setup() {
                                    }

                                    public static abstract class T1 extends NestedTests {
                                        final String path;
                                        public T1(String path) {
                                            this.path = path;
                                        }
                                        @Test
                                        public void test() {
                                            Assert.assertNotNull(path);
                                        }
                                    }

                                    static List<Object[]> valuesDataProvider() {
                                        List<Object[]> params = new ArrayList<>();
                                            params.add(new Object[] { "1", "2" });
                                            return params;
                                    }

                                    public static class I1 extends T1 {
                                        public static Collection<Object[]> data1() {
                                            return valuesDataProvider();
                                        }

                                        public void initI1(String path) {
                                        }

                                        @MethodSource("data1")
                                        @ParameterizedTest(name = "{index}: {0}[{1}] = {2}")
                                        public void testI(String path) {
                                            initI1(path);
                                            Assert.assertNotNull(path);
                                        }
                                    }

                                    public static class I2 extends NestedTests {
                                        public static Collection<Object[]> data2() {
                                            return valuesDataProvider();
                                        }
                                        String path;

                                        public void initI2(String path) {
                                            this.path = path;
                                        }

                                        @MethodSource("data2")
                                        @ParameterizedTest(name = "{index}: {0}[{1}] = {2}")
                                        public void testI2(String path) {
                                            initI2(path);
                                            Assert.assertNotNull(path);
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/333")
    @Test
    void parameterizedTestWithEmptyConstructor() {
        rewriteRun(
                //language=java
                java(
                        """
                                import java.util.Arrays;
                                import java.util.Collection;
                                import org.junit.runners.Parameterized;

                                class SampleTestClass {
                                    @Parameterized.Parameter(value = 0)
                                    public int num1;
                                    @Parameterized.Parameter(value = 1)
                                    public int num2;
                                    @Parameterized.Parameter(value = 2)
                                    public int num3;

                                    public SampleTestClass() {
                                    }

                                    @Parameterized.Parameters
                                    public static Collection<Object[]> data() {
                                        return Arrays.asList(new Object[][]{
                                                {1, 2, 3},
                                                {4, 5, 6}
                                        });
                                    }
                                }
                                """,
                        """
                                import java.util.Arrays;
                                import java.util.Collection;

                                class SampleTestClass {
                                    public int num1;
                                    public int num2;
                                    public int num3;

                                    public SampleTestClass() {
                                    }

                                    public static Collection<Object[]> data() {
                                        return Arrays.asList(new Object[][]{
                                                {1, 2, 3},
                                                {4, 5, 6}
                                        });
                                    }

                                    public void initSampleTestClass(int num1, int num2, int num3) {
                                        this.num1 = num1;
                                        this.num2 = num2;
                                        this.num3 = num3;
                                    }
                                }
                                """
                ));
    }

    @Test
    void methodSourceWithSuperCall() {
        //language=java
        rewriteRun(
                spec -> spec.typeValidationOptions(TypeValidation.none()),
                java(
                        """
                                import org.junit.Test;
                                import org.junit.runner.RunWith;
                                import org.junit.runners.Parameterized;
                                import org.junit.runners.Parameterized.Parameters;

                                import java.util.Arrays;
                                import java.util.List;

                                @RunWith(Parameterized.class)
                                public class VetTests {

                                    private String firstName;
                                    private String lastName;
                                    private Integer id;

                                    public VetTests(String firstName, String lastName, Integer id) {
                                        super();
                                        this.firstName = firstName;
                                        this.lastName = lastName;
                                        this.id = id;
                                    }

                                    @Test
                                    public void testSerialization() {
                                        Vet vet = new Vet();
                                        vet.setFirstName(firstName);
                                        vet.setLastName(lastName);
                                        vet.setId(id);
                                    }

                                    @Parameters
                                    public static List<Object[]> parameters() {
                                        return Arrays.asList(
                                            new Object[] { "Otis", "TheDog", 124 },
                                            new Object[] { "Garfield", "TheBoss", 126 });
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.params.ParameterizedTest;
                                import org.junit.jupiter.params.provider.MethodSource;

                                import java.util.Arrays;
                                import java.util.List;

                                public class VetTests {

                                    private String firstName;
                                    private String lastName;
                                    private Integer id;

                                    public void initVetTests(String firstName, String lastName, Integer id) {
                                        this.firstName = firstName;
                                        this.lastName = lastName;
                                        this.id = id;
                                    }

                                    @MethodSource("parameters")
                                    @ParameterizedTest
                                    public void testSerialization(String firstName, String lastName, Integer id) {
                                        initVetTests(firstName, lastName, id);
                                        Vet vet = new Vet();
                                        vet.setFirstName(firstName);
                                        vet.setLastName(lastName);
                                        vet.setId(id);
                                    }

                                    public static List<Object[]> parameters() {
                                        return Arrays.asList(
                                            new Object[] { "Otis", "TheDog", 124 },
                                            new Object[] { "Garfield", "TheBoss", 126 });
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/1080")
    @Test
    void constructorsOfNestedTypesAreNotConverted() {
        //language=java
        rewriteRun(
                spec -> spec.typeValidationOptions(TypeValidation.none()),
                java(
                        """
                                import org.junit.Test;
                                import org.junit.runner.RunWith;
                                import org.junit.runners.Parameterized;
                                import org.junit.runners.Parameterized.Parameters;

                                import java.util.Arrays;
                                import java.util.List;

                                @RunWith(Parameterized.class)
                                public class MyTest {

                                    private String input;

                                    public MyTest(String input) {
                                        this.input = input;
                                    }

                                    @Parameters
                                    public static List<Object[]> data() {
                                        return Arrays.asList(new Object[][]{{"a"}, {"b"}});
                                    }

                                    enum Status {
                                        OK("ok"),
                                        BAD("bad");

                                        private final String label;

                                        Status(String label) {
                                            this.label = label;
                                        }
                                    }

                                    static class Helper {
                                        private final String name;

                                        Helper(String name) {
                                            this.name = name;
                                        }

                                        @Test
                                        public void helperTest() {
                                            assert name != null;
                                        }
                                    }

                                    @Test
                                    public void test() {
                                        assert input != null;
                                    }
                                }
                                """,
                        """
                                import org.junit.Test;
                                import org.junit.jupiter.params.ParameterizedTest;
                                import org.junit.jupiter.params.provider.MethodSource;

                                import java.util.Arrays;
                                import java.util.List;

                                public class MyTest {

                                    private String input;

                                    public void initMyTest(String input) {
                                        this.input = input;
                                    }

                                    public static List<Object[]> data() {
                                        return Arrays.asList(new Object[][]{{"a"}, {"b"}});
                                    }

                                    enum Status {
                                        OK("ok"),
                                        BAD("bad");

                                        private final String label;

                                        Status(String label) {
                                            this.label = label;
                                        }
                                    }

                                    static class Helper {
                                        private final String name;

                                        Helper(String name) {
                                            this.name = name;
                                        }

                                        @Test
                                        public void helperTest() {
                                            assert name != null;
                                        }
                                    }

                                    @MethodSource("data")
                                    @ParameterizedTest
                                    public void test(String input) {
                                        initMyTest(input);
                                        assert input != null;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void testsThrowWhatTheConstructorThrew() {
        //language=java
        rewriteRun(
                spec -> spec.typeValidationOptions(TypeValidation.none()),
                java(
                        """
                                import org.junit.Test;
                                import org.junit.runner.RunWith;
                                import org.junit.runners.Parameterized;
                                import org.junit.runners.Parameterized.Parameters;

                                import java.util.Arrays;
                                import java.util.List;

                                @RunWith(Parameterized.class)
                                public class AdapterTests {

                                    private Object adapter;

                                    public AdapterTests(Class<?> type) throws Exception {
                                        this.adapter = type.newInstance();
                                    }

                                    @Test
                                    public void testCreated() {
                                        adapter.hashCode();
                                    }

                                    @Parameters
                                    public static List<Object[]> parameters() {
                                        return Arrays.asList(new Object[] { String.class });
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.params.ParameterizedTest;
                                import org.junit.jupiter.params.provider.MethodSource;

                                import java.util.Arrays;
                                import java.util.List;

                                public class AdapterTests {

                                    private Object adapter;

                                    public void initAdapterTests(Class<?> type) throws Exception {
                                        this.adapter = type.newInstance();
                                    }

                                    @MethodSource("parameters")
                                    @ParameterizedTest
                                    public void testCreated(Class<?> type) throws Exception {
                                        initAdapterTests(type);
                                        adapter.hashCode();
                                    }

                                    public static List<Object[]> parameters() {
                                        return Arrays.asList(new Object[] { String.class });
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void leavesClassUntouchedWhenParameterIndexIsAConstant() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Test;
                                import org.junit.runner.RunWith;
                                import org.junit.runners.Parameterized;
                                import org.junit.runners.Parameterized.Parameter;
                                import org.junit.runners.Parameterized.Parameters;

                                import java.util.Arrays;
                                import java.util.List;

                                @RunWith(Parameterized.class)
                                public class ConstantIndexTests {
                                    private static final int NAME = 0;

                                    @Parameter(NAME)
                                    public String name;

                                    @Parameters
                                    public static List<Object[]> parameters() {
                                        return Arrays.asList(new Object[]{"Otis"}, new Object[]{"Garfield"});
                                    }

                                    @Test
                                    public void checkName() {
                                    }
                                }
                                """
                )
        );
    }
}
