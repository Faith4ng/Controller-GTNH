package com.controllergtnh.transport.hid4java;

import java.util.ArrayList;
import java.util.List;

import org.hid4java.HidDevice;
import org.hid4java.HidManager;
import org.hid4java.HidServices;
import org.hid4java.HidServicesSpecification;

import com.controllergtnh.api.HidLink;

/**
 * The Java 8 transport: hid4java 0.8.0 over its bundled hidapi natives.
 *
 * <p>
 * This class runs inside the nested transport jar, not in the mod, so it may only use
 * {@link com.controllergtnh.api} types from out there. It is the fallback for JVMs without
 * Panama FFM, and it was measured working against a real Puck on Windows (docs/findings-E2.md).
 *
 * <p>
 * Reads are put in non-blocking mode on purpose. The backend polls from the client thread and
 * treats "0 bytes" as "nothing pending", so a blocking read here would freeze the game for the
 * length of the timeout -- 54 ms per call, at every tick, which is exactly the trap the
 * reference probe fell into when it passed a buffer length where a timeout belonged.
 */
public final class Hid4JavaLink implements HidLink {

    /** Shared across links: hid4java keeps one device manager per services instance anyway. */
    private static HidServices services;

    private HidDevice device;

    @Override
    public String name() {
        return "hid4java-" + HidServices.getVersion();
    }

    private static synchronized HidServices services() {
        if (services == null) {
            HidServicesSpecification spec = new HidServicesSpecification();
            spec.setAutoStart(false);
            spec.setAutoShutdown(false); // never tear the native library down from under the game
            services = HidManager.getHidServices(spec);
            services.start();
        }
        return services;
    }

    @Override
    public List<Target> enumerate(int vendorId) {
        List<Target> out = new ArrayList<Target>();
        HidServices s = services();
        s.scan();
        for (HidDevice d : s.getAttachedHidDevices()) {
            if (vendorId != 0 && d.getVendorId() != vendorId) {
                continue;
            }
            out.add(new Target(d.getVendorId(), d.getProductId(), d.getPath(), d.getProduct()));
        }
        return out;
    }

    @Override
    public void open(Target target) throws Exception {
        for (HidDevice d : services().getAttachedHidDevices()) {
            if (!d.getPath()
                .equals(target.path)) {
                continue;
            }
            if (!d.open()) {
                throw new Exception("hid4java could not open " + target.path + ": " + d.getLastErrorMessage());
            }
            // Non-blocking from the moment it is open, so no caller can accidentally stall the
            // game thread by reading from it.
            d.setNonBlocking(true);
            device = d;
            return;
        }
        throw new Exception("device vanished between enumerate and open: " + target.path);
    }

    @Override
    public void close() {
        HidDevice d = device;
        device = null;
        if (d != null) {
            d.close();
        }
    }

    /**
     * @return bytes read, 0 when nothing was pending, or -1 on error (hidapi's own convention)
     */
    @Override
    public int read(byte[] buf, int timeoutMs) throws Exception {
        HidDevice d = device;
        if (d == null) {
            return 0;
        }
        try {
            return d.read(buf, timeoutMs);
        } catch (IllegalStateException raced) {
            return 0; // closed from the game thread while this read was in flight
        }
    }

    @Override
    public int sendFeatureReport(byte[] buf) {
        HidDevice d = device;
        if (d == null) {
            return -1;
        }
        // hid4java prepends the report id itself, so hand it the payload and the id separately.
        int rc = d.sendFeatureReport(payload(buf), buf[0]);
        return rc < 0 ? rc : buf.length;
    }

    @Override
    public int sendOutputReport(byte[] buf) {
        HidDevice d = device;
        if (d == null) {
            return -1;
        }
        byte[] body = payload(buf);
        int rc = d.write(body, body.length, buf[0]);
        return rc < 0 ? rc : buf.length;
    }

    private static byte[] payload(byte[] frame) {
        byte[] out = new byte[frame.length - 1];
        System.arraycopy(frame, 1, out, 0, out.length);
        return out;
    }
}
