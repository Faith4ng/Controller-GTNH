package com.controllergtnh;

import com.controllergtnh.proxy.CommonProxy;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.SidedProxy;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.common.event.FMLPreInitializationEvent;

/**
 * Controller support for Minecraft 1.7.10, primary target the Valve Steam Controller 2026
 * (Triton) over raw HID with no Steam in the loop.
 *
 * <p>
 * The mod is deliberately thin. Everything that decides what a controller <i>means</i>
 * lives behind {@link com.controllergtnh.api.DeviceBackend}, and everything that talks to
 * Minecraft lives in the client proxy. This class only wires lifecycle and logging, so a
 * dedicated server loads it without pulling a single client class.
 */
@Mod(
    modid = ControllerMod.MODID,
    name = ControllerMod.NAME,
    version = Tags.VERSION,
    acceptedMinecraftVersions = "[1.7.10]",
    // Without this Forge greys out the mod list's Config button and the only way in is the file.
    guiFactory = "com.controllergtnh.config.ControllerGuiFactory")
public class ControllerMod {

    public static final String MODID = "controllergtnh";
    public static final String NAME = "Controller GTNH";

    @Mod.Instance(MODID)
    public static ControllerMod instance;

    @SidedProxy(
        clientSide = "com.controllergtnh.proxy.ClientProxy",
        serverSide = "com.controllergtnh.proxy.CommonProxy")
    public static CommonProxy proxy;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        proxy.preInit(event);
    }

    @Mod.EventHandler
    public void init(FMLInitializationEvent event) {
        proxy.init(event);
    }
}
