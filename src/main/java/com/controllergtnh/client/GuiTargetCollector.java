package com.controllergtnh.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.ControllerGtnhGuiBridge;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiSlot;
import net.minecraft.client.gui.inventory.ControllerGtnhContainerBridge;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.inventory.Slot;

import cpw.mods.fml.client.GuiScrollingList;

final class GuiTargetCollector {

    /** Everything the focus can land on in the current screen, rebuilt every tick. */
    private final List<GuiFocus.Target> targets = new ArrayList<GuiFocus.Target>();

    /** Reused while reflecting controls out of list entries; allocating this per row would be per-tick churn. */
    private final List<GuiButton> listEntryButtons = new ArrayList<GuiButton>();

    /** Reflection denial is permanent, but useful to report only once. */
    private boolean reportedEntryButtonsUnavailable;

    /**
     * Collects everything on this screen the focus can land on.
     *
     * <p>
     * Rebuilt every tick rather than cached: the creative item list rebuilds its slots as the view
     * scrolls, the item the player is holding changes what the slots contain, and a screen can add
     * or remove buttons while it is open. A stale list is a focus that lands on something invisible.
     */
    void rebuild(GuiScreen gui) {
        targets.clear();
        List<GuiButton> buttons = ControllerGtnhGuiBridge.buttons(gui);
        if (buttons != null) {
            for (int i = 0; i < buttons.size(); i++) {
                GuiButton button = buttons.get(i);
                if (button != null && button.visible && button.enabled) {
                    targets.add(
                        new GuiFocus.Target(button.xPosition, button.yPosition, button.width, button.height, button));
                }
            }
        }
        if (gui instanceof GuiContainer) {
            GuiContainer container = (GuiContainer) gui;
            int left = ControllerGtnhContainerBridge.left(container);
            int top = ControllerGtnhContainerBridge.top(container);
            List<?> slots = container.inventorySlots.inventorySlots;
            for (int i = 0; i < slots.size(); i++) {
                Object entry = slots.get(i);
                if (entry instanceof Slot) {
                    Slot slot = (Slot) entry;
                    targets.add(
                        new GuiFocus.Target(left + slot.xDisplayPosition, top + slot.yDisplayPosition, 16f, 16f, slot));
                }
            }
        }
        // Scrolling lists are the third kind of thing a pad has to reach, and the easiest to forget:
        // a world in the world list is not a button and not a slot, so without this the only reachable
        // controls on that screen are the buttons underneath it -- and there is no way into a world.
        List<GuiSlot> lists = ControllerGtnhGuiBridge.slotLists(gui);
        for (int l = 0; l < lists.size(); l++) {
            GuiSlot list = lists.get(l);
            int count = ControllerGtnhGuiBridge.entryCount(list);
            for (int i = 0; i < count; i++) {
                int centreY = ControllerGtnhGuiBridge.entryCentreY(list, i);
                if (centreY < list.top || centreY > list.bottom) {
                    continue; // scrolled out of view: there is nothing on screen to point at
                }
                listEntryButtons.clear();
                if (ControllerGtnhGuiBridge.addEntryButtons(list, i, listEntryButtons)) {
                    for (int b = 0; b < listEntryButtons.size(); b++) {
                        GuiButton button = listEntryButtons.get(b);
                        // Keep the list as owner: these private entry buttons are clicked through the
                        // GuiListExtended dispatch path, not through GuiScreen.buttonList.
                        targets.add(
                            new GuiFocus.Target(button.xPosition, button.yPosition, button.width, button.height, list));
                    }
                    continue;
                }
                if (ControllerGtnhGuiBridge.entryButtonsBroken() && !reportedEntryButtonsUnavailable) {
                    reportedEntryButtonsUnavailable = true;
                    com.controllergtnh.proxy.CommonProxy.log
                        .warn("List-entry controls could not be read; controller focus will use whole rows instead.");
                }
                int targetLeft = ControllerGtnhGuiBridge.entryTargetLeft(list, i);
                int targetWidth = ControllerGtnhGuiBridge.entryTargetWidth(list, i);
                int targetHeight = ControllerGtnhGuiBridge.entryTargetHeight(list, i);
                float entryTop = centreY - list.slotHeight / 2f;
                targets.add(new GuiFocus.Target(targetLeft, entryTop, targetWidth, targetHeight, list));
            }
        }
        if (ControllerGtnhGuiBridge.forgeListsReadable()) {
            // Forge's own lists (the mod list, the in-game mod options) are GuiScrollingList, and that is
            // not a GuiSlot: without this their entries are not targets at all, and a screen whose
            // buttons only appear once something is selected -- the Config button on the mod list --
            // cannot be reached no matter where the focus goes.
            List<GuiScrollingList> scrolling = ControllerGtnhGuiBridge.scrollingLists(gui);
            for (int l = 0; l < scrolling.size(); l++) {
                GuiScrollingList list = scrolling.get(l);
                int count = ControllerGtnhGuiBridge.forgeEntryCount(list);
                int left = ControllerGtnhGuiBridge.forgeLeft(list);
                int height = ControllerGtnhGuiBridge.forgeSlotHeight(list);
                int right = left;
                for (int i = 0; i < count; i++) {
                    int entryTop = ControllerGtnhGuiBridge.forgeEntryTop(list, i);
                    if (entryTop < 0) {
                        continue; // scrolled out of view: there is nothing on screen to point at
                    }
                    if (right <= left) {
                        // Once is enough: every entry spans the same columns.
                        right = ControllerGtnhGuiBridge.forgeEntryRight(list, entryTop + height / 2, left);
                    }
                    targets.add(new GuiFocus.Target(left, entryTop, right - left, height, list));
                }
            }
        }
    }

    List<GuiFocus.Target> targets() {
        return targets;
    }

    void clear() {
        targets.clear();
    }
}
