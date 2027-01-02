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
import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.ScanningRecipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.AnnotationMatcher;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.Flag;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.J.MethodDeclaration;
import org.openrewrite.java.tree.J.Modifier.Type;
import org.openrewrite.java.tree.JavaSourceFile;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

import java.time.Duration;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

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

    @Override
    public TreeVisitor<?, ExecutionContext> getScanner(Set<String> usedOutside) {
        return new UsedOutsideVisitor(usedOutside);
    }

    private static String signature(JavaType.Method method) {
        return method.getDeclaringType().getFullyQualifiedName() + '#' + method.getName() + method.getParameterTypes();
    }

    /**
     * Collects the private methods that other classes of the package would override, or might call, if they were not private.
     */
    @RequiredArgsConstructor
    private static class UsedOutsideVisitor extends JavaIsoVisitor<ExecutionContext> {
        private final Set<String> usedOutside;

        @Override
        public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
            J.ClassDeclaration cd = super.visitClassDeclaration(classDecl, ctx);
            if (cd.getType() != null) {
                collectImplemented(cd.getType(), cd.getType());
            }
            return cd;
        }

        private void collectImplemented(JavaType.FullyQualified type, JavaType.FullyQualified implementing) {
            for (JavaType.FullyQualified i : type.getInterfaces()) {
                for (JavaType.Method m : i.getMethods()) {
                    if (!m.hasFlags(Flag.Static)) {
                        collect(implementing.getSupertype(), implementing, m.getName(), m.getParameterTypes().size(), p -> true);
                    }
                }
                collectImplemented(i, implementing);
            }
        }

        @Override
        public J.MethodDeclaration visitMethodDeclaration(MethodDeclaration method, ExecutionContext ctx) {
            JavaType.Method m = method.getMethodType();
            if (m != null && !m.isConstructor()) {
                boolean canHide = m.hasFlags(Flag.Static) && !m.hasFlags(Flag.Private) &&
                        m.getReturnType() == JavaType.Primitive.Void && m.getThrownExceptions().isEmpty();
                Object enclosing = getCursor().getParentTreeCursor().getParentTreeCursor().getValue();
                collect(superclass(enclosing), m.getDeclaringType(), m.getName(), m.getParameterTypes().size(),
                        p -> !(canHide && p.hasFlags(Flag.Static)));
            }
            return super.visitMethodDeclaration(method, ctx);
        }

        @Override
        public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
            int arguments = (int) method.getArguments().stream().filter(a -> !(a instanceof J.Empty)).count();
            if (method.getSelect() != null) {
                collectCalled(method.getSelect().getType(), method.getSimpleName(), arguments, method.getMethodType());
            } else {
                for (Cursor c = getCursor(); !c.isRoot(); c = c.getParentTreeCursor()) {
                    collectCalled(superclass(c.getValue()), method.getSimpleName(), arguments, method.getMethodType());
                }
                JavaSourceFile cu = getCursor().firstEnclosing(JavaSourceFile.class);
                if (cu != null) {
                    for (J.Import anImport : cu.getImports()) {
                        if (anImport.isStatic()) {
                            collectCalled(anImport.getQualid().getTarget().getType(), method.getSimpleName(), arguments, method.getMethodType());
                        }
                    }
                }
            }
            return super.visitMethodInvocation(method, ctx);
        }

        @Override
        public J.MemberReference visitMemberReference(J.MemberReference memberRef, ExecutionContext ctx) {
            collectCalled(memberRef.getContaining().getType(), memberRef.getReference().getSimpleName(), -1, memberRef.getMethodType());
            return super.visitMemberReference(memberRef, ctx);
        }

        private void collectCalled(@Nullable JavaType receiver, String name, int arguments, JavaType.@Nullable Method called) {
            J.ClassDeclaration caller = getCursor().firstEnclosing(J.ClassDeclaration.class);
            if (caller == null || caller.getType() == null) {
                return;
            }
            if (receiver instanceof JavaType.GenericTypeVariable) {
                for (JavaType bound : ((JavaType.GenericTypeVariable) receiver).getBounds()) {
                    collectCalled(bound, name, arguments, called);
                }
                return;
            }
            // a method that overrides or hides the private one is called after the change too
            collect(receiver, caller.getType(), name, arguments, p -> called == null ||
                    !called.getParameterTypes().equals(p.getParameterTypes()) ||
                    !called.getDeclaringType().isAssignableTo(p.getDeclaringType().getFullyQualifiedName()));
        }

        private void collect(@Nullable JavaType type, JavaType.FullyQualified user, String name, int parameters,
                             Predicate<JavaType.Method> affected) {
            for (JavaType.FullyQualified t = TypeUtils.asFullyQualified(type); t != null; t = t.getSupertype()) {
                if (t.getPackageName().equals(user.getPackageName())) {
                    for (JavaType.Method m : t.getMethods()) {
                        if (m.hasFlags(Flag.Private) && m.getName().equals(name) &&
                                (parameters < 0 || m.getParameterTypes().size() == parameters) && affected.test(m)) {
                            usedOutside.add(signature(m));
                        }
                    }
                }
            }
        }

        private static @Nullable JavaType superclass(Object tree) {
            if (tree instanceof J.ClassDeclaration) {
                JavaType.FullyQualified type = ((J.ClassDeclaration) tree).getType();
                return type == null ? null : type.getSupertype();
            }
            // an anonymous class
            return tree instanceof J.NewClass && ((J.NewClass) tree).getBody() != null && ((J.NewClass) tree).getClazz() != null ?
                    ((J.NewClass) tree).getClazz().getType() : null;
        }
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(Set<String> usedOutside) {
        @SuppressWarnings("unchecked")
        TreeVisitor<?, ExecutionContext>[] usesLifecycleAnnotation = ANNOTATION_TYPES.stream().map(r -> new UsesType<>(r, false)).toArray(UsesType[]::new);
        return Preconditions.check(Preconditions.or(usesLifecycleAnnotation), new LifecycleNonPrivateVisitor(usedOutside));
    }

    @RequiredArgsConstructor
    private static class LifecycleNonPrivateVisitor extends JavaIsoVisitor<ExecutionContext> {
        private final Set<String> usedOutside;

        @Override
        public J.MethodDeclaration visitMethodDeclaration(MethodDeclaration method, ExecutionContext ctx) {
            J.MethodDeclaration md = super.visitMethodDeclaration(method, ctx);

            if (J.Modifier.hasModifier(md.getModifiers(), Type.Private) &&
                    md.getLeadingAnnotations().stream().anyMatch(ann -> LIFECYCLE_ANNOTATION_MATCHERS.stream()
                    .anyMatch(matcher -> matcher.matches(ann))) &&
                    (md.getMethodType() == null ||
                            !usedOutside.contains(signature(md.getMethodType())))) {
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
