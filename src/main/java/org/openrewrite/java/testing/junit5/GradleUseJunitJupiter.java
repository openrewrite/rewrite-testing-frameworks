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
package org.openrewrite.java.testing.junit5;

import lombok.EqualsAndHashCode;
import lombok.RequiredArgsConstructor;
import lombok.Value;
import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Parser;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.ScanningRecipe;
import org.openrewrite.SourceFile;
import org.openrewrite.Tree;
import org.openrewrite.TreeVisitor;
import org.openrewrite.gradle.GradleParser;
import org.openrewrite.gradle.IsBuildGradle;
import org.openrewrite.gradle.marker.GradleProject;
import org.openrewrite.groovy.tree.G;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JavaSourceFile;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Statement;
import org.openrewrite.java.tree.TypeUtils;
import org.openrewrite.kotlin.tree.K;
import org.openrewrite.tree.ParseError;

import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static java.util.Collections.singletonList;
import static java.util.Objects.requireNonNull;
import static org.openrewrite.internal.ListUtils.concat;

@Value
@EqualsAndHashCode(callSuper = false)
public class GradleUseJunitJupiter extends ScanningRecipe<GradleUseJunitJupiter.Accumulator> {
    String displayName = "Gradle `Test` use JUnit Jupiter";

    String description = "By default Gradle's `Test` tasks use JUnit 4. " +
                "Gradle `Test` tasks must be configured with `useJUnitPlatform()` to run JUnit Jupiter tests. " +
                "This recipe adds the `useJUnitPlatform()` method call to the configuration of all `Test` tasks in `build.gradle` and `build.gradle.kts` files, " +
                "or to the `test` task alone when the build also uses TestNG or configures JUnit 4 options. " +
                "Nothing is added when the Gradle build already runs every `Test` task on the JUnit Platform, " +
                "whether that comes from this build script, a convention plugin, shared build logic, an applied script, " +
                "or a plugin from another repository: the Gradle project marker records the test framework that Gradle resolved " +
                "for each `Test` task. For LSTs built without that information, " +
                "precompiled script plugins and applied scripts among the analyzed sources are inspected instead; " +
                "a plugin that cannot be inspected that way, such as a published one, is not recognized and the call is still added.";

