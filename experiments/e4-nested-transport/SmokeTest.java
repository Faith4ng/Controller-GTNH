import com.controllergtnh.api.HidLink;
import com.controllergtnh.api.HidLinkFactory;
import com.controllergtnh.transport.TransportClassLoader;

import java.util.List;

/**
 * E4 verification: proves the packaged nested transport actually loads, without Minecraft and
 * without a controller.
 *
 * <p>
 * This is the part that cannot be tested with a fake jar. A fake jar proves the loader's
 * delegation rules; only the real artifact proves that JNA finds its native dispatch library
 * inside a nested jar, that hid4java binds against it through a child loader, and that the
 * factory handed back is usable as this jar's interface type.
 *
 * <p>
 * Classpath must be the built mod jar alone.
 */
public final class SmokeTest {

    private static int failures;

    public static void main(String[] args) throws Exception {
        ClassLoader modJar = SmokeTest.class.getClassLoader();

        System.out.println("mod jar on classpath      = " + locOf(TransportClassLoader.class));
        System.out.println("JNA visible to the mod?   = " + has(modJar, "com.sun.jna.Native"));

        TransportClassLoader loader = TransportClassLoader.openHid4Java(modJar);
        System.out.println("loader parent             = " + loader.getParent().getClass().getName());
        System.out.println("parent provides JNA       = " + loader.parentProvidesJna());

        HidLinkFactory factory = loader.factory();
        check("factory is the mod jar's interface type", factory instanceof HidLinkFactory);
        check("factory class came from the nested loader", factory.getClass().getClassLoader() == loader);
        check("transport name is not empty", factory.transportName() != null && !factory.transportName().isEmpty());
        System.out.println("transport                 = " + factory.transportName());

        // Reaching these means JNA loaded its native library and hid4java bound to hidapi: both
        // classes live only inside the nested jars.
        Class<?> jna = loader.loadClass("com.sun.jna.Native");
        check("com.sun.jna.Native came from the nested jar", jna.getClassLoader() == loader);
        Class<?> hid = loader.loadClass("org.hid4java.HidServices");
        check("hid4java came from the nested jar", hid.getClassLoader() == loader);

        HidLink link = factory.create();
        check("create() returns the mod jar's HidLink type", link instanceof HidLink);
        System.out.println("link                      = " + link.name());

        // Enumeration touches hidapi for real: HidServices must start and scan. Zero devices is
        // the expected answer on a machine without the dongle, and is not a failure.
        List<HidLink.Target> found = link.enumerate(0x28DE);
        System.out.println("valve devices found       = " + found.size());
        for (HidLink.Target t : found) {
            System.out.println("  " + t);
        }
        link.close();
        loader.close();

        System.out.println(failures == 0 ? "E4 SMOKE PASS" : "E4 SMOKE FAILED: " + failures);
        System.exit(failures == 0 ? 0 : 1);
    }

    private static void check(String what, boolean ok) {
        System.out.println((ok ? "  ok   " : "  FAIL ") + what);
        if (!ok) {
            failures++;
        }
    }

    private static boolean has(ClassLoader cl, String className) {
        try {
            cl.loadClass(className);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static String locOf(Class<?> c) {
        try {
            return String.valueOf(c.getProtectionDomain()
                .getCodeSource()
                .getLocation());
        } catch (Throwable t) {
            return "<unknown>";
        }
    }
}
