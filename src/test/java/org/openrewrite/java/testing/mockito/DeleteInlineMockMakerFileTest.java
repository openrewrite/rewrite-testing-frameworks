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

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openrewrite.DocumentExample;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.test.SourceSpecs.text;

class DeleteInlineMockMakerFileTest implements RewriteTest {

    private static final String MOCK_MAKER_PATH = "src/test/resources/mockito-extensions/org.mockito.plugins.MockMaker";

    @Override
    public void defaults(RecipeSpec spec) {
        spec.recipe(new DeleteInlineMockMakerFile());
    }

    @DocumentExample
    @Test
    void deleteInlineMockMakerFile() {
        rewriteRun(
                text("mock-maker-inline\n", null, spec -> spec.path(MOCK_MAKER_PATH))
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "mock-maker-inline",
            "  mock-maker-inline  \r\n",
            "# use inline\nmock-maker-inline\n",
            "mock-maker-inline # trailing comment\n",
            "\n\nmock-maker-inline\n\n",
            "org.mockito.internal.creation.bytebuddy.InlineByteBuddyMockMaker\n",
            "mock-maker-inline\nmock-maker-subclass\n"
    })
    void deleteWhenFirstEntryIsInline(String content) {
        rewriteRun(
                text(content, null, spec -> spec.path(MOCK_MAKER_PATH))
        );
    }

    @Test
    void deleteFileInMainResources() {
        rewriteRun(
                text("mock-maker-inline\n", null, spec -> spec.path("src/main/resources/mockito-extensions/org.mockito.plugins.MockMaker"))
        );
    }

    @Nested
    class NoChange {

        @ParameterizedTest
        @ValueSource(strings = {
                "mock-maker-subclass\n",
                "com.example.CustomMockMaker\n",
                "mock-maker-subclass\nmock-maker-inline\n",
                "# mock-maker-inline\n",
                ""
        })
        void keepOtherContent(String content) {
            rewriteRun(
                    text(content, spec -> spec.path(MOCK_MAKER_PATH))
            );
        }

        @Test
        void keepSimilarlyNamedFiles() {
            rewriteRun(
                    text("mock-maker-inline\n", spec -> spec.path("src/test/resources/mockito-extensions/org.mockito.plugins.StackTraceCleanerProvider")),
                    text("mock-maker-inline\n", spec -> spec.path("src/test/resources/other/org.mockito.plugins.MockMaker"))
            );
        }
    }
}
