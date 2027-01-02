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
import org.openrewrite.*;
import org.openrewrite.internal.ListUtils;
import org.openrewrite.java.AnnotationMatcher;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.search.UsesType;
import org.openrewrite.java.service.AnnotationService;
import org.openrewrite.java.trait.Scope;
import org.openrewrite.java.tree.J;
import org.openrewrite.java.tree.J.Modifier.Type;
import org.openrewrite.java.tree.JavaType;
import org.openrewrite.java.tree.TypeUtils;

import java.time.Duration;
import java.util.Arrays;

public class TempDirNonFinal extends Recipe {

    private static final AnnotationMatcher TEMPDIR_ANNOTATION_MATCHER = new AnnotationMatcher(
            "@org.junit.jupiter.api.io.TempDir");

    private static final AnnotationMatcher LAZY_GETTER_MATCHER = new AnnotationMatcher("@lombok.Getter(lazy=true)");

    @Getter
    final String displayName = "Make `@TempDir` fields non-final";

    @Getter
    final String description = "Make JUnit 5's `org.junit.jupiter.api.io.TempDir` fields non-final.";

    @Override
    public TreeVisitor<?, ExecutionContext> getVisitor() {
        return Preconditions.check(new UsesType<>("org.junit.jupiter.api.io.TempDir", false), new TempDirVisitor());
    }

    private static class TempDirVisitor extends JavaIsoVisitor<ExecutionContext> {
        @Override
        public J.VariableDeclarations visitVariableDeclarations(J.VariableDeclarations multiVariable, ExecutionContext ctx) {
            J.VariableDeclarations varDecls = super.visitVariableDeclarations(multiVariable, ctx);
            if (varDecls.getLeadingAnnotations().stream().anyMatch(TEMPDIR_ANNOTATION_MATCHER::matches) &&
                varDecls.hasModifier(Type.Final) && isField(getCursor()) && !canBeConstant(varDecls) && !canBeResource(varDecls) &&
                !isReadByLombok(varDecls)) {
                return maybeAutoFormat(varDecls, varDecls.withModifiers(ListUtils
                                .filter(varDecls.getModifiers(), modifier -> modifier.getType() != Type.Final)),
                        ctx, getCursor().getParentOrThrow());
            }
            return varDecls;
        }

        // Lombok leaves initialized final fields out of constructors and builders, and requires the other final fields
        private boolean isReadByLombok(J.VariableDeclarations field) {
            J declaring = getCursor().getParentTreeCursor().getParentTreeCursor().getValue();
            if (field.hasModifier(Type.Static) || !(declaring instanceof J.ClassDeclaration)) {
                return false;
            }
            if (field.getVariables().stream().anyMatch(v -> v.getInitializer() != null) &&
                (isAnnotated(declaring, "AllArgsConstructor", "Builder", "With", "experimental.SuperBuilder") ||
                 isAnnotated(field, "With") ||
                 field.getLeadingAnnotations().stream().anyMatch(LAZY_GETTER_MATCHER::matches))) {
                return true;
            }
            return field.getVariables().stream().anyMatch(v -> v.getInitializer() == null) &&
                   !isAnnotated(field, "NonNull") &&
                   (isAnnotated(declaring, "RequiredArgsConstructor") ||
                    isAnnotated(declaring, "Data") && !hasOtherConstructor((J.ClassDeclaration) declaring));
        }

        // `@Data` adds its constructor only to a class without any other
        private boolean hasOtherConstructor(J.ClassDeclaration declaring) {
            return isAnnotated(declaring, "AllArgsConstructor", "NoArgsConstructor", "Builder", "experimental.SuperBuilder") ||
                   declaring.getBody().getStatements().stream()
                           .anyMatch(s -> s instanceof J.MethodDeclaration && ((J.MethodDeclaration) s).isConstructor());
        }

        private boolean isAnnotated(J j, String... lombokAnnotations) {
            AnnotationService annotations = service(AnnotationService.class);
            return Arrays.stream(lombokAnnotations).anyMatch(a -> annotations.isAnnotatedWith(j, "lombok." + a));
        }
    }

    // JUnit accepts no such field, and without `final` a constant can no longer be a `case` label or an annotation value
    private static boolean canBeConstant(J.VariableDeclarations varDecls) {
        return varDecls.getType() instanceof JavaType.Primitive || TypeUtils.isString(varDecls.getType());
    }

    // JUnit accepts no such field either, and `try (field)` needs a final one
    private static boolean canBeResource(J.VariableDeclarations varDecls) {
        return TypeUtils.isAssignableTo("java.lang.AutoCloseable", varDecls.getType());
    }

    private static boolean isField(Cursor declarations) {
        return Scope.bindingOf(declarations, declarations.<J.VariableDeclarations>getValue().getVariables().get(0))
                .map(binding -> binding.getKind() == Scope.Kind.MEMBER)
                .orElse(false);
    }

    @Getter
    final Duration estimatedEffortPerOccurrence = Duration.ofMinutes(1);
}
