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
package org.openrewrite.java.testing.datafaker;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.maven.Assertions.pomXml;

class JavaFakerToDataFakerTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipeFromResource("/META-INF/rewrite/datafaker.yml", "org.openrewrite.java.testing.datafaker.JavaFakerToDataFaker")
                .parser(JavaParser.fromJavaVersion().classpathFromResources(new InMemoryExecutionContext(), "javafaker-1", "datafaker-2"));
    }

    @DocumentExample
    @Test
    void javaFakerToDataFaker() {
        rewriteRun(
                //language=java
                java(
                        """
                                import com.github.javafaker.Faker;
                                class A {
                                    void method() {
                                        Faker faker = new Faker();
                                        String name = faker.name().fullName();
                                        String address = faker.address().fullAddress();

                                        String md5 = faker.crypto().md5();
                                        String relationship = faker.relationships().sibling();
                                    }
                                }
                                """,
                        """
                                import net.datafaker.Faker;
                                class A {
                                    void method() {
                                        Faker faker = new Faker();
                                        String name = faker.name().fullName();
                                        String address = faker.address().fullAddress();

                                        String md5 = faker.hashing().md5();
                                        String relationship = faker.relationships().sibling();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void typeInSubpackage() {
        rewriteRun(
                //language=java
                java(
                        """
                                import com.github.javafaker.service.RandomService;
                                class A {
                                    RandomService random = new RandomService();
                                }
                                """,
                        """
                                import net.datafaker.service.RandomService;
                                class A {
                                    RandomService random = new RandomService();
                                }
                                """
                )
        );
    }

    @Test
    void changesDependencyToJava8CompatibleDatafakerVersion() {
        rewriteRun(
                //language=xml
                pomXml(
                        """
                                <project>
                                    <groupId>com.example</groupId>
                                    <artifactId>sample-project</artifactId>
                                    <version>1.0-SNAPSHOT</version>
                                    <dependencies>
                                        <dependency>
                                            <groupId>com.github.javafaker</groupId>
                                            <artifactId>javafaker</artifactId>
                                            <version>1.0.2</version>
                                            <scope>test</scope>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """,
                        """
                                <project>
                                    <groupId>com.example</groupId>
                                    <artifactId>sample-project</artifactId>
                                    <version>1.0-SNAPSHOT</version>
                                    <dependencies>
                                        <dependency>
                                            <groupId>net.datafaker</groupId>
                                            <artifactId>datafaker</artifactId>
                                            <version>1.9.0</version>
                                            <scope>test</scope>
                                        </dependency>
                                    </dependencies>
                                </project>
                                """
                )
        );
    }
}
