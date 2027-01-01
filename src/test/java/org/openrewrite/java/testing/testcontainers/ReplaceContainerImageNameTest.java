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
package org.openrewrite.java.testing.testcontainers;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.java.Assertions.java;

class ReplaceContainerImageNameTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec
          .recipe(new ReplaceContainerImageName(
            "org.testcontainers.containers.KafkaContainer",
            "confluentinc/cp-kafka",
            "apache/kafka-native:4.0.2"))
          .parser(JavaParser.fromJavaVersion()
            .classpathFromResources(new InMemoryExecutionContext(), "testcontainers-1", "kafka-1.20.6", "junit-4"));
    }

    @DocumentExample
    @Test
    void replaceConfluentWithKafkaNative() {
        rewriteRun(
          //language=java
          java(
            """
              import org.testcontainers.containers.KafkaContainer;
              import org.testcontainers.utility.DockerImageName;

              class A {
                  KafkaContainer kafka = new KafkaContainer(DockerImageName.parse("confluentinc/cp-kafka:7.5.3"));
              }
              """,
            """
              import org.testcontainers.containers.KafkaContainer;
              import org.testcontainers.utility.DockerImageName;

              class A {
                  KafkaContainer kafka = new KafkaContainer(DockerImageName.parse("apache/kafka-native:4.0.2"));
              }
              """
          )
        );
    }

    @Test
    void preservesVaultImageSuffix() {
        rewriteRun(
          spec -> spec
            .recipeFromResource("/META-INF/rewrite/testcontainers.yml",
              "org.openrewrite.java.testing.testcontainers.ExplicitContainerImages")
            .parser(JavaParser.fromJavaVersion()
              .classpathFromResources(new InMemoryExecutionContext(), "testcontainers-1", "vault-1.20.6", "junit-4")),
          //language=java
          java(
            """
              import org.testcontainers.utility.DockerImageName;
              import org.testcontainers.vault.VaultContainer;

              class A {
                  VaultContainer<?> tagged = new VaultContainer<>(DockerImageName.parse("vault:1.13.3"));
                  VaultContainer<?> digest = new VaultContainer<>(DockerImageName.parse("vault@sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"));
                  VaultContainer<?> plain = new VaultContainer<>(DockerImageName.parse("vault"));
              }
              """,
            """
              import org.testcontainers.utility.DockerImageName;
              import org.testcontainers.vault.VaultContainer;

              class A {
                  VaultContainer<?> tagged = new VaultContainer<>(DockerImageName.parse("hashicorp/vault:1.13.3"));
                  VaultContainer<?> digest = new VaultContainer<>(DockerImageName.parse("hashicorp/vault@sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"));
                  VaultContainer<?> plain = new VaultContainer<>(DockerImageName.parse("hashicorp/vault"));
              }
              """
          )
        );
    }

    @Test
    void leavesSimilarNamesAndUnrelatedImagesAlone() {
        rewriteRun(
          //language=java
          java(
            """
              import org.testcontainers.containers.GenericContainer;
              import org.testcontainers.containers.KafkaContainer;
              import org.testcontainers.utility.DockerImageName;

              class A {
                  KafkaContainer kafka = new KafkaContainer(DockerImageName.parse("confluentinc/cp-kafka-rest:7.5.3"));
                  GenericContainer<?> other = new GenericContainer<>(DockerImageName.parse("confluentinc/cp-kafka:7.5.3"));
                  DockerImageName standalone = new DockerImageName("confluentinc/cp-kafka:7.5.3");
              }
              """
          )
        );
    }

    @Test
    void doesNotChangeNonMatchingImage() {
        rewriteRun(
          //language=java
          java(
            """
              import org.testcontainers.containers.KafkaContainer;
              import org.testcontainers.utility.DockerImageName;

              class A {
                  KafkaContainer kafka = new KafkaContainer(DockerImageName.parse("apache/kafka-native:4.0.2"));
              }
              """
          )
        );
    }

    @Test
    void replaceInDockerImageNameConstructor() {
        rewriteRun(
          //language=java
          java(
            """
              import org.testcontainers.containers.KafkaContainer;
              import org.testcontainers.utility.DockerImageName;

              class A {
                  KafkaContainer kafka = new KafkaContainer(new DockerImageName("confluentinc/cp-kafka:7.5.3"));
              }
              """,
            """
              import org.testcontainers.containers.KafkaContainer;
              import org.testcontainers.utility.DockerImageName;

              class A {
                  KafkaContainer kafka = new KafkaContainer(new DockerImageName("apache/kafka-native:4.0.2"));
              }
              """
          )
        );
    }

    @Test
    void preservesTagWhenNewImageHasNoTag() {
        rewriteRun(
          spec -> spec
            .recipe(new ReplaceContainerImageName(
              "org.testcontainers.containers.ClickHouseContainer",
              "yandex/clickhouse-server",
              "clickhouse/clickhouse-server"))
            .parser(JavaParser.fromJavaVersion()
              .classpathFromResources(new InMemoryExecutionContext(), "testcontainers-2", "testcontainers-clickhouse-2")),
          //language=java
          java(
            """
              import org.testcontainers.containers.ClickHouseContainer;
              import org.testcontainers.utility.DockerImageName;

              class A {
                  ClickHouseContainer ch = new ClickHouseContainer(DockerImageName.parse("yandex/clickhouse-server:21.8.15"));
              }
              """,
            """
              import org.testcontainers.containers.ClickHouseContainer;
              import org.testcontainers.utility.DockerImageName;

              class A {
                  ClickHouseContainer ch = new ClickHouseContainer(DockerImageName.parse("clickhouse/clickhouse-server:21.8.15"));
              }
              """
          )
        );
    }

    @Test
    void doesNotChangeImageOutsideDockerImageNameParse() {
        rewriteRun(
          //language=java
          java(
            """
              import org.testcontainers.containers.KafkaContainer;

              class A {
                  String image = "confluentinc/cp-kafka:7.5.3";
              }
              """
          )
        );
    }

    @Test
    void instanceNameNamesOldAndNewImage() {
        assertThat(new ReplaceContainerImageName("org.testcontainers.containers.ClickHouseContainer", "yandex/clickhouse-server", "clickhouse/clickhouse-server").getInstanceName())
          .isEqualTo("Replace container image name `yandex/clickhouse-server` to `clickhouse/clickhouse-server`");
    }
}
