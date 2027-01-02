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
package org.openrewrite.java.testing.junit4;

import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.tree.*;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.openrewrite.java.testing.junit4.JUnit3MigrationPlan.ClassInfo;

/**
 * Finds the {@code TestCase} subclasses in source and what in the code base would stop them from being migrated.
 */
class JUnit3Scanner extends JavaIsoVisitor<ExecutionContext> {

    private static final Set<String> JUNIT3_FRAMEWORK_TYPES_WITH_EQUIVALENT = new HashSet<>(Arrays.asList(
            "junit.framework.TestCase", "junit.framework.Assert", "junit.framework.Test", "junit.framework.TestSuite",
            "junit.framework.AssertionFailedError", "junit.framework.ComparisonFailure", "junit.framework.JUnit4TestAdapter",
            "junit.extensions.TestSetup", "junit.textui.TestRunner"));
    private static final Set<String> TEST_RUNNERS = new HashSet<>(Arrays.asList(
            "junit.textui.TestRunner", "junit.swingui.TestRunner", "junit.awtui.TestRunner"));
    private static final Set<String> OBJECT_METHODS = new HashSet<>(Arrays.asList("toString", "equals", "hashCode"));

    private final JUnit3MigrationPlan plan;
    private final List<String> classesInFile = new ArrayList<>();
    private @Nullable String fileReason;

    JUnit3Scanner(JUnit3MigrationPlan plan) {
        this.plan = plan;
    }

    @Override
    public J.CompilationUnit visitCompilationUnit(J.CompilationUnit cu, ExecutionContext ctx) {
        classesInFile.clear();
        fileReason = null;
        for (JavaType type : cu.getTypesInUse().getTypesInUse()) {
            JavaType.FullyQualified fq = TypeUtils.asFullyQualified(type);
            if (fq == null) {
                continue;
            }
            String name = fq.getFullyQualifiedName();
            if ((name.startsWith("junit.") && !name.startsWith("junit.framework.") && !JUNIT3_FRAMEWORK_TYPES_WITH_EQUIVALENT.contains(name) &&
                 !TEST_RUNNERS.contains(name)) ||
                "junit.framework.TestResult".equals(name) || "junit.framework.TestListener".equals(name) ||
                "junit.framework.Protectable".equals(name) || "junit.framework.TestFailure".equals(name)) {
                fileReason = "its file uses `" + name + "`, which has no JUnit 4 equivalent";
                break;
            }
        }
        J.CompilationUnit c = super.visitCompilationUnit(cu, ctx);
        if (fileReason != null) {
            for (String fqn : classesInFile) {
                plan.pin(fqn, fileReason);
            }
        }
        return c;
    }

