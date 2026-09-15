package com.controllergtnh.client.focus;

/** Immutable rectangle value used by pure geometry helpers and tests. */
public final class UiRect {

    public final float x;
    public final float y;
    public final float width;
    public final float height;

    public UiRect(float x, float y, float width, float height) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
    }
}
