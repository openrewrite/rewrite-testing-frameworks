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
import org.openrewrite.Tree;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.ShortenFullyQualifiedTypeReferences;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.trait.Scope;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Space;
import org.openrewrite.java.tree.Statement;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.marker.Markers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;

/**
 * RestAssured's checks of a response, such as {@code body(path, matcher)}, take Hamcrest matchers only. A chain of
 * them is split: the checks that take no matcher stay in the chain, whose response is kept in a variable, and each
 * matcher is asserted on the value the response extracts, as Hamcrest's {@code assertThat(..)}, which the rest of the
 * migration turns into AssertJ.
 */
public class HamcrestRestAssuredToAssertJ extends Recipe {

    private static final String VALIDATABLE = "io.restassured.response.ValidatableResponseOptions";
    private static final String VALIDATABLE_RESPONSE = "io.restassured.response.ValidatableResponse";

    private static final MethodMatcher BODY_PATH = new MethodMatcher(VALIDATABLE + " body(String, org.hamcrest.Matcher, ..)", true);
    private static final MethodMatcher BODY = new MethodMatcher(VALIDATABLE + " body(org.hamcrest.Matcher, ..)", true);
    private static final MethodMatcher STATUS_CODE = new MethodMatcher(VALIDATABLE + " statusCode(org.hamcrest.Matcher)", true);
    private static final MethodMatcher STATUS_LINE = new MethodMatcher(VALIDATABLE + " statusLine(org.hamcrest.Matcher)", true);
    private static final MethodMatcher CONTENT_TYPE = new MethodMatcher(VALIDATABLE + " contentType(org.hamcrest.Matcher)", true);
    private static final MethodMatcher HEADER = new MethodMatcher(VALIDATABLE + " header(String, org.hamcrest.Matcher)", true);
    private static final MethodMatcher COOKIE = new MethodMatcher(VALIDATABLE + " cookie(String, org.hamcrest.Matcher)", true);

    private static final List<String> CONNECTORS = asList("and", "assertThat", "using");

    private static final List<String> STRING_TYPES = asList("String", "java.lang.CharSequence", "Object");
    private static final List<String> INTEGER_TYPES = asList("Integer", "Number", "Object");

    @Getter
    final String displayName = "Migrate the Hamcrest matchers of RestAssured's checks to AssertJ";

    @Getter
    final String description = "RestAssured's `body(path, matcher)`, `statusCode(matcher)`, `header(name, matcher)` " +
            "and its other checks take Hamcrest matchers only. The chain keeps its other checks, the response is kept " +
            "in a variable, and each matcher is asserted on the value that the response extracts.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesType<>(VALIDATABLE, true), new JavaVisitor<ExecutionContext>() {
            @Override
            public J visitBlock(J.Block block, ExecutionContext ctx) {
                J.Block b = (J.Block) super.visitBlock(block, ctx);
                // a name the block declares anywhere, also after the chain or in a nested block, or that a split of
                // the block declared before
                Set<String> taken = new HashSet<>();
                new JavaIsoVisitor<Set<String>>() {
                    @Override
                    public J.VariableDeclarations.NamedVariable visitVariable(J.VariableDeclarations.NamedVariable variable, Set<String> names) {
                        names.add(variable.getSimpleName());
                        return super.visitVariable(variable, names);
                    }
                }.visit(b, taken, getCursor().getParentOrThrow());
                for (int i = 0; i < b.getStatements().size(); i++) {
                    Chain chain = Chain.of(b.getStatements().get(i));
                    if (chain != null) {
                        int before = b.getStatements().size();
                        b = split(b, i, chain, taken, ctx);
                        i += b.getStatements().size() - before;
                    }
                }
                return b;
            }

