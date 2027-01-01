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
package org.openrewrite.java.testing.assertj;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.openrewrite.*;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static java.util.Collections.singleton;
import static java.util.Objects.requireNonNull;

@AllArgsConstructor
@NoArgsConstructor
public class SimplifyChainedAssertJAssertion extends Recipe {
    private static final List<String> SUPERTYPES_OF_BOXES = Arrays.asList(
            "java.lang.Object", "java.lang.Number", "java.lang.Comparable", "java.lang.CharSequence", "java.io.Serializable");

    @Option(displayName = "AssertJ chained assertion",
            description = "The chained AssertJ assertion to move to dedicated assertion.",
            example = "equals")
    String chainedAssertion;

    @Option(displayName = "AssertJ replaced assertion",
            description = "The AssertJ assert that should be replaced.",
            example = "isTrue")
    String assertToReplace;

    @Option(displayName = "AssertJ replacement assertion",
            description = "The AssertJ method to migrate to.",
            example = "isEqualTo")
    String dedicatedAssertion;

    @Option(displayName = "Required type",
            description = "The type of the actual assertion argument.",
            example = "java.lang.String")
    String requiredType;

    @Getter
    final String displayName = "Simplify AssertJ chained assertions";

    @Getter
    final Set<String> tags = singleton("RSPEC-S5838");

    @Getter
    final String description = "Many AssertJ chained assertions have dedicated assertions that function the same. " +
            "It is best to use the dedicated assertions.";

