package controllergtnh.probe;

import java.util.List;

/**
 * Minimal transport abstraction so the same protocol code runs on both runtime
 * baselines (docs/DECISIONS.md D5): Panama FFM (JDK 22+) and hid4java (JDK 8+).
 */
public interface Transport {

    final class Device {
        public final int vendorId, productId;
        public final String path;      // OS specific handle/path
        public final String product;
        public Device(int vendorId, int productId, String path, String product) {
            this.vendorId = vendorId;
            this.productId = productId;
            this.path = path;
            this.product = product;
        }
        @Override public String toString() {
            return String.format("%04X:%04X [%s] %s (%s)", vendorId, productId,
                    Triton.pidName(productId), product, path);
        }
    }

    String name();

    /** All devices matching the given vendor id (pass 0 for any). */
    List<Device> enumerate(int vendorId) throws Exception;

    void open(Device device) throws Exception;

    void close();

    /** Send a feature report; buf[0] must be the report id. Returns bytes written. */
    int sendFeatureReport(byte[] buf) throws Exception;

    /** Send an output report; buf[0] must be the report id. Returns bytes written. */
    int sendOutputReport(byte[] buf) throws Exception;

    /**
     * Blocking read of one input report into {@code buf}. Implementations MUST
     * normalise the result so that {@code buf[0]} is the report id, even on
     * platforms where the OS strips it (Windows strips it when the top-level
     * collection has exactly one input report id).
     *
     * @return total bytes including the id byte, or 0 on timeout, or < 0 on error
     */
    int readReport(byte[] buf, int timeoutMs) throws Exception;

    /**
     * Does this transport's read path deliver reports WITHOUT the leading report-id byte?
     *
     * Measured 2026-09-13 (Windows + Puck, both the Panama and the hid4java path): the id
     * byte is present on ~99% of frames, because this collection exposes several input
     * report ids, so the default is false. Getting this wrong matters: re-tagging an
     * unrecognised report with the previous id fabricates a plausible-looking but shifted
     * frame, which is exactly what produced this run's bogus "seq=123" frames.
     */
    default boolean reportIdStrippedByOs() { return false; }

    /**
     * What the OS HID layer believes this collection's report sizes are, for logging.
     * Empty string when the platform cannot say (the probe prints it only if non-empty).
     */
    default String describeCaps() { return ""; }
}
