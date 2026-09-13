package com.controllergtnh.api;

/**
 * What a transport jar hands back to the game layer.
 *
 * <p>
 * This interface lives in the mod jar, never inside a transport jar, because it is the seam
 * that keeps the two class loaders talking about the same types. A nested jar implements
 * <i>this</i> copy of the interface (its loader delegates {@code com.controllergtnh.api.*} to
 * the parent), so a {@link HidLink} produced out there is still a {@code HidLink} in here.
 *
 * <p>
 * Implementations must be reachable through a public no-argument constructor so the loader
 * can instantiate them reflectively without knowing any implementation detail.
 */
public interface HidLinkFactory {

    /**
     * @return a link for the current platform, or null when this machine has nothing usable
     */
    HidLink create();

    /** Short label for logs, e.g. {@code "hid4java"}. */
    String transportName();
}
