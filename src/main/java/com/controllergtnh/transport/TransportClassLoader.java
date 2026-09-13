package com.controllergtnh.transport;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import com.controllergtnh.api.HidLinkFactory;

/**
 * Loads a transport that ships as a nested jar, without letting it collide with the game.
 *
 * <p>
 * Two constraints make this necessary rather than optional, and both were measured rather
 * than assumed. The Panama backend cannot be compiled into this jar at all, because jabel
 * pins the main source set to JDK 17 where {@code java.lang.foreign} does not exist. And the
 * hid4java fallback carries JNA, which must never be package-relocated (its JNI symbol names,
 * its {@code FindClass} strings and its resource path are all literal {@code com/sun/jna}) and
 * which cannot be duplicated either -- a second copy of a different version dies in
 * {@code Native.<clinit>}. See docs/findings-JNA.md.
 *
 * <p>
 * So this loader isolates what is safe to isolate (hid4java, the backend implementation) and
 * shares what must stay singular ({@link com.controllergtnh.api} contract types, and JNA when
 * the environment already provides one).
 */
public final class TransportClassLoader extends URLClassLoader {

    /** Where packaging is expected to put the hid4java transport. */
    public static final String HID4JAVA_TRANSPORT_RESOURCE = "META-INF/controllergtnh/transport-hid4java.jar";

    /**
     * Everything the hid4java transport needs, in load order.
     *
     * <p>
     * The versioned file names are checked against the built jar by the {@code verifyTransportLayout}
     * Gradle task, so bumping a dependency without updating this list fails the build rather than the
     * player's launch.
     */
    public static final String[] HID4JAVA_TRANSPORT_RESOURCES = { HID4JAVA_TRANSPORT_RESOURCE,
        "META-INF/controllergtnh/lib/hid4java-0.8.0.jar", "META-INF/controllergtnh/lib/jna-5.16.0.jar" };

    /**
     * Entry point a transport jar must expose. It has to be a concrete class with a public
     * no-argument constructor, because the type it implements lives out here.
     */
    public static final String FACTORY_CLASS_NAME = "com.controllergtnh.transport.hid4java.Hid4JavaLinkFactory";

    private static final String JNA_VERSION_CLASS = "com.sun.jna.Version";
    private static final String JNA_VERSION_FIELD = "VERSION";

    private final boolean parentHasJna;

    TransportClassLoader(URL[] urls, ClassLoader parent, boolean parentHasJna) {
        super(urls, parent);
        this.parentHasJna = parentHasJna;
    }

    /** Point a loader at an already-unpacked transport jar. */
    public static TransportClassLoader fromJar(URL jar, ClassLoader parent) throws TransportException {
        return new TransportClassLoader(new URL[] { jar }, parent, detectParentJna(parent));
    }

    /**
     * Unpack {@code resourcePath} from the mod jar and load it.
     *
     * <p>
     * More than one path because a transport is not only our own classes: hid4java and its JNA
     * travel as separate nested jars rather than being repacked, which leaves their native
     * libraries, signatures and licence files untouched.
     *
     * <p>
     * The nested jars are copied to temporary files instead of being opened in place: keeping a
     * {@code JarFile} handle on the mod's own jar would lock it on Windows, which is the exact
     * platform where players reinstall by overwriting files.
     */
    public static TransportClassLoader open(ClassLoader context, String... resourcePaths) throws TransportException {
        URL[] urls = new URL[resourcePaths.length];
        for (int i = 0; i < resourcePaths.length; i++) {
            String resourcePath = resourcePaths[i];
            URL nested = context == null ? null : context.getResource(resourcePath);
            if (nested == null) {
                throw new TransportException(
                    "transport jar " + resourcePath
                        + " is missing from this build; the mod jar is incomplete or was repackaged");
            }
            File extracted = extract(nested, resourcePath);
            try {
                urls[i] = extracted.toURI()
                    .toURL();
            } catch (java.net.MalformedURLException e) {
                throw new TransportException("unpacked transport jar has an unusable path: " + extracted, e);
            }
        }
        return new TransportClassLoader(urls, context, detectParentJna(context));
    }

    /** Convenience for the only transport that ships today. */
    public static TransportClassLoader openHid4Java(ClassLoader context) throws TransportException {
        return open(context, HID4JAVA_TRANSPORT_RESOURCES);
    }

