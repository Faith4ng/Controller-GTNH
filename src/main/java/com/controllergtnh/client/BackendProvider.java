package com.controllergtnh.client;

import com.controllergtnh.api.DeviceBackend;

/**
 * Makes a backend, or returns null when nothing is connected.
 *
 * <p>
 * Kept as an interface so the game-side code has no compile-time dependency on a
 * transport. That matters more than it looks: the Panama/FFM path cannot be compiled into
 * the Java 8 source set at all, so whatever reaches the device has to arrive behind this
 * seam (docs/DECISIONS.md D5, docs/EXPERIMENTS.md E4).
 */
public interface BackendProvider {

    DeviceBackend create();
}
