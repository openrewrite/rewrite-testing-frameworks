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
package org.openrewrite.java.testing.hamcrest;

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.Issue;
import org.openrewrite.config.Environment;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import java.util.regex.Pattern;
import java.util.stream.Stream;

import static java.util.Objects.requireNonNull;
import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.gradle.Assertions.buildGradle;
import static org.openrewrite.gradle.toolingapi.Assertions.withToolingApi;
import static org.openrewrite.java.Assertions.*;
import static org.openrewrite.maven.Assertions.pomXml;

@Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/212")
class MigrateHamcrestToAssertJTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(),
                                "junit-jupiter-api-5",
                                "hamcrest-3",
                                "assertj-core-3"))
                .recipe(Environment.builder()
                        .scanRuntimeClasspath("org.openrewrite.java.testing.hamcrest")
                        .build()
                        .activateRecipes("org.openrewrite.java.testing.hamcrest.MigrateHamcrestToAssertJ"));
    }

    @DocumentExample
    @Test
    void isEqualTo() {
        //language=java
        rewriteRun(
                java(
                        """
                                class Biscuit {
                                    String name;
                                    Biscuit(String name) {
                                        this.name = name;
                                    }

                                    int getChocolateChipCount() {
                                        return 10;
                                    }

                                    int getHazelnutCount() {
                                        return 3;
                                    }
                                }
                                """
                ),
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.hamcrest.MatcherAssert.assertThat;
                                import static org.hamcrest.Matchers.*;

                                public class BiscuitTest {
                                    @Test
                                    public void biscuits() {
                                        Biscuit theBiscuit = new Biscuit("Ginger");
                                        Biscuit myBiscuit = new Biscuit("Ginger");
                                        assertThat(theBiscuit, equalTo(myBiscuit));
                                        assertThat("chocolate chips", theBiscuit.getChocolateChipCount(), equalTo(10));
                                        assertThat("hazelnuts", theBiscuit.getHazelnutCount(), equalTo(3));
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.assertj.core.api.Assertions.assertThat;

                                public class BiscuitTest {
                                    @Test
                                    public void biscuits() {
                                        Biscuit theBiscuit = new Biscuit("Ginger");
                                        Biscuit myBiscuit = new Biscuit("Ginger");
                                        assertThat(theBiscuit).isEqualTo(myBiscuit);
                                        assertThat(theBiscuit.getChocolateChipCount()).as("chocolate chips").isEqualTo(10);
                                        assertThat(theBiscuit.getHazelnutCount()).as("hazelnuts").isEqualTo(3);
                                    }
                                }
                                """
                ));
    }

    @Test
    void allOfStringMatchersAndConvert() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.hamcrest.MatcherAssert.assertThat;
                                import static org.hamcrest.Matchers.allOf;
                                import static org.hamcrest.Matchers.equalTo;
                                import static org.hamcrest.Matchers.hasLength;

                                class ATest {
                                    @Test
                                    void test() {
                                        String str1 = "Hello world!";
                                        String str2 = "Hello world!";
                                        assertThat(str1, allOf(equalTo(str2), hasLength(12)));
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class ATest {
                                    @Test
                                    void test() {
                                        String str1 = "Hello world!";
                                        String str2 = "Hello world!";
                                        assertThat(str1).isEqualTo(str2).hasSize(12);
                                    }
                                }
                                """
                ));
    }

    @Test
    void convertAnyOfMatchersAfterSatisfiesAnyOfConversion() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.hamcrest.MatcherAssert.assertThat;
                                import static org.hamcrest.Matchers.anyOf;
                                import static org.hamcrest.Matchers.equalTo;
                                import static org.hamcrest.Matchers.hasLength;

                                class ATest {
                                    @Test
                                    void test() {
                                        String str1 = "Hello world!";
                                        String str2 = "Hello world!";
                                        assertThat(str1, anyOf(equalTo(str2), hasLength(12)));
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.assertj.core.api.Assertions.assertThat;

                                class ATest {
                                    @Test
                                    void test() {
                                        String str1 = "Hello world!";
                                        String str2 = "Hello world!";
                                        assertThat(str1)
                                                .satisfiesAnyOf(
                                                        arg -> assertThat(arg).isEqualTo(str2),
                                                        arg -> assertThat(arg).hasSize(12)
                                                );
                                    }
                                }
                                """
                ));
    }

    private static Stream<Arguments> arrayReplacements() {
        return Stream.of(
                Arguments.arguments("numbers", "arrayContaining", "1, 2, 3", "containsExactly"),
                Arguments.arguments("numbers", "arrayContainingInAnyOrder", "2, 1", "containsExactlyInAnyOrder"),
                Arguments.arguments("numbers", "arrayWithSize", "1", "hasSize"),
                Arguments.arguments("numbers", "emptyArray", "", "isEmpty"),
                Arguments.arguments("numbers", "hasItemInArray", "1", "contains")
        );
    }

    @MethodSource("arrayReplacements")
    @ParameterizedTest
    void arrayReplacements(String actual, String hamcrestMatcher, String matcherArgs, String assertJAssertion) {
        String importsBefore = """
                import static org.hamcrest.MatcherAssert.assertThat;
                import static org.hamcrest.Matchers.%s;""".formatted(hamcrestMatcher);
        var importsAfter = "import static org.assertj.core.api.Assertions.assertThat;";
        //language=java
        var template = """
                import org.junit.jupiter.api.Test;

                %s

                class ATest {
                    @Test
                    void test() {
                        Integer[] numbers = {1, 2, 3, 4};
                        %s
                    }
                }
                """;
        String before = template.formatted(importsBefore, "assertThat(%s, %s(%s));".formatted(actual, hamcrestMatcher, matcherArgs));
        String after = template.formatted(importsAfter, "assertThat(%s).%s(%s);".formatted(actual, assertJAssertion, matcherArgs));
        rewriteRun(java(before, after));
    }

    private static Stream<Arguments> stringReplacements() {
        return Stream.of(
                Arguments.arguments("str1", "blankString", "", "isBlank"),
                Arguments.arguments("str1", "comparesEqualTo", "str2", "isEqualTo"),
                Arguments.arguments("str1", "containsString", "str2", "contains"),
                Arguments.arguments("str1", "containsStringIgnoringCase", "str2", "containsIgnoringCase"),
                Arguments.arguments("str1", "emptyOrNullString", "", "isNullOrEmpty"),
                Arguments.arguments("str1", "emptyString", "", "isEmpty"),
                Arguments.arguments("str1", "endsWith", "str2", "endsWith"),
                Arguments.arguments("str1", "endsWithIgnoringCase", "str2", "endsWithIgnoringCase"),
                Arguments.arguments("str1", "equalToIgnoringCase", "str2", "isEqualToIgnoringCase"),
                Arguments.arguments("str1", "equalToIgnoringWhiteSpace", "str2", "isEqualToNormalizingWhitespace"),
                Arguments.arguments("str1", "equalTo", "str2", "isEqualTo"),
                Arguments.arguments("str1", "greaterThanOrEqualTo", "str2", "isGreaterThanOrEqualTo"),
                Arguments.arguments("str1", "greaterThan", "str2", "isGreaterThan"),
                Arguments.arguments("str1", "hasLength", "5", "hasSize"),
                Arguments.arguments("str1", "hasToString", "str2", "hasToString"),
                Arguments.arguments("str1", "isEmptyString", "", "isEmpty"),
                Arguments.arguments("str1", "isEmptyOrNullString", "", "isNullOrEmpty"),
                Arguments.arguments("str1", "lessThanOrEqualTo", "str2", "isLessThanOrEqualTo"),
                Arguments.arguments("str1", "lessThan", "str2", "isLessThan"),
                Arguments.arguments("str1", "matchesPattern", "\"[a-z]+\"", "matches"),
                Arguments.arguments("str1", "matchesRegex", "\"[a-z]+\"", "matches"),
                Arguments.arguments("str1", "notNullValue", "", "isNotNull"),
                Arguments.arguments("str1", "not", "str2", "isNotEqualTo"),
                Arguments.arguments("str1", "nullValue", "", "isNull"),
                Arguments.arguments("str1", "sameInstance", "str2", "isSameAs"),
                Arguments.arguments("str1", "startsWith", "str2", "startsWith"),
                Arguments.arguments("str1", "startsWithIgnoringCase", "str2", "startsWithIgnoringCase")
        );
    }

    @MethodSource("stringReplacements")
    @ParameterizedTest
    void stringReplacements(String actual, String hamcrestMatcher, String matcherArgs, String assertJAssertion) {
        String importsBefore = """
                import static org.hamcrest.MatcherAssert.assertThat;
                import static org.hamcrest.Matchers.%s;""".formatted(hamcrestMatcher);
        var importsAfter = "import static org.assertj.core.api.Assertions.assertThat;";
        //language=java
        var template = """
                import org.junit.jupiter.api.Test;

                %s

                class ATest {
                    @Test
                    void test() {
                        String str1 = "Hello world!";
                        String str2 = "Hello world!";
                        %s
                    }
                }
                """;
        String before = template.formatted(importsBefore, "assertThat(%s, %s(%s));".formatted(actual, hamcrestMatcher, matcherArgs));
        String after = template.formatted(importsAfter, "assertThat(%s).%s(%s);".formatted(actual, assertJAssertion, matcherArgs));
        rewriteRun(java(before, after));
    }

    private static Stream<Arguments> objectReplacements() {
        return Stream.of(
                Arguments.arguments("bis1", "equalTo", "bis2", "isEqualTo"),
                Arguments.arguments("bis1", "hasToString", "bis2.toString()", "hasToString"),
                Arguments.arguments("bis1", "instanceOf", "String.class", "isInstanceOf"),
                Arguments.arguments("bis1", "isA", "String.class", "isInstanceOf"),
                Arguments.arguments("bis1", "notNullValue", "", "isNotNull"),
                Arguments.arguments("bis1", "nullValue", "", "isNull"),
                Arguments.arguments("bis1", "sameInstance", "bis2", "isSameAs")
        );
    }

    @MethodSource("objectReplacements")
    @ParameterizedTest
    void objectReplacements(String actual, String hamcrestMatcher, String matcherArgs, String assertJAssertion) {
        String importsBefore = """
                import static org.hamcrest.MatcherAssert.assertThat;
                import static org.hamcrest.Matchers.%s;""".formatted(hamcrestMatcher);
        var importsAfter = "import static org.assertj.core.api.Assertions.assertThat;";
        //language=java
        var template = """
                import org.junit.jupiter.api.Test;

                %s

                class ATest {
                    @Test
                    void test() {
                        Biscuit bis1 = new Biscuit("Ginger");
                        Biscuit bis2 = new Biscuit("Ginger");
                        %s
                    }
                }
                """;
        String before = template.formatted(importsBefore, "assertThat(%s, %s(%s));".formatted(actual, hamcrestMatcher, matcherArgs));
        String after = template.formatted(importsAfter, "assertThat(%s).%s(%s);".formatted(actual, assertJAssertion, matcherArgs));
        rewriteRun(
                java(
                        """
                                class Biscuit {
                                    String name;
                                    Biscuit(String name) {
                                        this.name = name;
                                    }
                                }
                                """
                ),
                java(before, after));
    }

    private static Stream<Arguments> numberReplacements() {
        return Stream.of(
                Arguments.arguments("num1", "greaterThanOrEqualTo", "num2", "isGreaterThanOrEqualTo"),
                Arguments.arguments("num1", "greaterThan", "num2", "isGreaterThan"),
                Arguments.arguments("num1", "lessThanOrEqualTo", "num2", "isLessThanOrEqualTo"),
                Arguments.arguments("num1", "lessThan", "num2", "isLessThan"),
                Arguments.arguments("num1", "not", "num2", "isNotEqualTo")
        );
    }

    @MethodSource("numberReplacements")
    @ParameterizedTest
    void numberReplacements(String actual, String hamcrestMatcher, String matcherArgs, String assertJAssertion) {
        String importsBefore = """
                import static org.hamcrest.MatcherAssert.assertThat;
                import static org.hamcrest.Matchers.%s;""".formatted(hamcrestMatcher);
        var importsAfter = "import static org.assertj.core.api.Assertions.assertThat;";
        //language=java
        var template = """
                import org.junit.jupiter.api.Test;

                %s

                class ATest {
                    @Test
                    void test() {
                        int num1 = 5;
                        int num2 = 5;
                        %s
                    }
                }
                """;
        String before = template.formatted(importsBefore, "assertThat(%s, %s(%s));".formatted(actual, hamcrestMatcher, matcherArgs));
        String after = template.formatted(importsAfter, "assertThat(%s).%s(%s);".formatted(actual, assertJAssertion, matcherArgs));
        rewriteRun(java(before, after));
    }


    private static Stream<Arguments> listReplacements() {
        return Stream.of(
                Arguments.arguments("list1", "contains", "item", "containsExactly"),
                Arguments.arguments("list1", "containsInAnyOrder", "item", "containsExactlyInAnyOrder"),
                Arguments.arguments("list1", "empty", "", "isEmpty"),
                Arguments.arguments("list1", "hasSize", "5", "hasSize"),
                Arguments.arguments("list1", "hasItem", "item", "contains"),
                Arguments.arguments("list1", "hasItems", "item", "contains"),
                Arguments.arguments("item", "in", "list1", "isIn"),
                Arguments.arguments("item", "isIn", "list1", "isIn")
        );
    }

    @MethodSource("listReplacements")
    @ParameterizedTest
    void listReplacements(String actual, String hamcrestMatcher, String matcherArgs, String assertJAssertion) {
        String importsBefore = """
                import static org.hamcrest.MatcherAssert.assertThat;
                import static org.hamcrest.Matchers.%s;""".formatted(hamcrestMatcher);
        var importsAfter = "import static org.assertj.core.api.Assertions.assertThat;";
        //language=java
        var template = """
                import java.util.List;
                import org.junit.jupiter.api.Test;

                %s

                class ATest {
                    @Test
                    void test(String item) {
                        List<String> list1 = List.of("a", "b", "c");
                        %s
                    }
                }
                """;
        String before = template.formatted(importsBefore, "assertThat(%s, %s(%s));".formatted(actual, hamcrestMatcher, matcherArgs));
        String after = template.formatted(importsAfter, "assertThat(%s).%s(%s);".formatted(actual, assertJAssertion, matcherArgs));
        rewriteRun(java(before, after));
    }

    private static Stream<Arguments> mapReplacements() {
        return Stream.of(
                Arguments.arguments("map1", "hasEntry", "key, value", "containsEntry"),
                Arguments.arguments("map1", "hasKey", "key", "containsKey"),
                Arguments.arguments("map1", "hasValue", "value", "containsValue"),
                Arguments.arguments("map1", "anEmptyMap", "", "isEmpty"),
                Arguments.arguments("map1", "aMapWithSize", "5", "hasSize")
        );
    }

    @MethodSource("mapReplacements")
    @ParameterizedTest
    void mapReplacements(String actual, String hamcrestMatcher, String matcherArgs, String assertJAssertion) {
        String importsBefore = """
                import static org.hamcrest.MatcherAssert.assertThat;
                import static org.hamcrest.Matchers.%s;""".formatted(hamcrestMatcher);
        var importsAfter = "import static org.assertj.core.api.Assertions.assertThat;";
        //language=java
        var template = """
                import java.util.Map;
                import org.junit.jupiter.api.Test;

                %s

                class ATest {
                    @Test
                    void test(String key, String value) {
                        Map<String, String> map1 = Map.of("a", "b", "c", "d");
                        %s
                    }
                }
                """;
        String before = template.formatted(importsBefore, "assertThat(%s, %s(%s));".formatted(actual, hamcrestMatcher, matcherArgs));
        String after = template.formatted(importsAfter, "assertThat(%s).%s(%s);".formatted(actual, assertJAssertion, matcherArgs));
        rewriteRun(java(before, after));
    }

    private static Stream<Arguments> notMapReplacements() {
        return Stream.of(
                Arguments.arguments("map1", "hasKey", "key", "doesNotContainKey"),
                Arguments.arguments("map1", "hasValue", "value", "doesNotContainValue"),
                Arguments.arguments("map1", "hasEntry", "key, value", "doesNotContainEntry"),
                Arguments.arguments("map1", "anEmptyMap", "", "isNotEmpty")
        );
    }

    @MethodSource("notMapReplacements")
    @ParameterizedTest
    void notMapReplacements(String actual, String hamcrestMatcher, String matcherArgs, String assertJAssertion) {
        String importsBefore = """
                import static org.hamcrest.MatcherAssert.assertThat;
                import static org.hamcrest.Matchers.not;
                import static org.hamcrest.Matchers.%s;""".formatted(hamcrestMatcher);
        var importsAfter = "import static org.assertj.core.api.Assertions.assertThat;";
        //language=java
        var template = """
                import java.util.Map;
                import org.junit.jupiter.api.Test;

                %s

                class ATest {
                    @Test
                    void test(String key, String value) {
                        Map<String, String> map1 = Map.of("a", "b", "c", "d");
                        %s
                    }
                }
                """;
        String before = template.formatted(importsBefore, "assertThat(%s, not(%s(%s)));".formatted(actual, hamcrestMatcher, matcherArgs));
        String after = template.formatted(importsAfter, "assertThat(%s).%s(%s);".formatted(actual, assertJAssertion, matcherArgs));
        rewriteRun(java(before, after));
    }

    private static Stream<Arguments> notReplacements() {
        return Stream.of(
                Arguments.arguments("str1", "equalTo", "str2", "isNotEqualTo"),
                Arguments.arguments("str1", "hasToString", "str2", "doesNotHaveToString"),
                Arguments.arguments("str1", "in", "java.util.List.of()", "isNotIn"),
                Arguments.arguments("str1", "isIn", "java.util.List.of()", "isNotIn"),
                Arguments.arguments("str1", "instanceOf", "String.class", "isNotInstanceOf"),
                Arguments.arguments("str1", "nullValue", "", "isNotNull"),
                Arguments.arguments("str1", "sameInstance", "str2", "isNotSameAs"),
                // String specific from org.assertj.core.api.AbstractCharSequenceAssert
                Arguments.arguments("str1", "startsWith", "str2", "doesNotStartWith"),
                Arguments.arguments("str1", "endsWith", "str2", "doesNotEndWith"),
                Arguments.arguments("str1", "containsString", "str2", "doesNotContain"),
                Arguments.arguments("str1", "containsStringIgnoringCase", "str2", "doesNotContainIgnoringCase"),
                Arguments.arguments("str1", "matchesPattern", "str2", "doesNotMatch"),
                Arguments.arguments("str1", "equalToIgnoringCase", "str2", "isNotEqualToIgnoringCase"),
                Arguments.arguments("str1", "equalToIgnoringWhiteSpace", "str2", "isNotEqualToNormalizingWhitespace"),
                Arguments.arguments("str1", "blankString", "", "isNotBlank"),
                Arguments.arguments("str1", "emptyString", "", "isNotEmpty"),
                Arguments.arguments("str1", "isEmptyOrNullString", "", "isNotEmpty"),
                Arguments.arguments("str1", "emptyOrNullString", "", "isNotEmpty"),
                Arguments.arguments("str1", "isA", "String.class", "isNotInstanceOf")
        );
    }

    @MethodSource("notReplacements")
    @ParameterizedTest
    void notReplacements(String actual, String hamcrestMatcher, String matcherArgs, String assertJAssertion) {
        String importsBefore = """
                import static org.hamcrest.MatcherAssert.assertThat;
                import static org.hamcrest.Matchers.not;
                import static org.hamcrest.Matchers.%s;""".formatted(hamcrestMatcher);
        var importsAfter = "import static org.assertj.core.api.Assertions.assertThat;";
        //language=java
        var template = """
                import org.junit.jupiter.api.Test;

                %s

                class ATest {
                    @Test
                    void test() {
                        String str1 = "Hello world!";
                        String str2 = "Hello world!";
                        %s
                    }
                }
                """;
        String before = template.formatted(importsBefore, "assertThat(%s, not(%s(%s)));".formatted(actual, hamcrestMatcher, matcherArgs));
        String after = template.formatted(importsAfter, "assertThat(%s).%s(%s);".formatted(actual, assertJAssertion, matcherArgs));
        rewriteRun(java(before, after));
    }

    @Nested
    class Dependencies {
        @Language("java")
        private static final String JAVA_BEFORE = """
                import org.junit.jupiter.api.Test;

                import static org.hamcrest.MatcherAssert.assertThat;
                import static org.hamcrest.Matchers.equalTo;

                class ATest {
                    @Test
                    void test() {
                        assertThat("Hello world!", equalTo("Hello world!"));
                    }
                }
                """;

        @Language("java")
        private static final String JAVA_AFTER = """
                import org.junit.jupiter.api.Test;

                import static org.assertj.core.api.Assertions.assertThat;

                class ATest {
                    @Test
                    void test() {
                        assertThat("Hello world!").isEqualTo("Hello world!");
                    }
                }
                """;

        @Test
        void assertjMavenDependencyAddedWithTestScope() {
            rewriteRun(
                    // Hamcrest goes in the cycle after its last use is migrated
                    spec -> spec.expectedCyclesThatMakeChanges(2),
                    mavenProject("project",
                            srcTestJava(java(JAVA_BEFORE, JAVA_AFTER)),
                            //language=xml
                            pomXml("""
                                    <project>
                                        <modelVersion>4.0.0</modelVersion>
                                        <groupId>com.example</groupId>
                                        <artifactId>demo</artifactId>
                                        <version>0.0.1-SNAPSHOT</version>
                                        <dependencies>
                                            <dependency>
                                                <groupId>org.hamcrest</groupId>
                                                <artifactId>hamcrest</artifactId>
                                                <version>2.2</version>
                                                <scope>test</scope>
                                            </dependency>
                                        </dependencies>
                                    </project>
                                    """,
                                    sourceSpecs -> sourceSpecs.after(after -> """
                                            <project>
                                                <modelVersion>4.0.0</modelVersion>
                                                <groupId>com.example</groupId>
                                                <artifactId>demo</artifactId>
                                                <version>0.0.1-SNAPSHOT</version>
                                                <dependencies>
                                                    <dependency>
                                                        <groupId>org.assertj</groupId>
                                                        <artifactId>assertj-core</artifactId>
                                                        <version>%s</version>
                                                        <scope>test</scope>
                                                    </dependency>
                                                </dependencies>
                                            </project>
                                            """.formatted(Pattern.compile("<version>(3\\.2.*)</version>").matcher(requireNonNull(after)).results().findFirst().orElseThrow().group(1))))
                    )
            );
        }

        @Test
        void assertjGradleDependencyAddedWithTestScope() {
            rewriteRun(
                    // Hamcrest goes in the cycle after its last use is migrated
                    spec -> spec.beforeRecipe(withToolingApi()).expectedCyclesThatMakeChanges(2),
                    mavenProject("project",
                            srcTestJava(java(JAVA_BEFORE, JAVA_AFTER)),
                            //language=groovy
                            buildGradle(
                                    """
                                            plugins {
                                                id "java-library"
                                            }

                                            repositories {
                                                mavenCentral()
                                            }

                                            dependencies {
                                                testImplementation "org.hamcrest:hamcrest:2.2"
                                            }
                                            """,
                                    sourceSpecs -> sourceSpecs.after(after -> """
                                                    plugins {
                                                        id "java-library"
                                                    }

                                                    repositories {
                                                        mavenCentral()
                                                    }

                                                    dependencies {
                                                        testImplementation "org.assertj:%s"
                                                    }
                                                    """
                                                    .formatted(Pattern.compile("(assertj-core:[^\"]*)").matcher(requireNonNull(after)).results().findFirst().orElseThrow().group(1))
                                    )
                            )
                    )
            );
        }
        @Language("java")
        private static final String MAIN_BEFORE = """
                import static org.hamcrest.MatcherAssert.assertThat;
                import static org.hamcrest.Matchers.equalTo;

                class Recording {
                    void assertValue(String value) {
                        assertThat(value, equalTo("Hello world!"));
                    }
                }
                """;

        @Language("java")
        private static final String MAIN_AFTER = """
                import static org.assertj.core.api.Assertions.assertThat;

                class Recording {
                    void assertValue(String value) {
                        assertThat(value).isEqualTo("Hello world!");
                    }
                }
                """;

        @Test
        void assertjMavenDependencyMovedToCompileScopeWhereMainSourcesUseIt() {
            rewriteRun(
                    spec -> spec.expectedCyclesThatMakeChanges(2),
                    mavenProject("project",
                            srcMainJava(java(MAIN_BEFORE, MAIN_AFTER)),
                            srcTestJava(java(JAVA_BEFORE, JAVA_AFTER)),
                            //language=xml
                            pomXml(
                                    """
                                            <project>
                                                <modelVersion>4.0.0</modelVersion>
                                                <groupId>com.example</groupId>
                                                <artifactId>demo</artifactId>
                                                <version>0.0.1-SNAPSHOT</version>
                                                <dependencies>
                                                    <dependency>
                                                        <groupId>org.hamcrest</groupId>
                                                        <artifactId>hamcrest</artifactId>
                                                        <version>2.2</version>
                                                    </dependency>
                                                    <dependency>
                                                        <groupId>org.assertj</groupId>
                                                        <artifactId>assertj-core</artifactId>
                                                        <version>3.15.0</version>
                                                        <scope>test</scope>
                                                    </dependency>
                                                </dependencies>
                                            </project>
                                            """,
                                    """
                                            <project>
                                                <modelVersion>4.0.0</modelVersion>
                                                <groupId>com.example</groupId>
                                                <artifactId>demo</artifactId>
                                                <version>0.0.1-SNAPSHOT</version>
                                                <dependencies>
                                                    <dependency>
                                                        <groupId>org.assertj</groupId>
                                                        <artifactId>assertj-core</artifactId>
                                                        <version>3.15.0</version>
                                                    </dependency>
                                                </dependencies>
                                            </project>
                                            """
                            )
                    )
            );
        }

        @Test
        void assertjGradleDependencyMovedToImplementationWhereMainSourcesUseIt() {
            rewriteRun(
                    spec -> spec.beforeRecipe(withToolingApi()).expectedCyclesThatMakeChanges(2),
                    mavenProject("project",
                            srcMainJava(java(MAIN_BEFORE, MAIN_AFTER)),
                            srcTestJava(java(JAVA_BEFORE, JAVA_AFTER)),
                            //language=groovy
                            buildGradle(
                                    """
                                            plugins {
                                                id "java-library"
                                            }

                                            repositories {
                                                mavenCentral()
                                            }

                                            dependencies {
                                                implementation "org.hamcrest:hamcrest:2.2"
                                                testImplementation "org.assertj:assertj-core:3.15.0"
                                            }
                                            """,
                                    """
                                            plugins {
                                                id "java-library"
                                            }

                                            repositories {
                                                mavenCentral()
                                            }

                                            dependencies {
                                                implementation "org.assertj:assertj-core:3.15.0"
                                            }
                                            """
                            )
                    )
            );
        }

        @Test
        void hamcrestThatPinsTheVersionJUnit4BringsIsKept() {
            rewriteRun(
                    spec -> spec.expectedCyclesThatMakeChanges(2),
                    mavenProject("project",
                            srcTestJava(java(JAVA_BEFORE, JAVA_AFTER)),
                            //language=xml
                            pomXml(
                                    """
                                            <project>
                                                <modelVersion>4.0.0</modelVersion>
                                                <groupId>com.example</groupId>
                                                <artifactId>demo</artifactId>
                                                <version>0.0.1-SNAPSHOT</version>
                                                <dependencies>
                                                    <dependency>
                                                        <groupId>org.hamcrest</groupId>
                                                        <artifactId>hamcrest-core</artifactId>
                                                        <version>3.0</version>
                                                        <scope>test</scope>
                                                    </dependency>
                                                    <dependency>
                                                        <groupId>junit</groupId>
                                                        <artifactId>junit</artifactId>
                                                        <version>4.13.2</version>
                                                        <scope>test</scope>
                                                    </dependency>
                                                </dependencies>
                                            </project>
                                            """,
                                    sourceSpecs -> sourceSpecs.after(after -> assertThat(after)
                                            .contains("<artifactId>assertj-core</artifactId>")
                                            .contains("<artifactId>hamcrest-core</artifactId>").actual())
                            )
                    )
            );
        }

        @Test
        void hamcrestCoreOfTheVersionJUnit4BringsIsRemoved() {
            rewriteRun(
                    spec -> spec.expectedCyclesThatMakeChanges(2),
                    mavenProject("project",
                            srcTestJava(java(JAVA_BEFORE, JAVA_AFTER)),
                            //language=xml
                            pomXml(
                                    """
                                            <project>
                                                <modelVersion>4.0.0</modelVersion>
                                                <groupId>com.example</groupId>
                                                <artifactId>demo</artifactId>
                                                <version>0.0.1-SNAPSHOT</version>
                                                <dependencies>
                                                    <dependency>
                                                        <groupId>org.hamcrest</groupId>
                                                        <artifactId>hamcrest-core</artifactId>
                                                        <version>1.3</version>
                                                        <scope>test</scope>
                                                    </dependency>
                                                    <dependency>
                                                        <groupId>junit</groupId>
                                                        <artifactId>junit</artifactId>
                                                        <version>4.13.2</version>
                                                        <scope>test</scope>
                                                    </dependency>
                                                </dependencies>
                                            </project>
                                            """,
                                    sourceSpecs -> sourceSpecs.after(after -> assertThat(after)
                                            .contains("<artifactId>assertj-core</artifactId>")
                                            .doesNotContain("hamcrest").actual())
                            )
                    )
            );
        }

        @Test
        void junit4GetsBackTheHamcrestItsGroupWasExcludedFrom() {
            rewriteRun(
                    spec -> spec.beforeRecipe(withToolingApi()).expectedCyclesThatMakeChanges(2),
                    mavenProject("project",
                            srcTestJava(java(JAVA_BEFORE, JAVA_AFTER)),
                            //language=groovy
                            buildGradle(
                                    """
                                            plugins {
                                                id "java-library"
                                            }

                                            repositories {
                                                mavenCentral()
                                            }

                                            dependencies {
                                                testImplementation("junit:junit:4.13.2") {
                                                    exclude group: "org.hamcrest"
                                                }
                                                testImplementation "org.hamcrest:hamcrest:2.2"
                                            }
                                            """,
                                    sourceSpecs -> sourceSpecs.after(after -> assertThat(after)
                                            .contains("assertj-core")
                                            .contains("testImplementation(\"junit:junit:4.13.2\")")
                                            .doesNotContain("org.hamcrest").actual())
                            )
                    )
            );
        }

        /// A Spring Boot project, as JHipster generates them, whose AssertJ is managed by Spring Boot and may be
        /// overridden by an `assertj.version` property.
        private static String springBootPom(String bootVersion, String assertjVersionProperty, boolean hamcrest) {
            //language=xml
            return """
                    <project>
                        <modelVersion>4.0.0</modelVersion>
                        <parent>
                            <groupId>org.springframework.boot</groupId>
                            <artifactId>spring-boot-starter-parent</artifactId>
                            <version>%s</version>
                            <relativePath/>
                        </parent>
                        <groupId>com.example</groupId>
                        <artifactId>demo</artifactId>
                        <version>0.0.1-SNAPSHOT</version>%s
                        <dependencies>
                            <dependency>
                                <groupId>org.assertj</groupId>
                                <artifactId>assertj-core</artifactId>
                                <scope>test</scope>
                            </dependency>%s
                        </dependencies>
                    </project>
                    """.formatted(bootVersion, assertjVersionProperty == null ? "" : """
                    <properties>
                        <assertj.version>%s</assertj.version>
                    </properties>""".formatted(assertjVersionProperty), hamcrest ? """
                    <dependency>
                        <groupId>org.hamcrest</groupId>
                        <artifactId>hamcrest-library</artifactId>
                        <scope>test</scope>
                    </dependency>""" : "");
        }

        private static String newestAssertJ3(String pom) {
            String version = Pattern.compile("(3\\.\\d+\\.\\d+)</(?:assertj\\.)?version>").matcher(requireNonNull(pom))
                    .results().map(m -> m.group(1)).filter(v -> v.startsWith("3.2")).findFirst().orElseThrow();
            assertThat(Integer.parseInt(version.split("\\.")[1])).isGreaterThanOrEqualTo(27);
            return version;
        }

        private static String pomWithAssertJ(String assertjVersion, boolean hamcrest) {
            //language=xml
            return """
                    <project>
                        <modelVersion>4.0.0</modelVersion>
                        <groupId>com.example</groupId>
                        <artifactId>demo</artifactId>
                        <version>0.0.1-SNAPSHOT</version>
                        <dependencies>
                            <dependency>
                                <groupId>org.assertj</groupId>
                                <artifactId>assertj-core</artifactId>
                                <version>%s</version>
                                <scope>test</scope>
                            </dependency>%s
                        </dependencies>
                    </project>
                    """.formatted(assertjVersion, hamcrest ? """
                    <dependency>
                        <groupId>org.hamcrest</groupId>
                        <artifactId>hamcrest</artifactId>
                        <version>2.2</version>
                        <scope>test</scope>
                    </dependency>""" : "");
        }

        @Language("java")
        private static final String ASSERTJ_ONLY = """
                import org.junit.jupiter.api.Test;

                import static org.assertj.core.api.Assertions.assertThat;

                class ATest {
                    @Test
                    void test() {
                        assertThat("Hello world!").isEqualTo("Hello world!");
                    }
                }
                """;

        @Test
        void assertjIsLeftAloneWhereNoHamcrestIsUsed() {
            rewriteRun(
                    mavenProject("project",
                            srcTestJava(java(ASSERTJ_ONLY)),
                            pomXml(pomWithAssertJ("3.12.0", false))
                    )
            );
        }

        @Test
        void assertj312OrNewerIsLeftAloneWhereHamcrestIsMigrated() {
            rewriteRun(
                    spec -> spec.expectedCyclesThatMakeChanges(2),
                    mavenProject("project",
                            srcTestJava(java(JAVA_BEFORE, JAVA_AFTER)),
                            pomXml(pomWithAssertJ("3.12.0", true), pomWithAssertJ("3.12.0", false))
                    )
            );
        }

        @Test
        void assertjOlderThan312IsUpgradedWhereHamcrestIsMigrated() {
            rewriteRun(
                    spec -> spec.expectedCyclesThatMakeChanges(2),
                    mavenProject("project",
                            srcTestJava(java(JAVA_BEFORE, JAVA_AFTER)),
                            pomXml(pomWithAssertJ("3.6.2", true),
                                    sourceSpecs -> sourceSpecs.after(after -> pomWithAssertJ(newestAssertJ3(after), false)))
                    )
            );
        }

        @Test
        void assertjVersionPropertyOlderThan312IsUpgradedWhereHamcrestIsMigrated() {
            rewriteRun(
                    spec -> spec.expectedCyclesThatMakeChanges(2),
                    mavenProject("project",
                            srcTestJava(java(JAVA_BEFORE, JAVA_AFTER)),
                            pomXml(springBootPom("1.5.4.RELEASE", "3.6.2", true),
                                    sourceSpecs -> sourceSpecs.after(after ->
                                            springBootPom("1.5.4.RELEASE", newestAssertJ3(after), false)))
                    )
            );
        }

        @Test
        void assertjVersionPropertyOlderThan312IsLeftAloneWhereNoHamcrestIsUsed() {
            rewriteRun(
                    mavenProject("project",
                            srcTestJava(java(ASSERTJ_ONLY)),
                            pomXml(springBootPom("1.5.4.RELEASE", "3.6.2", false))
                    )
            );
        }

        @Test
        void assertjVersionProperty312OrNewerIsLeftAlone() {
            rewriteRun(
                    spec -> spec.expectedCyclesThatMakeChanges(2),
                    mavenProject("project",
                            srcTestJava(java(JAVA_BEFORE, JAVA_AFTER)),
                            pomXml(springBootPom("1.5.4.RELEASE", "3.12.0", true), springBootPom("1.5.4.RELEASE", "3.12.0", false))
                    )
            );
        }

        @Test
        void assertj2ManagedBySpringBoot1IsUpgradedWhereHamcrestIsMigrated() {
            rewriteRun(
                    spec -> spec.expectedCyclesThatMakeChanges(2),
                    mavenProject("project",
                            srcTestJava(java(JAVA_BEFORE, JAVA_AFTER)),
                            // Spring Boot 1.5 manages AssertJ 2.6.0
                            pomXml(springBootPom("1.5.4.RELEASE", null, true),
                                    sourceSpecs -> sourceSpecs.after(after -> {
                                        assertThat(after).doesNotContain("hamcrest");
                                        newestAssertJ3(after);
                                        return after;
                                    }))
                    )
            );
        }

        @Test
        void assertjManagedOlderThan312IsUpgradedWhereHamcrestIsMigrated() {
            rewriteRun(
                    spec -> spec.expectedCyclesThatMakeChanges(2),
                    mavenProject("project",
                            srcTestJava(java(JAVA_BEFORE, JAVA_AFTER)),
                            // Spring Boot 2.1 manages AssertJ 3.11.1
                            pomXml(springBootPom("2.1.18.RELEASE", null, true),
                                    sourceSpecs -> sourceSpecs.after(after -> {
                                        assertThat(after).doesNotContain("hamcrest");
                                        newestAssertJ3(after);
                                        return after;
                                    }))
                    )
            );
        }
    }

    @Nested
    class Issues {
        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/468")
        @Test
        void comparesEqualToBigDecimals() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import static org.hamcrest.MatcherAssert.assertThat;
                                    import static org.hamcrest.Matchers.comparesEqualTo;
                                    import java.math.BigDecimal;

                                    class A {
                                        void foo() {
                                            var a = new BigDecimal("1");
                                            var b = new BigDecimal("1.00");
                                            assertThat(a, comparesEqualTo(b));
                                        }
                                        void bar() {
                                            var a = "1";
                                            var b = "1.00";
                                            assertThat(a, comparesEqualTo(b));
                                        }
                                    }
                                    """,
                            """
                                    import java.math.BigDecimal;

                                    import static org.assertj.core.api.Assertions.assertThat;

                                    class A {
                                        void foo() {
                                            var a = new BigDecimal("1");
                                            var b = new BigDecimal("1.00");
                                            assertThat(a).isEqualByComparingTo(b);
                                        }
                                        void bar() {
                                            var a = "1";
                                            var b = "1.00";
                                            assertThat(a).isEqualTo(b);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/497")
        @Test
        void isMatcherFromCore() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import static org.hamcrest.MatcherAssert.assertThat;
                                    import static org.hamcrest.core.Is.is;

                                    import org.junit.jupiter.api.Test;

                                    class DebugTest {
                                        class Foo {
                                            int i = 8;
                                        }

                                        @Test
                                        void ba() {
                                            assertThat(System.out, is(System.out));
                                            assertThat(new Foo(), is(new Foo()));
                                        }
                                    }
                                    """,
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.assertj.core.api.Assertions.assertThat;

                                    class DebugTest {
                                        class Foo {
                                            int i = 8;
                                        }

                                        @Test
                                        void ba() {
                                            assertThat(System.out).isEqualTo(System.out);
                                            assertThat(new Foo()).isEqualTo(new Foo());
                                        }
                                    }
                                    """
                    )
            );
        }


        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/519")
        @Test
        void isEqualMatcherFromCore() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import static org.hamcrest.MatcherAssert.assertThat;
                                    import static org.hamcrest.core.IsEqual.equalTo;
                                    import static org.hamcrest.core.IsNot.not;
                                    import static org.hamcrest.core.IsSame.sameInstance;

                                    import org.junit.jupiter.api.Test;

                                    class DebugTest {
                                        @Test
                                        void ba() {
                                            assertThat(System.out, equalTo(System.out));
                                            assertThat(System.out, not(System.out));
                                            assertThat(System.out, sameInstance(System.out));
                                        }
                                    }
                                    """,
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.assertj.core.api.Assertions.assertThat;

                                    class DebugTest {
                                        @Test
                                        void ba() {
                                            assertThat(System.out).isEqualTo(System.out);
                                            assertThat(System.out).isNotEqualTo(System.out);
                                            assertThat(System.out).isSameAs(System.out);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/538")
        @Test
        void collectionMatchers() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import java.util.List;

                                    import static org.hamcrest.collection.IsCollectionWithSize.hasSize;
                                    import static org.hamcrest.MatcherAssert.assertThat;

                                    class Foo {
                                        void bar(List<String> list) {
                                            assertThat(list, hasSize(12));
                                        }
                                    }
                                    """,
                            """
                                    import java.util.List;

                                    import static org.assertj.core.api.Assertions.assertThat;

                                    class Foo {
                                        void bar(List<String> list) {
                                            assertThat(list).hasSize(12);
                                        }
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/858#issuecomment-3600925842")
        @Test
        void allOfWithIsAndNotNullValue() {
            rewriteRun(
                    //language=java
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.hamcrest.MatcherAssert.assertThat;
                                    import static org.hamcrest.Matchers.allOf;
                                    import static org.hamcrest.Matchers.is;
                                    import static org.hamcrest.Matchers.notNullValue;

                                    class ATest {
                                        @Test
                                        void test() {
                                            String str = "str";
                                            assertThat(str, allOf(notNullValue(), is("SQL")));
                                        }
                                    }
                                    """,
                            """
                                    import org.junit.jupiter.api.Test;

                                    import static org.assertj.core.api.Assertions.assertThat;

                                    class ATest {
                                        @Test
                                        void test() {
                                            String str = "str";
                                            assertThat(str).isNotNull().isEqualTo("SQL");
                                        }
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/526")
        @ParameterizedTest
        @ValueSource(
                strings = {
                        "java.util.Date",
                        "java.time.Instant",
                        "java.sql.Timestamp",
                        "java.sql.Date"
                }
        )
        void greaterThanOrEqualToDate(String type) {
            rewriteRun(
                    java(
                            """
                                    import static org.hamcrest.MatcherAssert.assertThat;
                                    import static org.hamcrest.Matchers.greaterThan;
                                    import static org.hamcrest.Matchers.greaterThanOrEqualTo;
                                    import static org.hamcrest.Matchers.lessThan;
                                    import static org.hamcrest.Matchers.lessThanOrEqualTo;

                                    class Foo {
                                        void bar(%1$s type) {
                                            assertThat(type, lessThan(type));
                                            assertThat(type, lessThanOrEqualTo(type));
                                            assertThat(type, greaterThan(type));
                                            assertThat(type, greaterThanOrEqualTo(type));
                                        }
                                    }
                                    """.formatted(type),
                            """
                                    import static org.assertj.core.api.Assertions.assertThat;

                                    class Foo {
                                        void bar(%1$s type) {
                                            assertThat(type).isBefore(type);
                                            assertThat(type).isBeforeOrEqualTo(type);
                                            assertThat(type).isAfter(type);
                                            assertThat(type).isAfterOrEqualTo(type);
                                        }
                                    }
                                    """.formatted(type)
                    )
            );
        }

        @Test
        void nestedMatchersBecomeAssertJ() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import java.util.List;
                                    import java.util.Map;

                                    import static org.hamcrest.MatcherAssert.assertThat;
                                    import static org.hamcrest.Matchers.*;

                                    class A {
                                        void test(List<String> list, String[] array, Map<String, String> map) {
                                            assertThat(list, contains(equalTo("a"), startsWith("b")));
                                            assertThat(list, containsInAnyOrder(equalTo("a"), startsWith("b")));
                                            assertThat(list, hasItems(equalTo("a"), startsWith("b")));
                                            assertThat(list, not(hasItems(equalTo("a"), startsWith("b"))));
                                            assertThat(array, arrayContaining(equalTo("a"), startsWith("b")));
                                            assertThat(map, hasEntry(equalTo("a"), startsWith("b")));
                                        }
                                    }
                                    """,
                            """
                                    import java.util.List;
                                    import java.util.Map;

                                    import static org.assertj.core.api.Assertions.assertThat;

                                    class A {
                                        void test(List<String> list, String[] array, Map<String, String> map) {
                                            assertThat(list).satisfiesExactly(arg -> assertThat(arg).isEqualTo("a"),
                                                    arg -> assertThat(arg).startsWith("b"));
                                            assertThat(list).satisfiesExactlyInAnyOrder(arg -> assertThat(arg).isEqualTo("a"),
                                                    arg -> assertThat(arg).startsWith("b"));
                                            assertThat(list).anySatisfy(arg -> assertThat(arg).isEqualTo("a")).anySatisfy(arg -> assertThat(arg).startsWith("b"));
                                            assertThat(list).isNot(HamcrestAdapters.<List<String>>satisfying(arg -> assertThat(arg).anySatisfy(arg1 -> assertThat(arg1).isEqualTo("a")).anySatisfy(arg1 -> assertThat(arg1).startsWith("b"))));
                                            assertThat(array).satisfiesExactly(arg -> assertThat(arg).isEqualTo("a"),
                                                    arg -> assertThat(arg).startsWith("b"));
                                            assertThat(map).anySatisfy((key, value) -> {
                                                assertThat(key).isEqualTo("a");
                                                assertThat(value).startsWith("b");
                                            });
                                        }
                                    }
                                    """
                    ),
                    // only the adapter the migration uses is generated
                    java(
                            doesNotExist(),
                            """
                                    import java.util.function.Consumer;
                                    import org.assertj.core.api.Condition;

                                    /**
                                     * Generated by the OpenRewrite migration from Hamcrest to AssertJ.
                                     * <p>
                                     * Each method keeps the behavior of a Hamcrest matcher that AssertJ has no direct counterpart for.
                                     */
                                    public final class HamcrestAdapters {

                                        private HamcrestAdapters() {
                                        }

                                        /**
                                         * A condition that holds when the requirements pass, for negating requirements that AssertJ has no
                                         * opposite of, as Hamcrest's {@code not(..)} did. The condition takes any object, so that it fits
                                         * {@code isNot(..)} of every assertion, and hands the requirements the actual value of the assertion
                                         * as the type they are written for.
                                         */
                                        @SuppressWarnings("unchecked")
                                        public static <T> Condition<Object> satisfying(Consumer<? super T> requirements) {
                                            return new Condition<>(actual -> {
                                                try {
                                                    requirements.accept((T) actual);
                                                    return true;
                                                } catch (AssertionError e) {
                                                    return false;
                                                }
                                            }, "satisfying the requirements");
                                        }
                                    }
                                    """,
                            spec -> spec.path("HamcrestAdapters.java")
                    )
            );
        }
    }
}
