package com.controllergtnh.client;

import java.util.List;

import com.controllergtnh.client.focus.UiNode;

/**
 * Chooses the node a horizontal nudge lands on.
 *
 * <p>
 * Left and right prefer whatever is on the same line, even if something diagonal is nearer. Only
 * when no node is on the line does navigation use the near-row band that keeps a staggered grid of
 * slots reachable.
 */
final class HorizontalFocus {

    /** Targets within this much of the same line are treated as directly ahead. */
    static final float ALIGNED_TOLERANCE = 10f;
    /** Maximum row offset considered by horizontal fallback navigation. */
    static final float HORIZONTAL_NEAR_ROW_TOLERANCE = 18f;

    /**
     * How much further than the closest horizontal candidate a node may lie and still count as
     * being in the same fallback layer. Rows of buttons are not always evenly spaced or level.
     */
    static final float LAYER_SLACK = 12f;

    private HorizontalFocus() {}

    static UiNode next(List<? extends UiNode> targets, float fromX, float fromY, int direction) {
        UiNode aligned = alignedOnLine(targets, fromX, fromY, direction);
        if (aligned != null) {
            return aligned;
        }
        return withinNearRow(targets, fromX, fromY, direction);
    }

    static UiNode alignedOnLine(List<? extends UiNode> targets, float fromX, float fromY, int direction) {
        // Left and right prefer whatever is on the same line, even if something diagonal is nearer.
        // Stepping sideways through a row of slots should stay in that row.
        UiNode aligned = null;
        float alignedForward = Float.MAX_VALUE;
        for (int i = 0; i < targets.size(); i++) {
            UiNode node = targets.get(i);
            float forward = FocusGeometry.forward(node, fromX, fromY, direction);
            if (forward <= 0.5f) {
                continue;
            }
            if (Math.abs(FocusGeometry.sideways(node, fromX, fromY, direction)) <= ALIGNED_TOLERANCE
                && forward < alignedForward) {
                alignedForward = forward;
                aligned = node;
            }
        }
        return aligned;
    }

    static UiNode withinNearRow(List<? extends UiNode> targets, float fromX, float fromY, int direction) {
        // A diagonal fallback is useful between staggered slot rows, but must not jump to an
        // unrelated row merely because it is the only thing in the pressed direction.
        float nearestForward = Float.MAX_VALUE;
        for (int i = 0; i < targets.size(); i++) {
            UiNode node = targets.get(i);
            float forward = FocusGeometry.forward(node, fromX, fromY, direction);
            float sideways = Math.abs(FocusGeometry.sideways(node, fromX, fromY, direction));
            if (forward > 0.5f && sideways <= HORIZONTAL_NEAR_ROW_TOLERANCE && forward < nearestForward) {
                nearestForward = forward;
            }
        }
        if (nearestForward == Float.MAX_VALUE) {
            return null;
        }

        UiNode best = null;
        float bestForward = Float.MAX_VALUE;
        float bestSideways = Float.MAX_VALUE;
        for (int i = 0; i < targets.size(); i++) {
            UiNode node = targets.get(i);
            float forward = FocusGeometry.forward(node, fromX, fromY, direction);
            float sideways = Math.abs(FocusGeometry.sideways(node, fromX, fromY, direction));
            if (forward <= 0.5f || sideways > HORIZONTAL_NEAR_ROW_TOLERANCE || forward > nearestForward + LAYER_SLACK) {
                continue;
            }
            if (sideways < bestSideways || (sideways == bestSideways && forward < bestForward)) {
                bestForward = forward;
                bestSideways = sideways;
                best = node;
            }
        }
        return best;
    }
}
