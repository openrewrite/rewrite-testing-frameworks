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
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.AnnotationMatcher;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.*;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

public class RemoveDoNothingForDefaultMocks extends Recipe {

    @Getter
    final String displayName = "Remove `doNothing()` for void methods on `@Mock` fields";

    @Getter
    final String description = "Remove unnecessary `doNothing()` stubbings for void methods on `@Mock` fields. " +
            "Mockito mocks already do nothing for void methods by default, making these stubbings redundant " +
            "and triggering strict stubbing violations in Mockito 3+.";

    private static final MethodMatcher DO_NOTHING_MATCHER = new MethodMatcher("org.mockito.Mockito doNothing()");
    private static final MethodMatcher STUBBER_WHEN_MATCHER = new MethodMatcher("org.mockito.stubbing.Stubber when(..)");
    private static final MethodMatcher BDD_STUBBER_GIVEN_MATCHER = new MethodMatcher("org.mockito.BDDMockito$BDDStubber given(..)");
    private static final MethodMatcher CAPTURE_MATCHER = new MethodMatcher("org.mockito.ArgumentCaptor capture()");
    private static final MethodMatcher SPY_MATCHER = new MethodMatcher("org.mockito.Mockito spy(..)");
    private static final MethodMatcher VERIFY_NO_MORE_INTERACTIONS_MATCHER = new MethodMatcher("org.mockito.Mockito verifyNoMoreInteractions(..)");
    private static final MethodMatcher SHOULD_HAVE_NO_MORE_INTERACTIONS_MATCHER = new MethodMatcher("org.mockito.BDDMockito$Then shouldHaveNoMoreInteractions()");
    private static final AnnotationMatcher MOCK_ANNOTATION_MATCHER = new AnnotationMatcher("@org.mockito.Mock");
    private static final String CALLS_REAL_METHODS = "CALLS_REAL_METHODS";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(
                new UsesMethod<>(DO_NOTHING_MATCHER),
                new JavaIsoVisitor<ExecutionContext>() {
                    @Override
                    public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
                        Set<JavaType.Variable> mockFields = new HashSet<>();
                        for (Statement stmt : classDecl.getBody().getStatements()) {
                            if (stmt instanceof J.VariableDeclarations) {
                                J.VariableDeclarations vd = (J.VariableDeclarations) stmt;
                                if (vd.getLeadingAnnotations().stream().anyMatch(this::isDefaultAnswerMock)) {
                                    for (J.VariableDeclarations.NamedVariable var : vd.getVariables()) {
                                        if (var.getVariableType() != null) {
                                            mockFields.add(var.getVariableType());
                                        }
                                    }
                                }
                            }
                        }
                        if (!mockFields.isEmpty()) {
                            mockFields.removeAll(variablesAssignedFromSpy(classDecl));
                            mockFields.removeAll(variablesVerifiedForNoMoreInteractions(classDecl));
                        }
                        getCursor().putMessage("mockFields", mockFields);
                        getCursor().putMessage("otherStubbings", otherStubbings(classDecl));
                        return super.visitClassDeclaration(classDecl, ctx);
                    }

                    /**
                     * A `@Mock(answer = Answers.CALLS_REAL_METHODS)` field is a partial mock that runs real code for
                     * void methods, so `doNothing()` on it changes behavior just like it does for a spy.
                     */
                    private boolean isDefaultAnswerMock(J.Annotation annotation) {
                        if (!MOCK_ANNOTATION_MATCHER.matches(annotation)) {
                            return false;
                        }
                        List<Expression> arguments = annotation.getArguments();
                        if (arguments != null) {
                            for (Expression argument : arguments) {
                                if (argument instanceof J.Assignment &&
                                        CALLS_REAL_METHODS.equals(simpleName(((J.Assignment) argument).getAssignment()))) {
                                    return false;
                                }
                            }
                        }
                        return true;
                    }

                    private @Nullable String simpleName(Expression expression) {
                        if (expression instanceof J.FieldAccess) {
                            return ((J.FieldAccess) expression).getSimpleName();
                        }
                        if (expression instanceof J.Identifier) {
                            return ((J.Identifier) expression).getSimpleName();
                        }
                        return null;
                    }

                    /**
                     * Stubbings of a void method that are not a plain `doNothing()`, such as `doThrow()`, keyed by
                     * mock and method name. A `doNothing()` on the same method can override them, and removing it
                     * would let the earlier stubbing take effect again.
                     */
                    private Set<String> otherStubbings(J.ClassDeclaration classDecl) {
                        return new JavaIsoVisitor<Set<String>>() {
                            @Override
                            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, Set<String> acc) {
                                if (method.getSelect() instanceof J.MethodInvocation) {
                                    J.MethodInvocation whenCall = (J.MethodInvocation) method.getSelect();
                                    if ((STUBBER_WHEN_MATCHER.matches(whenCall) || BDD_STUBBER_GIVEN_MATCHER.matches(whenCall)) &&
                                            !DO_NOTHING_MATCHER.matches(whenCall.getSelect()) &&
                                            !whenCall.getArguments().isEmpty()) {
                                        JavaType.Variable mock = variableType(whenCall.getArguments().get(0));
                                        if (mock != null) {
                                            acc.add(stubKey(mock, method.getSimpleName()));
                                        }
                                    }
                                }
                                return super.visitMethodInvocation(method, acc);
                            }
                        }.reduce(classDecl.getBody(), new HashSet<>());
                    }

