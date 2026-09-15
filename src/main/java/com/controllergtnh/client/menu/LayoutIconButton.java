package com.controllergtnh.client.menu;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiButton;

/** A focusable layout control that renders one physical controller input icon. */
public final class LayoutIconButton extends GuiButton {

    private final PhysicalButton button;
    private final boolean missingMapping;
    private int rawButtons;

    public LayoutIconButton(int id, LayoutGeometry.Hit hit, boolean missingMapping) {
        super(
            id,
            hit.x * LayoutGeometry.SCALE,
            hit.y * LayoutGeometry.SCALE,
            hit.w * LayoutGeometry.SCALE,
            hit.h * LayoutGeometry.SCALE,
            "");
        this.button = hit.button;
        this.missingMapping = missingMapping;
        this.visible = true;
        this.enabled = true;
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
        boolean hovered = enabled && contains(mouseX, mouseY);
        boolean pressed = (rawButtons & button.bit) != 0;
        MenuAtlas.State state = pressed ? MenuAtlas.State.ACTIVE
            : (hovered ? MenuAtlas.State.HOVERED : MenuAtlas.State.NORMAL);
        MenuAtlas.drawIcon(button, state, xPosition, yPosition);
        if (missingMapping) {
            MenuAtlas.drawMissingMappingMark(xPosition + width - 4, yPosition);
        }
    }

    @Override
    public boolean mousePressed(Minecraft minecraft, int mouseX, int mouseY) {
        // Phase 1 deliberately has no mapping action; returning the normal hit result keeps focus
        // navigation and the standard GuiScreen click path intact for the later interaction phase.
        return super.mousePressed(minecraft, mouseX, mouseY);
    }
}
