package com.controllergtnh.client;

import com.controllergtnh.client.focus.UiNode;

/**
 * The distance arithmetic every focus rule measures with.
 *
 * <p>
 * A rule asks how far a node lies ahead along the pressed direction and how far off-axis it sits,
 * then decides. Defining that here keeps every strategy free of screen state and directly testable
 * with fake nodes.
 */
final class FocusGeometry {

    static final int LEFT = 0;
    static final int RIGHT = 1;
    static final int UP = 2;
    static final int DOWN = 3;

    /** Nodes whose centres are within this many pixels vertically count as the same row. */
    static final float ROW_TOLERANCE = 10f;

    private FocusGeometry() {}

    /** Whether a node occupies any of the focused rectangle's horizontal span. */
    static boolean overlapsHorizontally(UiNode node, float sourceLeft, float sourceRight) {
        return node.x() <= sourceRight && node.x() + node.width() >= sourceLeft;
    }

    /** Distance along the pressed direction; negative means the node lies behind the focus. */
    static float forward(UiNode node, float fromX, float fromY, int direction) {
        switch (direction) {
            case LEFT:
                return fromX - node.centreX();
            case RIGHT:
                return node.centreX() - fromX;
            case UP:
                return fromY - node.centreY();
            default:
                return node.centreY() - fromY;
        }
    }

    /** Signed distance across the pressed direction, i.e. how far off-axis the node sits. */
    static float sideways(UiNode node, float fromX, float fromY, int direction) {
        switch (direction) {
            case LEFT:
            case RIGHT:
                return node.centreY() - fromY;
            default:
                return node.centreX() - fromX;
        }
    }
}
