package com.controllergtnh.client;

import java.util.List;

import com.controllergtnh.client.focus.UiNode;

/**
 * Chooses the node a vertical nudge lands on.
 *
 * <p>
 * A press moves between rows, and a row is what matters -- not which node is nearest. The rule
 * first decides whether the focused rectangle has horizontal overlap on a later row, because from a
 * wide button the pair of narrow buttons directly below must win over a full-width button two rows
 * further down. Rows must also be genuinely apart, or a nearly-level button far to the side becomes
 * "the row above".
 */
final class VerticalFocus {

    /**
     * How far above or below a node must be before it counts as another row. Anything closer is
     * level with the focus and belongs to a sideways step rather than a vertical one.
     */
    static final float MIN_ROW_GAP = 12f;

    /**
     * Vertical layers may differ by a standard slot pitch plus the four-pixel section gap. This lets
     * an aligned node in an adjacent container section beat a nearer sparse node far off-axis,
     * without letting navigation skip the next ordinary menu row.
     */
    static final float VERTICAL_LAYER_SLACK = 22f;

    private VerticalFocus() {}

    static UiNode next(List<? extends UiNode> targets, float fromX, float fromY, float fromWidth, int direction) {
        // Up and down move between rows, and a row is what matters -- not which node is nearest.
        // From a wide button, the pair of narrow buttons directly below it must win even though a
        // full-width button two rows down is closer to being straight ahead: that is what a person
        // sees, and skipping the pair was reported from the menu screen.
        //
        // Rows also have to be genuinely apart, or a nearly-level button far to the side becomes
        // "the row above".
        float sourceLeft = fromX - Math.abs(fromWidth) / 2f;
        float sourceRight = fromX + Math.abs(fromWidth) / 2f;
        boolean hasOverlappingCandidate = false;
        for (int i = 0; i < targets.size(); i++) {
            UiNode node = targets.get(i);
            if (FocusGeometry.forward(node, fromX, fromY, direction) >= MIN_ROW_GAP
                && FocusGeometry.overlapsHorizontally(node, sourceLeft, sourceRight)) {
                hasOverlappingCandidate = true;
                break;
            }
        }

        float nearestForward = Float.MAX_VALUE;
        for (int i = 0; i < targets.size(); i++) {
            UiNode node = targets.get(i);
            float forward = FocusGeometry.forward(node, fromX, fromY, direction);
            if (forward >= MIN_ROW_GAP
                && (!hasOverlappingCandidate || FocusGeometry.overlapsHorizontally(node, sourceLeft, sourceRight))
                && forward < nearestForward) {
                nearestForward = forward;
            }
        }
        if (nearestForward == Float.MAX_VALUE) {
            return null;
        }

        UiNode best = null;
        float bestForward = Float.MAX_VALUE;
        float bestScore = Float.MAX_VALUE;
        for (int i = 0; i < targets.size(); i++) {
            UiNode node = targets.get(i);
            float forward = FocusGeometry.forward(node, fromX, fromY, direction);
            if (forward < MIN_ROW_GAP || forward > nearestForward + VERTICAL_LAYER_SLACK
                || (hasOverlappingCandidate && !FocusGeometry.overlapsHorizontally(node, sourceLeft, sourceRight))) {
                continue;
            }
            float sideways = Math.abs(FocusGeometry.sideways(node, fromX, fromY, direction));
            float score = forward * 2f + sideways;
            // Strict comparisons retain collection order for exact ties.
            if (score < bestScore || (score == bestScore && forward < bestForward)) {
                bestForward = forward;
                bestScore = score;
                best = node;
            }
        }
        return best;
    }
}
