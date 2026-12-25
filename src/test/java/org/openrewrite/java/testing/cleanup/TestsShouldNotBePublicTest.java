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
package org.openrewrite.java.testing.cleanup;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.Issue;
import org.openrewrite.java.JavaIsoVisitor;
import org.openrewrite.java.JavaParser;
import org.openrewrite.java.tree.J;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import javax.tools.JavaCompiler;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openrewrite.java.Assertions.java;

class TestsShouldNotBePublicTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "junit-jupiter-api-5", "junit-jupiter-params-5"))
                .recipe(new TestsShouldNotBePublic(false));
    }

    @DocumentExample
    @Test
    void removePublicClassModifiers() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Nested;
                                import org.junit.jupiter.api.Test;

                                public class ATest {

                                    @Test
                                    void testMethod() {
                                    }

                                    @Nested
                                    public class NestedTestClass {

                                        @Test
                                        void anotherTestMethod() {
                                        }
                                    }

                                    @Nested
                                    public class AnotherNestedTestClass {

                                        private static final String CONSTANT = "foo";

                                        private void setup() {
                                        }

                                        @Test
                                        void anotherTestMethod() {
                                        }
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.Nested;
                                import org.junit.jupiter.api.Test;

                                class ATest {

                                    @Test
                                    void testMethod() {
                                    }

                                    @Nested
                                    class NestedTestClass {

                                        @Test
                                        void anotherTestMethod() {
                                        }
                                    }

                                    @Nested
                                    class AnotherNestedTestClass {

                                        private static final String CONSTANT = "foo";

                                        private void setup() {
                                        }

                                        @Test
                                        void anotherTestMethod() {
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/1359")
    @Test
    void removePublicClassModifierWhenTestMethodsAreInherited() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                public abstract class AbstractSmokeTest {
                                    @Test
                                    void smokeTest() {
                                    }
                                }
                                """
                ),
                java(
                        """
                                public class ConcreteSmokeTest extends AbstractSmokeTest {
                                }
                                """,
                        """
                                class ConcreteSmokeTest extends AbstractSmokeTest {
                                }
                                """
                )
        );
    }

    @Test
    void removePublicClassModifierWhenTestMethodsAreInheritedFromInterface() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.Test;

                                interface SmokeTests {
                                    @Test
                                    default void smokeTest() {
                                    }
                                }
                                """
                ),
                java(
                        """
                                public class ConcreteSmokeTest implements SmokeTests {
                                }
                                """,
                        """
                                class ConcreteSmokeTest implements SmokeTests {
                                }
                                """
                )
        );
    }

    @Test
    void removePublicMethodModifiers() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.*;
                                import org.junit.jupiter.api.*;
                                import org.junit.jupiter.params.ParameterizedTest;
                                import org.junit.jupiter.params.provider.ValueSource;

                                class ATest {

                                    @BeforeEach
                                    public void beforeEachMethod() {
                                    }

                                    @AfterEach
                                    public void afterEachMethod() {
                                    }

                                    @Test
                                    public void testMethod() {
                                    }

                                    @RepeatedTest(2)
                                    public void repeatedTestMethod() {
                                    }

                                    @ValueSource(strings = {"a", "b"})
                                    @ParameterizedTest
                                    public void parameterizedTestMethod(String input) {
                                    }

                                    @TestFactory
                                    public Collection<DynamicTest> testFactoryMethod() {
                                        return null;
                                    }
                                }
                                """,
                        """
                                import java.util.*;
                                import org.junit.jupiter.api.*;
                                import org.junit.jupiter.params.ParameterizedTest;
                                import org.junit.jupiter.params.provider.ValueSource;

                                class ATest {

                                    @BeforeEach
                                    void beforeEachMethod() {
                                    }

                                    @AfterEach
                                    void afterEachMethod() {
                                    }

                                    @Test
                                    void testMethod() {
                                    }

                                    @RepeatedTest(2)
                                    void repeatedTestMethod() {
                                    }

                                    @ValueSource(strings = {"a", "b"})
                                    @ParameterizedTest
                                    void parameterizedTestMethod(String input) {
                                    }

                                    @TestFactory
                                    Collection<DynamicTest> testFactoryMethod() {
                                        return null;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void removeProtectedMethodModifiers() {
        //language=java
        rewriteRun(
                spec -> spec.recipe(new TestsShouldNotBePublic(true)),
                java(
                        """
                                import java.util.*;
                                import org.junit.jupiter.api.*;
                                import org.junit.jupiter.params.ParameterizedTest;
                                import org.junit.jupiter.params.provider.ValueSource;

                                class ATest {

                                    @BeforeEach
                                    protected void beforeEachMethod() {
                                    }

                                    @AfterEach
                                    protected void afterEachMethod() {
                                    }

                                    @Test
                                    protected void testMethod() {
                                    }

                                    @RepeatedTest(2)
                                    protected void repeatedTestMethod() {
                                    }

                                    @ValueSource(strings = {"a", "b"})
                                    @ParameterizedTest
                                    protected void parameterizedTestMethod(String input) {
                                    }

                                    @TestFactory
                                    protected Collection<DynamicTest> testFactoryMethod() {
                                        return null;
                                    }
                                }
                                """,
                        """
                                import java.util.*;
                                import org.junit.jupiter.api.*;
                                import org.junit.jupiter.params.ParameterizedTest;
                                import org.junit.jupiter.params.provider.ValueSource;

                                class ATest {

                                    @BeforeEach
                                    void beforeEachMethod() {
                                    }

                                    @AfterEach
                                    void afterEachMethod() {
                                    }

                                    @Test
                                    void testMethod() {
                                    }

                                    @RepeatedTest(2)
                                    void repeatedTestMethod() {
                                    }

                                    @ValueSource(strings = {"a", "b"})
                                    @ParameterizedTest
                                    void parameterizedTestMethod(String input) {
                                    }

                                    @TestFactory
                                    Collection<DynamicTest> testFactoryMethod() {
                                        return null;
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/308")
    @Test
    void removePublicClassModifierForMetaAnnotatedTestMethod() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.lang.annotation.Retention;
                                import java.lang.annotation.RetentionPolicy;
                                import org.junit.jupiter.api.Test;

                                @Retention(RetentionPolicy.RUNTIME)
                                @Test
                                public @interface CustomTest {
                                }
                                """
                ),
                java(
                        """
                                public class ATest {

                                    @CustomTest
                                    void testMethod() {
                                    }
                                }
                                """,
                        """
                                class ATest {

                                    @CustomTest
                                    void testMethod() {
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void preserveLifecycleMethodThroughBinaryIntermediateClass(@TempDir Path tempDir) throws Exception {
        var baseSource = """
                package base;

                import org.junit.jupiter.api.BeforeEach;

                public class BaseTest<T> {
                    @BeforeEach
                    public void setUp() {
                    }

                    public void helper() {
                    }
                }
                """;
        Path baseFile = tempDir.resolve("base/BaseTest.java");
        Path middleFile = tempDir.resolve("middle/MiddleTest.java");
        Path classes = tempDir.resolve("classes");
        Files.createDirectories(baseFile.getParent());
        Files.createDirectories(middleFile.getParent());
        Files.createDirectories(classes);
        Files.writeString(baseFile, baseSource);
        Files.writeString(middleFile, """
                package middle;

                public class MiddleTest extends base.BaseTest<String> {
                }
                """);
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        assertThat(compiler).isNotNull();
        var diagnostics = new StringWriter();
        try (StandardJavaFileManager fileManager = compiler.getStandardFileManager(null, null, null)) {
            assertThat(compiler.getTask(diagnostics, fileManager, null,
                    List.of("-classpath", Path.of(BeforeEach.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toString(),
                            "-d", classes.toString()), null,
                    fileManager.getJavaFileObjects(baseFile, middleFile)).call())
                    .as("Compile the actual base and intermediate fixtures: %s", diagnostics)
                    .isTrue();
        }
        // The parser must see the base only as source, behind the binary intermediate class
        Files.delete(classes.resolve("base/BaseTest.class"));
        var classpath = new ArrayList<Path>(JavaParser.dependenciesFromResources(new InMemoryExecutionContext(), "junit-jupiter-api-5"));
        classpath.add(classes);
        rewriteRun(
                spec -> spec.parser(JavaParser.fromJavaVersion().classpath(classpath)),
                java(baseSource),
                java(
                        """
                                package child;

                                import middle.MiddleTest;
                                import org.junit.jupiter.api.BeforeEach;
                                import org.junit.jupiter.api.Test;

                                class ChildTest extends MiddleTest {
                                    @Override
                                    @BeforeEach
                                    public void setUp() {
                                        super.setUp();
                                    }

                                    @Test
                                    void works() {
                                    }
                                }
                                """,
                        spec -> spec.beforeRecipe(cu -> {
                            assertThat(cu.getClasses().getFirst().getType().getSupertype().getFullyQualifiedName())
                                    .isEqualTo("middle.MiddleTest");
                            assertThat(cu.getClasses().getFirst().getType().getSupertype().getSupertype().getFullyQualifiedName())
                                    .isEqualTo("base.BaseTest");
                        })
                )
        );
    }

    @Test
    void removeVisibilityWhenOnlyInstantiated() {
        rewriteRun(
                java(
                        """
                                import org.junit.jupiter.api.BeforeEach;
                                import org.junit.jupiter.api.Test;

                                public class ATest {
                                    @BeforeEach
                                    public void setUp() {
                                    }

                                    @Test
                                    public void works() {
                                        new ATest();
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.BeforeEach;
                                import org.junit.jupiter.api.Test;

                                class ATest {
                                    @BeforeEach
                                    void setUp() {
                                    }

                                    @Test
                                    void works() {
                                        new ATest();
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/458")
    @Test
    void preserveClassReferencedFromAnotherPackage() {
        rewriteRun(
                java(
                        """
                                package fixture;

                                import org.junit.jupiter.api.Test;

                                public class FixtureTest {
                                    @Test
                                    public void works() {
                                    }
                                }
                                """,
                        """
                                package fixture;

                                import org.junit.jupiter.api.Test;

                                public class FixtureTest {
                                    @Test
                                    void works() {
                                    }
                                }
                                """
                ),
                java(
                        """
                                package consumer;

                                import fixture.FixtureTest;

                                class Reference {
                                    Class<?> fixtureType = FixtureTest.class;
                                }
                                """
                )
        );
    }

    @Test
    void removePublicClassWhenOnlyReferencedInSamePackage() {
        rewriteRun(
                java(
                        """
                                package fixture;

                                import org.junit.jupiter.api.Test;

                                public class FixtureTest {
                                    @Test
                                    void works() {
                                    }
                                }
                                """,
                        """
                                package fixture;

                                import org.junit.jupiter.api.Test;

                                class FixtureTest {
                                    @Test
                                    void works() {
                                    }
                                }
                                """
                ),
                java(
                        """
                                package fixture;

                                class Reference {
                                    Class<?> fixtureType = FixtureTest.class;
                                }
                                """
                )
        );
    }

    @Test
    void ignoreDifferentTypeWithSameSimpleName() {
        rewriteRun(
                java(
                        """
                                package fixture;

                                import org.junit.jupiter.api.Test;

                                public class FixtureTest {
                                    @Test
                                    void works() {
                                    }
                                }
                                """,
                        """
                                package fixture;

                                import org.junit.jupiter.api.Test;

                                class FixtureTest {
                                    @Test
                                    void works() {
                                    }
                                }
                                """
                ),
                java(
                        """
                                package consumer;

                                class FixtureTest {
                                }

                                class Reference {
                                    Class<?> fixtureType = FixtureTest.class;
                                }
                                """
                )
        );
    }

    @Test
    void preserveClassImportedWithoutTypeMetadata() {
        rewriteRun(
                java(
                        """
                                package fixture;

                                import org.junit.jupiter.api.Test;

                                public class FixtureTest {
                                    @Test
                                    void works() {
                                    }
                                }
                                """
                ),
                java(
                        """
                                package consumer;

                                import fixture.FixtureTest;

                                class Reference {
                                }
                                """,
                        spec -> spec.mapBeforeRecipe(cu -> cu.withImports(cu.getImports().stream()
                                .map(i -> (J.Import) new JavaIsoVisitor<Integer>() {
                                    @Override
                                    public J.Identifier visitIdentifier(J.Identifier identifier, Integer p) {
                                        return super.visitIdentifier(identifier, p).withType(null);
                                    }

                                    @Override
                                    public J.FieldAccess visitFieldAccess(J.FieldAccess fieldAccess, Integer p) {
                                        return super.visitFieldAccess(fieldAccess, p).withType(null);
                                    }
                                }.visit(i, 0))
                                .toList()))
                )
        );
    }

    @Test
    void preserveNestedClassUsedByStaticJavadocImport() {
        preserveNestedClassUsedByStaticImport(false, true);
    }

    @Test
    void preserveNestedClassUsedByStaticJavadocImportWithoutTypeMetadata() {
        preserveNestedClassUsedByStaticImport(true, true);
    }

    @Test
    void preserveNestedClassUsedByStaticImport() {
        preserveNestedClassUsedByStaticImport(false, false);
    }

    @Test
    void preserveNestedClassUsedByStaticImportWithoutTypeMetadata() {
        preserveNestedClassUsedByStaticImport(true, false);
    }

    @Test
    void preserveNestedClassImportedWithCommentWithoutTypeMetadata() {
        preserveNestedClassUsedByStaticImport(true, false,
                "fixture.OuterTest./* imported type */NestedTest");
    }

    @Test
    void preserveNestedClassImportedWithWhitespaceWithoutTypeMetadata() {
        preserveNestedClassUsedByStaticImport(true, false, "fixture . OuterTest . NestedTest");
    }

    @Nested
    class NoChange {

        @Test
        void ignorePublicAbstractClass() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.jupiter.api.AfterEach;
                                    import org.junit.jupiter.api.BeforeEach;
                                    import org.junit.jupiter.api.Test;

                                    public abstract class ATest {

                                        @BeforeEach
                                        public void beforeEach_public() {
                                        }

                                        @BeforeEach
                                        protected void beforeEach_protected() {
                                        }

                                        @BeforeEach
                                        void beforeEach_packagePrivate() {
                                        }

                                        @AfterEach
                                        public void afterEach_public() {
                                        }

                                        @AfterEach
                                        protected void afterEach_protected() {
                                        }

                                        @AfterEach
                                        void afterEach_packagePrivate() {
                                        }

                                        @Test
                                        void testMethod_packagePrivate() {
                                        }

                                        @Test
                                        public void testMethod_public() {
                                        }

                                        @Test
                                        protected void testMethod_protected() {
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void ignoreInterface() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.jupiter.api.BeforeEach;
                                    import org.junit.jupiter.api.Test;

                                    public interface ATest {

                                        @BeforeEach
                                        default void beforeEach_public() {
                                        }

                                        @Test
                                        default void testMethod_packagePrivate() {
                                        }

                                    }
                                    """
                    )
            );
        }

        @Test
        void ignoreOverriddenMethod() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    abstract class AbstractTest {
                                        public abstract void testMethod();
                                    }

                                    class BTest extends AbstractTest {

                                        @Test
                                        @Override
                                        public void testMethod() {
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void keepPublicClassModifierWhenSuperclassHasNoTestMethods() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    public abstract class AbstractHelper {
                                        void help() {
                                        }
                                    }
                                    """
                    ),
                    java(
                            """
                                    public class Helper extends AbstractHelper {
                                    }
                                    """
                    )
            );
        }

        @Test
        void ignorePublicClassWithPublicVariables() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    public class ATest {

                                        public int foo;

                                        @Test
                                        void testMethod() {
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void ignorePublicClassWithPublicMethodsThatAreNotRelatedToTests() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import org.junit.jupiter.api.Test;

                                    public class ATest {

                                        public int foo() {
                                            return 0;
                                        }

                                        @Test
                                        void testMethod() {
                                        }
                                    }
                                    """
                    )
            );
        }

        @SuppressWarnings("JUnitMalformedDeclaration")
        @Test
        void ignorePrivateMethodModifiers() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import java.util.Collection;
                                    import java.util.Collections;
                                    import org.junit.jupiter.api.*;
                                    import org.junit.jupiter.params.ParameterizedTest;
                                    import org.junit.jupiter.params.provider.ValueSource;

                                    class ATest {

                                        @BeforeEach
                                        private void beforeEachMethod() {
                                        }
                                        @AfterEach
                                        private void afterEachMethod() {
                                        }
                                        @Test
                                        private void testMethod() {
                                        }
                                        @RepeatedTest(2)
                                        private void repeatedTestMethod() {
                                        }
                                        @ValueSource(strings = {"a", "b"})
                                        @ParameterizedTest
                                        private void parameterizedTestMethod(String input) {
                                        }
                                        @TestFactory
                                        private Collection<DynamicTest> testFactoryMethod() {
                                            return Collections.emptyList();
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void ignoreProtectedMethodModifiers() {
            //language=java
            rewriteRun(
                    java(
                            """
                                    import java.util.Collection;
                                    import java.util.Collections;
                                    import org.junit.jupiter.api.*;
                                    import org.junit.jupiter.params.ParameterizedTest;
                                    import org.junit.jupiter.params.provider.ValueSource;

                                    class ATest {

                                        @BeforeEach
                                        protected void beforeEachMethod() {
                                        }
                                        @AfterEach
                                        protected void afterEachMethod() {
                                        }
                                        @Test
                                        protected void testMethod() {
                                        }
                                        @RepeatedTest(2)
                                        protected void repeatedTestMethod() {
                                        }
                                        @ValueSource(strings = {"a", "b"})
                                        @ParameterizedTest
                                        protected void parameterizedTestMethod(String input) {
                                        }
                                        @TestFactory
                                        protected Collection<DynamicTest> testFactoryMethod() {
                                            return Collections.emptyList();
                                        }
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/309")
        @Test
        void baseclassForTestsNeedsToStayPublic() {
            //language=java
            rewriteRun(
                    spec -> spec.recipe(new TestsShouldNotBePublic(true)),
                    java(
                            // base class for tests should stay public
                            """
                                    package com.hello;

                                    import org.junit.jupiter.api.BeforeEach;

                                    public class MyTestBase {
                                      @BeforeEach
                                      void setUp() {
                                      }
                                    }
                                    """
                    ),
                    java(
                            // test class extends base class from another package
                            """
                                    package com.world;

                                    import com.hello.MyTestBase;
                                    import org.junit.jupiter.api.Test;

                                    class MyTest extends MyTestBase {
                                      @Test
                                      void isWorking() {
                                      }
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/1211")
        @Test
        void preserveLifecycleMethodForCrossPackageSubclass() {
            rewriteRun(
                    java(
                            """
                                    package base;

                                    import org.junit.jupiter.api.BeforeEach;

                                    public class BaseTest {
                                        @BeforeEach
                                        public void setUp() {
                                        }
                                    }
                                    """
                    ),
                    java(
                            """
                                    package child;

                                    import base.BaseTest;
                                    import org.junit.jupiter.api.BeforeEach;
                                    import org.junit.jupiter.api.Test;

                                    class ChildTest extends BaseTest {
                                        @Override
                                        @BeforeEach
                                        public void setUp() {
                                            super.setUp();
                                        }

                                        @Test
                                        void works() {
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void preserveLifecycleMethodThroughGenericIntermediateClass() {
            rewriteRun(
                    java(
                            """
                                    package base;

                                    import org.junit.jupiter.api.BeforeEach;

                                    public class GenericBase<T> {
                                        @BeforeEach
                                        public void setUp() {
                                        }
                                    }
                                    """
                    ),
                    java(
                            """
                                    package middle;

                                    import base.GenericBase;

                                    public class MiddleTest extends GenericBase<String> {
                                    }
                                    """
                    ),
                    java(
                            """
                                    package child;

                                    import middle.MiddleTest;
                                    import org.junit.jupiter.api.BeforeEach;
                                    import org.junit.jupiter.api.Test;

                                    class ChildTest extends MiddleTest {
                                        @Override
                                        @BeforeEach
                                        public void setUp() {
                                            super.setUp();
                                        }

                                        @Test
                                        void works() {
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void preserveProtectedLifecycleMethodForCrossPackageSubclass() {
            rewriteRun(
                    spec -> spec.recipe(new TestsShouldNotBePublic(true)),
                    java(
                            """
                                    package base;

                                    import org.junit.jupiter.api.BeforeEach;

                                    public class BaseTest {
                                        @BeforeEach
                                        protected void setUp() {
                                        }
                                    }
                                    """
                    ),
                    java(
                            """
                                    package child;

                                    import base.BaseTest;
                                    import org.junit.jupiter.api.BeforeEach;
                                    import org.junit.jupiter.api.Test;

                                    class ChildTest extends BaseTest {
                                        @Override
                                        @BeforeEach
                                        protected void setUp() {
                                            super.setUp();
                                        }

                                        @Test
                                        void works() {
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void preserveLifecycleMethodForAnonymousSubclass() {
            rewriteRun(
                    java(
                            """
                                    package base;

                                    import org.junit.jupiter.api.BeforeEach;

                                    public class BaseTest {
                                        @BeforeEach
                                        public void setUp() {
                                        }

                                        public void helper() {
                                        }
                                    }
                                    """
                    ),
                    java(
                            """
                                    package child;

                                    import base.BaseTest;
                                    import org.junit.jupiter.api.BeforeEach;
                                    import org.junit.jupiter.api.Test;

                                    class ChildTest {
                                        @Test
                                        void works() {
                                            new BaseTest() {
                                                @Override
                                                @BeforeEach
                                                public void setUp() {
                                                    super.setUp();
                                                }
                                            }.setUp();
                                        }
                                    }
                                    """
                    )
            );
        }

        @Test
        void preservePublicClassForAnonymousSubclass() {
            rewriteRun(
                    java(
                            """
                                    package base;

                                    import org.junit.jupiter.api.BeforeEach;

                                    public class BaseTest {
                                        @BeforeEach
                                        public void setUp() {
                                        }
                                    }
                                    """
                    ),
                    java(
                            """
                                    package child;

                                    import base.BaseTest;
                                    import org.junit.jupiter.api.Test;

                                    class ChildTest {
                                        @Test
                                        void works() {
                                            new BaseTest() {}.setUp();
                                        }
                                    }
                                    """
                    )
            );
        }

        @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/458")
        @Test
        void preserveClassImportedForJavadocInAnotherPackage() {
            rewriteRun(
                    java(
                            """
                                    package fixture;

                                    import org.junit.jupiter.api.Test;

                                    public class FixtureTest {
                                        @Test
                                        void works() {
                                        }
                                    }
                                    """
                    ),
                    java(
                            """
                                    package consumer;

                                    import fixture.FixtureTest;

                                    /**
                                     * See {@link FixtureTest}.
                                     */
                                    class Reference {
                                    }
                                    """
                    )
            );
        }

        @Test
        void preserveClassReferencedByFullyQualifiedName() {
            rewriteRun(
                    java(
                            """
                                    package fixture;

                                    import org.junit.jupiter.api.Test;

                                    public class FixtureTest {
                                        @Test
                                        void works() {
                                        }
                                    }
                                    """
                    ),
                    java(
                            """
                                    package consumer;

                                    class Reference {
                                        Class<?> fixtureType = fixture.FixtureTest.class;
                                    }
                                    """
                    )
            );
        }

        @Test
        void preserveClassReferencedThroughWildcardImport() {
            rewriteRun(
                    java(
                            """
                                    package fixture;

                                    import org.junit.jupiter.api.Test;

                                    public class FixtureTest {
                                        @Test
                                        void works() {
                                        }
                                    }
                                    """
                    ),
                    java(
                            """
                                    package consumer;

                                    import fixture.*;

                                    class Reference {
                                        Class<?> fixtureType = FixtureTest.class;
                                    }
                                    """
                    )
            );
        }

        @Test
        void preserveEnclosingClassOfReferencedNestedTest() {
            rewriteRun(
                    java(
                            """
                                    package fixture;

                                    import org.junit.jupiter.api.Nested;
                                    import org.junit.jupiter.api.Test;

                                    public class OuterTest {
                                        @Test
                                        void outer() {
                                        }

                                        @Nested
                                        public class NestedTest {
                                            @Test
                                            void inner() {
                                            }
                                        }
                                    }
                                    """
                    ),
                    java(
                            """
                                    package consumer;

                                    import fixture.OuterTest.NestedTest;

                                    class Reference {
                                        Class<?> fixtureType = NestedTest.class;
                                    }
                                    """
                    )
            );
        }

        @Test
        void preserveClassUsedByStaticImport() {
            rewriteRun(
                    java(
                            """
                                    package fixture;

                                    import org.junit.jupiter.api.Test;

                                    public class FixtureTest {
                                        public static final int VALUE = 1;

                                        @Test
                                        void works() {
                                        }
                                    }
                                    """
                    ),
                    java(
                            """
                                    package consumer;

                                    import static fixture.FixtureTest.VALUE;

                                    class Reference {
                                        int value = VALUE;
                                    }
                                    """
                    )
            );
        }
    }

    private void preserveNestedClassUsedByStaticImport(boolean clearImportTypes, boolean includeJavadoc) {
        preserveNestedClassUsedByStaticImport(clearImportTypes, includeJavadoc, "fixture.OuterTest.NestedTest");
    }

    private void preserveNestedClassUsedByStaticImport(boolean clearImportTypes, boolean includeJavadoc,
            String importedType) {
        rewriteRun(
                java(
                        """
                                package fixture;

                                import org.junit.jupiter.api.Test;

                                public class OuterTest {
                                    @Test
                                    void outer() {
                                    }

                                    public static class NestedTest {
                                        @Test
                                        void inner() {
                                        }
                                    }
                                }
                                """
                ),
                java(
                        """
                                package consumer;

                                import static %s;

                                %s
                                class Reference {
                                }
                                """.formatted(importedType, includeJavadoc ? "/** See {@link NestedTest}. */" : ""),
                        spec -> {
                            if (clearImportTypes) {
                                spec.mapBeforeRecipe(cu -> cu.withImports(cu.getImports().stream()
                                        .map(i -> (J.Import) new JavaIsoVisitor<Integer>() {
                                            @Override
                                            public J.Identifier visitIdentifier(J.Identifier identifier, Integer p) {
                                                return super.visitIdentifier(identifier, p).withType(null);
                                            }

                                            @Override
                                            public J.FieldAccess visitFieldAccess(J.FieldAccess fieldAccess, Integer p) {
                                                return super.visitFieldAccess(fieldAccess, p).withType(null);
                                            }
                                        }.visit(i, 0))
                                        .toList()));
                            }
                        }
                )
        );
    }

}
