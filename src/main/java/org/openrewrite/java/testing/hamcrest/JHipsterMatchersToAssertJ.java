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
import org.openrewrite.TreeVisitor;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.JavaVisitor;
import org.openrewrite.java.JavadocVisitor;
import org.openrewrite.java.MethodMatcher;
import org.openrewrite.java.tree.*;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * JHipster generates a {@code TestUtil} with two Hamcrest matchers of its own, {@code sameInstant(ZonedDateTime)} and
 * {@code sameNumber(BigDecimal)}, which its resource tests pass to MockMvc's {@code jsonPath(..)}. Once the rest of the
 * migration has made each of their uses the matcher of a {@code MatcherAssert.assertThat(actual, matcher)}, they become
 * AssertJ requirements, {@code Consumer}s that the adapters and {@code satisfies(..)} take.
 */
public class JHipsterMatchersToAssertJ extends ScanningRecipe<JHipsterMatchersToAssertJ.Accumulator> {
    @Getter
    final String displayName = "Migrate JHipster's `sameInstant` and `sameNumber` matchers to AssertJ";

    @Getter
    final String description = "Replace the Hamcrest matchers that JHipster generates in `TestUtil`, " +
            "`sameInstant(ZonedDateTime)` and `sameNumber(BigDecimal)`, with AssertJ requirements that check the same, " +
            "and their uses as the matcher of `assertThat(actual, matcher)` with the requirement. Nothing changes in a " +
            "repository that uses either matcher in any other way, as a change to the matcher alone wouldn't compile, or " +
            "would compile to a different check.";

    private static final MethodMatcher ASSERT_THAT = new MethodMatcher("org.hamcrest.MatcherAssert assertThat(..)");

    enum JHipsterMatcher {
        SAME_INSTANT("sameInstant", "ZonedDateTimeMatcher", "org.hamcrest.TypeSafeDiagnosingMatcher",
                "java.time.ZonedDateTime", "String", "date.isEqual(ZonedDateTime.parse(item))",
                "public static Consumer<String> sameInstant(ZonedDateTime %1$s) {\n" +
                "    return item -> assertThat(ZonedDateTime.parse(item).toInstant()).isEqualTo(%1$s.toInstant());\n" +
                "}"),
        SAME_NUMBER("sameNumber", "NumberMatcher", "org.hamcrest.TypeSafeMatcher",
                "java.math.BigDecimal", "Number", "value.compareTo(bigDecimal)==0",
                "public static Consumer<Number> sameNumber(BigDecimal %1$s) {\n" +
                "    return item -> assertThat(asDecimal(item)).isEqualByComparingTo(%1$s);\n" +
                "}");

        final String factory;
        final String className;
        final String superType;
        final String parameterType;

        /**
         * The type of the value the matcher matches, which the requirement takes.
         */
        final String valueType;

        /**
         * What JHipster's {@code matchesSafely(..)} compares, without whitespace, to be sure the class is JHipster's.
         */
        final String comparison;

        final String requirement;

        JHipsterMatcher(String factory, String className, String superType, String parameterType, String valueType,
                        String comparison, String requirement) {
            this.factory = factory;
            this.className = className;
            this.superType = superType;
            this.parameterType = parameterType;
            this.valueType = valueType;
            this.comparison = comparison;
            this.requirement = requirement;
        }

        /**
         * The matcher that a call of one of JHipster's factories creates, or {@code null} for any other expression.
         */
        static @Nullable JHipsterMatcher of(@Nullable Expression expression) {
            if (!(expression instanceof J.MethodInvocation)) {
                return null;
            }
            JavaType.Method type = ((J.MethodInvocation) expression).getMethodType();
            if (type == null || type.getParameterTypes().size() != 1) {
                return null;
            }
            for (JHipsterMatcher matcher : values()) {
                if (matcher.factory.equals(type.getName()) &&
                    TypeUtils.isOfClassType(type.getParameterTypes().get(0), matcher.parameterType) &&
                    TypeUtils.isOfClassType(type.getReturnType(), matcher.classIn(type.getDeclaringType()))) {
                    return matcher;
                }
            }
            return null;
        }

        String classIn(JavaType.FullyQualified owner) {
            return owner.getFullyQualifiedName() + "$" + className;
        }

        String key(JavaType.FullyQualified owner) {
            return name() + "@" + owner.getFullyQualifiedName();
        }
    }

    public static class Accumulator {
        /**
         * The matchers, each with the class declaring it, that are declared as JHipster declares them.
         */
        final Set<String> declared = new HashSet<>();

