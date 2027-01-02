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
package org.openrewrite.java.testing.cleanup;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.ScanningRecipe;
import org.openrewrite.Tree;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.NameCaseConvention;
import org.openrewrite.java.AnnotationMatcher;
import org.openrewrite.java.ChangeMethodName;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.Flag;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.J.MethodDeclaration;
import org.openrewrite.java.tree.JavaSourceFile;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Javadoc;
import org.openrewrite.java.tree.TypeUtils;

import java.time.Duration;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

public class RemoveTestPrefix extends ScanningRecipe<Set<String>> {

    private static final String OTHER_SOURCE_CALL = "other-source-call:";

    private static final List<String> RESERVED_KEYWORDS = Arrays.asList("abstract", "continue", "for", "new", "switch",
            "assert", "default", "if", "package", "synchronized", "boolean", "do", "goto", "private", "this", "break",
            "double", "implements", "protected", "throw", "byte", "else", "import", "public", "throws", "case", "enum",
            "instanceof", "return", "transient", "catch", "extends", "int", "short", "try", "char", "final",
            "interface", "static", "void", "class", "finally", "long", "strictfp", "volatile", "const", "float",
            "native", "super", "while",
            // Non keywords that still result in an error
            "null", "clone", "finalize", "hashCode", "notify", "notifyAll", "toString", "wait");

    @Getter
    final String displayName = "Remove `test` prefix from JUnit 5 tests";

    @Getter
    final String description = "Remove `test` from methods with `@Test`, `@ParameterizedTest`, `@RepeatedTest` or `@TestFactory`. They no longer have to prefix test to be usable by JUnit 5.";

    @Getter
    final Duration estimatedEffortPerOccurrence = Duration.ofMinutes(1);

    @Override
    public Set<String> getInitialValue(ExecutionContext ctx) {
        return new HashSet<>();
    }

    private static TreeVisitor<?, ExecutionContext> precondition() {
        return Preconditions.or(
                new UsesType<>("org.junit.jupiter.api.Test", false),
                new UsesType<>("org.junit.jupiter.api.TestTemplate", false),
                new UsesType<>("org.junit.jupiter.api.RepeatedTest", false),
                new UsesType<>("org.junit.jupiter.params.ParameterizedTest", false),
                new UsesType<>("org.junit.jupiter.api.TestFactory", false));
    }

