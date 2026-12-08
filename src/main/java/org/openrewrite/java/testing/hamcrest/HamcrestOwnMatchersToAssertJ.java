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
import org.openrewrite.ScanningRecipe;
import org.openrewrite.SourceFile;
import org.openrewrite.Tree;
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.ShortenFullyQualifiedTypeReferences;
import org.openrewrite.java.marker.JavaSourceSet;
import org.openrewrite.java.tree.*;
import org.openrewrite.marker.Markers;

import java.util.*;

import static java.util.Arrays.asList;
import static java.util.Collections.emptyList;
import static java.util.Collections.emptySet;
import static java.util.Objects.requireNonNull;

/**
 * Migrates the Hamcrest matchers that a project declares itself in its test sources, as subclasses of
 * {@code TypeSafeMatcher}, {@code BaseMatcher} and the others, to AssertJ requirements, {@code Consumer}s that assert,
 * which {@code satisfies(..)} takes. A matcher migrates only where each of its uses, in any source file, is the matcher
 * of a {@code MatcherAssert.assertThat(actual, matcher)} or an {@code Assume.assumeThat(actual, matcher)}, which the rest
 * of the migration has made of the matchers that nest it. Matchers declared in main sources are a module's API, which
 * other projects may use with Hamcrest, so they are left alone.
 */
public class HamcrestOwnMatchersToAssertJ extends ScanningRecipe<HamcrestOwnMatchersToAssertJ.Accumulator> {

    private static final String MATCHER = "org.hamcrest.Matcher";
    private static final String CONSUMER = "java.util.function.Consumer";

    private static final MethodMatcher ASSERT_THAT = new MethodMatcher("org.hamcrest.MatcherAssert assertThat(..)");
    private static final MethodMatcher ASSUME_THAT = new MethodMatcher("org.junit.Assume assumeThat(..)");
    private static final MethodMatcher IS = new MethodMatcher("org.hamcrest.*.Is* is(org.hamcrest.Matcher)");
    private static final MethodMatcher MATCHERS_IS = new MethodMatcher("org.hamcrest.*Matchers is(org.hamcrest.Matcher)");
    private static final MethodMatcher NOT = new MethodMatcher("org.hamcrest.*.IsNot not(org.hamcrest.Matcher)");
    private static final MethodMatcher MATCHERS_NOT = new MethodMatcher("org.hamcrest.*Matchers not(org.hamcrest.Matcher)");

    /**
     * The superclasses of a matcher, and the method that matches in each.
     */
    private static final Map<String, String> BASES = new HashMap<>();

    static {
        BASES.put("org.hamcrest.TypeSafeMatcher", "matchesSafely");
        BASES.put("org.hamcrest.CustomTypeSafeMatcher", "matchesSafely");
        BASES.put("org.hamcrest.TypeSafeDiagnosingMatcher", "matchesSafely");
        BASES.put("org.hamcrest.BaseMatcher", "matches");
        BASES.put("org.hamcrest.CustomMatcher", "matches");
    }

    private static final Set<String> DESCRIBING = new HashSet<>(asList("describeTo", "describeMismatch", "describeMismatchSafely"));

    @Getter
    final String displayName = "Migrate Hamcrest matchers that a project declares itself to AssertJ requirements";

    @Getter
    final String description = "Migrates the Hamcrest matchers that tests declare, as subclasses of `TypeSafeMatcher`, " +
            "`BaseMatcher` and the others, to AssertJ requirements, `Consumer`s that assert what the matcher matched, " +
            "and their assertions to `assertThat(actual).satisfies(requirement)`. A matcher migrates only where all of " +
            "its uses are assertions or assumptions.";

    public static class Accumulator {
        /**
         * The fully qualified names of the classes of matchers declared in tests that can become requirements.
         */
        final Set<String> classes = new HashSet<>();

        /**
         * The methods of tests that create a matcher, by {@link #key(JavaType.Method)}, each with the classes and
         * methods whose matchers it returns.
         */
        final Map<String, Set<String>> factories = new HashMap<>();

        /**
         * The classes, and the methods that create matchers, that are used in a way their migration doesn't cover.
         */
        final Set<String> blocked = new HashSet<>();

        /**
         * The classes whose matchers each method returns, so that a class whose matchers a method that doesn't migrate
         * returns doesn't migrate either.
         */
        final Map<String, Set<String>> returnedBy = new HashMap<>();

        /**
         * The classes and methods that create the matcher of an assertion or assumption.
         */
        final Set<String> used = new HashSet<>();

        /**
         * The classes and methods that become requirements only where others do, each with those: a matcher passed to
         * a matcher of the project, which then takes a requirement, and a class or method whose variable of a matcher
         * is passed to one, which then passes a requirement.
         */
        final Map<String, Set<String>> requires = new HashMap<>();

        @Nullable Set<String> migrating;

        void require(String dependent, String dependency) {
            if (!dependent.equals(dependency)) {
                requires.computeIfAbsent(dependent, k -> new HashSet<>()).add(dependency);
            }
        }

        boolean migrates(String key) {
            if (migrating == null) {
                migrating = new HashSet<>();
                migrating.addAll(classes);
                migrating.addAll(factories.keySet());
                migrating.removeAll(blocked);
                //noinspection StatementWithEmptyBody
                while (settle(migrating) | retainReached(migrating)) {
                    // what an assertion no longer reaches may be what another required
                }
            }
            return migrating.contains(key);
        }

        /**
         * Removes what can't become a requirement because of what doesn't, answering whether it removed anything.
         */
        private boolean settle(Set<String> migrating) {
            boolean removed = false;
            boolean changed = true;
            while (changed) {
                changed = false;
                for (Map.Entry<String, Set<String>> factory : factories.entrySet()) {
                    if (migrating.contains(factory.getKey()) && !migrating.containsAll(factory.getValue())) {
                        migrating.remove(factory.getKey());
                        changed = true;
                    }
                }
                for (Map.Entry<String, Set<String>> required : requires.entrySet()) {
                    if (migrating.contains(required.getKey()) && !migrating.containsAll(required.getValue())) {
                        migrating.remove(required.getKey());
                        changed = true;
                    }
                }
                for (Map.Entry<String, Set<String>> returned : returnedBy.entrySet()) {
                    for (String method : returned.getValue()) {
                        if (migrating.contains(returned.getKey()) && !migrating.contains(method)) {
                            migrating.remove(returned.getKey());
                            changed = true;
                        }
                    }
                }
                removed |= changed;
            }
            return removed;
        }

        /**
         * Keeps what an assertion uses, and what is connected to that, answering whether it removed anything. A class
         * migrates with the methods that create its matchers, and only where an assertion uses one of them, since
         * another project may use the matchers of a test fixture with Hamcrest.
         */
        private boolean retainReached(Set<String> migrating) {
            Map<String, Set<String>> requiredBy = new HashMap<>();
            for (Map.Entry<String, Set<String>> required : requires.entrySet()) {
                for (String dependency : required.getValue()) {
                    requiredBy.computeIfAbsent(dependency, k -> new HashSet<>()).add(required.getKey());
                }
            }
            Set<String> reached = new HashSet<>();
            Deque<String> next = new ArrayDeque<>();
            for (String u : used) {
                if (migrating.contains(u) && reached.add(u)) {
                    next.add(u);
                }
            }
            while (!next.isEmpty()) {
                String k = next.poll();
                Set<String> linked = new HashSet<>(factories.getOrDefault(k, emptySet()));
                linked.addAll(returnedBy.getOrDefault(k, emptySet()));
                linked.addAll(requires.getOrDefault(k, emptySet()));
                linked.addAll(requiredBy.getOrDefault(k, emptySet()));
                for (String l : linked) {
                    if (migrating.contains(l) && reached.add(l)) {
                        next.add(l);
                    }
                }
            }
            return migrating.retainAll(reached);
        }
    }

