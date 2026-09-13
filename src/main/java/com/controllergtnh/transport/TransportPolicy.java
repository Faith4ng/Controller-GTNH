package com.controllergtnh.transport;

/**
 * Class loader delegation policy for the nested transport jar.
 *
 * <p>
 * Derived from measurement, not taste (docs/findings-JNA.md, E7). Two facts drive it:
 * JNA cannot be package-relocated at all -- its JNI symbols, its {@code FindClass} strings
 * and its resource path are all literal {@code com/sun/jna} -- and a second JNA of a
 * different version in the same JVM dies in {@code Native.<clinit>} with
 * "There is an incompatible JNA native library installed", even when it sits behind its own
 * child-first loader. Isolation therefore does not solve JNA; sharing it does.
 *
 * <p>
 * So the transport loader isolates what is safe to isolate (hid4java, our own plumbing)
 * and deliberately <b>defers</b> to whatever JNA the environment already provides, falling
 * back to our bundled copy only when there is none.
 */
public final class TransportPolicy {

    /** JNA's package. Never relocated, and parent-first whenever the environment has one. */
    public static final String JNA_PACKAGE = "com.sun.jna.";

    /**
     * Only the contract types have to be one identity across both loaders. Deliberately
     * narrower than {@code com.controllergtnh.}: transport <i>implementations</i> ship inside
     * the nested jar under that prefix and must be child-first, or the loader would ask the
     * parent for a class only the nested jar has.
     */
    public static final String SHARED_API_PACKAGE = "com.controllergtnh.api.";

    /** Floor from hid4java 0.8.0's POM: {@code net.java.dev.jna:jna [5.8.0,)}. */
    public static final String JNA_MIN_VERSION = "5.8.0";

    private TransportPolicy() {}

    /**
     * Whether the child loader should ask its parent first for this class.
     *
     * @param parentHasJna whether the environment already provides {@code com.sun.jna.Native}
     */
    public static boolean delegateToParent(String className, boolean parentHasJna) {
        if (className == null) {
            return true;
        }
        if (className.startsWith("java.") || className.startsWith("javax.")
            || className.startsWith(SHARED_API_PACKAGE)) {
            return true;
        }
        if (className.startsWith(JNA_PACKAGE)) {
            return parentHasJna;
        }
        return false;
    }

    /** True only if the environment's JNA is new enough for hid4java to bind against. */
    public static boolean jnaVersionAcceptable(String version) {
        return compare(version, JNA_MIN_VERSION) >= 0;
    }

    /** Numeric segment-wise compare; anything unparsable counts as too old. */
    static int compare(String a, String b) {
        int[] va = parse(a);
        int[] vb = parse(b);
        if (va == null || vb == null) {
            return va == null ? -1 : 1;
        }
        for (int i = 0; i < Math.max(va.length, vb.length); i++) {
            int x = i < va.length ? va[i] : 0;
            int y = i < vb.length ? vb[i] : 0;
            if (x != y) {
                return x < y ? -1 : 1;
            }
        }
        return 0;
    }

    private static int[] parse(String v) {
        if (v == null) {
            return null;
        }
        String[] parts = v.trim()
            .split("[.-]");
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try {
                out[i] = Integer.parseInt(parts[i]);
            } catch (NumberFormatException e) {
                return null; // "5.13.0-SNAPSHOT" and friends: refuse rather than guess
            }
        }
        return out.length == 0 ? null : out;
    }
}
