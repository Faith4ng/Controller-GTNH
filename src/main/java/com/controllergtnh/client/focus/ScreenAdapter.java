package com.controllergtnh.client.focus;

/** Adapts one family of screens or controls without exposing platform types to focus algorithms. */
public interface ScreenAdapter {

    boolean supports(Object screen);

    /** Enumerates nodes for the tick-time focus pass. */
    void collect(Object screen, UiNodeSink out);

    /** Visits rectangles for the render-frame snap pass. */
    void visitSnapCandidates(Object screen, RectSink out);

    /** Screen-level end-of-content hook. Only creative inventory currently implements it. */
    default boolean revealScreen(Object screen, int step) {
        return false;
    }
}
