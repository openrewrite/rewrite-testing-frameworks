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

import lombok.Getter;
import org.jspecify.annotations.Nullable;
import org.openrewrite.Cursor;
import org.openrewrite.ExecutionContext;
import org.openrewrite.Preconditions;
import org.openrewrite.Recipe;
import org.openrewrite.TreeVisitor;
import org.openrewrite.java.*;
import org.openrewrite.java.search.UsesMethod;
import org.openrewrite.java.trait.Scope;
import org.openrewrite.java.tree.*;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import java.util.stream.Stream;

import static java.util.Collections.singleton;
import static java.util.Collections.singletonList;

public class RemoveTryCatchFailBlocks extends Recipe {
    private static final MethodMatcher ASSERT_FAIL_NO_ARG = new MethodMatcher("org.junit.jupiter.api.Assertions fail()");
    private static final MethodMatcher ASSERT_FAIL_STRING_ARG = new MethodMatcher("org.junit.jupiter.api.Assertions fail(String)");
    private static final MethodMatcher ASSERT_FAIL_THROWABLE_ARG = new MethodMatcher("org.junit.jupiter.api.Assertions fail(.., Throwable)");
    private static final List<MethodMatcher> ABORTS_TEST = Arrays.asList(
            new MethodMatcher("org.junit.jupiter.api.Assumptions assume*(..)"),
            new MethodMatcher("org.junit.jupiter.api.Assumptions abort(..)"),
            new MethodMatcher("org.junit.Assume assume*(..)"),
            new MethodMatcher("org.assertj.core.api.Assumptions assume*(..)"));
    private static final List<MethodMatcher> EXPECTS_EXCEPTION = Arrays.asList(
            new MethodMatcher("org.junit.jupiter.api.Assertions assertThrows*(..)"),
            new MethodMatcher("org.assertj.core.api.Assertions assertThatThrownBy(..)"),
            new MethodMatcher("org.assertj.core.api.ThrowableTypeAssert isThrownBy(..)"));
    private static final MethodMatcher GET_MESSAGE_MATCHER = new MethodMatcher("java.lang.Throwable getMessage()");

    @Getter
    final String displayName = "Replace `fail()` in `try-catch` blocks with `Assertions.assertDoesNotThrow(() -> { ... })`";

    @Getter
    final String description = "Replace `try-catch` blocks where `catch` merely contains a `fail()` for `fail(String)` statement " +
            "with `Assertions.assertDoesNotThrow(() -> { ... })`.";

