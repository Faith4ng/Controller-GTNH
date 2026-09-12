package com.controllergtnh.proxy;

import com.controllergtnh.api.DeviceBackend;
import com.controllergtnh.client.BackendProvider;
import com.controllergtnh.client.ControllerInputHandler;
import com.controllergtnh.client.DevSignalBackend;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.event.FMLInitializationEvent;

/**
 * Client half: registers the tick handler that drives a controller.
 *
 * <p>
 * The provider below is intentionally not the USB transport yet. Wiring hid4java (or the
 * nested Panama jar) into the shipped artifact is the same packaging question as relocation
 * and JNA conflicts, tracked in docs/EXPERIMENTS.md E4, so the transport arrives behind
 * {@link BackendProvider} once that is settled. Until then {@code debug.fakeBackend} proves
 * the whole Minecraft-side path with no hardware attached.
 */
public class ClientProxy extends CommonProxy {

    @Override
    public void init(FMLInitializationEvent event) {
        BackendProvider provider = new BackendProvider() {

            @Override
            public DeviceBackend create() {
                return settings.devFakeBackend ? new DevSignalBackend() : null;
            }
        };
        FMLCommonHandler.instance()
            .bus()
            .register(new ControllerInputHandler(settings, provider));
        log.info(
            "Controller input handler registered"
                + (settings.devFakeBackend ? " (fake backend)" : " (no transport wired yet)"));
    }
}
