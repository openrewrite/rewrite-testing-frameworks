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
package org.openrewrite.java.testing.junit5;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.tree.J;
import org.openrewrite.test.RecipeQualityValidation;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.java.tree.TypeUtils.isOfClassType;

class UpdateMockWebServerMockResponseTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(),
                                "mockwebserver-4.10",
                                "okhttp-4.10",
                                "okio-jvm-3.12",
                                "junit-4"
                        ))
                .afterParser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(),
                                "mockwebserver3",
                                "okhttp-4.10",
                                "okio-jvm-3.12"
                        ))
                .recipeQualityValidation(RecipeQualityValidation.builder()
                        .parserTypedTrees(true)
                        .compilableOutput(true)
                        .build())
                .recipe(new UpdateMockWebServerMockResponse());
    }

    @DocumentExample
    @Test
    void typicalUseCase() {
        rewriteRun(
                //language=java
                java(
                        """
                                import okhttp3.mockwebserver.MockResponse;
                                import okhttp3.mockwebserver.MockWebServer;

                                class ApiUnitTest {
                                    private MockWebServer mockWebServer = new MockWebServer();
                                    void testGet() {
                                        String body = "{\\"message\\":\\"Hello, World!\\"}";
                                        mockWebServer.enqueue(new MockResponse()
                                                .setHeader("Content-Type", "application/json; charset=utf-8")
                                                .setBody(body)
                                                .setResponseCode(200));
                                    }
                                }
                                """,
                        """
                                import mockwebserver3.MockResponse;
                                import mockwebserver3.MockWebServer;

                                class ApiUnitTest {
                                    private MockWebServer mockWebServer = new MockWebServer();
                                    void testGet() {
                                        String body = "{\\"message\\":\\"Hello, World!\\"}";
                                        mockWebServer.enqueue(new MockResponse.Builder()
                                                .setHeader("Content-Type", "application/json; charset=utf-8")
                                                .body(body)
                                                .code(200)
                                                .build());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void shouldMigrateMockResponseToBuilder() {
        rewriteRun(
                //language=java
                java(
                        """
                                import okhttp3.Headers;
                                import okhttp3.mockwebserver.MockResponse;
                                import okhttp3.mockwebserver.MockWebServer;

                                class A {
                                    private Headers.Builder headersBuilder = new Headers.Builder();
                                    private MockWebServer mockWebServer = new MockWebServer();
                                    private MockResponse mockResponse = new MockResponse()
                                        .setStatus("a")
                                        .setHeaders(headersBuilder.build())
                                        .setHeader("headerA", "someValue");
                                    private okhttp3.mockwebserver.MockResponse mockResponse2 = new okhttp3.mockwebserver.MockResponse();

                                    void methodA() {
                                        mockResponse.setStatus("d");
                                        mockWebServer.enqueue(mockResponse);
                                        mockResponse.status("e");
                                        String status = mockResponse.getStatus();
                                    }

                                    void methodB() {
                                        mockWebServer.enqueue(
                                          new MockResponse()
                                            .setStatus("hi")
                                            .setHeaders(headersBuilder.build())
                                        );
                                    }
                                }
                                """,
                        """
                                import mockwebserver3.MockResponse;
                                import okhttp3.Headers;
                                import mockwebserver3.MockWebServer;

                                class A {
                                    private Headers.Builder headersBuilder = new Headers.Builder();
                                    private MockWebServer mockWebServer = new MockWebServer();
                                    private MockResponse.Builder mockResponse = new MockResponse.Builder()
                                        .status("a")
                                        .headers(headersBuilder.build())
                                        .setHeader("headerA", "someValue");
                                    private MockResponse.Builder mockResponse2 = new MockResponse.Builder();

                                    void methodA() {
                                        mockResponse.status("d");
                                        mockWebServer.enqueue(mockResponse.build());
                                        mockResponse.status("e");
                                        String status = mockResponse.getStatus();
                                    }

                                    void methodB() {
                                        mockWebServer.enqueue(
                                          new MockResponse.Builder()
                                                        .status("hi")
                                                        .headers(headersBuilder.build())
                                                        .build());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void dispatcherReturnTypeAndGetPathRename() {
        rewriteRun(
                //language=java
                java(
                        """
                                import okhttp3.mockwebserver.Dispatcher;
                                import okhttp3.mockwebserver.MockResponse;
                                import okhttp3.mockwebserver.MockWebServer;
                                import okhttp3.mockwebserver.RecordedRequest;

                                class A {
                                    void configure() {
                                        MockWebServer mockRepo = new MockWebServer();
                                        mockRepo.setDispatcher(new Dispatcher() {
                                            @Override
                                            public MockResponse dispatch(RecordedRequest request) {
                                                String path = request.getPath();
                                                if (path == null) {
                                                    return new MockResponse().setResponseCode(404);
                                                }
                                                if ("/".equals(path)) {
                                                    return new MockResponse().setResponseCode(200);
                                                }
                                                return new MockResponse().setResponseCode(404);
                                            }
                                        });
                                    }
                                }
                                """,
                        """
                                import mockwebserver3.MockResponse;
                                import mockwebserver3.Dispatcher;
                                import mockwebserver3.MockWebServer;
                                import mockwebserver3.RecordedRequest;

                                class A {
                                    void configure() {
                                        MockWebServer mockRepo = new MockWebServer();
                                        mockRepo.setDispatcher(new Dispatcher() {
                                            @Override
                                            public MockResponse dispatch(RecordedRequest request) {
                                                String path = request.getTarget();
                                                if (path == null) {
                                                    return new MockResponse.Builder().code(404).build();
                                                }
                                                if ("/".equals(path)) {
                                                    return new MockResponse.Builder().code(200).build();
                                                }
                                                return new MockResponse.Builder().code(404).build();
                                            }
                                        });
                                    }
                                }
                                """,
                        // Neither TypeValidation nor parserTypedTrees checks that a method declaration's return type is resolved
                        spec -> spec.afterRecipe(cu -> new JavaIsoVisitor<Integer>() {
                            @Override
                            public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, Integer p) {
                                if ("dispatch".equals(method.getSimpleName())) {
                                    assertThat(method.getReturnTypeExpression().getType())
                                            .matches(type -> isOfClassType(type, "mockwebserver3.MockResponse"));
                                }
                                return super.visitMethodDeclaration(method, p);
                            }
                        }.visit(cu, 0))
                )
        );
    }

    @Test
    void ownMethodTakesBuilder() {
        rewriteRun(
                //language=java
                java(
                        """
                                import okhttp3.mockwebserver.MockResponse;
                                import okhttp3.mockwebserver.MockWebServer;

                                class A {
                                    MockWebServer server;

                                    void enqueue(MockResponse response) {
                                        server.enqueue(response);
                                    }

                                    void test() {
                                        enqueue(new MockResponse().setResponseCode(200));
                                    }
                                }
                                """,
                        """
                                import mockwebserver3.MockResponse;
                                import mockwebserver3.MockWebServer;

                                class A {
                                    MockWebServer server;

                                    void enqueue(MockResponse.Builder response) {
                                        server.enqueue(response.build());
                                    }

                                    void test() {
                                        enqueue(new MockResponse.Builder().code(200));
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void verifyMockResponseToBuilderMethodCoverage() {
        rewriteRun(
                //language=java
                java(
                        """
                                import okio.Buffer;
                                import okhttp3.Headers;
                                import okhttp3.WebSocketListener;
                                import okhttp3.internal.http2.Settings;
                                import okhttp3.mockwebserver.MockResponse;
                                import okhttp3.mockwebserver.PushPromise;
                                import java.util.concurrent.TimeUnit;
                                import okhttp3.mockwebserver.MockWebServer;

                                class A {
                                    PushPromise pushPromise;
                                    Settings settings;
                                    WebSocketListener webSocketListener;

                                    void configureFully(MockResponse mockResponse) {
                                        MockResponse mrA = mockResponse.addHeader("accept:application/json");
                                        MockResponse mrB = mockResponse.addHeader("accept", "application/json");
                                        MockResponse mrC = mockResponse.addHeaderLenient("accept", "application/json");
                                        MockResponse mrD = mockResponse.removeHeader("accept");
                                        MockResponse mrE = mockResponse.setBody("Lorem ipsum");
                                        MockResponse mrF = mockResponse.setBody(new Buffer());
                                        MockResponse mrG = mockResponse.setBodyDelay(30L, TimeUnit.SECONDS);
                                        MockResponse mrH = mockResponse.setChunkedBody("Lorem ipsum", 2048);
                                        MockResponse mrI = mockResponse.setChunkedBody(new Buffer(), 2048);
                                        MockResponse mrJ = mockResponse.setHeader("accept","application/json");
                                        MockResponse mrK = mockResponse.setHeaders(new Headers.Builder().add("accept:application/json").build());
                                        MockResponse mrL = mockResponse.setHeadersDelay(30L, TimeUnit.SECONDS);
                                        MockResponse mrN = mockResponse.setResponseCode(200);
                                        MockResponse mrO = mockResponse.setStatus("OK");
                                        MockResponse mrP = mockResponse.setTrailers(new Headers.Builder().add("x-trailer:value").build());
                                        MockResponse mrQ = mockResponse.throttleBody(1024, 1, TimeUnit.SECONDS);
                                        MockResponse mrR = mockResponse.withPush(pushPromise);
                                        MockResponse mrS = mockResponse.withSettings(settings);
                                        MockResponse mrT = mockResponse.withWebSocketUpgrade(webSocketListener);
                                        mockResponse.headers(new Headers.Builder().build());
                                        mockResponse.status("OK");
                                        mockResponse.trailers(new Headers.Builder().build());
                                    }
                                }
                                """,
                        """
                                import okio.Buffer;
                                import mockwebserver3.MockResponse;
                                import okhttp3.Headers;
                                import okhttp3.WebSocketListener;
                                import okhttp3.internal.http2.Settings;
                                import mockwebserver3.PushPromise;
                                import java.util.concurrent.TimeUnit;
                                import mockwebserver3.MockWebServer;

                                class A {
                                    PushPromise pushPromise;
                                    Settings settings;
                                    WebSocketListener webSocketListener;

                                    void configureFully(MockResponse.Builder mockResponse) {
                                        MockResponse.Builder mrA = mockResponse.addHeader("accept:application/json");
                                        MockResponse.Builder mrB = mockResponse.addHeader("accept", "application/json");
                                        MockResponse.Builder mrC = mockResponse.addHeaderLenient("accept", "application/json");
                                        MockResponse.Builder mrD = mockResponse.removeHeader("accept");
                                        MockResponse.Builder mrE = mockResponse.body("Lorem ipsum");
                                        MockResponse.Builder mrF = mockResponse.body(new Buffer());
                                        MockResponse.Builder mrG = mockResponse.bodyDelay(30L, TimeUnit.SECONDS);
                                        MockResponse.Builder mrH = mockResponse.chunkedBody("Lorem ipsum", 2048);
                                        MockResponse.Builder mrI = mockResponse.chunkedBody(new Buffer(), 2048);
                                        MockResponse.Builder mrJ = mockResponse.setHeader("accept","application/json");
                                        MockResponse.Builder mrK = mockResponse.headers(new Headers.Builder().add("accept:application/json").build());
                                        MockResponse.Builder mrL = mockResponse.headersDelay(30L, TimeUnit.SECONDS);
                                        MockResponse.Builder mrN = mockResponse.code(200);
                                        MockResponse.Builder mrO = mockResponse.status("OK");
                                        MockResponse.Builder mrP = mockResponse.trailers(new Headers.Builder().add("x-trailer:value").build());
                                        MockResponse.Builder mrQ = mockResponse.throttleBody(1024, 1, TimeUnit.SECONDS);
                                        MockResponse.Builder mrR = mockResponse.addPush(pushPromise);
                                        MockResponse.Builder mrS = mockResponse.settings(settings);
                                        MockResponse.Builder mrT = mockResponse.webSocketUpgrade(webSocketListener);
                                        mockResponse.headers(new Headers.Builder().build());
                                        mockResponse.status("OK");
                                        mockResponse.trailers(new Headers.Builder().build());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void lambdaReturnInsideDispatchIsNotBuilt() {
        rewriteRun(
                //language=java
                java(
                        """
                                import okhttp3.mockwebserver.Dispatcher;
                                import okhttp3.mockwebserver.MockResponse;
                                import okhttp3.mockwebserver.RecordedRequest;
                                import java.util.function.Supplier;

                                class A extends Dispatcher {
                                    @Override
                                    public MockResponse dispatch(RecordedRequest request) {
                                        Supplier<Integer> code = () -> {
                                            return 404;
                                        };
                                        return new MockResponse().setResponseCode(code.get());
                                    }
                                }
                                """,
                        """
                                import mockwebserver3.MockResponse;
                                import mockwebserver3.Dispatcher;
                                import mockwebserver3.RecordedRequest;
                                import java.util.function.Supplier;

                                class A extends Dispatcher {
                                    @Override
                                    public MockResponse dispatch(RecordedRequest request) {
                                        Supplier<Integer> code = () -> {
                                            return 404;
                                        };
                                        return new MockResponse.Builder().code(code.get()).build();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void http2ErrorCodeIsNotTheStatusCode() {
        rewriteRun(
                spec -> spec.recipeQualityValidation(RecipeQualityValidation.builder().parserTypedTrees(true).compilableOutput(false).build()),
                //language=java
                java(
                        """
                                import okhttp3.mockwebserver.MockResponse;

                                class A {
                                    MockResponse response() {
                                        return new MockResponse().setResponseCode(200).setHttp2ErrorCode(8);
                                    }
                                }
                                """,
                        """
                                import mockwebserver3.MockResponse;

                                class A {
                                    MockResponse.Builder response() {
                                        return new MockResponse.Builder().code(200).setHttp2ErrorCode(8);
                                    }
                                }
                                """,
                        // The 5.x Builder has no counterpart, so the call is left for a person to migrate and cannot compile
                        spec -> spec.afterRecipe(cu -> { })
                )
        );
    }
}
