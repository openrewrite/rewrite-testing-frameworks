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
package org.openrewrite.java.testing.junit5;

import lombok.Getter;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.*;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaCoordinates;

import java.util.List;
import java.util.stream.Stream;

import static java.util.stream.Collectors.toList;

public class AddParameterizedTestAnnotation extends Recipe {
    private static final AnnotationMatcher TEST_ANNOTATION_MATCHER = new AnnotationMatcher("@org.junit.jupiter.api.Test");
    private static final AnnotationMatcher PARAM_TEST_MATCHER = new AnnotationMatcher("@org.junit.jupiter.params.ParameterizedTest");
    private static final AnnotationMatcher TEST_TEMPLATE_MATCHER = new AnnotationMatcher("@org.junit.jupiter.api.TestTemplate", true);
    private static final List<AnnotationMatcher> SOURCE_ANNOTATIONS = Stream.of(
            "ValueSource",
            "CsvSource",
            "MethodSource",
            "FieldSource",
            "NullSource",
            "EmptySource",
            "NullAndEmptySource",
            "EnumSource",
            "CsvFileSource",
            "ArgumentsSources"
    ).map(annotation -> new AnnotationMatcher("@org.junit.jupiter.params.provider." + annotation)).collect(toList());
    // Matches `@ArgumentsSource` itself, and custom annotations meta-annotated with it
    private static final AnnotationMatcher ARGUMENTS_SOURCE_MATCHER = new AnnotationMatcher("@org.junit.jupiter.params.provider.ArgumentsSource", true);

    @Getter
    final String displayName = "Add missing `@ParameterizedTest` annotation when `@ValueSource` is used or " +
            "replace `@Test` with `@ParameterizedTest`";

    @Getter
    final String description = "Add missing `@ParameterizedTest` annotation when `@ValueSource` is used or " +
            "replace `@Test` with `@ParameterizedTest`.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(Preconditions.or(
                new UsesType<>("org.junit.jupiter.params.provider.*", false),
                new UsesType<>("org.junit.jupiter.api.Test", false)), new AnnotatedMethodVisitor());
    }

    private static class AnnotatedMethodVisitor extends JavaIsoVisitor<ExecutionContext> {
        @Override
        public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration md, ExecutionContext ctx) {
            J.MethodDeclaration m = super.visitMethodDeclaration(md, ctx);

            if (m.getLeadingAnnotations().stream().anyMatch(PARAM_TEST_MATCHER::matches) ||
                    m.getLeadingAnnotations().stream().anyMatch(TEST_TEMPLATE_MATCHER::matches) ||
                    m.getLeadingAnnotations().stream().noneMatch(ann -> ARGUMENTS_SOURCE_MATCHER.matches(ann) || SOURCE_ANNOTATIONS.stream().anyMatch(matcher -> matcher.matches(ann)))) {
                return m;
            }

            // Add parameterized test annotation at the start
            JavaCoordinates coordinates = m.getCoordinates().addAnnotation((o1, o2) -> -1);
            m = JavaTemplate.builder("@ParameterizedTest")
                    .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "junit-jupiter-params-5"))
                    .imports("org.junit.jupiter.params.ParameterizedTest")
                    .build()
                    .apply(getCursor(), coordinates);
            maybeRemoveImport("org.junit.jupiter.api.Test");

            // Remove @Test annotation if present
            maybeAddImport("org.junit.jupiter.params.ParameterizedTest");
            return (J.MethodDeclaration) new RemoveAnnotationVisitor(TEST_ANNOTATION_MATCHER).visit(m, ctx, getCursor().getParentTreeCursor());
        }
    }
}
