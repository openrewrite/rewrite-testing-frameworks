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
import org.jetbrains.annotations.Contract;
import org.jspecify.annotations.Nullable;
import org.openrewrite.*;
import org.openrewrite.java.AnnotationMatcher;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.trait.Scope;
import org.openrewrite.java.tree.*;
import org.openrewrite.marker.Markers;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static java.util.Collections.emptySet;
import static java.util.Collections.singletonList;

public class SimplifyTestThrows extends ScanningRecipe<SimplifyTestThrows.Accumulator> {

    private static final String FQN_JAVA_LANG_EXCEPTION = "java.lang.Exception";
    private static final List<AnnotationMatcher> JUNIT5_TEST_ANNOTATIONS = asList(
            new AnnotationMatcher("@org.junit.jupiter.api.Test"),
            new AnnotationMatcher("@org.junit.jupiter.api.TestTemplate"),
            new AnnotationMatcher("@org.junit.jupiter.api.RepeatedTest"),
            new AnnotationMatcher("@org.junit.jupiter.params.ParameterizedTest"),
            new AnnotationMatcher("@org.junit.jupiter.api.TestFactory"));

    @Getter
    final String displayName = "Simplify `throws` statements of tests";

    @Getter
    final String description = "Replace all thrown exception classes of test method signatures by `Exception`.";

    @Getter
    final Duration estimatedEffortPerOccurrence = Duration.ofMinutes(1);

    /**
     * The calls that limit what a method may throw, by the signature of the called method.
     */
    public static class Accumulator {
        /**
         * Called where an `Exception` is neither caught nor declared.
         */
        private final Set<String> limited = new HashSet<>();

        /**
         * Called by tests that only declare an `Exception` once this recipe has changed them.
         */
        private final Map<String, Set<String>> callingTests = new HashMap<>();

        /**
         * Classes with the simple name `Exception` that other files can see.
         */
        private final Set<String> otherExceptions = new HashSet<>();

        private boolean isLimited(String method, Set<String> seen) {
            return limited.contains(method) || seen.add(method) &&
                    callingTests.getOrDefault(method, emptySet()).stream().anyMatch(test -> isLimited(test, seen));
        }
    }

    @Override
    public Accumulator getInitialValue(ExecutionContext ctx) {
        return new Accumulator();
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getScanner(Accumulator acc) {
        return new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
                if (classDecl.getType() != null) {
                    if ("Exception".equals(classDecl.getSimpleName()) && !classDecl.hasModifier(J.Modifier.Type.Private)) {
                        acc.otherExceptions.add(classDecl.getType().getFullyQualifiedName());
                    }
                    limitImplementations(classDecl.getType().getSupertype(), classDecl.getType().getInterfaces());
                }
                return super.visitClassDeclaration(classDecl, ctx);
            }

            // a method that a subclass inherits may implement a method of the subclass's interfaces
            private void limitImplementations(JavaType.@Nullable FullyQualified superclass, List<JavaType.FullyQualified> interfaces) {
                for (JavaType.FullyQualified i : interfaces) {
                    for (JavaType.Method m : i.getMethods()) {
                        if (m.getThrownExceptions().stream().noneMatch(SimplifyTestThrows::isExceptionOrThrowable)) {
                            for (JavaType.FullyQualified c = superclass; c != null; c = c.getSupertype()) {
                                acc.limited.add(signature(c, m));
                            }
                        }
                    }
                    limitImplementations(superclass, i.getInterfaces());
                }
            }

            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                if (method.getMethodType() != null) {
                    scanCall(signature(method.getMethodType()));
                }
                return super.visitMethodInvocation(method, ctx);
            }

            @Override
            public J.MemberReference visitMemberReference(J.MemberReference memberRef, ExecutionContext ctx) {
                if (memberRef.getMethodType() != null && !mayThrowException(memberRef.getType())) {
                    acc.limited.add(signature(memberRef.getMethodType()));
                }
                return super.visitMemberReference(memberRef, ctx);
            }

            private void scanCall(String called) {
                Object inner = getCursor().getValue();
                for (Cursor c = getCursor().getParentTreeCursor(); !c.isRoot(); c = c.getParentTreeCursor()) {
                    Object outer = c.getValue();
                    if (outer instanceof J.Try && catchesException((J.Try) outer, inner)) {
                        return;
                    }
                    if (outer instanceof J.Lambda) {
                        if (!mayThrowException(((J.Lambda) outer).getType())) {
                            acc.limited.add(called);
                        }
                        return;
                    }
                    if (outer instanceof J.MethodDeclaration) {
                        J.MethodDeclaration caller = (J.MethodDeclaration) outer;
                        if (caller.getMethodType() != null && isTestWithOtherThrows(caller)) {
                            acc.callingTests.computeIfAbsent(called, k -> new HashSet<>()).add(signature(caller.getMethodType()));
                        } else if (caller.getThrows() == null || caller.getThrows().stream().noneMatch(t -> isExceptionOrThrowable(t.getType()))) {
                            acc.limited.add(called);
                        }
                        return;
                    }
                    if (outer instanceof J.ClassDeclaration) {
                        break;
                    }
                    inner = outer;
                }
                acc.limited.add(called);
            }

            private boolean catchesException(J.Try tryable, Object inner) {
                return !(inner instanceof J.Try.Catch) && inner != tryable.getFinally() &&
                        tryable.getCatches().stream().anyMatch(c -> {
                            J.VariableDeclarations parameter = c.getParameter().getTree();
                            return parameter.getTypeExpression() != null && isExceptionOrThrowable(parameter.getTypeExpression().getType()) &&
                                    !rethrows(c, parameter.getVariables().get(0).getSimpleName());
                        });
            }

