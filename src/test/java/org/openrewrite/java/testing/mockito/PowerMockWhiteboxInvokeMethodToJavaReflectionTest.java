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
package org.openrewrite.java.testing.mockito;

import org.junit.jupiter.api.Test;
import org.openrewrite.DocumentExample;
import org.openrewrite.InMemoryExecutionContext;
import org.openrewrite.java.JavaParser;
import org.openrewrite.test.RecipeSpec;
import org.openrewrite.test.RewriteTest;

import static org.openrewrite.java.Assertions.java;

class PowerMockWhiteboxInvokeMethodToJavaReflectionTest implements RewriteTest {
    @Override
    public void defaults(RecipeSpec spec) {
        spec
                .parser(JavaParser.fromJavaVersion()
                        .logCompilationWarningsAndErrors(true)
                        .classpathFromResources(new InMemoryExecutionContext(),
                                "powermock-core-1",
                                "powermock-reflect-1"
                        ))
                .recipe(new PowerMockWhiteboxInvokeMethodToJavaReflection());
    }

    @DocumentExample
    @Test
    void invokeMethodNoArgs() {
        //language=java
        rewriteRun(
                java(
                        """
                                class MyService {
                                    private String compute() { return "result"; }
                                }
                                """
                ),
                java(
                        """
                                import org.powermock.reflect.Whitebox;

                                class MyServiceTest {
                                    void testInvoke() {
                                        MyService service = new MyService();
                                        String result = Whitebox.invokeMethod(service, "compute");
                                    }
                                }
                                """,
                        """
                                import java.lang.reflect.Method;

                                class MyServiceTest {
                                    void testInvoke() throws Exception {
                                        MyService service = new MyService();
                                        Method computeMethod = MyService.class.getDeclaredMethod("compute");
                                        computeMethod.setAccessible(true);
                                        String result = (String) computeMethod.invoke(service);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void invokeMethodWithArgs() {
        //language=java
        rewriteRun(
                java(
                        """
                                class MyService {
                                    private String greet(String name) { return "Hello " + name; }
                                }
                                """
                ),
                java(
                        """
                                import org.powermock.reflect.Whitebox;

                                class MyServiceTest {
                                    void testInvokeWithArgs() {
                                        MyService service = new MyService();
                                        String result = Whitebox.invokeMethod(service, "greet", "World");
                                    }
                                }
                                """,
                        """
                                import java.lang.reflect.Method;

                                class MyServiceTest {
                                    void testInvokeWithArgs() throws Exception {
                                        MyService service = new MyService();
                                        Method greetMethod = MyService.class.getDeclaredMethod("greet", String.class);
                                        greetMethod.setAccessible(true);
                                        String result = (String) greetMethod.invoke(service, "World");
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void invokeMethodWithMultipleArgs() {
        //language=java
        rewriteRun(
                java(
                        """
                                class MyService {
                                    private String combine(String a, String b) { return a + b; }
                                }
                                """
                ),
                java(
                        """
                                import org.powermock.reflect.Whitebox;

                                class MyServiceTest {
                                    void testInvokeWithMultipleArgs() {
                                        MyService service = new MyService();
                                        String result = Whitebox.invokeMethod(service, "combine", "Hello", "World");
                                    }
                                }
                                """,
                        """
                                import java.lang.reflect.Method;

                                class MyServiceTest {
                                    void testInvokeWithMultipleArgs() throws Exception {
                                        MyService service = new MyService();
                                        Method combineMethod = MyService.class.getDeclaredMethod("combine", String.class, String.class);
                                        combineMethod.setAccessible(true);
                                        String result = (String) combineMethod.invoke(service, "Hello", "World");
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void invokeMethodWithPrimitiveArg() {
        //language=java
        rewriteRun(
                java(
                        """
                                class MyService {
                                    private int doubleIt(int value) { return value * 2; }
                                }
                                """
                ),
                java(
                        """
                                import org.powermock.reflect.Whitebox;

                                class MyServiceTest {
                                    void testInvokeWithPrimitive() {
                                        MyService service = new MyService();
                                        Whitebox.invokeMethod(service, "doubleIt", 5);
                                    }
                                }
                                """,
                        """
                                import java.lang.reflect.Method;

                                class MyServiceTest {
                                    void testInvokeWithPrimitive() throws Exception {
                                        MyService service = new MyService();
                                        Method doubleItMethod = MyService.class.getDeclaredMethod("doubleIt", int.class);
                                        doubleItMethod.setAccessible(true);
                                        doubleItMethod.invoke(service, 5);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void invokeMethodWithConcreteArgButInterfaceParam() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.List;

                                class MyService {
                                    private String process(List<String> items) { return items.toString(); }
                                }
                                """
                ),
                java(
                        """
                                import java.util.ArrayList;
                                import org.powermock.reflect.Whitebox;

                                class MyServiceTest {
                                    void testInvokeWithConcreteArg() {
                                        MyService service = new MyService();
                                        ArrayList<String> items = new ArrayList<>();
                                        String result = Whitebox.invokeMethod(service, "process", items);
                                    }
                                }
                                """,
                        """
                                import java.lang.reflect.Method;
                                import java.util.ArrayList;
                                import java.util.List;

                                class MyServiceTest {
                                    void testInvokeWithConcreteArg() throws Exception {
                                        MyService service = new MyService();
                                        ArrayList<String> items = new ArrayList<>();
                                        Method processMethod = MyService.class.getDeclaredMethod("process", List.class);
                                        processMethod.setAccessible(true);
                                        String result = (String) processMethod.invoke(service, items);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void invokeMethodWithInterfaceTypedArg() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.util.List;

                                class MyService {
                                    private String process(List<String> items) { return items.toString(); }
                                }
                                """
                ),
                java(
                        """
                                import java.util.ArrayList;
                                import java.util.List;
                                import org.powermock.reflect.Whitebox;

                                class MyServiceTest {
                                    void testInvokeWithInterfaceArg() {
                                        MyService service = new MyService();
                                        List<String> items = new ArrayList<>();
                                        String result = Whitebox.invokeMethod(service, "process", items);
                                    }
                                }
                                """,
                        """
                                import java.lang.reflect.Method;
                                import java.util.ArrayList;
                                import java.util.List;

                                class MyServiceTest {
                                    void testInvokeWithInterfaceArg() throws Exception {
                                        MyService service = new MyService();
                                        List<String> items = new ArrayList<>();
                                        Method processMethod = MyService.class.getDeclaredMethod("process", List.class);
                                        processMethod.setAccessible(true);
                                        String result = (String) processMethod.invoke(service, items);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void primitiveResultUsesBoxedCast() {
        //language=java
        rewriteRun(
                java(
                        """
                                class MyService {
                                    private int compute() {
                                        return 42;
                                    }
                                }
                                """
                ),
                java(
                        """
                                import org.powermock.reflect.Whitebox;

                                class MyServiceTest {
                                    void test() {
                                        MyService service = new MyService();
                                        int r = Whitebox.invokeMethod(service, "compute");
                                    }
                                }
                                """,
                        """
                                import java.lang.reflect.Method;

                                class MyServiceTest {
                                    void test() throws Exception {
                                        MyService service = new MyService();
                                        Method computeMethod = MyService.class.getDeclaredMethod("compute");
                                        computeMethod.setAccessible(true);
                                        int r = (Integer) computeMethod.invoke(service);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void methodDeclaredInSuperclassIsLookedUpOnDeclaringClass() {
        //language=java
        rewriteRun(
                java(
                        """
                                package com.base;

                                public class BaseService {
                                    private String compute() { return "result"; }
                                }
                                """
                ),
                java(
                        """
                                package com.app;

                                public class MyService extends com.base.BaseService {
                                }
                                """
                ),
                java(
                        """
                                package com.app;

                                import org.powermock.reflect.Whitebox;

                                class MyServiceTest {
                                    void testInvoke() {
                                        MyService service = new MyService();
                                        String result = Whitebox.invokeMethod(service, "compute");
                                    }
                                }
                                """,
                        """
                                package com.app;

                                import com.base.BaseService;

                                import java.lang.reflect.Method;

                                class MyServiceTest {
                                    void testInvoke() throws Exception {
                                        MyService service = new MyService();
                                        Method computeMethod = BaseService.class.getDeclaredMethod("compute");
                                        computeMethod.setAccessible(true);
                                        String result = (String) computeMethod.invoke(service);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void invokeMethodNestedInExpression() {
        //language=java
        rewriteRun(
                java(
                        """
                                class MyService {
                                    private String greet(String name) {
                                        return "Hello " + name;
                                    }
                                }
                                """
                ),
                java(
                        """
                                import org.powermock.reflect.Whitebox;

                                class MyServiceTest {
                                    void test() throws Exception {
                                        MyService service = spy(new MyService());
                                        check(Whitebox.invokeMethod(service, "greet", "World"));
                                    }

                                    <T> T spy(T t) {
                                        return t;
                                    }

                                    void check(String value) {
                                    }
                                }
                                """,
                        """
                                import java.lang.reflect.Method;

                                class MyServiceTest {
                                    void test() throws Exception {
                                        MyService service = spy(new MyService());
                                        Method greetMethod = MyService.class.getDeclaredMethod("greet", String.class);
                                        greetMethod.setAccessible(true);
                                        check((String) greetMethod.invoke(service, "World"));
                                    }

                                    <T> T spy(T t) {
                                        return t;
                                    }

                                    void check(String value) {
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void importsParameterTypesTheTestDidNotAlreadyUse() {
        //language=java
        rewriteRun(
                java(
                        """
                                package svc;

                                import java.util.Map;

                                public class MyService {
                                    private void store(Map.Entry<String, String> entry) {
                                    }
                                }
                                """
                ),
                java(
                        """
                                import java.util.AbstractMap;

                                import org.powermock.reflect.Whitebox;

                                import svc.MyService;

                                class MyServiceTest {
                                    void testStore() throws Exception {
                                        MyService service = new MyService();
                                        Whitebox.invokeMethod(service, "store", new AbstractMap.SimpleEntry<>("a", "b"));
                                    }
                                }
                                """,
                        """
                                import java.lang.reflect.Method;
                                import java.util.AbstractMap;
                                import java.util.Map;

                                import svc.MyService;

                                class MyServiceTest {
                                    void testStore() throws Exception {
                                        MyService service = new MyService();
                                        Method storeMethod = MyService.class.getDeclaredMethod("store", Map.Entry.class);
                                        storeMethod.setAccessible(true);
                                        storeMethod.invoke(service, new AbstractMap.SimpleEntry<>("a", "b"));
                                    }
                                }
                                """
                )
        );
    }


    @Test
    void invokesStaticMethodOfClassLiteral() {
        //language=java
        rewriteRun(
                java(
                        """
                                import java.io.File;
                                import java.util.ArrayList;
                                import java.util.List;
                                import java.util.regex.Pattern;

                                class Main {
                                    private static List<File> listFiles(File file, List<Pattern> patterns) {
                                        return new ArrayList<>();
                                    }
                                }
                                """
                ),
                java(
                        """
                                import java.io.File;
                                import java.util.ArrayList;
                                import java.util.List;
                                import java.util.regex.Pattern;
                                import org.powermock.reflect.Whitebox;

                                class MainTest {
                                    void listsFiles() throws Exception {
                                        List<File> result = Whitebox.invokeMethod(Main.class, "listFiles",
                                                new File("a"), new ArrayList<Pattern>());
                                    }
                                }
                                """,
                        """
                                import java.io.File;
                                import java.lang.reflect.Method;
                                import java.util.ArrayList;
                                import java.util.List;
                                import java.util.regex.Pattern;

                                class MainTest {
                                    void listsFiles() throws Exception {
                                        Method listFilesMethod = Main.class.getDeclaredMethod("listFiles", File.class, List.class);
                                        listFilesMethod.setAccessible(true);
                                        List<File> result = (List<File>) listFilesMethod.invoke(null, new File("a"), new ArrayList<Pattern>());
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void invokesStaticMethodOfClassConstantWithTypeArgument() {
        //language=java
        rewriteRun(
                java(
                        """
                                class ByteData {
                                    private static short decodeUnsigned(byte b) {
                                        return (short) (b & 0xFF);
                                    }
                                }
                                """
                ),
                java(
                        """
                                import org.powermock.reflect.Whitebox;

                                class ByteDataTest {
                                    private static final Class<ByteData> CLAZZ = ByteData.class;

                                    private short decodeUnsigned(byte bite) throws Exception {
                                        return Whitebox.<Short> invokeMethod(CLAZZ, "decodeUnsigned", bite);
                                    }
                                }
                                """,
                        """
                                import java.lang.reflect.Method;

                                class ByteDataTest {
                                    private static final Class<ByteData> CLAZZ = ByteData.class;

                                    private short decodeUnsigned(byte bite) throws Exception {
                                        Method decodeUnsignedMethod = ByteData.class.getDeclaredMethod("decodeUnsigned", byte.class);
                                        decodeUnsignedMethod.setAccessible(true);
                                        return (Short) decodeUnsignedMethod.invoke(null, bite);
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void invokesVariableArityMethodWithTheElementsAsArray() {
        //language=java
        rewriteRun(
                java(
                        """
                                class Joiner {
                                    private String join(String... parts) {
                                        return String.join(",", parts);
                                    }
                                }
                                """
                ),
                java(
                        """
                                import org.powermock.reflect.Whitebox;

                                class JoinerTest {
                                    void joins() throws Exception {
                                        Joiner joiner = new Joiner();
                                        String joined = Whitebox.invokeMethod(joiner, "join", "a", "b");
                                    }
                                }
                                """,
                        """
                                import java.lang.reflect.Method;

                                class JoinerTest {
                                    void joins() throws Exception {
                                        Joiner joiner = new Joiner();
                                        Method joinMethod = Joiner.class.getDeclaredMethod("join", String[].class);
                                        joinMethod.setAccessible(true);
                                        String joined = (String) joinMethod.invoke(joiner, (Object) new String[]{"a", "b"});
                                    }
                                }
                                """
                )
        );
    }

    @Test
    void invokesVariableArityMethodWithoutElements() {
        //language=java
        rewriteRun(
                java(
                        """
                                class Joiner {
                                    private String join(String... parts) {
                                        return String.join(",", parts);
                                    }
                                }
                                """
                ),
                java(
                        """
                                import org.powermock.reflect.Whitebox;

                                class JoinerTest {
                                    void joins() throws Exception {
                                        Joiner joiner = new Joiner();
                                        String joined = Whitebox.invokeMethod(joiner, "join");
                                    }
                                }
                                """,
                        """
                                import java.lang.reflect.Method;

                                class JoinerTest {
                                    void joins() throws Exception {
                                        Joiner joiner = new Joiner();
                                        Method joinMethod = Joiner.class.getDeclaredMethod("join", String[].class);
                                        joinMethod.setAccessible(true);
                                        String joined = (String) joinMethod.invoke(joiner, (Object) new String[]{});
                                    }
                                }
                                """
                )
        );
    }
}
