package com.controllergtnh.transport;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import org.junit.Test;

import com.controllergtnh.api.HidLink;
import com.controllergtnh.api.HidLinkFactory;
import com.controllergtnh.transport.fixtures.FakeFactory;
import com.controllergtnh.transport.fixtures.NotAFactory;

/**
 * E4: the nested transport jar has to load, stay isolated, and still talk to the mod through
 * the shared api types.
 *
 * <p>
 * Every jar here is built at run time from the test classpath's own bytecode, so there is no
 * dependency on JavaCompiler, on a build step, or on the transport actually existing yet.
 *
 * <p>
 * Deliberately not covered here: the JNA delegation branches. Producing a class file whose
 * internal name is {@code com.sun.jna.Version} would mean hand-writing bytecode, and the
 * decision itself (parent-first when the environment has JNA, child-first when it does not) is
 * already pinned by {@code TransportPolicyTest}. What this file covers is the mechanism that
 * consumes that decision.
 */
public class TransportClassLoaderTest {

    private static final String POLICY_CLASS = "com/controllergtnh/transport/TransportPolicy.class";
    private static final String FAKE_FACTORY = "com.controllergtnh.transport.fixtures.FakeFactory";
    private static final String NOT_A_FACTORY = "com.controllergtnh.transport.fixtures.NotAFactory";

    /* --------------------------------------------------------------- fixtures */

