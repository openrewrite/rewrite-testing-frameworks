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

import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Tree;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.tree.*;
import org.openrewrite.marker.Markers;

import java.util.*;
import java.util.function.Predicate;

import static java.util.Collections.emptyList;
import static java.util.Collections.singletonList;

/**
 * Turns what the project's own matchers are made of into what their requirements are made of: a {@code Matcher}
 * that a matcher takes, as a field, a parameter or a variable, becomes a {@code Consumer}; its {@code matches(..)}
 * becomes {@code satisfies(..)}, a method declared beside it that answers whether the requirements pass; and a
 * Hamcrest matcher passed where the project's matcher takes one becomes a lambda that asserts it, which the rest of
 * the migration rewrites as it does every other assertion.
 * <p>
 * The scanner runs it over each class and method that could become a requirement, assuming that all do, and lets one
 * become a requirement only where nothing of Hamcrest remains. The visitor runs it over each source file before
 * turning matchers into requirements, for the classes and methods that do.
 */
final class MatchersOfMatchers extends JavaVisitor<ExecutionContext> {
    static final String MATCHER = "org.hamcrest.Matcher";
    static final String CONSUMER = "java.util.function.Consumer";
    static final String MATCHER_ASSERT = "org.hamcrest.MatcherAssert";
    static final String HELPER = "satisfies";

    /**
     * Whether a class, by its fully qualified name, or a method that creates matchers, by
     * {@link HamcrestOwnMatchersToAssertJ#key(JavaType.Method)}, becomes a requirement, or {@code null} to assume that
     * every one does.
     */
    private final @Nullable Predicate<String> converts;

    /**
     * The classes, by id, that need {@link #HELPER} declared.
     */
    private final Set<UUID> needHelper = new HashSet<>();

    MatchersOfMatchers(@Nullable Predicate<String> converts) {
        this.converts = converts;
    }

    /**
     * The tree as the visitor would leave it if every matcher in it became a requirement, for the scanner to tell
     * whether anything of Hamcrest would remain.
     */
    static <T extends J> T assumingAllConvert(T tree) {
        //noinspection unchecked
        return (T) new MatchersOfMatchers(null).visitNonNull(tree, new org.openrewrite.InMemoryExecutionContext());
    }

