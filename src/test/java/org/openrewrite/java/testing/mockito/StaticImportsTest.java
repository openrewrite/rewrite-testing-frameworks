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
package org.openrewrite.java.testing.mockito;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.kotlin.KotlinParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;
import static org.openrewrite.kotlin.Assertions.kotlin;

class StaticImportsTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "mockito-core-5"))
                .parser(KotlinParser.builder()
                        .classpathFromResources(new InMemoryExecutionContext(), "mockito-core-5"))
                .recipeFromResources("org.openrewrite.java.testing.mockito.StaticImports");
    }

    @DocumentExample
    @Test
    void useMockitoAndArgumentMatchersStaticImports() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.mockito.ArgumentMatchers;
                                import org.mockito.Mockito;

                                import java.util.List;

                                class MyTest {
                                    void test() {
                                        List<String> list = Mockito.mock(List.class);
                                        Mockito.when(list.contains(ArgumentMatchers.anyString())).thenReturn(true);
                                        list.contains("a");
                                        Mockito.verify(list, Mockito.times(1)).contains(ArgumentMatchers.eq("a"));
                                    }
                                }
                                """,
                        """
                                import java.util.List;

                                import static org.mockito.ArgumentMatchers.anyString;
                                import static org.mockito.ArgumentMatchers.eq;
                                import static org.mockito.Mockito.*;

                                class MyTest {
                                    void test() {
                                        List<String> list = mock(List.class);
                                        when(list.contains(anyString())).thenReturn(true);
                                        list.contains("a");
                                        verify(list, times(1)).contains(eq("a"));
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void useBddMockitoStaticImports() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.mockito.BDDMockito;
                                import org.mockito.Mockito;

                                import java.util.List;

                                class MyTest {
                                    void test() {
                                        List<String> list = Mockito.mock(List.class);
                                        BDDMockito.given(list.size()).willReturn(1);
                                        list.size();
                                        BDDMockito.then(list).should().size();
                                    }
                                }
                                """,
                        """
                                import java.util.List;

                                import static org.mockito.BDDMockito.given;
                                import static org.mockito.BDDMockito.then;
                                import static org.mockito.Mockito.mock;

                                class MyTest {
                                    void test() {
                                        List<String> list = mock(List.class);
                                        given(list.size()).willReturn(1);
                                        list.size();
                                        then(list).should().size();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void doNotShadowLocalMethod() {
        rewriteRun(
                //language=java
                java(
                        """
                                import org.mockito.Mockito;

                                import java.util.List;

                                class MyTest {
                                    void test() {
                                        List<String> list = Mockito.mock(List.class);
                                        Mockito.verify(list).clear();
                                    }

                                    private <T> T mock(Class<T> clazz) {
                                        return null;
                                    }
                                }
                                """,
                        """
                                import org.mockito.Mockito;

                                import java.util.List;

                                import static org.mockito.Mockito.verify;

                                class MyTest {
                                    void test() {
                                        List<String> list = Mockito.mock(List.class);
                                        verify(list).clear();
                                    }

                                    private <T> T mock(Class<T> clazz) {
                                        return null;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void kotlinMockitoStaticImports() {
        rewriteRun(
                //language=kotlin
                kotlin(
                        """
                                import org.mockito.Mockito

                                class MyTest {
                                    fun test() {
                                        val list = Mockito.mock(List::class.java)
                                        Mockito.`when`(list.size).thenReturn(1)
                                        Mockito.verify(list).size
                                    }
                                }
                                """,
                        """
                                import org.mockito.Mockito.*

                                class MyTest {
                                    fun test() {
                                        val list = mock(List::class.java)
                                        `when`(list.size).thenReturn(1)
                                        verify(list).size
                                    }
                                }
                                """
                )
        );
    }
}
