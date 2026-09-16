package com.controllergtnh.client.menu;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiScreen;

import com.controllergtnh.api.ControllerState;

/** Displays the controller layout and the latest raw input snapshot. */
public final class ControllerLayoutScreen extends GuiScreen implements RawInputSink {

    private final GuiScreen parent;
    private final HoldToExit exitHold = new HoldToExit(3000L);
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
            LayoutIconButton button = new LayoutIconButton(i, hit, showsMissingMapping(hit), panelX(), panelY());
            iconButtons.add(button);
            buttonList.add(button);
        }
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();

        int panelX = panelX();
        int panelY = panelY();
        MenuAtlas.drawPanel(panelX, panelY);
        MenuAtlas.drawKeyShadows(panelX, panelY);
        drawShoulderHighlight(panelX, panelY);
        for (int i = 0; i < iconButtons.size(); i++) {
            iconButtons.get(i)
                .setRawButtons(rawButtons);
        }

        drawCenteredString(fontRendererObj, MenuText.LAYOUT_TITLE, width / 2, 12, 0xFFFFFF);
        drawCenteredString(fontRendererObj, MenuText.LAYOUT_DESCRIPTION, width / 2, 27, 0xD0D0D0);
        super.drawScreen(mouseX, mouseY, partialTicks);
        // After super.drawScreen, so the icon buttons cannot cover the live input drawn on top of them.
        drawLiveInput(panelX, panelY);
        drawLegendLabels(panelX, panelY);
        drawExitRing();
        // Last, so nothing the buttons just drew can cover it.
        drawTooltip(mouseX, mouseY);
    }

    private void drawExitRing() {
        int centerX = width / 2;
        int centerY = height - LayoutGeometry.EXIT_RING_CENTER_Y_FROM_BOTTOM;
        int filled = Math.round(exitHold.progress(System.currentTimeMillis()) * LayoutGeometry.EXIT_RING_TICKS);
        int tickSize = LayoutGeometry.EXIT_RING_TICK_SIZE;
        double step = Math.PI * 2.0 / LayoutGeometry.EXIT_RING_TICKS;
        for (int i = 0; i < LayoutGeometry.EXIT_RING_TICKS; i++) {
            double angle = -Math.PI / 2.0 + i * step;
            int tickX = centerX + (int) Math.round(Math.cos(angle) * LayoutGeometry.EXIT_RING_RADIUS);
            int tickY = centerY + (int) Math.round(Math.sin(angle) * LayoutGeometry.EXIT_RING_RADIUS);
            int color = i < filled ? 0xFFE6B84C : 0xFF111418;
            Gui.drawRect(
                tickX - tickSize / 2,
                tickY - tickSize / 2,
                tickX - tickSize / 2 + tickSize,
                tickY - tickSize / 2 + tickSize,
                color);
        }
        drawCenteredString(fontRendererObj, "B", centerX, centerY - fontRendererObj.FONT_HEIGHT / 2, 0xFFFFFFFF);
        drawCenteredString(
            fontRendererObj,
            MenuText.LAYOUT_EXIT_HINT,
            centerX,
            centerY + LayoutGeometry.EXIT_RING_RADIUS + LayoutGeometry.EXIT_RING_HINT_GAP,
            0xD0D0D0);
    }

    /** Draws the moving parts of the layout: the trigger wings and the two stick caps. */
    private void drawLiveInput(int panelX, int panelY) {
        int pixelSize = LayoutGeometry.PIXEL_SIZE;
        MenuAtlas.drawTriggerWing(
            PhysicalAxis.TRIGGER_LEFT,
            rawState.triggerLeft,
            panelX + LayoutGeometry.TRIGGER_LEFT_X * pixelSize,
            panelY + LayoutGeometry.TRIGGER_Y * pixelSize,
            LayoutGeometry.TRIGGER_W * pixelSize,
            LayoutGeometry.TRIGGER_H * pixelSize);
        MenuAtlas.drawTriggerWing(
            PhysicalAxis.TRIGGER_RIGHT,
            rawState.triggerRight,
            panelX + LayoutGeometry.TRIGGER_RIGHT_X * pixelSize,
            panelY + LayoutGeometry.TRIGGER_Y * pixelSize,
            LayoutGeometry.TRIGGER_W * pixelSize,
            LayoutGeometry.TRIGGER_H * pixelSize);
        int stickSize = LayoutGeometry.STICK_BOX * pixelSize;
        MenuAtlas.drawStickCap(
            rawState.stickLeftX,
            rawState.stickLeftY,
            isDown(PhysicalButton.STICK_LEFT_PRESS),
            panelX + LayoutGeometry.STICK_LEFT_ANCHOR_X * pixelSize,
            panelY + LayoutGeometry.STICK_LEFT_ANCHOR_Y * pixelSize,
            stickSize);
        MenuAtlas.drawStickCap(
            rawState.stickRightX,
            rawState.stickRightY,
            isDown(PhysicalButton.STICK_RIGHT_PRESS),
            panelX + LayoutGeometry.STICK_RIGHT_ANCHOR_X * pixelSize,
            panelY + LayoutGeometry.STICK_RIGHT_ANCHOR_Y * pixelSize,
            stickSize);
    }

    private void drawShoulderHighlight(int panelX, int panelY) {
        int pixelSize = LayoutGeometry.PIXEL_SIZE;
        for (int row = 0; row < LayoutGeometry.MAP_H; row++) {
            String mapRow = LayoutGeometry.PANEL_MAP[row];
            for (int column = 0; column < LayoutGeometry.MAP_W; column++) {
                if (mapRow.charAt(column) != 'g') {
                    continue;
                }
                PhysicalButton shoulder = column < LayoutGeometry.MAP_W / 2 ? PhysicalButton.L1 : PhysicalButton.R1;
                if (isDown(shoulder)) {
                    Gui.drawRect(
                        panelX + column * pixelSize,
                        panelY + row * pixelSize,
                        panelX + (column + 1) * pixelSize,
                        panelY + (row + 1) * pixelSize,
                        0xFFE6B84C);
                }
            }
        }
    }

    private void drawLegendLabels(int panelX, int panelY) {
        int pixelSize = LayoutGeometry.PIXEL_SIZE;
        for (int i = 0; i < LayoutGeometry.HITS.length; i++) {
            LayoutGeometry.Hit hit = LayoutGeometry.HITS[i];
            if (!LayoutGeometry.isOutsideBody(hit) || hit.button == PhysicalButton.CLICK_LEFT_TRIG
                || hit.button == PhysicalButton.CLICK_RIGHT_TRIG) {
                continue;
            }
            String label = hit.button.label;
            int labelX = panelX + hit.x * pixelSize
                + (hit.w * pixelSize - Minecraft.getMinecraft().fontRenderer.getStringWidth(label)) / 2;
            int labelY = panelY + hit.y * pixelSize + 2;
            Minecraft.getMinecraft().fontRenderer.drawString(label, labelX, labelY, 0xFFFFFFFF);
        }

        drawCenteredWingLabel(panelX, panelY, LayoutGeometry.TRIGGER_LEFT_X, "TL");
        drawCenteredWingLabel(panelX, panelY, LayoutGeometry.TRIGGER_RIGHT_X, "TR");
    }

    private void drawCenteredWingLabel(int panelX, int panelY, int wingX, String label) {
        int pixelSize = LayoutGeometry.PIXEL_SIZE;
        int x = panelX + wingX * pixelSize;
        int labelX = x
            + (LayoutGeometry.TRIGGER_W * pixelSize - Minecraft.getMinecraft().fontRenderer.getStringWidth(label)) / 2;
        int labelY = panelY + LayoutGeometry.TRIGGER_Y * pixelSize
            - Minecraft.getMinecraft().fontRenderer.FONT_HEIGHT
            - 1;
        Minecraft.getMinecraft().fontRenderer.drawString(label, labelX, labelY, 0xFFFFFFFF);
    }

    /**
     * The panel origin in GUI space. The icon buttons are real GuiButtons drawn by
     * super.drawScreen, so they need this offset added to their texture-space hit rectangles.
     */
    private int panelX() {
        return width / 2 - (LayoutGeometry.CONTENT_LEFT + LayoutGeometry.CONTENT_RIGHT) * LayoutGeometry.PIXEL_SIZE / 2;
    }

    private int panelY() {
        return height / 2 - LayoutGeometry.PANEL_H / 2;
    }

    /**
     * Steam is a system key rather than a rebindable input, so its icon carries no missing-mapping warning: the
     * marker would sit on top of the mark and hide its right-hand arc.
     */
    private static boolean showsMissingMapping(LayoutGeometry.Hit hit) {
        return !hit.button.mapped && hit.button != PhysicalButton.STEAM;
    }

    private void drawTooltip(int mouseX, int mouseY) {
        for (int i = 0; i < iconButtons.size(); i++) {
            LayoutIconButton button = iconButtons.get(i);
            if (button.contains(mouseX, mouseY)) {
                String status = LayoutGeometry.HITS[i].button.mapped ? MenuText.MAPPED : MenuText.UNUSED;
                func_146283_a(
                    Collections.singletonList(LayoutGeometry.HITS[i].button.label + " - " + status),
                    mouseX + 12,
                    mouseY + 12);
                return;
            }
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
        if (exitHold.update((buttons & PhysicalButton.B.bit) != 0, System.currentTimeMillis())) {
            Minecraft.getMinecraft()
                .displayGuiScreen(parent);
        }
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

}
