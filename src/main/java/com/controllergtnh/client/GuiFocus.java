package com.controllergtnh.client;

import java.util.List;

import com.controllergtnh.client.focus.UiNode;

/**
 * Decides where a nudge of the stick or the d-pad should move the focus next.
 *
 * <p>
 * Pure arithmetic over {@link UiNode} rectangles, with no Minecraft types. Node operations remain
 * polymorphic and are never selected from the opaque identity token.
 */
public final class GuiFocus {

    public static final int LEFT = FocusGeometry.LEFT;
    public static final int RIGHT = FocusGeometry.RIGHT;
    public static final int UP = FocusGeometry.UP;
    public static final int DOWN = FocusGeometry.DOWN;

    private GuiFocus() {}

    /**
     * Four-argument compatibility overload. When the source remains in the rebuilt list its width
     * is recovered from the node at the same centre, preserving wide-control overlap navigation.
     */
    public static UiNode next(List<? extends UiNode> targets, float fromX, float fromY, int direction) {
        float fromWidth = 0f;
        for (int i = 0; i < targets.size(); i++) {
            UiNode node = targets.get(i);
            if (Math.abs(node.centreX() - fromX) < 0.001f && Math.abs(node.centreY() - fromY) < 0.001f) {
                fromWidth = node.width();
                break;
            }
        }
        return next(targets, fromX, fromY, fromWidth, direction);
    }

    /**
     * The target a directional press should move to, with the focused rectangle's width supplied.
     *
     * <p>
     * Vertical movement first finds the nearest eligible row. From a wide button, horizontally
     * overlapping controls on the next row must beat a sparse off-axis target that happens to be
     * closer; this is the menu and crafting-grid rule a player sees.
     */
    public static UiNode next(List<? extends UiNode> targets, float fromX, float fromY, float fromWidth,
        int direction) {
        if (direction == UP || direction == DOWN) {
            return VerticalFocus.next(targets, fromX, fromY, fromWidth, direction);
        }
        return HorizontalFocus.next(targets, fromX, fromY, direction);
    }

    /**
     * Horizontal navigation with a deliberately last-resort cross-row escape; the escape itself is
     * {@link HorizontalEscape}.
     */
    public static UiNode nextHorizontal(List<? extends UiNode> targets, float fromX, float fromY, int direction) {
        if (direction != LEFT && direction != RIGHT) {
            return null;
        }
        UiNode nearby = next(targets, fromX, fromY, direction);
        if (nearby != null) {
            return nearby;
        }
        return HorizontalEscape.next(targets, fromX, fromY, direction);
    }

    /** The next target along the focus's own row; the wrapping rule is {@link RowWrap}. */
    public static UiNode alongRow(List<? extends UiNode> targets, float fromX, float fromY, int direction) {
        return RowWrap.next(targets, fromX, fromY, direction);
    }

    /**
     * The node a screen should open on: the topmost one, and the leftmost when several share a row.
     *
     * <p>
     * A menu is read from the top down, and the control wanted on opening is almost always first:
     * Back to Game, Singleplayer, Done. Containers have no such reading order, so their caller uses
     * {@link #nearest} instead.
     */
    public static UiNode topmost(List<? extends UiNode> targets) {
        UiNode best = null;
        for (int i = 0; i < targets.size(); i++) {
            UiNode node = targets.get(i);
            if (best == null || node.centreY() < best.centreY() - FocusGeometry.ROW_TOLERANCE
                || (Math.abs(node.centreY() - best.centreY()) <= FocusGeometry.ROW_TOLERANCE
                    && node.centreX() < best.centreX())) {
                best = node;
            }
        }
        return best;
    }

    /**
     * The node nearest a point, used to place focus in a container where there is no reading order.
     * Strict comparison preserves collection-order tie-breaking.
     */
    public static UiNode nearest(List<? extends UiNode> targets, float toX, float toY) {
        UiNode best = null;
        float bestDistance = Float.MAX_VALUE;
        for (int i = 0; i < targets.size(); i++) {
            UiNode node = targets.get(i);
            float dx = node.centreX() - toX;
            float dy = node.centreY() - toY;
            float distance = dx * dx + dy * dy;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = node;
            }
        }
        return best;
    }
}
