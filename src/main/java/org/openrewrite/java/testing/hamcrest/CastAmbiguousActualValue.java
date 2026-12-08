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
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.ShortenFullyQualifiedTypeReferences;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.openrewrite.java.testing.hamcrest.HamcrestRemainingMatchersToAssertJ.typeName;

/**
 * Hamcrest's {@code assertThat(actual, matcher)} has one overload, where AssertJ's {@code assertThat(actual)} has one for
 * each kind of value. An actual value whose type comes from the overload it is passed to, which is {@code null} and the
 * result of a generic method such as {@code <T> T get(int)} called without a type argument, matches several of
 * AssertJ's, so the assertion it is migrated to doesn't compile, and so does a {@code Comparable} that is a
 * {@code Map} or an {@code Iterable} too. Cast it to the type it has in the Hamcrest assertion
 * first, or to {@code Object} when that type has no name, such as {@code Comparable<?>}.
 */
public class CastAmbiguousActualValue extends Recipe {

    private static final MethodMatcher ASSERT_THAT = new MethodMatcher("org.hamcrest.MatcherAssert assertThat(..)");

    @Getter
    final String displayName = "Cast an actual value of a Hamcrest assertion whose type its overload determines";

    @Getter
    final String description = "Cast `null`, and the result of a generic method called without a type argument, that " +
            "Hamcrest's `assertThat(actual, matcher)` asserts on to the type it has there, and a `Comparable` that is a " +
            "`Map` or an `Iterable` too to that, so that the AssertJ assertion it is migrated to resolves to one " +
            "overload of `assertThat`.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesMethod<>(ASSERT_THAT), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation mi = super.visitMethodInvocation(method, ctx);
                List<Expression> args = mi.getArguments();
                if (!ASSERT_THAT.matches(mi) || args.size() < 2) {
                    return mi;
                }
                int index = args.size() - 2;
                Expression actual = args.get(index);
                Expression matcher = args.get(args.size() - 1);
                if (!HamcrestRemainingMatchersToAssertJ.isHamcrestMatcher(matcher) ||
                    HamcrestRemainingMatchersToAssertJ.MockitoArgument.wrapsOwnMatcher(matcher)) {
                    // a matcher the project declares itself stays with Hamcrest's assertThat, whose actual value the
                    // cast would take the type the matcher needs from, unless it becomes a requirement, whose
                    // assertion HamcrestOwnMatchersToAssertJ casts the actual value of itself
                    return mi;
                }
                String type = castType(actual);
                if (type == null) {
                    type = collectionTypeOfComparable(actual.getType());
                    if (type == null) {
                        return mi;
                    }
                }
                // a type of the project, such as the element type of a collection, is known only in context
                Expression cast = JavaTemplate.builder("(" + type + ") #{any()}")
                        .contextSensitive()
                        .build()
                        .apply(new Cursor(getCursor(), actual), actual.getCoordinates().replace(), actual);
                doAfterVisit(ShortenFullyQualifiedTypeReferences.modifyOnly(cast));
                return mi.withArguments(ListUtils.map(args, (i, arg) -> i == index ? cast : arg));
            }

            /**
             * A {@code Comparable} that is a {@code Map} or an {@code Iterable} too, such as json-lib's
             * {@code JSONObject}, matches AssertJ's {@code assertThat(Comparable)} and {@code assertThat(Map)}, so it is
             * cast to the {@code Map} or {@code Iterable} it is, whose assertions the matchers of a collection become.
             */
            private @Nullable String collectionTypeOfComparable(@Nullable JavaType type) {
                JavaType.FullyQualified fq = TypeUtils.asFullyQualified(type);
                if (fq == null || !TypeUtils.isAssignableTo("java.lang.Comparable", type) ||
                    TypeUtils.isAssignableTo("java.nio.file.Path", type)) {
                    return null;
                }
                for (String collection : new String[]{"java.util.Map", "java.lang.Iterable"}) {
                    if (TypeUtils.isAssignableTo(collection, type)) {
                        String name = nearestSupertype(fq, collection);
                        return name == null ? collection : name;
                    }
                }
                return null;
            }

            /**
             * The nearest supertype that is the collection without being {@code Comparable}, as its type arguments
             * name it, such as {@code HashMap<String, Object>}, where the collection's own declaration only has its
             * type variables.
             */
            private @Nullable String nearestSupertype(JavaType.FullyQualified type, String collection) {
                Deque<JavaType.FullyQualified> queue = new ArrayDeque<>();
                Set<String> visited = new HashSet<>();
                queue.add(type);
                while (!queue.isEmpty()) {
                    JavaType.FullyQualified next = queue.poll();
                    if (!visited.add(next.getFullyQualifiedName())) {
                        continue;
                    }
                    if (next != type && TypeUtils.isAssignableTo(collection, next) &&
                        !TypeUtils.isAssignableTo("java.lang.Comparable", next)) {
                        String name = typeName(next);
                        if (name != null) {
                            return name;
                        }
                    }
                    if (next.getSupertype() != null) {
                        queue.add(next.getSupertype());
                    }
                    queue.addAll(next.getInterfaces());
                }
                return null;
            }
        });
    }

    /**
     * The type to cast an actual value to that takes its type from the overload it is passed to: {@code Object} of
     * {@code null}, and the type that the result of a generic method called without a type argument has where it is
     * written, or {@code Object} where that has wildcards, or else {@code null} where the actual value is neither.
     */
    static @Nullable String castType(Expression actual) {
        if (actual instanceof J.Literal && ((J.Literal) actual).getType() == JavaType.Primitive.Null) {
            return "Object";
        }
        if (actual instanceof J.MethodInvocation && returnsItsOwnTypeVariable((J.MethodInvocation) actual)) {
            String name = typeName(actual.getType());
            // a wildcard type such as `Comparable<?>` would choose an overload of its own, where a collection
            // with wildcards, such as `List<? extends Event>`, still has the assertions of a collection
            return name == null || name.contains("?") && !isCollection(actual.getType()) ? "Object" : name;
        }
        return null;
    }

    private static boolean isCollection(@Nullable JavaType type) {
        return !TypeUtils.isAssignableTo("java.lang.Comparable", type) &&
               (TypeUtils.isAssignableTo("java.lang.Iterable", type) || TypeUtils.isAssignableTo("java.util.Map", type));
    }

    /**
     * Whether the method returns a type variable it declares itself, and is called without a type argument, so
     * that the overload it is passed to determines its type.
     */
    static boolean returnsItsOwnTypeVariable(J.MethodInvocation invocation) {
        JavaType.Method type = invocation.getMethodType();
        if (invocation.getTypeParameters() != null || type == null) {
            return false;
        }
        // the type of the invocation is resolved, so it is the method as its type declares it that has the
        // type variables
        for (JavaType.Method declared : type.getDeclaringType().getMethods()) {
            if (declared.getName().equals(type.getName()) &&
                declared.getParameterTypes().size() == type.getParameterTypes().size() &&
                declared.getReturnType() instanceof JavaType.GenericTypeVariable &&
                declared.getDeclaredFormalTypeNames().contains(
                        ((JavaType.GenericTypeVariable) declared.getReturnType()).getName())) {
                // a type variable that a parameter has too, such as R of Stream's
                // `<R, A> R collect(Collector<? super T, A, R>)`, takes its type from the argument, unless that is a
                // lambda or a method reference, whose type comes from the overload too, as of Either's
                // `<V> V match(Fn1<? super L, ? extends V>, Fn1<? super R, ? extends V>)`
                String name = ((JavaType.GenericTypeVariable) declared.getReturnType()).getName();
                boolean fromArguments = false;
                List<JavaType> parameters = declared.getParameterTypes();
                List<Expression> arguments = invocation.getArguments();
                for (int i = 0; i < parameters.size() && i < arguments.size(); i++) {
                    Expression argument = arguments.get(i);
                    fromArguments |= mentions(parameters.get(i), name, new HashSet<>()) &&
                                     !(argument instanceof J.Lambda || argument instanceof J.MemberReference ||
                                       argument instanceof J.Empty ||
                                       argument instanceof J.Literal && ((J.Literal) argument).getType() == JavaType.Primitive.Null);
                }
                if (!fromArguments) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Whether the method returns a type variable it declares itself without a bound, whose result a cast can convert to
     * any type, unlike one bounded by another generic type, as {@code <A, FA extends Functor<A, ?>> FA apply(A)} is.
     */
    static boolean returnsAnUnboundedTypeVariable(J.MethodInvocation invocation) {
        JavaType.Method type = invocation.getMethodType();
        if (type == null || !returnsItsOwnTypeVariable(invocation)) {
            return false;
        }
        for (JavaType.Method declared : type.getDeclaringType().getMethods()) {
            if (declared.getName().equals(type.getName()) &&
                declared.getParameterTypes().size() == type.getParameterTypes().size() &&
                declared.getReturnType() instanceof JavaType.GenericTypeVariable) {
                for (JavaType bound : ((JavaType.GenericTypeVariable) declared.getReturnType()).getBounds()) {
                    if (!TypeUtils.isObject(bound)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    /**
     * Whether the type of the result of the generic method, called without a type argument, has a type variable of the
     * method that its arguments don't determine, so that the overload it is passed to does, as {@code State.get()} of
     * {@code <A> State<A, A> get()} and {@code State.modify(x -> x + 1)} do. Unlike {@link #returnsItsOwnTypeVariable},
     * this counts a type variable anywhere in the type of the result, which an assertion that takes the type of a
     * requirement needs to be told.
     */
    static boolean typeComesFromTarget(J.MethodInvocation invocation) {
        JavaType.Method type = invocation.getMethodType();
        if (invocation.getTypeParameters() != null || type == null) {
            return false;
        }
        for (JavaType.Method declared : type.getDeclaringType().getMethods()) {
            if (!declared.getName().equals(type.getName()) ||
                declared.getParameterTypes().size() != type.getParameterTypes().size()) {
                continue;
            }
            for (String name : declared.getDeclaredFormalTypeNames()) {
                if (!mentions(declared.getReturnType(), name, new HashSet<>())) {
                    continue;
                }
                boolean fromArguments = false;
                List<JavaType> parameters = declared.getParameterTypes();
                List<Expression> arguments = invocation.getArguments();
                for (int i = 0; i < parameters.size() && i < arguments.size(); i++) {
                    Expression argument = arguments.get(i);
                    while (argument instanceof J.Parentheses) {
                        argument = (Expression) ((J.Parentheses<?>) argument).getTree();
                    }
                    fromArguments |= mentions(parameters.get(i), name, new HashSet<>()) &&
                                     !(argument instanceof J.Lambda || argument instanceof J.MemberReference ||
                                       argument instanceof J.Empty ||
                                       argument instanceof J.Literal && ((J.Literal) argument).getType() == JavaType.Primitive.Null ||
                                       argument instanceof J.MethodInvocation && typeComesFromTarget((J.MethodInvocation) argument));
                }
                if (!fromArguments) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean mentions(@Nullable JavaType type, String variable, Set<JavaType> visited) {
        if (type == null || !visited.add(type)) {
            return false;
        }
        if (type instanceof JavaType.GenericTypeVariable) {
            JavaType.GenericTypeVariable generic = (JavaType.GenericTypeVariable) type;
            if (variable.equals(generic.getName())) {
                return true;
            }
            for (JavaType bound : generic.getBounds()) {
                if (mentions(bound, variable, visited)) {
                    return true;
                }
            }
        } else if (type instanceof JavaType.Parameterized) {
            for (JavaType argument : ((JavaType.Parameterized) type).getTypeParameters()) {
                if (mentions(argument, variable, visited)) {
                    return true;
                }
            }
        } else if (type instanceof JavaType.Array) {
            return mentions(((JavaType.Array) type).getElemType(), variable, visited);
        }
        return false;
    }
}