        /**
         * The matchers used in a way that their migration doesn't cover.
         */
        final Set<String> blocked = new HashSet<>();

        boolean migrates(String key) {
            return declared.contains(key) && !blocked.contains(key);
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
            public J.ClassDeclaration visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
                J.ClassDeclaration cd = super.visitClassDeclaration(classDecl, ctx);
                if (cd.getType() != null) {
                    for (JHipsterMatcher matcher : JHipsterMatcher.values()) {
                        if (declares(cd, matcher)) {
                            acc.declared.add(matcher.key(cd.getType()));
                        }
                    }
                }
                return cd;
            }

            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation mi = super.visitMethodInvocation(method, ctx);
                JHipsterMatcher matcher = JHipsterMatcher.of(mi);
                if (matcher != null && !isMatcherOfAnAssertion(mi, getCursor().getParentTreeCursor())) {
                    acc.blocked.add(matcher.key(mi.getMethodType().getDeclaringType()));
                }
                return mi;
            }

            @Override
            public J.Identifier visitIdentifier(J.Identifier identifier, ExecutionContext ctx) {
                J.Identifier id = super.visitIdentifier(identifier, ctx);
                JavaType.FullyQualified type = TypeUtils.asFullyQualified(id.getType());
                if (type == null || type.getOwningClass() == null) {
                    return id;
                }
                for (JHipsterMatcher matcher : JHipsterMatcher.values()) {
                    if (matcher.className.equals(type.getClassName().substring(type.getClassName().lastIndexOf('.') + 1)) &&
                        type.getFullyQualifiedName().equals(matcher.classIn(type.getOwningClass())) &&
                        !isInDeclaration(getCursor(), matcher, type.getOwningClass())) {
                        acc.blocked.add(matcher.key(type.getOwningClass()));
                    }
                }
                return id;
            }
        };
    }

    /**
     * Whether the class declares the matcher's class and factory as JHipster generates them.
     */
    private static boolean declares(J.ClassDeclaration owner, JHipsterMatcher matcher) {
        J.ClassDeclaration matcherClass = matcherClass(owner, matcher);
        J.MethodDeclaration factory = factory(owner, matcher);
        if (matcherClass == null || factory == null || factory.getBody() == null ||
            factory.getBody().getStatements().size() != 1 ||
            !(factory.getBody().getStatements().get(0) instanceof J.Return)) {
            return false;
        }
        Expression returned = ((J.Return) factory.getBody().getStatements().get(0)).getExpression();
        if (!(returned instanceof J.NewClass) ||
            !TypeUtils.isOfClassType(((J.NewClass) returned).getType(), matcher.classIn(owner.getType()))) {
            return false;
        }
        for (Statement statement : matcherClass.getBody().getStatements()) {
            if (statement instanceof J.MethodDeclaration &&
                "matchesSafely".equals(((J.MethodDeclaration) statement).getSimpleName())) {
                J.Block body = ((J.MethodDeclaration) statement).getBody();
                return body != null && body.printTrimmed().replaceAll("\\s", "").contains(matcher.comparison) &&
                       (matcher != JHipsterMatcher.SAME_NUMBER || asDecimal(matcherClass) != null);
            }
        }
        return false;
    }

    private static J.@Nullable ClassDeclaration matcherClass(J.ClassDeclaration owner, JHipsterMatcher matcher) {
        for (Statement statement : owner.getBody().getStatements()) {
            if (statement instanceof J.ClassDeclaration) {
                J.ClassDeclaration nested = (J.ClassDeclaration) statement;
                if (matcher.className.equals(nested.getSimpleName()) && nested.getExtends() != null &&
                    TypeUtils.isOfClassType(nested.getExtends().getType(), matcher.superType)) {
                    return nested;
                }
            }
        }
        return null;
    }

    private static J.@Nullable MethodDeclaration factory(J.ClassDeclaration owner, JHipsterMatcher matcher) {
        for (Statement statement : owner.getBody().getStatements()) {
            if (statement instanceof J.MethodDeclaration) {
                J.MethodDeclaration method = (J.MethodDeclaration) statement;
                if (matcher.factory.equals(method.getSimpleName()) && method.getMethodType() != null &&
                    method.getMethodType().getParameterTypes().size() == 1 &&
                    TypeUtils.isOfClassType(method.getMethodType().getParameterTypes().get(0), matcher.parameterType)) {
                    return method;
                }
            }
        }
        return null;
    }

    /**
     * The {@code asDecimal(Number)} helper of JHipster's {@code NumberMatcher}, which its requirement keeps using.
     */
    private static J.@Nullable MethodDeclaration asDecimal(J.ClassDeclaration numberMatcher) {
        for (Statement statement : numberMatcher.getBody().getStatements()) {
            if (statement instanceof J.MethodDeclaration && "asDecimal".equals(((J.MethodDeclaration) statement).getSimpleName()) &&
                ((J.MethodDeclaration) statement).hasModifier(J.Modifier.Type.Static)) {
                return (J.MethodDeclaration) statement;
            }
        }
        return null;
    }

    private static boolean isMatcherOfAnAssertion(J.MethodInvocation matcher, Cursor parent) {
        Object assertion = parent.getValue();
        return assertion instanceof J.MethodInvocation && ASSERT_THAT.matches((J.MethodInvocation) assertion) &&
               ((J.MethodInvocation) assertion).getArguments().size() == 2 &&
               ((J.MethodInvocation) assertion).getArguments().get(1) == matcher;
    }

    /**
     * Whether a reference to the matcher's class is part of the declarations that the migration replaces.
     */
    private static boolean isInDeclaration(Cursor cursor, JHipsterMatcher matcher, JavaType.FullyQualified owner) {
        for (Cursor c = cursor; c != null; c = c.getParent()) {
            Object value = c.getValue();
            if (value instanceof J.ClassDeclaration &&
                TypeUtils.isOfClassType(((J.ClassDeclaration) value).getType(), matcher.classIn(owner))) {
                return true;
            }
            if (value instanceof J.MethodDeclaration && matcher.factory.equals(((J.MethodDeclaration) value).getSimpleName())) {
                J.ClassDeclaration enclosing = c.firstEnclosing(J.ClassDeclaration.class);
                return enclosing != null && TypeUtils.isOfClassType(enclosing.getType(), owner.getFullyQualifiedName());
            }
        }
        return false;
    }

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor(Accumulator acc) {
        return new JavaVisitor<ExecutionContext>() {
            @Override
            public J visitClassDeclaration(J.ClassDeclaration classDecl, ExecutionContext ctx) {
                J.ClassDeclaration cd = classDecl;
                if (cd.getType() != null) {
                    for (JHipsterMatcher matcher : JHipsterMatcher.values()) {
                        if (acc.migrates(matcher.key(cd.getType())) && declares(cd, matcher)) {
                            cd = replaceDeclarations(cd, matcher);
                        }
                    }
                }
                if (cd != classDecl) {
                    // so that the requirements are written against the class with the helpers moved into it
                    setCursor(new Cursor(getCursor().getParentOrThrow(), cd));
                }
                J.ClassDeclaration visited = (J.ClassDeclaration) super.visitClassDeclaration(cd, ctx);
                if (moved.isEmpty() || visited.getType() == null) {
                    return visited;
                }
                JavaType.FullyQualified owner = visited.getType();
                J.ClassDeclaration formatted = visited;
                for (Statement s : formatted.getBody().getStatements()) {
                    JavaType.Method type = isMoved(s) ? ((J.MethodDeclaration) s).getMethodType() : null;
                    if (type != null) {
                        formatted = (J.ClassDeclaration) new CallsOf(type.withDeclaringType(owner)).visitNonNull(formatted, ctx);
                    }
                }
                moved.clear();
                return formatted;
            }

            /**
             * The helpers moved out of a matcher class, which are indented as in the class they come from.
             */
            private final Set<String> moved = new HashSet<>();

            private boolean isMoved(Statement statement) {
                return statement instanceof J.MethodDeclaration &&
                       moved.contains(((J.MethodDeclaration) statement).getSimpleName());
            }

            private J.ClassDeclaration replaceDeclarations(J.ClassDeclaration owner, JHipsterMatcher matcher) {
                J.ClassDeclaration matcherClass = matcherClass(owner, matcher);
                J.MethodDeclaration factory = factory(owner, matcher);
                J.MethodDeclaration asDecimal = matcher == JHipsterMatcher.SAME_NUMBER && matcherClass != null ?
                        asDecimal(matcherClass) : null;
                return owner.withBody(owner.getBody().withStatements(ListUtils.flatMap(owner.getBody().getStatements(), s -> {
                    if (s == matcherClass) {
                        return null;
                    }
                    if (s == factory && asDecimal != null) {
                        // the requirement keeps comparing the number as the matcher did
                        J.MethodDeclaration helper = reindent(asDecimal, indentation(asDecimal.getPrefix()), indentation(s.getPrefix()))
                                .withPrefix(s.getPrefix().withComments(Collections.emptyList()));
                        moved.add(helper.getSimpleName());
                        return Arrays.<Statement>asList(s, helper);
                    }
                    return s;
                })));
            }

            @Override
            public J visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
                J.MethodDeclaration md = (J.MethodDeclaration) super.visitMethodDeclaration(method, ctx);
                J.ClassDeclaration owner = getCursor().firstEnclosing(J.ClassDeclaration.class);
                if (owner == null || owner.getType() == null || md.getParameters().size() != 1 ||
                    !(md.getParameters().get(0) instanceof J.VariableDeclarations)) {
                    return md;
                }
                for (JHipsterMatcher matcher : JHipsterMatcher.values()) {
                    if (matcher.factory.equals(md.getSimpleName()) && acc.migrates(matcher.key(owner.getType())) &&
                        md.getMethodType() != null &&
                        TypeUtils.isOfClassType(md.getMethodType().getParameterTypes().get(0), matcher.parameterType)) {
                        String parameter = ((J.VariableDeclarations) md.getParameters().get(0)).getVariables().get(0).getSimpleName();
                        maybeAddImport("java.util.function.Consumer");
                        maybeAddImport("org.assertj.core.api.Assertions", "assertThat");
                        maybeRemoveImport(matcher.superType);
                        maybeRemoveImport("org.hamcrest.Description");
                        maybeRemoveImport("java.time.format.DateTimeParseException");
                        J.MethodDeclaration requirement = JavaTemplate.builder(String.format(matcher.requirement, parameter))
                                .contextSensitive()
                                .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "assertj-core-3"))
                                .imports("java.util.function.Consumer", matcher.parameterType)
                                .staticImports("org.assertj.core.api.Assertions.assertThat")
                                .build()
                                .apply(getCursor(), md.getCoordinates().replace());
                        return requirement.withLeadingAnnotations(md.getLeadingAnnotations())
                                .withPrefix(md.getPrefix().withComments(ListUtils.map(md.getPrefix().getComments(),
                                        comment -> comment instanceof Javadoc.DocComment ?
                                                (Comment) new JavadocVisitor<Integer>(new JavaVisitor<>()) {
                                                    @Override
                                                    public Javadoc visitText(Javadoc.Text text, Integer p) {
                                                        return text.withText(text.getText().replace(
                                                                "Creates a matcher that matches when ",
                                                                "Creates a requirement that "));
                                                    }
                                                }.visit((Javadoc.DocComment) comment, 0) : comment)));
                    }
                }
                return md;
            }

            @Override
            public J visitLambda(J.Lambda lambda, ExecutionContext ctx) {
                J visited = super.visitLambda(lambda, ctx);
                if (!(visited instanceof J.Lambda)) {
                    return visited;
                }
                J.Lambda l = (J.Lambda) visited;
                // `value -> assertThat(value).satisfies(requirement)`, as an assertion below becomes, is the requirement
                if (l.getParameters().getParameters().size() == 1 && l.getBody() instanceof J.MethodInvocation) {
                    J.MethodInvocation satisfies = (J.MethodInvocation) l.getBody();
                    String parameter = parameterName(l.getParameters().getParameters().get(0));
                    if (parameter != null && "satisfies".equals(satisfies.getSimpleName()) &&
                        satisfies.getArguments().size() == 1 && satisfies.getSelect() instanceof J.MethodInvocation &&
                        "assertThat".equals(((J.MethodInvocation) satisfies.getSelect()).getSimpleName()) &&
                        isRequirementCall(satisfies.getArguments().get(0))) {
                        List<Expression> actual = ((J.MethodInvocation) satisfies.getSelect()).getArguments();
                        if (actual.size() == 1 && actual.get(0) instanceof J.Identifier &&
                            parameter.equals(((J.Identifier) actual.get(0)).getSimpleName())) {
                            return satisfies.getArguments().get(0).withPrefix(l.getPrefix());
                        }
                    }
                }
                return l;
            }

            @Override
            public J visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J j = super.visitMethodInvocation(method, ctx);
                if (!(j instanceof J.MethodInvocation)) {
                    return j;
                }
                J.MethodInvocation mi = (J.MethodInvocation) j;
                JHipsterMatcher matcher = JHipsterMatcher.of(mi);
                if (matcher != null && acc.migrates(matcher.key(mi.getMethodType().getDeclaringType()))) {
                    return asRequirementCall(mi, matcher);
                }
                if (ASSERT_THAT.matches(mi) && mi.getArguments().size() == 2 && isRequirementCall(mi.getArguments().get(1))) {
                    maybeRemoveImport("org.hamcrest.MatcherAssert.assertThat");
                    maybeRemoveImport("org.hamcrest.MatcherAssert");
                    maybeAddImport("org.assertj.core.api.Assertions", "assertThat");
                    return JavaTemplate.builder("assertThat(#{any()}).satisfies(#{any()})")
                            .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "assertj-core-3"))
                            .staticImports("org.assertj.core.api.Assertions.assertThat")
                            .build()
                            .apply(getCursor(), mi.getCoordinates().replace(), mi.getArguments().get(0), mi.getArguments().get(1));
                }
                return mi;
            }
        };
    }

    private static String indentation(Space prefix) {
        String whitespace = prefix.getComments().isEmpty() ? prefix.getWhitespace() :
                prefix.getComments().get(prefix.getComments().size() - 1).getSuffix();
        return whitespace.substring(whitespace.lastIndexOf('\n') + 1);
    }

    /**
     * A declaration moved out of a nested class, with each of its lines indented as deep as where it moves to.
     */
    private static J.MethodDeclaration reindent(J.MethodDeclaration method, String from, String to) {
        if (from.equals(to)) {
            return method;
        }
        return (J.MethodDeclaration) new JavaIsoVisitor<Integer>() {
            @Override
            public Space visitSpace(@Nullable Space space, Space.Location loc, Integer p) {
                Space s = super.visitSpace(space, loc, p);
                return s == null ? null : s.withWhitespace(shift(s.getWhitespace()))
                        .withComments(ListUtils.map(s.getComments(), c -> c.withSuffix(shift(c.getSuffix()))));
            }

            private String shift(String whitespace) {
                return whitespace.replace("\n" + from, "\n" + to);
            }
        }.visitNonNull(method, 0);
    }

    /**
     * Gives the calls of a helper the type it has in the class it moved to, which a template written against that
     * class can't know of yet.
     */
    private static class CallsOf extends JavaIsoVisitor<ExecutionContext> {
        private final JavaType.Method helper;

        CallsOf(JavaType.Method helper) {
            this.helper = helper;
        }

        @Override
        public J.MethodDeclaration visitMethodDeclaration(J.MethodDeclaration method, ExecutionContext ctx) {
            J.MethodDeclaration md = super.visitMethodDeclaration(method, ctx);
            return helper.getName().equals(md.getSimpleName()) ? md.withMethodType(helper).withName(md.getName().withType(helper)) : md;
        }

        @Override
        public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
            J.MethodInvocation mi = super.visitMethodInvocation(method, ctx);
            if (helper.getName().equals(mi.getSimpleName()) && mi.getSelect() == null &&
                mi.getArguments().size() == helper.getParameterTypes().size()) {
                return mi.withMethodType(helper).withName(mi.getName().withType(helper));
            }
            return mi;
        }
    }

    private static @Nullable String parameterName(J parameter) {
        if (parameter instanceof J.Identifier) {
            return ((J.Identifier) parameter).getSimpleName();
        }
        if (parameter instanceof J.VariableDeclarations && ((J.VariableDeclarations) parameter).getVariables().size() == 1) {
            return ((J.VariableDeclarations) parameter).getVariables().get(0).getSimpleName();
        }
        return null;
    }

    /**
     * The call of a factory, typed as the requirement it now returns.
     */
    private static J.MethodInvocation asRequirementCall(J.MethodInvocation call, JHipsterMatcher matcher) {
        JavaType.Method type = call.getMethodType();
        if (type == null) {
            return call;
        }
        JavaType.Parameterized consumer = new JavaType.Parameterized(null,
                JavaType.ShallowClass.build("java.util.function.Consumer"),
                Collections.singletonList(JavaType.ShallowClass.build("java.lang." + matcher.valueType)));
        JavaType.Method requirement = type.withReturnType(consumer);
        return call.withMethodType(requirement).withName(call.getName().withType(requirement));
    }

    private static boolean isRequirementCall(Expression expression) {
        if (!(expression instanceof J.MethodInvocation)) {
            return false;
        }
        JavaType.Method type = ((J.MethodInvocation) expression).getMethodType();
        if (type == null || type.getParameterTypes().size() != 1) {
            return false;
        }
        for (JHipsterMatcher matcher : JHipsterMatcher.values()) {
            if (matcher.factory.equals(type.getName()) &&
                TypeUtils.isOfClassType(type.getParameterTypes().get(0), matcher.parameterType) &&
                TypeUtils.isOfClassType(type.getReturnType(), "java.util.function.Consumer")) {
                return true;
            }
        }
        return false;
    }
}
