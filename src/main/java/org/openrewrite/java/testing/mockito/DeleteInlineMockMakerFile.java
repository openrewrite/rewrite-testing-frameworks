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

import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Recipe;
import org.openrewrite.Tree;
import org.openrewrite.TreeVisitor;
import org.openrewrite.text.PlainText;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Deletes a {@code mockito-extensions/org.mockito.plugins.MockMaker} file whose only effective entry selects the
 * inline mock maker. Whether the module is on Mockito 5 is decided by the caller, see
 * {@code org.openrewrite.java.testing.mockito.RemoveRedundantInlineMockMaker}.
 */
public class DeleteInlineMockMakerFile extends Recipe {

    private static final String MOCK_MAKER_FILE_NAME = "org.mockito.plugins.MockMaker";
    private static final String MOCKITO_EXTENSIONS_DIR = "mockito-extensions";
    private static final Set<String> INLINE_MOCK_MAKERS = new HashSet<>(Arrays.asList(
            "mock-maker-inline",
            "org.mockito.internal.creation.bytebuddy.InlineByteBuddyMockMaker"
    ));

    @Getter
    final String displayName = "Delete the `MockMaker` file that selects the inline mock maker";

    @Getter
    final String description = "Deletes `mockito-extensions/org.mockito.plugins.MockMaker` when its only entry is " +
            "`mock-maker-inline`. The inline mock maker is the default as of Mockito 5, so the file is redundant. " +
            "Files that select any other mock maker are left alone. " +
            "This recipe does not check the Mockito version; use `RemoveRedundantInlineMockMaker` for that.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (tree instanceof PlainText &&
                    isMockMakerFile(((PlainText) tree).getSourcePath()) &&
                    selectsOnlyInlineMockMaker(((PlainText) tree).getText())) {
                    return null;
                }
                return tree;
            }
        };
    }

    private static boolean isMockMakerFile(Path path) {
        Path fileName = path.getFileName();
        Path parent = path.getParent();
        return fileName != null && MOCK_MAKER_FILE_NAME.equals(fileName.toString()) &&
               parent != null && parent.getFileName() != null &&
               MOCKITO_EXTENSIONS_DIR.equals(parent.getFileName().toString());
    }

    private static boolean selectsOnlyInlineMockMaker(String text) {
        boolean found = false;
        for (String line : text.split("\\R")) {
            // `ServiceLoader`-style comment handling: everything after `#` is ignored
            int hash = line.indexOf('#');
            String entry = (hash >= 0 ? line.substring(0, hash) : line).trim();
            if (entry.isEmpty()) {
                continue;
            }
            if (!INLINE_MOCK_MAKERS.contains(entry)) {
                return false;
            }
            found = true;
        }
        return found;
    }
}
