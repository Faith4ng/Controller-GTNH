package com.controllergtnh.client.focus;

/** A focusable GUI object, with behaviour supplied by the adapter that understands it. */
public interface UiNode {

    float x();

    float y();

    float width();

    float height();

    default float centreX() {
        return x() + width() / 2f;
    }

    default float centreY() {
        return y() + height() / 2f;
    }

    UiRole role();

    boolean focusable();

    boolean snappable();

    /** @return true when this press was consumed and must not also be injected into the screen */
    boolean activate(UiAction action);

    UiAdjust adjust(int units);

    UiReveal reveal(int step);

    /** Rows this node can reveal as one page, or 0 when it is not a scrollable list. */
    default int pageSize() {
        return 0;
    }

    /**
     * Stable grouping token for region jumps. Rows return their list, slots their container, and
     * independent screen controls return {@code null} for the default controls region.
     */
    default Object region() {
        return null;
    }

    /** The former owner token, used only for continuity and never as an operation-dispatch key. */
    Object identity();
}
