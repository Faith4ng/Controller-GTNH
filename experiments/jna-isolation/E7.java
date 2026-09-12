import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.List;

/**
 * E7: does a private child-first classloader actually let two different JNA versions share
 * one JVM -- which is the claim the nested-transport-jar design rests on.
 *
 * Run: java E7 <jnaA.jar> <jnaB.jar>     (order matters; run both orders)
 */
public class E7 {

    /** Child-first, except for our own contract interfaces, which must stay shared. */
    static final class Leaf extends URLClassLoader {
        Leaf(URL[] urls) {
            super(urls, E7.class.getClassLoader());
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            synchronized (getClassLoadingLock(name)) {
                Class<?> c = findLoadedClass(name);
                if (c == null) {
                    if (name.startsWith("java.") || name.startsWith("com.controllergtnh.")) {
                        c = super.loadClass(name, false);
                    } else {
                        try {
                            c = findClass(name);
                        } catch (ClassNotFoundException e) {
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
    }

    public static void main(String[] args) throws Exception {
        System.out.println("java " + System.getProperty("java.version")
                + "  os=" + System.getProperty("os.name") + "  arch=" + System.getProperty("os.arch"));
        System.out.println("app classpath has JNA? " + hasJna(E7.class.getClassLoader()));
        int slot = 1;
        for (String jar : args) {
            trySlot(slot++, new File(jar));
        }
        System.out.println("jna.loaded=" + System.getProperty("jna.loaded")
                + " jna.loaded.path=" + System.getProperty("jna.loaded.path"));
        List<String> unpacked = new ArrayList<String>();
        File tmp = new File(System.getProperty("java.io.tmpdir"));
        File[] kids = tmp.listFiles();
        if (kids != null) {
            for (File f : kids) {
                if (f.getName().contains("jnidispatch") || f.getName().startsWith("jna")) {
                    unpacked.add(f.getName() + "@" + f.length());
                }
            }
        }
        System.out.println("jnidispatch files in tmpdir: " + unpacked);
    }

    private static void trySlot(int slot, File jnaJar) {
        System.out.println("\n=== loader " + slot + ": " + jnaJar.getName() + " ===");
        try {
            URL[] urls = {
                    new File("lib/hid4java-0.8.0.jar").toURI().toURL(),
                    jnaJar.toURI().toURL()
            };
            Leaf l = new Leaf(urls);
            Class<?> native1 = l.loadClass("com.sun.jna.Native");
            System.out.println("  com.sun.jna.Native from " + native1.getClassLoader().getClass().getSimpleName()
                    + " identity=" + System.identityHashCode(native1));
            System.out.println("  java-side JNA Version = "
                    + staticField(l.loadClass("com.sun.jna.Version"), "VERSION_STRING"));
            // getNativeVersion() is a real call into jnidispatch: it reports what the *loaded
            // native library* says, which is the only thing that reveals a cross-version bind.
            Object nativeVer = callAny(native1, "getNativeVersion");
            System.out.println("  native jnidispatch says = " + nativeVer);

            Class<?> hs = l.loadClass("org.hid4java.HidServices");
            Object svc = hs.getConstructor().newInstance();
            invoke(hs, svc, "start");
            System.out.println("  hid4java " + invoke(hs, svc, "getVersion")
                    + " native=" + invoke(hs, svc, "getNativeVersion"));
            Object devices = invoke(hs, svc, "getAttachedHidDevices");
            System.out.println("  attached devices = " + (devices instanceof List ? ((List<?>) devices).size() : devices));
            invoke(hs, svc, "shutdown");
            System.out.println("  RESULT: OK");
        } catch (Throwable t) {
            Throwable root = t;
            while (root.getCause() != null) {
                root = root.getCause();
            }
            System.out.println("  RESULT: FAILED " + root.getClass().getName() + ": " + root.getMessage());
        }
    }

    private static boolean hasJna(ClassLoader cl) {
        try {
            cl.loadClass("com.sun.jna.Native");
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static Object staticField(Class<?> c, String name) {
        try {
            Field f = c.getField(name);
            f.setAccessible(true);
            return f.get(null);
        } catch (Throwable t) {
            return "<" + t.getClass().getSimpleName() + ">";
        }
    }

    private static Object invoke(Class<?> c, Object target, String method) throws Exception {
        Method m = c.getMethod(method);
        m.setAccessible(true);
        return m.invoke(target);
    }

    /** JNA's own helpers are often package-private, so declared lookup first. */
    private static Object callAny(Class<?> c, String method) {
        try {
            Method m = c.getDeclaredMethod(method);
            m.setAccessible(true);
            return m.invoke(null);
        } catch (Throwable t) {
            return "<" + t.getClass().getSimpleName() + ">";
        }
    }
}