    @Override
    public String getInstanceNameSuffix() {
        if (chainedAssertion == null || assertToReplace == null || dedicatedAssertion == null || requiredType == null) {
            return "";
        }
        String type = requiredType.substring(requiredType.lastIndexOf('.') + 1);
        return String.format("`%s` on `%s#%s` to `%s`", assertToReplace, type, chainedAssertion, dedicatedAssertion);
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        MethodMatcher assertThatMatcher = new MethodMatcher("org.assertj.core.api.Assertions assertThat(..)");
        MethodMatcher chainedAssertMatcher = new MethodMatcher("java..* " + chainedAssertion + "(..)");
        MethodMatcher assertToReplace = new MethodMatcher("org.assertj.core.api.* " + this.assertToReplace + "(..)");
        List<MethodMatcher> intermediateMatchers = Arrays.asList(
                new MethodMatcher("org.assertj.core.api.* as(..)"),
                new MethodMatcher("org.assertj.core.api.* describedAs(..)"),
                new MethodMatcher("org.assertj.core.api.* withFailMessage(..)"),
                new MethodMatcher("org.assertj.core.api.* overridingErrorMessage(..)")
        );

        return Preconditions.check(Preconditions.and(new UsesMethod<>(chainedAssertMatcher), new UsesMethod<>(assertToReplace)), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation methodInvocation, ExecutionContext ctx) {
                J.MethodInvocation mi = super.visitMethodInvocation(methodInvocation, ctx);

                // assert has correct assertion
                if (!assertToReplace.matches(mi) || mi.getArguments().size() != 1 || !(mi.getSelect() instanceof J.MethodInvocation)) {
                    return mi;
                }

                // Walk past intermediate methods (as, describedAs, etc.) to find assertThat
                List<J.MethodInvocation> intermediates = new ArrayList<>();
                J.MethodInvocation current = (J.MethodInvocation) mi.getSelect();
                while (!assertThatMatcher.matches(current)) {
                    if (isIntermediate(current) && current.getSelect() instanceof J.MethodInvocation) {
                        intermediates.add(current);
                        current = (J.MethodInvocation) current.getSelect();
                    } else {
                        return mi;
                    }
                }
                J.MethodInvocation assertThat = current;
                if (!(assertThat.getArguments().get(0) instanceof J.MethodInvocation)) {
                    return mi;
                }

                J.MethodInvocation assertThatArg = (J.MethodInvocation) assertThat.getArguments().get(0);
                if (!chainedAssertMatcher.matches(assertThatArg)) {
                    return mi;
                }
                // Parameterized toString overloads have no equivalent hasToString assertion.
                if ("toString".equals(chainedAssertion) && !(assertThatArg.getArguments().get(0) instanceof J.Empty)) {
                    return mi;
                }

                // `hasToString` takes a `String`, where the replaced assertion takes any `Object`
                if ("hasToString".equals(dedicatedAssertion) &&
                    !TypeUtils.isAssignableTo("java.lang.String", mi.getArguments().get(0).getType())) {
                    return mi;
                }

                // Extract the actual argument for the new assertThat call
                Expression actual = assertThatArg.getSelect() != null ? assertThatArg.getSelect() : assertThatArg;
                if (!TypeUtils.isAssignableTo(requiredType, actual.getType())) {
                    return mi;
                }

                // An array equals only itself, where `isEqualTo` compares the elements
                if ("equals".equals(chainedAssertion) && TypeUtils.asArray(actual.getType()) != null) {
                    return mi;
                }

                // Skip transformation when actual type has wildcard type parameters and the
                // dedicated assertion takes arguments (e.g. containsEntry on Map<?, ?>, contains on Optional<?>).
                // When both arguments are empty the dedicated assertion has no parameters, so wildcards are not an issue.
                boolean assertThatArgumentIsEmpty = assertThatArg.getArguments().get(0) instanceof J.Empty;
                boolean methodToReplaceArgumentIsEmpty = mi.getArguments().get(0) instanceof J.Empty;
                if (!(assertThatArgumentIsEmpty && methodToReplaceArgumentIsEmpty)) {
                    JavaType.Parameterized parameterized = TypeUtils.asParameterized(actual.getType());
                    if (parameterized != null) {
                        for (JavaType typeParam : parameterized.getTypeParameters()) {
                            if (typeParam instanceof JavaType.GenericTypeVariable &&
                                "?".equals(((JavaType.GenericTypeVariable) typeParam).getName())) {
                                return mi;
                            }
                        }
                    }
                }

                // Skip transformation when the assertion argument type is wider than the chained method's
                // return type (e.g. isEqualTo(1L) with size() returning int -> hasSize(1L) won't compile)
                if (!methodToReplaceArgumentIsEmpty &&
                        TypeUtils.asPrimitive(mi.getArguments().get(0).getType()) == JavaType.Primitive.Long &&
                        TypeUtils.asPrimitive(assertThatArg.getType()) == JavaType.Primitive.Int) {
                    return mi;
                }

                // `Collection.contains(Object)`, `Map.get(Object)` and `isEqualTo(Object)` take anything, where the assertions take
                // elements, keys and values of the type that the collection, map or optional has
                if (!takesArguments(actual.getType(), assertThatArg.getArguments().get(0).getType(), mi.getArguments().get(0).getType())) {
                    return mi;
                }

                List<Expression> arguments = new ArrayList<>();
                arguments.add(actual);

                String template = getStringTemplateAndAppendArguments(assertThatArg, mi, arguments);
                // The template calls the same assertThat as the replaced code
                String assertions = requireNonNull(assertThat.getMethodType()).getDeclaringType().getFullyQualifiedName();
                maybeAddImport(assertions, "assertThat");
                JavaTemplate.Builder builder = JavaTemplate.builder(String.format(template, dedicatedAssertion))
                        .contextSensitive()
                        .staticImports(assertions + ".assertThat")
                        .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "junit-jupiter-api-5", "assertj-core-3"));
                if (template.contains("Paths.get(")) {
                    builder.imports("java.nio.file.Paths");
                }
                J.MethodInvocation result = builder.build()
                        .apply(getCursor(), mi.getCoordinates().replace(), arguments.toArray());

