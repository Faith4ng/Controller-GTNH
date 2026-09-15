package com.controllergtnh.client.focus;

/** Complete context for one mouse-button press offered to a focused node. */
public final class UiAction {

    public final Object screen;
    public final int guiX;
    public final int guiY;
    public final int button;
    public final long elapsedMs;
    public final boolean doubleClick;

    public UiAction(Object screen, int guiX, int guiY, int button, long elapsedMs, boolean doubleClick) {
        this.screen = screen;
        this.guiX = guiX;
        this.guiY = guiY;
        this.button = button;
        this.elapsedMs = elapsedMs;
        this.doubleClick = doubleClick;
    }
}
