package com.controllergtnh.client;

import com.controllergtnh.client.focus.UiAction;
import com.controllergtnh.client.focus.UiAdjust;
import com.controllergtnh.client.focus.UiNode;
import com.controllergtnh.client.focus.UiReveal;
import com.controllergtnh.client.focus.UiRole;

/** Mechanical test replacement for the rectangle value removed from {@link GuiFocus}. */
final class Target implements UiNode {

    private final float x;
    private final float y;
    private final float width;
    private final float height;
    private final Object identity;

    Target(float x, float y, float width, float height, Object identity) {
        this.x = x;
        this.y = y;
        this.width = width;
        this.height = height;
        this.identity = identity;
    }

    @Override
    public float x() {
        return x;
    }

    @Override
    public float y() {
        return y;
    }

    @Override
    public float width() {
        return width;
    }

    @Override
    public float height() {
        return height;
    }

    @Override
    public UiRole role() {
        return UiRole.CONTROL;
    }

    @Override
    public boolean focusable() {
        return true;
    }

    @Override
    public boolean snappable() {
        return true;
    }

    @Override
    public boolean activate(UiAction action) {
        return false;
    }

    @Override
    public UiAdjust adjust(int units) {
        return UiAdjust.UNSUPPORTED;
    }

    @Override
    public UiReveal reveal(int step) {
        return UiReveal.UNSUPPORTED;
    }

    @Override
    public Object identity() {
        return identity;
    }
}