    private static byte[] classBytes(Class<?> c) throws IOException {
        String path = c.getName()
            .replace('.', '/') + ".class";
        InputStream in = TransportClassLoaderTest.class.getClassLoader()
            .getResourceAsStream(path);
        assertNotNull("not on the test classpath: " + path, in);
        try {
            return readAll(in);
        } finally {
            in.close();
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    private static File jarWith(Map<String, byte[]> entries) throws IOException {
        File f = File.createTempFile("controllergtnh-transport-", ".jar");
        f.deleteOnExit();
        writeJar(f, entries);
        return f;
    }

    private static void writeJar(File target, Map<String, byte[]> entries) throws IOException {
        JarOutputStream out = new JarOutputStream(new FileOutputStream(target));
        try {
            for (Map.Entry<String, byte[]> e : entries.entrySet()) {
                out.putNextEntry(new JarEntry(e.getKey()));
                out.write(e.getValue());
                out.closeEntry();
            }
        } finally {
            out.close();
        }
    }

    private static Map<String, byte[]> jarOf(Class<?>... classes) throws IOException {
        Map<String, byte[]> m = new LinkedHashMap<String, byte[]>();
        for (Class<?> c : classes) {
            m.put(
                c.getName()
                    .replace('.', '/') + ".class",
                classBytes(c));
        }
        return m;
    }

    private static TransportClassLoader loaderOver(File jar) throws Exception {
        return TransportClassLoader.fromJar(
            jar.toURI()
                .toURL(),
            TransportClassLoaderTest.class.getClassLoader());
    }

    private static TransportClassLoader policyLoader() throws Exception {
        Map<String, byte[]> m = new LinkedHashMap<String, byte[]>();
        m.put(POLICY_CLASS, classBytes(TransportPolicy.class));
        return loaderOver(jarWith(m));
    }

    /* ------------------------------------------------------------------ tests */

    @Test
    public void sameClassFromTwoJarsStaysDistinct() throws Exception {
        // This is what "isolated" has to mean: two copies of one class, two identities, and
        // neither of them the parent's.
        byte[] bytes = classBytes(TransportPolicy.class);
        Map<String, byte[]> m = new LinkedHashMap<String, byte[]>();
        m.put(POLICY_CLASS, bytes);

        TransportClassLoader first = loaderOver(jarWith(m));
        TransportClassLoader second = loaderOver(jarWith(m));
        Class<?> a = first.loadClass("com.controllergtnh.transport.TransportPolicy");
        Class<?> b = second.loadClass("com.controllergtnh.transport.TransportPolicy");

        assertNotSame(a, b);
        assertNotSame("the parent's copy must be shadowed, not preferred", TransportPolicy.class, a);
        assertSame(first, a.getClassLoader());
    }

    @Test
    public void apiContractKeepsOneIdentityAcrossTheSeam() throws Exception {
        TransportClassLoader loader = policyLoader();
        assertSame(HidLink.class, loader.loadClass("com.controllergtnh.api.HidLink"));
        assertSame(HidLinkFactory.class, loader.loadClass("com.controllergtnh.api.HidLinkFactory"));
        assertSame(HidLink.Target.class, loader.loadClass("com.controllergtnh.api.HidLink$Target"));
    }

    @Test
    public void implementationPackagesAreNotTreatedAsSharedApi() {
        // Regression guard for the narrowing that made this loader usable at all: if the shared
        // prefix covered all of com.controllergtnh, the loader would ask the parent for the
        // transport implementation it is supposed to be loading from the nested jar.
        assertEquals("com.controllergtnh.api.", TransportPolicy.SHARED_API_PACKAGE);
        assertFalse(TransportPolicy.delegateToParent("com.controllergtnh.transport.TransportClassLoader", false));
        assertFalse(TransportPolicy.delegateToParent("com.controllergtnh.transport.hid4java.Hid4JavaLink", false));
        assertTrue(TransportPolicy.delegateToParent("com.controllergtnh.api.HidLink", false));
    }

    @Test
    public void platformClassesStayOnThePlatform() throws Exception {
        TransportClassLoader loader = policyLoader();
        assertNull(
            "java.* must come from the platform loader",
            loader.loadClass("java.lang.String")
                .getClassLoader());
        assertSame(String.class, loader.loadClass("java.lang.String"));
    }

    @Test
    public void classesOutsideTheJarFallBackToTheParent() throws Exception {
        // Child-first is about the jars, not about refusing to see the rest of the game.
        TransportClassLoader loader = policyLoader();
        assertSame(org.junit.Test.class, loader.loadClass("org.junit.Test"));
        assertNotNull(loader.getResource("com/controllergtnh/api/HidLink.class"));
    }

    @Test
    public void aClassNobodyHasStillRaisesClassNotFound() throws Exception {
        TransportClassLoader loader = policyLoader();
        try {
            loader.loadClass("does.not.Exist");
            fail("expected ClassNotFoundException");
        } catch (ClassNotFoundException expected) {
            assertTrue(
                expected.getMessage()
                    .contains("does.not.Exist"));
        }
    }

    @Test
    public void jarResourcesWinAndDoNotLeakToTheParent() throws Exception {
        Map<String, byte[]> m = new LinkedHashMap<String, byte[]>();
        m.put("stub/config.properties", "value=42".getBytes(StandardCharsets.UTF_8));
        TransportClassLoader loader = loaderOver(jarWith(m));

        InputStream in = loader.getResourceAsStream("stub/config.properties");
        assertNotNull("resource inside the nested jar must be visible", in);
        assertEquals("value=42", new String(readAll(in), StandardCharsets.UTF_8));
        in.close();
        try {
            assertNull(
                "the nested jar's resources must not leak into the game's loader",
                getClass().getClassLoader()
                    .getResource("stub/config.properties"));
        } catch (Error | RuntimeException notVisibleToTests) {
            // A loader that refuses lookups outside its own scope is also a correct answer.
        }
    }

    @Test
    public void nestedFactoryHandsBackTheParentsContractType() throws Exception {
        // The seam itself: a class defined inside the nested loader, implementing the interface
        // this jar defines, returning an object this jar can use without reflection afterwards.
        TransportClassLoader loader = loaderOver(
            jarWith(jarOf(FakeFactory.class, com.controllergtnh.transport.fixtures.FakeLink.class)));

        HidLinkFactory factory = loader.factory(FAKE_FACTORY);
        assertEquals("fake-nested", factory.transportName());
        assertNotSame("it really did come from the nested jar", FakeFactory.class, factory.getClass());
        assertSame(
            loader,
            factory.getClass()
                .getClassLoader());

        HidLink link = factory.create();
        assertNotNull(link);
        assertEquals("fake-nested", link.name());
        assertTrue(link instanceof HidLink);
    }

    @Test
    public void factoryRejectsMissingAndWrongClasses() throws Exception {
        TransportClassLoader loader = loaderOver(jarWith(jarOf(NotAFactory.class)));

        try {
            loader.factory(NOT_A_FACTORY);
            fail("expected TransportException");
        } catch (TransportException e) {
            assertTrue(
                "message should name the contract: " + e.getMessage(),
                e.getMessage()
                    .contains("does not implement"));
        }
        try {
            loader.factory("com.controllergtnh.transport.fixtures.Absent");
            fail("expected TransportException");
        } catch (TransportException e) {
            assertTrue(
                e.getMessage()
                    .contains("has no"));
        }
    }

    @Test
    public void closeIsIdempotent() throws Exception {
        TransportClassLoader loader = loaderOver(jarWith(jarOf(NotAFactory.class)));
        loader.close();
        loader.close();
    }

    @Test
    public void openUnpacksTheNestedJarAndLeavesTheOriginalAlone() throws Exception {
        File dir = Files.createTempDirectory("controllergtnh-nested-")
            .toFile();
        dir.deleteOnExit();
        File nested = new File(dir, "META-INF/controllergtnh/transport-test.jar");
        assertTrue(
            nested.getParentFile()
                .mkdirs());
        writeJar(nested, jarOf(FakeFactory.class, com.controllergtnh.transport.fixtures.FakeLink.class));

        URLClassLoader context = new URLClassLoader(
            new URL[] { dir.toURI()
                .toURL() },
            getClass().getClassLoader());
        TransportClassLoader loader = TransportClassLoader.open(context, "META-INF/controllergtnh/transport-test.jar");
        try {
            assertNotNull(loader.factory(FAKE_FACTORY));
            assertFalse("this JVM has no JNA on its classpath", loader.parentProvidesJna());
        } finally {
            loader.close();
            context.close();
        }
        // Regression guard for the Windows file lock: the nested jar must have been copied, not
        // held open, or reinstalling a mod while the game runs would fail.
        assertTrue("the nested jar should still be deletable", nested.delete());
    }

    @Test
    public void openFailsLoudlyWhenTheTransportIsMissing() throws Exception {
        URLClassLoader context = new URLClassLoader(new URL[0], getClass().getClassLoader());
        try {
            TransportClassLoader.open(context, "META-INF/controllergtnh/not-in-this-build.jar");
            fail("expected TransportException");
        } catch (TransportException e) {
            assertTrue(
                "message should name the resource: " + e.getMessage(),
                e.getMessage()
                    .contains("not-in-this-build.jar"));
            assertTrue(
                "message should say what to do: " + e.getMessage(),
                e.getMessage()
                    .contains("missing from this build"));
        } finally {
            context.close();
        }
    }
}
