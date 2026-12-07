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
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.JavaTemplate;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.tree.Expression;
import org.openrewrite.java.tree.Flag;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.JRightPadded;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.Space;
import org.openrewrite.java.tree.TypeUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import static java.util.Arrays.asList;

/**
 * RestAssured's legacy style declares the checks of the response before the request is sent, as in
 * {@code expect().body("name", equalTo("john")).when().get("/users/1")}. The checks move after the request, as
 * {@code when().get("/users/1").then().body("name", equalTo("john"))}, which RestAssured makes in the same way, so that
 * {@link HamcrestRestAssuredToAssertJ} can turn their matchers into assertions.
 */
public class HamcrestRestAssuredExpectToThen extends Recipe {

    private static final String RESPONSE_SPECIFICATION = "io.restassured.specification.ResponseSpecification";
    private static final String RESPONSE_LOG_SPECIFICATION = "io.restassured.specification.ResponseLogSpecification";
    private static final String REQUEST_SPECIFICATION = "io.restassured.specification.RequestSpecification";

    private static final List<String> REQUESTS = asList("get", "post", "put", "patch", "delete", "head", "options", "request");
    private static final List<String> STARTS = asList("expect", "then", "response");
    /**
     * Calls of a response specification that only connect its checks, as in {@code given().then().expect()..}, and that
     * a {@code ValidatableResponse} doesn't have.
     */
    private static final List<String> CONNECTORS = asList("expect", "response", "that");

    @Getter
    final String displayName = "Move RestAssured's checks declared before the request after it";

