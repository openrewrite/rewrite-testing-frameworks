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
package org.openrewrite.java.testing.mockito;

import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.trait.Scope;
import org.openrewrite.java.tree.Flag;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaSourceFile;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

public class RemoveTimesZeroAndOne extends Recipe {
    @Getter
    final String displayName = "Remove `Mockito.times(0)` and `Mockito.times(1)`";

    @Getter
    final String description = "Remove `Mockito.times(0)` and `Mockito.times(1)` from `Mockito.verify()` calls.";

    private static final MethodMatcher VERIFY_MATCHER = new MethodMatcher("org.mockito.Mockito verify(..)", false);
    private static final MethodMatcher TIMES_MATCHER = new MethodMatcher("org.mockito.Mockito times(int)", false);

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(
                Preconditions.and(
                        new UsesMethod<>(VERIFY_MATCHER),
                        new UsesMethod<>(TIMES_MATCHER)
                ),
                new JavaIsoVisitor<ExecutionContext>() {
                    @Override
                    public J.@Nullable MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                        J.MethodInvocation mi = super.visitMethodInvocation(method, ctx);
                        if (TIMES_MATCHER.matches(mi) && J.Literal.isLiteralValue(mi.getArguments().get(0), 0)) {
                            maybeRemoveImport("org.mockito.Mockito.times");
                            if (isNeverHidden()) {
                                maybeAddImport("org.mockito.Mockito");
                                return JavaTemplate.builder("Mockito.never()")
                                        .imports("org.mockito.Mockito")
                                        .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "mockito-core"))
                                        .build()
                                        .apply(getCursor(), mi.getCoordinates().replace());
                            }
                            maybeAddImport("org.mockito.Mockito", "never");
                            return JavaTemplate.builder("never()")
                                    .staticImports("org.mockito.Mockito.never")
                                    .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "mockito-core"))
                                    .build()
                                    .apply(getCursor(), mi.getCoordinates().replace());
                        }
                        if (VERIFY_MATCHER.matches(mi) && mi.getArguments().size() == 2 &&
                                mi.getArguments().get(1) instanceof J.MethodInvocation) {
                            J.MethodInvocation times = (J.MethodInvocation) mi.getArguments().get(1);
                            if (TIMES_MATCHER.matches(times) && J.Literal.isLiteralValue(times.getArguments().get(0), 1) &&
                                    !isOtherVerifyCalled(mi)) {
                                maybeRemoveImport("org.mockito.Mockito.times");
                                // Only update method type if parameter types are available
                                JavaType.Method methodType = mi.getMethodType();
                                if (!methodType.getParameterTypes().isEmpty()) {
                                    methodType = methodType
                                            .withParameterNames(methodType.getParameterNames().subList(0, 1))
                                            .withParameterTypes(methodType.getParameterTypes().subList(0, 1));
                                    return mi
                                            .withArguments(mi.getArguments().subList(0, 1))
                                            .withMethodType(methodType)
                                            .withName(mi.getName().withType(methodType));
                                }
                                // If parameter types are not available, just remove the second argument
                                // and let the type attribution be redone later
                                return mi.withArguments(mi.getArguments().subList(0, 1));
                            }
                        }
                        return mi;
                    }

                    /**
                     * Whether `verify(mock)` in place of this call would also find a `verify` that isn't Mockito's.
                     */
                    private boolean isOtherVerifyCalled(J.MethodInvocation verify) {
                        JavaType mock = verify.getArguments().get(0).getType();
                        if (verify.getSelect() != null) {
                            return hasOtherVerify(verify.getSelect().getType(), mock, false);
                        }
                        JavaType mockitoSubclass = getCursor().getPathAsStream(J.ClassDeclaration.class::isInstance)
                                .map(c -> (JavaType) ((J.ClassDeclaration) c).getType())
                                .filter(type -> TypeUtils.isAssignableTo("org.mockito.Mockito", type))
                                .findFirst()
                                .orElse(null);
                        if (mockitoSubclass != null) {
                            return hasOtherVerify(mockitoSubclass, mock, false);
                        }
                        return getCursor().firstEnclosingOrThrow(JavaSourceFile.class).getImports().stream()
                                .filter(i -> i.isStatic() && ("verify".equals(i.getQualid().getSimpleName()) || "*".equals(i.getQualid().getSimpleName())))
                                .anyMatch(i -> hasOtherVerify(i.getQualid().getTarget().getType(), mock, true));
                    }

                    private boolean hasOtherVerify(@Nullable JavaType type, @Nullable JavaType mock, boolean onlyStatic) {
                        JavaType.FullyQualified owner = TypeUtils.asFullyQualified(type);
                        if (owner == null || TypeUtils.isOfClassType(owner, "org.mockito.Mockito")) {
                            return false;
                        }
                        return owner.getMethods().stream().anyMatch(m -> "verify".equals(m.getName()) &&
                                                                         m.getParameterTypes().size() == 1 &&
                                                                         !m.hasFlags(Flag.Varargs) &&
                                                                         (!onlyStatic || m.hasFlags(Flag.Static)) &&
                                                                         accepts(m.getParameterTypes().get(0), mock)) ||
                               hasOtherVerify(owner.getSupertype(), mock, onlyStatic) ||
                               owner.getInterfaces().stream().anyMatch(i -> hasOtherVerify(i, mock, onlyStatic));
                    }

                    private boolean accepts(JavaType parameter, @Nullable JavaType argument) {
                        return parameter instanceof JavaType.GenericTypeVariable ?
                                ((JavaType.GenericTypeVariable) parameter).getBounds().stream().allMatch(bound -> accepts(bound, argument)) :
                                TypeUtils.isAssignableTo(parameter, argument);
                    }

                    /**
                     * Whether an enclosing class declares or inherits a method `never`, which hides a statically imported one.
                     */
                    private boolean isNeverHidden() {
                        return Scope.at(getCursor()).lookup("never", Scope.Namespace.METHOD)
                                .filter(method -> method.getKind() != Scope.Kind.IMPORTED)
                                .isPresent();
                    }
                }
        );
    }
}
