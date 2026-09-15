package com.controllergtnh.client.menu;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;

import com.controllergtnh.api.ControllerState;

/** Displays the controller layout and the latest raw input snapshot. */
public final class ControllerLayoutScreen extends GuiScreen implements RawInputSink {

    private static final int BACK_BUTTON = -22028;

    /* The inputs the current hardcoded mapping reads; the binding screens replace this lookup. */
    private static final PhysicalButton[] CURRENTLY_MAPPED_INPUTS = { PhysicalButton.A, PhysicalButton.X,
        PhysicalButton.R1, PhysicalButton.Y, PhysicalButton.STICK_LEFT_PRESS };

    private final GuiScreen parent;
    private final List<LayoutIconButton> iconButtons = new ArrayList<LayoutIconButton>();
    private int rawButtons;
    private int previousButtons;
    private ControllerState rawState = ControllerState.EMPTY;

    public ControllerLayoutScreen(GuiScreen parent) {
        this.parent = parent;
    }

    @Override
    public void initGui() {
        iconButtons.clear();
        for (int i = 0; i < LayoutGeometry.HITS.length; i++) {
            LayoutGeometry.Hit hit = LayoutGeometry.HITS[i];
            LayoutIconButton button = new LayoutIconButton(i, hit, !isMapped(hit.button));
            iconButtons.add(button);
            buttonList.add(button);
        }
        buttonList.add(new GuiButton(BACK_BUTTON, width / 2 - 50, height - 32, 100, 20, MenuText.BACK));
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();

        int panelX = width / 2 - LayoutGeometry.PANEL_W / 2;
        int panelY = height / 2 - 85;
        MenuAtlas.drawPanel(panelX, panelY);
        MenuAtlas.drawTriggerBar(
            PhysicalAxis.TRIGGER_LEFT,
            rawState.triggerLeft,
            panelX + LayoutGeometry.TRIGGER_LEFT_ANCHOR_X * LayoutGeometry.SCALE,
            panelY + LayoutGeometry.TRIGGER_LEFT_ANCHOR_Y * LayoutGeometry.SCALE);
        MenuAtlas.drawTriggerBar(
            PhysicalAxis.TRIGGER_RIGHT,
            rawState.triggerRight,
            panelX + LayoutGeometry.TRIGGER_RIGHT_ANCHOR_X * LayoutGeometry.SCALE,
            panelY + LayoutGeometry.TRIGGER_RIGHT_ANCHOR_Y * LayoutGeometry.SCALE);
        MenuAtlas.drawStickCap(
            true,
            rawState.stickLeftX,
            rawState.stickLeftY,
            isDown(PhysicalButton.STICK_LEFT_PRESS),
            panelX + LayoutGeometry.STICK_LEFT_ANCHOR_X * LayoutGeometry.SCALE,
            panelY + LayoutGeometry.STICK_LEFT_ANCHOR_Y * LayoutGeometry.SCALE);
        MenuAtlas.drawStickCap(
            false,
            rawState.stickRightX,
            rawState.stickRightY,
            isDown(PhysicalButton.STICK_RIGHT_PRESS),
            panelX + LayoutGeometry.STICK_RIGHT_ANCHOR_X * LayoutGeometry.SCALE,
            panelY + LayoutGeometry.STICK_RIGHT_ANCHOR_Y * LayoutGeometry.SCALE);

        for (int i = 0; i < iconButtons.size(); i++) {
            iconButtons.get(i)
                .setRawButtons(rawButtons);
        }

        drawCenteredString(fontRendererObj, MenuText.LAYOUT_TITLE, width / 2, 12, 0xFFFFFF);
        drawCenteredString(fontRendererObj, MenuText.LAYOUT_DESCRIPTION, width / 2, 27, 0xD0D0D0);
        super.drawScreen(mouseX, mouseY, partialTicks);
        // Last, so the icons the buttons just drew cannot cover it.
        drawTooltip(mouseX, mouseY);
    }

    private void drawTooltip(int mouseX, int mouseY) {
        for (int i = 0; i < iconButtons.size(); i++) {
            LayoutIconButton button = iconButtons.get(i);
            if (button.contains(mouseX, mouseY)) {
                String status = isMapped(LayoutGeometry.HITS[i].button) ? MenuText.MAPPED : MenuText.UNUSED;
                func_146283_a(
                    Collections.singletonList(LayoutGeometry.HITS[i].button.label + " - " + status),
                    mouseX + 12,
                    mouseY + 12);
                return;
            }
        }
    }

    @Override
    protected void actionPerformed(GuiButton button) {
        if (button.id == BACK_BUTTON && button.enabled) {
            Minecraft.getMinecraft()
                .displayGuiScreen(parent);
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) {
        if (keyCode == 1) {
            Minecraft.getMinecraft()
                .displayGuiScreen(parent);
            return;
        }
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public void acceptRawButtons(int buttons, int previousButtons) {
        this.rawButtons = buttons;
        this.previousButtons = previousButtons;
    }

    @Override
    public void acceptRawAxes(ControllerState state) {
        this.rawState = state == null ? ControllerState.EMPTY : state;
    }

    @Override
    public boolean capturesRawInput() {
        return true;
    }

    private boolean isDown(PhysicalButton button) {
        return (rawButtons & button.bit) != 0;
    }

    private static boolean isMapped(PhysicalButton button) {
        for (int i = 0; i < CURRENTLY_MAPPED_INPUTS.length; i++) {
            if (CURRENTLY_MAPPED_INPUTS[i] == button) {
                return true;
            }
        }
        return false;
    }
}