            private J.Block split(J.Block block, int index, Chain chain, Set<String> taken, ExecutionContext ctx) {
                Statement statement = block.getStatements().get(index);
                JavaType responseType = chain.top.getType();
                String name;
                J.Block b = block;
                Statement after = null;
                if (statement instanceof J.VariableDeclarations && chain.top == chain.expression) {
                    J.VariableDeclarations declarations = (J.VariableDeclarations) statement;
                    name = declarations.getVariables().get(0).getSimpleName();
                    b = b.withStatements(ListUtils.map(b.getStatements(), (i, s) -> i == index ?
                            declarations.withVariables(ListUtils.map(declarations.getVariables(),
                                    v -> v.withInitializer(chain.withoutChecks(chain.expression.getPrefix())))) : s));
                } else {
                    name = Scope.at(new Cursor(getCursor(), statement)).freeName("response", taken::contains);
                    taken.add(name);
                    if (!(statement instanceof J.MethodInvocation && chain.top == chain.expression)) {
                        J.Identifier response = new J.Identifier(Tree.randomId(), chain.top.getPrefix(), Markers.EMPTY,
                                emptyList(), name, responseType, null);
                        after = chain.replaceTop(statement, response);
                    }
                    maybeAddImport(VALIDATABLE_RESPONSE);
                    b = JavaTemplate.builder("ValidatableResponse " + name + " = #{any(" + VALIDATABLE_RESPONSE + ")};")
                            .contextSensitive()
                            .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "rest-assured-5"))
                            .imports(VALIDATABLE_RESPONSE)
                            .build()
                            .apply(updateCursor(b), statement.getCoordinates().replace(), chain.withoutChecks(Space.EMPTY));
                    // the comments before the statement stay before the declaration that takes its place
                    b = b.withStatements(ListUtils.map(b.getStatements(), (i, s) -> i == index ? s.withPrefix(statement.getPrefix()) : s));
                }
                J.Identifier response = new J.Identifier(Tree.randomId(), Space.EMPTY, Markers.EMPTY, emptyList(), name,
                        responseType, null);
                maybeAddImport("org.hamcrest.MatcherAssert");
                int at = index;
                for (Check check : chain.checks) {
                    List<Object> args = new ArrayList<>();
                    args.add(response);
                    args.addAll(check.arguments);
                    args.add(check.matcher);
                    b = JavaTemplate.builder("MatcherAssert.assertThat(#{any(" + VALIDATABLE_RESPONSE + ")}.extract()." +
                                             check.extraction + ", #{any(org.hamcrest.Matcher)});")
                            .contextSensitive()
                            .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "rest-assured-5", "hamcrest-3"))
                            .imports("org.hamcrest.MatcherAssert")
                            .build()
                            .apply(updateCursor(b), b.getStatements().get(at).getCoordinates().after(), args.toArray());
                    at++;
                    doAfterVisit(ShortenFullyQualifiedTypeReferences.modifyOnly(b.getStatements().get(at)));
                }
                if (after != null) {
                    Statement last = after.withPrefix(statement.getPrefix());
                    int position = at + 1;
                    b = b.withStatements(ListUtils.insert(b.getStatements(), last, position));
                }
                return b;
            }
        });
    }

    /**
     * A check of a matcher, and how the response extracts the value it checks.
     */
    private static final class Check {
        final String extraction;
        final List<Expression> arguments;
        final Expression matcher;

        Check(String extraction, List<Expression> arguments, Expression matcher) {
            this.extraction = extraction;
            this.arguments = arguments;
            this.matcher = matcher;
        }
    }

    /**
     * A chain of RestAssured's checks of a {@code ValidatableResponse}, as a statement of its own, the initializer of a
     * variable, the value assigned or the value returned.
     */
    private static final class Chain {
        final Expression expression;
        /**
         * The outermost check of the chain. Calls on it, such as {@code extract()}, stay on the variable.
         */
        final J.MethodInvocation top;
        final Set<J.MethodInvocation> removed = Collections.newSetFromMap(new IdentityHashMap<>());
        final List<Check> checks = new ArrayList<>();

        private Chain(Expression expression, J.MethodInvocation top) {
            this.expression = expression;
            this.top = top;
        }

        static @Nullable Chain of(Statement statement) {
            Expression expression = null;
            if (statement instanceof J.MethodInvocation) {
                expression = (Expression) statement;
            } else if (statement instanceof J.VariableDeclarations) {
                List<J.VariableDeclarations.NamedVariable> variables = ((J.VariableDeclarations) statement).getVariables();
                expression = variables.size() == 1 ? variables.get(0).getInitializer() : null;
            } else if (statement instanceof J.Return) {
                expression = ((J.Return) statement).getExpression();
            } else if (statement instanceof J.Assignment) {
                expression = ((J.Assignment) statement).getAssignment();
            }
            if (!(expression instanceof J.MethodInvocation)) {
                return null;
            }
            J.MethodInvocation top = null;
            Expression current = expression;
            while (current instanceof J.MethodInvocation) {
                J.MethodInvocation call = (J.MethodInvocation) current;
                if (isCheck(call)) {
                    top = call;
                    break;
                }
                current = call.getSelect();
            }
            if (top == null || !TypeUtils.isOfClassType(top.getType(), VALIDATABLE_RESPONSE)) {
                return null;
            }
            Chain chain = new Chain(expression, top);
            List<Check> checks = new ArrayList<>();
            current = top;
            while (current instanceof J.MethodInvocation && isCheck((J.MethodInvocation) current)) {
                J.MethodInvocation call = (J.MethodInvocation) current;
                if (call.getSimpleName().toLowerCase().contains("root")) {
                    // a root path applies to the checks of the chain, not to what the response extracts
                    return null;
                }
                List<Check> ofCall = checksOf(call);
                if (ofCall == null) {
                    return null;
                }
                if (!ofCall.isEmpty()) {
                    chain.removed.add(call);
                    // the checks of the call come first, and the calls are visited from the last
                    checks.addAll(0, ofCall);
                }
                current = call.getSelect();
            }
            // a check of a matcher before a call that ends the chain of checks, such as `log().all()`, would stay
            if (checks.isEmpty() || hasCheckOfMatcher(current)) {
                return null;
            }
            chain.checks.addAll(checks);
            return chain;
        }

        /**
         * A call of the chain of checks, which returns the response to check further, unlike {@code extract()} or
         * {@code log()}.
         */
        private static boolean isCheck(J.MethodInvocation call) {
            return call.getMethodType() != null &&
                   TypeUtils.isAssignableTo(VALIDATABLE, call.getMethodType().getDeclaringType()) &&
                   TypeUtils.isAssignableTo(VALIDATABLE, call.getType());
        }

        /**
         * The checks of matchers a call makes, empty for a call that takes no matcher, or null where a matcher can't be
         * asserted on what the response extracts.
         */
        private static @Nullable List<Check> checksOf(J.MethodInvocation call) {
            List<Expression> args = call.getArguments();
            List<Check> checks = new ArrayList<>();
            if (BODY_PATH.matches(call)) {
                if (args.size() % 2 != 0) {
                    return null;
                }
                for (int i = 0; i < args.size(); i += 2) {
                    Expression path = args.get(i);
                    Expression matcher = args.get(i + 1);
                    if (!TypeUtils.isString(path.getType()) || !isLibraryMatcher(matcher)) {
                        return null;
                    }
                    String witness = jdkTypeName(matchedType(matcher));
                    if (witness == null) {
                        return null;
                    }
                    checks.add(new Check("<" + witness + ">path(#{any(String)})", asList(path), matcher));
                }
                return checks;
            }
            if (BODY.matches(call)) {
                for (Expression matcher : args) {
                    if (!isLibraryMatcher(matcher) || !matches(matcher, STRING_TYPES)) {
                        return null;
                    }
                    checks.add(new Check("asString()", emptyList(), matcher));
                }
                return checks;
            }
            if (STATUS_CODE.matches(call) || STATUS_LINE.matches(call) || CONTENT_TYPE.matches(call)) {
                Expression matcher = args.get(0);
                boolean statusCode = STATUS_CODE.matches(call);
                if (!isLibraryMatcher(matcher) || !matches(matcher, statusCode ? INTEGER_TYPES : STRING_TYPES)) {
                    return null;
                }
                checks.add(new Check(call.getSimpleName() + "()", emptyList(), matcher));
                return checks;
            }
            if (HEADER.matches(call) || COOKIE.matches(call)) {
                Expression matcher = args.get(1);
                if (!isLibraryMatcher(matcher) || !matches(matcher, STRING_TYPES)) {
                    return null;
                }
                checks.add(new Check(call.getSimpleName() + "(#{any(String)})", asList(args.get(0)), matcher));
                return checks;
            }
            for (Expression arg : args) {
                if (TypeUtils.isAssignableTo("org.hamcrest.Matcher", arg.getType()) ||
                    TypeUtils.isAssignableTo("io.restassured.matcher.ResponseAwareMatcher", arg.getType())) {
                    return null;
                }
            }
            return checks;
        }

        private static boolean isLibraryMatcher(Expression matcher) {
            return HamcrestRemainingMatchersToAssertJ.isHamcrestMatcher(matcher) &&
                   !HamcrestRemainingMatchersToAssertJ.MockitoArgument.wrapsOwnMatcher(matcher);
        }

        private static @Nullable JavaType matchedType(Expression matcher) {
            JavaType type = matcher.getType();
            if (type instanceof JavaType.Parameterized && ((JavaType.Parameterized) type).getTypeParameters().size() == 1) {
                return ((JavaType.Parameterized) type).getTypeParameters().get(0);
            }
            return null;
        }

        private static boolean matches(Expression matcher, List<String> types) {
            String name = HamcrestRemainingMatchersToAssertJ.typeName(matchedType(matcher));
            return name != null && types.contains(name);
        }

        /**
         * The name of the type the matcher matches, where it is one of the JDK, which is what a JSON or XML path
         * extracts. A matcher of a type of the project's own, such as an enum, couldn't match what the path extracts.
         */
        private static @Nullable String jdkTypeName(@Nullable JavaType type) {
            String name = HamcrestRemainingMatchersToAssertJ.typeName(type);
            if (name == null) {
                return null;
            }
            for (String part : name.split("[<>,\\[\\]]")) {
                String typeName = part.trim().replace("? extends ", "").replace("? super ", "");
                if (!typeName.isEmpty() && !"?".equals(typeName) && typeName.contains(".") && !typeName.startsWith("java.")) {
                    return null;
                }
            }
            // what a path extracts is a plain map or list, so a wildcard of the matcher's type, such as that of
            // `hasKey(..)`, would only keep the assertion from taking a key or an element
            return name.replaceAll("\\? (extends|super) ", "").replaceAll("\\?(?=[,>])", "Object");
        }

        private static boolean hasCheckOfMatcher(@Nullable Tree tree) {
            if (tree == null) {
                return false;
            }
            return new JavaVisitor<List<J.MethodInvocation>>() {
                @Override
                public J visitMethodInvocation(J.MethodInvocation method, List<J.MethodInvocation> found) {
                    if (BODY_PATH.matches(method) || BODY.matches(method) || STATUS_CODE.matches(method) ||
                        STATUS_LINE.matches(method) || CONTENT_TYPE.matches(method) || HEADER.matches(method) ||
                        COOKIE.matches(method)) {
                        found.add(method);
                    }
                    return super.visitMethodInvocation(method, found);
                }
            }.reduce(tree, new ArrayList<>()).size() > 0;
        }

        /**
         * The chain up to its outermost check, without the checks of matchers.
         */
        Expression withoutChecks(Space prefix) {
            Expression e = without(top);
            // `and()`, `assertThat()` and `using()` only connect checks, so none ends the chain
            while (e instanceof J.MethodInvocation && ((J.MethodInvocation) e).getSelect() != null &&
                   CONNECTORS.contains(((J.MethodInvocation) e).getSimpleName()) &&
                   ((J.MethodInvocation) e).getArguments().stream().allMatch(a -> a instanceof J.Empty)) {
                e = ((J.MethodInvocation) e).getSelect();
            }
            return e.withPrefix(prefix);
        }

        private Expression without(Expression e) {
            if (!(e instanceof J.MethodInvocation)) {
                return e;
            }
            J.MethodInvocation call = (J.MethodInvocation) e;
            if (removed.contains(call)) {
                //noinspection DataFlowIssue
                return without(call.getSelect());
            }
            return call.getSelect() == null ? call : call.withSelect(without(call.getSelect()));
        }

        /**
         * The statement with the outermost check of its chain replaced by the variable of the response.
         */
        Statement replaceTop(Statement statement, J.Identifier response) {
            return (Statement) new JavaVisitor<Integer>() {
                @Override
                public J visitMethodInvocation(J.MethodInvocation method, Integer p) {
                    if (method == top) {
                        return response;
                    }
                    return super.visitMethodInvocation(method, p);
                }
            }.visitNonNull(statement, 0);
        }
    }
}
