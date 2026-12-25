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

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.Issue;
import org.openrewrite.groovy.GroovyParser;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.groovy.Assertions.groovy;
import static org.openrewrite.java.Assertions.java;

@SuppressWarnings({"ResultOfMethodCallIgnored", "RedundantThrows"})
class TemporaryFolderToTempDirTest implements RewriteTest {

    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion()
                        .classpathFromResources(new InMemoryExecutionContext(), "junit-4"))
                .parser(GroovyParser.builder()
                        .classpathFromResource(new InMemoryExecutionContext(), "junit-4"))
                .recipe(new TemporaryFolderToTempDir());
    }

    @DocumentExample
    @Test
    void spockTest() {
        rewriteRun(
                //language=groovy
                groovy(
                        """
                                import org.junit.Rule
                                import org.junit.rules.TemporaryFolder

                                class AbstractIntegrationTest {
                                    @Rule
                                    TemporaryFolder temporaryFolder = new TemporaryFolder()

                                    def setup() {
                                        projectDir = temporaryFolder.root
                                        buildFile = temporaryFolder.newFile('build.gradle')
                                        settingsFile = temporaryFolder.newFile('settings.gradle')
                                    }
                                }
                                """,
                        """
                                import org.junit.Rule
                                import org.junit.rules.TemporaryFolder

                                import java.io.File
                                import java.io.IOException

                                class AbstractIntegrationTest {
                                    @TempDir
                                    File temporaryFolder

                                    def setup() {
                                        projectDir = temporaryFolder
                                        buildFile = newFile(temporaryFolder, 'build.gradle')
                                        settingsFile = newFile(temporaryFolder, 'settings.gradle')
                                    }

                                    private static File newFile(File parent, String child) throws IOException {
                                        File result = new File(parent, child)
                                        result.createNewFile()
                                        return result
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/159")
    @Test
    void changesReferencesToFolder() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.After;
                                import org.junit.Rule;
                                import org.junit.rules.TemporaryFolder;

                                public class MyTest {
                                    @Rule
                                    public TemporaryFolder tmpFolder = new TemporaryFolder();

                                    @After
                                    public void tearDown() {
                                        tmpFolder.delete();
                                    }
                                }
                                """,
                        """
                                import org.junit.After;
                                import org.junit.jupiter.api.io.TempDir;

                                import java.io.File;

                                public class MyTest {
                                    @TempDir
                                    public File tmpFolder;

                                    @After
                                    public void tearDown() {
                                        tmpFolder.delete();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void temporaryFolderInstantiatedWithParentFolder() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Rule;
                                import org.junit.rules.TemporaryFolder;

                                import java.io.File;

                                class MyTest {
                                    File parentDir = new File("foo");
                                    @Rule
                                    TemporaryFolder tempDir = new TemporaryFolder(parentDir);
                                }
                                """,
                        """
                                import org.junit.jupiter.api.io.TempDir;

                                import java.io.File;

                                class MyTest {
                                    File parentDir = new File("foo");
                                    @TempDir
                                    File tempDir;
                                }
                                """
                )
        );
    }

    @Test
    void basicReplace() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.ClassRule;
                                import org.junit.rules.TemporaryFolder;

                                class MyTest {

                                    @ClassRule
                                    public static TemporaryFolder tempDir = new TemporaryFolder();
                                }
                                """,
                        """
                                import org.junit.jupiter.api.io.TempDir;

                                import java.io.File;

                                class MyTest {

                                    @TempDir
                                    public static File tempDir;
                                }
                                """
                )
        );
    }

    @Test
    void multiVarReplace() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.ClassRule;
                                import org.junit.rules.TemporaryFolder;

                                class MyTest {

                                    @ClassRule
                                    static TemporaryFolder tempDir1 = new TemporaryFolder(), tempDir2 = new TemporaryFolder();
                                }
                                """,
                        """
                                import org.junit.jupiter.api.io.TempDir;

                                import java.io.File;

                                class MyTest {

                                    @TempDir
                                    static File tempDir1, tempDir2;
                                }
                                """
                )
        );
    }

    @Test
    void getRoot() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Rule;
                                import org.junit.rules.TemporaryFolder;

                                import java.io.File;

                                class MyTest {

                                    @Rule
                                    TemporaryFolder tempDir = new TemporaryFolder();

                                    void foo() {
                                        File root = tempDir.getRoot();
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.io.TempDir;

                                import java.io.File;

                                class MyTest {

                                    @TempDir
                                    File tempDir;

                                    void foo() {
                                        File root = tempDir;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void newFolder() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Rule;
                                import org.junit.rules.TemporaryFolder;

                                import java.io.File;
                                import java.io.IOException;

                                class MyTest {

                                    @Rule
                                    TemporaryFolder tempDir1 = new TemporaryFolder();

                                    void foo() throws IOException {
                                        File file1 = tempDir1.newFolder();
                                        File file2 = tempDir1.newFolder();
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.io.TempDir;

                                import java.io.File;
                                import java.io.IOException;
                                import java.nio.file.Files;

                                class MyTest {

                                    @TempDir
                                    File tempDir1;

                                    void foo() throws IOException {
                                        File file1 = Files.createTempDirectory(tempDir1.toPath(), "junit").toFile();
                                        File file2 = Files.createTempDirectory(tempDir1.toPath(), "junit").toFile();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void newFolderWithArgs() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Test;
                                import org.junit.rules.TemporaryFolder;
                                import org.junit.Rule;

                                import java.io.File;
                                import java.io.IOException;

                                class MyTest {

                                    @Rule
                                    TemporaryFolder tempDir1 = new TemporaryFolder();

                                    @Test
                                    public void someTest() {
                                        File subDir = tempDir1.newFolder("sub");
                                        File subDirs = tempDir1.newFolder("foo", "bar", "baz");

                                        String last = "z";
                                        File subDirs2 = tempDir1.newFolder("v", "w", getSubFolderName(), "y", last);
                                    }

                                    String getSubFolderName() {
                                        return "x";
                                    }
                                }
                                """,
                        """
                                import org.junit.Test;
                                import org.junit.jupiter.api.io.TempDir;

                                import java.io.File;
                                import java.io.IOException;

                                class MyTest {

                                    @TempDir
                                    File tempDir1;

                                    @Test
                                    public void someTest() {
                                        File subDir = newFolder(tempDir1, "sub");
                                        File subDirs = newFolder(tempDir1, "foo", "bar", "baz");

                                        String last = "z";
                                        File subDirs2 = newFolder(tempDir1, "v", "w", getSubFolderName(), "y", last);
                                    }

                                    String getSubFolderName() {
                                        return "x";
                                    }

                                    private static File newFolder(File root, String... subDirs) throws IOException {
                                        String subFolder = String.join("/", subDirs);
                                        File result = new File(root, subFolder);
                                        if (!result.mkdirs()) {
                                            throw new IOException("Couldn't create folders " + root);
                                        }
                                        return result;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void newFolderWithParams() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Rule;
                                import org.junit.Test;
                                import org.junit.rules.TemporaryFolder;

                                import java.io.File;
                                import java.io.IOException;

                                class MyTest {

                                    @Rule
                                    TemporaryFolder tempDir1 = new TemporaryFolder();
                                    String s1 = "foo";
                                    String s2 = "bar";
                                    String s3 = "baz";

                                    @Test
                                    public void someTest() {
                                        File subDir = tempDir1.newFolder("sub");
                                        File subDirs = tempDir1.newFolder(s1, s2, s3);
                                    }
                                }
                                """,
                        """
                                import org.junit.Test;
                                import org.junit.jupiter.api.io.TempDir;

                                import java.io.File;
                                import java.io.IOException;

                                class MyTest {

                                    @TempDir
                                    File tempDir1;
                                    String s1 = "foo";
                                    String s2 = "bar";
                                    String s3 = "baz";

                                    @Test
                                    public void someTest() {
                                        File subDir = newFolder(tempDir1, "sub");
                                        File subDirs = newFolder(tempDir1, s1, s2, s3);
                                    }

                                    private static File newFolder(File root, String... subDirs) throws IOException {
                                        String subFolder = String.join("/", subDirs);
                                        File result = new File(root, subFolder);
                                        if (!result.mkdirs()) {
                                            throw new IOException("Couldn't create folders " + root);
                                        }
                                        return result;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void usingMethodRule() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Rule;import org.junit.Test;
                                import org.junit.rules.TemporaryFolder;

                                import java.io.File;
                                import java.io.IOException;

                                public class MyTest {
                                    @Rule
                                    TemporaryFolder tempFolder = new TemporaryFolder();

                                    @Test
                                    public void newNamedFileIsCreatedUnderRootFolder() throws IOException {
                                        final String fileName = "SampleFile.txt";
                                        tempFolder.create();
                                        File f = tempFolder.newFile(fileName);
                                    }
                                }
                                """,
                        """
                                import org.junit.Test;
                                import org.junit.jupiter.api.io.TempDir;

                                import java.io.File;
                                import java.io.IOException;

                                public class MyTest {
                                    @TempDir
                                    File tempFolder;

                                    @Test
                                    public void newNamedFileIsCreatedUnderRootFolder() throws IOException {
                                        final String fileName = "SampleFile.txt";
                                        File f = newFile(tempFolder, fileName);
                                    }

                                    private static File newFile(File parent, String child) throws IOException {
                                        File result = new File(parent, child);
                                        result.createNewFile();
                                        return result;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void multipleTemporaryFoldersInMethodBody() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.ClassRule;
                                import org.junit.Rule;
                                import org.junit.Test;
                                import org.junit.rules.TemporaryFolder;

                                import java.io.File;
                                import java.io.IOException;
                                public class MyTest {
                                    @ClassRule
                                    static TemporaryFolder tempFolder = new TemporaryFolder();
                                    @Rule
                                    TemporaryFolder tempFolder2 = new TemporaryFolder();

                                    @Test
                                    public void newNamedFileIsCreatedUnderRootFolder() throws IOException {
                                        final String fileName = "SampleFile.txt";
                                        final String otherFileName = "otherText.txt";
                                        tempFolder.create();
                                        tempFolder2.create();
                                        File f = tempFolder.newFile(fileName);
                                        File f2 = tempFolder2.newFile(otherFileName);
                                    }
                                }
                                """,
                        """
                                import org.junit.Test;
                                import org.junit.jupiter.api.io.TempDir;

                                import java.io.File;
                                import java.io.IOException;

                                public class MyTest {
                                    @TempDir
                                    static File tempFolder;
                                    @TempDir
                                    File tempFolder2;

                                    @Test
                                    public void newNamedFileIsCreatedUnderRootFolder() throws IOException {
                                        final String fileName = "SampleFile.txt";
                                        final String otherFileName = "otherText.txt";
                                        File f = newFile(tempFolder, fileName);
                                        File f2 = newFile(tempFolder2, otherFileName);
                                    }

                                    private static File newFile(File parent, String child) throws IOException {
                                        File result = new File(parent, child);
                                        result.createNewFile();
                                        return result;
                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/143")
    @Test
    void fieldRetainsModifiers() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.ClassRule;
                                import org.junit.rules.TemporaryFolder;

                                import java.io.File;

                                public class MyTest {
                                    @ClassRule
                                    public static final TemporaryFolder temp = new TemporaryFolder();

                                    public static void init() {
                                        File aDir = temp.getRoot();
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.io.TempDir;

                                import java.io.File;

                                public class MyTest {
                                    @TempDir
                                    public static final File temp;

                                    public static void init() {
                                        File aDir = temp;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void ruleBuiltWithBuilder() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Rule;
                                import org.junit.rules.TemporaryFolder;

                                class MyTest {
                                    @Rule
                                    TemporaryFolder folder = TemporaryFolder.builder().assureDeletion().build();
                                }
                                """,
                        """
                                import org.junit.jupiter.api.io.TempDir;

                                import java.io.File;

                                class MyTest {
                                    @TempDir
                                    File folder;
                                }
                                """
                )
        );
    }

    @Test
    void groovyNewFolderWithoutArguments() {
        rewriteRun(
                //language=groovy
                groovy(
                        """
                                import org.junit.Rule
                                import org.junit.rules.TemporaryFolder

                                class AbstractIntegrationTest {
                                    @Rule
                                    TemporaryFolder temporaryFolder = new TemporaryFolder()

                                    def setup() {
                                        def first = temporaryFolder.newFolder()
                                        def second = temporaryFolder.newFolder()
                                    }
                                }
                                """,
                        """
                                import org.junit.Rule
                                import org.junit.rules.TemporaryFolder

                                import java.nio.file.Files

                                class AbstractIntegrationTest {
                                    @TempDir
                                    File temporaryFolder

                                    def setup() {
                                        def first = Files.createTempDirectory(temporaryFolder.toPath(), "junit").toFile()
                                        def second = Files.createTempDirectory(temporaryFolder.toPath(), "junit").toFile()
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void newTemporaryFolderInstanceAsArgument() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.rules.TemporaryFolder;
                                public class Z {
                                    void why() {
                                        doSomething(new TemporaryFolder());
                                    }
                                    void doSomething(TemporaryFolder tempFolder) {
                                        tempFolder.create();
                                    }
                                }
                                """,
                        """
                                import java.io.File;
                                import java.nio.file.Files;

                                public class Z {
                                    void why() {
                                        doSomething(Files.createTempDirectory("junit").toFile());
                                    }
                                    void doSomething(File tempFolder) {
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void temporaryFolderInstanceAsParameter() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.rules.TemporaryFolder;
                                public class Z {
                                    void why() {
                                        TemporaryFolder t = new TemporaryFolder();
                                        t.create();
                                        doSomething(t);
                                    }
                                    void doSomething(TemporaryFolder tempFolder) {

                                    }
                                }
                                """,
                        """
                                import java.io.File;
                                import java.nio.file.Files;

                                public class Z {
                                    void why() {
                                        File t = Files.createTempDirectory("junit").toFile();
                                        doSomething(t);
                                    }
                                    void doSomething(File tempFolder) {

                                    }
                                }
                                """
                )
        );
    }

    @Issue("https://github.com/openrewrite/rewrite-testing-frameworks/issues/311")
    @Test
    void newFolderChainedCall() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.io.File;
                                import java.io.IOException;
                                import java.nio.file.Path;
                                import org.junit.Rule;
                                import org.junit.Test;
                                import org.junit.rules.TemporaryFolder;

                                public class TempDirTest
                                {
                                    @Rule
                                    public TemporaryFolder folder = new TemporaryFolder();

                                    @Test
                                    public void testPath() throws IOException {
                                        Path newFolder = folder.newFolder().toPath();
                                    }
                                }
                                """,
                        """
                                import java.io.File;
                                import java.io.IOException;
                                import java.nio.file.Files;
                                import java.nio.file.Path;
                                import org.junit.Test;
                                import org.junit.jupiter.api.io.TempDir;

                                public class TempDirTest
                                {
                                    @TempDir
                                    public File folder;

                                    @Test
                                    public void testPath() throws IOException {
                                        Path newFolder = Files.createTempDirectory(folder.toPath(), "junit").toFile().toPath();
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void notAsRule() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.io.File;
                                import java.io.IOException;
                                import org.junit.rules.TemporaryFolder;
                                import org.junit.Test;

                                public class TempDirTest {
                                    @Test
                                    void testPath() throws IOException {
                                        TemporaryFolder t = new TemporaryFolder();
                                        File f = t.newFile("foo.txt");
                                    }
                                }
                                """,
                        """
                                import java.io.File;
                                import java.io.IOException;
                                import java.nio.file.Files;

                                import org.junit.Test;

                                public class TempDirTest {
                                    @Test
                                    void testPath() throws IOException {
                                        File t = Files.createTempDirectory("junit").toFile();
                                        File f = newFile(t, "foo.txt");
                                    }

                                    private static File newFile(File parent, String child) throws IOException {
                                        File result = new File(parent, child);
                                        result.createNewFile();
                                        return result;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void temporaryFolderWithParenDir() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.io.File;
                                import java.io.IOException;
                                import org.junit.rules.TemporaryFolder;
                                import org.junit.Test;

                                public class TempDirTest {
                                    @Test
                                    void testPath() throws IOException {
                                        TemporaryFolder t = new TemporaryFolder(new File("parent"));
                                        t.create();
                                        File f = t.newFile("foo.txt");
                                    }
                                }
                                """,
                        """
                                import java.io.File;
                                import java.io.IOException;
                                import java.nio.file.Files;

                                import org.junit.Test;

                                public class TempDirTest {
                                    @Test
                                    void testPath() throws IOException {
                                        File t = Files.createTempDirectory(new File("parent").toPath(), "junit").toFile();
                                        File f = newFile(t, "foo.txt");
                                    }

                                    private static File newFile(File parent, String child) throws IOException {
                                        File result = new File(parent, child);
                                        result.createNewFile();
                                        return result;
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void withInnerClass() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Rule;
                                import org.junit.rules.TemporaryFolder;

                                import java.io.File;
                                import java.io.IOException;

                                class MyTest {

                                    @Rule
                                    TemporaryFolder tempDir1 = new TemporaryFolder();

                                    void foo() throws IOException {
                                        File file1 = tempDir1.newFolder();
                                    }
                                    class InnerClass { }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.io.TempDir;

                                import java.io.File;
                                import java.io.IOException;
                                import java.nio.file.Files;

                                class MyTest {

                                    @TempDir
                                    File tempDir1;

                                    void foo() throws IOException {
                                        File file1 = Files.createTempDirectory(tempDir1.toPath(), "junit").toFile();
                                    }
                                    class InnerClass { }
                                }
                                """
                )
        );
    }

    @Test
    void fieldNotAsRule() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.rules.TemporaryFolder;

                                import java.io.File;

                                class GitConfiguration {
                                    TemporaryFolder serverGitFolder = new TemporaryFolder();
                                    static TemporaryFolder configGitFolder = new TemporaryFolder();

                                    File workDirectory() throws Exception {
                                        configGitFolder.create();
                                        return configGitFolder.getRoot();
                                    }

                                    static void init(TemporaryFolder folder) throws Exception {
                                        folder.create();
                                        System.out.println(folder.getRoot().getAbsolutePath());
                                    }
                                }
                                """,
                        """
                                import java.io.File;
                                import java.io.IOException;
                                import java.io.UncheckedIOException;
                                import java.nio.file.Files;

                                class GitConfiguration {
                                    File serverGitFolder = createTempDirectory();
                                    static File configGitFolder = createTempDirectory();

                                    File workDirectory() throws Exception {
                                        return configGitFolder;
                                    }

                                    static void init(File folder) throws Exception {
                                        System.out.println(folder.getAbsolutePath());
                                    }

                                    private static File createTempDirectory() {
                                        try {
                                            return Files.createTempDirectory("junit").toFile();
                                        } catch (IOException e) {
                                            throw new UncheckedIOException(e);
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void ruleFieldNextToPlainFieldAndExistingHelperName() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Rule;
                                import org.junit.rules.TemporaryFolder;

                                import java.io.File;

                                class MyTest {
                                    @Rule
                                    public TemporaryFolder ruleFolder = new TemporaryFolder();
                                    TemporaryFolder plainFolder = new TemporaryFolder();

                                    private static File createTempDirectory() {
                                        return new File("existing");
                                    }
                                }
                                """,
                        """
                                import org.junit.jupiter.api.io.TempDir;

                                import java.io.File;
                                import java.io.IOException;
                                import java.io.UncheckedIOException;
                                import java.nio.file.Files;

                                class MyTest {
                                    @TempDir
                                    public File ruleFolder;
                                    File plainFolder = createTempDirectory2();

                                    private static File createTempDirectory() {
                                        return new File("existing");
                                    }

                                    private static File createTempDirectory2() {
                                        try {
                                            return Files.createTempDirectory("junit").toFile();
                                        } catch (IOException e) {
                                            throw new UncheckedIOException(e);
                                        }
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void temporaryFolderInRuleChainShouldNotBeConverted() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Rule;
                                import org.junit.rules.RuleChain;
                                import org.junit.rules.TemporaryFolder;
                                import org.junit.rules.TestRule;

                                public class MyTest {
                                    private TemporaryFolder tempFolder = new TemporaryFolder();

                                    @Rule
                                    public RuleChain chain = RuleChain.outerRule(tempFolder);
                                }
                                """
                )
        );
    }

    @Test
    void temporaryFolderInRuleChainAroundShouldNotBeConverted() {
        //language=java
        rewriteRun(
                java(
                        """
                                import org.junit.Rule;
                                import org.junit.rules.RuleChain;
                                import org.junit.rules.TemporaryFolder;
                                import org.junit.rules.TestRule;
                                import org.junit.rules.ExternalResource;

                                public class MyTest {
                                    private TemporaryFolder tempFolder = new TemporaryFolder();
                                    private ExternalResource otherRule = new ExternalResource() {
                                        @Override
                                        protected void before() {}
                                    };

                                    @Rule
                                    public RuleChain chain = RuleChain.outerRule(otherRule).around(tempFolder);
                                }
                                """
                )
        );
    }
}