    @Override
    public Accumulator getInitialValue(ExecutionContext ctx) {
        return new Accumulator();
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getScanner(Accumulator acc) {
        return new JavaIsoVisitor<ExecutionContext>() {
            boolean test;

            // Scala, Kotlin, Groovy and Ruby trees reach the visitor too, without what it relies on
            @Override
            public boolean isAcceptable(SourceFile sourceFile, ExecutionContext ctx) {
                return sourceFile instanceof J.CompilationUnit;
            }

            @Override
            public @Nullable J visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (tree instanceof JavaSourceFile) {
                    test = isTest((SourceFile) tree);
                }
                return super.visit(tree, ctx);
            }

            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
                J.ClassDeclaration cd = super.visitClassDeclaration(classDecl, ctx);
                if (cd.getType() != null && cd.getExtends() != null) {
                    JavaType.FullyQualified superType = TypeUtils.asFullyQualified(cd.getExtends().getType());
                    if (superType != null && isOwnMatcher(superType)) {
                        // a subclass would lose what it inherits
                        acc.blocked.add(superType.getFullyQualifiedName());
                    }
                    if (test && MatcherClass.of(cd) != null) {
                        acc.classes.add(cd.getType().getFullyQualifiedName());
                    }
                }
                return cd;
            }

            @Override
            public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                J.MethodDeclaration md = super.visitMethodDeclaration(method, ctx);
                JavaType.Method type = md.getMethodType();
                if (type == null || !TypeUtils.isAssignableTo(MATCHER, type.getReturnType()) || isOfHamcrest(type.getDeclaringType())) {
                    return md;
                }
                String key = key(type);
                Set<String> returned = returnedMatchers(md);
                if (!test || returned == null) {
                    acc.blocked.add(key);
                    if (returned != null) {
                        acc.blocked.addAll(returned);
                    }
                    return md;
                }
                acc.factories.put(key, returned);
                for (String r : returned) {
                    acc.returnedBy.computeIfAbsent(r, k -> new HashSet<>()).add(key);
                }
                return md;
            }

