package com.controllergtnh.config;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.GuiScreen;
import net.minecraftforge.common.config.ConfigElement;
import net.minecraftforge.common.config.Configuration;

import com.controllergtnh.ControllerMod;

import cpw.mods.fml.client.config.GuiConfig;
import cpw.mods.fml.client.config.IConfigElement;

/**
 * The screen behind the mod list's Config button.
 *
 * <p>
 * Every category is listed, including the debug ones: this is a mod for people who are willing to
 * read a config file, and hiding options behind a hand-edited file would be worse than showing them.
 * Changes apply as soon as Done is pressed -- {@code ControllerSettings.load()} is re-run on the
 * resulting event -- and the escape key leaves everything untouched.
 */
public class ControllerConfigGui extends GuiConfig {

    public ControllerConfigGui(GuiScreen parent) {
        super(parent, elements(), ControllerMod.MODID, false, false, "Controller GTNH");
    }

    private static List<IConfigElement> elements() {
        List<IConfigElement> list = new ArrayList<IConfigElement>();
        Configuration cfg = ControllerSettings.sharedConfiguration();
        if (cfg == null) {
            return list;
        }
        for (String name : cfg.getCategoryNames()) {
            if (name != null) {
                list.add(new ConfigElement(cfg.getCategory(name)));
            }
        }
        return list;
    }
}
