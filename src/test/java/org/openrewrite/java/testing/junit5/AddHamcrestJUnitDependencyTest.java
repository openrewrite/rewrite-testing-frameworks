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

import org.intellij.lang.annotations.Language;
import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.mavenProject;
import static org.openrewrite.java.Assertions.srcTestJava;
import static org.openrewrite.maven.Assertions.pomXml;

class AddHamcrestJUnitDependencyTest implements RewriteTest {

    @Language("xml")
    private static final String POM_BEFORE = """
            <project>
                <groupId>org.example</groupId>
                <artifactId>project</artifactId>
                <version>1.0-SNAPSHOT</version>
                <dependencies>
                    <dependency>
                        <groupId>junit</groupId>
                        <artifactId>junit</artifactId>
                        <version>4.13.2</version>
                        <scope>test</scope>
                    </dependency>
                </dependencies>
            </project>
            """;

    @Language("xml")
    private static final String POM_AFTER = """
            <project>
                <groupId>org.example</groupId>
                <artifactId>project</artifactId>
                <version>1.0-SNAPSHOT</version>
                <dependencies>
                    <dependency>
                        <groupId>junit</groupId>
                        <artifactId>junit</artifactId>
                        <version>4.13.2</version>
                        <scope>test</scope>
                    </dependency>
                    <dependency>
                        <groupId>org.hamcrest</groupId>
                        <artifactId>hamcrest-junit</artifactId>
                        <version>2.0.0.0</version>
                        <scope>test</scope>
                    </dependency>
                </dependencies>
            </project>
            """;

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new AddHamcrestJUnitDependency())
                .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(),
                        "hamcrest-3",
                        "junit-4"));

    }

    @DocumentExample
    @Test
    void onlyModuleUsingMatcherAssumeGetsDependency() {
        rewriteRun(
                mavenProject("using",
                        //language=java
                        srcTestJava(java(
                                """
                                        package org.hamcrest.junit;
                                        public class MatcherAssume {
                                            public static <T> void assumeThat(T actual, org.hamcrest.Matcher<? super T> matcher) {
                                            }
                                        }
                                        """
                        )),
                        //language=java
                        srcTestJava(java(
                                """
                                        import org.hamcrest.junit.MatcherAssume;

                                        class FooTest {
                                            void bar() {
                                                MatcherAssume.assumeThat("a", org.hamcrest.Matchers.is("a"));
                                            }
                                        }
                                        """
                        )),
                        pomXml(POM_BEFORE, POM_AFTER)
                ),
                mavenProject("other",
                        //language=java
                        srcTestJava(java(
                                """
                                        class BarTest {
                                            void bar() {
                                                org.junit.Assert.assertThat("a", org.hamcrest.Matchers.is("a"));
                                            }
                                        }
                                        """
                        )),
                        pomXml(POM_BEFORE)
                )
        );
    }

    @Test
    void shouldNotAddWhenUsingMatcherAssert() {
        rewriteRun(
                //language=java
                java(
                        """
                                class FooTest {
                                    void bar() {
                                        org.hamcrest.MatcherAssert.assertThat("a", org.hamcrest.Matchers.is("a"));
                                    }
                                }
                                """
                ),
                pomXml(POM_BEFORE)
        );
    }

    @Test
    void shouldNotAddWhenUsingJUnit4AssertThatUntilMigrated() {
        rewriteRun(
                //language=java
                java(
                        """
                                class FooTest {
                                    void bar() {
                                        org.junit.Assert.assertThat("a", org.hamcrest.Matchers.is("a"));
                                    }
                                }
                                """
                ),
                pomXml(POM_BEFORE)
        );
    }
}
