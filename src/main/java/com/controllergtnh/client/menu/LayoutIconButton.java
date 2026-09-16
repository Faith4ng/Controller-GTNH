package com.controllergtnh.client.menu;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;

/** A non-focusable layout icon that renders one physical controller input. */
public final class LayoutIconButton extends GuiButton {

    private final PhysicalButton button;
    private final boolean missingMapping;
    private final int panelX;
    private final int panelY;
    private int rawButtons;

    public LayoutIconButton(int id, LayoutGeometry.Hit hit, boolean missingMapping, int panelX, int panelY) {
        super(
            id,
            panelX + hit.x * LayoutGeometry.PIXEL_SIZE,
            panelY + hit.y * LayoutGeometry.PIXEL_SIZE,
            hit.w * LayoutGeometry.PIXEL_SIZE,
            hit.h * LayoutGeometry.PIXEL_SIZE,
            "");
        this.button = hit.button;
        this.missingMapping = missingMapping;
        this.panelX = panelX;
        this.panelY = panelY;
        this.visible = true;
        // The icon is display, not a control. GuiFocusController only collects visible && enabled
        // GuiButtons, so layout icons cannot receive focus or an A activation.
        this.enabled = false;
    }

    /** Supplies the newest raw button bitmap used by the visual state only. */
    public void setRawButtons(int buttons) {
        this.rawButtons = buttons;
    }

    /** Returns whether the mouse is inside this button's GUI-space rectangle. */
    public boolean contains(int mouseX, int mouseY) {
        return mouseX >= xPosition && mouseY >= yPosition && mouseX < xPosition + width && mouseY < yPosition + height;
    }

    @Override
    public void drawButton(Minecraft minecraft, int mouseX, int mouseY) {
        if (!visible) {
            return;
        }
        boolean hovered = contains(mouseX, mouseY);
        boolean pressed = (rawButtons & button.bit) != 0;
        MenuAtlas.State state = pressed ? MenuAtlas.State.ACTIVE
            : (hovered ? MenuAtlas.State.HOVERED : MenuAtlas.State.NORMAL);
        MenuAtlas.drawIcon(button, state, xPosition, yPosition, width, height, panelX, panelY);
        if (missingMapping) {
            MenuAtlas.drawMissingMappingMark(missingMappingMarkX(), yPosition);
        }
    }

    /**
     * The unmapped marker sits inside the button's right edge by default. The Start and Select marks fill
     * their whole pill face, so for those two the marker steps just outside the pill rather than covering
     * part of the mark.
     */
    private int missingMappingMarkX() {
        if (button == PhysicalButton.START || button == PhysicalButton.SELECT) {
            return xPosition + width + 1;
        }
        return xPosition + width - 4;
    }

    @Override
    public boolean mousePressed(Minecraft minecraft, int mouseX, int mouseY) {
        // Phase 1 deliberately has no mapping action; returning the normal hit result keeps focus
        // navigation and the standard GuiScreen click path intact for the later interaction phase.
        return super.mousePressed(minecraft, mouseX, mouseY);
    }
}
