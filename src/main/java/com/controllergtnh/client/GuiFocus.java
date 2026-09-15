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

    public static final int LEFT = 0;
    public static final int RIGHT = 1;
    public static final int UP = 2;
    public static final int DOWN = 3;

    /** Targets within this much of the same line are treated as directly ahead. */
    private static final float ALIGNED_TOLERANCE = 10f;
    /** Maximum row offset considered by horizontal fallback navigation. */
    private static final float HORIZONTAL_NEAR_ROW_TOLERANCE = 18f;

    /**
     * How much further than the closest horizontal candidate a node may lie and still count as
     * being in the same fallback layer. Rows of buttons are not always evenly spaced or level.
     */
    private static final float LAYER_SLACK = 12f;

    /**
     * Vertical layers may differ by a standard slot pitch plus the four-pixel section gap. This lets
     * an aligned node in an adjacent container section beat a nearer sparse node far off-axis,
     * without letting navigation skip the next ordinary menu row.
     */
    private static final float VERTICAL_LAYER_SLACK = 22f;

    /**
     * How far above or below a node must be before it counts as another row. Anything closer is
     * level with the focus and belongs to a sideways step rather than a vertical one.
     */
    private static final float MIN_ROW_GAP = 12f;

    /** Nodes whose centres are within this many pixels vertically count as the same row. */
    private static final float ROW_TOLERANCE = 10f;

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
        boolean vertical = direction == UP || direction == DOWN;
        if (vertical) {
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
                if (forward(node, fromX, fromY, direction) >= MIN_ROW_GAP
                    && overlapsHorizontally(node, sourceLeft, sourceRight)) {
                    hasOverlappingCandidate = true;
                    break;
                }
            }

            float nearestForward = Float.MAX_VALUE;
            for (int i = 0; i < targets.size(); i++) {
                UiNode node = targets.get(i);
                float forward = forward(node, fromX, fromY, direction);
                if (forward >= MIN_ROW_GAP
                    && (!hasOverlappingCandidate || overlapsHorizontally(node, sourceLeft, sourceRight))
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
                float forward = forward(node, fromX, fromY, direction);
                if (forward < MIN_ROW_GAP || forward > nearestForward + VERTICAL_LAYER_SLACK
                    || (hasOverlappingCandidate && !overlapsHorizontally(node, sourceLeft, sourceRight))) {
                    continue;
                }
                float sideways = Math.abs(sideways(node, fromX, fromY, direction));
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

        // Left and right prefer whatever is on the same line, even if something diagonal is nearer.
        // Stepping sideways through a row of slots should stay in that row.
        UiNode aligned = null;
        float alignedForward = Float.MAX_VALUE;
        for (int i = 0; i < targets.size(); i++) {
            UiNode node = targets.get(i);
            float forward = forward(node, fromX, fromY, direction);
            if (forward <= 0.5f) {
                continue;
            }
            if (Math.abs(sideways(node, fromX, fromY, direction)) <= ALIGNED_TOLERANCE && forward < alignedForward) {
                alignedForward = forward;
                aligned = node;
            }
        }
        if (aligned != null) {
            return aligned;
        }

        // A diagonal fallback is useful between staggered slot rows, but must not jump to an
        // unrelated row merely because it is the only thing in the pressed direction.
        float nearestForward = Float.MAX_VALUE;
        for (int i = 0; i < targets.size(); i++) {
            UiNode node = targets.get(i);
            float forward = forward(node, fromX, fromY, direction);
            float sideways = Math.abs(sideways(node, fromX, fromY, direction));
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
            float forward = forward(node, fromX, fromY, direction);
            float sideways = Math.abs(sideways(node, fromX, fromY, direction));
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

    /**
     * Horizontal navigation with a deliberately last-resort cross-row escape.
     *
     * <p>
     * {@link #next} retains first refusal, including both its aligned-row and near-row rules. Only
     * when neither rule finds anything does this choose a node genuinely on the pressed side,
     * ordering candidates lexicographically by absolute cross-axis offset and then forward distance.
     * Keeping the fallback outside {@code next} preserves every existing vertical rule and lets
     * callers opt into the broader horizontal escape explicitly.
     */
    public static UiNode nextHorizontal(List<? extends UiNode> targets, float fromX, float fromY, int direction) {
        if (direction != LEFT && direction != RIGHT) {
            return null;
        }
        UiNode nearby = next(targets, fromX, fromY, direction);
        if (nearby != null) {
            return nearby;
        }

        UiNode best = null;
        float bestSideways = Float.MAX_VALUE;
        float bestForward = Float.MAX_VALUE;
        for (int i = 0; i < targets.size(); i++) {
            UiNode node = targets.get(i);
            float forward = forward(node, fromX, fromY, direction);
            if (forward <= 0.5f) {
                continue;
            }
            float sideways = Math.abs(sideways(node, fromX, fromY, direction));
            if (sideways < bestSideways || (sideways == bestSideways && forward < bestForward)) {
                best = node;
                bestSideways = sideways;
                bestForward = forward;
            }
        }
        return best;
    }

    /** Whether a node occupies any of the focused rectangle's horizontal span. */
    private static boolean overlapsHorizontally(UiNode node, float sourceLeft, float sourceRight) {
        return node.x() <= sourceRight && node.x() + node.width() >= sourceLeft;
    }

    /** Distance along the pressed direction; negative means the node lies behind the focus. */
    private static float forward(UiNode node, float fromX, float fromY, int direction) {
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
    private static float sideways(UiNode node, float fromX, float fromY, int direction) {
        switch (direction) {
            case LEFT:
            case RIGHT:
                return node.centreY() - fromY;
            default:
                return node.centreX() - fromX;
        }
    }

    /**
     * The next target along the focus's own row, wrapping at the far end. D-pad traversal deliberately
     * does not use {@link #next}: a wall in a grid of identical squares reads as a broken button.
     */
    public static UiNode alongRow(List<? extends UiNode> targets, float fromX, float fromY, int direction) {
        boolean forward = direction == RIGHT;
        UiNode nearest = null;
        float nearestDistance = Float.MAX_VALUE;
        UiNode wrapped = null;
        float wrappedExtent = 0f;
        for (int i = 0; i < targets.size(); i++) {
            UiNode node = targets.get(i);
            if (Math.abs(node.centreY() - fromY) > ROW_TOLERANCE) {
                continue;
            }
            float offset = node.centreX() - fromX;
            if (Math.abs(offset) < 1f) {
                continue;
            }
            if (forward == (offset > 0f)) {
                float distance = Math.abs(offset);
                if (distance < nearestDistance) {
                    nearestDistance = distance;
                    nearest = node;
                }
            } else {
                float extent = Math.abs(offset);
                if (extent > wrappedExtent) {
                    wrappedExtent = extent;
                    wrapped = node;
                }
            }
        }
        return nearest != null ? nearest : wrapped;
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
            if (best == null || node.centreY() < best.centreY() - ROW_TOLERANCE
                || (Math.abs(node.centreY() - best.centreY()) <= ROW_TOLERANCE && node.centreX() < best.centreX())) {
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
