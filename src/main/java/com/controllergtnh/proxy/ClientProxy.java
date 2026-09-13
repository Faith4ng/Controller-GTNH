package com.controllergtnh.proxy;

import com.controllergtnh.api.DeviceBackend;
import com.controllergtnh.client.BackendProvider;
import com.controllergtnh.client.ControllerInputHandler;
import com.controllergtnh.client.DevSignalBackend;
import com.controllergtnh.client.TransportBackendProvider;

import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.event.FMLInitializationEvent;

/**
 * Client half: registers the tick handler that drives a controller.
 *
 * <p>
 * The transport arrives through a nested jar behind {@link BackendProvider} (docs/DECISIONS.md
 * 十七/十八): the Panama/FFM backend cannot be compiled into this jar at all, and the hid4java
 * fallback carries a JNA that must neither be relocated nor duplicated. A transport that fails to
 * load is reported once and then behaves exactly like "no controller", so the mod stays harmless
 * on machines that have none.
 */
public class ClientProxy extends CommonProxy {

    @Override
    public void init(FMLInitializationEvent event) {
        BackendProvider provider;
        if (settings.devFakeBackend) {
            provider = new BackendProvider() {

                @Override
                public DeviceBackend create() {
                    return new DevSignalBackend();
                }
            };
            log.info("Using the scripted dev backend; no controller will be opened.");
        } else {
            provider = new TransportBackendProvider();
        }
        FMLCommonHandler.instance()
            .bus()
            .register(new ControllerInputHandler(settings, provider));
        log.info("Controller input handler registered");
    }
}
