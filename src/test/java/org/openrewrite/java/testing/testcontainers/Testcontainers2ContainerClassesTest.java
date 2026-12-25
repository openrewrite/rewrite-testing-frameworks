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
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

/// Container classes that remain available (deprecated) in their old package in the Testcontainers 2.x jars,
/// so the 2.x parser classpath resolves both the old and the new type.
class Testcontainers2ContainerClassesTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .recipeFromResources("org.openrewrite.java.testing.testcontainers.Testcontainers2ContainerClasses")
                .parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(),
                                "testcontainers-2",
                                "testcontainers-clickhouse-2",
                                "testcontainers-trino-2",
                                "testcontainers-mysql-2",
                                "testcontainers-cassandra-2"));
    }

    @DocumentExample
    @Test
    void clickHouseContainer() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.testcontainers.containers.ClickHouseContainer;

                                class A {
                                    ClickHouseContainer clickhouse = null;
                                }
                                """,
                        """
                                import org.testcontainers.clickhouse.ClickHouseContainer;

                                class A {
                                    ClickHouseContainer clickhouse = null;
                                }
                                """
                )
        );
    }

    @Test
    void trinoContainer() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.testcontainers.containers.TrinoContainer;

                                class A {
                                    TrinoContainer trino = null;
                                }
                                """,
                        """
                                import org.testcontainers.trino.TrinoContainer;

                                class A {
                                    TrinoContainer trino = null;
                                }
                                """
                )
        );
    }

    @Test
    void mySqlR2dbcContainer() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.testcontainers.containers.MySQLR2DBCDatabaseContainer;

                                class A {
                                    MySQLR2DBCDatabaseContainer r2dbc = null;
                                }
                                """,
                        """
                                import org.testcontainers.mysql.MySQLR2DBCDatabaseContainer;

                                class A {
                                    MySQLR2DBCDatabaseContainer r2dbc = null;
                                }
                                """
                )
        );
    }

    @Test
    void cassandraHelpers() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.testcontainers.containers.delegate.CassandraDatabaseDelegate;
                                import org.testcontainers.containers.wait.CassandraQueryWaitStrategy;

                                class A {
                                    CassandraDatabaseDelegate delegate = null;
                                    CassandraQueryWaitStrategy strategy = null;
                                }
                                """,
                        """
                                import org.testcontainers.cassandra.CassandraDatabaseDelegate;
                                import org.testcontainers.cassandra.CassandraQueryWaitStrategy;

                                class A {
                                    CassandraDatabaseDelegate delegate = null;
                                    CassandraQueryWaitStrategy strategy = null;
                                }
                                """
                )
        );
    }
}
