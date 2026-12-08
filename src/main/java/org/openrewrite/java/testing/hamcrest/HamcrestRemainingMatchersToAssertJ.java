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
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.StringUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.ShortenFullyQualifiedTypeReferences;
import org.openrewrite.java.UseStaticImport;
import org.openrewrite.java.marker.JavaProject;
import org.openrewrite.java.marker.JavaSourceSet;
import org.openrewrite.java.marker.JavaVersion;
import org.openrewrite.java.trait.Scope;
import org.openrewrite.java.tree.*;
import org.openrewrite.marker.Marker;
import org.openrewrite.marker.Markers;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static java.util.Collections.*;
import static org.openrewrite.java.testing.hamcrest.HamcrestAdapterSource.*;

/**
 * Migrates the Hamcrest matchers that the other recipes of {@code MigrateHamcrestToAssertJ} leave behind, so that no
 * Hamcrest is left once the migration has run.
 * <p>
 * Each step rewrites the outermost matcher of an assertion or assumption. A matcher nested in it becomes a Hamcrest
 * assertion of its own inside a lambda, which the migration rewrites in a later cycle, so that the most specific
 * AssertJ assertion is chosen at every level. Where AssertJ has no counterpart, the assertion calls an adapter in a
 * {@code HamcrestAdapters} class that this recipe generates once per source set, holding only the adapters that the
 * source set needs.
 */
public class HamcrestRemainingMatchersToAssertJ extends ScanningRecipe<HamcrestRemainingMatchersToAssertJ.Accumulator> {

    private static final MethodMatcher ASSERT_THAT = new MethodMatcher("org.hamcrest.MatcherAssert assertThat(..)");
    private static final MethodMatcher MATCHER_ASSUME_THAT = new MethodMatcher("org.hamcrest.junit.MatcherAssume assumeThat(..)");
    private static final MethodMatcher JUNIT_ASSUME_THAT = new MethodMatcher("org.junit.Assume assumeThat(..)");
    /**
     * The assertions that recipes ahead of this one in the migration move to {@code MatcherAssert.assertThat(..)}.
     */
    private static final MethodMatcher JUNIT_ASSERT_THAT = new MethodMatcher("org.junit.Assert assertThat(..)");
    private static final MethodMatcher HAMCREST_JUNIT_ASSERT_THAT = new MethodMatcher("org.hamcrest.junit.MatcherAssert assertThat(..)");

    /**
     * The expectations of Spring's MockMvc that take a Hamcrest matcher.
     */
    private static final String RESULT_MATCHERS = "org.springframework.test.web.servlet.result.";
    private static final MethodMatcher MOCK_MVC_JSON_PATH_MATCHER = new MethodMatcher(RESULT_MATCHERS + "MockMvcResultMatchers jsonPath(String, org.hamcrest.Matcher)");
    private static final MethodMatcher MOCK_MVC_JSON_PATH = new MethodMatcher(RESULT_MATCHERS + "MockMvcResultMatchers jsonPath(String, ..)");
    private static final MethodMatcher JSON_PATH_VALUE_MATCHER = new MethodMatcher(RESULT_MATCHERS + "JsonPathResultMatchers value(org.hamcrest.Matcher)");
    private static final MethodMatcher HEADER_STRING_MATCHER = new MethodMatcher(RESULT_MATCHERS + "HeaderResultMatchers string(String, org.hamcrest.Matcher)");
    private static final MethodMatcher CONTENT_STRING_MATCHER = new MethodMatcher(RESULT_MATCHERS + "ContentResultMatchers string(org.hamcrest.Matcher)");

    /**
     * Mockito's {@code argThat(..)} that takes a Hamcrest matcher, and its forms for primitives such as {@code intThat(..)}.
     */
    private static final MethodMatcher MOCKITO_HAMCREST = new MethodMatcher("org.mockito.hamcrest.MockitoHamcrest *That(org.hamcrest.Matcher)");
    private static final String ARGUMENT_MATCHERS = "org.mockito.ArgumentMatchers";

    /**
     * The matchers inside {@code not(..)} that {@code HamcrestNotMatcherToAssertJ} turns into a negated assertion,
     * provided they take no matcher of their own.
     */
    private static final Set<String> NEGATABLE = new HashSet<>(Arrays.asList(
            "anEmptyMap", "blankString", "containsString", "containsStringIgnoringCase", "empty", "emptyOrNullString",
            "emptyString", "endsWith", "equalTo", "equalToIgnoringCase", "equalToIgnoringWhiteSpace", "hasEntry",
            "hasItem", "hasItems", "hasKey", "hasToString", "hasValue", "in", "instanceOf", "isA",
            "isEmptyOrNullString", "isIn", "matchesPattern", "matchesRegex", "nullValue", "sameInstance", "startsWith"));

    /**
     * The source files that imported Hamcrest in this run, which the migration statically imports AssertJ's
     * {@code assertThat} in.
     */
    private static final String MIGRATED_FILES = HamcrestRemainingMatchersToAssertJ.class.getName() + ".migratedFiles";

    // qualified by its type, which an import brings in, since AssertJ's `assertThat` is imported statically too, and
    // not by its package, which a variable named `org` would hide
    private static final String HAMCREST_ASSERT_THAT = "MatcherAssert.assertThat(";

    private static final Set<String> SIZE_MATCHERS = new HashSet<>(Arrays.asList(
            "hasSize", "iterableWithSize", "arrayWithSize", "aMapWithSize", "hasLength"));

    @Getter
    final String displayName = "Migrate the remaining Hamcrest matchers to AssertJ";

    @Getter
    final String description = "Migrate the Hamcrest matchers and assumptions that have no one-to-one AssertJ assertion, " +
            "such as matchers that take other matchers, `both(..).and(..)`, `samePropertyValuesAs(..)` and " +
            "`hasXPath(..)`, so that no Hamcrest is left behind. Where AssertJ has no counterpart, the assertion calls " +
            "an adapter in a generated `HamcrestAdapters` class that keeps the matcher's behavior.";

    /**
     * The matchers nested in a rewritten one become Hamcrest assertions of their own, which the recipes ahead of this
     * one in the migration rewrite in the next cycle.
     */
    @Override
    public boolean causesAnotherCycle() {
        return true;
    }

    public static class Accumulator {
        final Map<String, SourceSet> sourceSets = new LinkedHashMap<>();
    }

    static class SourceSet {
        @Nullable
        Path root;

        final List<Marker> markers = new ArrayList<>();
        final SortedSet<String> packages = new TreeSet<>();
        final SortedSet<String> adapters = new TreeSet<>();

        /**
         * The fully qualified name of a {@code HamcrestAdapters} class this migration generated earlier, if any.
         */
        @Nullable
        String existing;

        boolean generated;

        @Nullable
        UUID sourceSetId;

        @Nullable
        String sourceSetName;

        String packageName() {
            if (existing != null) {
                int dot = existing.lastIndexOf('.');
                return dot < 0 ? "" : existing.substring(0, dot);
            }
            String common = null;
            for (String p : packages) {
                common = common == null ? p : commonPackage(common, p);
            }
            return StringUtils.isNullOrEmpty(common) ? (packages.isEmpty() ? "" : packages.first()) : common;
        }

        String fullyQualifiedName() {
            String p = packageName();
            return p.isEmpty() ? CLASS_NAME : p + "." + CLASS_NAME;
        }