            // `throw e` throws only the exceptions that the body of the `try` can throw
            private boolean rethrows(J.Try.Catch catchClause, String parameter) {
                return new JavaIsoVisitor<AtomicBoolean>() {
                    @Override
                    public J.Throw visitThrow(J.Throw thrown, AtomicBoolean found) {
                        if (thrown.getException().unwrap() instanceof J.Identifier &&
                                ((J.Identifier) thrown.getException().unwrap()).getSimpleName().equals(parameter)) {
                            found.set(true);
                        }
                        return super.visitThrow(thrown, found);
                    }
                }.reduce(catchClause.getBody(), new AtomicBoolean()).get();
            }

            private boolean mayThrowException(@Nullable JavaType functionalInterface) {
                JavaType.FullyQualified type = TypeUtils.asFullyQualified(functionalInterface);
                return type != null && (type.getMethods().stream()
                        .filter(m -> m.hasFlags(Flag.Abstract))
                        .anyMatch(m -> m.getThrownExceptions().stream().anyMatch(SimplifyTestThrows::isExceptionOrThrowable)) ||
                        type.getInterfaces().stream().anyMatch(this::mayThrowException));
            }
        };
    }

    private static String signature(JavaType.Method method) {
        return signature(method.getDeclaringType(), method);
    }

    private static String signature(JavaType.FullyQualified declaringType, JavaType.Method method) {
        return declaringType.getFullyQualifiedName() + '#' + method.getName() + '/' + method.getParameterTypes().size();
    }

    private static boolean isExceptionOrThrowable(@Nullable JavaType type) {
        return TypeUtils.isOfClassType(type, FQN_JAVA_LANG_EXCEPTION) ||
                TypeUtils.isOfClassType(type, "java.lang.Throwable");
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(Accumulator acc) {
        return Preconditions.check(
                Preconditions.or(
                        new UsesType<>("org.junit.jupiter.api.Test", false),
                        new UsesType<>("org.junit.jupiter.api.TestTemplate", false),
                        new UsesType<>("org.junit.jupiter.api.RepeatedTest", false),
                        new UsesType<>("org.junit.jupiter.params.ParameterizedTest", false),
                        new UsesType<>("org.junit.jupiter.api.TestFactory", false)
                ),
                new JavaIsoVisitor<ExecutionContext>() {
                    @Override
                    public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                        J.MethodDeclaration m = super.visitMethodDeclaration(method, ctx);

                        // reject invalid methods
                        if (!isTestWithOtherThrows(m) ||
                            m.getMethodType() != null && acc.isLimited(signature(m.getMethodType()), new HashSet<>()) ||
                            exceptionIsAnotherType()) {
                            return m;
                        }

                        // remove imports of the old exceptions
                        for (NameTree t : m.getThrows()) {
                            JavaType.FullyQualified type = TypeUtils.asFullyQualified(t.getType());
                            if (type != null) {
                                maybeRemoveImport(type);
                            }
                        }

                        // overwrite the throws declarations
                        J.Identifier exceptionIdentifier = new J.Identifier(Tree.randomId(),
                                Space.SINGLE_SPACE,
                                Markers.EMPTY,
                                emptyList(),
                                "Exception",
                                JavaType.ShallowClass.build(FQN_JAVA_LANG_EXCEPTION),
                                null);
                        return m.withThrows(singletonList(exceptionIdentifier));
                    }

                    private boolean exceptionIsAnotherType() {
                        if (Scope.at(getCursor()).lookup("Exception", Scope.Namespace.TYPE)
                                .filter(type -> !TypeUtils.isOfClassType(type.getType(), FQN_JAVA_LANG_EXCEPTION))
                                .isPresent()) {
                            return true;
                        }
                        JavaSourceFile cu = getCursor().firstEnclosingOrThrow(JavaSourceFile.class);
                        String packageName = cu.getPackageDeclaration() == null ? "" : cu.getPackageDeclaration().getPackageName() + '.';
                        return acc.otherExceptions.contains(packageName + "Exception") ||
                                cu.getImports().stream().anyMatch(i -> "*".equals(i.getClassName()) &&
                                        acc.otherExceptions.contains(i.getPackageName() + ".Exception")) ||
                                getCursor().getPathAsStream(J.ClassDeclaration.class::isInstance)
                                        .anyMatch(c -> inheritsOtherException(((J.ClassDeclaration) c).getType()));
                    }

                    private boolean inheritsOtherException(JavaType.@Nullable FullyQualified type) {
                        return type != null && (acc.otherExceptions.contains(type.getFullyQualifiedName() + "$Exception") ||
                                inheritsOtherException(type.getSupertype()) ||
                                type.getInterfaces().stream().anyMatch(this::inheritsOtherException));
                    }
                });
    }

    private static boolean isTestWithOtherThrows(J.MethodDeclaration method) {
        return !TypeUtils.isOverride(method.getMethodType()) &&
                hasJUnit5MethodAnnotation(method) &&
                !throwsNothingOrExceptionOrThrowable(method.getThrows());
    }

    /**
     * @return true if the method has no throws clause or only throws Exception
     */
    @Contract("null -> true")
    private static boolean throwsNothingOrExceptionOrThrowable(@Nullable List<NameTree> th) {
        if (th == null || th.isEmpty()) {
            return true;
        }
        return th.size() == 1 && isExceptionOrThrowable(th.get(0).getType());
    }

    private static boolean hasJUnit5MethodAnnotation(J.MethodDeclaration method) {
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
