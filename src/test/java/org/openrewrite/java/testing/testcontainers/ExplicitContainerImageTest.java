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

class ExplicitContainerImageTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec.parser(JavaParser.fromJavaVersion()
          .classpathFromResources(new InMemoryExecutionContext(), "testcontainers-1", "nginx"));
    }

    @DocumentExample
    @Test
    void explicitContainerImage() {
        rewriteRun(
          spec -> spec
            .recipe(new ExplicitContainerImage("org.testcontainers.containers.NginxContainer", "nginx:1.9.4", null)),
          //language=java
          java(
            """
              import org.testcontainers.containers.NginxContainer;
              class Foo {
                  NginxContainer container = new NginxContainer();
              }
              """,
            """
              import org.testcontainers.containers.NginxContainer;
              class Foo {
                  NginxContainer container = new NginxContainer("nginx:1.9.4");
              }
              """
          )
        );
    }

    @Test
    void explicitContainerImageParsed() {
        rewriteRun(
          spec -> spec
            .recipe(new ExplicitContainerImage("org.testcontainers.containers.NginxContainer", "nginx:1.9.4", true)),
          //language=java
          java(
            """
              import org.testcontainers.containers.NginxContainer;

              class Foo {
                  NginxContainer container = new NginxContainer();
              }
              """,
            """
              import org.testcontainers.containers.NginxContainer;
              import org.testcontainers.utility.DockerImageName;

              class Foo {
                  NginxContainer container = new NginxContainer(DockerImageName.parse("nginx:1.9.4"));
              }
              """
          )
        );
    }

    @Test
    void explicitContainerImages() {
        rewriteRun(
          spec -> spec.recipeFromResource(
            "/META-INF/rewrite/testcontainers.yml",
            "org.openrewrite.java.testing.testcontainers.ExplicitContainerImages"),
          //language=java
          java(
            """
              import org.testcontainers.containers.NginxContainer;
              class Foo {
                  NginxContainer container = new NginxContainer();
              }
              """,
            """
              import org.testcontainers.containers.NginxContainer;
              class Foo {
                  NginxContainer container = new NginxContainer("nginx:1.9.4");
              }
              """
          )
        );
    }

    @Test
    void explicitContainerImagesParsesImageWhereStringIsOnlyTheVersion() {
        rewriteRun(
          spec -> spec.recipeFromResource(
            "/META-INF/rewrite/testcontainers.yml",
            "org.openrewrite.java.testing.testcontainers.ExplicitContainerImages"),
          //language=java
          java(
            """
              package org.testcontainers.containers;

              import org.testcontainers.utility.DockerImageName;

              public class InfluxDBContainer<SELF extends InfluxDBContainer<SELF>> extends GenericContainer<SELF> {
                  private static final DockerImageName DEFAULT_IMAGE_NAME = DockerImageName.parse("influxdb");

                  public InfluxDBContainer() {
                      this(DEFAULT_IMAGE_NAME.withTag("1.4.3"));
                  }

                  public InfluxDBContainer(String version) {
                      this(DEFAULT_IMAGE_NAME.withTag(version));
                  }

                  public InfluxDBContainer(DockerImageName dockerImageName) {
                      super(dockerImageName);
                  }
              }
              """
          ),
          //language=java
          java(
            """
              import org.testcontainers.containers.InfluxDBContainer;

              class Foo {
                  InfluxDBContainer<?> container = new InfluxDBContainer<>();
              }
              """,
            """
              import org.testcontainers.containers.InfluxDBContainer;
              import org.testcontainers.utility.DockerImageName;

              class Foo {
                  InfluxDBContainer<?> container = new InfluxDBContainer<>(DockerImageName.parse("influxdb:1.4.3"));
              }
              """
          )
        );
    }

    @Test
    void instanceNameNamesImageAndContainer() {
        assertThat(new ExplicitContainerImage("org.testcontainers.containers.PostgreSQLContainer", "postgres:9.6.12", null).getInstanceName())
          .isEqualTo("Add image argument to container constructor `postgres:9.6.12` for `PostgreSQLContainer`");
    }

    @Test
    void instanceNameWithoutOptions() {
        assertThat(new ExplicitContainerImage(null, null, null).getInstanceName())
          .isEqualTo("Add image argument to container constructor");
    }
}