        private static String commonPackage(String a, String b) {
            String[] as = a.split("\\.");
            String[] bs = b.split("\\.");
            StringBuilder common = new StringBuilder();
            for (int i = 0; i < Math.min(as.length, bs.length) && as[i].equals(bs[i]); i++) {
                if (common.length() > 0) {
                    common.append('.');
                }
                common.append(as[i]);
            }
            return common.toString();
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
            public J.CompilationUnit visitCompilationUnit(J.CompilationUnit cu, ExecutionContext ctx) {
                String key = sourceSetKey(cu);
                // the migration leaves sources compiled for Java 7 or earlier alone, so they call no adapter
                if (key == null || !CompiledForJava8OrLater.isCompiledForJava8OrLater(cu)) {
                    return cu;
                }
                if (isGeneratedAdapters(cu)) {
                    SourceSet sourceSet = acc.sourceSets.computeIfAbsent(key, k -> new SourceSet());
                    sourceSet.existing = cu.getClasses().get(0).getType() == null ? null :
                            cu.getClasses().get(0).getType().getFullyQualifiedName();
                    return cu;
                }
                Set<String> adapters = new JavaIsoVisitor<Set<String>>() {
                    @Override
                    public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, Set<String> found) {
                        if (HamcrestFloatingPointEqualityToAssertJ.migrates(method)) {
                            return method;
                        }
                        AwaitilityCondition condition = AwaitilityCondition.of(method);
                        if (condition != null) {
                            if (condition.needsPredicate(getCursor())) {
                                if (!condition.untilAsserted) {
                                    // Awaitility 2 has no until(supplier, predicate), so the wait keeps its matcher
                                    return method;
                                }
                                found.add(PREDICATE);
                            }
                            // the matcher becomes an assertion inside a lambda
                            collectAdapters(condition.matcher, found);
                            return method;
                        }
                        MockitoArgument argument = MockitoArgument.of(method);
                        if (argument != null) {
                            if (argument.direct == null) {
                                found.add(MATCHING);
                                // the matcher becomes an assertion inside the adapter's lambda
                                collectAdapters(argument.matcher, found);
                            }
                            return method;
                        }
                        MockMvcExpectation expectation = MockMvcExpectation.of(method);
                        if (expectation != null) {
                            if (expectation.adapter != null) {
                                found.add(expectation.adapter);
                                // the matcher becomes an assertion inside the adapter's lambda
                                collectAdapters(expectation.matcher, found);
                            }
                        } else if (isAssertion(method) && method.getArguments().size() >= 2) {
                            // only the matchers of the assertions that this recipe rewrites call an adapter, not
                            // a matcher passed to anything else, such as MockMvc's `andExpect(..)`
                            collectAdapters(method.getArguments().get(method.getArguments().size() - 1), found);
                        }
                        return super.visitMethodInvocation(method, found);
                    }
                }.reduce(cu, new TreeSet<>());
                if (!adapters.isEmpty()) {
                    SourceSet sourceSet = acc.sourceSets.computeIfAbsent(key, k -> new SourceSet());
                    sourceSet.adapters.addAll(adapters);
                    String packageName = cu.getPackageDeclaration() == null ? "" :
                            cu.getPackageDeclaration().getExpression().printTrimmed(getCursor());
                    sourceSet.packages.add(packageName);
                    if (sourceSet.root == null) {
                        Path path = cu.getSourcePath();
                        Path root = path.getParent() == null ? Paths.get("") : path.getParent();
                        for (int i = 0; !packageName.isEmpty() && i < packageName.split("\\.").length && root != null; i++) {
                            root = root.getParent();
                        }
                        sourceSet.root = root == null ? Paths.get("") : root;
                        for (Marker marker : cu.getMarkers().getMarkers()) {
                            if (marker instanceof JavaSourceSet) {
                                // the name and id, not the classpath the marker holds
                                sourceSet.sourceSetId = marker.getId();
                                sourceSet.sourceSetName = ((JavaSourceSet) marker).getName();
                            } else if (marker instanceof JavaProject || marker instanceof JavaVersion) {
                                sourceSet.markers.add(marker);
                            }
                        }
                    }
                }
                return cu;
            }
        };
    }

    private static boolean isAssertion(J.MethodInvocation method) {
        return ASSERT_THAT.matches(method) || JUNIT_ASSERT_THAT.matches(method) ||
               HAMCREST_JUNIT_ASSERT_THAT.matches(method) ||
               MATCHER_ASSUME_THAT.matches(method) || JUNIT_ASSUME_THAT.matches(method);
    }

    /**
     * Collects the adapters that a matcher and the matchers nested in it will need.
     */
    private static void collectAdapters(Expression matcher, Set<String> found) {
        new JavaIsoVisitor<Set<String>>() {
            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, Set<String> f) {
                if (HamcrestFloatingPointEqualityToAssertJ.migrates(method)) {
                    return method;
                }
                String adapter = adapterFor(method);
                if (adapter != null) {
                    f.add(adapter);
                }
                return super.visitMethodInvocation(method, f);
            }
        }.reduce(matcher, found);
    }

    /**
     * A parser of the {@code HamcrestAdapters} class, with the libraries its adapters are written against.
     */
    private static JavaParser adapterParser(Collection<String> adapters, ExecutionContext ctx) {
        List<String> classpath = new ArrayList<>(singletonList("assertj-core-3"));
        if (!Collections.disjoint(adapters, MOCK_MVC)) {
            classpath.addAll(Arrays.asList("spring-test-6", "jakarta.servlet-api-6", "json-path-2"));
        }
        if (!Collections.disjoint(adapters, MOCKITO)) {
            classpath.add("mockito-core-3.12");
        }
        return JavaParser.fromJavaVersion()
                .classpathFromResources(ctx, classpath.toArray(new String[0]))
                .build();
    }

    @Override
    public Collection<? extends SourceFile> generate(Accumulator acc, ExecutionContext ctx) {
        List<SourceFile> generated = new ArrayList<>();
        for (SourceSet sourceSet : acc.sourceSets.values()) {
            if (sourceSet.existing != null || sourceSet.generated || sourceSet.adapters.isEmpty() || sourceSet.root == null) {
                continue;
            }
            sourceSet.generated = true;
            String packageName = sourceSet.packageName();
            Path path = sourceSet.root;
            if (!packageName.isEmpty()) {
                path = path.resolve(packageName.replace('.', '/'));
            }
            Path sourcePath = path.resolve(CLASS_NAME + ".java");
            adapterParser(sourceSet.adapters, ctx)
                    .parse(ctx, HamcrestAdapterSource.source(packageName, sourceSet.adapters))
                    .findFirst()
                    .ifPresent(source -> {
                        Markers markers = source.getMarkers();
                        for (Marker marker : sourceSet.markers) {
                            markers = markers.setByType(marker);
                        }
                        if (sourceSet.sourceSetName != null) {
                            markers = markers.setByType(new JavaSourceSet(sourceSet.sourceSetId, sourceSet.sourceSetName,
                                    emptyList(), emptyMap()));
                        }
                        generated.add(source.withSourcePath(sourcePath).withMarkers(markers));
                    });
        }
        return generated;
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(Accumulator acc) {
        return new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.CompilationUnit visitCompilationUnit(J.CompilationUnit cu, ExecutionContext ctx) {
                if (isGeneratedAdapters(cu)) {
                    return withAdaptersNeeded(cu, acc.sourceSets.get(sourceSetKey(cu)), ctx);
                }
                // the recipes that migrate a matcher called as `Matchers.equalTo(..)` leave the import of `Matchers`
                Set<Path> migrated = ctx.computeMessageIfAbsent(MIGRATED_FILES, k -> new HashSet<>());
                for (J.Import anImport : cu.getImports()) {
                    String name = anImport.getTypeName();
                    // without types, as in sources that the build doesn't compile, every import looks unused
                    if (name.startsWith("org.hamcrest.") && isAttributed(anImport)) {
                        migrated.add(cu.getSourcePath());
                        String member = anImport.getQualid().getSimpleName();
                        maybeRemoveImport(anImport.isStatic() && !"*".equals(member) ? name + "." + member : name);
                    }
                }
                J.CompilationUnit c = super.visitCompilationUnit(cu, ctx);
                if (migrated.contains(cu.getSourcePath())) {
                    // AssertJ's `assertThat` stays qualified while Hamcrest's is imported
                    doAfterVisit(new UseStaticImport("org.assertj.core.api.Assertions assertThat(..)").getVisitor());
                }
                return c;
            }

            /**
             * Adds the adapters that this run calls to a {@code HamcrestAdapters} class an earlier run generated,
             * regenerating it with the adapters it already had as well.
             */
            private J.CompilationUnit withAdaptersNeeded(J.CompilationUnit cu, @Nullable SourceSet sourceSet, ExecutionContext ctx) {
                if (sourceSet == null) {
                    return cu;
                }
                Set<String> adapters = new TreeSet<>();
                for (Statement statement : cu.getClasses().get(0).getBody().getStatements()) {
                    if (statement instanceof J.MethodDeclaration &&
                        HamcrestAdapterSource.isAdapter(((J.MethodDeclaration) statement).getSimpleName())) {
                        adapters.add(((J.MethodDeclaration) statement).getSimpleName());
                    }
                }
                if (adapters.containsAll(sourceSet.adapters)) {
                    return cu;
                }
                adapters.addAll(sourceSet.adapters);
                String packageName = cu.getPackageDeclaration() == null ? "" :
                        cu.getPackageDeclaration().getExpression().printTrimmed(getCursor());
                return adapterParser(adapters, ctx)
                        .parse(ctx, HamcrestAdapterSource.source(packageName, adapters))
                        .findFirst()
                        .map(source -> ((J.CompilationUnit) source).withId(cu.getId())
                                .withSourcePath(cu.getSourcePath())
                                .withMarkers(cu.getMarkers())
                                .withEof(cu.getEof()))
                        .orElse(cu);
            }

            @Override
            public J.@Nullable MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation mi = super.visitMethodInvocation(method, ctx);
                AwaitilityCondition condition = AwaitilityCondition.of(mi);
                if (condition != null) {
                    return awaitility(mi, condition, ctx);
                }
                MockitoArgument argument = MockitoArgument.of(mi);
                if (argument != null) {
                    return mockito(mi, argument, ctx);
                }
                MockMvcExpectation expectation = MockMvcExpectation.of(mi);
                if (expectation != null) {
                    return mockMvc(mi, expectation, ctx);
                }
                if (MATCHER_ASSUME_THAT.matches(mi) || JUNIT_ASSUME_THAT.matches(mi)) {
                    return assumption(mi, ctx);
                }
                if (!ASSERT_THAT.matches(mi)) {
                    return mi;
                }
                List<Expression> args = mi.getArguments();
                if (args.size() < 2 || !(args.get(args.size() - 1) instanceof J.MethodInvocation) ||
                    !isHamcrestMatcher(args.get(args.size() - 1))) {
                    return mi;
                }
                Expression reason = args.size() == 3 ? args.get(0) : null;
                Expression actual = args.get(args.size() - 2);
                J.MethodInvocation matcher = (J.MethodInvocation) args.get(args.size() - 1);
                if (!HamcrestMatcherUtils.isTyped(mi)) {
                    return mi;
                }
                Rewrite rewrite = rewrite(actual, reason, matcher);
                if (rewrite == null) {
                    return mi;
                }
                if (rewrite.remove) {
                    //noinspection DataFlowIssue
                    return null;
                }
                return applyWithAdapters(mi, "assertThat", "org.assertj.core.api.Assertions", actual, reason, rewrite, matcher, ctx);
            }

            /**
             * Replaces a MockMvc expectation that takes a Hamcrest matcher with MockMvc's own expectation where one
             * means the same, and otherwise with an adapter whose lambda asserts the matcher, which the next pass of the
             * migration rewrites as it does every other assertion.
             */
            private J.MethodInvocation mockMvc(J.MethodInvocation mi, MockMvcExpectation expectation, ExecutionContext ctx) {
                J.MethodInvocation matcher = expectation.matcher;
                JavaParser.Builder<?, ?> parser = JavaParser.fromJavaVersion()
                        .classpathFromResources(ctx, "assertj-core-3", "hamcrest-3", "spring-test-6", "jakarta.servlet-api-6", "json-path-2");
                List<Object> args = new ArrayList<>();
                String code;
                String adapters = null;
                if (expectation.adapter == null) {
                    if (expectation.kind == MockMvcExpectation.Kind.HEADER) {
                        // `getHeader(name)` is null exactly when the response has no such header
                        code = "#{any(org.springframework.test.web.servlet.result.HeaderResultMatchers)}.exists(#{any(java.lang.String)})";
                        args.add(mi.getSelect());
                        args.add(expectation.arguments.get(0));
                    } else {
                        // MockMvc's `value(Object)` compares as `equalTo(..)` does, converting a number to the type
                        // expected as well
                        if (expectation.form == MockMvcExpectation.Form.JSON_PATH_VALUE) {
                            code = "#{any(org.springframework.test.web.servlet.result.JsonPathResultMatchers)}.value(#{any()})";
                            args.add(mi.getSelect());
                        } else {
                            // `jsonPath(expression, matcher)` becomes `jsonPath(expression).value(..)`, written as the
                            // call was, with a static import or qualified
                            code = (mi.getSelect() == null ? "" : RESULT_MATCHERS + "MockMvcResultMatchers.") +
                                   "jsonPath(#{any(java.lang.String)}).value(#{any()})";
                            args.add(expectation.arguments.get(0));
                        }
                        args.add(matcher.getArguments().get(0));
                    }
                } else {
                    SourceSet sourceSet = acc.sourceSets.get(sourceSetKey(getCursor().firstEnclosingOrThrow(J.CompilationUnit.class)));
                    if (sourceSet == null || !sourceSet.adapters.contains(expectation.adapter)) {
                        return mi;
                    }
                    adapters = sourceSet.fullyQualifiedName();
                    int dot = adapters.lastIndexOf('.');
                    parser = parser.dependsOn(HamcrestAdapterSource.source(dot < 0 ? "" : adapters.substring(0, dot), MOCK_MVC));
                    String value = Scope.at(getCursor()).freeName("value");
                    String lambda = "(" + expectation.valueType() + " " + value + ") -> " + HAMCREST_ASSERT_THAT + value + ", #{any()})";
                    StringJoiner adapterArgs = new StringJoiner(", ", CLASS_NAME + "." + expectation.adapter + "(", ")");
                    if (expectation.kind == MockMvcExpectation.Kind.JSON_PATH) {
                        List<Expression> pathArgs = expectation.arguments;
                        // MockMvc formats the expression with the arguments that follow it, as `String.format(..)` does
                        adapterArgs.add(pathArgs.size() == 1 ? "#{any(java.lang.String)}" :
                                "String.format(#{any(java.lang.String)}" + repeat(", #{any()}", pathArgs.size() - 1) + ")");
                        args.addAll(pathArgs);
                    } else if (expectation.kind == MockMvcExpectation.Kind.HEADER) {
                        adapterArgs.add("#{any(java.lang.String)}");
                        args.add(expectation.arguments.get(0));
                    }
                    code = adapterArgs.add(lambda).toString();
                    args.add(matcher);
                    // the call of MockMvc that the adapter replaces, `jsonPath(..)`, `header()` or `content()`
                    maybeRemoveImport(RESULT_MATCHERS + "MockMvcResultMatchers." + expectation.kind.method);
                    maybeRemoveImport(RESULT_MATCHERS + "MockMvcResultMatchers");
                }
                Set<String> shortened = new TreeSet<>();
                code = shortenImportedTypeNames(code, getCursor().firstEnclosingOrThrow(J.CompilationUnit.class), shortened);
                JavaTemplate.Builder template = JavaTemplate.builder(code)
                        .contextSensitive()
                        .javaParser(parser);
                if (!shortened.isEmpty()) {
                    template = template.imports(shortened.toArray(new String[0]));
                }
                if (code.startsWith("jsonPath(")) {
                    template = template.staticImports(RESULT_MATCHERS + "MockMvcResultMatchers.jsonPath");
                }
                if (adapters != null && adapters.contains(".")) {
                    template = template.imports(adapters);
                    maybeAddImport(adapters);
                }
                if (code.contains(HAMCREST_ASSERT_THAT)) {
                    template = template.imports("org.hamcrest.MatcherAssert");
                    maybeAddImport("org.hamcrest.MatcherAssert");
                }
                if (adapters == null && matcher.getMethodType() != null) {
                    String owner = matcher.getMethodType().getDeclaringType().getFullyQualifiedName();
                    maybeRemoveImport(owner + "." + matcher.getSimpleName());
                    maybeRemoveImport("org.hamcrest.Matchers." + matcher.getSimpleName());
                    maybeRemoveImport("org.hamcrest.CoreMatchers." + matcher.getSimpleName());
                    if (expectation.kind == MockMvcExpectation.Kind.HEADER) {
                        maybeRemoveImport("org.hamcrest.Matchers.nullValue");
                        maybeRemoveImport("org.hamcrest.CoreMatchers.nullValue");
                    }
                    maybeRemoveImport(owner);
                }
                J.MethodInvocation replaced = template.build().apply(getCursor(), mi.getCoordinates().replace(), args.toArray());
                doAfterVisit(ShortenFullyQualifiedTypeReferences.modifyOnly(replaced));
                return replaced;
            }

            /**
             * The {@code ConditionFactory} of Awaitility 2, whose {@code until(Runnable)} waits for the assertions of
             * the runnable to pass, as {@code untilAsserted(..)} does from Awaitility 3.
             */
            private static final String AWAITILITY_2_CONDITION_FACTORY = "package org.awaitility.core;\n" +
                    "public class ConditionFactory {\n" +
                    "    public void until(Runnable assertion) {}\n" +
                    "}\n";

            /**
             * Replaces Awaitility's wait for a value that a Hamcrest matcher matches with {@code untilAsserted(..)} of
             * an assertion of the matcher, which the next pass of the migration rewrites as it does every other
             * assertion. Where the wait's value is used, or the supplier can't be read again on each poll as it was,
             * the wait passes Awaitility's {@code until(supplier, predicate)} an adapter that asserts the matcher.
             */
            private J.MethodInvocation awaitility(J.MethodInvocation mi, AwaitilityCondition condition, ExecutionContext ctx) {
                J.CompilationUnit cu = getCursor().firstEnclosingOrThrow(J.CompilationUnit.class);
                JavaParser.Builder<?, ?> parser = JavaParser.fromJavaVersion()
                        .classpathFromResources(ctx, "awaitility-4", "hamcrest-3", "assertj-core-3");
                List<Object> args = new ArrayList<>();
                args.add(mi.getSelect());
                String code;
                String adapters = null;
                String value = Scope.at(getCursor()).freeName("value");
                if (!condition.needsPredicate(getCursor())) {
                    AwaitilityCondition.Read read = condition.read(getCursor());
                    // the supplier is written as source, which the template's parser types with its project's types
                    String[] stubs = stubsOf(condition.supplier.getType(), cu);
                    if (stubs.length > 0) {
                        parser = parser.dependsOn(stubs);
                    }
                    if (!condition.untilAsserted) {
                        // Awaitility 2, whose until(Runnable) the template types against a stub of it
                        parser = JavaParser.fromJavaVersion()
                                .classpathFromResources(ctx, "hamcrest-3", "assertj-core-3")
                                .dependsOn(withStubs(AWAITILITY_2_CONDITION_FACTORY, stubs));
                    }
                    //noinspection DataFlowIssue
                    code = "#{any(org.awaitility.core.ConditionFactory)}." +
                           (condition.untilAsserted ? "untilAsserted" : "until") + "(() -> " + HAMCREST_ASSERT_THAT +
                           read.code + ", #{any()}))";
                    args.addAll(read.arguments);
                } else {
                    if (!condition.untilAsserted) {
                        // Awaitility 2 has no until(supplier, predicate)
                        return mi;
                    }
                    SourceSet sourceSet = acc.sourceSets.get(sourceSetKey(cu));
                    String supplier = condition.supplierOfPredicate(getCursor());
                    if (supplier == null || sourceSet == null || !sourceSet.adapters.contains(PREDICATE)) {
                        return mi;
                    }
                    adapters = sourceSet.fullyQualifiedName();
                    int dot = adapters.lastIndexOf('.');
                    String adapterSource = HamcrestAdapterSource.source(dot < 0 ? "" : adapters.substring(0, dot), singleton(PREDICATE));
                    // the type the wait returns, which the predicate takes
                    String type = typeName(mi.getType());
                    // each call replaces the sources of the one before
                    parser = parser.dependsOn(withStubs(adapterSource, stubsOf(mi.getType(), cu)));
                    code = "#{any(org.awaitility.core.ConditionFactory)}.until(" + supplier + ", " + CLASS_NAME + "." +
                           PREDICATE + "(" + (type == null || type.contains("?") ? value : "(" + type + " " + value + ")") +
                           " -> " + HAMCREST_ASSERT_THAT + value + ", #{any()})))";
                    if (supplier.startsWith("#{")) {
                        args.add(condition.supplier);
                    }
                }
                args.add(condition.matcher);
                Set<String> shortened = new TreeSet<>();
                code = shortenImportedTypeNames(code, cu, shortened);
                JavaTemplate.Builder template = JavaTemplate.builder(code)
                        .contextSensitive()
                        .javaParser(parser)
                        .imports("org.hamcrest.MatcherAssert");
                maybeAddImport("org.hamcrest.MatcherAssert");
                if (!shortened.isEmpty()) {
                    template = template.imports(shortened.toArray(new String[0]));
                }
                if (adapters != null && adapters.contains(".")) {
                    template = template.imports(adapters);
                    maybeAddImport(adapters);
                }
                J.MethodInvocation replaced = withSelectLayoutOf(
                        template.build().apply(getCursor(), mi.getCoordinates().replace(), args.toArray()), mi);
                doAfterVisit(ShortenFullyQualifiedTypeReferences.modifyOnly(replaced));
                return replaced;
            }

            /**
             * Replaces Mockito's {@code argThat(..)} of a Hamcrest matcher with Mockito's own matcher where one means
             * the same, and otherwise with Mockito's {@code argThat(..)} of an adapter whose lambda asserts the matcher,
             * which the next pass of the migration rewrites as it does every other assertion.
             */
            private J.MethodInvocation mockito(J.MethodInvocation mi, MockitoArgument argument, ExecutionContext ctx) {
                JavaParser.Builder<?, ?> parser = JavaParser.fromJavaVersion()
                        .classpathFromResources(ctx, "assertj-core-3", "hamcrest-3", "mockito-core-3.12");
                List<Object> args = new ArrayList<>();
                String code;
                String adapters = null;
                if (argument.direct != null) {
                    code = ARGUMENT_MATCHERS + "." + argument.direct.code;
                    args.addAll(argument.direct.arguments);
                } else {
                    SourceSet sourceSet = acc.sourceSets.get(sourceSetKey(getCursor().firstEnclosingOrThrow(J.CompilationUnit.class)));
                    if (sourceSet == null || !sourceSet.adapters.contains(MATCHING)) {
                        return mi;
                    }
                    adapters = sourceSet.fullyQualifiedName();
                    int dot = adapters.lastIndexOf('.');
                    String adapterSource = HamcrestAdapterSource.source(dot < 0 ? "" : adapters.substring(0, dot), MOCKITO);
                    String type = argument.expectedType(getCursor());
                    // each call replaces the sources of the one before
                    parser = parser.dependsOn(withStubs(adapterSource, stubsOf(argument.lambdaType(getCursor()),
                            getCursor().firstEnclosingOrThrow(J.CompilationUnit.class))));
                    String form = mi.getSimpleName();
                    if ("argThat".equals(form) && type != null && argument.primitive(getCursor()) != null) {
                        // Mockito's `argThat(..)` would answer null, which can't be unboxed to the primitive parameter
                        form = argument.primitive(getCursor()) + "That";
                    }
                    String value = Scope.at(getCursor()).freeName("value");
                    code = ARGUMENT_MATCHERS + "." + form + "(" + CLASS_NAME + "." + MATCHING + "(" +
                           (type == null ? value : "(" + type + " " + value + ")") + " -> " +
                           HAMCREST_ASSERT_THAT + value + ", #{any()})))";
                    args.add(argument.matcher);
                }
                maybeRemoveImport("org.mockito.hamcrest.MockitoHamcrest." + mi.getSimpleName());
                maybeRemoveImport("org.mockito.hamcrest.MockitoHamcrest");
                Set<String> shortened = new TreeSet<>();
                code = shortenImportedTypeNames(code, getCursor().firstEnclosingOrThrow(J.CompilationUnit.class), shortened);
                JavaTemplate.Builder template = JavaTemplate.builder(code)
                        .contextSensitive()
                        .javaParser(parser);
                if (!shortened.isEmpty()) {
                    template = template.imports(shortened.toArray(new String[0]));
                }
                if (adapters != null && adapters.contains(".")) {
                    template = template.imports(adapters);
                    maybeAddImport(adapters);
                }
                if (code.contains(HAMCREST_ASSERT_THAT)) {
                    template = template.imports("org.hamcrest.MatcherAssert");
                    maybeAddImport("org.hamcrest.MatcherAssert");
                }
                J.MethodInvocation replaced = template.build().apply(getCursor(), mi.getCoordinates().replace(), args.toArray());
                doAfterVisit(ShortenFullyQualifiedTypeReferences.modifyOnly(replaced));
                return replaced;
            }

            private J.MethodInvocation applyWithAdapters(J.MethodInvocation mi, String root, String rootType, Expression actual,
                                                         @Nullable Expression reason, Rewrite rewrite, J.MethodInvocation matcher,
                                                         ExecutionContext ctx) {
                String adapters = null;
                if (!rewrite.adapters.isEmpty()) {
                    SourceSet sourceSet = acc.sourceSets.get(sourceSetKey(getCursor().firstEnclosingOrThrow(J.CompilationUnit.class)));
                    // an assertion that a recipe ahead of this one wrote in this cycle, such as from an
                    // `ExpectedException`, is migrated in the next, once the scanner has collected its adapters
                    if (sourceSet == null || !sourceSet.adapters.containsAll(rewrite.adapters)) {
                        return mi;
                    }
                    adapters = sourceSet.fullyQualifiedName();
                }
                return apply(mi, root, rootType, actual, reason, rewrite, adapters, matcher, ctx);
            }

            private J.MethodInvocation assumption(J.MethodInvocation mi, ExecutionContext ctx) {
                List<Expression> args = mi.getArguments();
                if (args.size() < 2) {
                    return mi;
                }
                Expression reason = args.size() == 3 ? args.get(0) : null;
                Expression actual = args.get(args.size() - 2);
                Expression matcher = args.get(args.size() - 1);
                // a matcher this recipe migrates is migrated here, where the value assumed on still has its type,
                // which the parameter of a lambda the next pass migrates may not, such as a type of the project
                // that the template parser doesn't know
                if (matcher instanceof J.MethodInvocation && isHamcrestMatcher(matcher) &&
                    HamcrestMatcherUtils.isTyped(mi)) {
                    Rewrite direct = rewrite(actual, reason, (J.MethodInvocation) matcher);
                    if (direct != null && !direct.remove) {
                        removeAssumeImports();
                        return applyWithAdapters(mi, "assumeThat", "org.assertj.core.api.Assumptions", actual, reason,
                                direct, (J.MethodInvocation) matcher, ctx);
                    }
                }
                String arg = Scope.at(getCursor()).freeName("arg");
                Rewrite rewrite = new Rewrite(".satisfies(" + arg + " -> " + HAMCREST_ASSERT_THAT + arg + ", #{any()}))", singletonList(matcher));
                removeAssumeImports();
                return apply(mi, "assumeThat", "org.assertj.core.api.Assumptions", actual, reason, rewrite, null, null, ctx);
            }

            private void removeAssumeImports() {
                maybeRemoveImport("org.hamcrest.junit.MatcherAssume");
                maybeRemoveImport("org.hamcrest.junit.MatcherAssume.assumeThat");
                maybeRemoveImport("org.junit.Assume.assumeThat");
                maybeRemoveImport("org.junit.Assume");
            }

            private J.MethodInvocation apply(J.MethodInvocation mi, String root, String rootType, Expression actual,
                                             @Nullable Expression reason, Rewrite rewrite, @Nullable String adapters,
                                             J.@Nullable MethodInvocation matcher, ExecutionContext ctx) {
                JavaParser.Builder<?, ?> parser = JavaParser.fromJavaVersion()
                        .classpathFromResources(ctx, "assertj-core-3", "hamcrest-3");
                if (adapters != null) {
                    int dot = adapters.lastIndexOf('.');
                    parser = parser.dependsOn(HamcrestAdapterSource.source(dot < 0 ? "" : adapters.substring(0, dot), emptyList()));
                }
                // AssertJ's assertion of an `Iterable` or `Iterator` has a wildcard type, such as `Collection<? extends E>`
                // for a `Set<E>`, so a lambda that `satisfies(..)` takes would take a value that the matchers don't
                // for the matchers of a lambda that passes them its parameter itself
                String witness = passesTheLambdaParameterOn(rewrite.suffix) &&
                                 (TypeUtils.isAssignableTo("java.lang.Iterable", actual.getType()) ||
                                  TypeUtils.isAssignableTo("java.util.Iterator", actual.getType())) ?
                        typeName(actual.getType()) : null;
                String rootCall = witness == null ? root :
                        rootType.substring(rootType.lastIndexOf('.') + 1) + ".<" + witness + ">" + root;
                String code = rootCall + "(#{any()})" + (reason == null ? "" : ".as(#{any(java.lang.String)})") +
                              rewrite.suffix.replace("HamcrestAdapters.", adapters == null ? "HamcrestAdapters." : CLASS_NAME + ".");
                Set<String> shortened = new TreeSet<>();
                code = shortenImportedTypeNames(code, getCursor().firstEnclosingOrThrow(J.CompilationUnit.class), shortened);
                JavaTemplate.Builder template = JavaTemplate.builder(code)
                        .contextSensitive()
                        .javaParser(parser)
                        .staticImports(rootType + "." + root);
                if (witness != null) {
                    template = template.imports(rootType);
                    maybeAddImport(rootType);
                }
                if (!shortened.isEmpty()) {
                    // imported by the compilation unit already
                    template = template.imports(shortened.toArray(new String[0]));
                }
                if (adapters != null && adapters.contains(".")) {
                    template = template.imports(adapters);
                    maybeAddImport(adapters);
                }
                if (code.contains(HAMCREST_ASSERT_THAT)) {
                    template = template.imports("org.hamcrest.MatcherAssert");
                    maybeAddImport("org.hamcrest.MatcherAssert");
                }
                List<Object> templateArgs = new ArrayList<>();
                templateArgs.add(actual);
                if (reason != null) {
                    templateArgs.add(reason);
                }
                templateArgs.addAll(rewrite.args);

                maybeAddImport(rootType, root);
                if (matcher != null && matcher.getMethodType() != null) {
                    String owner = matcher.getMethodType().getDeclaringType().getFullyQualifiedName();
                    maybeRemoveImport(owner + "." + matcher.getSimpleName());
                    maybeRemoveImport(owner);
                    maybeRemoveImport("org.hamcrest.Matchers." + matcher.getSimpleName());
                    maybeRemoveImport("org.hamcrest.CoreMatchers." + matcher.getSimpleName());
                }
                maybeRemoveImport("org.hamcrest.MatcherAssert.assertThat");
                maybeRemoveImport("org.hamcrest.MatcherAssert");
                J.MethodInvocation replaced = template.build().apply(getCursor(), mi.getCoordinates().replace(), templateArgs.toArray());
                doAfterVisit(ShortenFullyQualifiedTypeReferences.modifyOnly(replaced));
                return replaced;
            }

            private @Nullable Rewrite rewrite(Expression actual, @Nullable Expression reason, J.MethodInvocation matcher) {
                String name = matcher.getSimpleName();
                List<Expression> args = arguments(matcher);
                boolean takesMatcher = HamcrestMatcherToAssertJ.takesMatcher(matcher);
                Scope scope = Scope.at(getCursor());
                String arg = scope.freeName("arg");
                switch (name) {
                    case "emptyIterable":
                    case "emptyIterableOf":
                    case "emptyCollectionOf":
                    case "emptyOptional":
                        return new Rewrite(".isEmpty()", emptyList());
                    case "notANumber":
                        return new Rewrite(".isNaN()", emptyList());
                    case "anExistingFile":
                        return new Rewrite(".isFile()", emptyList());
                    case "anExistingDirectory":
                        return new Rewrite(".isDirectory()", emptyList());
                    case "anExistingFileOrDirectory":
                        return new Rewrite(".exists()", emptyList());
                    case "aReadableFile":
                        return new Rewrite(".canRead()", emptyList());
                    case "aWritableFile":
                        return new Rewrite(".canWrite()", emptyList());
                    case "blankOrNullString":
                        return new Rewrite(".satisfiesAnyOf(" + arg + " -> assertThat(" + arg + ").isNull(), " +
                                           arg + " -> assertThat(" + arg + ").isBlank())", emptyList());
                    case "oneOf":
                    case "isOneOf":
                        return values(".isIn", args);
                    case "theInstance":
                        return values(".isSameAs", args);
                    case "equalToObject":
                        return values(".isEqualTo", args);
                    case "equalToCompressingWhiteSpace":
                        return values(".isEqualToNormalizingWhitespace", args);
                    case "typeCompatibleWith":
                        return values(".isAssignableTo", args);
                    case "any":
                        return values(".isInstanceOf", args);
                    case "stringContainsInOrder":
                        return values(".containsSubsequence", args);
                    case "anything":
                        return getCursor().getParentTreeCursor().getValue() instanceof J.Block ? Rewrite.REMOVE :
                                new Rewrite(".satisfies(" + arg + " -> {\n})", emptyList());
                    case "optionalWithValue":
                        if (args.isEmpty()) {
                            return new Rewrite(".isPresent()", emptyList());
                        }
                        return takesMatcher ? nested(".hasValueSatisfying", arg, args) : values(".contains", args);
                    case "aFileWithSize":
                        return takesMatcher ? feature(arg, arg + ".length()", args.get(0)) : values(".hasSize", args);
                    case "aFileNamed":
                        return feature(arg, arg + ".getName()", args.get(0));
                    case "aFileWithCanonicalPath":
                        return feature(arg, arg + ".getCanonicalPath()", args.get(0));
                    case "aFileWithAbsolutePath":
                        return feature(arg, arg + ".getAbsolutePath()", args.get(0));
                    case "containsInRelativeOrder":
                        if (!takesMatcher) {
                            return values(".containsSubsequence", args);
                        }
                        String element = elementType(actual.getType());
                        return new Rewrite(".is(HamcrestAdapters." + (element == null ? "" : "<" + element + ">") +
                                           IN_RELATIVE_ORDER + "(" + lambdas(arg, args.size()) + "))", args,
                                singleton(IN_RELATIVE_ORDER));
                    case "contains":
                        if (noMatchers(args)) {
                            return elementValues(".containsExactly", actual, args);
                        }
                        return takesMatcher && allMatchers(args) ? nested(".satisfiesExactly", arg, args) : null;
                    case "array":
                    case "arrayContaining":
                        return takesMatcher && allMatchers(args) ? nested(".satisfiesExactly", arg, args) : null;
                    case "containsInAnyOrder":
                        if (noMatchers(args)) {
                            return elementValues(".containsExactlyInAnyOrder", actual, args);
                        }
                        return takesMatcher && allMatchers(args) ? nested(".satisfiesExactlyInAnyOrder", arg, args) : null;
                    case "arrayContainingInAnyOrder":
                        return takesMatcher && allMatchers(args) ? nested(".satisfiesExactlyInAnyOrder", arg, args) : null;
                    case "hasItemInArray":
                        return takesMatcher ? nested(".anySatisfy", arg, args) : null;
                    case "hasItems":
                        if (!takesMatcher || !allMatchers(args)) {
                            return null;
                        }
                        StringBuilder chain = new StringBuilder();
                        for (int i = 0; i < args.size(); i++) {
                            chain.append(".anySatisfy(").append(arg).append(" -> ").append(HAMCREST_ASSERT_THAT).append(arg).append(", #{any()}))");
                        }
                        return new Rewrite(chain.toString(), args);
                    case "hasToString":
                        return takesMatcher ? feature(arg, arg + ".toString()", args.get(0)) : null;
                    case "hasEntry": {
                        if (!takesMatcher || args.size() != 2) {
                            return null;
                        }
                        String key = scope.freeName("key");
                        String value = scope.freeName("value", n -> n.equals(key));
                        return new Rewrite(".anySatisfy((" + key + ", " + value + ") -> {\n" +
                                           HAMCREST_ASSERT_THAT + key + ", #{any()});\n" +
                                           HAMCREST_ASSERT_THAT + value + ", #{any()});\n" +
                                           "})", args);
                    }
                    case "hasKey":
                    case "hasValue": {
                        if (!takesMatcher) {
                            return null;
                        }
                        String key = scope.freeName("key");
                        String value = scope.freeName("value", n -> n.equals(key));
                        return new Rewrite(".anySatisfy((" + key + ", " + value + ") -> " + HAMCREST_ASSERT_THAT +
                                           ("hasKey".equals(name) ? key : value) + ", #{any()}))", args);
                    }
                    case "describedAs": {
                        if (args.size() < 2) {
                            return null;
                        }
                        String satisfies = ".satisfies(" + arg + " -> " + HAMCREST_ASSERT_THAT + arg + ", #{any()}))";
                        if (reason != null) {
                            return new Rewrite(satisfies, singletonList(args.get(1)));
                        }
                        if (args.size() == 2) {
                            return new Rewrite(".as(#{any(java.lang.String)})" + satisfies, Arrays.asList(args.get(0), args.get(1)));
                        }
                        List<Expression> descriptionArgs = new ArrayList<>();
                        descriptionArgs.add(args.get(0));
                        descriptionArgs.addAll(args.subList(2, args.size()));
                        descriptionArgs.add(args.get(1));
                        return new Rewrite(".as(HamcrestAdapters." + DESCRIPTION + "(#{any(java.lang.String)}" +
                                           repeat(", #{any()}", args.size() - 2) + "))" + satisfies,
                                descriptionArgs, singleton(DESCRIPTION));
                    }
                    case "samePropertyValuesAs":
                        return new Rewrite(".is(HamcrestAdapters.<Object>" + SAME_PROPERTY_VALUES_AS + "(" +
                                           placeholders(args.size()) + "))", args, singleton(SAME_PROPERTY_VALUES_AS));
                    case "hasXPath": {
                        Expression valueMatcher = isMatcher(args.get(args.size() - 1)) ? args.get(args.size() - 1) : null;
                        List<Expression> xpathArgs = new ArrayList<>(args.subList(0, valueMatcher == null ? args.size() : args.size() - 1));
                        String namespaces = xpathArgs.size() == 2 ? ", #{any()}" : ", null";
                        if (valueMatcher == null) {
                            return new Rewrite(".is(HamcrestAdapters." + HAS_XPATH + "(#{any(java.lang.String)}" + namespaces + "))",
                                    xpathArgs, singleton(HAS_XPATH));
                        }
                        List<Expression> all = new ArrayList<>(xpathArgs);
                        all.add(valueMatcher);
                        return new Rewrite(".satisfies(" + arg + " -> " + HAMCREST_ASSERT_THAT + "HamcrestAdapters." + EVALUATE_XPATH + "(" + arg +
                                           ", #{any(java.lang.String)}" + namespaces + "), #{any()}))", all, singleton(EVALUATE_XPATH));
                    }
                    case "eventFrom":
                        return new Rewrite(".is(HamcrestAdapters." + EVENT_FROM + "(" +
                                           (args.size() == 1 ? "java.util.EventObject.class, " : "#{any()}, ") + "#{any()}))",
                                args, singleton(EVENT_FROM));
                    case "hasProperty": {
                        if (args.size() != 2 || isValueMatcher(args.get(1))) {
                            return null;
                        }
                        String valueType = propertyType(args.get(1));
                        return new Rewrite(".satisfies(" + arg + " -> " + HAMCREST_ASSERT_THAT + "HamcrestAdapters." +
                                           (valueType == null ? "" : "<" + valueType + ">") + PROPERTY + "(" + arg +
                                           ", #{any(java.lang.String)}), #{any()}))", args, singleton(PROPERTY));
                    }
                    case "not": {
                        if (args.size() != 1) {
                            return null;
                        }
                        Expression negated = args.get(0);
                        if (!isMatcher(negated)) {
                            return values(".isNotEqualTo", args);
                        }
                        if (!needsSatisfying(negated)) {
                            return null;
                        }
                        // the witness keeps the lambda's parameter the actual's type, not a capture of it that the
                        // negated matcher may not accept
                        String actualType = typeName(actual.getType());
                        return new Rewrite(".isNot(HamcrestAdapters." + (actualType == null ? "" : "<" + actualType + ">") +
                                           SATISFYING + "(" + arg + " -> " + HAMCREST_ASSERT_THAT + arg +
                                           ", #{any()})))", args, singleton(SATISFYING));
                    }
                    case "and":
                    case "or": {
                        List<Expression> operands = combined(matcher, name);
                        if (operands == null) {
                            return null;
                        }
                        return nested("and".equals(name) ? ".satisfies" : ".satisfiesAnyOf", arg, operands);
                    }
                    default:
                        if (SIZE_MATCHERS.contains(name) && takesMatcher && args.size() == 1) {
                            return size(actual, arg, args.get(0));
                        }
                        if ("iterableWithSize".equals(name)) {
                            return values(".hasSize", args);
                        }
                        return null;
                }
            }

            private @Nullable Rewrite size(Expression actual, String arg, Expression sizeMatcher) {
                JavaType type = actual.getType();
                if (type instanceof JavaType.Array) {
                    return feature(arg, arg + ".length", sizeMatcher);
                }
                if (TypeUtils.isAssignableTo("java.lang.CharSequence", type)) {
                    return feature(arg, arg + ".length()", sizeMatcher);
                }
                if (TypeUtils.isAssignableTo("java.util.Collection", type) || TypeUtils.isAssignableTo("java.util.Map", type)) {
                    return feature(arg, arg + ".size()", sizeMatcher);
                }
                if (TypeUtils.isAssignableTo("java.lang.Iterable", type)) {
                    return new Rewrite(".size().satisfies(" + arg + " -> " + HAMCREST_ASSERT_THAT + arg + ", #{any()}))", singletonList(sizeMatcher));
                }
                return null;
            }
        };
    }

    private static Rewrite values(String assertion, List<Expression> args) {
        return new Rewrite(assertion + "(" + placeholders(args.size()) + ")", args);
    }

    /**
     * The elements an iterable is expected to hold, which Hamcrest also took as one array of a wider type than the
     * iterable's elements, such as {@code contains(names.toArray())}, which AssertJ's assertion of the iterable does
     * not take until it asserts on an iterable of objects.
     */
    private static Rewrite elementValues(String assertion, Expression actual, List<Expression> args) {
        if (args.size() == 1 && args.get(0).getType() instanceof JavaType.Array) {
            JavaType component = ((JavaType.Array) args.get(0).getType()).getElemType();
            JavaType.Parameterized iterable = TypeUtils.asParameterized(actual.getType());
            JavaType element = iterable != null && iterable.getTypeParameters().size() == 1 ?
                    iterable.getTypeParameters().get(0) : null;
            if (element == null || !TypeUtils.isAssignableTo(element, component)) {
                return new Rewrite(".asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.ITERABLE)" + assertion +
                                   "(#{anyArray(java.lang.Object)})", args);
            }
        }
        return values(assertion, args);
    }

    private static boolean noMatchers(List<Expression> args) {
        for (Expression arg : args) {
            if (isMatcher(arg) || arg.getType() instanceof JavaType.Array &&
                                  TypeUtils.isAssignableTo("org.hamcrest.Matcher", ((JavaType.Array) arg.getType()).getElemType())) {
                return false;
            }
        }
        return !args.isEmpty();
    }

    private static Rewrite nested(String assertion, String arg, List<Expression> matchers) {
        return new Rewrite(assertion + "(" + lambdas(arg, matchers.size()) + ")", matchers);
    }

    private static Rewrite feature(String arg, String feature, Expression featureMatcher) {
        return new Rewrite(".satisfies(" + arg + " -> " + HAMCREST_ASSERT_THAT + feature + ", #{any()}))", singletonList(featureMatcher));
    }

    private static String lambdas(String arg, int count) {
        StringJoiner joiner = new StringJoiner(",\n");
        for (int i = 0; i < count; i++) {
            joiner.add(arg + " -> " + HAMCREST_ASSERT_THAT + arg + ", #{any()})");
        }
        return joiner.toString();
    }

    private static String placeholders(int count) {
        StringJoiner joiner = new StringJoiner(", ");
        for (int i = 0; i < count; i++) {
            joiner.add("#{any()}");
        }
        return joiner.toString();
    }

    private static String repeat(String s, int count) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < count; i++) {
            b.append(s);
        }
        return b.toString();
    }

    private static Set<String> singleton(String adapter) {
        return Collections.singleton(adapter);
    }

    private static List<Expression> arguments(J.MethodInvocation method) {
        List<Expression> args = new ArrayList<>();
        for (Expression arg : method.getArguments()) {
            if (!(arg instanceof J.Empty)) {
                args.add(arg);
            }
        }
        return args;
    }

    /**
     * The operands of {@code both(a).and(b).and(c)} or {@code either(a).or(b)}, or null for a chain that mixes the two.
     */
    private static @Nullable List<Expression> combined(J.MethodInvocation matcher, String operator) {
        LinkedList<Expression> operands = new LinkedList<>();
        Expression current = matcher;
        while (current instanceof J.MethodInvocation) {
            J.MethodInvocation call = (J.MethodInvocation) current;
            if (call.getArguments().size() != 1 || !isHamcrestMatcher(call)) {
                return null;
            }
            String name = call.getSimpleName();
            if (name.equals(operator)) {
                operands.addFirst(call.getArguments().get(0));
                current = call.getSelect();
            } else if (("and".equals(operator) && "both".equals(name)) || ("or".equals(operator) && "either".equals(name))) {
                operands.addFirst(call.getArguments().get(0));
                return operands;
            } else {
                return null;
            }
        }
        return null;
    }

    /**
     * The adapter a matcher in the original source will need, which the scanner collects to generate only those.
     */
    static @Nullable String adapterFor(J.MethodInvocation method) {
        if (!isHamcrestMatcher(method)) {
            return null;
        }
        List<Expression> args = arguments(method);
        switch (method.getSimpleName()) {
            case "samePropertyValuesAs":
                return SAME_PROPERTY_VALUES_AS;
            case "hasXPath":
                return !args.isEmpty() && isMatcher(args.get(args.size() - 1)) ? EVALUATE_XPATH : HAS_XPATH;
            case "eventFrom":
                return EVENT_FROM;
            case "hasProperty":
                return args.size() == 2 && !isValueMatcher(args.get(1)) ? PROPERTY : null;
            case "describedAs":
                return args.size() > 2 ? DESCRIPTION : null;
            case "containsInRelativeOrder":
                return HamcrestMatcherToAssertJ.takesMatcher(method) ? IN_RELATIVE_ORDER : null;
            case "not":
                return args.size() == 1 && isMatcher(args.get(0)) && needsSatisfying(args.get(0)) ? SATISFYING : null;
            default:
                return null;
        }
    }

    /**
     * Whether negating the matcher needs the {@code satisfying} adapter, as no recipe negates its assertion.
     */
    private static boolean needsSatisfying(Expression negated) {
        if (!(negated instanceof J.MethodInvocation) || !isHamcrestMatcher(negated)) {
            // a matcher of the project's own, which a later migration of custom matchers takes on
            return false;
        }
        J.MethodInvocation inner = (J.MethodInvocation) negated;
        return !NEGATABLE.contains(inner.getSimpleName()) || HamcrestMatcherToAssertJ.takesMatcher(inner);
    }

    private static boolean isValueMatcher(Expression matcher) {
        if (!(matcher instanceof J.MethodInvocation) || !isHamcrestMatcher(matcher)) {
            return false;
        }
        String name = ((J.MethodInvocation) matcher).getSimpleName();
        return ("equalTo".equals(name) || "is".equals(name)) && !HamcrestMatcherToAssertJ.takesMatcher((J.MethodInvocation) matcher);
    }

    /**
     * Awaitility's wait for a value that a Hamcrest matcher of the library matches, {@code until(supplier, matcher)} or
     * {@code untilAtomic(atomic, matcher)}. A matcher of the project's own is left to a later migration of custom
     * matchers, as it is in an assertion.
     */
    static final class AwaitilityCondition {
        private static final MethodMatcher UNTIL = new MethodMatcher(
                "org.awaitility.core.ConditionFactory until(java.util.concurrent.Callable, org.hamcrest.Matcher)");
        private static final MethodMatcher UNTIL_ATOMIC = new MethodMatcher(
                "org.awaitility.core.ConditionFactory untilAtomic(*, org.hamcrest.Matcher)");

        final Expression supplier;
        final J.MethodInvocation matcher;

        /**
         * Whether the supplier is an {@code AtomicInteger}, {@code AtomicLong}, {@code AtomicBoolean} or
         * {@code AtomicReference} of {@code untilAtomic(..)}.
         */
        final boolean atomic;

        /**
         * Whether the Awaitility the code compiles with has {@code untilAsserted(..)}, from Awaitility 3. Awaitility 2
         * has its {@code until(Runnable)} instead, and no {@code until(supplier, predicate)}.
         */
        final boolean untilAsserted;

        private AwaitilityCondition(Expression supplier, J.MethodInvocation matcher, boolean atomic, boolean untilAsserted) {
            this.supplier = supplier;
            this.matcher = matcher;
            this.atomic = atomic;
            this.untilAsserted = untilAsserted;
        }

        static @Nullable AwaitilityCondition of(J.MethodInvocation method) {
            boolean atomic = UNTIL_ATOMIC.matches(method);
            if (!(atomic || UNTIL.matches(method)) || method.getSelect() == null || method.getArguments().size() != 2) {
                return null;
            }
            Expression matcher = method.getArguments().get(1);
            if (!isHamcrestMatcher(matcher) || MockitoArgument.wrapsOwnMatcher(matcher)) {
                return null;
            }
            return new AwaitilityCondition(method.getArguments().get(0), (J.MethodInvocation) matcher, atomic,
                    hasUntilAsserted(method));
        }

        private static boolean hasUntilAsserted(J.MethodInvocation method) {
            JavaType.Method type = method.getMethodType();
            if (type == null) {
                return true;
            }
            for (JavaType.Method m : type.getDeclaringType().getMethods()) {
                if ("untilAsserted".equals(m.getName())) {
                    return true;
                }
            }
            return false;
        }

        /**
         * Whether the wait needs the predicate adapter, rather than {@code untilAsserted(..)}, which returns nothing:
         * where the value the wait returns is used, as anything but a statement of its own, or where the supplier can't
         * be read again on each poll as it was.
         */
        boolean needsPredicate(Cursor cursor) {
            return !(cursor.getParentTreeCursor().getValue() instanceof J.Block) || read(cursor) == null;
        }

        /**
         * The code of a template that reads the value as the supplier did, which {@code untilAsserted(..)} asserts on
         * each poll: the body of a lambda, the method a reference refers to called on its receiver, or a callable or
         * atomic called. {@code null} for a lambda with a block, and for a reference whose receiver is computed, which
         * a reference computes once and the call would on each poll.
         */
        @Nullable
        Read read(Cursor cursor) {
            if (atomic) {
                return isStable(supplier) ? new Read(supplier.printTrimmed(cursor) + ".get()", emptyList()) : null;
            }
            if (supplier instanceof J.Lambda) {
                J.Lambda lambda = (J.Lambda) supplier;
                boolean noParameters = lambda.getParameters().getParameters().stream().allMatch(J.Empty.class::isInstance);
                return noParameters && lambda.getBody() instanceof Expression ?
                        new Read("#{any()}", singletonList((Expression) lambda.getBody())) : null;
            }
            if (supplier instanceof J.MemberReference) {
                J.MemberReference reference = (J.MemberReference) supplier;
                Expression receiver = reference.getContaining();
                return isStable(receiver) && reference.getTypeParameters() == null &&
                       !"new".equals(reference.getReference().getSimpleName()) ?
                        new Read(receiver.printTrimmed(cursor) + "." + reference.getReference().getSimpleName() + "()", emptyList()) : null;
            }
            return isStable(supplier) ? new Read(supplier.printTrimmed(cursor) + ".call()", emptyList()) : null;
        }

        /**
         * The code of a template for the supplier that {@code until(supplier, predicate)} takes: the supplier as it was,
         * or a reference to the atomic's {@code get()}. {@code null} for an atomic that is computed.
         */
        @Nullable
        String supplierOfPredicate(Cursor cursor) {
            if (!atomic) {
                return "#{any()}";
            }
            return isStable(supplier) ? supplier.printTrimmed(cursor) + "::get" : null;
        }

        /**
         * Whether the expression is the same each time it is read: a variable, a field of one, {@code this} or a type.
         */
        private static boolean isStable(Expression expression) {
            if (expression instanceof J.Identifier) {
                return true;
            }
            if (expression instanceof J.FieldAccess) {
                return isStable(((J.FieldAccess) expression).getTarget());
            }
            return false;
        }

        static final class Read {
            final String code;
            final List<? extends Expression> arguments;

            Read(String code, List<? extends Expression> arguments) {
                this.code = code;
                this.arguments = arguments;
            }
        }
    }

    /**
     * A Hamcrest matcher of the library that a test passes to Mockito's {@code MockitoHamcrest.argThat(..)}, or to its
     * form for a primitive, such as {@code intThat(..)}. A matcher of the project's own is left to a later migration of
     * custom matchers, as it is in an assertion.
     */
    static final class MockitoArgument {
        final J.MethodInvocation call;
        final J.MethodInvocation matcher;

        /**
         * Mockito's own matcher that means the same, or {@code null} when the argument needs the adapter.
         */
        final @Nullable Direct direct;

        private MockitoArgument(J.MethodInvocation call, J.MethodInvocation matcher, @Nullable Direct direct) {
            this.call = call;
            this.matcher = matcher;
            this.direct = direct;
        }

        static @Nullable MockitoArgument of(J.MethodInvocation method) {
            if (!MOCKITO_HAMCREST.matches(method) || method.getArguments().size() != 1 ||
                !isHamcrestMatcher(method.getArguments().get(0)) || wrapsOwnMatcher(method.getArguments().get(0))) {
                return null;
            }
            J.MethodInvocation matcher = (J.MethodInvocation) method.getArguments().get(0);
            MockitoArgument argument = new MockitoArgument(method, matcher, Direct.of(matcher));
            return argument.direct == null && matchesAnyTypeArgument(matcher) ? null : argument;
        }

        /**
         * Whether the matcher is {@code is(..)} or {@code not(..)} of a matcher of the project's own, which would only
         * move into the adapter's lambda unchanged.
         */
        static boolean wrapsOwnMatcher(Expression matcher) {
            Expression current = matcher;
            while (current instanceof J.MethodInvocation && isHamcrestMatcher(current)) {
                J.MethodInvocation call = (J.MethodInvocation) current;
                List<Expression> args = arguments(call);
                if (!("is".equals(call.getSimpleName()) || "not".equals(call.getSimpleName())) ||
                    args.size() != 1 || !isMatcher(args.get(0))) {
                    return false;
                }
                current = args.get(0);
            }
            return current != matcher;
        }

        /**
         * The type the adapter's lambda declares the argument as, as source can name it. That is the type the matcher
         * matches, which {@code argThat(..)} returned, so that the call the argument is passed to resolves to the same
         * method. Where the matched type can't be named, it is the type the argument is passed, assigned or cast as,
         * and otherwise {@code null}, which leaves the type to inference.
         */
        @Nullable
        String expectedType(Cursor cursor) {
            return declarableName(lambdaType(cursor));
        }

        /**
         * The type of {@link #expectedType(Cursor)}, before its wildcards become their bounds.
         */
        @Nullable
        JavaType lambdaType(Cursor cursor) {
            JavaType matched = namedMatchedType(matcher);
            if (matched != null) {
                return matched;
            }
            JavaType expected = expected(cursor);
            return typeName(expected) == null ? null : expected;
        }

        /**
         * The primitive that the argument is passed as, such as {@code int}, or {@code null} when it is passed as an
         * object.
         */
        @Nullable
        String primitive(Cursor cursor) {
            JavaType expected = expected(cursor);
            if (!(expected instanceof JavaType.Primitive)) {
                return null;
            }
            JavaType.Primitive primitive = (JavaType.Primitive) expected;
            return primitive.isNumeric() || primitive == JavaType.Primitive.Boolean || primitive == JavaType.Primitive.Char ?
                    primitive.getKeyword() : null;
        }

        private @Nullable JavaType expected(Cursor cursor) {
            Cursor parent = cursor.getParentTreeCursor();
            Object tree = parent.getValue();
            if (tree instanceof J.Parentheses) {
                return null;
            }
            if (tree instanceof J.TypeCast) {
                return ((J.TypeCast) tree).getType();
            }
            if (tree instanceof J.VariableDeclarations.NamedVariable) {
                return ((J.VariableDeclarations.NamedVariable) tree).getType();
            }
            List<Expression> arguments;
            JavaType.Method method;
            if (tree instanceof J.MethodInvocation) {
                arguments = ((J.MethodInvocation) tree).getArguments();
                method = ((J.MethodInvocation) tree).getMethodType();
            } else if (tree instanceof J.NewClass) {
                arguments = ((J.NewClass) tree).getArguments();
                method = ((J.NewClass) tree).getMethodType();
            } else {
                return null;
            }
            int index = -1;
            for (int i = 0; i < arguments.size(); i++) {
                if (arguments.get(i) == call || arguments.get(i).getId().equals(call.getId())) {
                    index = i;
                }
            }
            if (method == null || index < 0) {
                return null;
            }
            List<JavaType> parameters = method.getParameterTypes();
            if (method.hasFlags(Flag.Varargs) && index >= parameters.size() - 1) {
                // the argument may be an element of the varargs, or the array of them
                return null;
            }
            return index < parameters.size() ? parameters.get(index) : null;
        }

        /**
         * Mockito's own matcher that means what a Hamcrest matcher does, as the code of a template after
         * {@code ArgumentMatchers.} and the arguments it takes.
         */
        static final class Direct {
            final String code;
            final List<Expression> arguments;

            private Direct(String code, List<Expression> arguments) {
                this.code = code;
                this.arguments = arguments;
            }

            static @Nullable Direct of(J.MethodInvocation matcher) {
                if (!isHamcrestMatcher(matcher)) {
                    return null;
                }
                List<Expression> args = arguments(matcher);
                Expression arg = args.size() == 1 ? args.get(0) : null;
                switch (matcher.getSimpleName()) {
                    case "is":
                        if (arg instanceof J.MethodInvocation && isMatcher(arg)) {
                            return of((J.MethodInvocation) arg);
                        }
                        // `is(value)` is `equalTo(value)`
                        return equalTo(arg);
                    case "equalTo":
                        return equalTo(arg);
                    case "instanceOf":
                    case "isA":
                    case "any":
                        return arg != null && TypeUtils.isOfClassType(arg.getType(), "java.lang.Class") ?
                                new Direct("isA(#{any(java.lang.Class)})", singletonList(arg)) : null;
                    case "nullValue":
                        return args.isEmpty() ? new Direct("isNull()", emptyList()) : null;
                    case "notNullValue":
                        return args.isEmpty() ? new Direct("notNull()", emptyList()) : null;
                    case "anything":
                        return args.isEmpty() ? new Direct("any()", emptyList()) : null;
                    case "sameInstance":
                    case "theInstance":
                        return arg != null ? new Direct("same(#{any()})", singletonList(arg)) : null;
                    case "containsString":
                        return arg != null && TypeUtils.isString(arg.getType()) ?
                                new Direct("contains(#{any(java.lang.String)})", singletonList(arg)) : null;
                    case "startsWith":
                    case "endsWith":
                        return arg != null && TypeUtils.isString(arg.getType()) ?
                                new Direct(matcher.getSimpleName() + "(#{any(java.lang.String)})", singletonList(arg)) : null;
                    default:
                        return null;
                }
            }

            private static @Nullable Direct equalTo(@Nullable Expression arg) {
                // `is(Type.class)` of Hamcrest 1 matched an instance of the type, and of Hamcrest 2 the class
                return arg == null || isMatcher(arg) || TypeUtils.isOfClassType(arg.getType(), "java.lang.Class") ?
                        null : new Direct("eq(#{any()})", singletonList(arg));
            }
        }
    }

    /**
     * A MockMvc expectation that takes a Hamcrest matcher of the library.
     */
    static final class MockMvcExpectation {
        enum Kind {
            JSON_PATH(HamcrestAdapterSource.JSON_PATH),
            HEADER(HamcrestAdapterSource.HEADER),
            CONTENT(HamcrestAdapterSource.CONTENT);

            /**
             * The method of {@code MockMvcResultMatchers} that starts the expectation, which the adapter is named for.
             */
            final String method;

            Kind(String method) {
                this.method = method;
            }
        }

        enum Form { JSON_PATH_MATCHER, JSON_PATH_VALUE, HEADER_STRING, CONTENT_STRING }

        final Kind kind;
        final Form form;

        /**
         * For a JSON path its expression and the arguments formatted into it, for a header its name.
         */
        final List<Expression> arguments;

        final J.MethodInvocation matcher;

        /**
         * The adapter that replaces the expectation, or {@code null} when MockMvc has an expectation that means the
         * same without a matcher.
         */
        final @Nullable String adapter;

        private MockMvcExpectation(Kind kind, Form form, List<Expression> arguments, J.MethodInvocation matcher,
                                   J.MethodInvocation expectation) {
            this.kind = kind;
            this.form = form;
            this.arguments = arguments;
            this.matcher = matcher;
            if (kind == Kind.JSON_PATH && isValueMatcher(matcher)) {
                adapter = null;
            } else if (kind == Kind.HEADER && isNotNull(matcher) && declaresExists(expectation)) {
                adapter = null;
            } else {
                adapter = kind.method;
            }
        }

        static @Nullable MockMvcExpectation of(J.MethodInvocation method) {
            List<Expression> args = method.getArguments();
            MockMvcExpectation expectation;
            if (MOCK_MVC_JSON_PATH_MATCHER.matches(method)) {
                expectation = of(method, Kind.JSON_PATH, Form.JSON_PATH_MATCHER, singletonList(args.get(0)), args.get(1));
            } else if (JSON_PATH_VALUE_MATCHER.matches(method) && method.getSelect() instanceof J.MethodInvocation &&
                       MOCK_MVC_JSON_PATH.matches(method.getSelect())) {
                List<Expression> pathArgs = new ArrayList<>();
                for (Expression arg : ((J.MethodInvocation) method.getSelect()).getArguments()) {
                    if (!(arg instanceof J.Empty)) {
                        pathArgs.add(arg);
                    }
                }
                expectation = of(method, Kind.JSON_PATH, Form.JSON_PATH_VALUE, pathArgs, args.get(0));
            } else if (HEADER_STRING_MATCHER.matches(method)) {
                expectation = of(method, Kind.HEADER, Form.HEADER_STRING, singletonList(args.get(0)), args.get(1));
            } else if (CONTENT_STRING_MATCHER.matches(method)) {
                expectation = of(method, Kind.CONTENT, Form.CONTENT_STRING, emptyList(), args.get(0));
            } else {
                return null;
            }
            return expectation;
        }

        private static @Nullable MockMvcExpectation of(J.MethodInvocation expectation, Kind kind, Form form,
                                                       List<Expression> arguments, Expression matcher) {
            // not a matcher of the project's own, but for JHipster's, which become requirements the adapters take
            if (!(isHamcrestMatcher(matcher) || JHipsterMatchersToAssertJ.JHipsterMatcher.of(matcher) != null) ||
                (kind != Kind.CONTENT && arguments.isEmpty())) {
                return null;
            }
            MockMvcExpectation mockMvc = new MockMvcExpectation(kind, form, arguments, (J.MethodInvocation) matcher, expectation);
            // the adapter of a JSON path takes a `Consumer`, in which the expected value can't be computed where
            // that throws a checked exception
            return HamcrestAdapterSource.JSON_PATH.equals(mockMvc.adapter) && throwsCheckedException(matcher) ? null : mockMvc;
        }

        private static boolean throwsCheckedException(Expression expression) {
            return new JavaIsoVisitor<AtomicBoolean>() {
                @Override
                public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, AtomicBoolean found) {
                    check(method.getMethodType(), found);
                    return super.visitMethodInvocation(method, found);
                }

                @Override
                public J.NewClass visitNewClass(J.NewClass newClass, AtomicBoolean found) {
                    check(newClass.getMethodType(), found);
                    return super.visitNewClass(newClass, found);
                }

                private void check(JavaType.@Nullable Method method, AtomicBoolean found) {
                    if (method != null) {
                        for (JavaType thrown : method.getThrownExceptions()) {
                            if (!TypeUtils.isAssignableTo("java.lang.RuntimeException", thrown) &&
                                !TypeUtils.isAssignableTo("java.lang.Error", thrown)) {
                                found.set(true);
                            }
                        }
                    }
                }
            }.reduce(expression, new AtomicBoolean()).get();
        }

        /**
         * Whether the project's MockMvc has {@code header().exists(name)}, which Spring added in 5.0.
         */
        private static boolean declaresExists(J.MethodInvocation expectation) {
            JavaType.Method type = expectation.getMethodType();
            if (type == null) {
                return false;
            }
            for (JavaType.Method method : type.getDeclaringType().getMethods()) {
                if ("exists".equals(method.getName()) && method.getParameterTypes().size() == 1) {
                    return true;
                }
            }
            return false;
        }

        /**
         * Whether the matcher is {@code notNullValue()} or {@code not(nullValue())}.
         */
        private static boolean isNotNull(J.MethodInvocation matcher) {
            if ("notNullValue".equals(matcher.getSimpleName()) && matcher.getArguments().stream().allMatch(J.Empty.class::isInstance)) {
                return true;
            }
            if ("not".equals(matcher.getSimpleName()) && matcher.getArguments().size() == 1 &&
                matcher.getArguments().get(0) instanceof J.MethodInvocation && isHamcrestMatcher(matcher.getArguments().get(0))) {
                J.MethodInvocation negated = (J.MethodInvocation) matcher.getArguments().get(0);
                return "nullValue".equals(negated.getSimpleName()) && negated.getArguments().stream().allMatch(J.Empty.class::isInstance);
            }
            return false;
        }

        /**
         * The type the adapter's lambda declares the value as: what the matcher matches, with a list for the
         * iterables and collections that a JSON array is read as.
         */
        String valueType() {
            if (kind != Kind.JSON_PATH) {
                return "String";
            }
            JHipsterMatchersToAssertJ.JHipsterMatcher jHipster = JHipsterMatchersToAssertJ.JHipsterMatcher.of(matcher);
            if (jHipster != null) {
                return jHipster.valueType;
            }
            JavaType.Parameterized matcherType = TypeUtils.asParameterized(matcher.getType());
            if (matcherType == null || matcherType.getTypeParameters().size() != 1) {
                return "Object";
            }
            JavaType matched = bound(matcherType.getTypeParameters().get(0));
            JavaType.Parameterized parameterized = TypeUtils.asParameterized(matched);
            if (parameterized != null && parameterized.getTypeParameters().size() == 1 &&
                (TypeUtils.isOfClassType(parameterized, "java.lang.Iterable") ||
                 TypeUtils.isOfClassType(parameterized, "java.util.Collection") ||
                 TypeUtils.isOfClassType(parameterized, "java.util.List"))) {
                return "java.util.List<" + nameOrObject(bound(parameterized.getTypeParameters().get(0))) + ">";
            }
            if (parameterized != null && parameterized.getTypeParameters().size() == 2 &&
                TypeUtils.isOfClassType(parameterized, "java.util.Map")) {
                return "java.util.Map<" + nameOrObject(bound(parameterized.getTypeParameters().get(0))) + ", " +
                       nameOrObject(bound(parameterized.getTypeParameters().get(1))) + ">";
            }
            return nameOrObject(matched);
        }

        private static String nameOrObject(@Nullable JavaType type) {
            String name = type == null ? null : typeName(type);
            return name == null || name.contains("?") ? "Object" : name;
        }

        /**
         * The bound of a wildcard, as a lambda parameter can't be declared with a wildcard; nothing for a type
         * variable, which the value can be of any type for.
         */
        static @Nullable JavaType bound(JavaType type) {
            if (type instanceof JavaType.GenericTypeVariable) {
                JavaType.GenericTypeVariable variable = (JavaType.GenericTypeVariable) type;
                return "?".equals(variable.getName()) && variable.getBounds().size() == 1 ? bound(variable.getBounds().get(0)) : null;
            }
            return type;
        }
    }

    static boolean isHamcrestMatcher(Expression expression) {
        if (!(expression instanceof J.MethodInvocation)) {
            return false;
        }
        JavaType.Method type = ((J.MethodInvocation) expression).getMethodType();
        if (type == null) {
            return false;
        }
        String owner = type.getDeclaringType().getFullyQualifiedName();
        return owner.startsWith("org.hamcrest.") && !owner.startsWith("org.hamcrest.MatcherAssert") &&
               !owner.startsWith("org.hamcrest.junit.");
    }

    private static boolean isMatcher(Expression expression) {
        return TypeUtils.isAssignableTo("org.hamcrest.Matcher", expression.getType());
    }

    private static boolean allMatchers(List<Expression> args) {
        for (Expression arg : args) {
            if (!isMatcher(arg)) {
                return false;
            }
        }
        return !args.isEmpty();
    }

    /**
     * The type a matcher matches, written as source, when it is a type that can be named.
     */
    private static @Nullable String matchedType(Expression matcher) {
        JavaType.Parameterized matcherType = TypeUtils.asParameterized(matcher.getType());
        if (matcherType == null || matcherType.getTypeParameters().size() != 1) {
            return null;
        }
        return nameable(matcherType.getTypeParameters().get(0));
    }

    /**
     * The type of the property that {@code hasProperty(name, matcher)} reads, which its matcher matches. Without it,
     * the generic {@code property(..)} would match several of AssertJ's overloads of {@code assertThat}. A wildcard,
     * such as that of {@code hasItem(..)}'s {@code Iterable<? super T>}, gives way to its bound, and a matcher of any
     * value, such as {@code allOf(..)} of {@code hasProperty(..)}, matches an {@code Object}.
     */
    private static @Nullable String propertyType(Expression matcher) {
        String name = matchedType(matcher);
        if (name != null) {
            return name;
        }
        JavaType.Parameterized matcherType = TypeUtils.asParameterized(matcher.getType());
        if (matcherType == null || matcherType.getTypeParameters().size() != 1) {
            return null;
        }
        JavaType matched = matcherType.getTypeParameters().get(0);
        if (matched instanceof JavaType.GenericTypeVariable) {
            return "Object";
        }
        String full = typeName(matched);
        return full == null ? null : full.replaceAll("\\? (extends|super) ", "").replaceAll("\\?(?=[,>])", "Object");
    }

    private static @Nullable String elementType(@Nullable JavaType type) {
        JavaType.Parameterized parameterized = TypeUtils.asParameterized(type);
        if (parameterized == null || parameterized.getTypeParameters().size() != 1 ||
            !TypeUtils.isAssignableTo("java.util.Collection", parameterized)) {
            return null;
        }
        return nameable(parameterized.getTypeParameters().get(0));
    }

    private static @Nullable String nameable(@Nullable JavaType type) {
        if (type instanceof JavaType.Class && !(type instanceof JavaType.Parameterized)) {
            String name = ((JavaType.Class) type).getFullyQualifiedName();
            // `java.lang` needs no import, so the name stays as short as the source would write it
            return name.startsWith("java.lang.") && name.indexOf('.', "java.lang.".length()) < 0 ?
                    name.substring("java.lang.".length()) : name.replace('$', '.');
        }
        return null;
    }

    /**
     * Shortens the fully qualified names of the types the compilation unit imports in the code of a template, which only has the names this recipe writes, such as the type argument of an adapter.
     * A type that the template parser doesn't know, such as one of the project, isn't shortened after the template
     * is applied.
     */
    static String shortenImportedTypeNames(String code, J.CompilationUnit cu, Set<String> shortened) {
        Map<String, String> simpleNames = new HashMap<>();
        for (J.Import anImport : cu.getImports()) {
            if (!anImport.isStatic() && !"*".equals(anImport.getQualid().getSimpleName())) {
                simpleNames.put(anImport.getTypeName().replace('$', '.'), anImport.getQualid().getSimpleName());
            }
        }
        // a template's parameters, #{any(..)}, name their types in full, which the template resolves without imports
        StringBuilder result = new StringBuilder();
        Matcher parameter = TEMPLATE_PARAMETER.matcher(code);
        int from = 0;
        while (parameter.find()) {
            result.append(shorten(code.substring(from, parameter.start()), simpleNames, shortened)).append(parameter.group());
            from = parameter.end();
        }
        return result.append(shorten(code.substring(from), simpleNames, shortened)).toString();
    }

    private static final Pattern TEMPLATE_PARAMETER = Pattern.compile("#\\{[^}]*}");

    private static String shorten(String code, Map<String, String> simpleNames, Set<String> shortened) {
        String result = code;
        for (Map.Entry<String, String> name : simpleNames.entrySet()) {
            String replaced = result.replaceAll("(?<![\\w.])" + Pattern.quote(name.getKey()) + "(?![\\w])", name.getValue());
            if (!replaced.equals(result)) {
                shortened.add(name.getKey());
                result = replaced;
            }
        }
        return result;
    }

    /**
     * Whether the code is a {@code .satisfies(arg -> MatcherAssert.assertThat(arg, ..))} that passes the value asserted
     * on to a Hamcrest assertion, rather than a feature of it such as {@code arg.size()}.
     */
    private static boolean passesTheLambdaParameterOn(String suffix) {
        String prefix = ".satisfies(";
        int arrow = suffix.indexOf(" -> ");
        if (!suffix.startsWith(prefix) || arrow < 0) {
            return false;
        }
        String parameter = suffix.substring(prefix.length(), arrow);
        return suffix.contains(HAMCREST_ASSERT_THAT + parameter + ",");
    }

    private static boolean isAttributed(J.Import anImport) {
        J.FieldAccess qualid = anImport.getQualid();
        JavaType type = anImport.isStatic() ? qualid.getTarget().getType() : qualid.getType();
        return type != null && !(type instanceof JavaType.Unknown);
    }

    /**
     * The type a matcher matches, when source can name it and it says more than {@code Object}.
     */
    static @Nullable JavaType namedMatchedType(J.MethodInvocation matcher) {
        JavaType.Parameterized matcherType = TypeUtils.asParameterized(matcher.getType());
        if (matcherType == null || matcherType.getTypeParameters().size() != 1) {
            return null;
        }
        JavaType matched = MockMvcExpectation.bound(matcherType.getTypeParameters().get(0));
        String name = typeName(matched);
        return name == null || "Object".equals(name) ? null : matched;
    }

    /**
     * The name a lambda declares its parameter with for a type, whose type arguments' wildcards become their bounds,
     * as AssertJ's assertions of a collection can't take an element of a {@code ? super} type.
     */
    static @Nullable String declarableName(@Nullable JavaType type) {
        String name = typeName(type);
        return name == null ? null : name.replace("? super ", "").replace("? extends ", "");
    }

    /**
     * Whether the matcher matches a type with a type argument of any type, such as {@code contains(array)} does
     * {@code Iterable<?>}, which no AssertJ assertion can take the elements of, and which can't be declared
     * {@code Iterable<Object>} where the value is cast to a collection of a type of its own.
     */
    static boolean matchesAnyTypeArgument(J.MethodInvocation matcher) {
        JavaType.Parameterized matcherType = TypeUtils.asParameterized(matcher.getType());
        if (matcherType == null || matcherType.getTypeParameters().size() != 1) {
            return false;
        }
        String name = declarableName(MockMvcExpectation.bound(matcherType.getTypeParameters().get(0)));
        return name != null && name.contains("?");
    }

    private static String[] withStubs(String adapterSource, String[] stubs) {
        String[] sources = new String[stubs.length + 1];
        sources[0] = adapterSource;
        System.arraycopy(stubs, 0, sources, 1, stubs.length);
        return sources;
    }

    /**
     * The replacement of a call with the receiver of the original, as it was written, which a template that writes
     * the receiver anew formats again, such as a chain of calls written one per line.
     */
    static J.MethodInvocation withSelectLayoutOf(J.MethodInvocation replaced, J.MethodInvocation original) {
        return original.getPadding().getSelect() == null || replaced.getPadding().getSelect() == null ? replaced :
                replaced.getPadding().withSelect(original.getPadding().getSelect());
    }

    /**
     * The sources of empty classes of the project's own types that a type names, itself or as a type argument, which
     * the adapter's lambda declares its parameter as, so that the template's parser types the parameter and its uses.
     * A nested type is declared in each of the types it is nested in. Types of the JDK, and types the compilation unit
     * declares, which the template knows of, have none. So do types of the unnamed package, which no stub can declare
     * apart from the compilation unit.
     */
    static String[] stubsOf(@Nullable JavaType type, J.CompilationUnit cu) {
        Set<String> declared = new HashSet<>();
        for (JavaType.FullyQualified t : declaredTypes(cu)) {
            declared.add(t.getFullyQualifiedName());
        }
        // each top level type, with the types nested in it that the stubs need
        Map<String, Map<String, Object>> topLevel = new TreeMap<>();
        Map<String, String> packages = new HashMap<>();
        collectStubbed(type, declared, topLevel, packages, new HashSet<>());
        List<String> sources = new ArrayList<>();
        for (Map.Entry<String, Map<String, Object>> top : topLevel.entrySet()) {
            StringBuilder source = new StringBuilder("package ").append(packages.get(top.getKey())).append(";\n");
            appendStub(source, top.getKey().substring(top.getKey().lastIndexOf('.') + 1), top.getValue(), true);
            sources.add(source.toString());
        }
        return sources.toArray(new String[0]);
    }

    @SuppressWarnings("unchecked")
    private static void collectStubbed(@Nullable JavaType type, Set<String> declared, Map<String, Map<String, Object>> topLevel,
                                       Map<String, String> packages, Set<JavaType> seen) {
        if (type == null || !seen.add(type)) {
            return;
        }
        if (type instanceof JavaType.Parameterized) {
            for (JavaType parameter : ((JavaType.Parameterized) type).getTypeParameters()) {
                collectStubbed(parameter, declared, topLevel, packages, seen);
            }
            collectStubbed(((JavaType.Parameterized) type).getType(), declared, topLevel, packages, seen);
            return;
        }
        if (type instanceof JavaType.GenericTypeVariable) {
            for (JavaType bound : ((JavaType.GenericTypeVariable) type).getBounds()) {
                collectStubbed(bound, declared, topLevel, packages, seen);
            }
            return;
        }
        if (type instanceof JavaType.Array) {
            collectStubbed(((JavaType.Array) type).getElemType(), declared, topLevel, packages, seen);
            return;
        }
        if (!(type instanceof JavaType.Class)) {
            return;
        }
        JavaType.FullyQualified fq = (JavaType.FullyQualified) type;
        if (fq.getFullyQualifiedName().startsWith("java.") || fq.getPackageName().isEmpty() ||
            declared.contains(fq.getFullyQualifiedName())) {
            return;
        }
        Deque<JavaType.FullyQualified> enclosing = new ArrayDeque<>();
        for (JavaType.FullyQualified t = fq; t != null; t = t.getOwningClass()) {
            enclosing.push(t);
        }
        JavaType.FullyQualified top = enclosing.pop();
        packages.put(top.getFullyQualifiedName(), top.getPackageName());
        Map<String, Object> nested = topLevel.computeIfAbsent(top.getFullyQualifiedName(), k -> new TreeMap<>());
        arityOf(nested, top);
        for (JavaType.FullyQualified t : enclosing) {
            String name = t.getClassName().substring(t.getClassName().lastIndexOf('.') + 1);
            nested = (Map<String, Object>) nested.computeIfAbsent(name, k -> new TreeMap<String, Object>());
            arityOf(nested, t);
        }
    }

    @SuppressWarnings("unchecked")
    /**
     * The key under which a stub's map holds the number of type parameters of its type, which no name of a type has.
     */
    private static final String ARITY = "<>";

    /**
     * Records how many type parameters the type has, so that its stub declares as many, and a type argument of it
     * in the template names a type that takes them.
     */
    private static void arityOf(Map<String, Object> stub, JavaType.FullyQualified type) {
        if (!type.getTypeParameters().isEmpty()) {
            stub.put(ARITY, type.getTypeParameters().size());
        }
    }

    private static void appendStub(StringBuilder source, String name, Map<String, Object> nested, boolean top) {
        source.append(top ? "public class " : "public static class ").append(name);
        Object arity = nested.get(ARITY);
        if (arity != null) {
            StringJoiner parameters = new StringJoiner(", ", "<", ">");
            for (int i = 0; i < (Integer) arity; i++) {
                parameters.add("T" + i);
            }
            source.append(parameters);
        }
        source.append(" {\n");
        for (Map.Entry<String, Object> type : nested.entrySet()) {
            if (!ARITY.equals(type.getKey())) {
                appendStub(source, type.getKey(), (Map<String, Object>) type.getValue(), false);
            }
        }
        source.append("}\n");
    }

    private static List<JavaType.FullyQualified> declaredTypes(J.CompilationUnit cu) {
        List<JavaType.FullyQualified> declared = new ArrayList<>();
        new JavaIsoVisitor<List<JavaType.FullyQualified>>() {
            @Override
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, List<JavaType.FullyQualified> found) {
                if (classDecl.getType() != null) {
                    found.add(classDecl.getType());
                }
                return super.visitClassDeclaration(classDecl, found);
            }
        }.visit(cu, declared);
        return declared;
    }

    /**
     * The type as source code can name it, boxing a primitive, or null when it has no such name, such as a capture
     * or a type variable.
     */
    static @Nullable String typeName(@Nullable JavaType type) {
        if (type instanceof JavaType.Primitive) {
            JavaType.Primitive primitive = (JavaType.Primitive) type;
            return primitive == JavaType.Primitive.String ? "String" :
                    primitive.isNumeric() || primitive == JavaType.Primitive.Boolean || primitive == JavaType.Primitive.Char ?
                            boxed(primitive) : null;
        }
        if (type instanceof JavaType.Array) {
            String element = typeName(((JavaType.Array) type).getElemType());
            return element == null ? null : element + "[]";
        }
        if (type instanceof JavaType.Parameterized) {
            JavaType.Parameterized parameterized = (JavaType.Parameterized) type;
            StringJoiner parameters = new StringJoiner(", ", "<", ">");
            for (JavaType parameter : parameterized.getTypeParameters()) {
                String name = typeArgumentName(parameter);
                if (name == null) {
                    return null;
                }
                parameters.add(name);
            }
            String raw = nameable(parameterized.getType());
            return raw == null ? null : raw + parameters;
        }
        return nameable(type);
    }

    /**
     * A type argument, which can be a wildcard such as {@code ?} or {@code ? extends Number} too.
     */
    private static @Nullable String typeArgumentName(JavaType type) {
        if (type instanceof JavaType.GenericTypeVariable && "?".equals(((JavaType.GenericTypeVariable) type).getName())) {
            JavaType.GenericTypeVariable wildcard = (JavaType.GenericTypeVariable) type;
            if (wildcard.getVariance() == JavaType.GenericTypeVariable.Variance.INVARIANT || wildcard.getBounds().isEmpty()) {
                return "?";
            }
            if (wildcard.getBounds().size() != 1) {
                return null;
            }
            String bound = typeName(wildcard.getBounds().get(0));
            return bound == null ? null :
                    (wildcard.getVariance() == JavaType.GenericTypeVariable.Variance.COVARIANT ? "? extends " : "? super ") + bound;
        }
        return typeName(type);
    }

    private static String boxed(JavaType.Primitive primitive) {
        switch (primitive) {
            case Boolean:
                return "Boolean";
            case Byte:
                return "Byte";
            case Char:
                return "Character";
            case Double:
                return "Double";
            case Float:
                return "Float";
            case Int:
                return "Integer";
            case Long:
                return "Long";
            default:
                return "Short";
        }
    }

    static @Nullable String sourceSetKey(J.CompilationUnit cu) {
        JavaSourceSet sourceSet = cu.getMarkers().findFirst(JavaSourceSet.class).orElse(null);
        JavaProject project = cu.getMarkers().findFirst(JavaProject.class).orElse(null);
        if (sourceSet == null) {
            return "";
        }
        return (project == null ? "" : project.getProjectName()) + ":" + sourceSet.getName();
    }

    static boolean isGeneratedAdapters(J.CompilationUnit cu) {
        return cu.getClasses().size() == 1 && CLASS_NAME.equals(cu.getClasses().get(0).getSimpleName()) &&
               cu.printAll().contains(MARKER);
    }

    static class Rewrite {
        static final Rewrite REMOVE = new Rewrite("", emptyList(), emptySet(), true);

        final String suffix;
        final List<? extends Expression> args;
        final Set<String> adapters;
        final boolean remove;

        Rewrite(String suffix, List<? extends Expression> args) {
            this(suffix, args, emptySet(), false);
        }

        Rewrite(String suffix, List<? extends Expression> args, Set<String> adapters) {
            this(suffix, args, adapters, false);
        }

        private Rewrite(String suffix, List<? extends Expression> args, Set<String> adapters, boolean remove) {
            this.suffix = suffix;
            this.args = args;
            this.adapters = adapters;
            this.remove = remove;
        }
    }
}