                // Splice intermediate methods (as, describedAs, etc.) back into the chain
                if (!intermediates.isEmpty()) {
                    Expression chain = result.getSelect();
                    for (int i = intermediates.size() - 1; i >= 0; i--) {
                        chain = intermediates.get(i).withSelect(chain);
                    }
                    result = result.withSelect(chain);
                }
                return result;
            }

            private boolean takesArguments(@Nullable JavaType actual, @Nullable JavaType chainedArgument, @Nullable JavaType replacedArgument) {
                JavaType.Parameterized parameterized = TypeUtils.asParameterized(actual);
                if (parameterized == null) {
                    return true;
                }
                List<JavaType> types = parameterized.getTypeParameters();
                if (types.size() == 1 && TypeUtils.isAssignableTo("java.util.Collection", actual)) {
                    if ("contains".equals(chainedAssertion)) {
                        // A `null` would be the array of the assertion's varargs
                        return chainedArgument != JavaType.Primitive.Null && takes(types.get(0), chainedArgument);
                    }
                    JavaType.Parameterized elements = TypeUtils.asParameterized(chainedArgument);
                    return !"containsAll".equals(chainedAssertion) || elements == null || elements.getTypeParameters().size() != 1 ||
                           TypeUtils.isAssignableTo(types.get(0), elements.getTypeParameters().get(0));
                }
                if (types.size() == 1 && TypeUtils.isOfClassType(actual, "java.util.Optional")) {
                    return !"get".equals(chainedAssertion) || takes(types.get(0), replacedArgument);
                }
                if (types.size() == 2 && TypeUtils.isAssignableTo("java.util.Map", actual)) {
                    switch (chainedAssertion) {
                        case "containsKey":
                            return takes(types.get(0), chainedArgument);
                        case "containsValue":
                            return takes(types.get(1), chainedArgument);
                        case "get":
                            return takes(types.get(0), chainedArgument) && takes(types.get(1), replacedArgument);
                        default:
                            return true;
                    }
                }
                return true;
            }

            private boolean takes(JavaType parameter, @Nullable JavaType argument) {
                if (argument == null || argument == JavaType.Primitive.Null || TypeUtils.isAssignableTo(parameter, argument)) {
                    return true;
                }
                JavaType.FullyQualified parameterClass = TypeUtils.asFullyQualified(parameter);
                return argument instanceof JavaType.Primitive && parameterClass != null &&
                       (parameterClass.getFullyQualifiedName().equals(((JavaType.Primitive) argument).getClassName()) ||
                        SUPERTYPES_OF_BOXES.contains(parameterClass.getFullyQualifiedName()));
            }

            private boolean isIntermediate(J.MethodInvocation method) {
                for (MethodMatcher matcher : intermediateMatchers) {
                    if (matcher.matches(method)) {
                        return true;
                    }
                }
                return false;
            }

            private String getStringTemplateAndAppendArguments(J.MethodInvocation assertThatArg, J.MethodInvocation methodToReplace, List<Expression> arguments) {
                Expression assertThatArgument = assertThatArg.getArguments().get(0);
                Expression methodToReplaceArgument = methodToReplace.getArguments().get(0);
                boolean assertThatArgumentIsEmpty = assertThatArgument instanceof J.Empty;
                boolean methodToReplaceArgumentIsEmpty = methodToReplaceArgument instanceof J.Empty;

                // If both arguments are empty, then the select is already added to the arguments list, and we use a minimal template
                if (assertThatArgumentIsEmpty && methodToReplaceArgumentIsEmpty) {
                    return "assertThat(#{any()}).%s()";
                }

                // If both arguments are not empty, then we add both to the arguments to the arguments list, and return a template with two arguments
                if (!assertThatArgumentIsEmpty && !methodToReplaceArgumentIsEmpty) {
                    // This should only happen for map assertions using a key and value
                    arguments.add(assertThatArgument);
                    arguments.add(methodToReplaceArgument);
                    return "assertThat(#{any()}).%s(#{any()}, #{any()})";
                }

                // If either argument is empty, we choose which one to add to the arguments list, and optionally extract the select
                arguments.add(assertThatArgumentIsEmpty ? methodToReplaceArgument : assertThatArgument);

                // Special case for Paths.get() assertions
                if ("java.nio.file.Path".equals(requiredType) && dedicatedAssertion.contains("Raw") &&
                    TypeUtils.isAssignableTo("java.lang.String", assertThatArgument.getType())) {
                    maybeAddImport("java.nio.file.Paths");
                    return "assertThat(#{any()}).%s(Paths.get(#{any()}))";
                }

                return "assertThat(#{any()}).%s(#{any()})";
            }
        });
    }
}
