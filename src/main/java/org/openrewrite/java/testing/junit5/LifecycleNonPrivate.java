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
import lombok.RequiredArgsConstructor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.ScanningRecipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.AnnotationMatcher;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.J.MethodDeclaration;
import org.openrewrite.java.tree.J.Modifier.Type;
import org.openrewrite.java.tree.JavaType;

import java.time.Duration;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static java.util.stream.Collectors.toList;

public class LifecycleNonPrivate extends ScanningRecipe<Set<String>> {

    private static final List<String> ANNOTATION_TYPES = Arrays.asList(
            "org.junit.jupiter.api.AfterAll",
            "org.junit.jupiter.api.AfterEach",
            "org.junit.jupiter.api.BeforeAll",
            "org.junit.jupiter.api.BeforeEach");

    private static final List<AnnotationMatcher> LIFECYCLE_ANNOTATION_MATCHERS = ANNOTATION_TYPES.stream().map(annoFqn -> "@" + annoFqn).map(AnnotationMatcher::new).collect(toList());

    @Getter
    final String displayName = "Make lifecycle methods non-private";

    @Getter
    final String description = "Make JUnit 5's `@AfterAll`, `@AfterEach`, `@BeforeAll` and `@BeforeEach` methods non-private.";

    @Override
    public Set<String> getInitialValue(ExecutionContext ctx) {
        return new HashSet<>();
    }

    /**
     * Collects the methods that a class of the same package would override if they were not private.
     */
    @Override
    public TreeVisitor<?, ExecutionContext> getScanner(Set<String> overridable) {
        return new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.MethodDeclaration visitMethodDeclaration(MethodDeclaration method, ExecutionContext ctx) {
                JavaType.Method type = method.getMethodType();
                if (type != null) {
                    String packageName = type.getDeclaringType().getPackageName();
                    for (JavaType.FullyQualified s = type.getDeclaringType().getSupertype(); s != null; s = s.getSupertype()) {
                        if (packageName.equals(s.getPackageName())) {
                            overridable.add(signature(s, type));
                        }
                    }
                }
                return super.visitMethodDeclaration(method, ctx);
            }
        };
    }

    private static String signature(JavaType.FullyQualified declaringType, JavaType.Method method) {
        return declaringType.getFullyQualifiedName() + '#' + method.getName() + method.getParameterTypes();
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(Set<String> overridable) {
        @SuppressWarnings("unchecked")
        TreeVisitor<?, ExecutionContext>[] usesLifecycleAnnotation = ANNOTATION_TYPES.stream().map(r -> new UsesType<>(r, false)).toArray(UsesType[]::new);
        return Preconditions.check(Preconditions.or(usesLifecycleAnnotation), new LifecycleNonPrivateVisitor(overridable));
    }

    @RequiredArgsConstructor
    private static class LifecycleNonPrivateVisitor extends JavaIsoVisitor<ExecutionContext> {
        private final Set<String> overridable;

        @Override
        public J.MethodDeclaration visitMethodDeclaration(MethodDeclaration method, ExecutionContext ctx) {
            J.MethodDeclaration md = super.visitMethodDeclaration(method, ctx);

            if (J.Modifier.hasModifier(md.getModifiers(), Type.Private) &&
                    md.getLeadingAnnotations().stream().anyMatch(ann -> LIFECYCLE_ANNOTATION_MATCHERS.stream()
                    .anyMatch(matcher -> matcher.matches(ann))) &&
                    (md.getMethodType() == null ||
                            !overridable.contains(signature(md.getMethodType().getDeclaringType(), md.getMethodType())))) {
                return maybeAutoFormat(md,
                        md.withModifiers(ListUtils.filter(md.getModifiers(),
                                modifier -> modifier.getType() != Type.Private)),
                        ctx, getCursor().getParentOrThrow());
            }
            return md;
        }
    }

    @Getter
    final Duration estimatedEffortPerOccurrence = Duration.ofMinutes(1);

}