                    private String stubKey(JavaType.Variable mock, String methodName) {
                        return mock.getOwner() + "#" + mock.getName() + "." + methodName;
                    }

                    /**
                     * Fields declared `@Mock` can still be replaced by a spy before the stubbing runs.
                     */
                    private Set<JavaType.Variable> variablesAssignedFromSpy(J.ClassDeclaration classDecl) {
                        return new JavaIsoVisitor<Set<JavaType.Variable>>() {
                            @Override
                            public J.Assignment visitAssignment(J.Assignment assignment, Set<JavaType.Variable> acc) {
                                if (SPY_MATCHER.matches(assignment.getAssignment())) {
                                    JavaType.Variable target = variableType(assignment.getVariable());
                                    if (target != null) {
                                        acc.add(target);
                                    }
                                }
                                return super.visitAssignment(assignment, acc);
                            }

                            @Override
                            public J.VariableDeclarations.NamedVariable visitVariable(J.VariableDeclarations.NamedVariable variable, Set<JavaType.Variable> acc) {
                                if (SPY_MATCHER.matches(variable.getInitializer()) && variable.getVariableType() != null) {
                                    acc.add(variable.getVariableType());
                                }
                                return super.visitVariable(variable, acc);
                            }
                        }.reduce(classDecl.getBody(), new HashSet<>());
                    }

