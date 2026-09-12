package controllergtnh.probe;

import org.hid4java.HidDevice;
import org.hid4java.HidManager;
import org.hid4java.HidServices;
import org.hid4java.HidServicesSpecification;

import java.util.ArrayList;
import java.util.List;

/**
 * Baseline A transport: hid4java 0.8.0 (MIT) on top of the bundled hidapi natives.
 * Compiles with --release 8. Used both as the Java 8 fallback and as the reference
 * against which the Panama transport is cross-checked in E2.
 */
public final class Hid4JavaTransport implements Transport {

    private HidServices services;
    private HidDevice device;

    @Override public String name() { return "hid4java-0.8.0"; }

    private HidServices services() {
        if (services == null) {
            HidServicesSpecification spec = new HidServicesSpecification();
            spec.setAutoStart(false);
            spec.setAutoShutdown(false);          // do not kill the library on our exit
            services = HidManager.getHidServices(spec);
            services.start();
        }
        return services;
    }

    @Override public List<Device> enumerate(int vendorId) {
        List<Device> out = new ArrayList<Device>();
        for (HidDevice d : services().getAttachedHidDevices()) {
            if (vendorId != 0 && d.getVendorId() != vendorId) continue;
            out.add(new Device(d.getVendorId(), d.getProductId(), d.getPath(), d.getProduct()));
        }
        return out;
    }

    @Override public void open(Device dev) throws Exception {
        for (HidDevice d : services().getAttachedHidDevices()) {
            if (dev.path.equals(d.getPath())) {
                if (!d.open()) throw new Exception("hid4java open() failed for " + dev.path);
                device = d;
                return;
            }
        }
        throw new Exception("device vanished between enumerate and open: " + dev.path);
    }

    @Override public void close() {
        if (device != null) device.close();
        device = null;
    }

    /** hid4java prepends the report id itself, so pass payload only (buf[1..]). */
    @Override public int sendFeatureReport(byte[] buf) {
        return device.sendFeatureReport(copyPayload(buf), buf[0]);
    }

    @Override public int sendOutputReport(byte[] buf) {
        byte[] payload = copyPayload(buf);
        return device.write(payload, payload.length, buf[0]);
    }

    @Override public int readReport(byte[] buf, int timeoutMs) throws Exception {
        // hid4java has no timed read; the caller runs us on a daemon thread so a
        // blocking read is acceptable for a probe. (The real mod will need a proper
        // read thread with unplug handling anyway.)
        HidDevice d = device;
        if (d == null) return 0;                      // already closed: clean end of stream
        int n;
        try {
            n = d.read(buf, buf.length);
        } catch (NullPointerException e) {
            return 0;                                 // raced with close() on the main thread
        }
        if (n < 0) throw new Exception("hid_read failed: " + n);
        return n;
    }

    /** Drop the leading report-id byte, since hid4java re-adds it. */
    private static byte[] copyPayload(byte[] buf) {
        byte[] out = new byte[buf.length - 1];
        System.arraycopy(buf, 1, out, 0, out.length);
        return out;
    }
}