    /**
     * Collects overridden methods and calls from other source files before deciding which methods can be renamed.
     */
    @Override
    public TreeVisitor<?, ExecutionContext> getScanner(Set<String> overridden) {
        TreeVisitor<?, ExecutionContext> overrides = Preconditions.check(precondition(), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                JavaType.Method type = method.getMethodType();
                if (type != null && type.getName().startsWith("test")) {
                    TypeUtils.findOverriddenMethod(type).ifPresent(o -> {
                        if (o.getDeclaringType() != null) {
                            overridden.add(o.getDeclaringType().getFullyQualifiedName() + '#' + o.getName());
                        }
                    });
                }
                return method;
            }
        });
        TreeVisitor<?, ExecutionContext> callers = new JavaIsoVisitor<ExecutionContext>() {
            private void recordCall(JavaType.@Nullable Method method) {
                if (method == null || !method.getName().startsWith("test") ||
                        method.getDeclaringType() == null ||
                        getCursor().firstEnclosing(Javadoc.class) != null) {
                    return;
                }
                JavaSourceFile source = getCursor().firstEnclosing(JavaSourceFile.class);
                if (source == null) {
                    return;
                }
                String owner = method.getDeclaringType().getFullyQualifiedName();
                for (JavaType.Method declared : source.getTypesInUse().getDeclaredMethods()) {
                    if (declared.getDeclaringType() != null && owner.equals(declared.getDeclaringType().getFullyQualifiedName())) {
                        return;
                    }
                }
                overridden.add(OTHER_SOURCE_CALL + MethodMatcher.methodPattern(method));
            }

            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                recordCall(method.getMethodType());
                return super.visitMethodInvocation(method, ctx);
            }

            @Override
            public J.MemberReference visitMemberReference(J.MemberReference reference, ExecutionContext ctx) {
                recordCall(reference.getMethodType());
                return super.visitMemberReference(reference, ctx);
            }
        };
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                callers.visit(tree, ctx);
                overrides.visit(tree, ctx);
                return tree;
            }
        };
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(Set<String> overridden) {
        return Preconditions.check(precondition(), new RemoveTestPrefixVisitor(overridden));
    }

    @RequiredArgsConstructor
    private static class RemoveTestPrefixVisitor extends JavaIsoVisitor<ExecutionContext> {

        private final Set<String> overridden;

        private static final AnnotationMatcher ANNOTATION_MATCHER = new AnnotationMatcher("@org.junit.jupiter.params.provider.MethodSource");
        private static final String STATIC_IMPORTS = "STATIC_IMPORTS";
        private static final List<AnnotationMatcher> JUNIT5_TEST_ANNOTATIONS = Arrays.asList(
                new AnnotationMatcher("@org.junit.jupiter.api.Test"),
                new AnnotationMatcher("@org.junit.jupiter.api.RepeatedTest"),
                new AnnotationMatcher("@org.junit.jupiter.params.ParameterizedTest"),
                new AnnotationMatcher("@org.junit.jupiter.api.TestFactory"),
                new AnnotationMatcher("@org.junit.jupiter.api.TestTemplate"));

        @Override
        public J.Import visitImport(J.Import _import, ExecutionContext ctx) {
            J.Import anImport = super.visitImport(_import, ctx);
            if (anImport.isStatic()) {
                Set<String> staticImports = getCursor().getNearestMessage(STATIC_IMPORTS, new HashSet<>());
                staticImports.add(anImport.getQualid().getSimpleName());
                getCursor().putMessageOnFirstEnclosing(J.CompilationUnit.class, STATIC_IMPORTS, staticImports);
            }
            return anImport;
        }

        @Override
        public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method,
                                                          ExecutionContext ctx) {
            J.MethodDeclaration m = super.visitMethodDeclaration(method, ctx);

            String simpleName = method.getSimpleName();
            int nameLength = simpleName.length();
            if (nameLength < 5 ||
                    !simpleName.startsWith("test") ||
                    !(simpleName.charAt(4) == '_' || Character.isUpperCase(simpleName.charAt(4))) ||
                    TypeUtils.isOverride(method.getMethodType()) ||
                    !hasJUnit5MethodAnnotation(method)) {
                return m;
            }

            boolean snakecase = simpleName.charAt(4) == '_' &&
                    5 < nameLength &&
                    Character.isAlphabetic(simpleName.charAt(5));
            if (!snakecase && !Character.isAlphabetic(simpleName.charAt(4))) {
                return m;
            }

            String newMethodName = snakecase ?
                    NameCaseConvention.format(NameCaseConvention.LOWER_UNDERSCORE, simpleName.substring(5)) :
                    NameCaseConvention.format(NameCaseConvention.LOWER_CAMEL, simpleName.substring(4));
            if (RESERVED_KEYWORDS.contains(newMethodName)) {
                return m;
            }

            JavaType.Method type = m.getMethodType();
            if (type == null || methodExists(type, newMethodName) ||
                    overridden.contains(OTHER_SOURCE_CALL + MethodMatcher.methodPattern(type))) {
                return m;
            }

            // Overrides in subclasses would no longer override
            if (type.getDeclaringType() != null &&
                    overridden.contains(type.getDeclaringType().getFullyQualifiedName() + '#' + simpleName)) {
                return m;
            }

            if (getCursor().getNearestMessage(STATIC_IMPORTS, new HashSet<>()).contains(newMethodName)) {
                return m;
            }

            // Skip when calling a similarly named method
            AtomicBoolean skip = new JavaIsoVisitor<AtomicBoolean>() {
                @Override
                public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, AtomicBoolean found) {
                    if (method.getName().getSimpleName().equals(newMethodName) && method.getSelect() == null) {
                        found.set(true);
                    }
                    return super.visitMethodInvocation(method, found);
                }
            }.reduce(m, new AtomicBoolean(), getCursor().getParentTreeCursor());
            if (skip.get()) {
                return m;
            }

            // Handle implied methodSource: rename both test method and source method
            boolean hasImpliedMethodSource = false;
            for (J.Annotation annotation : method.getLeadingAnnotations()) {
                if (ANNOTATION_MATCHER.matches(annotation) &&
                        (annotation.getArguments() == null || annotation.getArguments().isEmpty())) {
                    hasImpliedMethodSource = true;
                    break;
                }
            }
            if (hasImpliedMethodSource) {
                JavaType.FullyQualified declaringType = type.getDeclaringType();
                if (declaringType != null) {
                    for (JavaType.Method declaredMethod : declaringType.getMethods()) {
                        if (declaredMethod.getName().equals(simpleName) &&
                                declaredMethod.hasFlags(Flag.Static)) {
                            if (overridden.contains(OTHER_SOURCE_CALL + MethodMatcher.methodPattern(declaredMethod))) {
                                return m;
                            }
                            if (TypeUtils.findDeclaredMethod(declaringType, newMethodName,
                                    declaredMethod.getParameterTypes()).isPresent()) {
                                return m;
                            }
                            doAfterVisit(new ChangeMethodName(
                                    MethodMatcher.methodPattern(declaredMethod),
                                    newMethodName, false, false).getVisitor());
                            break;
                        }
                    }
                }
            }

            doAfterVisit(new ChangeMethodName(MethodMatcher.methodPattern(m), newMethodName, false, false).getVisitor());
            return m;
        }

        private boolean methodExists(JavaType.Method method, String newName) {
            return TypeUtils.findDeclaredMethod(method.getDeclaringType(), newName, method.getParameterTypes()).orElse(null) != null;
        }

        private static boolean hasJUnit5MethodAnnotation(MethodDeclaration method) {
            for (J.Annotation a : method.getLeadingAnnotations()) {
                for (AnnotationMatcher matcher : JUNIT5_TEST_ANNOTATIONS) {
                    if (matcher.matches(a)) {
                        return true;
                    }
                }
            }
            return false;
        }
    }

}
