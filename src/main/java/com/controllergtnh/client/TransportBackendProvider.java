package com.controllergtnh.client;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.controllergtnh.api.DeviceBackend;
import com.controllergtnh.api.HidLink;
import com.controllergtnh.proxy.CommonProxy;
import com.controllergtnh.transport.TransportClassLoader;
import com.controllergtnh.transport.TransportException;
import com.controllergtnh.triton.TritonBackend;
import com.controllergtnh.triton.TritonProtocol;

/**
 * Hands the input handler a real controller when there is one.
 *
 * <p>
 * The transport lives in a nested jar (docs/DECISIONS.md 十七/十八), so this class is where the
 * loader, the transport and the protocol meet. It keeps two things quiet on purpose: a build
 * without a transport, and a Puck whose extra collections belong to empty slots. Both are normal,
 * neither should spam a player's log, and both should recover on their own when a controller is
 * plugged in later -- the input handler retries every few seconds.
 */
public final class TransportBackendProvider implements BackendProvider {

    private TransportClassLoader loader;
    private HidLink link;
    private boolean reportedFailure;
    /**
     * Set once the transport itself cannot be prepared. A broken build does not fix itself by
     * being asked again, and retrying would unpack the nested jars into a fresh temp directory on
     * every attempt; a missing controller stays retryable, this does not.
     */
    private boolean transportUnavailable;

    @Override
    public DeviceBackend create() {
        if (transportUnavailable) {
            return null;
        }
        if (link == null && !openTransport()) {
            transportUnavailable = true;
            return null;
        }
        List<HidLink.Target> candidates;
        try {
            candidates = link.enumerate(TritonProtocol.VID);
        } catch (Exception e) {
            CommonProxy.log.warn("Controller enumeration failed: " + e);
            return null;
        }
        // hidapi reports one entry per HID collection, and a device can have several of them
        // behind a single hidraw node. Opening the same node twice in one process corrupts hidapi's
        // heap -- measured on Linux as "free(): invalid size" and a core dump -- so candidates are
        // de-duplicated by path before anything is opened.
        Set<String> opened = new HashSet<String>();
        for (HidLink.Target target : candidates) {
            if (!opened.add(target.path)) {
                continue;
            }
            TritonBackend backend = new TritonBackend(link, target, TritonBackend.SYSTEM_CLOCK);
            if (backend.open()) {
                CommonProxy.log.info("Controller in use: " + target);
                return backend;
            }
            // An empty Puck slot rejects the lizard-mode write with gle=31; anything else
            // non-Triton under this vendor lands here too. Keep looking.
        }
        return null;
    }

    private boolean openTransport() {
        try {
            loader = TransportClassLoader.openHid4Java(getClass().getClassLoader());
            link = loader.factory()
                .create();
        } catch (TransportException e) {
            if (!reportedFailure) {
                reportedFailure = true;
                CommonProxy.log.error("Controller transport unavailable: " + e.getMessage());
            }
            return false;
        } catch (Throwable t) {
            if (!reportedFailure) {
                reportedFailure = true;
                CommonProxy.log.error("Controller transport failed to start", t);
            }
            return false;
        }
        if (link == null) {
            return false;
        }
        CommonProxy.log.info(
            "Transport ready: " + link.name()
                + (loader.parentProvidesJna() ? " (binding to the JNA already on the classpath)"
                    : " (using the bundled JNA)"));
        return true;
    }
}
