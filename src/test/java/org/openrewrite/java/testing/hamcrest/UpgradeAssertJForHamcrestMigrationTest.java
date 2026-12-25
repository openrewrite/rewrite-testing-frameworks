/*
 * Copyright 2026 the original author or authors.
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

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.Assertions.mavenProject;
import static org.openrewrite.java.Assertions.srcTestJava;
import static org.openrewrite.maven.Assertions.pomXml;

class UpgradeAssertJForHamcrestMigrationTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "hamcrest-3"))
                .recipeFromResources("org.openrewrite.java.testing.hamcrest.UpgradeAssertJForHamcrestMigration");
    }

    //language=java
    private static final String HAMCREST_TEST = """
            import static org.hamcrest.MatcherAssert.assertThat;
            import static org.hamcrest.Matchers.is;

            class ATest {
                void test() {
                    assertThat(1, is(1));
                }
            }
            """;

    @DocumentExample
    @Test
    void assertJOfAnImportedBomIsManagedInThePomRatherThanUpgradingTheBom() {
        rewriteRun(
                mavenProject("app",
                        srcTestJava(java(HAMCREST_TEST)),
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <groupId>com.example</groupId>
                                            <artifactId>app</artifactId>
                                            <version>1.0</version>
                                            <properties>
                                                <spring.boot.version>2.1.4.RELEASE</spring.boot.version>
                                            </properties>
                                            <dependencyManagement>
                                                <dependencies>
                                                    <dependency>
                                                        <groupId>org.springframework.boot</groupId>
                                                        <artifactId>spring-boot-dependencies</artifactId>
                                                        <version>${spring.boot.version}</version>
                                                        <type>pom</type>
                                                        <scope>import</scope>
                                                    </dependency>
                                                </dependencies>
                                            </dependencyManagement>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.assertj</groupId>
                                                    <artifactId>assertj-core</artifactId>
                                                    <scope>test</scope>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> {
                                    assertThat(pom)
                                            .contains("<spring.boot.version>2.1.4.RELEASE</spring.boot.version>")
                                            .containsPattern(Pattern.compile(
                                                    "<dependencyManagement>\\s*<dependencies>\\s*<dependency>\\s*<groupId>org.assertj</groupId>\\s*" +
                                                            "<artifactId>assertj-core</artifactId>\\s*<version>3\\.\\d+\\.\\d+</version>"));
                                    return pom;
                                })
                        )
                )
        );
    }

    @Test
    void assertJOfItsOwnVersionIsUpgraded() {
        rewriteRun(
                mavenProject("app",
                        srcTestJava(java(HAMCREST_TEST)),
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <groupId>com.example</groupId>
                                            <artifactId>app</artifactId>
                                            <version>1.0</version>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.assertj</groupId>
                                                    <artifactId>assertj-core</artifactId>
                                                    <version>3.11.1</version>
                                                    <scope>test</scope>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> {
                                    assertThat(pom)
                                            .doesNotContain("<dependencyManagement>")
                                            .containsPattern("<version>3\\.(1[2-9]|[2-9]\\d)\\.\\d+</version>");
                                    return pom;
                                })
                        )
                )
        );
    }

    @Test
    void assertJThatAnotherDependencyBringsIsManagedInThePom() {
        rewriteRun(
                mavenProject("app",
                        srcTestJava(java(HAMCREST_TEST)),
                        //language=xml
                        pomXml(
                                """
                                        <project>
                                            <groupId>com.example</groupId>
                                            <artifactId>app</artifactId>
                                            <version>1.0</version>
                                            <dependencyManagement>
                                                <dependencies>
                                                    <dependency>
                                                        <groupId>org.springframework.boot</groupId>
                                                        <artifactId>spring-boot-dependencies</artifactId>
                                                        <version>2.1.4.RELEASE</version>
                                                        <type>pom</type>
                                                        <scope>import</scope>
                                                    </dependency>
                                                </dependencies>
                                            </dependencyManagement>
                                            <dependencies>
                                                <dependency>
                                                    <groupId>org.springframework.boot</groupId>
                                                    <artifactId>spring-boot-starter-test</artifactId>
                                                    <scope>test</scope>
                                                </dependency>
                                            </dependencies>
                                        </project>
                                        """,
                                spec -> spec.after(pom -> {
                                    assertThat(pom)
                                            .contains("<version>2.1.4.RELEASE</version>")
                                            .containsPattern(Pattern.compile(
                                                    "<groupId>org.assertj</groupId>\\s*<artifactId>assertj-core</artifactId>\\s*<version>3\\.\\d+\\.\\d+</version>"));
                                    return pom;
                                })
                        )
                )
        );
    }
}