                    /**
                     * Resolve `mock` or `this.mock` to the variable it declares or references, such that a field and a
                     * local shadowing it are told apart by {@link JavaType.Variable} owner rather than by name.
                     */
                    /**
                     * With strict stubs, a call that matches a stubbing counts as verified. Without the stubbing,
                     * `verifyNoMoreInteractions(mock)` would fail on that call.
                     */
                    private Set<JavaType.Variable> variablesVerifiedForNoMoreInteractions(J.ClassDeclaration classDecl) {
                        return new JavaIsoVisitor<Set<JavaType.Variable>>() {
                            @Override
                            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, Set<JavaType.Variable> acc) {
                                if (VERIFY_NO_MORE_INTERACTIONS_MATCHER.matches(method) || SHOULD_HAVE_NO_MORE_INTERACTIONS_MATCHER.matches(method)) {
                                    new JavaIsoVisitor<Set<JavaType.Variable>>() {
                                        @Override
                                        public J.Identifier visitIdentifier(J.Identifier identifier, Set<JavaType.Variable> verified) {
                                            if (identifier.getFieldType() != null) {
                                                verified.add(identifier.getFieldType());
                                            }
                                            return identifier;
                                        }
                                    }.visit(method, acc);
                                }
                                return super.visitMethodInvocation(method, acc);
                            }
                        }.reduce(classDecl.getBody(), new HashSet<>());
                    }

                    private JavaType.@Nullable Variable variableType(Expression expression) {
                        if (expression instanceof J.FieldAccess) {
                            return ((J.FieldAccess) expression).getName().getFieldType();
                        }
                        if (expression instanceof J.Identifier) {
                            return ((J.Identifier) expression).getFieldType();
                        }
                        return null;
                    }

                    @Override
                    public J.@Nullable MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                        J.MethodInvocation mi = super.visitMethodInvocation(method, ctx);
                        if (isDoNothingOnMockField(mi)) {
                            // Retain because if removed would leave a dangling -> producing uncompilable code
                            Object value = getCursor().getParentTreeCursor().getValue();
                            if (value instanceof J.If || value instanceof J.If.Else || value instanceof Loop || value instanceof J.Label) {
                                // An `if`, `else`, loop or label without braces needs its statement
                                return mi;
                            }
                            if (value instanceof J.Lambda || value instanceof J.Case && ((J.Case) value).getStatements().isEmpty()) {
                                return mi;
                            }
                            typesReferencedBy(mi).forEach(this::maybeRemoveImport);
                            return null;
                        }
                        return mi;
                    }

                    private boolean isDoNothingOnMockField(J.MethodInvocation mi) {
                        // Pattern: doNothing().when(mock).someVoidMethod(args)
                        if (!(mi.getSelect() instanceof J.MethodInvocation)) {
                            return false;
                        }
                        J.MethodInvocation whenCall = (J.MethodInvocation) mi.getSelect();
                        if (!STUBBER_WHEN_MATCHER.matches(whenCall)) {
                            return false;
                        }
                        // Mockito.doNothing() only, not Stubber.doNothing() chained after doThrow() etc.
                        if (!DO_NOTHING_MATCHER.matches(whenCall.getSelect())) {
                            return false;
                        }
                        // Check that the when() argument references a @Mock field
                        if (whenCall.getArguments().isEmpty()) {
                            return false;
                        }
                        JavaType.Variable mock = variableType(whenCall.getArguments().get(0));
                        Set<JavaType.Variable> mockFields = getCursor().getNearestMessage("mockFields");
                        if (mock == null || mockFields == null || !mockFields.contains(mock)) {
                            return false;
                        }
                        // An earlier doThrow() or similar on the same method would take effect again once removed
                        Set<String> otherStubbings = getCursor().getNearestMessage("otherStubbings");
                        if (otherStubbings != null && otherStubbings.contains(stubKey(mock, mi.getSimpleName()))) {
                            return false;
                        }
                        // Preserve stubbings whose arguments include ArgumentCaptor.capture(),
                        // which registers a matcher used to capture later real invocations.
                        return !containsCapture(mi.getArguments());
                    }

                    private boolean containsCapture(List<Expression> arguments) {
                        AtomicBoolean found = new AtomicBoolean();
                        JavaIsoVisitor<AtomicBoolean> visitor = new JavaIsoVisitor<AtomicBoolean>() {
                            @Override
                            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, AtomicBoolean acc) {
                                if (CAPTURE_MATCHER.matches(method)) {
                                    acc.set(true);
                                    return method;
                                }
                                return super.visitMethodInvocation(method, acc);
                            }
                        };
                        for (Expression arg : arguments) {
                            visitor.visit(arg, found);
                            if (found.get()) {
                                return true;
                            }
                        }
                        return false;
                    }
                }
        );
    }

    private static Set<String> typesReferencedBy(J tree) {
        return new JavaIsoVisitor<Set<String>>() {
            @Override
            public @Nullable JavaType visitType(@Nullable JavaType javaType, Set<String> types) {
                JavaType owner = javaType instanceof JavaType.Method ? ((JavaType.Method) javaType).getDeclaringType() : javaType instanceof JavaType.Variable ? ((JavaType.Variable) javaType).getOwner() : javaType;
                JavaType.FullyQualified type = TypeUtils.asFullyQualified(owner);
                if (type != null) {
                    types.add(type.getFullyQualifiedName());
                }
                return javaType;
            }
        }.reduce(tree, new HashSet<>());
    }
}