    @Override
    public J visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
        J.ClassDeclaration cd = (J.ClassDeclaration) super.visitClassDeclaration(classDecl, ctx);
        if (converts == null || !needHelper.contains(cd.getId()) || declaresHelper(cd)) {
            return cd;
        }
        Cursor parent = getCursor().getParentOrThrow();
        boolean nested = parent.firstEnclosing(J.ClassDeclaration.class) != null;
        // a class nested in another without being static can't declare a static method before Java 16
        boolean statically = !nested || cd.hasModifier(J.Modifier.Type.Static) ||
                             cd.getKind() != J.ClassDeclaration.Kind.Type.Class;
        maybeAddImport(CONSUMER);
        return JavaTemplate.builder(
                        "/**\n" +
                        " * Whether the value satisfies the requirements, as {@code matches(..)} of a matcher answered of any\n" +
                        " * value.\n" +
                        " */\n" +
                        "@SuppressWarnings(\"unchecked\")\n" +
                        "private " + (statically ? "static " : "") + "boolean " + HELPER +
                        "(Consumer<?> requirements, Object value) {\n" +
                        "    try {\n" +
                        "        ((Consumer<Object>) requirements).accept(value);\n" +
                        "        return true;\n" +
                        "    } catch (AssertionError e) {\n" +
                        "        return false;\n" +
                        "    }\n" +
                        "}")
                .contextSensitive()
                .javaParser(JavaParser.fromJavaVersion())
                .imports(CONSUMER)
                .build()
                .apply(new Cursor(parent, cd), cd.getBody().getCoordinates().lastStatement());
    }

    private static boolean declaresHelper(J.ClassDeclaration cd) {
        for (Statement s : cd.getBody().getStatements()) {
            if (s instanceof J.MethodDeclaration && HELPER.equals(((J.MethodDeclaration) s).getSimpleName()) &&
                ((J.MethodDeclaration) s).getParameters().size() == 2) {
                return true;
            }
        }
        return false;
    }

    @Override
    public J visitVariableDeclarations(J.VariableDeclarations multiVariable, ExecutionContext ctx) {
        J.VariableDeclarations vd = (J.VariableDeclarations) super.visitVariableDeclarations(multiVariable, ctx);
        if (vd.getTypeExpression() == null || !mentionsMatcher(vd.getTypeExpression().getType()) || !inScope(getCursor())) {
            return vd;
        }
        if (converts != null) {
            maybeAddImport(CONSUMER);
            maybeRemoveImport(MATCHER);
        }
        return vd.withTypeExpression(consumerTree(vd.getTypeExpression()))
                .withVariables(ListUtils.map(vd.getVariables(), v -> v.getVariableType() == null ? v :
                        v.withVariableType(v.getVariableType().withType(consumerOf(v.getVariableType().getType())))));
    }

    @Override
    public J visitIdentifier(J.Identifier ident, ExecutionContext ctx) {
        J.Identifier id = (J.Identifier) super.visitIdentifier(ident, ctx);
        if (id.getFieldType() == null || !mentionsMatcher(id.getType()) || !inScope(getCursor())) {
            return id;
        }
        return id.withType(consumerOf(id.getType()))
                .withFieldType(id.getFieldType().withType(consumerOf(id.getFieldType().getType())));
    }

    @Override
    public J visitFieldAccess(J.FieldAccess fieldAccess, ExecutionContext ctx) {
        J.FieldAccess fa = (J.FieldAccess) super.visitFieldAccess(fieldAccess, ctx);
        if (!mentionsMatcher(fa.getType()) || !inScope(getCursor())) {
            return fa;
        }
        return fa.withType(consumerOf(fa.getType()));
    }

    @Override
    public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
        boolean matches = isMatchesOfAVariable(method) && inScope(getCursor());
        J.MethodInvocation mi = (J.MethodInvocation) super.visitMethodInvocation(method, ctx);
        if (matches) {
            return satisfies(mi);
        }
        return mi.withArguments(requirementsOf(mi.getMethodType(), mi.getArguments()));
    }

    @Override
    public J visitMemberReference(J.MemberReference memberRef, ExecutionContext ctx) {
        boolean matches = "matches".equals(memberRef.getReference().getSimpleName()) &&
                          memberRef.getMethodType() != null && isOfHamcrest(memberRef.getMethodType().getDeclaringType()) &&
                          isVariableOfAMatcher(memberRef.getContaining()) && inScope(getCursor());
        J.MemberReference mr = (J.MemberReference) super.visitMemberReference(memberRef, ctx);
        if (!matches) {
            return mr;
        }
        // `requirements::matches` becomes `value -> satisfies(requirements, value)`
        JavaType matched = matchedType(memberRef.getContaining().getType());
        J.Identifier parameter = parameter(matched);
        J.MethodInvocation call = helperCall(mr.getContaining().withPrefix(Space.EMPTY),
                parameter.withId(Tree.randomId()), memberRef.getMethodType()).withPrefix(Space.SINGLE_SPACE);
        return lambda(mr.getPrefix(), parameter, call, matched);
    }

    @Override
    public J visitNewClass(J.NewClass newClass, ExecutionContext ctx) {
        J.NewClass nc = (J.NewClass) super.visitNewClass(newClass, ctx);
        return nc.withArguments(requirementsOf(nc.getConstructorType(), nc.getArguments()));
    }

    /**
     * Whether the call is {@code matches(..)} of a field, a parameter or a variable of a Hamcrest matcher.
     */
    private static boolean isMatchesOfAVariable(J.MethodInvocation mi) {
        if (!"matches".equals(mi.getSimpleName()) || mi.getArguments().size() != 1 || mi.getMethodType() == null ||
            !isOfHamcrest(mi.getMethodType().getDeclaringType())) {
            return false;
        }
        Expression select = mi.getSelect();
        while (select instanceof J.Parentheses) {
            select = (Expression) ((J.Parentheses<?>) select).getTree();
        }
        // a matcher that a call creates, such as `equalTo(1)`, stays one, where a variable of a matcher, and a
        // matcher held in another type, such as `pair._1()`, becomes a requirement
        if (select instanceof J.MethodInvocation) {
            JavaType.Method type = ((J.MethodInvocation) select).getMethodType();
            return type != null && !isOfHamcrest(type.getDeclaringType()) && !declaresMatcher(type) &&
                   TypeUtils.isAssignableTo(MATCHER, select.getType());
        }
        return isVariableOfAMatcher(select);
    }

    /**
     * Whether the method is declared to return a matcher, rather than a type variable that a matcher is the type
     * argument of where it is called, as {@code _1()} of a pair of matchers is.
     */
    static boolean declaresMatcher(JavaType.Method type) {
        if (!TypeUtils.isAssignableTo(MATCHER, type.getReturnType())) {
            return false;
        }
        for (JavaType.Method declared : type.getDeclaringType().getMethods()) {
            if (declared.getName().equals(type.getName()) &&
                declared.getParameterTypes().size() == type.getParameterTypes().size() &&
                declared.getReturnType() instanceof JavaType.GenericTypeVariable) {
                return false;
            }
        }
        return true;
    }

    static boolean isVariableOfAMatcher(@Nullable Expression e) {
        Expression select = e;
        if (select instanceof J.FieldAccess && ((J.FieldAccess) select).getTarget() instanceof J.Identifier &&
            "this".equals(((J.Identifier) ((J.FieldAccess) select).getTarget()).getSimpleName())) {
            select = ((J.FieldAccess) select).getName();
        }
        return select instanceof J.Identifier && ((J.Identifier) select).getFieldType() != null &&
               TypeUtils.isAssignableTo(MATCHER, select.getType());
    }

    /**
     * {@code satisfies(requirements, value)} in place of {@code requirements.matches(value)}.
     */
    private J.MethodInvocation satisfies(J.MethodInvocation mi) {
        //noinspection DataFlowIssue
        return helperCall(mi.getSelect().withPrefix(Space.EMPTY), mi.getArguments().get(0), mi.getMethodType())
                .withId(mi.getId())
                .withPrefix(mi.getPrefix())
                .withMarkers(mi.getMarkers());
    }

    private J.MethodInvocation helperCall(Expression requirements, Expression value, JavaType.@Nullable Method matches) {
        J.ClassDeclaration owner = getCursor().firstEnclosing(J.ClassDeclaration.class);
        if (owner != null) {
            needHelper.add(owner.getId());
        }
        JavaType.Method type = matches;
        if (type != null) {
            type = type.withName(HELPER)
                    .withDeclaringType(owner == null || owner.getType() == null ?
                            JavaType.ShallowClass.build("java.lang.Object") : owner.getType())
                    .withParameterNames(Arrays.asList("requirements", "value"))
                    .withParameterTypes(Arrays.asList(JavaType.ShallowClass.build(CONSUMER), JavaType.ShallowClass.build("java.lang.Object")));
        }
        return new J.MethodInvocation(Tree.randomId(), Space.EMPTY, Markers.EMPTY, null, null,
                new J.Identifier(Tree.randomId(), Space.EMPTY, Markers.EMPTY, emptyList(), HELPER, type, null),
                JContainer.build(Space.EMPTY, Arrays.asList(
                        JRightPadded.build(requirements),
                        JRightPadded.build(value.withPrefix(Space.SINGLE_SPACE))), Markers.EMPTY),
                type);
    }

    /**
     * The arguments, with the Hamcrest matchers passed where a matcher that becomes a requirement takes a matcher
     * turned into lambdas that assert them.
     */
    private List<Expression> requirementsOf(JavaType.@Nullable Method type, List<Expression> arguments) {
        if (type == null || !calleeConverts(type)) {
            return arguments;
        }
        return ListUtils.map(arguments, (i, arg) -> {
            JavaType parameter = parameterType(type, i);
            if (!isMatcherType(parameter) || becomesRequirement(arg)) {
                return arg;
            }
            //noinspection DataFlowIssue
            return requirement(arg, matchedType(parameter));
        });
    }

    /**
     * Whether the matcher passed to a matcher of the project becomes a requirement itself: one of the project's that
     * does, or a variable of a class or method that does.
     */
    private boolean becomesRequirement(Expression arg) {
        Expression e = arg;
        while (e instanceof J.Parentheses) {
            e = (Expression) ((J.Parentheses<?>) e).getTree();
        }
        if (e instanceof J.Lambda) {
            return true;
        }
        if (e instanceof J.NewClass && ((J.NewClass) e).getBody() != null) {
            // an anonymous matcher becomes a requirement where the matcher it is passed to does
            return HamcrestOwnMatchersToAssertJ.AnonymousMatcher.of((J.NewClass) e) != null;
        }
        if (e instanceof J.MethodInvocation && ((J.MethodInvocation) e).getMethodType() != null) {
            //noinspection DataFlowIssue
            return calleeConverts(((J.MethodInvocation) e).getMethodType());
        }
        if (e instanceof J.NewClass && ((J.NewClass) e).getBody() == null && ((J.NewClass) e).getConstructorType() != null) {
            //noinspection DataFlowIssue
            return calleeConverts(((J.NewClass) e).getConstructorType());
        }
        // a variable that this has made a requirement already, or that it makes one
        Expression variable = e instanceof J.FieldAccess && ((J.FieldAccess) e).getTarget() instanceof J.Identifier &&
                              "this".equals(((J.Identifier) ((J.FieldAccess) e).getTarget()).getSimpleName()) ?
                ((J.FieldAccess) e).getName() : e;
        return variable instanceof J.Identifier && ((J.Identifier) variable).getFieldType() != null &&
               TypeUtils.isAssignableTo(CONSUMER, variable.getType()) ||
               isVariableOfAMatcher(e) && inScope(getCursor());
    }

    private boolean calleeConverts(JavaType.Method type) {
        boolean constructor = "<constructor>".equals(type.getName());
        // only a class of matchers, and a method that creates matchers, become requirements
        if (isOfHamcrest(type.getDeclaringType()) || !TypeUtils.isAssignableTo(MATCHER,
                constructor ? type.getDeclaringType() : type.getReturnType())) {
            return false;
        }
        if (converts == null) {
            return true;
        }
        return converts.test(constructor ?
                type.getDeclaringType().getFullyQualifiedName() :
                HamcrestOwnMatchersToAssertJ.key(type));
    }

    /**
     * {@code value -> MatcherAssert.assertThat(value, matcher)}, or {@code value -> {}} of {@code anything()}.
     */
    private J.Lambda requirement(Expression matcher, JavaType matched) {
        J.Identifier parameter = parameter(matched);
        Expression m = matcher;
        while (m instanceof J.Parentheses) {
            m = (Expression) ((J.Parentheses<?>) m).getTree();
        }
        J body;
        if (m instanceof J.MethodInvocation && "anything".equals(((J.MethodInvocation) m).getSimpleName()) &&
            ((J.MethodInvocation) m).getArguments().stream().allMatch(a -> a instanceof J.Empty)) {
            body = new J.Block(Tree.randomId(), Space.SINGLE_SPACE, Markers.EMPTY, JRightPadded.build(false), emptyList(), Space.EMPTY);
        } else {
            JavaType.FullyQualified matcherAssert = JavaType.ShallowClass.build(MATCHER_ASSERT);
            JavaType.Method assertThat = new JavaType.Method(null, Flag.Public.getBitMask() | Flag.Static.getBitMask(),
                    matcherAssert, "assertThat", JavaType.Primitive.Void, Arrays.asList("actual", "matcher"),
                    Arrays.asList(matched, m.getType()), emptyList(), emptyList(), null, null);
            // as the file calls it, or with its class, which the rest of the migration leaves where it doesn't
            // rewrite the assertion
            boolean imported = importsAssertThatStatically();
            body = new J.MethodInvocation(Tree.randomId(), Space.SINGLE_SPACE, Markers.EMPTY,
                    imported ? null : JRightPadded.build(new J.Identifier(Tree.randomId(), Space.EMPTY, Markers.EMPTY,
                            emptyList(), "MatcherAssert", matcherAssert, null)),
                    null,
                    new J.Identifier(Tree.randomId(), Space.EMPTY, Markers.EMPTY, emptyList(), "assertThat", assertThat, null),
                    JContainer.build(Space.EMPTY, Arrays.asList(
                            JRightPadded.build(parameter.withId(Tree.randomId())),
                            JRightPadded.build(m.withPrefix(Space.SINGLE_SPACE))), Markers.EMPTY),
                    assertThat);
            if (converts != null && !imported) {
                maybeAddImport(MATCHER_ASSERT);
            }
        }
        return lambda(matcher.getPrefix(), parameter, body, matched);
    }

    private boolean importsAssertThatStatically() {
        J.CompilationUnit cu = getCursor().firstEnclosing(J.CompilationUnit.class);
        if (cu == null) {
            return false;
        }
        for (J.Import anImport : cu.getImports()) {
            if (anImport.isStatic() && MATCHER_ASSERT.equals(anImport.getTypeName()) &&
                ("assertThat".equals(anImport.getQualid().getSimpleName()) || "*".equals(anImport.getQualid().getSimpleName()))) {
                return true;
            }
        }
        return false;
    }

    /**
     * The parameter of a lambda of the type, by a name that no variable of the method it is in has. A lambda may
     * name a field, but not a variable of the method it is in.
     */
    private J.Identifier parameter(JavaType type) {
        Set<String> taken = HamcrestOwnMatchersToAssertJ.namesInScope(getCursor());
        String name = "value";
        for (int i = 2; taken.contains(name); i++) {
            name = "value" + i;
        }
        JavaType.Variable variable = new JavaType.Variable(null, 0, name, null, type, emptyList());
        return new J.Identifier(Tree.randomId(), Space.EMPTY, Markers.EMPTY, emptyList(), name, type, variable);
    }

    private static J.Lambda lambda(Space prefix, J.Identifier parameter, J body, JavaType accepted) {
        J.VariableDeclarations declaration = new J.VariableDeclarations(Tree.randomId(), Space.EMPTY, Markers.EMPTY,
                emptyList(), emptyList(), null, null,
                singletonList(JRightPadded.build(new J.VariableDeclarations.NamedVariable(Tree.randomId(), Space.EMPTY,
                        Markers.EMPTY, parameter, emptyList(), null, parameter.getFieldType()))));
        J.Lambda.Parameters parameters = new J.Lambda.Parameters(Tree.randomId(), Space.EMPTY, Markers.EMPTY, false,
                singletonList(JRightPadded.build(declaration)));
        JavaType type = new JavaType.Parameterized(null, JavaType.ShallowClass.build(CONSUMER), singletonList(accepted));
        return new J.Lambda(Tree.randomId(), prefix, Markers.EMPTY, parameters, Space.SINGLE_SPACE, body, type);
    }

    /**
     * The type of the parameter that the argument at the index is passed to, which for the arguments of a variable
     * arity parameter is the type of its elements, or {@code null} where there is none.
     */
    static @Nullable JavaType parameterType(JavaType.Method method, int index) {
        List<JavaType> parameters = method.getParameterTypes();
        if (parameters.isEmpty()) {
            return null;
        }
        int last = parameters.size() - 1;
        if (method.hasFlags(Flag.Varargs) && index >= last && parameters.get(last) instanceof JavaType.Array) {
            // a single argument may be the array itself, which isn't one of Hamcrest's matchers
            return ((JavaType.Array) parameters.get(last)).getElemType();
        }
        return index < parameters.size() ? parameters.get(index) : null;
    }

    /**
     * Whether the cursor is in a class or a method that creates matchers, either of which becomes a requirement.
     */
    private boolean inScope(Cursor cursor) {
        if (converts == null) {
            return true;
        }
        for (Cursor c = cursor; c != null; c = c.getParent()) {
            Object value = c.getValue();
            if (value instanceof J.ClassDeclaration && ((J.ClassDeclaration) value).getType() != null &&
                converts.test(((J.ClassDeclaration) value).getType().getFullyQualifiedName())) {
                return true;
            }
            if (value instanceof J.MethodDeclaration) {
                JavaType.Method type = ((J.MethodDeclaration) value).getMethodType();
                if (type != null && TypeUtils.isAssignableTo(MATCHER, type.getReturnType()) &&
                    converts.test(HamcrestOwnMatchersToAssertJ.key(type))) {
                    return true;
                }
            }
        }
        return false;
    }

    static boolean isOfHamcrest(JavaType.@Nullable FullyQualified type) {
        return type != null && type.getFullyQualifiedName().startsWith("org.hamcrest.");
    }

    static boolean isMatcherType(@Nullable JavaType type) {
        JavaType.FullyQualified fq = TypeUtils.asFullyQualified(type);
        return fq != null && MATCHER.equals(fq.getFullyQualifiedName());
    }

    /**
     * The type a matcher of the type matches: {@code T} of {@code Matcher<T>}, {@code Matcher<? super T>} and
     * {@code Matcher<? extends T>}, or {@code Object}.
     */
    static JavaType matchedType(JavaType matcher) {
        if (matcher instanceof JavaType.Parameterized && ((JavaType.Parameterized) matcher).getTypeParameters().size() == 1) {
            JavaType t = ((JavaType.Parameterized) matcher).getTypeParameters().get(0);
            if (t instanceof JavaType.GenericTypeVariable && "?".equals(((JavaType.GenericTypeVariable) t).getName())) {
                List<JavaType> bounds = ((JavaType.GenericTypeVariable) t).getBounds();
                return bounds.size() == 1 ? bounds.get(0) : JavaType.ShallowClass.build("java.lang.Object");
            }
            return t;
        }
        return JavaType.ShallowClass.build("java.lang.Object");
    }

    /**
     * Whether the type is, or has among its type arguments, a Hamcrest matcher.
     */
    static boolean mentionsMatcher(@Nullable JavaType type) {
        return consumerOf(type) != type;
    }

    /**
     * The type with {@code Consumer} in place of each Hamcrest {@code Matcher} in it, or the type itself where it has
     * none.
     */
    static @Nullable JavaType consumerOf(@Nullable JavaType type) {
        return consumerOf(type, Collections.newSetFromMap(new IdentityHashMap<>()));
    }

    /**
     * @param inProgress the types being mapped further up, since a type can refer to itself through its type
     *                   parameters or bounds, as {@code T extends Comparable<? super T>} does
     */
    private static @Nullable JavaType consumerOf(@Nullable JavaType type, Set<JavaType> inProgress) {
        if (type == null || !inProgress.add(type)) {
            return type;
        }
        try {
            if (type instanceof JavaType.Parameterized) {
                JavaType.Parameterized p = (JavaType.Parameterized) type;
                if (MATCHER.equals(p.getFullyQualifiedName())) {
                    List<JavaType> parameters = new ArrayList<>();
                    for (JavaType t : p.getTypeParameters()) {
                        parameters.add(consumerOf(t, inProgress));
                    }
                    return new JavaType.Parameterized(null, JavaType.ShallowClass.build(CONSUMER), parameters);
                }
                List<JavaType> mapped = ListUtils.map(p.getTypeParameters(), t -> consumerOf(t, inProgress));
                return mapped == p.getTypeParameters() ? p : p.withTypeParameters(mapped);
            }
            if (type instanceof JavaType.GenericTypeVariable && "?".equals(((JavaType.GenericTypeVariable) type).getName())) {
                JavaType.GenericTypeVariable g = (JavaType.GenericTypeVariable) type;
                List<JavaType> bounds = ListUtils.map(g.getBounds(), t -> consumerOf(t, inProgress));
                return bounds == g.getBounds() ? g : g.withBounds(bounds);
            }
            if (type instanceof JavaType.Array) {
                JavaType element = consumerOf(((JavaType.Array) type).getElemType(), inProgress);
                return element == ((JavaType.Array) type).getElemType() ? type : ((JavaType.Array) type).withElemType(element);
            }
            if (type instanceof JavaType.FullyQualified && MATCHER.equals(((JavaType.FullyQualified) type).getFullyQualifiedName())) {
                return JavaType.ShallowClass.build(CONSUMER);
            }
            return type;
        } finally {
            inProgress.remove(type);
        }
    }

    /**
     * The type as written with {@code Consumer} in place of each Hamcrest {@code Matcher} in it.
     */
    static TypeTree consumerTree(TypeTree typeTree) {
        return (TypeTree) new JavaVisitor<Integer>() {
            @Override
            public J visitParameterizedType(J.ParameterizedType type, Integer p) {
                J.ParameterizedType pt = (J.ParameterizedType) super.visitParameterizedType(type, p);
                if (!isMatcherType(type.getClazz().getType())) {
                    return pt.withType(consumerOf(pt.getType()));
                }
                return pt.withType(consumerOf(type.getType()));
            }

            @Override
            public J visitIdentifier(J.Identifier ident, Integer p) {
                if (isMatcherType(ident.getType()) && ident.getFieldType() == null) {
                    return ident.withSimpleName("Consumer").withType(JavaType.ShallowClass.build(CONSUMER));
                }
                return ident;
            }

            @Override
            public J visitFieldAccess(J.FieldAccess fieldAccess, Integer p) {
                if (isMatcherType(fieldAccess.getType()) || isMatcherType(fieldAccess.getName().getType())) {
                    return new J.Identifier(Tree.randomId(), fieldAccess.getPrefix(), Markers.EMPTY, emptyList(), "Consumer",
                            JavaType.ShallowClass.build(CONSUMER), null);
                }
                return fieldAccess;
            }
        }.visitNonNull(typeTree, 0);
    }
}
