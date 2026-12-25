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
package org.openrewrite.java.testing.assertj;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.kotlin.KotlinParser;
import org.openrewrite.test.RewriteTest;

import java.util.stream.Stream;

import static org.openrewrite.kotlin.Assertions.kotlin;

class JUnitToAssertJKotlinTest implements RewriteTest {

    static Stream<Recipe> recipes() {
        return Stream.of(
                new JUnitAssertArrayEqualsToAssertThat(),
                new JUnitAssertEqualsToAssertThat(),
                new JUnitAssertFalseToAssertThat(),
                new JUnitAssertInstanceOfToAssertThat(),
                new JUnitAssertNotEqualsToAssertThat(),
                new JUnitAssertNotNullToAssertThat(),
                new JUnitAssertNullToAssertThat(),
                new JUnitAssertSameToAssertThat(),
                new JUnitAssertThrowsToAssertExceptionType(),
                new JUnitAssertTrueToAssertThat(),
                new JUnitFailToAssertJFail(),
                new JUnitTryFailToAssertThatThrownBy()
        );
    }

    @MethodSource("recipes")
    @ParameterizedTest
    void kotlinUnchanged(Recipe recipe) {
        rewriteRun(
                spec -> spec.recipe(recipe)
                        .parser(KotlinParser.builder()
                                .classpathFromResources(new InMemoryExecutionContext(), "junit-jupiter-api-5")),
                //language=kotlin
                kotlin(
                        """
                                import org.junit.jupiter.api.Assertions.*
                                import org.junit.jupiter.api.Test

                                class KotlinTest {
                                    private val list = listOf("a")
                                    private val arr = arrayOf("a")

                                    @Test
                                    fun `junit assertions stay as they are`() {
                                        val x: String? = "a"
                                        assertArrayEquals(arrayOf("a"), arr)
                                        assertArrayEquals(arrayOf("a"), arr, "msg")
                                        assertEquals("a", x)
                                        assertEquals("a", x, "msg")
                                        assertFalse(list.isEmpty())
                                        assertFalse(list.isEmpty(), "msg")
                                        assertInstanceOf(String::class.java, x)
                                        assertNotEquals("b", x)
                                        assertNotEquals("b", x, "msg")
                                        assertNotNull(x)
                                        assertNotNull(x, "msg")
                                        assertNull(null)
                                        assertSame(x, x)
                                        assertSame(x, x, "msg")
                                        assertThrows(IllegalStateException::class.java) { error("x") }
                                        assertTrue(list.isNotEmpty())
                                        assertTrue(list.isNotEmpty(), "msg")
                                        try {
                                            error("x")
                                            fail("boom")
                                        } catch (e: IllegalStateException) {
                                        }
                                    }
                                }
                                """
                )
        );
    }
}