    @Getter
    final String description = "RestAssured's legacy `expect()` declares the checks of the response before the request " +
            "is sent. Where they take Hamcrest matchers, they move after the request, as `then()` checks, which the " +
            "migration of RestAssured's matchers to AssertJ takes on.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesType<>(RESPONSE_SPECIFICATION, true), new JavaIsoVisitor<ExecutionContext>() {
            @Override
            public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, ExecutionContext ctx) {
                J.MethodInvocation m = super.visitMethodInvocation(method, ctx);
                Expectations expectations = Expectations.of(m);
                if (expectations == null) {
                    return m;
                }
                boolean valueUsed = !(getCursor().getParentTreeCursor().getValue() instanceof J.Block);
                List<Object> parameters = new ArrayList<>();
                StringBuilder code = new StringBuilder();
                if (expectations.request == null) {
                    code.append("RestAssured.given()");
                    maybeAddImport("io.restassured.RestAssured");
                    maybeRemoveImport("io.restassured.RestAssured.expect");
                } else {
                    code.append("#{any(" + REQUEST_SPECIFICATION + ")}");
                    parameters.add(expectations.request);
                }
                if (expectations.when != null) {
                    code.append(".when()");
                }
                append(code, parameters, expectations.send);
                code.append(".then()");
                for (J.MethodInvocation check : expectations.checks) {
                    append(code, parameters, check);
                }
                if (valueUsed) {
                    code.append(".extract().response()");
                }
                J.MethodInvocation replaced = JavaTemplate.builder(code.toString())
                        .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "rest-assured-5", "hamcrest-3"))
                        .imports("io.restassured.RestAssured")
                        .build()
                        .apply(getCursor(), m.getCoordinates().replace(), parameters.toArray());
                return expectations.keepLayout(replaced).withPrefix(m.getPrefix());
            }

            private void append(StringBuilder code, List<Object> parameters, J.MethodInvocation call) {
                code.append('.').append(call.getSimpleName()).append('(');
                List<Expression> args = call.getArguments();
                for (int i = 0; i < args.size(); i++) {
                    if (args.get(i) instanceof J.Empty) {
                        continue;
                    }
                    code.append(i == 0 ? "" : ", ").append("#{any()}");
                    parameters.add(args.get(i));
                }
                code.append(')');
            }
        });
    }

    /**
     * A request sent with checks declared before it: the request specification, if any, the call that starts the
     * checks, the checks, {@code when()}, if any, and the call that sends the request.
     */
    private static final class Expectations {
        final @Nullable Expression request;
        final J.MethodInvocation start;
        /**
         * The checks in the order they are made, {@code log()}, {@code all()} and {@code and()} too.
         */
        final List<J.MethodInvocation> checks;
        final J.@Nullable MethodInvocation when;
        final J.MethodInvocation send;

        private Expectations(@Nullable Expression request, J.MethodInvocation start, List<J.MethodInvocation> checks,
                             J.@Nullable MethodInvocation when, J.MethodInvocation send) {
            this.request = request;
            this.start = start;
            this.checks = checks;
            this.when = when;
            this.send = send;
        }

        static @Nullable Expectations of(J.MethodInvocation send) {
            if (!REQUESTS.contains(send.getSimpleName()) || send.getSelect() == null ||
                !TypeUtils.isAssignableTo("io.restassured.response.Response", send.getType())) {
                return null;
            }
            Expression current = send.getSelect();
            J.MethodInvocation when = null;
            if (current instanceof J.MethodInvocation && "when".equals(((J.MethodInvocation) current).getSimpleName()) &&
                isOf(((J.MethodInvocation) current).getSelect(), RESPONSE_SPECIFICATION)) {
                when = (J.MethodInvocation) current;
                current = when.getSelect();
            }
            if (!isOf(current, RESPONSE_SPECIFICATION)) {
                return null;
            }
            List<J.MethodInvocation> checks = new ArrayList<>();
            while (current instanceof J.MethodInvocation) {
                J.MethodInvocation call = (J.MethodInvocation) current;
                if (isStart(call)) {
                    Collections.reverse(checks);
                    if (!hasCheckOfMatcher(checks)) {
                        return null;
                    }
                    Expression request = call.getMethodType() != null && call.getMethodType().hasFlags(Flag.Static) ?
                            null : call.getSelect();
                    return new Expectations(request, call, checks, when, send);
                }
                if (!isOf(call, RESPONSE_SPECIFICATION) && !isOf(call, RESPONSE_LOG_SPECIFICATION)) {
                    // such as `given()`, which goes back to the request specification
                    return null;
                }
                if (!(CONNECTORS.contains(call.getSimpleName()) && call.getArguments().get(0) instanceof J.Empty)) {
                    checks.add(call);
                }
                current = call.getSelect();
            }
            return null;
        }

        /**
         * {@code RestAssured.expect()}, or {@code expect()}, {@code then()} or {@code response()} of a request
         * specification.
         */
        private static boolean isStart(J.MethodInvocation call) {
            JavaType.Method type = call.getMethodType();
            if (type == null || !STARTS.contains(call.getSimpleName()) ||
                !TypeUtils.isOfClassType(type.getReturnType(), RESPONSE_SPECIFICATION)) {
                return false;
            }
            if (TypeUtils.isOfClassType(type.getDeclaringType(), "io.restassured.RestAssured")) {
                return "expect".equals(call.getSimpleName());
            }
            return call.getSelect() != null && isOf(call.getSelect(), REQUEST_SPECIFICATION);
        }

        private static boolean isOf(@Nullable Expression expression, String type) {
            return expression != null && TypeUtils.isAssignableTo(type, expression.getType());
        }

        private static boolean hasCheckOfMatcher(List<J.MethodInvocation> checks) {
            for (J.MethodInvocation check : checks) {
                for (Expression arg : check.getArguments()) {
                    if (HamcrestRemainingMatchersToAssertJ.isHamcrestMatcher(arg) &&
                        !HamcrestRemainingMatchersToAssertJ.MockitoArgument.wrapsOwnMatcher(arg)) {
                        return true;
                    }
                }
            }
            return false;
        }

        /**
         * Gives each call of the chain the template wrote the space before its dot that it had before, so that a chain
         * written over several lines stays so. {@code then()} takes the place of the call that started the checks.
         */
        J.MethodInvocation keepLayout(J.MethodInvocation replaced) {
            List<J.MethodInvocation> written = new ArrayList<>();
            Expression current = replaced;
            while (current instanceof J.MethodInvocation) {
                written.add((J.MethodInvocation) current);
                current = ((J.MethodInvocation) current).getSelect();
            }
            // from the first call written: [given()], [when()], send, then(), checks.., [extract(), response()]
            Collections.reverse(written);
            int requestCalls = request == null ? 1 : 0;
            for (Expression e = request; e instanceof J.MethodInvocation; e = ((J.MethodInvocation) e).getSelect()) {
                requestCalls++;
            }
            List<J.MethodInvocation> originals = new ArrayList<>();
            if (when != null) {
                originals.add(when);
            }
            originals.add(send);
            originals.add(start);
            originals.addAll(checks);
            Map<J.MethodInvocation, Space> spaces = new IdentityHashMap<>();
            for (int i = 0; i < originals.size() && requestCalls + i < written.size(); i++) {
                J.MethodInvocation original = originals.get(i);
                JRightPadded<Expression> select = original.getPadding().getSelect();
                if (select != null && original.getSelect() != null) {
                    spaces.put(written.get(requestCalls + i), select.getAfter());
                }
            }
            if (spaces.isEmpty()) {
                return replaced;
            }
            return (J.MethodInvocation) new JavaIsoVisitor<Integer>() {
                @Override
                public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, Integer p) {
                    J.MethodInvocation m = super.visitMethodInvocation(method, p);
                    for (Map.Entry<J.MethodInvocation, Space> entry : spaces.entrySet()) {
                        if (entry.getKey().getId().equals(m.getId()) && m.getPadding().getSelect() != null) {
                            return m.getPadding().withSelect(m.getPadding().getSelect().withAfter(entry.getValue()));
                        }
                    }
                    return m;
                }
            }.visitNonNull(replaced, 0);
        }
    }
}
