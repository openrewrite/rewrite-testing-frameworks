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
import java.util.List;

import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;

public class SimplifyTestThrows extends Recipe {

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

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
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
                        if (TypeUtils.isOverride(m.getMethodType()) ||
                            !hasJUnit5MethodAnnotation(m) ||
                            throwsNothingOrExceptionOrThrowable(m.getThrows()) ||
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
                        return Scope.at(getCursor()).lookup("Exception", Scope.Namespace.TYPE)
                                .filter(type -> !TypeUtils.isOfClassType(type.getType(), FQN_JAVA_LANG_EXCEPTION))
                                .isPresent();
                    }

                    /**
                     * @return true if the method has no throws clause or only throws Exception
                     */
                    @Contract("null -> true")
                    private boolean throwsNothingOrExceptionOrThrowable(@Nullable List<NameTree> th) {
                        if (th == null || th.isEmpty()) {
                            return true;
                        }
                        return th.size() == 1 &&
                                (TypeUtils.isOfClassType(th.get(0).getType(), FQN_JAVA_LANG_EXCEPTION) ||
                                        TypeUtils.isOfClassType(th.get(0).getType(), "java.lang.Throwable"));
                    }
                });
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