    @Override
    public Accumulator getInitialValue(ExecutionContext ctx) {
        return new Accumulator();
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getScanner(Accumulator acc) {
        return new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (!(tree instanceof JavaSourceFile)) {
                    return tree;
                }
                JavaSourceFile cu = (JavaSourceFile) tree;
                String path = cu.getSourcePath().toString().replace('\\', '/');
                if (!path.endsWith(".gradle") && !path.endsWith(".gradle.kts")) {
                    return tree;
                }
                ScriptInfo info = describe(cu);
                acc.scriptsByPath.put(cu.getSourcePath().normalize(), info);
                Matcher m = PRECOMPILED_SCRIPT_PLUGIN.matcher(path);
                if (m.matches()) {
                    String pluginId = m.group(1).replace('/', '.');
                    acc.pluginsById.put(pluginId, info);
                }
                return tree;
            }
        };
    }

    // Precompiled script plugins, whose id is the file name
    private static final Pattern PRECOMPILED_SCRIPT_PLUGIN = Pattern.compile("(?:.*/)?src/main/(?:groovy|kotlin)/(.+?)\\.gradle(?:\\.kts)?");

    public static class Accumulator {
        final Map<String, ScriptInfo> pluginsById = new HashMap<>();
        final Map<Path, ScriptInfo> scriptsByPath = new HashMap<>();
    }

    static class ScriptInfo {
        boolean junitPlatform;
        final Set<String> appliedPlugins = new LinkedHashSet<>();
        final Set<Path> appliedScripts = new LinkedHashSet<>();
    }

    private static ScriptInfo describe(JavaSourceFile cu) {
        Path dir = cu.getSourcePath().getParent();
        ScriptInfo info = new ScriptInfo();
        new JavaIsoVisitor<ScriptInfo>() {
            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation m, ScriptInfo i) {
                String name = m.getSimpleName();
                if ("useJUnitPlatform".equals(name) || "useJUnitJupiter".equals(name)) {
                    i.junitPlatform = true;
                } else if ("id".equals(name) && m.getArguments().size() == 1) {
                    String id = stringValue(m.getArguments().get(0), getCursor());
                    if (id != null) {
                        i.appliedPlugins.add(id);
                    }
                } else if ("apply".equals(name)) {
                                        for (Expression arg : m.getArguments()) {
                        collectApply(arg, i, dir, getCursor());
                    }
                }
                return super.visitMethodInvocation(m, i);
            }
        }.visit(cu, info);
        return info;
    }

    // apply plugin: 'x', apply from: 'x.gradle', apply(plugin = "x"), apply(from = "x.gradle")
    private static void collectApply(Expression arg, ScriptInfo info, @Nullable Path dir, Cursor cursor) {
        if (arg instanceof G.MapLiteral) {
            for (G.MapEntry entry : ((G.MapLiteral) arg).getElements()) {
                collectApply(entry, info, dir, cursor);
            }
            return;
        }
        String key;
        Expression value;
        if (arg instanceof G.MapEntry) {
            key = stringValue(((G.MapEntry) arg).getKey(), cursor);
            value = ((G.MapEntry) arg).getValue();
        } else if (arg instanceof J.Assignment && ((J.Assignment) arg).getVariable() instanceof J.Identifier) {
            key = ((J.Identifier) ((J.Assignment) arg).getVariable()).getSimpleName();
            value = ((J.Assignment) arg).getAssignment();
        } else {
            return;
        }
        String text = stringValue(value, cursor);
        if (key == null || text == null) {
            return;
        }
        if ("plugin".equals(key)) {
            info.appliedPlugins.add(text);
        } else if ("from".equals(key)) {
            Path script;
            if (text.startsWith("$rootDir/") || text.startsWith("${rootDir}/")) {
                script = Paths.get(text.substring(text.indexOf('/') + 1));
            } else if (text.contains("$")) {
                return; // not statically resolvable
            } else {
                script = dir == null ? Paths.get(text) : dir.resolve(text);
            }
            info.appliedScripts.add(script.normalize());
        }
    }

    private static @Nullable String stringValue(Expression e, Cursor cursor) {
        if (e instanceof J.Literal) {
            Object v = ((J.Literal) e).getValue();
            return v instanceof String ? (String) v : null;
        }
        // GString and Kotlin string templates
        String printed = e.printTrimmed(cursor);
        if (printed.length() >= 2 && (printed.charAt(0) == '"' || printed.charAt(0) == '\'') &&
            printed.charAt(printed.length() - 1) == printed.charAt(0)) {
            return printed.substring(1, printed.length() - 1);
        }
        return null;
    }

    // The marker covers plugins from other repositories; without it, look for `useJUnitPlatform()` in applied local plugins and scripts
    private static boolean providedByBuildLogic(JavaSourceFile cu, Accumulator acc) {
        GradleProject gradleProject = cu.getMarkers().findFirst(GradleProject.class).orElse(null);
        if (gradleProject != null && gradleProject.getTestFrameworks() != null) {
            return gradleProject.allTestTasksUseJUnitPlatform();
        }
        ScriptInfo start = describe(cu);
        Deque<ScriptInfo> todo = new ArrayDeque<>();
        Set<ScriptInfo> seen = new HashSet<>();
        todo.push(start);
        while (!todo.isEmpty()) {
            ScriptInfo current = todo.pop();
            if (!seen.add(current)) {
                continue;
            }
            for (String id : current.appliedPlugins) {
                ScriptInfo plugin = acc.pluginsById.get(id);
                if (plugin != null) {
                    if (plugin.junitPlatform) {
                        return true;
                    }
                    todo.push(plugin);
                }
            }
            for (Path script : current.appliedScripts) {
                ScriptInfo applied = acc.scriptsByPath.get(script);
                if (applied != null) {
                    if (applied.junitPlatform) {
                        return true;
                    }
                    todo.push(applied);
                }
            }
        }
        return false;
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(Accumulator acc) {
        // Avoid adding a new test configuration to script plugins as it may be added too broadly to all scripts
        return Preconditions.check(new IsBuildGradle<>(true), new TreeVisitor<Tree, ExecutionContext>() {
            @Override
            public @Nullable Tree visit(@Nullable Tree tree, ExecutionContext ctx) {
                if (!(tree instanceof JavaSourceFile)) {
                    return tree;
                }
                JavaSourceFile compilationUnit = (JavaSourceFile) tree;
                if (!hasJavaBasePlugin(compilationUnit) || containsJUnitPlatformInvocation(compilationUnit) || providedByBuildLogic(compilationUnit, acc) || testTaskUsesOtherTestFramework(compilationUnit)) {
                    return compilationUnit;
                }
                // If anywhere in the tree there is a useJunit() we can swap it out for useJUnitPlatform() and be done in one step
                JavaSourceFile cu = (JavaSourceFile) new UpdateExistingUseJunit4().visitNonNull(compilationUnit, ctx, getCursor());
                if (cu != compilationUnit) {
                    return cu;
                }
                // No useJUnit(), but there might already be configuration of a Test task, add useJUnitPlatform() to it
                boolean onlyTestTask = usesOtherTestFramework(cu);
                cu = (JavaSourceFile) new AddJUnitPlatformToExistingTestDsl(onlyTestTask).visitNonNull(cu, ctx, getCursor());
                if (cu != compilationUnit) {
                    return cu;
                }

                // No existing test task configuration seems to exist, add a whole new one
                return addUseJUnitPlatform(cu, new Cursor(getCursor(), cu), onlyTestTask, ctx);
            }
        });
    }

    private static Boolean hasJavaBasePlugin(JavaSourceFile compilationUnit) {
        return compilationUnit.getMarkers().findFirst(GradleProject.class)
                .map(gp -> gp.getPlugins().stream().anyMatch(it ->
                        it.getFullyQualifiedClassName().contains("org.gradle.api.plugins.JavaBasePlugin")))
                .orElse(false);
    }

    private static boolean containsJUnitPlatformInvocation(JavaSourceFile cu) {
        return new JavaIsoVisitor<AtomicBoolean>() {
            @Override
            public @Nullable J preVisit(J tree, AtomicBoolean found) {
                if (found.get()) {
                    stopAfterPreVisit();
                    return tree;
                }
                return super.preVisit(tree, found);
            }

            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation m, AtomicBoolean found) {
                if (USE_JUNIT_PLATFORM.matches(m) || SUITE_USE_JUNIT_JUPITER.matches(m)) {
                    found.set(true);
                    return m;
                }
                return super.visitMethodInvocation(m, found);
            }
        }.reduce(cu, new AtomicBoolean(false)).get();
    }

    private static class UpdateExistingUseJunit4 extends JavaIsoVisitor<ExecutionContext> {
        @Override
        public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
            J.MethodInvocation m = super.visitMethodInvocation(method, ctx);
            if (USE_JUNIT.matches(m) && !hasArguments(m)) {
                // A JVM test suite has no `useJUnitPlatform()`, but selects JUnit Jupiter instead
                String replacement = SUITE_USE_JUNIT.matches(m) ? "useJUnitJupiter" : "useJUnitPlatform";
                JavaType.Method replacementType = Optional.ofNullable(m.getMethodType())
                        .map(JavaType.Method::getDeclaringType)
                        .flatMap(declaringType -> declaringType.getMethods().stream().filter(it -> replacement.equals(it.getName()) && it.getParameterTypes().isEmpty()).findFirst())
                        .orElse(null);
                return m.withName(m.getName().withSimpleName(replacement)).withMethodType(replacementType);
            }
            return m;
        }
    }

    private static JavaSourceFile addUseJUnitPlatform(JavaSourceFile cu, Cursor cursor, boolean onlyTestTask, ExecutionContext ctx) {
        J.MethodInvocation task = createTaskUseJUnitPlatform(cursor, ctx, onlyTestTask ? TestTasks.TEST : TestTasks.ALL_CONFIGURE_EACH).orElse(null);
        if (cu instanceof K.CompilationUnit) {
            K.CompilationUnit kcu = (K.CompilationUnit) cu;
            return kcu.withStatements(ListUtils.mapFirst(kcu.getStatements(), script -> ((J.Block) script).withStatements(concat(((J.Block) script).getStatements(), task))));
        }
        G.CompilationUnit gcu = (G.CompilationUnit) cu;
        return gcu.withStatements(concat(gcu.getStatements(), task));
    }

    private static final MethodMatcher USE_JUNIT_PLATFORM = new MethodMatcher("org.gradle..* useJUnitPlatform(..)");
    private static final MethodMatcher USE_TESTNG = new MethodMatcher("org.gradle..* useTestNG(..)");
    private static final MethodMatcher USE_JUNIT = new MethodMatcher("org.gradle..* useJUnit(..)");
    private static final MethodMatcher SUITE_USE_JUNIT = new MethodMatcher("org.gradle.api.plugins.jvm.JvmTestSuite useJUnit(..)");
    private static final MethodMatcher NAMED = new MethodMatcher("org.gradle..* named(..)");
    private static final MethodMatcher WITH_TYPE = new MethodMatcher("org.gradle..* withType(..)");
    private static final MethodMatcher CONFIGURE_EACH = new MethodMatcher("org.gradle..* configureEach(..)");
    private static final MethodMatcher SUITE_USE_JUNIT_JUPITER = new MethodMatcher("org.gradle.api.plugins.jvm.JvmTestSuite useJUnitJupiter(..)");

    // A `Test` task switched to TestNG, or to JUnit 4 with options or a version that `UpdateExistingUseJunit4` leaves alone,
    // would silently run no tests once `useJUnitPlatform()` applies to it
    private static boolean usesOtherTestFramework(JavaSourceFile cu) {
        return findsOtherTestFramework(cu, cursor -> true);
    }

    private static boolean testTaskUsesOtherTestFramework(JavaSourceFile cu) {
        return findsOtherTestFramework(cu, cursor -> {
            Cursor enclosing = cursor.getParentTreeCursor().dropParentUntil(it -> it instanceof J.MethodInvocation || Cursor.ROOT_VALUE.equals(it));
            return enclosing.getValue() instanceof J.MethodInvocation && isTestTaskConfiguration(enclosing.getValue(), enclosing);
        });
    }

    private static boolean findsOtherTestFramework(JavaSourceFile cu, Predicate<Cursor> where) {
        return new JavaIsoVisitor<AtomicBoolean>() {
            @Override
            public @Nullable J preVisit(J tree, AtomicBoolean found) {
                if (found.get()) {
                    stopAfterPreVisit();
                    return tree;
                }
                return super.preVisit(tree, found);
            }

            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation m, AtomicBoolean found) {
                if ((USE_TESTNG.matches(m) || USE_JUNIT.matches(m) && hasArguments(m)) && where.test(getCursor())) {
                    found.set(true);
                    return m;
                }
                return super.visitMethodInvocation(m, found);
            }
        }.reduce(cu, new AtomicBoolean(false)).get();
    }

    private static boolean hasArguments(J.MethodInvocation m) {
        return !m.getArguments().isEmpty() && !(m.getArguments().get(0) instanceof J.Empty);
    }

    @RequiredArgsConstructor
    private static class AddJUnitPlatformToExistingTestDsl extends JavaIsoVisitor<ExecutionContext> {
        // Configuring only the `test` task would leave other `Test` tasks, e.g. from plugins or `tasks.register(.., Test)`,
        // on JUnit 4, so configure only `test` when the build uses another test framework somewhere
        private final boolean onlyTestTask;

        @Override
        public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
            J.MethodInvocation m = super.visitMethodInvocation(method, ctx);
            if (onlyTestTask ? !isTestTaskConfiguration(m, getCursor()) : !isAllTestTasksConfiguration(m)) {
                return m;
            }
            return (J.MethodInvocation) new AddJUnitPlatformAsLastStatementInClosure()
                    .visitNonNull(m, ctx, requireNonNull(getCursor().getParent()));
        }
    }

    // test { }, tasks.test { }, tasks.named("test") { }, tasks.named("test", Test) { }, tasks.named<Test>("test") { }
    private static boolean isTestTaskConfiguration(J.MethodInvocation m, Cursor cursor) {
        List<Expression> args = m.getArguments();
        if (NAMED.matches(m)) {
            return J.Literal.isLiteralValue(args.get(0), "test") && args.get(args.size() - 1) instanceof J.Lambda;
        }
        // No Gradle method declares `test { }`: Groovy types it on the script and leaves `tasks.test { }` untyped
        if (!"test".equals(m.getSimpleName()) || args.size() != 1 || !(args.get(0) instanceof J.Lambda)) {
            return false;
        }
        // Kotlin DSL `sourceSets.test { }` configures a source set rather than the task
        if (m.getSelect() != null && !TypeUtils.isAssignableTo("org.gradle.api.tasks.TaskContainer", m.getSelect().getType())) {
            return false;
        }
        // Other DSLs may be named "test" so only assume it is `test {}` if it isn't enclosed in anything else
        return cursor.getParentTreeCursor().firstEnclosing(J.MethodInvocation.class) == null;
    }

    // tasks.withType(Test) { }, tasks.withType<Test> { }, tasks.withType(Test).configureEach { }, tasks.withType<Test>().configureEach { }
    private static boolean isAllTestTasksConfiguration(J.MethodInvocation m) {
        if (CONFIGURE_EACH.matches(m)) {
            return m.getSelect() instanceof J.MethodInvocation && isWithTypeTest((J.MethodInvocation) m.getSelect());
        }
        return isWithTypeTest(m);
    }

    private static boolean isWithTypeTest(J.MethodInvocation withType) {
        if (!WITH_TYPE.matches(withType)) {
            return false;
        }
        List<Expression> typeParameters = withType.getTypeParameters();
        if (typeParameters != null) {
            return typeParameters.size() == 1 && TypeUtils.isOfClassType(typeParameters.get(0).getType(), "org.gradle.api.tasks.testing.Test");
        }
        Expression type = withType.getArguments().get(0);
        if (type instanceof J.FieldAccess && "java".equals(((J.FieldAccess) type).getSimpleName())) {
            type = ((J.FieldAccess) type).getTarget();
        }
        if (type instanceof J.MemberReference && "class".equals(((J.MemberReference) type).getReference().getSimpleName())) {
            type = ((J.MemberReference) type).getContaining();
        }
        return TypeUtils.isOfClassType(type.getType(), "org.gradle.api.tasks.testing.Test");
    }

    private static class AddJUnitPlatformAsLastStatementInClosure extends JavaIsoVisitor<ExecutionContext> {
        @Override
        public J.Lambda visitLambda(J.Lambda l, ExecutionContext ctx) {
            if (!(l.getBody() instanceof J.Block)) {
                return l;
            }
            return createTaskUseJUnitPlatform(getCursor(), ctx, TestTasks.ALL)
                    .map(it -> (J.Lambda) it.getArguments().get(it.getArguments().size() - 1))
                    .map(it -> ((J.Block) it.getBody()).getStatements().get(0))
                    // Groovy closures wrap their last statement in an implicit return
                    .map(it -> it instanceof J.Return ? (Statement) requireNonNull(((J.Return) it).getExpression()) : it)
                    .map(useJUnitPlatform -> {
                        J.Block b = (J.Block) l.getBody();
                        J.Lambda j = l.withBody(b.withStatements(concat(b.getStatements(), useJUnitPlatform)));
                        return autoFormat(j, ctx, requireNonNull(getCursor().getParent()));
                    })
                    .orElse(l);
        }
    }

    private static final String TEMPLATE_KEY = GradleUseJunitJupiter.class.getName() + ".template.";

    private enum TestTasks {
        TEST("test", "tasks.test"),
        ALL("tasks.withType(Test)", "tasks.withType<Test>()"),
        ALL_CONFIGURE_EACH("tasks.withType(Test).configureEach", "tasks.withType<Test>().configureEach");

        private final String groovy;
        private final String kotlin;

        TestTasks(String groovy, String kotlin) {
            this.groovy = groovy;
            this.kotlin = kotlin;
        }
    }

    private static Optional<J.MethodInvocation> createTaskUseJUnitPlatform(Cursor cursor, ExecutionContext ctx, TestTasks testTasks) {
        boolean kotlinDsl = cursor.firstEnclosing(K.CompilationUnit.class) != null;
        // Parsing is expensive, so cache once per cycle on the root cursor; not statically, to avoid retaining the LST.
        J.MethodInvocation template = cursor.getRoot().computeMessageIfAbsent(TEMPLATE_KEY + testTasks + kotlinDsl,
                k -> parseTemplate(ctx, testTasks, kotlinDsl));
        // Hand back a copy with fresh ids so reusing the cached template (across files, or across multiple matching
        // test blocks within one script) never produces colliding ids in the resulting tree.
        return template == null ? Optional.empty() : Optional.of(withNewIds(template));
    }

    private static J.@Nullable MethodInvocation parseTemplate(ExecutionContext ctx, TestTasks testTasks, boolean kotlinDsl) {
        String plugins = kotlinDsl ? "plugins {\n    java\n}\n" : "plugins {\n    id 'java'\n}\n";
        String snippet = plugins + (kotlinDsl ? testTasks.kotlin : testTasks.groovy) + " {\n    useJUnitPlatform()\n}";
        SourceFile sourceFile = GradleParser.builder()
                .build()
                .parseInputs(singletonList(Parser.Input.fromString(Paths.get(kotlinDsl ? "build.gradle.kts" : "build.gradle"), snippet)), null, ctx)
                .findFirst()
                .orElse(null);
        if (sourceFile == null) {
            return null;
        }
        if (sourceFile instanceof ParseError) {
            throw ((ParseError) sourceFile).toException();
        }
        List<Statement> statements = sourceFile instanceof K.CompilationUnit ? ((J.Block) ((K.CompilationUnit) sourceFile).getStatements().get(0)).getStatements() : ((G.CompilationUnit) sourceFile).getStatements();
        return (J.MethodInvocation) statements.get(1);
    }

    private static J.MethodInvocation withNewIds(J.MethodInvocation template) {
        return (J.MethodInvocation) new JavaIsoVisitor<Integer>() {
            @Override
            public @Nullable J visit(@Nullable Tree tree, Integer p) {
                J j = super.visit(tree, p);
                return j == null ? null : j.withId(Tree.randomId());
            }
        }.visitNonNull(template, 0);
    }
}
