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
}