    @Override
    public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
        JavaType.FullyQualified type = classDecl.getType();
        if (type != null && isStrictTestCaseSubclass(type) && type.getSupertype() != null) {
            ClassInfo info = new ClassInfo(type.getFullyQualifiedName(), type.getSupertype().getFullyQualifiedName());
            plan.testCasesByFqn.put(info.fqn, info);
            classesInFile.add(info.fqn);
            analyzeConstructors(classDecl, info);
            pinIfTestCaseImplementsInterfaceMethod(type, info);
            if (classDecl.getLeadingAnnotations().stream().anyMatch(a -> "RunWith".equals(a.getSimpleName()))) {
                plan.pin(info.fqn, "its `@RunWith` runner decides which methods run, so the `TestCase` conventions don't apply to it");
            }
        }
        return super.visitClassDeclaration(classDecl, ctx);
    }

    /**
     * {@code TestCase} has public methods such as {@code getName()} that may be what an interface of the class asks for.
     */
    private void pinIfTestCaseImplementsInterfaceMethod(JavaType.FullyQualified type, ClassInfo info) {
        Set<String> testCaseMethods = new HashSet<>();
        List<JavaType.FullyQualified> interfaces = new ArrayList<>();
        for (JavaType.FullyQualified t = type; t != null; t = t.getSupertype()) {
            if (JUnit3MigrationPlan.TEST_CASE.equals(t.getFullyQualifiedName())) {
                for (JavaType.Method m : t.getMethods()) {
                    if (m.hasFlags(Flag.Public) && !m.hasFlags(Flag.Static)) {
                        testCaseMethods.add(m.getName() + "/" + m.getParameterTypes().size());
                    }
                }
                break;
            }
            interfaces.addAll(t.getInterfaces());
        }
        Set<String> seen = new HashSet<>();
        while (!interfaces.isEmpty()) {
            JavaType.FullyQualified iface = interfaces.remove(interfaces.size() - 1);
            if (!seen.add(iface.getFullyQualifiedName()) || iface.getFullyQualifiedName().startsWith("junit.framework.")) {
                continue;
            }
            for (JavaType.Method m : iface.getMethods()) {
                if (m.hasFlags(Flag.Abstract) && testCaseMethods.contains(m.getName() + "/" + m.getParameterTypes().size())) {
                    plan.pin(info.fqn, "`" + iface.getClassName() + "` needs `" + m.getName() + "()`, which `TestCase` provides");
                }
            }
            interfaces.addAll(iface.getInterfaces());
        }
    }

    static boolean isStrictTestCaseSubclass(JavaType.FullyQualified type) {
        for (JavaType.FullyQualified t = type.getSupertype(); t != null; t = t.getSupertype()) {
            if (JUnit3MigrationPlan.TEST_CASE.equals(t.getFullyQualifiedName())) {
                return true;
            }
        }
        return false;
    }

    private void analyzeConstructors(J.ClassDeclaration cd, ClassInfo info) {
        J.MethodDeclaration nameConstructor = null;
        boolean hasNoArgConstructor = false;
        for (Statement s : cd.getBody().getStatements()) {
            if (!(s instanceof J.MethodDeclaration) || !((J.MethodDeclaration) s).isConstructor()) {
                continue;
            }
            J.MethodDeclaration ctor = (J.MethodDeclaration) s;
            List<Statement> params = new ArrayList<>();
            for (Statement p : ctor.getParameters()) {
                if (!(p instanceof J.Empty)) {
                    params.add(p);
                }
            }
            if (params.isEmpty()) {
                hasNoArgConstructor = true;
            } else if (params.size() == 1 && params.get(0) instanceof J.VariableDeclarations &&
                       TypeUtils.isString(((J.VariableDeclarations) params.get(0)).getType())) {
                nameConstructor = ctor;
            } else {
                plan.pin(info.fqn, "it has a constructor with parameters that JUnit 4 can't supply");
            }
        }
        if (nameConstructor == null || nameConstructor.getBody() == null) {
            return;
        }
        String name = ((J.VariableDeclarations) nameConstructor.getParameters().get(0)).getVariables().get(0).getSimpleName();
        List<Statement> body = nameConstructor.getBody().getStatements();
        List<Statement> rest = body;
        if (!body.isEmpty() && body.get(0) instanceof J.MethodInvocation) {
            J.MethodInvocation first = (J.MethodInvocation) body.get(0);
            if ("super".equals(first.getSimpleName())) {
                List<Expression> args = first.getArguments();
                if (args.size() == 1 && args.get(0) instanceof J.Identifier && name.equals(((J.Identifier) args.get(0)).getSimpleName())) {
                    info.callsSuperWithName = true;
                } else if (!(args.size() == 1 && args.get(0) instanceof J.Empty)) {
                    plan.pin(info.fqn, "its `(String)` constructor passes something other than the test name to `super`");
                    return;
                }
                rest = body.subList(1, body.size());
            } else if ("this".equals(first.getSimpleName())) {
                plan.pin(info.fqn, "its `(String)` constructor calls another constructor");
                return;
            }
        }
        if (usesIdentifier(rest, name)) {
            plan.pin(info.fqn, "its `(String)` constructor uses the test name");
        } else if (hasNoArgConstructor && !rest.isEmpty()) {
            plan.pin(info.fqn, "it has a no-argument constructor as well as a `(String)` constructor with code of its own");
        } else {
            info.nameConstructor = true;
        }
    }

    private static boolean usesIdentifier(List<Statement> statements, String name) {
        AtomicBoolean found = new AtomicBoolean();
        JavaIsoVisitor<AtomicBoolean> finder = new JavaIsoVisitor<AtomicBoolean>() {
            @Override
            public J.Identifier visitIdentifier(J.Identifier identifier, AtomicBoolean f) {
                if (name.equals(identifier.getSimpleName())) {
                    f.set(true);
                }
                return identifier;
            }
        };
        for (Statement s : statements) {
            finder.reduce(s, found);
        }
        return found.get();
    }

    /**
     * The test class that declares the method at the cursor directly or in a nested block.
     */
    private @Nullable String enclosingTestCase() {
        for (Cursor c = getCursor(); c != null; c = c.getParent()) {
            if (c.getValue() instanceof J.ClassDeclaration) {
                JavaType.FullyQualified type = ((J.ClassDeclaration) c.getValue()).getType();
                return type != null && plan.testCasesByFqn.containsKey(type.getFullyQualifiedName()) ? type.getFullyQualifiedName() : null;
            }
        }
        return null;
    }

    private J.@Nullable ClassDeclaration directlyDeclaringClass() {
        Cursor parent = getCursor().getParentTreeCursor();
        if (parent.getValue() instanceof J.Block) {
            Cursor grandParent = parent.getParentTreeCursor();
            if (grandParent.getValue() instanceof J.ClassDeclaration) {
                return grandParent.getValue();
            }
        }
        return null;
    }

    @Override
    public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
        J.ClassDeclaration declaring = directlyDeclaringClass();
        if (declaring != null && declaring.getType() != null && method.getMethodType() != null) {
            String declaringFqn = declaring.getType().getFullyQualifiedName();
            boolean testCase = plan.testCasesByFqn.containsKey(declaringFqn);
            if (SuiteShape.isSuiteMethod(method)) {
                SuiteShape shape = SuiteShape.analyze(method, declaringFqn);
                if (shape == null) {
                    if (testCase) {
                        plan.pin(declaringFqn, "its `suite()` method builds a suite that has no JUnit 4 equivalent");
                    }
                } else {
                    plan.suiteMethodIds.add(method.getId());
                    plan.suiteKindByFqn.put(declaringFqn, shape.kind);
                    plan.consumedIds.addAll(shape.consumedIds);
                    plan.consumedIdsBySuiteFqn.computeIfAbsent(declaringFqn, k -> new HashSet<>()).addAll(shape.consumedIds);
                    if (testCase && shape.kind == SuiteShape.Kind.AGGREGATE) {
                        plan.pin(declaringFqn, "its `suite()` method collects other test classes");
                    }
                }
            } else if (testCase && !method.isConstructor() && !"setUp".equals(method.getSimpleName()) &&
                       !"tearDown".equals(method.getSimpleName()) && !OBJECT_METHODS.contains(method.getSimpleName())) {
                for (JavaType.Method overridden = TypeUtils.findOverriddenMethod(method.getMethodType()).orElse(null);
                     overridden != null; overridden = TypeUtils.findOverriddenMethod(overridden).orElse(null)) {
                    if (JUnit3MigrationPlan.TEST_CASE.equals(overridden.getDeclaringType().getFullyQualifiedName())) {
                        plan.pin(declaringFqn, "it overrides `TestCase." + method.getSimpleName() + "()`");
                        break;
                    }
                }
            }
        }
        return super.visitMethodDeclaration(method, ctx);
    }

    @Override
    public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
        JavaType.Method type = method.getMethodType();
        if (type != null) {
            recordArgumentsOfJUnit3Types(type, method.getArguments());
            String declaring = type.getDeclaringType().getFullyQualifiedName();
            String enclosing = enclosingTestCase();
            pinIfInheritedStaticMethodIsNeeded(method, type);
            if (JUnit3MigrationPlan.TEST_CASE.equals(declaring) && !type.hasFlags(Flag.Static) &&
                method.getSelect() != null && !isThisOrSuper(method.getSelect())) {
                pinIfInstanceNeedsTestCase(method.getSelect(), type);
            }
            if (TEST_RUNNERS.contains(declaring)) {
                if (!recognizedTestRunnerCall(method)) {
                    fileReason = "its file calls `" + declaring + "." + method.getSimpleName() + "` in a way that has no JUnit 4 equivalent";
                }
            } else if (JUnit3MigrationPlan.TEST_CASE.equals(declaring) && enclosing != null && !type.hasFlags(Flag.Static)) {
                boolean ownOrSuper = method.getSelect() == null || isThisOrSuper(method.getSelect());
                // calls on an object of type TestCase only need that type, which is still there
                if (ownOrSuper && !("setUp".equals(type.getName()) || "tearDown".equals(type.getName()) || "getName".equals(type.getName()) ||
                                    "<constructor>".equals(type.getName()))) {
                    plan.pin(enclosing, "it calls `TestCase." + type.getName() + "()`");
                }
            } else if ("suite".equals(type.getName()) && method.getArguments().stream().allMatch(J.Empty.class::isInstance)) {
                plan.suiteCallFqnById.put(method.getId(), declaring);
            } else if ("super".equals(method.getSimpleName()) || "this".equals(method.getSimpleName())) {
                if (method.getArguments().size() == 1 && !isSafeNameArgument(method.getArguments().get(0))) {
                    plan.unsafeNameArgumentFqns.add(declaring);
                }
            }
        }
        return super.visitMethodInvocation(method, ctx);
    }

    /**
     * {@code org.junit.Assert} has no public {@code format()} or {@code failNotEquals()}, so these calls need the
     * methods that the class inherits.
     */
    private void pinIfInheritedStaticMethodIsNeeded(J.MethodInvocation method, JavaType.Method type) {
        if (!type.hasFlags(Flag.Static) || !type.getDeclaringType().getFullyQualifiedName().startsWith("junit.framework.") ||
            JUnit3AssertionsVisitor.SUPPORTED.contains(type.getName())) {
            return;
        }
        String reason = "it uses `TestCase." + type.getName() + "()`, which has no JUnit 4 equivalent";
        if (method.getSelect() != null) {
            pinIfTestCase(method.getSelect().getType(), reason);
        } else if (getCursor().firstEnclosingOrThrow(J.CompilationUnit.class).getImports().stream()
                .noneMatch(i -> i.isStatic() && ("*".equals(i.getQualid().getSimpleName()) || type.getName().equals(i.getQualid().getSimpleName())))) {
            for (Cursor c = getCursor(); c != null; c = c.getParent()) {
                if (c.getValue() instanceof J.ClassDeclaration && pinIfTestCase(((J.ClassDeclaration) c.getValue()).getType(), reason)) {
                    return;
                }
            }
        }
    }

    private boolean pinIfTestCase(@Nullable JavaType type, String reason) {
        if (!isTestCaseClass(type)) {
            return false;
        }
        plan.pin(TypeUtils.asFullyQualified(type).getFullyQualifiedName(), reason);
        return true;
    }

    private void pinIfInstanceNeedsTestCase(Expression instance, JavaType.Method testCaseMethod) {
        JavaType.FullyQualified type = TypeUtils.asFullyQualified(instance.getType());
        if (type != null && isTestCaseClass(type) && !OBJECT_METHODS.contains(testCaseMethod.getName())) {
            plan.pin(type.getFullyQualifiedName(), "`TestCase." + testCaseMethod.getName() + "()` is called on an instance of it");
        }
    }

    private void recordArgumentsOfJUnit3Types(JavaType.Method type, List<Expression> args) {
        List<JavaType> parameters = type.getParameterTypes();
        for (int i = 0; i < args.size() && !parameters.isEmpty(); i++) {
            JavaType parameter = parameters.get(Math.min(i, parameters.size() - 1));
            Expression arg = args.get(i);
            // An array parameter only takes something else when it is a varargs one
            recordUseAsJUnit3Type(parameter instanceof JavaType.Array && !(arg.getType() instanceof JavaType.Array) ?
                    ((JavaType.Array) parameter).getElemType() : parameter, arg);
        }
    }

    private void recordUseAsJUnit3Type(@Nullable JavaType expected, Expression value) {
        Expression v = value.unwrap();
        if (v instanceof J.Ternary) {
            recordUseAsJUnit3Type(expected, ((J.Ternary) v).getTruePart());
            recordUseAsJUnit3Type(expected, ((J.Ternary) v).getFalsePart());
            return;
        }
        JavaType.FullyQualified needed = TypeUtils.asFullyQualified(expected);
        JavaType.FullyQualified given = TypeUtils.asFullyQualified(v.getType());
        if (needed != null && given != null && needed.getFullyQualifiedName().startsWith("junit.framework.") &&
            !given.getFullyQualifiedName().startsWith("junit.framework.")) {
            plan.passedAsJUnit3TypeFqns.add(given.getFullyQualifiedName());
        }
    }

    @Override
    public J.VariableDeclarations.NamedVariable visitVariable(J.VariableDeclarations.NamedVariable variable, ExecutionContext ctx) {
        if (variable.getInitializer() != null) {
            recordUseAsJUnit3Type(variable.getType(), variable.getInitializer());
        }
        return super.visitVariable(variable, ctx);
    }

    @Override
    public J.Assignment visitAssignment(J.Assignment assignment, ExecutionContext ctx) {
        recordUseAsJUnit3Type(assignment.getVariable().getType(), assignment.getAssignment());
        return super.visitAssignment(assignment, ctx);
    }

    @Override
    public J.Return visitReturn(J.Return _return, ExecutionContext ctx) {
        Object enclosing = getCursor().dropParentUntil(p -> p instanceof J.MethodDeclaration || p instanceof J.Lambda ||
                                                            p instanceof J.ClassDeclaration || p == Cursor.ROOT_VALUE).getValue();
        if (_return.getExpression() != null && enclosing instanceof J.MethodDeclaration && ((J.MethodDeclaration) enclosing).getMethodType() != null) {
            recordUseAsJUnit3Type(((J.MethodDeclaration) enclosing).getMethodType().getReturnType(), _return.getExpression());
        }
        return super.visitReturn(_return, ctx);
    }

    @Override
    public J.TypeCast visitTypeCast(J.TypeCast typeCast, ExecutionContext ctx) {
        recordUseAsJUnit3Type(typeCast.getType(), typeCast.getExpression());
        return super.visitTypeCast(typeCast, ctx);
    }

    @Override
    public J.NewArray visitNewArray(J.NewArray newArray, ExecutionContext ctx) {
        if (newArray.getType() instanceof JavaType.Array && newArray.getInitializer() != null) {
            for (Expression element : newArray.getInitializer()) {
                recordUseAsJUnit3Type(((JavaType.Array) newArray.getType()).getElemType(), element);
            }
        }
        return super.visitNewArray(newArray, ctx);
    }

    /**
     * {@code TestRunner.main(new String[]{"a.B"})}, which is {@code JUnitCore.main("a.B")}, as long as the arguments are
     * the names of classes and not options of the JUnit 3 runner.
     */
    static boolean isMainOfTestClasses(J.MethodInvocation run) {
        if (!"main".equals(run.getSimpleName()) || run.getArguments().size() != 1 ||
            !(run.getArguments().get(0).unwrap() instanceof J.NewArray)) {
            return false;
        }
        J.NewArray array = (J.NewArray) run.getArguments().get(0).unwrap();
        if (array.getInitializer() == null || array.getInitializer().isEmpty()) {
            return false;
        }
        for (Expression e : array.getInitializer()) {
            if (!(e instanceof J.Literal) || !(((J.Literal) e).getValue() instanceof String) ||
                ((String) ((J.Literal) e).getValue()).startsWith("-")) {
                return false;
            }
        }
        return true;
    }

    private static boolean isThisOrSuper(Expression e) {
        return e instanceof J.Identifier && ("this".equals(((J.Identifier) e).getSimpleName()) || "super".equals(((J.Identifier) e).getSimpleName()));
    }

    /**
     * {@code TestRunner.run(A.class)}, {@code TestRunner.run(new TestSuite(A.class))} or {@code TestRunner.run(suite())}
     * as a statement, which is {@code JUnitCore.runClasses(A.class)}.
     */
    private boolean recognizedTestRunnerCall(J.MethodInvocation run) {
        if (isMainOfTestClasses(run)) {
            return true;
        }
        if (!"run".equals(run.getSimpleName()) || run.getArguments().size() != 1 ||
            !(getCursor().getParentTreeCursor().getValue() instanceof J.Block)) {
            return false;
        }
        Expression arg = run.getArguments().get(0).unwrap();
        if (arg instanceof J.FieldAccess && "class".equals(((J.FieldAccess) arg).getSimpleName())) {
            plan.consumedIds.add(arg.getId());
            return true;
        }
        if (arg instanceof J.MethodInvocation && "suite".equals(((J.MethodInvocation) arg).getSimpleName())) {
            plan.consumedIds.add(arg.getId());
            return true;
        }
        if (arg instanceof J.NewClass && ((J.NewClass) arg).getBody() == null && ((J.NewClass) arg).getArguments().size() == 1) {
            Expression inner = ((J.NewClass) arg).getArguments().get(0).unwrap();
            if (inner instanceof J.FieldAccess && "class".equals(((J.FieldAccess) inner).getSimpleName())) {
                plan.consumedIds.add(inner.getId());
                return true;
            }
        }
        return false;
    }

    @Override
    public J.NewClass visitNewClass(J.NewClass newClass, ExecutionContext ctx) {
        if (newClass.getConstructorType() != null) {
            recordArgumentsOfJUnit3Types(newClass.getConstructorType(), newClass.getArguments());
        }
        JavaType.FullyQualified created = TypeUtils.asFullyQualified(newClass.getType());
        if (created != null) {
            String fqn = created.getFullyQualifiedName();
            if (newClass.getArguments().size() == 1 && !isSafeNameArgument(newClass.getArguments().get(0))) {
                plan.unsafeNameArgumentFqns.add(fqn);
            }
            if (!isUsedAsItsOwnType(newClass)) {
                plan.pin(fqn, JUnit3MigrationPlan.MAY_BE_USED_AS_TEST);
            } else if (user() instanceof J.VariableDeclarations.NamedVariable || user() instanceof J.Assignment) {
                plan.keptInVariableFqns.add(fqn);
            }
        }
        return super.visitNewClass(newClass, ctx);
    }

    @Override
    public Expression visitExpression(Expression expression, ExecutionContext ctx) {
        if (!(expression instanceof J.NewClass) && isValue(expression) && isTestCaseClass(expression.getType()) &&
            !isUsedAsItsOwnType(expression)) {
            plan.usedOtherwiseFqns.add(TypeUtils.asFullyQualified(expression.getType()).getFullyQualifiedName());
        }
        return (Expression) super.visitExpression(expression, ctx);
    }

    /**
     * Whether the expression is an object rather than the name of its class.
     */
    private static boolean isValue(Expression e) {
        if (e instanceof J.Identifier) {
            return ((J.Identifier) e).getFieldType() != null || isThisOrSuper(e);
        }
        if (e instanceof J.FieldAccess) {
            return isValue(((J.FieldAccess) e).getName());
        }
        return !(e instanceof TypeTree || e instanceof J.ControlParentheses || e instanceof J.Parentheses);
    }

    /**
     * Whether the use of an instance keeps working once its class no longer extends {@code TestCase}. A variable of the
     * same class leads to other uses, which {@link #visitExpression} looks at.
     */
    private boolean isUsedAsItsOwnType(Expression instance) {
        Object user = user();
        if (user instanceof J.MethodInvocation) {
            J.MethodInvocation call = (J.MethodInvocation) user;
            return call.getSelect() != null && call.getSelect().unwrap() == instance || call.getName() == instance;
        }
        if (user instanceof J.VariableDeclarations.NamedVariable) {
            J.VariableDeclarations.NamedVariable variable = (J.VariableDeclarations.NamedVariable) user;
            return variable.getName() == instance || isSameClass(variable.getType(), instance.getType());
        }
        if (user instanceof J.Assignment) {
            Expression variable = ((J.Assignment) user).getVariable();
            return variable.unwrap() == instance || isSameClass(variable.getType(), instance.getType());
        }
        return user instanceof J.Block || user instanceof J.FieldAccess;
    }

    private Object user() {
        Cursor cursor = getCursor().getParentTreeCursor();
        while (cursor.getValue() instanceof J.Parentheses) {
            cursor = cursor.getParentTreeCursor();
        }
        return cursor.getValue();
    }

    private static boolean isSameClass(@Nullable JavaType a, @Nullable JavaType b) {
        JavaType.FullyQualified aClass = TypeUtils.asFullyQualified(a);
        JavaType.FullyQualified bClass = TypeUtils.asFullyQualified(b);
        return aClass != null && bClass != null && aClass.getFullyQualifiedName().equals(bClass.getFullyQualifiedName());
    }

    private static boolean isTestCaseClass(@Nullable JavaType type) {
        JavaType.FullyQualified fq = TypeUtils.asFullyQualified(type);
        return fq != null && isStrictTestCaseSubclass(fq);
    }

    @Override
    public J.MemberReference visitMemberReference(J.MemberReference memberRef, ExecutionContext ctx) {
        JavaType.FullyQualified type = TypeUtils.asFullyQualified(memberRef.getContaining().getType());
        if ("new".equals(memberRef.getReference().getSimpleName()) && type != null) {
            plan.unsafeNameArgumentFqns.add(type.getFullyQualifiedName());
        }
        JavaType.Method referenced = memberRef.getMethodType();
        if (referenced != null && referenced.hasFlags(Flag.Static) &&
            referenced.getDeclaringType().getFullyQualifiedName().startsWith("junit.framework.")) {
            pinIfTestCase(type, "a method reference uses `" + referenced.getName() + "()` that it inherits from `TestCase`");
        }
        return super.visitMemberReference(memberRef, ctx);
    }

    @Override
    public J.FieldAccess visitFieldAccess(J.FieldAccess fieldAccess, ExecutionContext ctx) {
        if ("class".equals(fieldAccess.getSimpleName()) && fieldAccess.getTarget().getType() != null) {
            Object parent = getCursor().getParentTreeCursor().getValue();
            JavaType.FullyQualified target = TypeUtils.asFullyQualified(fieldAccess.getTarget().getType());
            if (target != null) {
                String callee = null;
                if (parent instanceof J.MethodInvocation && ((J.MethodInvocation) parent).getMethodType() != null) {
                    callee = ((J.MethodInvocation) parent).getMethodType().getDeclaringType().getFullyQualifiedName();
                } else if (parent instanceof J.NewClass && ((J.NewClass) parent).getType() != null) {
                    callee = TypeUtils.asFullyQualified(((J.NewClass) parent).getType()) == null ? null :
                            TypeUtils.asFullyQualified(((J.NewClass) parent).getType()).getFullyQualifiedName();
                }
                if (callee != null && callee.startsWith("junit.")) {
                    plan.classLiteralFqnById.put(fieldAccess.getId(), target.getFullyQualifiedName());
                }
            }
        }
        return super.visitFieldAccess(fieldAccess, ctx);
    }

    /**
     * An argument that dropping loses nothing: a literal, a name, or a combination of those.
     */
    static boolean isSafeNameArgument(Expression e) {
        Expression expr = e.unwrap();
        if (expr instanceof J.Literal || expr instanceof J.Identifier || expr instanceof J.Empty) {
            return true;
        }
        if (expr instanceof J.FieldAccess) {
            return isSafeNameArgument(((J.FieldAccess) expr).getTarget());
        }
        if (expr instanceof J.Binary) {
            return isSafeNameArgument(((J.Binary) expr).getLeft()) && isSafeNameArgument(((J.Binary) expr).getRight());
        }
        return false;
    }
}
