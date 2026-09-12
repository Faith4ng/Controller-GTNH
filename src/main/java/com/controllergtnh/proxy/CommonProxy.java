package com.controllergtnh.proxy;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.controllergtnh.config.ControllerSettings;

import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;

/**
 * Server-side (and shared) half of the mod. A controller is a client device: on a dedicated
 * server this proxy loads the config, logs, and registers nothing. Keeping the client
 * imports out of this class is what lets a server load the jar at all.
 */
public class CommonProxy {

    public static final Logger log = LogManager.getLogger("ControllerGTNH");

    public ControllerSettings settings;

    public void preInit(FMLPreInitializationEvent event) {
        settings = new ControllerSettings(event.getSuggestedConfigurationFile());
        settings.load();
        log.info("Controller GTNH " + com.controllergtnh.Tags.VERSION + " ready");
        if (!settings.enabled) {
            log.info("Disabled by config, no backend will be opened.");
        }
    }

    public void init(FMLInitializationEvent event) {
        // nothing on the server
    }
}
