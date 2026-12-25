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
import org.openrewrite.*;
import org.openrewrite.config.Environment;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteRunner;
import org.openrewrite.test.RewriteTest;
import org.openrewrite.test.TypeValidation;
import org.openrewrite.xml.tree.Xml;

import static java.util.Comparator.comparing;
import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.gradle.Assertions.buildGradle;
import static org.openrewrite.gradle.Assertions.buildGradleKts;
import static org.openrewrite.gradle.toolingapi.Assertions.withToolingApi;
import static org.openrewrite.java.Assertions.*;
import static org.openrewrite.maven.Assertions.pomXml;

@SuppressWarnings({"NewClassNamingConvention", "EqualsWithItself", "deprecation", "LanguageMismatch"})
class JUnit5MigrationTest implements RewriteTest {

    // Runs only as many cycles as the Moderne CLI and platform would, rather than as many as the test expects
    private static final RewriteRunner PRODUCTION_CYCLES = new RewriteRunner() {
        @Override
        public RecipeRun run(Recipe recipe, Context context) {
            return recipe.run(context.getSources(), context.getExecutionContext(), 3, 1);
        }
    };

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "junit-4"))
                .recipe(Environment.builder()
                        .scanRuntimeClasspath("org.openrewrite.java.testing.junit5")
                        .build()
                        .activateRecipes("org.openrewrite.java.testing.junit5.JUnit4to5Migration"));
    }

    @DocumentExample
    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/145")
    @Test
    void assertThatReceiver() {
        rewriteRun(
                spec -> spec
                        .parser(JavaParser.fromJavaVersion()
                                .classpathFromResources(new InMemoryExecutionContext(), "junit-4", "hamcrest-3")),
                //language=java
                java(
                        """
                                import org.junit.Assert;
                                import org.junit.Test;

                                import static java.util.Arrays.asList;
                                import static org.hamcrest.Matchers.containsInAnyOrder;

                                public class SampleTest {
                                    @SuppressWarnings("ALL")
                                    @Test
                                    public void filterShouldRemoveUnusedConfig() {
                                        Assert.assertThat(asList("1", "2", "3"),
                                                containsInAnyOrder("3", "2", "1"));
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static java.util.Arrays.asList;
                                import static org.assertj.core.api.Assertions.assertThat;

                                public class SampleTest {
                                    @SuppressWarnings("ALL")
                                    @Test
                                    public void filterShouldRemoveUnusedConfig() {
                                        assertThat(asList("1", "2", "3")).containsExactlyInAnyOrder("3", "2", "1");
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/284")
    @Test
    void classReference() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.Test;

                                public class Sample {
                                    void method() {
                                        Class<Test> c = Test.class;
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                public class Sample {
                                    void method() {
                                        Class<Test> c = Test.class;
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/279")
    @Test
    void upgradeMavenPluginVersions() {
        rewriteRun(
                pomXml(
                        //language=xml
                        """
                                <project>
                                  <modelVersion>4.0.0</modelVersion>
                                  <groupId>com.example.jackson</groupId>
                                  <artifactId>test-plugins</artifactId>
                                  <version>1.0.0</version>
                                  <build>
                                    <plugins>
                                      <plugin>
                                        <groupId>org.apache.maven.plugins</groupId>
                                        <artifactId>maven-surefire-plugin</artifactId>
                                        <version>2.20.1</version>
                                      </plugin>
                                      <plugin>
                                        <groupId>org.apache.maven.plugins</groupId>
                                        <artifactId>maven-failsafe-plugin</artifactId>
                                        <version>2.20.1</version>
                                      </plugin>
                                    </plugins>
                                  </build>
                                </project>
                                """,
                        spec -> spec.after(actual -> assertThat(actual)
                                // exactly two updated plugin versions
                                .containsPattern("<version>3\\.(.*)</version>(?s:.*)<version>3\\.(.*)</version>")
                                .doesNotContainPattern("<version>3\\.(.*)</version>(?s:.*)<version>3\\.(.*)</version>(?s:.*)<version>3\\.(.*)</version>")
                                .actual())
                )
        );
    }

    @Test
    void excludeJunit4Dependency() {
        // Just using play-test_2.13 as an example because it appears to still depend on junit.
        // In practice, this would probably just break it, I assume.
        rewriteRun(
                //language=xml
                pomXml(
                        """
                                <project>
                                    <modelVersion>4.0.0</modelVersion>
                                    <parent>
                                        <groupId>org.springframework.boot</groupId>
                                        <artifactId>spring-boot-starter-parent</artifactId>
                                        <version>3.2.1</version>
                                        <relativePath/> <!-- lookup parent from repository -->
                                    </parent>
                                    <groupId>dev.ted</groupId>
                                    <artifactId>needs-exclusion</artifactId>
                                    <version>0.0.1</version>
                                    <dependencies>
                                        <dependency>
                                            <groupId>org.springframework.boot</groupId>
                                            <artifactId>spring-boot-starter</artifactId>
                                        </dependency>
                                        <dependency>
                                            <groupId>com.typesafe.play</groupId>
                                            <artifactId>play-test_2.13</artifactId>
                                            <version>2.9.6</version>
                                            <scope>test</scope>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """,
                        """
                                <project>
                                    <modelVersion>4.0.0</modelVersion>
                                    <parent>
                                        <groupId>org.springframework.boot</groupId>
                                        <artifactId>spring-boot-starter-parent</artifactId>
                                        <version>3.2.1</version>
                                        <relativePath/> <!-- lookup parent from repository -->
                                    </parent>
                                    <groupId>dev.ted</groupId>
                                    <artifactId>needs-exclusion</artifactId>
                                    <version>0.0.1</version>
                                    <dependencies>
                                        <dependency>
                                            <groupId>org.springframework.boot</groupId>
                                            <artifactId>spring-boot-starter</artifactId>
                                        </dependency>
                                        <dependency>
                                            <groupId>com.typesafe.play</groupId>
                                            <artifactId>play-test_2.13</artifactId>
                                            <version>2.9.6</version>
                                            <scope>test</scope>
                                            <exclusions>
                                                <exclusion>
                                                    <groupId>junit</groupId>
                                                    <artifactId>junit</artifactId>
                                                </exclusion>
                                            </exclusions>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """
                )
        );
    }

    @Test
    void cucumberRunnerBecomesSuite() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "junit-4", "cucumber-junit-7"))
                        // The pom changes mark the project dirty, which keeps the imports explicit, so edit it first as a Maven build would
                        .beforeRecipe(sources -> sources.sort(comparing(source -> !(source instanceof Xml.Document)))),
                mavenProject("project",
                        srcTestJava(
                                //language=java
                                java(
                                        """
                                                package com.example.acceptance;

                                                import io.cucumber.junit.Cucumber;
                                                import io.cucumber.junit.CucumberOptions;
                                                import org.junit.AfterClass;
                                                import org.junit.BeforeClass;
                                                import org.junit.runner.RunWith;

                                                @RunWith(Cucumber.class)
                                                @CucumberOptions(features = "src/test/resources/acceptance/", tags = "@component_tests")
                                                public class AcceptanceTest {
                                                    @BeforeClass
                                                    public static void startServer() {
                                                    }

                                                    @AfterClass
                                                    public static void stopServer() {
                                                    }
                                                }
                                                """,
                                        """
                                                package com.example.acceptance;

                                                import org.junit.platform.suite.api.AfterSuite;
                                                import org.junit.platform.suite.api.BeforeSuite;
                                                import org.junit.platform.suite.api.ConfigurationParameter;
                                                import org.junit.platform.suite.api.IncludeEngines;
                                                import org.junit.platform.suite.api.SelectClasspathResource;
                                                import org.junit.platform.suite.api.Suite;

                                                import static io.cucumber.junit.platform.engine.Constants.FILTER_TAGS_PROPERTY_NAME;
                                                import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;

                                                @Suite
                                                @IncludeEngines("cucumber")
                                                @SelectClasspathResource("acceptance")
                                                @ConfigurationParameter(key = FILTER_TAGS_PROPERTY_NAME, value = "@component_tests")
                                                @ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "com.example.acceptance")
                                                public class AcceptanceTest {
                                                    @BeforeSuite
                                                    public static void startServer() {
                                                    }

                                                    @AfterSuite
                                                    public static void stopServer() {
                                                    }
                                                }
                                                """
                                )
                        ),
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
                                                    <groupId>junit</groupId>
                                                    <artifactId>junit</artifactId>
                                                    <version>4.13.2</version>
                                                    <scope>test</scope>
                                                </dependency>
                                                <dependency>
                                                    <groupId>io.cucumber</groupId>
                                                    <artifactId>cucumber-junit</artifactId>
                                                    <version>7.18.0</version>
                                                    <scope>test</scope>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(actual -> assertThat(actual)
                                        .contains("<artifactId>cucumber-junit-platform-engine</artifactId>")
                                        .containsPattern("<artifactId>junit-platform-suite</artifactId>\\s*<version>1\\.")
                                        .doesNotContain("<artifactId>cucumber-junit</artifactId>", "<artifactId>junit</artifactId>")
                                        .actual())
                        )
                )
        );
    }

    @Test
    void cucumber4RunnerBecomesSuite() {
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(),
                                "junit-4",
                                "cucumber-core-4",
                                "cucumber-junit-4"))
                        .beforeRecipe(sources -> sources.sort(comparing(source -> !(source instanceof Xml.Document)))),
                mavenProject("project",
                        srcTestJava(
                                //language=java
                                java(
                                        """
                                                package com.example.acceptance;

                                                import cucumber.api.CucumberOptions;
                                                import cucumber.api.junit.Cucumber;
                                                import org.junit.runner.RunWith;

                                                @RunWith(Cucumber.class)
                                                @CucumberOptions(features = "src/test/resources/acceptance/", tags = "@component_tests")
                                                public class AcceptanceTest {
                                                }
                                                """,
                                        """
                                                package com.example.acceptance;

                                                import org.junit.platform.suite.api.ConfigurationParameter;
                                                import org.junit.platform.suite.api.IncludeEngines;
                                                import org.junit.platform.suite.api.SelectClasspathResource;
                                                import org.junit.platform.suite.api.Suite;

                                                import static io.cucumber.junit.platform.engine.Constants.FILTER_TAGS_PROPERTY_NAME;
                                                import static io.cucumber.junit.platform.engine.Constants.GLUE_PROPERTY_NAME;

                                                @Suite
                                                @IncludeEngines("cucumber")
                                                @SelectClasspathResource("acceptance")
                                                @ConfigurationParameter(key = FILTER_TAGS_PROPERTY_NAME, value = "@component_tests")
                                                @ConfigurationParameter(key = GLUE_PROPERTY_NAME, value = "com.example.acceptance")
                                                public class AcceptanceTest {
                                                }
                                                """
                                )
                        ),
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
                                                    <groupId>junit</groupId>
                                                    <artifactId>junit</artifactId>
                                                    <version>4.13.2</version>
                                                    <scope>test</scope>
                                                </dependency>
                                                <dependency>
                                                    <groupId>io.cucumber</groupId>
                                                    <artifactId>cucumber-junit</artifactId>
                                                    <version>4.8.1</version>
                                                    <scope>test</scope>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(actual -> assertThat(actual)
                                        .containsPattern("<artifactId>cucumber-junit-platform-engine</artifactId>\\s*<version>7\\.")
                                        .containsPattern("<artifactId>junit-platform-suite</artifactId>\\s*<version>1\\.")
                                        .doesNotContain("<artifactId>cucumber-junit</artifactId>", "<artifactId>junit</artifactId>")
                                        .actual())
                        )
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/1113")
    @Test
    void addJupiterWhenOnlyTestCaseIsUsed() {
        rewriteRun(
                // the sources are JUnit 4 after the first cycle, which is when `junit:junit` can go
                spec -> spec.cycles(2).expectedCyclesThatMakeChanges(2),
                mavenProject("project",
                        srcTestJava(
                                //language=java
                                java(
                                        """
                                                import junit.framework.TestCase;

                                                public class LegacyTest extends TestCase {
                                                    public void testAddition() {
                                                        assertEquals(4, 2 + 2);
                                                    }
                                                }
                                                """,
                                        spec -> spec.after(src -> assertThat(src)
                                                .contains("import org.junit.jupiter.api.Test;")
                                                .doesNotContain("junit.framework").actual())
                                )
                        ),
                        pomXml(
                                //language=xml
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>org.example</groupId>
                                            <artifactId>project</artifactId>
                                            <version>0.0.1</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>junit</groupId>
                                                    <artifactId>junit</artifactId>
                                                    <version>4.13.2</version>
                                                    <scope>test</scope>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> assertThat(pom)
                                        .contains("<artifactId>junit-jupiter</artifactId>")
                                        .doesNotContain("<artifactId>junit</artifactId>").actual())
                        )
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/429")
    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/850")
    @Test
    void dontExcludeJunit4DependencyFromTestcontainers() {
        rewriteRun(
                // No changes expected when Testcontainers is present - JUnit 4 should not be excluded
                pomXml(
                        //language=xml
                        """
                                <project>
                                    <modelVersion>4.0.0</modelVersion>
                                    <groupId>com.example.jackson</groupId>
                                    <artifactId>test-plugins</artifactId>
                                    <version>1.0.0</version>
                                    <dependencies>
                                        <dependency>
                                            <groupId>org.testcontainers</groupId>
                                            <artifactId>testcontainers</artifactId>
                                            <version>1.18.3</version>
                                            <scope>test</scope>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/429")
    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/850")
    @Test
    void dontExcludeJunit4DependencyFromTestcontainersJupiter() {
        rewriteRun(
                // No changes expected when Testcontainers is present - JUnit 4 should not be excluded
                pomXml(
                        //language=xml
                        """
                                <project>
                                    <modelVersion>4.0.0</modelVersion>
                                    <groupId>com.example.jackson</groupId>
                                    <artifactId>test-plugins</artifactId>
                                    <version>1.0.0</version>
                                    <dependencies>
                                        <dependency>
                                            <groupId>org.testcontainers</groupId>
                                            <artifactId>junit-jupiter</artifactId>
                                            <version>1.18.3</version>
                                            <scope>test</scope>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/477")
    @Test
    void dontExcludeJunit4DependencyFromSpringBootTestcontainers() {
        rewriteRun(
                //language=xml
                pomXml(
                        """
                                <project>
                                    <modelVersion>4.0.0</modelVersion>
                                    <parent>
                                        <groupId>org.springframework.boot</groupId>
                                        <artifactId>spring-boot-starter-parent</artifactId>
                                        <version>3.2.1</version>
                                        <relativePath/> <!-- lookup parent from repository -->
                                    </parent>
                                    <groupId>dev.ted</groupId>
                                    <artifactId>testcontainer-migrate</artifactId>
                                    <version>0.0.1</version>
                                    <dependencies>
                                        <dependency>
                                            <groupId>org.springframework.boot</groupId>
                                            <artifactId>spring-boot-starter</artifactId>
                                        </dependency>
                                        <dependency>
                                            <groupId>org.springframework.boot</groupId>
                                            <artifactId>spring-boot-starter-test</artifactId>
                                            <scope>test</scope>
                                        </dependency>
                                        <dependency>
                                            <groupId>org.springframework.boot</groupId>
                                            <artifactId>spring-boot-testcontainers</artifactId>
                                            <scope>test</scope>
                                        </dependency>
                                        <dependency>
                                            <groupId>org.testcontainers</groupId>
                                            <artifactId>junit-jupiter</artifactId>
                                            <scope>test</scope>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """
                )
        );
    }

    // edge case for deprecated use of assertEquals
    // https://junit.org/junit4/javadoc/4.13/org/junit/Assert.html#assertEquals(java.lang.Object%5B%5D,%20java.lang.Object%5B%5D)
    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/pull/384")
    @Test
    void assertEqualsWithArrayArgumentToAssertArrayEquals() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.Assert;

                                class MyTest {
                                    void test() {
                                         Assert.assertEquals(new Object[1], new Object[1]);
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Assertions;

                                class MyTest {
                                    void test() {
                                         Assertions.assertArrayEquals(new Object[1], new Object[1]);
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/443")
    @Test
    void migrateInheritedTestBeforeAfterAnnotations() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.After;
                                import org.junit.Before;
                                import org.junit.Test;

                                public class AbstractTest {
                                    @Before
                                    public void before() {
                                    }

                                    @After
                                    public void after() {
                                    }

                                    @Test
                                    public void test() {
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.AfterEach;
                                import org.junit.jupiter.api.BeforeEach;
                                import org.junit.jupiter.api.Test;

                                public class AbstractTest {
                                    @BeforeEach
                                    public void before() {
                                    }

                                    @AfterEach
                                    public void after() {
                                    }

                                    @Test
                                    public void test() {
                                    }
                                }
                                """
                ),
                //language=java
                java(
                        """
                                public class A extends AbstractTest {
                                    public void before() {
                                    }

                                    public void after() {
                                    }

                                    public void test() {
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.AfterEach;
                                import org.junit.jupiter.api.BeforeEach;
                                import org.junit.jupiter.api.Test;

                                public class A extends AbstractTest {
                                    @BeforeEach
                                    public void before() {
                                    }

                                    @AfterEach
                                    public void after() {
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
    void noJunitDependencyIfApiAlreadyPresent() {
        rewriteRun(
                spec -> spec.beforeRecipe(withToolingApi()),
                //language=groovy
                buildGradle(
                        """
                                plugins {
                                    id 'java-library'
                                }
                                repositories {
                                    mavenCentral()
                                }
                                dependencies {
                                    testImplementation 'org.junit.jupiter:junit-jupiter-api:5.7.2'
                                }
                                tasks.withType(Test).configureEach {
                                    useJUnitPlatform()
                                }
                                """
                ),
                //language=xml
                pomXml(
                        """
                                <project>
                                    <modelVersion>4.0.0</modelVersion>
                                    <groupId>dev.ted</groupId>
                                    <artifactId>testcontainer-migrate</artifactId>
                                    <version>0.0.1</version>
                                    <dependencies>
                                        <dependency>
                                            <groupId>org.junit.jupiter</groupId>
                                            <artifactId>junit-jupiter-api</artifactId>
                                            <version>5.7.2</version>
                                            <scope>test</scope>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """
                )
        );
    }

    @Test
    void removeJunitVintageEngineFromGradleBuild() {
        rewriteRun(
                spec -> spec.beforeRecipe(withToolingApi()),
                //language=groovy
                buildGradle(
                        """
                                plugins {
                                    id 'java-library'
                                }
                                repositories {
                                    mavenCentral()
                                }
                                dependencies {
                                    testImplementation 'junit:junit:4.12'
                                    testRuntimeOnly 'org.junit.vintage:junit-vintage-engine:5.7.2'
                                }
                                """,
                        """
                                plugins {
                                    id 'java-library'
                                }
                                repositories {
                                    mavenCentral()
                                }
                                dependencies {
                                }
                                tasks.withType(Test).configureEach {
                                    useJUnitPlatform()
                                }
                                """
                ),
                srcTestJava(
                        java(
                                """
                                        import org.junit.Test;

                                        public class MyTest {
                                            @Test
                                            public void hello() {
                                            }
                                        }
                                        """,
                                """
                                        import org.junit.jupiter.api.Test;

                                        public class MyTest {
                                            @Test
                                            public void hello() {
                                            }
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void migrateGradleKotlinDslBuild() {
        rewriteRun(
                spec -> spec.beforeRecipe(withToolingApi("9.x")),
                mavenProject("project",
                        //language=kotlin
                        buildGradleKts(
                                """
                                        plugins {
                                            java
                                        }
                                        repositories {
                                            mavenCentral()
                                        }
                                        dependencies {
                                            testImplementation("junit:junit:4.13.2")
                                        }
                                        """,
                                spec -> spec.after(actual -> assertThat(actual)
                                        .containsPattern("testImplementation\\(\"org\\.junit\\.jupiter:junit-jupiter:5\\.\\d+\\.\\d+\"\\)")
                                        .containsPattern("testRuntimeOnly\\(\"org\\.junit\\.platform:junit-platform-launcher:1\\.\\d+\\.\\d+\"\\)")
                                        .contains("tasks.withType<Test>().configureEach {\n    useJUnitPlatform()\n}")
                                        .doesNotContain("junit:junit")
                                        .actual())
                        ),
                        srcTestJava(
                                //language=java
                                java(
                                        """
                                                import org.junit.Test;

                                                public class MyTest {
                                                    @Test
                                                    public void hello() {
                                                    }
                                                }
                                                """,
                                        """
                                                import org.junit.jupiter.api.Test;

                                                public class MyTest {
                                                    @Test
                                                    public void hello() {
                                                    }
                                                }
                                                """
                                )
                        )
                )
        );
    }

    @Test
    void removeJunitVintageEngineFromMavenBuild() {
        rewriteRun(
                //language=xml
                pomXml(
                        """
                                <project>
                                    <modelVersion>4.0.0</modelVersion>
                                    <groupId>com.example</groupId>
                                    <artifactId>my-project</artifactId>
                                    <version>1.0.0</version>
                                    <dependencies>
                                        <dependency>
                                            <groupId>junit</groupId>
                                            <artifactId>junit</artifactId>
                                            <version>4.13.2</version>
                                            <scope>test</scope>
                                        </dependency>
                                        <dependency>
                                            <groupId>org.junit.vintage</groupId>
                                            <artifactId>junit-vintage-engine</artifactId>
                                            <version>5.7.2</version>
                                            <scope>test</scope>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """,
                        """
                                <project>
                                    <modelVersion>4.0.0</modelVersion>
                                    <groupId>com.example</groupId>
                                    <artifactId>my-project</artifactId>
                                    <version>1.0.0</version>
                                </project>
                                """
                ),
                srcTestJava(
                        java(
                                """
                                        import org.junit.Test;

                                        public class MyTest {
                                            @Test
                                            public void hello() {
                                            }
                                        }
                                        """,
                                """
                                        import org.junit.jupiter.api.Test;

                                        public class MyTest {
                                            @Test
                                            public void hello() {
                                            }
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void removeJunitVintageEngineFromMavenDependencyManagement() {
        rewriteRun(
                //language=xml
                pomXml(
                        """
                                <project>
                                    <modelVersion>4.0.0</modelVersion>
                                    <groupId>com.example</groupId>
                                    <artifactId>my-project</artifactId>
                                    <version>1.0.0</version>
                                    <dependencyManagement>
                                        <dependencies>
                                            <dependency>
                                                <groupId>junit</groupId>
                                                <artifactId>junit</artifactId>
                                                <version>4.13.2</version>
                                            </dependency>
                                            <dependency>
                                                <groupId>org.junit.vintage</groupId>
                                                <artifactId>junit-vintage-engine</artifactId>
                                                <version>5.7.2</version>
                                            </dependency>
                                        </dependencies>
                                    </dependencyManagement>
                                </project>
                                """,
                        """
                                <project>
                                    <modelVersion>4.0.0</modelVersion>
                                    <groupId>com.example</groupId>
                                    <artifactId>my-project</artifactId>
                                    <version>1.0.0</version>
                                </project>
                                """
                ),
                srcTestJava(
                        java(
                                """
                                        import org.junit.Test;

                                        public class MyTest {
                                            @Test
                                            public void hello() {
                                            }
                                        }
                                        """,
                                """
                                        import org.junit.jupiter.api.Test;

                                        public class MyTest {
                                            @Test
                                            public void hello() {
                                            }
                                        }
                                        """
                        )
                )
        );
    }

    @Test
    void addMockitoJupiterDependencyIfExtendWithPresent() {
        rewriteRun(
                spec -> spec
                        .parser(JavaParser.fromJavaVersion()
                                .classpathFromResources(new InMemoryExecutionContext(), "junit-4", "mockito-all-1.10"))
                        .recipe(Environment.builder()
                                .scanRuntimeClasspath("org.openrewrite.java.testing.junit5")
                                .build()
                                .activateRecipes("org.openrewrite.java.testing.junit5.UseMockitoExtension")),
                mavenProject("sample",
                        srcTestJava(
                                //language=java
                                java(
                                        """
                                                import org.junit.runner.RunWith;
                                                import org.mockito.runners.MockitoJUnitRunner;

                                                @RunWith(MockitoJUnitRunner.class)
                                                public class MyClassTest {}
                                                """,
                                        """
                                                import org.junit.jupiter.api.extension.ExtendWith;
                                                import org.mockito.junit.jupiter.MockitoExtension;
                                                import org.mockito.junit.jupiter.MockitoSettings;
                                                import org.mockito.quality.Strictness;

                                                @MockitoSettings(strictness = Strictness.WARN)
                                                @ExtendWith(MockitoExtension.class)
                                                public class MyClassTest {}
                                                """
                                )
                        ),
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>org.example</groupId>
                                            <artifactId>project</artifactId>
                                            <version>0.0.1</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>junit</groupId>
                                                    <artifactId>junit</artifactId>
                                                    <version>4.12</version>
                                                    <scope>test</scope>
                                                </dependency>
                                                <dependency>
                                                    <groupId>org.mockito</groupId>
                                                    <artifactId>mockito-core</artifactId>
                                                    <version>2.23.4</version>
                                                    <scope>test</scope>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>org.example</groupId>
                                            <artifactId>project</artifactId>
                                            <version>0.0.1</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>junit</groupId>
                                                    <artifactId>junit</artifactId>
                                                    <version>4.12</version>
                                                    <scope>test</scope>
                                                </dependency>
                                                <dependency>
                                                    <groupId>org.mockito</groupId>
                                                    <artifactId>mockito-core</artifactId>
                                                    <version>4.11.0</version>
                                                    <scope>test</scope>
                                                </dependency>
                                                <dependency>
                                                    <groupId>org.mockito</groupId>
                                                    <artifactId>mockito-junit-jupiter</artifactId>
                                                    <version>4.11.0</version>
                                                    <scope>test</scope>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """
                        )
                )
        );
    }

    @Test
    void addMockitoJupiterDependencyWhenPowerMockRunnerBecomesMockitoExtension() {
        rewriteRun(
                spec -> spec
                        .parser(JavaParser.fromJavaVersion()
                                .classpathFromResources(new InMemoryExecutionContext(),
                                        "junit-4",
                                        "mockito-core-3.12",
                                        "powermock-module-junit4",
                                        "powermock-module-junit4-common"))
                        .runner(PRODUCTION_CYCLES),
                mavenProject("example",
                        srcTestJava(
                                //language=java
                                java(
                                        """
                                                import org.junit.Test;
                                                import org.junit.runner.RunWith;
                                                import org.mockito.Mock;
                                                import org.powermock.modules.junit4.PowerMockRunner;

                                                import java.util.List;

                                                @RunWith(PowerMockRunner.class)
                                                public class MyTest {
                                                    @Mock
                                                    List<String> list;

                                                    @Test
                                                    public void someTest() {
                                                    }
                                                }
                                                """,
                                        """
                                                import org.junit.jupiter.api.Test;
                                                import org.junit.jupiter.api.extension.ExtendWith;
                                                import org.mockito.Mock;
                                                import org.mockito.junit.jupiter.MockitoExtension;
                                                import org.mockito.junit.jupiter.MockitoSettings;
                                                import org.mockito.quality.Strictness;

                                                import java.util.List;

                                                @MockitoSettings(strictness = Strictness.LENIENT)
                                                @ExtendWith(MockitoExtension.class)
                                                public class MyTest {
                                                    @Mock
                                                    List<String> list;

                                                    @Test
                                                    public void someTest() {
                                                    }
                                                }
                                                """
                                )
                        ),
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>com.example</groupId>
                                            <artifactId>example</artifactId>
                                            <version>1.0.0</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>junit</groupId>
                                                    <artifactId>junit</artifactId>
                                                    <version>4.13.2</version>
                                                    <scope>test</scope>
                                                </dependency>
                                                <dependency>
                                                    <groupId>org.mockito</groupId>
                                                    <artifactId>mockito-core</artifactId>
                                                    <version>3.12.4</version>
                                                    <scope>test</scope>
                                                </dependency>
                                                <dependency>
                                                    <groupId>org.powermock</groupId>
                                                    <artifactId>powermock-module-junit4</artifactId>
                                                    <version>2.0.9</version>
                                                    <scope>test</scope>
                                                </dependency>
                                                <dependency>
                                                    <groupId>org.powermock</groupId>
                                                    <artifactId>powermock-api-mockito2</artifactId>
                                                    <version>2.0.9</version>
                                                    <scope>test</scope>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>com.example</groupId>
                                            <artifactId>example</artifactId>
                                            <version>1.0.0</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.mockito</groupId>
                                                    <artifactId>mockito-core</artifactId>
                                                    <version>4.11.0</version>
                                                    <scope>test</scope>
                                                </dependency>
                                                <dependency>
                                                    <groupId>org.mockito</groupId>
                                                    <artifactId>mockito-junit-jupiter</artifactId>
                                                    <version>4.11.0</version>
                                                    <scope>test</scope>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """
                        )
                )
        );
    }

    @Test
    void addMigrationSupportForExternalResourceRule() {
        rewriteRun(
                spec -> spec.runner(PRODUCTION_CYCLES),
                mavenProject("example",
                        srcTestJava(
                                //language=java
                                java(
                                        """
                                                import org.junit.Rule;
                                                import org.junit.Test;
                                                import org.junit.rules.ExternalResource;

                                                public class MyTest {
                                                    @Rule
                                                    public ExternalResource resource = new ExternalResource() {
                                                    };

                                                    @Test
                                                    public void someTest() {
                                                    }
                                                }
                                                """,
                                        """
                                                import org.junit.Rule;
                                                import org.junit.jupiter.api.Test;
                                                import org.junit.jupiter.api.extension.ExtendWith;
                                                import org.junit.jupiter.migrationsupport.rules.ExternalResourceSupport;
                                                import org.junit.rules.ExternalResource;

                                                @ExtendWith(ExternalResourceSupport.class)
                                                public class MyTest {
                                                    @Rule
                                                    public ExternalResource resource = new ExternalResource() {
                                                    };

                                                    @Test
                                                    public void someTest() {
                                                    }
                                                }
                                                """
                                )
                        ),
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>com.example</groupId>
                                            <artifactId>example</artifactId>
                                            <version>1.0.0</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>junit</groupId>
                                                    <artifactId>junit</artifactId>
                                                    <version>4.13.2</version>
                                                    <scope>test</scope>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(actual -> assertThat(actual)
                                        .containsPattern("<artifactId>junit-jupiter-migrationsupport</artifactId>\\s*<version>5\\.\\d+\\.\\d+</version>\\s*<scope>test</scope>")
                                        .actual())
                        )
                )
        );
    }

    @Test
    void noMigrationSupportForTemporaryFolderRule() {
        rewriteRun(
                spec -> spec.runner(PRODUCTION_CYCLES),
                mavenProject("example",
                        srcTestJava(
                                //language=java
                                java(
                                        """
                                                import org.junit.Rule;
                                                import org.junit.Test;
                                                import org.junit.rules.TemporaryFolder;

                                                public class MyTest {
                                                    @Rule
                                                    public TemporaryFolder folder = new TemporaryFolder();

                                                    @Test
                                                    public void someTest() {
                                                    }
                                                }
                                                """,
                                        spec -> spec.after(actual -> assertThat(actual)
                                                .contains("@TempDir")
                                                .doesNotContain("ExternalResourceSupport")
                                                .actual())
                                )
                        ),
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <modelVersion>4.0.0</modelVersion>
                                            <groupId>com.example</groupId>
                                            <artifactId>example</artifactId>
                                            <version>1.0.0</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>junit</groupId>
                                                    <artifactId>junit</artifactId>
                                                    <version>4.13.2</version>
                                                    <scope>test</scope>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(actual -> assertThat(actual)
                                        .contains("<artifactId>junit-jupiter</artifactId>")
                                        .doesNotContain("junit-jupiter-migrationsupport")
                                        .actual())
                        )
                )
        );
    }

    @Nested
    class TestngExclude {
        @Test
        void noChangesIfTestNgGradleDependencyIncluded() {
            rewriteRun(
                    spec -> spec.beforeRecipe(withToolingApi()),
                    mavenProject("project",
                            //language=groovy
                            buildGradle(
                                    """
                                            plugins {
                                                id 'java-library'
                                            }
                                            repositories {
                                                mavenCentral()
                                            }
                                            dependencies {
                                                testImplementation 'junit:junit:4.12'
                                                testImplementation 'org.testng:testng:7.8.0'
                                            }
                                            tasks.withType(Test).configureEach {
                                                useJUnitPlatform()
                                            }
                                            """
                            ),
                            srcTestJava(
                                    //language=java
                                    java(
                                            """
                                                    import org.junit.Ignore;

                                                    class ExampleClass {
                                                        @Ignore
                                                        public void testMethod() {}
                                                    }
                                                    """
                                    )
                            )
                    )
            );
        }

        @Test
        void noChangesIfTestNgMavenDependencyIncluded() {
            rewriteRun(
                    mavenProject("project",
                            //language=xml
                            pomXml(
                                    """
                                            <project>
                                                <modelVersion>4.0.0</modelVersion>
                                                <groupId>dev.ted</groupId>
                                                <artifactId>testcontainer-migrate</artifactId>
                                                <version>0.0.1</version>
                                                <dependencies>
                                                    <dependency>
                                                        <groupId>junit</groupId>
                                                        <artifactId>junit</artifactId>
                                                        <version>4.12</version>
                                                        <scope>test</scope>
                                                    </dependency>
                                                    <dependency>
                                                        <groupId>org.testng</groupId>
                                                        <artifactId>testng</artifactId>
                                                        <version>7.8.0</version>
                                                    </dependency>
                                                </dependencies>
                                            </project>
                                            """
                            ),
                            srcTestJava(
                                    //language=java
                                    java(
                                            """
                                                    import org.junit.Ignore;

                                                    class ExampleClass {
                                                        @Ignore
                                                        public void testMethod() {}
                                                    }
                                                    """
                                    )
                            )
                    )
            );
        }
    }

    @Test
    void migrateJunitFrameworkAssertionFailedError() {
        rewriteRun(
                //language=java
                java(
                        """
                                import junit.framework.AssertionFailedError;

                                public class MyTest {
                                    void test() {
                                        throw new AssertionFailedError("test failed");
                                    }
                                }
                                """,
                        """
                                import org.opentest4j.AssertionFailedError;

                                public class MyTest {
                                    void test() {
                                        throw new AssertionFailedError("test failed");
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void migrateJunitComparisonFailure() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.ComparisonFailure;

                                public class MyTest {
                                    void test() {
                                        throw new ComparisonFailure("message", "expected", "actual");
                                    }
                                }
                                """,
                        """
                                import org.opentest4j.AssertionFailedError;

                                public class MyTest {
                                    void test() {
                                        throw new AssertionFailedError("message", "expected", "actual");
                                    }
                                }
                                """
                )
        );
    }

    /// The bug this test is reproducing is likely not specific to the JUnit5 upgrade, it's just where it was first
    /// encountered and isolated. It would probably be reproducible using other recipes that reorder method parameters,
    /// provided that a Javadoc link refers to an affected method, and the link has a newline in between the parameters.
    /// If that proves to be true, this test should be generalized and moved to the tests of `rewrite-java`.
    @Issue("https://github.com/openrewrite/rewrite/issues/6001")
    @Test
    void correctlyHandleALineBreakInAJavadocLinkThatReferencesAMethodWhoseParametersGetReordered() {
        rewriteRun(
                spec -> spec.typeValidationOptions(TypeValidation.none()),
                //language=java
                java(
                        """
                                import org.junit.Assert;
                                import org.junit.Test;

                                public class UltimateQuestionTest {

                                    /**
                                     * Checks that <i>The Answer to the Ultimate Question of Life, the Universe, and Everything</i>
                                     * is indeed {@code 42}. The test relies on JUnit's {@link Assert#assertEquals(String, long,
                                     * long)} method to verify this.
                                     */
                                    @Test
                                    public void testUltimateAnswer() {
                                        int answerToTheUltimateQuestion = 2 * 3 * 7;
                                        Assert.assertEquals("The Ultimate Answer", 42, answerToTheUltimateQuestion);
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Assertions;
                                import org.junit.jupiter.api.Test;

                                public class UltimateQuestionTest {

                                    /**
                                     * Checks that <i>The Answer to the Ultimate Question of Life, the Universe, and Everything</i>
                                     * is indeed {@code 42}. The test relies on JUnit's {@link Assertions#assertEquals(long, long,
                                     * String)} method to verify this.
                                     */
                                    @Test
                                    public void testUltimateAnswer() {
                                        int answerToTheUltimateQuestion = 2 * 3 * 7;
                                        Assertions.assertEquals(42, answerToTheUltimateQuestion, "The Ultimate Answer");
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void extendsAssertWithUnqualifiedAssertions() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.junit.Assert;
                                import org.junit.Test;

                                public class MyTest extends Assert {
                                    @Test
                                    public void shouldPass() {
                                        assertEquals("expected message", 1, 1);
                                        assertTrue(true);
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertEquals;
                                import static org.junit.jupiter.api.Assertions.assertTrue;

                                public class MyTest {
                                    @Test
                                    public void shouldPass() {
                                        assertEquals(1, 1, "expected message");
                                        assertTrue(true);
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/1103")
    @Test
    void removeOverrideOnMigratedTestCaseMethods() {
        rewriteRun(
                //language=java
                java(
                        """
                                import junit.framework.TestCase;

                                import org.junit.Before;
                                import org.junit.Test;

                                public class MathTest extends TestCase {
                                    protected long value1;

                                    @Override
                                    @Before
                                    public void setUp() {
                                        value1 = 2;
                                    }

                                    @Override
                                    public String toString() {
                                        return "math";
                                    }

                                    @Test
                                    public void testAdd() {
                                        assertEquals(2, value1);
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.BeforeEach;
                                import org.junit.jupiter.api.Test;

                                import static org.junit.jupiter.api.Assertions.assertEquals;

                                public class MathTest {
                                    protected long value1;

                                    @BeforeEach
                                    public void setUp() {
                                        value1 = 2;
                                    }

                                    @Override
                                    public String toString() {
                                        return "math";
                                    }

                                    @Test
                                    public void testAdd() {
                                        assertEquals(2, value1);
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/1097")
    @Test
    void junitSoftAssertionsRuleToSoftAssertionsExtension() {
        rewriteRun(
                spec -> spec
                        .parser(JavaParser.fromJavaVersion()
                                .classpathFromResources(new InMemoryExecutionContext(), "junit-4", "assertj-core-3")),
                //language=java
                java(
                        """
                                import org.assertj.core.api.JUnitSoftAssertions;
                                import org.junit.Rule;
                                import org.junit.Test;

                                public class SoftlyTest {
                                    @Rule
                                    public final JUnitSoftAssertions softly = new JUnitSoftAssertions();

                                    @Test
                                    public void multipleAssertions() {
                                        softly.assertThat("foo").isEqualTo("bar");
                                    }
                                }
                                """,
                        """
                                import org.assertj.core.api.SoftAssertions;
                                import org.assertj.core.api.junit.jupiter.InjectSoftAssertions;
                                import org.assertj.core.api.junit.jupiter.SoftAssertionsExtension;
                                import org.junit.jupiter.api.Test;
                                import org.junit.jupiter.api.extension.ExtendWith;

                                @ExtendWith(SoftAssertionsExtension.class)
                                public class SoftlyTest {
                                    @InjectSoftAssertions
                                    public SoftAssertions softly;

                                    @Test
                                    public void multipleAssertions() {
                                        softly.assertThat("foo").isEqualTo("bar");
                                    }
                                }
                                """
                )
        );
    }
}
