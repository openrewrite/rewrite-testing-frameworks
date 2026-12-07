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
package org.openrewrite.java.testing.hamcrest;

import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.ScanningRecipe;
import org.openrewrite.Tree;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.JavaSourceFile;
import org.openrewrite.text.PlainText;

import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Sources that the migration of Hamcrest rewrote to AssertJ need their module to read AssertJ, where they are a Java
 * module. The module descriptor is parsed as plain text, so it is changed as text.
 */
public class RequireAssertJModule extends ScanningRecipe<RequireAssertJModule.Sources> {

    private static final Pattern REQUIRES_HAMCREST = Pattern.compile(
            "(?m)^([ \\t]*requires\\s+(?:(?:transitive|static)\\s+)*)org\\.hamcrest(\\s*;)[^\\n]*$");
    private static final Pattern REQUIRES_ASSERTJ = Pattern.compile("\\brequires\\s+(?:(?:transitive|static)\\s+)*org\\.assertj\\.core\\s*;");

    @Getter
    final String displayName = "Require AssertJ in the module descriptors of sources that use it";

    @Getter
    final String description = "Where the sources of a Java module use AssertJ, once the migration of Hamcrest has " +
            "written it, and its `module-info.java` requires Hamcrest, the module requires `org.assertj.core` too. " +
            "Where none of its sources uses Hamcrest any longer, `org.assertj.core` takes the place of `org.hamcrest`.";

    public static class Sources {
        final Set<Path> usingAssertJ = new HashSet<>();
        final Set<Path> usingHamcrest = new HashSet<>();
    }

    @Override
    public Sources getInitialValue(ExecutionContext ctx) {
        return new Sources();
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getScanner(Sources sources) {
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (tree instanceof JavaSourceFile) {
                    JavaSourceFile cu = (JavaSourceFile) tree;
                    if (new UsesType<>("org.assertj..*", true).visit(tree, ctx) != tree) {
                        sources.usingAssertJ.add(cu.getSourcePath());
                    }
                    if (new UsesType<>("org.hamcrest..*", true).visit(tree, ctx) != tree) {
                        sources.usingHamcrest.add(cu.getSourcePath());
                    }
                }
                return tree;
            }
        };
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(Sources sources) {
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (!(tree instanceof PlainText)) {
                    return tree;
                }
                PlainText text = (PlainText) tree;
                Path descriptor = text.getSourcePath();
                if (!"module-info.java".equals(String.valueOf(descriptor.getFileName()))) {
                    return tree;
                }
                Path root = descriptor.getParent() == null ? descriptor.getFileSystem().getPath("") : descriptor.getParent();
                if (!anyUnder(sources.usingAssertJ, root) || REQUIRES_ASSERTJ.matcher(text.getText()).find()) {
                    return tree;
                }
                Matcher requiresHamcrest = REQUIRES_HAMCREST.matcher(text.getText());
                if (!requiresHamcrest.find()) {
                    return tree;
                }
                String requiresAssertJ = requiresHamcrest.group(1) + "org.assertj.core" + requiresHamcrest.group(2);
                String replacement = anyUnder(sources.usingHamcrest, root) ?
                        requiresHamcrest.group() + "\n" + requiresAssertJ :
                        requiresAssertJ;
                return text.withText(text.getText().substring(0, requiresHamcrest.start()) + replacement +
                                     text.getText().substring(requiresHamcrest.end()));
            }
        };
    }

    private static boolean anyUnder(Set<Path> paths, Path root) {
        for (Path path : paths) {
            if (path.startsWith(root)) {
                return true;
            }
        }
        return false;
    }
}