            @Override
            public J.NewClass visitNewClass(J.NewClass newClass, ExecutionContext ctx) {
                J.NewClass nc = super.visitNewClass(newClass, ctx);
                JavaType.FullyQualified type = TypeUtils.asFullyQualified(nc.getType());
                if (nc.getBody() == null && type != null && isOwnMatcher(type)) {
                    if (isMatcherOfAnAssertion(getCursor())) {
                        acc.used.add(type.getFullyQualifiedName());
                    } else if (returningMethod(getCursor()) == null && !isMatcherPassedToAMatcher(getCursor())) {
                        acc.blocked.add(type.getFullyQualifiedName());
                    }
                }
                checkMatchersPassed(nc.getConstructorType(), nc.getArguments(), getCursor());
                return nc;
            }

            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation mi = super.visitMethodInvocation(method, ctx);
                if (hasUncastableActualValue(mi)) {
                    Expression matcher = unwrap(mi.getArguments().get(mi.getArguments().size() - 1));
                    JavaType.FullyQualified created = matcher instanceof J.NewClass ? TypeUtils.asFullyQualified(matcher.getType()) : null;
                    if (created != null) {
                        acc.blocked.add(created.getFullyQualifiedName());
                    } else if (matcher instanceof J.MethodInvocation && ((J.MethodInvocation) matcher).getMethodType() != null) {
                        //noinspection DataFlowIssue
                        acc.blocked.add(key(((J.MethodInvocation) matcher).getMethodType()));
                    }
                }
                JavaType.Method type = mi.getMethodType();
                if (type != null && isFactoryCall(type)) {
                    if (isMatcherOfAnAssertion(getCursor())) {
                        acc.used.add(key(type));
                    } else if (returningMethod(getCursor()) == null && !isMatcherPassedToAMatcher(getCursor())) {
                        acc.blocked.add(key(type));
                    }
                }
                checkMatchersPassed(type, mi.getArguments(), getCursor());
                return mi;
            }

            /**
             * Where the class or method takes a matcher, it takes a requirement once it becomes one: one of the
             * project's matchers passed to it becomes a requirement only with it, as does the class or method whose
             * variable of a matcher is passed to it, since either is then a requirement. Any other matcher passed to it
             * becomes a lambda that asserts it.
             */
            private void checkMatchersPassed(JavaType.@Nullable Method type, List<Expression> args, Cursor cursor) {
                if (type == null || isOfHamcrest(type.getDeclaringType())) {
                    return;
                }
                boolean constructor = "<constructor>".equals(type.getName());
                if (constructor ? !isOwnMatcher(type.getDeclaringType()) : !isFactoryCall(type)) {
                    return;
                }
                String callee = constructor ? type.getDeclaringType().getFullyQualifiedName() : key(type);
                for (int i = 0; i < args.size(); i++) {
                    if (!MatchersOfMatchers.isMatcherType(MatchersOfMatchers.parameterType(type, i))) {
                        continue;
                    }
                    Expression arg = args.get(i);
                    while (arg instanceof J.Parentheses) {
                        arg = (Expression) ((J.Parentheses<?>) arg).getTree();
                    }
                    if (arg instanceof J.MethodInvocation && ((J.MethodInvocation) arg).getMethodType() != null &&
                        isFactoryCall(((J.MethodInvocation) arg).getMethodType())) {
                        //noinspection DataFlowIssue
                        acc.require(key(((J.MethodInvocation) arg).getMethodType()), callee);
                        continue;
                    }
                    JavaType.FullyQualified created = TypeUtils.asFullyQualified(arg.getType());
                    if (arg instanceof J.NewClass && ((J.NewClass) arg).getBody() == null && created != null &&
                        isOwnMatcher(created)) {
                        acc.require(created.getFullyQualifiedName(), callee);
                        continue;
                    }
                    // a variable of a matcher becomes a requirement where the class or method it is in does, and an
                    // anonymous matcher where the matcher it is passed to does
                    if (MatchersOfMatchers.isVariableOfAMatcher(arg) ||
                        arg instanceof J.NewClass && ((J.NewClass) arg).getBody() != null) {
                        for (String scope : enclosingMatchers(cursor)) {
                            acc.require(scope, callee);
                        }
                    }
                }
            }

            @Override
            public J.MemberReference visitMemberReference(J.MemberReference memberRef, ExecutionContext ctx) {
                J.MemberReference mr = super.visitMemberReference(memberRef, ctx);
                if (mr.getMethodType() != null && isFactoryCall(mr.getMethodType())) {
                    acc.blocked.add(key(mr.getMethodType()));
                }
                return mr;
            }

            @Override
            public J.Identifier visitIdentifier(J.Identifier identifier, ExecutionContext ctx) {
                J.Identifier id = super.visitIdentifier(identifier, ctx);
                JavaType.FullyQualified type = TypeUtils.asFullyQualified(id.getType());
                if (type == null || !isOwnMatcher(type) || isAllowedReference(getCursor(), type)) {
                    return id;
                }
                acc.blocked.add(type.getFullyQualifiedName());
                return id;
            }
        };
    }

    /**
     * Whether an identifier of an own matcher's type only names the class, where its migration keeps the name: in the
     * class's own declaration, in an import, as the class a matcher is created of, as the target of a static call, or as
     * the return type of a method that creates matchers.
     */
    private static boolean isAllowedReference(Cursor cursor, JavaType.FullyQualified type) {
        if (cursor.firstEnclosing(J.Import.class) != null) {
            return true;
        }
        for (Cursor c = cursor; c != null; c = c.getParent()) {
            if (c.getValue() instanceof J.ClassDeclaration &&
                TypeUtils.isOfType(((J.ClassDeclaration) c.getValue()).getType(), type)) {
                return true;
            }
        }
        Cursor parent = cursor.getParentTreeCursor();
        if (parent.getValue() instanceof J.ParameterizedType) {
            parent = parent.getParentTreeCursor();
        }
        Object p = parent.getValue();
        if (p instanceof J.NewClass) {
            return true;
        }
        if (p instanceof J.MethodInvocation && ((J.MethodInvocation) p).getSelect() == cursor.getValue()) {
            return true;
        }
        if (p instanceof J.FieldAccess && parent.getParentTreeCursor().getValue() instanceof J.MethodInvocation) {
            return true;
        }
        return p instanceof J.MethodDeclaration && ((J.MethodDeclaration) p).getMethodType() != null &&
               TypeUtils.isAssignableTo(MATCHER, ((J.MethodDeclaration) p).getMethodType().getReturnType());
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(Accumulator acc) {
        return new JavaVisitor<ExecutionContext>() {
            boolean test;

            // Scala, Kotlin, Groovy and Ruby trees reach the visitor too, without what it relies on
            @Override
            public boolean isAcceptable(SourceFile sourceFile, ExecutionContext ctx) {
                return sourceFile instanceof J.CompilationUnit;
            }

            @Override
            public @Nullable J visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (tree instanceof JavaSourceFile) {
                    test = isTest((SourceFile) tree);
                    if (test) {
                        // the matchers the project's matchers take become requirements first, so that the matchers
                        // that take them are made of what the requirements they become are made of
                        tree = new MatchersOfMatchers(acc::migrates).visit(tree, ctx);
                    }
                }
                return super.visit(tree, ctx);
            }

            @Override
            public J visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
                J.ClassDeclaration cd = (J.ClassDeclaration) super.visitClassDeclaration(classDecl, ctx);
                if (cd.getType() == null || !acc.migrates(cd.getType().getFullyQualifiedName())) {
                    return cd;
                }
                MatcherClass matcher = MatcherClass.of(classDecl);
                if (matcher == null) {
                    return cd;
                }
                return matcher.toRequirement(cd, updateCursor(cd), ctx, this);
            }

            @Override
            public J visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                J.MethodDeclaration md = (J.MethodDeclaration) super.visitMethodDeclaration(method, ctx);
                JavaType.Method type = method.getMethodType();
                if (type == null || !TypeUtils.isAssignableTo(MATCHER, type.getReturnType()) ||
                    isOfHamcrest(type.getDeclaringType()) || !acc.migrates(key(type)) ||
                    !(md.getReturnTypeExpression() != null && isOfHamcrestType(md.getReturnTypeExpression()))) {
                    return md;
                }
                maybeAddImport(CONSUMER);
                maybeRemoveImport(MATCHER);
                return md.withReturnTypeExpression(toConsumer(md.getReturnTypeExpression()));
            }

            @Override
            public J visitReturn(J.Return _return, ExecutionContext ctx) {
                J.Return ret = (J.Return) super.visitReturn(_return, ctx);
                if (!test || _return.getExpression() == null || negatedRequirement(_return.getExpression()) == null ||
                    ret.getExpression() == null || negatedRequirement(ret.getExpression()) == null) {
                    return ret;
                }
                J.MethodDeclaration method = getCursor().firstEnclosing(J.MethodDeclaration.class);
                if (method == null || method.getMethodType() == null || !acc.migrates(key(method.getMethodType()))) {
                    return ret;
                }
                // the requirement that the method returns is that the one it negated fails
                Set<String> taken = namesInScope(getCursor());
                String name = "value";
                for (int i = 2; taken.contains(name); i++) {
                    name = "value" + i;
                }
                maybeRemoveImport("org.hamcrest.Matchers.not");
                maybeRemoveImport("org.hamcrest.CoreMatchers.not");
                maybeRemoveImport("org.hamcrest.core.IsNot.not");
                maybeAddImport("org.assertj.core.api.Assertions", "assertThatExceptionOfType", false);
                maybeAddImport("org.assertj.core.api.Assertions", "assertThatObject", false);
                // the parameter is declared with the type it matches, since the method still returns a matcher
                // where the template is applied, which gives the lambda no type to infer it from
                JavaType matched = matchedType(method.getMethodType().getReturnType());
                Set<String> shortened = new TreeSet<>();
                String typeName = HamcrestRemainingMatchersToAssertJ.typeName(matched);
                if (typeName != null) {
                    typeName = HamcrestRemainingMatchersToAssertJ.shortenImportedTypeNames(typeName,
                            getCursor().firstEnclosingOrThrow(J.CompilationUnit.class), shortened);
                }
                String parameter = typeName == null || typeName.contains("?") ? name : "(" + typeName + " " + name + ")";
                return JavaTemplate.builder("return " + parameter + " -> assertThatExceptionOfType(AssertionError.class)" +
                                            ".isThrownBy(() -> assertThatObject(" + name + ").satisfies(#{any(java.util.function.Consumer)}));")
                        .contextSensitive()
                        .javaParser(parserKnowing(matched, getCursor(), ctx))
                        .imports(shortened.toArray(new String[0]))
                        .staticImports("org.assertj.core.api.Assertions.assertThatExceptionOfType",
                                "org.assertj.core.api.Assertions.assertThatObject")
                        .build()
                        .apply(getCursor(), ret.getCoordinates().replace(), negatedRequirement(ret.getExpression()));
            }

            @Override
            public J visitNewClass(J.NewClass newClass, ExecutionContext ctx) {
                J.NewClass nc = (J.NewClass) super.visitNewClass(newClass, ctx);
                if (!test || newClass.getBody() == null || AnonymousMatcher.of(newClass) == null) {
                    return nc;
                }
                J.MethodDeclaration returning = returningMethod(getCursor());
                String passedTo = matcherPassedTo(getCursor());
                boolean migrates = returning == null ?
                        isMatcherOfAnAssertion(getCursor()) || passedTo != null && acc.migrates(passedTo) :
                        returning.getMethodType() != null && acc.migrates(key(returning.getMethodType()));
                if (!migrates) {
                    return nc;
                }
                //noinspection DataFlowIssue
                J requirement = AnonymousMatcher.of(newClass).toRequirement(nc, getCursor(), ctx, this);
                doAfterVisit(ShortenFullyQualifiedTypeReferences.modifyOnly(requirement));
                return requirement;
            }

            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                boolean assertion = ASSERT_THAT.matches(method);
                boolean assumption = ASSUME_THAT.matches(method);
                List<Expression> originalArgs = method.getArguments();
                // an assertion that the matcher doesn't match asserts that the requirement fails
                boolean negated = assertion && originalArgs.size() >= 2 &&
                                  negated(originalArgs.get(originalArgs.size() - 1)) != null;
                boolean migrates = (assertion || assumption) && originalArgs.size() >= 2 &&
                                   !hasUncastableActualValue(method) &&
                                   migratesMatcher(negated ? requireNonNull(negated(originalArgs.get(originalArgs.size() - 1))) :
                                           unwrap(originalArgs.get(originalArgs.size() - 1)));
                J.MethodInvocation mi = (J.MethodInvocation) super.visitMethodInvocation(method, ctx);
                if (!migrates) {
                    return mi;
                }
                // the type the actual value has where Hamcrest's assertThat takes it, which AssertJ's doesn't give it
                String typed = castOfActualValue(method);
                List<Expression> args = mi.getArguments();
                Expression requirement = negated ? requireNonNull(negated(args.get(args.size() - 1))) :
                        unwrap(args.get(args.size() - 1));
                Expression actual = args.get(args.size() - 2);
                // a cast gives the result of a generic method no type to infer its type variables from, so only the
                // result of one that is a type variable itself is cast, and any other is told its type by the
                // assertion, as `Assertions.<State<Integer, Integer>>assertThatObject(State.get())`
                Expression unwrapped = actual;
                while (unwrapped instanceof J.Parentheses) {
                    unwrapped = (Expression) ((J.Parentheses<?>) unwrapped).getTree();
                }
                String cast = typed != null && !typed.contains("?") && unwrapped instanceof J.MethodInvocation &&
                              CastAmbiguousActualValue.returnsAnUnboundedTypeVariable((J.MethodInvocation) unwrapped) ? typed : null;
                String witness = typed != null && cast == null ? typed : null;
                // the types the file imports by the names it imports them as, which ShortenFullyQualifiedTypeReferences
                // doesn't do for the type argument of a call
                Set<String> shortened = new TreeSet<>();
                if (cast != null) {
                    cast = HamcrestRemainingMatchersToAssertJ.shortenImportedTypeNames(cast,
                            getCursor().firstEnclosingOrThrow(J.CompilationUnit.class), shortened);
                }
                if (witness != null) {
                    witness = HamcrestRemainingMatchersToAssertJ.shortenImportedTypeNames(witness,
                            getCursor().firstEnclosingOrThrow(J.CompilationUnit.class), shortened);
                }
                Expression reason = args.size() == 3 ? args.get(0) : null;
                String assertions = assertion ? "Assertions" : "Assumptions";
                // the assertions of an iterable take the iterable of a wildcard, which a requirement of the iterable's
                // own type doesn't accept, so assert the value as an object of its type
                boolean iterable = witness == null && (TypeUtils.isAssignableTo("java.lang.Iterable", actual.getType()) ||
                                                       TypeUtils.isAssignableTo("java.util.Iterator", actual.getType()));
                String entry = (assertion ? "assertThat" : "assumeThat") + (iterable ? "Object" : "");
                // only an entry of the iterable's kind is imported statically, since a Hamcrest assertThat that the
                // migration leaves may still be
                if (witness != null) {
                    entry = (assertion ? "assertThat" : "assumeThat") + "Object";
                }
                String code = (iterable ? "" : assertions + ".") + (witness == null ? "" : "<" + witness + ">") + entry +
                              "(" + (cast == null ? "" : "(" + cast + ") ") + "#{any()})" +
                              (reason == null || negated ? "" : ".as(#{any(String)})") + ".satisfies(#{any(java.util.function.Consumer)})";
                if (negated) {
                    // no matcher of Hamcrest is named so, so it is imported statically, as AssertJ's assertThat may not be
                    code = "assertThatExceptionOfType(AssertionError.class)" +
                           (reason == null ? "" : ".as(#{any(String)})") + ".isThrownBy(() -> " + code + ")";
                    maybeRemoveImport("org.hamcrest.Matchers.not");
                    maybeRemoveImport("org.hamcrest.CoreMatchers.not");
                    maybeRemoveImport("org.hamcrest.core.IsNot.not");
                }
                maybeRemoveImport("org.hamcrest.MatcherAssert");
                maybeRemoveImport("org.hamcrest.MatcherAssert.assertThat");
                maybeRemoveImport("org.junit.Assume");
                maybeRemoveImport("org.junit.Assume.assumeThat");
                maybeRemoveImport("org.hamcrest.Matchers.is");
                maybeRemoveImport("org.hamcrest.CoreMatchers.is");
                if (iterable) {
                    maybeAddImport("org.assertj.core.api." + assertions, entry, false);
                }
                if (!iterable) {
                    maybeAddImport("org.assertj.core.api." + assertions);
                }
                if (negated) {
                    maybeAddImport("org.assertj.core.api.Assertions", "assertThatExceptionOfType", false);
                }
                Object[] parameters = reason == null ? new Object[]{actual, requirement} :
                        negated ? new Object[]{reason, actual, requirement} : new Object[]{actual, reason, requirement};
                JavaTemplate.Builder template = JavaTemplate.builder(code)
                        .contextSensitive()
                        .javaParser(parserKnowing(typed == null ? null : actual.getType(), getCursor(), ctx));
                if (iterable) {
                    template = template.staticImports("org.assertj.core.api." + assertions + "." + entry);
                }
                if (!iterable) {
                    template = template.imports("org.assertj.core.api." + assertions);
                }
                if (negated) {
                    template = template.staticImports("org.assertj.core.api.Assertions.assertThatExceptionOfType");
                }
                if (!shortened.isEmpty()) {
                    template = template.imports(shortened.toArray(new String[0]));
                }
                J.MethodInvocation migrated = template
                        .build()
                        .apply(getCursor(), mi.getCoordinates().replace(), parameters);
                if (typed != null) {
                    doAfterVisit(ShortenFullyQualifiedTypeReferences.modifyOnly(migrated));
                }
                return migrated;
            }

            /**
             * Whether the matcher, as written before the migration, is one that migrates.
             */
            private boolean migratesMatcher(Expression matcher) {
                if (matcher instanceof J.NewClass) {
                    J.NewClass nc = (J.NewClass) matcher;
                    if (nc.getBody() != null) {
                        return test && AnonymousMatcher.of(nc) != null;
                    }
                    JavaType.FullyQualified type = TypeUtils.asFullyQualified(nc.getType());
                    return type != null && acc.migrates(type.getFullyQualifiedName());
                }
                if (matcher instanceof J.MethodInvocation) {
                    JavaType.Method type = ((J.MethodInvocation) matcher).getMethodType();
                    return type != null && isFactoryCall(type) && acc.migrates(key(type));
                }
                return false;
            }
        };
    }

    /**
     * The type to cast the actual value of an assertion or assumption to where it takes its type from the assertion,
     * as {@code null} and a generic method called without a type argument do, whose type Hamcrest's
     * {@code assertThat(actual, matcher)} infers from the matcher, where AssertJ's {@code assertThat(actual)} doesn't
     * see the requirement, or else {@code null}.
     */
    private static @Nullable String castOfActualValue(J.MethodInvocation method) {
        if (!(ASSERT_THAT.matches(method) || ASSUME_THAT.matches(method)) || method.getArguments().size() < 2) {
            return null;
        }
        Expression actual = method.getArguments().get(method.getArguments().size() - 2);
        while (actual instanceof J.Parentheses) {
            actual = (Expression) ((J.Parentheses<?>) actual).getTree();
        }
        if (actual instanceof J.Literal && ((J.Literal) actual).getType() == JavaType.Primitive.Null) {
            return "Object";
        }
        if (actual instanceof J.MethodInvocation && CastAmbiguousActualValue.typeComesFromTarget((J.MethodInvocation) actual)) {
            // unlike an assertion of AssertJ's own, which a wildcard type would choose another overload of, the
            // requirement takes the type the value has, wildcards and all
            String name = HamcrestRemainingMatchersToAssertJ.typeName(actual.getType());
            return name == null ? "Object" : name;
        }
        return null;
    }

    /**
     * Whether the actual value takes its type from the overload it is passed to, and a cast of it would be to
     * {@code Object}, which a requirement of the type the matcher matched doesn't accept.
     */
    private static boolean hasUncastableActualValue(J.MethodInvocation method) {
        return "Object".equals(castOfActualValue(method));
    }

    /**
     * The matcher, without the parentheses and Hamcrest's {@code is(..)} around it, which only describes it.
     */
    private static Expression unwrap(Expression matcher) {
        Expression e = matcher;
        while (true) {
            if (e instanceof J.Parentheses) {
                e = (Expression) ((J.Parentheses<?>) e).getTree();
            } else if (e instanceof J.MethodInvocation && (IS.matches(e) || MATCHERS_IS.matches(e))) {
                e = ((J.MethodInvocation) e).getArguments().get(0);
            } else {
                return e;
            }
        }
    }

    /**
     * Whether the expression is the matcher of an assertion or assumption, possibly inside Hamcrest's {@code is(..)},
     * or of an assertion inside Hamcrest's {@code not(..)}, which asserts that the requirement fails. AssertJ has no
     * assumption that a requirement fails.
     */
    private static boolean isMatcherOfAnAssertion(Cursor cursor) {
        return isMatcherOfAnAssertion(cursor, false);
    }

    private static boolean isMatcherOfAnAssertion(Cursor cursor, boolean negated) {
        Object child = cursor.getValue();
        Cursor parent = cursor.getParentTreeCursor();
        while (parent.getValue() instanceof J.Parentheses) {
            child = parent.getValue();
            parent = parent.getParentTreeCursor();
        }
        if (!(parent.getValue() instanceof J.MethodInvocation)) {
            return false;
        }
        J.MethodInvocation call = parent.getValue();
        List<Expression> args = call.getArguments();
        if (ASSERT_THAT.matches(call) || !negated && ASSUME_THAT.matches(call)) {
            return args.size() >= 2 && args.get(args.size() - 1) == child;
        }
        if (IS.matches(call) || MATCHERS_IS.matches(call)) {
            return isMatcherOfAnAssertion(parent, negated);
        }
        if (!negated && (NOT.matches(call) || MATCHERS_NOT.matches(call))) {
            return isMatcherOfAnAssertion(parent, true);
        }
        return false;
    }

    /**
     * The matcher that a returned {@code not(..)} negates, where it is a call or a class of a matcher rather than an
     * anonymous one, which becomes a lambda that can't be negated in place, or else {@code null}.
     */
    private static @Nullable Expression negatedRequirement(Expression returned) {
        Expression e = returned;
        while (e instanceof J.Parentheses) {
            e = (Expression) ((J.Parentheses<?>) e).getTree();
        }
        if (!(e instanceof J.MethodInvocation && (NOT.matches(e) || MATCHERS_NOT.matches(e)))) {
            return null;
        }
        Expression negated = ((J.MethodInvocation) e).getArguments().get(0);
        while (negated instanceof J.Parentheses) {
            negated = (Expression) ((J.Parentheses<?>) negated).getTree();
        }
        return negated instanceof J.MethodInvocation ||
               negated instanceof J.NewClass && ((J.NewClass) negated).getBody() == null ? negated : null;
    }

    /**
     * The matcher that Hamcrest's {@code not(..)} negates, without the parentheses and {@code is(..)} around it, or
     * else {@code null}.
     */
    private static @Nullable Expression negated(Expression matcher) {
        Expression e = unwrap(matcher);
        return e instanceof J.MethodInvocation && (NOT.matches(e) || MATCHERS_NOT.matches(e)) ?
                unwrap(((J.MethodInvocation) e).getArguments().get(0)) : null;
    }

    /**
     * Whether the expression is passed to a class or method of the project where it takes a matcher.
     */
    private static boolean isMatcherPassedToAMatcher(Cursor cursor) {
        return matcherPassedTo(cursor) != null;
    }

    /**
     * The class or method of the project, by its key, that the expression is passed to where it takes a matcher, or
     * {@code null} where it isn't.
     */
    static @Nullable String matcherPassedTo(Cursor cursor) {
        Object child = cursor.getValue();
        Cursor parent = cursor.getParentTreeCursor();
        while (parent.getValue() instanceof J.Parentheses) {
            child = parent.getValue();
            parent = parent.getParentTreeCursor();
        }
        JavaType.Method type;
        List<Expression> args;
        if (parent.getValue() instanceof J.MethodInvocation) {
            type = ((J.MethodInvocation) parent.getValue()).getMethodType();
            args = ((J.MethodInvocation) parent.getValue()).getArguments();
        } else if (parent.getValue() instanceof J.NewClass) {
            type = ((J.NewClass) parent.getValue()).getConstructorType();
            args = ((J.NewClass) parent.getValue()).getArguments();
        } else {
            return null;
        }
        if (type == null || isOfHamcrest(type.getDeclaringType())) {
            return null;
        }
        int i = args.indexOf(child);
        if (i < 0 || !MatchersOfMatchers.isMatcherType(MatchersOfMatchers.parameterType(type, i))) {
            return null;
        }
        return "<constructor>".equals(type.getName()) ? type.getDeclaringType().getFullyQualifiedName() : key(type);
    }

    /**
     * The classes of matchers and the methods that create matchers that the cursor is in, by their keys, whose
     * variables of matchers become requirements with them.
     */
    private static Set<String> enclosingMatchers(Cursor cursor) {
        Set<String> scopes = new HashSet<>();
        for (Cursor c = cursor; c != null; c = c.getParent()) {
            Object value = c.getValue();
            if (value instanceof J.ClassDeclaration && ((J.ClassDeclaration) value).getType() != null &&
                isOwnMatcher(((J.ClassDeclaration) value).getType())) {
                scopes.add(((J.ClassDeclaration) value).getType().getFullyQualifiedName());
            } else if (value instanceof J.MethodDeclaration && !((J.MethodDeclaration) value).isConstructor() &&
                       ((J.MethodDeclaration) value).getMethodType() != null &&
                       isFactoryCall(((J.MethodDeclaration) value).getMethodType())) {
                //noinspection DataFlowIssue
                scopes.add(key(((J.MethodDeclaration) value).getMethodType()));
            }
        }
        return scopes;
    }

    /**
     * The method that the expression is the value returned by, outside any lambda or class nested in the method.
     */
    private static J.@Nullable MethodDeclaration returningMethod(Cursor cursor) {
        Cursor parent = cursor.getParentTreeCursor();
        while (parent.getValue() instanceof J.Parentheses) {
            parent = parent.getParentTreeCursor();
        }
        // a call or a class of the matcher that the returned `not(..)` negates
        if (parent.getValue() instanceof J.MethodInvocation && (NOT.matches(parent.<J.MethodInvocation>getValue()) ||
                                                              MATCHERS_NOT.matches(parent.<J.MethodInvocation>getValue())) &&
            !(cursor.getValue() instanceof J.NewClass && cursor.<J.NewClass>getValue().getBody() != null)) {
            parent = parent.getParentTreeCursor();
            while (parent.getValue() instanceof J.Parentheses) {
                parent = parent.getParentTreeCursor();
            }
        }
        if (!(parent.getValue() instanceof J.Return)) {
            return null;
        }
        for (Cursor c = parent.getParentTreeCursor(); c != null; c = c.getParent()) {
            Object value = c.getValue();
            if (value instanceof J.MethodDeclaration) {
                return (J.MethodDeclaration) value;
            }
            if (value instanceof J.Lambda || value instanceof J.NewClass || value instanceof J.ClassDeclaration) {
                return null;
            }
        }
        return null;
    }

    /**
     * The classes and methods whose matchers the method returns, or {@code null} where it returns a matcher of
     * another kind, or creates one that can't become a requirement.
     */
    private static @Nullable Set<String> returnedMatchers(J.MethodDeclaration method) {
        if (method.getBody() == null) {
            return null;
        }
        Set<String> returned = new HashSet<>();
        boolean[] other = {false};
        new JavaIsoVisitor<Integer>() {
            @Override
            public J.Return visitReturn(J.Return ret, Integer p) {
                Expression e = ret.getExpression() == null ? null : unwrap(ret.getExpression());
                Expression negated = ret.getExpression() == null ? null : negatedRequirement(ret.getExpression());
                if (negated != null) {
                    // the method returns a requirement that the requirement fails
                    e = negated;
                } else if (e != null && negated(e) != null) {
                    other[0] = true;
                    return ret;
                }
                if (e instanceof J.NewClass && ((J.NewClass) e).getBody() != null) {
                    if (AnonymousMatcher.of((J.NewClass) e) == null) {
                        other[0] = true;
                    }
                } else if (e instanceof J.NewClass && TypeUtils.asFullyQualified(e.getType()) != null &&
                           isOwnMatcher(TypeUtils.asFullyQualified(e.getType()))) {
                    //noinspection DataFlowIssue
                    returned.add(TypeUtils.asFullyQualified(e.getType()).getFullyQualifiedName());
                } else if (e instanceof J.MethodInvocation && ((J.MethodInvocation) e).getMethodType() != null &&
                           isFactoryCall(((J.MethodInvocation) e).getMethodType())) {
                    //noinspection DataFlowIssue
                    returned.add(key(((J.MethodInvocation) e).getMethodType()));
                } else {
                    other[0] = true;
                }
                return ret;
            }

            @Override
            public J.Lambda visitLambda(J.Lambda lambda, Integer p) {
                return lambda;
            }

            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, Integer p) {
                return classDecl;
            }

            @Override
            public J.NewClass visitNewClass(J.NewClass newClass, Integer p) {
                // a return statement in the body of an anonymous class is that class's
                return newClass;
            }
        }.visit(method.getBody(), 0);
        return other[0] ? null : returned;
    }

    private static boolean isFactoryCall(JavaType.Method type) {
        return !isOfHamcrest(type.getDeclaringType()) && MatchersOfMatchers.declaresMatcher(type);
    }

    private static boolean isOwnMatcher(JavaType.FullyQualified type) {
        return TypeUtils.isAssignableTo(MATCHER, type) && !isOfHamcrest(type);
    }

    private static boolean isOfHamcrest(JavaType.FullyQualified type) {
        return type.getFullyQualifiedName().startsWith("org.hamcrest.");
    }

    private static boolean isOfHamcrestType(TypeTree typeTree) {
        JavaType.FullyQualified type = TypeUtils.asFullyQualified(typeTree.getType());
        return type != null && isOfHamcrest(type);
    }

    /**
     * A method that creates matchers, by its class, name and number of parameters, since a call to a generic method has
     * the types of its arguments where the declaration has type variables. Overloads of as many parameters share a key,
     * so that what blocks one blocks the others.
     */
    static String key(JavaType.Method type) {
        return type.getDeclaringType().getFullyQualifiedName() + "#" + type.getName() + "/" + type.getParameterTypes().size();
    }

    /**
     * The classes, outside {@code java.lang}, that a type as written names, which a template that copies it imports.
     */
    private static String[] typesNamed(@Nullable J tree) {
        Set<String> names = new TreeSet<>();
        if (tree != null) {
            new JavaIsoVisitor<Set<String>>() {
                @Override
                public J.Identifier visitIdentifier(J.Identifier identifier, Set<String> found) {
                    JavaType.FullyQualified type = TypeUtils.asFullyQualified(identifier.getType());
                    if (type != null && !(identifier.getType() instanceof JavaType.GenericTypeVariable) &&
                        !type.getFullyQualifiedName().startsWith("java.lang.") && type.getOwningClass() == null) {
                        found.add(type.getFullyQualifiedName());
                    }
                    return identifier;
                }
            }.visit(tree, names);
        }
        return names.toArray(new String[0]);
    }

    private static boolean isTest(SourceFile sourceFile) {
        return !sourceFile.getMarkers().findFirst(JavaSourceSet.class)
                .filter(sourceSet -> "main".equals(sourceSet.getName()))
                .isPresent();
    }

    /**
     * {@code Consumer<T>} in place of a Hamcrest type such as {@code Matcher<T>}.
     */
    private static TypeTree toConsumer(TypeTree typeTree) {
        J.Identifier consumer = new J.Identifier(Tree.randomId(), Space.EMPTY, Markers.EMPTY, emptyList(), "Consumer",
                JavaType.ShallowClass.build(CONSUMER), null);
        if (typeTree instanceof J.ParameterizedType) {
            J.ParameterizedType parameterized = (J.ParameterizedType) typeTree;
            J.ParameterizedType p = parameterized.withClazz(consumer.withPrefix(parameterized.getClazz().getPrefix()));
            // a matcher of `? extends T` matches a T, where a consumer of `? extends T` accepts nothing
            p = p.withTypeParameters(ListUtils.map(p.getTypeParameters(), t -> {
                if (t instanceof J.Wildcard && ((J.Wildcard) t).getBound() == J.Wildcard.Bound.Extends &&
                    ((J.Wildcard) t).getBoundedType() != null) {
                    //noinspection DataFlowIssue
                    return ((J.Wildcard) t).getBoundedType().withPrefix(t.getPrefix());
                }
                return t;
            }));
            if (parameterized.getType() instanceof JavaType.Parameterized) {
                JavaType.Parameterized type = ((JavaType.Parameterized) parameterized.getType()).withType(JavaType.ShallowClass.build(CONSUMER));
                p = p.withType(type.withTypeParameters(ListUtils.map(type.getTypeParameters(), t ->
                        t instanceof JavaType.GenericTypeVariable && "?".equals(((JavaType.GenericTypeVariable) t).getName()) &&
                        ((JavaType.GenericTypeVariable) t).getVariance() == JavaType.GenericTypeVariable.Variance.COVARIANT &&
                        ((JavaType.GenericTypeVariable) t).getBounds().size() == 1 ?
                                ((JavaType.GenericTypeVariable) t).getBounds().get(0) : t)));
            }
            return p;
        }
        return consumer.withPrefix(typeTree.getPrefix());
    }

    /**
     * The text of the description of a matcher: what its {@code describeTo(..)} appends, where that is a chain of
     * {@code appendText(..)} and {@code appendValue(..)}, or else its name, or {@code null} where it has none.
     */
    static @Nullable String description(J.@Nullable MethodDeclaration describeTo, @Nullable String name, Cursor cursor) {
        if (describeTo != null && describeTo.getBody() != null && describeTo.getBody().getStatements().size() == 1 &&
            describeTo.getParameters().get(0) instanceof J.VariableDeclarations &&
            describeTo.getBody().getStatements().get(0) instanceof J.MethodInvocation) {
            String parameter = ((J.VariableDeclarations) describeTo.getParameters().get(0)).getVariables().get(0).getSimpleName();
            Deque<String> parts = new ArrayDeque<>();
            Expression e = (Expression) describeTo.getBody().getStatements().get(0);
            while (e instanceof J.MethodInvocation) {
                J.MethodInvocation call = (J.MethodInvocation) e;
                if (!("appendText".equals(call.getSimpleName()) || "appendValue".equals(call.getSimpleName())) ||
                    call.getArguments().size() != 1) {
                    return quoted(name);
                }
                parts.addFirst(call.getArguments().get(0).printTrimmed(cursor));
                e = call.getSelect();
            }
            if (e instanceof J.Identifier && parameter.equals(((J.Identifier) e).getSimpleName()) && !parts.isEmpty()) {
                String joined = String.join(" + ", parts);
                return parts.getFirst().startsWith("\"") ? joined : "\"\" + " + joined;
            }
        }
        return quoted(name);
    }

    private static @Nullable String quoted(@Nullable String name) {
        return name == null ? null : "\"" + name + "\"";
    }

    /**
     * The names of the parameters and local variables of the method that the cursor is in, which a lambda there can't
     * declare again.
     */
    static Set<String> namesInScope(Cursor cursor) {
        Set<String> names = new HashSet<>();
        J.MethodDeclaration method = cursor.firstEnclosing(J.MethodDeclaration.class);
        if (method != null) {
            new JavaIsoVisitor<Set<String>>() {
                @Override
                public J.VariableDeclarations.NamedVariable visitVariable(J.VariableDeclarations.NamedVariable variable, Set<String> found) {
                    found.add(variable.getSimpleName());
                    return super.visitVariable(variable, found);
                }

                @Override
                public J.NewClass visitNewClass(J.NewClass newClass, Set<String> found) {
                    // what the body of an anonymous class declares is its own
                    return newClass.withBody(null);
                }
            }.visit(method, names);
        }
        return names;
    }

    private static boolean refersToHamcrest(J tree) {
        return new JavaIsoVisitor<Set<Boolean>>() {
            @Override
            public J.Identifier visitIdentifier(J.Identifier identifier, Set<Boolean> found) {
                JavaType.FullyQualified type = TypeUtils.asFullyQualified(identifier.getType());
                if (type != null && isOfHamcrest(type)) {
                    found.add(true);
                }
                return super.visitIdentifier(identifier, found);
            }

            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, Set<Boolean> found) {
                if (method.getMethodType() != null && isOfHamcrest(method.getMethodType().getDeclaringType())) {
                    found.add(true);
                }
                return super.visitMethodInvocation(method, found);
            }

            @Override
            public J.NewClass visitNewClass(J.NewClass newClass, Set<Boolean> found) {
                // an anonymous matcher passed to a matcher of the project becomes a requirement with it
                if (newClass.getBody() != null && matcherPassedTo(getCursor()) != null &&
                    AnonymousMatcher.of(newClass) != null) {
                    return newClass;
                }
                return super.visitNewClass(newClass, found);
            }

            @Override
            public J.MemberReference visitMemberReference(J.MemberReference memberRef, Set<Boolean> found) {
                if (memberRef.getMethodType() != null && isOfHamcrest(memberRef.getMethodType().getDeclaringType())) {
                    found.add(true);
                }
                return super.visitMemberReference(memberRef, found);
            }

            @Override
            public J.Lambda visitLambda(J.Lambda lambda, Set<Boolean> found) {
                // the rest of the migration rewrites the assertion of a requirement made of a Hamcrest matcher
                if (lambda.getBody() instanceof J.MethodInvocation &&
                    ASSERT_THAT.matches((J.MethodInvocation) lambda.getBody())) {
                    return lambda;
                }
                return super.visitLambda(lambda, found);
            }

            @Override
            public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, Set<Boolean> found) {
                // a method that creates matchers becomes one that creates requirements
                if (method.getMethodType() != null && TypeUtils.isAssignableTo(MATCHER, method.getMethodType().getReturnType())) {
                    return super.visitMethodDeclaration(method.withReturnTypeExpression(null), found);
                }
                return super.visitMethodDeclaration(method, found);
            }
        }.reduce(tree, new HashSet<>()).contains(true);
    }

    private static boolean refersToItself(J tree) {
        return new JavaIsoVisitor<Set<Boolean>>() {
            @Override
            public J.Identifier visitIdentifier(J.Identifier identifier, Set<Boolean> found) {
                if ("this".equals(identifier.getSimpleName()) || "super".equals(identifier.getSimpleName())) {
                    found.add(true);
                }
                return super.visitIdentifier(identifier, found);
            }

            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, Set<Boolean> found) {
                if (method.getSelect() == null && (DESCRIBING.contains(method.getSimpleName()) ||
                                                   BASES.containsValue(method.getSimpleName()))) {
                    found.add(true);
                }
                return super.visitMethodInvocation(method, found);
            }
        }.reduce(tree, new HashSet<>()).contains(true);
    }

    /**
     * The type that a matcher's superclass matches, as written, such as {@code Date} of {@code TypeSafeMatcher<Date>},
     * or {@code Object} where the superclass has no type argument.
     */
    private static @Nullable String matchedType(TypeTree superclass, Cursor cursor) {
        if (superclass instanceof J.ParameterizedType) {
            List<Expression> parameters = ((J.ParameterizedType) superclass).getTypeParameters();
            if (parameters == null || parameters.size() != 1 || parameters.get(0) instanceof J.Empty) {
                return null;
            }
            return parameters.get(0).printTrimmed(cursor);
        }
        return "Object";
    }

    /**
     * The type that a matcher of the type matches, {@code Date} of {@code TypeSafeMatcher<Date>}, or {@code null}.
     */
    private static @Nullable JavaType matchedType(@Nullable JavaType matcher) {
        JavaType.Parameterized parameterized = TypeUtils.asParameterized(matcher);
        return parameterized == null || parameterized.getTypeParameters().size() != 1 ? null :
                parameterized.getTypeParameters().get(0);
    }

    /**
     * The parser of a template that writes a requirement of the type, which knows the project's types the type names
     * as stubs, since the template's parser otherwise doesn't, and Hamcrest's, which a lambda that asserts a matcher
     * of Hamcrest the requirement passes on still names.
     */
    private static JavaParser.Builder<?, ?> parserKnowing(@Nullable JavaType type, Cursor cursor, ExecutionContext ctx) {
        JavaParser.Builder<?, ?> parser = JavaParser.fromJavaVersion().classpathFromResources(ctx, "assertj-core-3", "hamcrest-3");
        String[] stubs = HamcrestRemainingMatchersToAssertJ.stubsOf(type, cursor.firstEnclosingOrThrow(J.CompilationUnit.class));
        return stubs.length == 0 ? parser : parser.dependsOn(stubs);
    }

    /**
     * A class of the project that extends one of Hamcrest's matchers directly.
     */
    static final class MatcherClass {
        final String base;
        final String matching;

        private MatcherClass(String base, String matching) {
            this.base = base;
            this.matching = matching;
        }

        static @Nullable MatcherClass of(J.ClassDeclaration cd) {
            if (cd.getKind() != J.ClassDeclaration.Kind.Type.Class || cd.getExtends() == null) {
                return null;
            }
            JavaType.FullyQualified superType = TypeUtils.asFullyQualified(cd.getExtends().getType());
            if (superType == null || !BASES.containsKey(superType.getFullyQualifiedName())) {
                return null;
            }
            String matching = BASES.get(superType.getFullyQualifiedName());
            boolean diagnosing = "org.hamcrest.TypeSafeDiagnosingMatcher".equals(superType.getFullyQualifiedName());
            J.MethodDeclaration matches = null;
            for (Statement s : cd.getBody().getStatements()) {
                if (s instanceof J.MethodDeclaration) {
                    J.MethodDeclaration md = (J.MethodDeclaration) s;
                    if ("accept".equals(md.getSimpleName())) {
                        return null;
                    }
                    if (matching.equals(md.getSimpleName()) && md.getParameters().size() == (diagnosing ? 2 : 1)) {
                        matches = md;
                    }
                }
            }
            if (matches == null || matches.getBody() == null) {
                return null;
            }
            MatcherClass matcher = new MatcherClass(superType.getFullyQualifiedName(), matching);
            J.ClassDeclaration converted = MatchersOfMatchers.assumingAllConvert(matcher.withoutHamcrest(cd));
            return refersToHamcrest(converted.getBody()) ? null : matcher;
        }

        /**
         * The class without the methods that describe, without what {@code matchesSafely(..)} of a
         * {@code TypeSafeDiagnosingMatcher} appends to the description of a mismatch, and without the call to the
         * constructor of its superclass.
         */
        J.ClassDeclaration withoutHamcrest(J.ClassDeclaration cd) {
            J.Block body = cd.getBody().withStatements(ListUtils.map(cd.getBody().getStatements(), s -> {
                if (s instanceof J.MethodDeclaration) {
                    J.MethodDeclaration md = (J.MethodDeclaration) s;
                    if (DESCRIBING.contains(md.getSimpleName())) {
                        return null;
                    }
                    if (md.isConstructor() && md.getBody() != null) {
                        return md.withBody(md.getBody().withStatements(ListUtils.map(md.getBody().getStatements(),
                                st -> st instanceof J.MethodInvocation && "super".equals(((J.MethodInvocation) st).getSimpleName()) ? null : st)));
                    }
                    if (matching.equals(md.getSimpleName())) {
                        J.MethodDeclaration m = withoutOverride(md);
                        if (m.getParameters().size() == 2 && m.getParameters().get(1) instanceof J.VariableDeclarations) {
                            String mismatch = ((J.VariableDeclarations) m.getParameters().get(1)).getVariables().get(0).getSimpleName();
                            m = m.withParameters(m.getParameters().subList(0, 1));
                            m = (J.MethodDeclaration) new JavaIsoVisitor<Integer>() {
                                @Override
                                public J.Block visitBlock(J.Block block, Integer p) {
                                    J.Block b = super.visitBlock(block, p);
                                    return b.withStatements(ListUtils.map(b.getStatements(),
                                            st -> describesMismatch(st, mismatch) ? null : st));
                                }
                            }.visitNonNull(m, 0);
                        }
                        return m;
                    }
                }
                return s;
            }));
            return cd.withBody(body);
        }

        /**
         * The method without {@code @Override}, since it no longer overrides, with what followed the annotation where
         * the annotation was.
         */
        private static J.MethodDeclaration withoutOverride(J.MethodDeclaration md) {
            List<J.Annotation> annotations = md.getLeadingAnnotations();
            int index = -1;
            for (int i = 0; i < annotations.size(); i++) {
                if ("Override".equals(annotations.get(i).getSimpleName())) {
                    index = i;
                }
            }
            if (index < 0) {
                return md;
            }
            List<J.Annotation> remaining = new ArrayList<>(annotations);
            J.Annotation removed = remaining.remove(index);
            if (index < remaining.size()) {
                remaining.set(index, remaining.get(index).withPrefix(removed.getPrefix()));
                return md.withLeadingAnnotations(remaining);
            }
            J.MethodDeclaration m = md.withLeadingAnnotations(remaining);
            Space prefix = index == 0 ? Space.EMPTY : removed.getPrefix();
            if (!m.getModifiers().isEmpty()) {
                return m.withModifiers(ListUtils.mapFirst(m.getModifiers(), mod -> mod.withPrefix(prefix)));
            }
            if (m.getTypeParameters() != null) {
                return m;
            }
            //noinspection DataFlowIssue
            return m.withReturnTypeExpression(m.getReturnTypeExpression().withPrefix(prefix));
        }

        private static boolean describesMismatch(Statement statement, String mismatch) {
            Expression e = statement instanceof J.MethodInvocation ? (Expression) statement : null;
            while (e instanceof J.MethodInvocation) {
                e = ((J.MethodInvocation) e).getSelect();
            }
            return e instanceof J.Identifier && mismatch.equals(((J.Identifier) e).getSimpleName());
        }

        J.ClassDeclaration toRequirement(J.ClassDeclaration original, Cursor cursor, ExecutionContext ctx,
                                         JavaVisitor<ExecutionContext> visitor) {
            //noinspection DataFlowIssue
            String type = matchedType(original.getExtends(), cursor);
            J.MethodDeclaration describeTo = null;
            for (Statement s : original.getBody().getStatements()) {
                if (s instanceof J.MethodDeclaration && "describeTo".equals(((J.MethodDeclaration) s).getSimpleName())) {
                    describeTo = (J.MethodDeclaration) s;
                }
            }
            String description = description(describeTo, original.getSimpleName(), cursor);
            J.ClassDeclaration cd = withoutHamcrest(original);
            //noinspection DataFlowIssue
            JLeftPadded<TypeTree> extendsClause = cd.getPadding().getExtends();
            //noinspection DataFlowIssue
            TypeTree consumer = toConsumer(extendsClause.getElement());
            JContainer<TypeTree> implementsClause = cd.getPadding().getImplements();
            if (implementsClause == null) {
                implementsClause = JContainer.build(extendsClause.getBefore(),
                        Collections.singletonList(JRightPadded.build(consumer)), Markers.EMPTY);
            } else {
                implementsClause = implementsClause.getPadding().withElements(ListUtils.concat(
                        implementsClause.getPadding().getElements(), JRightPadded.build(consumer.withPrefix(Space.SINGLE_SPACE))));
            }
            cd = cd.getPadding().withImplements(implementsClause).withExtends(null);
            List<String> imports = new ArrayList<>(asList(typesNamed(original.getExtends())));
            imports.add("org.assertj.core.api.Assertions");
            cd = JavaTemplate.builder("@Override\npublic void accept(" + type + " actual) {\n" +
                                      "    Assertions.assertThat(" + matching + "(actual)).as(" + description + ").isTrue();\n}")
                    .contextSensitive()
                    .javaParser(parserKnowing(matchedType(original.getExtends().getType()), cursor, ctx))
                    .imports(imports.toArray(new String[0]))
                    .build()
                    .apply(new Cursor(cursor.getParentOrThrow(), cd), cd.getBody().getCoordinates().lastStatement());
            visitor.maybeAddImport(CONSUMER);
            visitor.maybeAddImport("org.assertj.core.api.Assertions");
            for (String hamcrest : asList(base, "org.hamcrest.Description", MATCHER, "org.hamcrest.Factory")) {
                visitor.maybeRemoveImport(hamcrest);
            }
            return cd;
        }
    }

    /**
     * An anonymous subclass of one of Hamcrest's matchers that only matches and describes.
     */
    static final class AnonymousMatcher {
        final J.MethodDeclaration matches;
        final J.@Nullable MethodDeclaration describeTo;
        final String base;

        private AnonymousMatcher(J.MethodDeclaration matches, J.@Nullable MethodDeclaration describeTo, String base) {
            this.matches = matches;
            this.describeTo = describeTo;
            this.base = base;
        }

        static @Nullable AnonymousMatcher of(J.NewClass nc) {
            JavaType.FullyQualified type = TypeUtils.asFullyQualified(nc.getClazz() == null ? null : nc.getClazz().getType());
            if (nc.getBody() == null || type == null || !BASES.containsKey(type.getFullyQualifiedName()) ||
                "org.hamcrest.TypeSafeDiagnosingMatcher".equals(type.getFullyQualifiedName())) {
                return null;
            }
            String matching = BASES.get(type.getFullyQualifiedName());
            J.MethodDeclaration matches = null;
            J.MethodDeclaration describeTo = null;
            for (Statement s : nc.getBody().getStatements()) {
                if (!(s instanceof J.MethodDeclaration)) {
                    return null;
                }
                J.MethodDeclaration md = (J.MethodDeclaration) s;
                if (matching.equals(md.getSimpleName()) && md.getParameters().size() == 1 && md.getBody() != null) {
                    matches = md;
                } else if ("describeTo".equals(md.getSimpleName())) {
                    describeTo = md;
                } else if (!DESCRIBING.contains(md.getSimpleName())) {
                    return null;
                }
            }
            if (matches == null || refersToHamcrest(MatchersOfMatchers.assumingAllConvert(matches)) ||
                refersToItself(matches.getBody()) ||
                !(matches.getParameters().get(0) instanceof J.VariableDeclarations)) {
                return null;
            }
            //noinspection DataFlowIssue
            boolean condition = matches.getBody().getStatements().size() == 1 &&
                                matches.getBody().getStatements().get(0) instanceof J.Return;
            if (!condition && !(nc.getClazz() instanceof J.ParameterizedType &&
                                ((J.ParameterizedType) nc.getClazz()).getTypeParameters() != null &&
                                ((J.ParameterizedType) nc.getClazz()).getTypeParameters().size() == 1 &&
                                !(((J.ParameterizedType) nc.getClazz()).getTypeParameters().get(0) instanceof J.Empty))) {
                // the class that takes its place needs the type it matches
                return null;
            }
            return new AnonymousMatcher(matches, describeTo, type.getFullyQualifiedName());
        }

        J toRequirement(J.NewClass nc, Cursor cursor, ExecutionContext ctx, JavaVisitor<ExecutionContext> visitor) {
            String description;
            if (base.endsWith("CustomMatcher") || base.endsWith("CustomTypeSafeMatcher")) {
                description = nc.getArguments().isEmpty() || nc.getArguments().get(0) instanceof J.Empty ? null :
                        nc.getArguments().get(0).printTrimmed(cursor);
            } else {
                description = HamcrestOwnMatchersToAssertJ.description(describeTo, null, cursor);
            }
            String as = description == null ? "" : ".as(" + description + ")";
            J.VariableDeclarations parameter = (J.VariableDeclarations) matches.getParameters().get(0);
            String name = parameter.getVariables().get(0).getSimpleName();
            //noinspection DataFlowIssue
            List<Statement> statements = matches.getBody().getStatements();
            String code;
            String[] named;
            if (statements.size() == 1 && statements.get(0) instanceof J.Return &&
                ((J.Return) statements.get(0)).getExpression() != null) {
                //noinspection DataFlowIssue
                Expression returned = ((J.Return) statements.get(0)).getExpression();
                // unlike the method of a class, a lambda can't declare a name its method declares already
                Set<String> taken = namesInScope(cursor);
                if (taken.contains(name)) {
                    String original = name;
                    JavaType.Method owner = matches.getMethodType();
                    String free = "actual";
                    for (int i = 2; taken.contains(free); i++) {
                        free = "actual" + i;
                    }
                    String renamed = free;
                    name = renamed;
                    returned = (Expression) new JavaIsoVisitor<Integer>() {
                        @Override
                        public J.Identifier visitIdentifier(J.Identifier identifier, Integer p) {
                            J.Identifier id = super.visitIdentifier(identifier, p);
                            if (original.equals(id.getSimpleName()) && id.getFieldType() != null &&
                                TypeUtils.isOfType(id.getFieldType().getOwner(), owner)) {
                                return id.withSimpleName(renamed).withFieldType(id.getFieldType().withName(renamed));
                            }
                            return id;
                        }
                    }.visitNonNull(returned, 0);
                }
                String condition = returned.printTrimmed(cursor);
                //noinspection DataFlowIssue
                String type = matchedType(nc.getClazz(), cursor);
                named = typesNamed(nc.getClazz());
                if (type == null) {
                    type = parameter.getTypeExpression() == null ? "Object" : parameter.getTypeExpression().printTrimmed(cursor);
                    named = typesNamed(parameter.getTypeExpression());
                }
                code = "(" + type + " " + name + ") -> Assertions.assertThat(" + condition + ")" + as + ".isTrue()";
            } else {
                //noinspection DataFlowIssue
                String type = matchedType(nc.getClazz(), cursor);
                if (type == null) {
                    return nc;
                }
                named = typesNamed(nc.getClazz());
                code = "new Consumer<" + type + ">() {\n" +
                       "    @Override\n" +
                       "    public void accept(" + type + " " + name + ") {\n" +
                       "        Assertions.assertThat(matches(" + name + "))" + as + ".isTrue();\n" +
                       "    }\n\n" +
                       "    private boolean matches(" + parameter.printTrimmed(cursor) + ") " +
                       matches.getBody().printTrimmed(cursor) + "\n}";
                visitor.maybeAddImport(CONSUMER);
            }
            visitor.maybeAddImport("org.assertj.core.api.Assertions");
            for (String n : named) {
                visitor.maybeAddImport(n);
            }
            for (String hamcrest : asList(base, "org.hamcrest.Description")) {
                visitor.maybeRemoveImport(hamcrest);
            }
            List<String> imports = new ArrayList<>(asList(named));
            imports.add("org.assertj.core.api.Assertions");
            imports.add(CONSUMER);
            J requirement = JavaTemplate.builder(code)
                    .contextSensitive()
                    .javaParser(parserKnowing(nc.getClazz() == null ? null : matchedType(nc.getClazz().getType()), cursor, ctx))
                    .imports(imports.toArray(new String[0]))
                    .build()
                    .apply(cursor, nc.getCoordinates().replace());
            return requirement;
        }
    }
}
