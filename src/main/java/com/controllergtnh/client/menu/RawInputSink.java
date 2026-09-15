package com.controllergtnh.client.menu;

import com.controllergtnh.api.ControllerState;

/** Receives the controller frame before normal world and key-binding sampling. */
public interface RawInputSink {

    void acceptRawButtons(int buttons, int previousButtons);

    void acceptRawAxes(ControllerState state);

    boolean capturesRawInput();
}
