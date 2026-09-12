import java.io.File; import java.lang.reflect.*; import java.net.*; import java.util.*;
/**
 * The fix hypothesis: isolate hid4java in the child loader, but let com.sun.jna resolve
 * PARENT-FIRST so the process keeps one JNA -- the one the pack already loaded.
 */
public class E7c {
    static final class Leaf extends URLClassLoader {
        final boolean jnaParentFirst;
        Leaf(URL[] u, boolean jnaParentFirst) { super(u, E7c.class.getClassLoader()); this.jnaParentFirst = jnaParentFirst; }
        protected Class<?> loadClass(String n, boolean r) throws ClassNotFoundException {
            synchronized (getClassLoadingLock(n)) {
                Class<?> c = findLoadedClass(n);
                if (c == null) {
                    boolean parentFirst = n.startsWith("java.") || n.startsWith("com.controllergtnh.")
                            || (jnaParentFirst && n.startsWith("com.sun.jna."));
                    if (parentFirst) c = super.loadClass(n, false);
                    else { try { c = findClass(n); } catch (ClassNotFoundException e) { c = super.loadClass(n, false); } }
                }
                if (r) resolveClass(c);
                return c;
            }
        }
    }
    static Object call(Class<?> c, Object t, String m) {
        try { Method x = c.getDeclaredMethod(m); x.setAccessible(true); return x.invoke(t); }
        catch (Throwable e) { return "<" + e.getClass().getSimpleName() + ": " + String.valueOf(e.getCause()==null?e.getMessage():e.getCause()).split("\n")[0] + ">"; }
    }
    public static void main(String[] a) throws Exception {
        // a[0]=pack jna (app cp), a[1]=bundled jna in leaf, a[2]=mode
        Class<?> appNative = E7c.class.getClassLoader().loadClass("com.sun.jna.Native");
        System.out.println("pack JNA initialized first: nativeVer=" + call(appNative, null, "getNativeVersion"));
        for (String mode : new String[]{"child-first-JNA", "parent-first-JNA"}) {
            System.out.println("--- " + mode + " ---");
            try {
                Leaf l = new Leaf(new URL[]{ new File("lib/hid4java-0.8.0.jar").toURI().toURL(), new File(a[1]).toURI().toURL() },
                        mode.equals("parent-first-JNA"));
                Class<?> n = l.loadClass("com.sun.jna.Native");
                System.out.println("  Native loader=" + n.getClassLoader().getClass().getSimpleName()
                        + " sameClassAsPack=" + (n == appNative) + " nativeVer=" + call(n, null, "getNativeVersion"));
                Class<?> hs = l.loadClass("org.hid4java.HidServices");
                Object svc = hs.getConstructor().newInstance();
                call(hs, svc, "start");
                System.out.println("  hid4java " + call(hs, svc, "getVersion") + " devices="
                        + ((List<?>) call(hs, svc, "getAttachedHidDevices")).size() + " -> " + call(hs, svc, "getVersion"));
                call(hs, svc, "shutdown");
                System.out.println("  RESULT: OK");
            } catch (Throwable t) { System.out.println("  RESULT: FAILED " + t); }
        }
    }
}
