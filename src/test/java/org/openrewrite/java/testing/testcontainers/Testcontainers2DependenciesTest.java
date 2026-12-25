/*
 * Copyright 2025 the original author or authors.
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
package org.openrewrite.java.testing.testcontainers;

import org.junit.jupiter.api.Test;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.gradle.Assertions.buildGradle;
import static org.openrewrite.gradle.Assertions.buildGradleKts;
import static org.openrewrite.gradle.toolingapi.Assertions.withToolingApi;
import static org.openrewrite.maven.Assertions.pomXml;

class Testcontainers2DependenciesTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipeFromResource("/META-INF/rewrite/testcontainers.yml",
                "org.openrewrite.java.testing.testcontainers.Testcontainers2Dependencies");
    }

    @Test
    void gradleGroovy() {
        rewriteRun(
                spec -> spec.beforeRecipe(withToolingApi()),
                buildGradle(
                        //language=groovy
                        """
                                plugins {
                                    id 'java-library'
                                }
                                repositories {
                                    mavenCentral()
                                }
                                dependencies {
                                    testImplementation 'org.testcontainers:testcontainers:1.21.3'
                                    testImplementation 'org.testcontainers:mysql:1.21.3'
                                    testImplementation 'org.testcontainers:junit-jupiter:1.21.3'
                                    testImplementation 'com.example:mysql:1.0.0'
                                }
                                """,
                        spec -> spec.after(actual -> assertThat(actual)
                                .contains("'org.testcontainers:testcontainers:2.")
                                .contains("'org.testcontainers:testcontainers-mysql:2.")
                                .contains("'org.testcontainers:testcontainers-junit-jupiter:2.")
                                .doesNotContain("org.testcontainers:mysql")
                                .doesNotContain("org.testcontainers:junit-jupiter")
                                .doesNotContain(":1.21.3")
                                // unrelated group with the same artifactId is untouched
                                .contains("'com.example:mysql:1.0.0'")
                                .actual())
                )
        );
    }

    @Test
    void gradleKotlin() {
        rewriteRun(
                spec -> spec.beforeRecipe(withToolingApi()),
                buildGradleKts(
                        //language=kotlin
                        """
                                plugins {
                                    `java-library`
                                }
                                repositories {
                                    mavenCentral()
                                }
                                dependencies {
                                    testImplementation("org.testcontainers:testcontainers:1.21.3")
                                    testImplementation("org.testcontainers:postgresql:1.21.3")
                                    testImplementation("com.example:postgresql:1.0.0")
                                }
                                """,
                        spec -> spec.after(actual -> assertThat(actual)
                                .contains("\"org.testcontainers:testcontainers:2.")
                                .contains("\"org.testcontainers:testcontainers-postgresql:2.")
                                .doesNotContain("org.testcontainers:postgresql")
                                .doesNotContain(":1.21.3")
                                .contains("\"com.example:postgresql:1.0.0\"")
                                .actual())
                )
        );
    }

    @Test
    void mavenVersionInProperty() {
        rewriteRun(
                pomXml(
                        //language=xml
                        """
                                <project>
                                    <modelVersion>4.0.0</modelVersion>
                                    <groupId>org.openrewrite.example</groupId>
                                    <artifactId>testcontainers</artifactId>
                                    <version>1.0-SNAPSHOT</version>
                                    <properties>
                                        <testcontainers.version>1.21.3</testcontainers.version>
                                    </properties>
                                    <dependencies>
                                        <dependency>
                                            <groupId>org.testcontainers</groupId>
                                            <artifactId>testcontainers</artifactId>
                                            <version>${testcontainers.version}</version>
                                        </dependency>
                                        <dependency>
                                            <groupId>org.testcontainers</groupId>
                                            <artifactId>mysql</artifactId>
                                            <version>${testcontainers.version}</version>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """,
                        spec -> spec.after(actual -> assertThat(actual)
                                .containsPattern("<testcontainers.version>2\\.\\d+\\.\\d+</testcontainers.version>")
                                .contains("<artifactId>testcontainers-mysql</artifactId>")
                                .doesNotContain("<artifactId>mysql</artifactId>")
                                .doesNotContain("1.21.3")
                                .actual())
                )
        );
    }

    @Test
    void mavenBomManagedVersion() {
        rewriteRun(
                pomXml(
                        //language=xml
                        """
                                <project>
                                    <modelVersion>4.0.0</modelVersion>
                                    <groupId>org.openrewrite.example</groupId>
                                    <artifactId>testcontainers</artifactId>
                                    <version>1.0-SNAPSHOT</version>
                                    <dependencyManagement>
                                        <dependencies>
                                            <dependency>
                                                <groupId>org.testcontainers</groupId>
                                                <artifactId>testcontainers-bom</artifactId>
                                                <version>1.21.3</version>
                                                <type>pom</type>
                                                <scope>import</scope>
                                            </dependency>
                                        </dependencies>
                                    </dependencyManagement>
                                    <dependencies>
                                        <dependency>
                                            <groupId>org.testcontainers</groupId>
                                            <artifactId>mysql</artifactId>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """,
                        spec -> spec.after(actual -> assertThat(actual)
                                .contains("<artifactId>testcontainers-mysql</artifactId>")
                                .doesNotContain("<artifactId>mysql</artifactId>")
                                .containsPattern("<artifactId>testcontainers-bom</artifactId>\\s*<version>2\\.\\d+\\.\\d+</version>")
                                .actual())
                )
        );
    }
}
