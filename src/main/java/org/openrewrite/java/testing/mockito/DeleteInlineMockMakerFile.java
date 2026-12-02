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
import org.openrewrite.*;
import org.openrewrite.text.PlainText;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public class DeleteInlineMockMakerFile extends Recipe {

    private static final Set<String> INLINE_MOCK_MAKERS = new HashSet<>(Arrays.asList(
            "mock-maker-inline",
            "org.mockito.internal.creation.bytebuddy.InlineByteBuddyMockMaker"
    ));

    @Getter
    final String displayName = "Delete the `MockMaker` file that selects the inline mock maker";

    @Getter
    final String description = "Deletes `mockito-extensions/org.mockito.plugins.MockMaker` when its only entry is " +
            "`mock-maker-inline` or `InlineByteBuddyMockMaker`. The inline mock maker is the default as of Mockito 5, " +
            "so the file is redundant. Files that select any other mock maker are left alone. " +
            "This recipe does not check the Mockito version; use `RemoveRedundantInlineMockMaker` for that.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new FindSourceFiles("**/mockito-extensions/org.mockito.plugins.MockMaker"), new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (tree instanceof PlainText && selectsOnlyInlineMockMaker(((PlainText) tree).getText())) {
                    return null;
                }
                return tree;
            }
        });
    }

    private static boolean selectsOnlyInlineMockMaker(String text) {
        boolean found = false;
        for (String line : text.split("\\R")) {
            // Mockito's PluginFileReader ignores everything after `#`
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
