package com.controllergtnh.proxy;

import net.minecraftforge.common.MinecraftForge;

import com.controllergtnh.ControllerMod;
import com.controllergtnh.api.DeviceBackend;
import com.controllergtnh.client.BackendProvider;
import com.controllergtnh.client.ControllerInputHandler;
import com.controllergtnh.client.DevSignalBackend;
import com.controllergtnh.client.TransportBackendProvider;
import com.controllergtnh.client.menu.MenuEntryInjector;

import cpw.mods.fml.client.event.ConfigChangedEvent;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.eventhandler.SubscribeEvent;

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

    /**
     * Kept so the config screen can hand the handler a different provider, and so its cached
     * transport survives a switch away and back.
     */
    private final TransportBackendProvider transportProvider = new TransportBackendProvider();

    private static final BackendProvider DEV_BACKEND = new BackendProvider() {

        @Override
        public DeviceBackend create() {
            return new DevSignalBackend();
        }
    };

    private ControllerInputHandler handler;

    @Override
    public void init(FMLInitializationEvent event) {
        handler = new ControllerInputHandler(settings, chooseProvider());
        FMLCommonHandler.instance()
            .bus()
            .register(handler);
        FMLCommonHandler.instance()
            .bus()
            .register(this);
        // Two buses, and a handler has to be on the one that carries its events. The tick events
        // live on FML's; GuiScreenEvent is a Forge event, and registering only on FML's is why the
        // cursor highlight silently never drew -- the listener existed, was annotated, and was never
        // called.
        MinecraftForge.EVENT_BUS.register(handler);
        MinecraftForge.EVENT_BUS.register(new MenuEntryInjector());
        log.info("Controller input handler registered");
    }

    private BackendProvider chooseProvider() {
        if (settings.devFakeBackend) {
            log.info("Using the scripted dev backend; no controller will be opened.");
            return DEV_BACKEND;
        }
        return transportProvider;
    }

    /**
     * Re-reads the settings after the config screen's Done button. The handler consults most options
     * on every tick, so they apply immediately; the provider is swapped too, so even the
     * fake-backend switch takes effect without a restart.
     */
    @SubscribeEvent
    public void onConfigChanged(ConfigChangedEvent.OnConfigChangedEvent event) {
        if (!ControllerMod.MODID.equals(event.modID)) {
            return;
        }
        settings.load();
        if (handler != null) {
            handler.useProvider(chooseProvider());
        }
        log.info("Settings reloaded from the config screen");
    }
}