    private static File extract(URL nested, String resourcePath) throws TransportException {
        try {
            String name = resourcePath.substring(resourcePath.lastIndexOf('/') + 1);
            Path dir = Files.createTempDirectory("controllergtnh-transport-");
            Path target = dir.resolve(name);
            try (InputStream in = nested.openStream()) {
                Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
            }
            File file = target.toFile();
            file.deleteOnExit();
            return file;
        } catch (IOException e) {
            throw new TransportException(
                "could not unpack " + resourcePath + " into the temp directory (" + e.getMessage() + ")",
                e);
        }
    }

    /**
     * Notice a JNA the environment already loaded, so we can bind to it instead of shipping a
     * second one.
     *
     * <p>
     * Deliberately probes {@code com.sun.jna.Version} and not {@code com.sun.jna.Native}: reading
     * the version constants costs nothing, while touching {@code Native} would load
     * {@code jnidispatch} and initialize JNA as a side effect of merely looking for it.
     */
    static boolean detectParentJna(ClassLoader parent) throws TransportException {
        if (parent == null) {
            return false;
        }
        Class<?> versionClass;
        try {
            versionClass = parent.loadClass(JNA_VERSION_CLASS);
        } catch (ClassNotFoundException e) {
            return false; // nothing to share; the nested jar's own copy is the only one
        } catch (LinkageError e) {
            return false;
        }
        String found = readVersion(versionClass);
        if (!TransportPolicy.jnaVersionAcceptable(found)) {
            throw new TransportException(
                "the JNA already on the classpath is not usable by hid4java: found " + found
                    + ", need >= "
                    + TransportPolicy.JNA_MIN_VERSION
                    + ". Update whatever provides it, or remove it so the bundled copy is used.");
        }
        return true;
    }

    private static String readVersion(Class<?> versionClass) {
        try {
            Field f = versionClass.getField(JNA_VERSION_FIELD);
            Object v = f.get(null);
            return v == null ? null : v.toString();
        } catch (ReflectiveOperationException e) {
            return null;
        }
    }

    public boolean parentProvidesJna() {
        return parentHasJna;
    }

    /**
     * Instantiate the transport's entry point.
     *
     * <p>
     * The result is cast to the parent's {@link HidLinkFactory}. That cast is the whole point of
     * the design: if a transport jar ever shipped its own copy of the api package this would
     * fail loudly here rather than misbehave subtly later.
     */
    public HidLinkFactory factory() throws TransportException {
        return factory(FACTORY_CLASS_NAME);
    }

    /**
     * Same, for a transport whose entry point has another name -- the Panama jar ships under a
     * different class and the loader must not hard-code one backend's layout.
     */
    public HidLinkFactory factory(String className) throws TransportException {
        Class<?> factoryClass;
        try {
            factoryClass = loadClass(className);
        } catch (ClassNotFoundException e) {
            throw new TransportException(
                "nested transport jar has no " + className + "; corrupt or mismatched build",
                e);
        }
        Object instance;
        try {
            instance = factoryClass.getDeclaredConstructor()
                .newInstance();
        } catch (ReflectiveOperationException e) {
            throw new TransportException("could not instantiate " + className + ": " + e, e);
        }
        if (!(instance instanceof HidLinkFactory)) {
            throw new TransportException(
                className + " does not implement "
                    + HidLinkFactory.class.getName()
                    + "; the nested jar probably bundles its own copy of the api package");
        }
        return (HidLinkFactory) instance;
    }

    @Override
    protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
        synchronized (getClassLoadingLock(name)) {
            Class<?> c = findLoadedClass(name);
            if (c == null) {
                if (TransportPolicy.delegateToParent(name, parentHasJna)) {
                    c = super.loadClass(name, false);
                } else {
                    try {
                        c = findClass(name);
                    } catch (ClassNotFoundException notInThisJar) {
                        // Fallback, not a second guess: shared libraries (log4j, guava, anything
                        // the game already has) must still resolve, or isolation becomes breakage.
                        c = super.loadClass(name, false);
                    }
                }
            }
            if (resolve) {
                resolveClass(c);
            }
            return c;
        }
    }

    @Override
    public URL getResource(String name) {
        URL own = findResource(name);
        return own != null ? own : super.getResource(name);
    }

    @Override
    public InputStream getResourceAsStream(String name) {
        URL own = findResource(name);
        if (own != null) {
            try {
                return own.openStream();
            } catch (IOException e) {
                // fall through to the parent rather than reporting a jar we can see but not read
            }
        }
        return super.getResourceAsStream(name);
    }
}
