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

import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

final class HamcrestMatcherUtils {
    private HamcrestMatcherUtils() {
    }

    static boolean isLegacyClassMatcher(Expression expression) {
        if (!(expression instanceof J.MethodInvocation)) {
            return false;
        }
        J.MethodInvocation invocation = (J.MethodInvocation) expression;
        JavaType.Method method = invocation.getMethodType();
        if (method == null || method.getParameterTypes().size() != 1 || invocation.getArguments().size() != 1) {
            return true;
        }
        JavaType argument = invocation.getArguments().get(0).getType();
        JavaType parameter = method.getParameterTypes().get(0);
        if (argument == null || argument instanceof JavaType.Unknown || parameter == null ||
                parameter instanceof JavaType.Unknown) {
            return true;
        }
        if (!TypeUtils.isOfClassType(argument, "java.lang.Class") &&
                !TypeUtils.isOfClassType(parameter, "java.lang.Class")) {
            return false;
        }
        if (TypeUtils.isOfClassType(parameter, "java.lang.Class") &&
                (!(parameter instanceof JavaType.Parameterized) || !(argument instanceof JavaType.Parameterized) ||
                        !TypeUtils.isOfType(parameter, argument))) {
            return true;
        }
        // is(Class<T>) returns Matcher<T>; value equality is(T) returns Matcher<T>
        // whose value type matches its parameter, including a Class-valued T.
        if (parameter instanceof JavaType.GenericTypeVariable ||
                !(method.getReturnType() instanceof JavaType.Parameterized) ||
                !TypeUtils.isOfClassType(method.getReturnType(), "org.hamcrest.Matcher")) {
            return true;
        }
        JavaType.Parameterized matcher = (JavaType.Parameterized) method.getReturnType();
        return matcher.getTypeParameters().size() != 1 || !TypeUtils.isOfType(parameter, matcher.getTypeParameters().get(0));
    }

    /**
     * Whether the keys and values that a map matcher, {@code hasEntry(..)}, {@code hasKey(..)} or {@code hasValue(..)},
     * takes are of the key and value types of the map asserted on. Hamcrest's map matchers take a key or value of any
     * type, such as a key of another type than the map's, which AssertJ's assertions of a map don't.
     */
    static boolean fitsMapTypes(Expression matcher, Expression actual) {
        if (!(matcher instanceof J.MethodInvocation) ||
                !(actual.getType() instanceof JavaType.Parameterized) ||
                !TypeUtils.isAssignableTo("java.util.Map", actual.getType())) {
            return true;
        }
        J.MethodInvocation m = (J.MethodInvocation) matcher;
        List<JavaType> mapTypes = ((JavaType.Parameterized) actual.getType()).getTypeParameters();
        if (mapTypes.size() != 2) {
            return true;
        }
        List<Expression> args = m.getArguments();
        switch (m.getSimpleName()) {
            case "hasEntry":
                return args.size() != 2 || fits(args.get(0), mapTypes.get(0)) && fits(args.get(1), mapTypes.get(1));
            case "hasKey":
                return args.size() != 1 || fits(args.get(0), mapTypes.get(0));
            case "hasValue":
                return args.size() != 1 || fits(args.get(0), mapTypes.get(1));
            default:
                return true;
        }
    }

    /**
     * The template of a map asserted on as a map of objects, for the keys and values of a map matcher that
     * {@link #fitsMapTypes(Expression, Expression)} finds aren't of the map's types. AssertJ's assertion of the map
     * then takes them, and looks them up in the map as Hamcrest does.
     */
    static final String MAP_OF_OBJECTS = "(java.util.Map<Object, Object>) (java.util.Map<?, ?>) #{any(java.util.Map)}";

    private static boolean fits(Expression argument, JavaType type) {
        JavaType argumentType = argument.getType();
        if (argumentType == null || argumentType instanceof JavaType.Unknown || argumentType instanceof JavaType.Primitive ||
                !(type instanceof JavaType.FullyQualified) || TypeUtils.isAssignableTo("org.hamcrest.Matcher", argumentType)) {
            return true;
        }
        return TypeUtils.isAssignableTo(type, argumentType);
    }

    /**
     * Whether every call in the matcher of a Hamcrest assertion has a type, and every argument it passes on. javac
     * picks some overload for an argument whose type it couldn't resolve, so a value would be taken for a matcher, or
     * the other way around. The value asserted on needs no type, as the matcher's overloads don't depend on it.
     */
    static boolean isTyped(J.MethodInvocation assertion) {
        List<Expression> args = assertion.getArguments();
        if (args.isEmpty() || !(args.get(args.size() - 1) instanceof J.MethodInvocation)) {
            return true;
        }
        AtomicBoolean typed = new AtomicBoolean(true);
        new JavaIsoVisitor<AtomicBoolean>() {
            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, AtomicBoolean t) {
                if (method.getMethodType() == null) {
                    t.set(false);
                }
                for (Expression arg : method.getArguments()) {
                    if (!(arg instanceof J.Empty) && !(arg instanceof J.Lambda) && !(arg instanceof J.MemberReference) &&
                            (arg.getType() == null || arg.getType() instanceof JavaType.Unknown)) {
                        t.set(false);
                    }
                }
                return t.get() ? super.visitMethodInvocation(method, t) : method;
            }
        }.visit(args.get(args.size() - 1), typed);
        return typed.get();
    }

    /**
     * How a template calls Hamcrest's {@code assertThat(..)} on a matcher that it keeps for the next pass: unqualified
     * where the compilation unit imports it, as it does where the assertion was written as a Hamcrest assertion, and
     * through {@code MatcherAssert} where another migration wrote it, such as the one of MockMvc's matchers, as there
     * {@code assertThat(..)} is AssertJ's.
     */
    static String hamcrestAssertThat(J.CompilationUnit cu) {
        return importsHamcrestAssertThat(cu) ? "assertThat(" : "MatcherAssert.assertThat(";
    }

    static boolean importsHamcrestAssertThat(J.CompilationUnit cu) {
        for (J.Import anImport : cu.getImports()) {
            if (anImport.isStatic() && "org.hamcrest.MatcherAssert".equals(anImport.getTypeName()) &&
                    ("assertThat".equals(anImport.getQualid().getSimpleName()) || "*".equals(anImport.getQualid().getSimpleName()))) {
                return true;
            }
        }
        return false;
    }
}
