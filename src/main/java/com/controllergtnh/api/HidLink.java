package com.controllergtnh.api;

import java.util.List;

/**
 * The narrow seam between the Triton protocol and whatever can move HID bytes.
 *
 * <p>
 * Why it exists: the protocol logic is Java 8 and must stay that way, but the two
 * ways of actually reaching the device are not interchangeable at compile time --
 * Panama FFM needs JDK 22+ and cannot be referenced from a Java 8 class file at all,
 * while hid4java needs a bundled native library (docs/DECISIONS.md D5, docs/RISKS.md R6).
 * So neither implementation is linked by the core mod: they live behind this interface,
 * loaded reflectively from a nested jar (Panama) or from a shipped dependency (hid4java).
 *
 * <p>
 * Byte convention, identical on every implementation and asserted by the tests:
 * report buffers passed in and out <b>include the report id at index 0</b>. If the
 * platform strips it, the implementation re-adds it before handing data back, so no
 * caller ever has to guess.
 */
public interface HidLink {

    /** A candidate device or collection: on the Puck, one per controller slot. */
    final class Target {

        public final int vendorId;
        public final int productId;
        public final String path;
        public final String displayName;

        public Target(int vendorId, int productId, String path, String displayName) {
            this.vendorId = vendorId;
            this.productId = productId;
            this.path = path;
            this.displayName = displayName;
        }

        @Override
        public String toString() {
            return String.format("%04X:%04X %s (%s)", vendorId, productId, displayName, path);
        }
    }

    /** Transport name for logs, e.g. "panama-ffm" or "hid4java". */
    String name();

    /** All HID collections belonging to the vendor, including unusable ones. */
    List<Target> enumerate(int vendorId) throws Exception;

    void open(Target target) throws Exception;

    void close();

    /**
     * Read one input report into {@code buf} starting at 0, id byte included.
     *
     * @return bytes written including the id, 0 if nothing was pending, or &lt; 0 on error
     */
    int read(byte[] buf, int timeoutMs) throws Exception;

    /** Send a feature report, {@code buf[0]} = report id. @return bytes accepted */
    int sendFeatureReport(byte[] buf) throws Exception;

    /** Send an output report, {@code buf[0]} = report id. @return bytes accepted */
    int sendOutputReport(byte[] buf) throws Exception;

    /**
     * Whether the platform hides the report id byte. Measured false on Windows for this
     * device; guessing wrong here fabricates plausible-looking but shifted frames, which
     * is exactly how the probe produced its bogus "seq=123" run (docs/findings-E2.md S3.2).
     */
    default boolean reportIdStrippedByOs() {
        return false;
    }
}