    @Getter
    final Set<String> tags = singleton("RSPEC-S3658");

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesMethod<>("org.junit.jupiter.api.Assertions fail(..)", false), new RemoveTryCatchBlocksFromUnitsTestsVisitor());
    }

    private static class RemoveTryCatchBlocksFromUnitsTestsVisitor extends JavaVisitor<ExecutionContext> {
        @Override
        public J visitTry(J.Try jtry, ExecutionContext ctx) {
            J.Try try_ = (J.Try) super.visitTry(jtry, ctx);
            // only one catch block, such that we know it's safe to apply this recipe, and doesn't have resources
            if (try_.getResources() != null || try_.getCatches().size() != 1 || try_.getFinally() != null) {
                return try_;
            }

            // Skip if any return is found, since we can't return from `assertDoesNotThrow`
            AtomicBoolean returnFound = new JavaIsoVisitor<AtomicBoolean>() {
                @Override
                public J.Return visitReturn(J.Return _return, AtomicBoolean atomicBoolean) {
                    atomicBoolean.set(true);
                    return _return;
                }
            }.reduce(try_, new AtomicBoolean(false), getCursor().getParentOrThrow());
            if (returnFound.get()) {
                return try_;
            }
            Cursor body = new Cursor(getCursor(), jtry.getBody());
            if (!Scope.lambdaCanCapture(singletonList(body)) || jumpsOut(jtry.getBody())) {
                return try_;
            }

            /*
            Only one statement in the catch block, which is a fail(), with no or a simple String argument.
            We would not want to convert for instance fail(cleanUpAndReturnMessage()) might still have side
            effects that we don't want to remove.
             */
            J.Try.Catch catchBlock = try_.getCatches().get(0);
            if (catchBlock.getBody().getStatements().size() != 1) {
                return try_;
            }
            Statement statement = catchBlock.getBody().getStatements().get(0);
            if (!(statement instanceof J.MethodInvocation)) {
                return try_;
            }
            J.MethodInvocation failCall = (J.MethodInvocation) statement;
            if (!ASSERT_FAIL_NO_ARG.matches(failCall) &&
                    !ASSERT_FAIL_STRING_ARG.matches(failCall) &&
                    !ASSERT_FAIL_THROWABLE_ARG.matches(failCall)) {
                return try_;
            }

            if (letsExpectedExceptionPass(try_)) {
                return try_;
            }

            // Only replace known cases
            Expression failCallArgument = failCall.getArguments().get(0);
            if (failCallArgument instanceof J.Empty) {
                return replaceWithAssertDoesNotThrowWithoutStringExpression(ctx, try_);
            }
            if (failCallArgument instanceof J.MethodInvocation && GET_MESSAGE_MATCHER.matches(failCallArgument)) {
                return replaceWithAssertDoesNotThrowWithoutStringExpression(ctx, try_);
            }
            if (failCallArgument instanceof J.Literal) {
                return replaceWithAssertDoesNotThrowWithStringExpression(ctx, try_, failCallArgument);
            }
            if (isException(failCallArgument)) {
                return replaceWithAssertDoesNotThrowWithoutStringExpression(ctx, try_);
            }
            if (failCallArgument instanceof J.Binary) {
                J.Binary binaryArg = (J.Binary) failCallArgument;
                Expression left = binaryArg.getLeft();
                Expression right = binaryArg.getRight();
                // Rewrite fail("message: " + e), fail("message: " + e.getMessage())
                if (left instanceof J.Literal && (GET_MESSAGE_MATCHER.matches(right) || isException(right))) {
                    return replaceWithAssertDoesNotThrowWithStringExpression(ctx, try_, left);
                }
            }

            // Fall back to making no change at all
            return try_;
        }

        /**
         * Whether a `break` or `continue` leaves the block, which it can't do from a lambda.
         */
        private static boolean jumpsOut(J.Block block) {
            return new JavaIsoVisitor<AtomicBoolean>() {
                @Override
                public J.Break visitBreak(J.Break breakStatement, AtomicBoolean found) {
                    if (!isTargetInBlock(breakStatement.getLabel(), it -> it instanceof Loop || it instanceof J.Switch)) {
                        found.set(true);
                    }
                    return breakStatement;
                }

                @Override
                public J.Continue visitContinue(J.Continue continueStatement, AtomicBoolean found) {
                    if (!isTargetInBlock(continueStatement.getLabel(), it -> it instanceof Loop)) {
                        found.set(true);
                    }
                    return continueStatement;
                }

                private boolean isTargetInBlock(J.@Nullable Identifier label, Predicate<Object> target) {
                    return getCursor().getPathAsStream().anyMatch(it -> label == null ? target.test(it) :
                            it instanceof J.Label && ((J.Label) it).getLabel().getSimpleName().equals(label.getSimpleName()));
                }
            }.reduce(block, new AtomicBoolean()).get();
        }

        private static boolean isException(Expression expression) {
            return expression instanceof J.Identifier && TypeUtils.isAssignableTo("java.lang.Throwable", expression.getType());
        }

        private J.MethodInvocation replaceWithAssertDoesNotThrowWithoutStringExpression(ExecutionContext ctx, J.Try try_) {
            maybeAddImport("org.junit.jupiter.api.Assertions");
            maybeRemoveCatchTypes(try_);
            return JavaTemplate.builder("Assertions.assertDoesNotThrow(() -> #{any()});")
                    .imports("org.junit.jupiter.api.Assertions")
                    .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "junit-jupiter-api-5"))
                    .build()
                    .apply(getCursor(), try_.getCoordinates().replace(), try_.getBody());
        }

        private void maybeRemoveCatchTypes(J.Try try_) {
            maybeRemoveImport("org.junit.jupiter.api.Assertions.fail");
            JavaType catchType = try_.getCatches().get(0).getParameter().getTree().getType();
            if (catchType != null) {
                Stream.of(catchType)
                        .flatMap(t -> t instanceof JavaType.MultiCatch ? ((JavaType.MultiCatch) t).getThrowableTypes().stream() : Stream.of(t))
                        .map(TypeUtils::asFullyQualified)
                        .filter(Objects::nonNull)
                        .forEach(t -> maybeRemoveImport(t.getFullyQualifiedName()));
            }
        }

        private J.MethodInvocation replaceWithAssertDoesNotThrowWithStringExpression(ExecutionContext ctx, J.Try try_, Expression failCallArgument) {
            // Retain the fail(String) call argument
            maybeAddImport("org.junit.jupiter.api.Assertions");
            maybeRemoveCatchTypes(try_);
            return JavaTemplate.builder("Assertions.assertDoesNotThrow(() -> #{any()}, #{any(String)});")
                    .imports("org.junit.jupiter.api.Assertions")
                    .javaParser(JavaParser.fromJavaVersion().classpathFromResources(ctx, "junit-jupiter-api-5"))
                    .build()
                    .apply(getCursor(), try_.getCoordinates().replace(), try_.getBody(), failCallArgument);
        }

        // `assertDoesNotThrow` turns every exception into a failure, where the `try` lets those through that it doesn't catch
        private boolean letsExpectedExceptionPass(J.Try try_) {
            JavaType caught = try_.getCatches().get(0).getParameter().getTree().getType();
            if (TypeUtils.isOfClassType(caught, "java.lang.Throwable")) {
                return false;
            }
            J.Lambda lambda = getCursor().firstEnclosing(J.Lambda.class);
            J.MethodInvocation call = getCursor().firstEnclosing(J.MethodInvocation.class);
            if (lambda != null && call != null && call.getArguments().stream().anyMatch(a -> a.getId().equals(lambda.getId())) &&
                    EXPECTS_EXCEPTION.stream().anyMatch(m -> m.matches(call))) {
                return true;
            }
            if (TypeUtils.isOfClassType(caught, "java.lang.Exception") || TypeUtils.isOfClassType(caught, "java.lang.RuntimeException")) {
                return false;
            }
            return new JavaIsoVisitor<AtomicBoolean>() {
                @Override
                public J.MethodInvocation visitMethodInvocation(J.MethodInvocation method, AtomicBoolean found) {
                    if (ABORTS_TEST.stream().anyMatch(m -> m.matches(method))) {
                        found.set(true);
                    }
                    return super.visitMethodInvocation(method, found);
                }
            }.reduce(try_.getBody(), new AtomicBoolean(false)).get();
        }
    }
}
