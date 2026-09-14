package com.controllergtnh.client;

import java.util.List;

/**
 * Decides where a nudge of the stick or the d-pad should move the focus next.
 *
 * <p>
 * Pure arithmetic over rectangles, with no Minecraft types: the interesting part of this feature is
 * the rules, and rules can be tested. The owner is carried through as an opaque handle so the caller
 * can get back to whatever the rectangle stood for.
 */
public final class GuiFocus {

    public static final int LEFT = 0;
    public static final int RIGHT = 1;
    public static final int UP = 2;
    public static final int DOWN = 3;

    /**
     * How far off-axis a target may sit and still count as "the next one over". Without this a press
     * to the right happily jumps three rows up, because that diagonal target was slightly closer
     * than the one directly beside it.
     */
    /** Targets within this much of the same line are treated as directly ahead. */
    private static final float ALIGNED_TOLERANCE = 10f;

    /**
     * How much further than the closest one a target may lie and still count as being in the same row
     * or column. Rows of buttons are not always evenly spaced or perfectly level.
     */
    private static final float LAYER_SLACK = 12f;

    /**
     * How far above or below a target must be before it counts as being in another row. Anything
     * closer is level with the focus, and belongs to a sideways step rather than a vertical one.
     */
    private static final float MIN_ROW_GAP = 12f;

    /** Targets whose centres are within this many pixels vertically count as the same row. */
    private static final float ROW_TOLERANCE = 10f;

    /** One thing the focus can land on. */
    public static final class Target {

        public final float x;
        public final float y;
        public final float width;
        public final float height;
        /** Whatever this rectangle came from -- a button, a slot. Opaque here. */
        public final Object owner;

        public Target(float x, float y, float width, float height, Object owner) {
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.owner = owner;
        }

        public float centreX() {
            return x + width / 2f;
        }

        public float centreY() {
            return y + height / 2f;
        }
    }

    private GuiFocus() {}

    /**
     * The target a press in one of the four directions should move to.
     *
     * <p>
     * Candidates must lie in the pressed direction at all, and not so far off the axis that the jump
     * would feel random. Among what is left, the nearest one wins, with sideways distance counted
     * double -- the same tie-break a person would use when two things look equally close.
     *
     * @return the target to move to, or null when nothing lies that way
     */
    public static Target next(List<Target> targets, float fromX, float fromY, int direction) {
        boolean vertical = direction == UP || direction == DOWN;
        if (vertical) {
            // Up and down move between rows, and a row is what matters -- not which target is nearest.
            // From a wide button, the pair of narrow buttons directly below it must win even though a
            // full-width button two rows down is closer to being straight ahead: that is what a person
            // sees, and skipping the pair was reported from the menu screen.
            //
            // Rows have to be genuinely apart, though. Without the gap below, a button barely above us
            // and far to the side counts as "the row above", and pressing up teleports across the
            // screen instead of moving to the button overhead.
            Target best = null;
            float bestForward = Float.MAX_VALUE;
            float bestSideways = Float.MAX_VALUE;
            for (int i = 0; i < targets.size(); i++) {
                Target t = targets.get(i);
                float forward = forward(t, fromX, fromY, direction);
                if (forward < MIN_ROW_GAP) {
                    continue; // level with us: that is a sideways step, not a change of row
                }
                float sideways = Math.abs(sideways(t, fromX, fromY, direction));
                if (forward < bestForward - LAYER_SLACK
                    || (Math.abs(forward - bestForward) <= LAYER_SLACK && sideways < bestSideways)) {
                    bestForward = Math.min(forward, bestForward);
                    bestSideways = sideways;
                    best = t;
                }
            }
            return best;
        }
        // Left and right prefer whatever is on the same line, even if something diagonal is nearer.
        // Stepping sideways through a row of slots should stay in that row.
        Target aligned = null;
        float alignedForward = Float.MAX_VALUE;
        float nearestForward = Float.MAX_VALUE;
        for (int i = 0; i < targets.size(); i++) {
            Target t = targets.get(i);
            float forward = forward(t, fromX, fromY, direction);
            if (forward <= 0.5f) {
                continue; // behind us
            }
            if (Math.abs(sideways(t, fromX, fromY, direction)) <= ALIGNED_TOLERANCE && forward < alignedForward) {
                alignedForward = forward;
                aligned = t;
            }
            if (forward < nearestForward) {
                nearestForward = forward;
            }
        }
        if (aligned != null) {
            return aligned;
        }
        // Nothing in line at all -- and nothing in line for this direction.
        Target best = null;
        float bestSideways = Float.MAX_VALUE;
        for (int i = 0; i < targets.size(); i++) {
            Target t = targets.get(i);
            float forward = forward(t, fromX, fromY, direction);
            if (forward <= 0.5f || forward > nearestForward + LAYER_SLACK) {
                continue;
            }
            float sideways = Math.abs(sideways(t, fromX, fromY, direction));
            if (sideways < bestSideways) {
                bestSideways = sideways;
                best = t;
            }
        }
        return best;
    }

    /** Distance to the target along the pressed direction; negative means it lies behind us. */
    private static float forward(Target t, float fromX, float fromY, int direction) {
        switch (direction) {
            case LEFT:
                return fromX - t.centreX();
            case RIGHT:
                return t.centreX() - fromX;
            case UP:
                return fromY - t.centreY();
            default:
                return t.centreY() - fromY;
        }
    }

    /** Signed distance across the pressed direction, i.e. how far off the axis the target sits. */
    private static float sideways(Target t, float fromX, float fromY, int direction) {
        switch (direction) {
            case LEFT:
            case RIGHT:
                return t.centreY() - fromY;
            default:
                return t.centreX() - fromX;
        }
    }

    /**
     * The next target along the focus's own row, wrapping to the far end when it runs out.
     *
     * <p>
     * This is the d-pad's left and right. It deliberately does not use {@link #next}: stepping
     * through a row of slots should stay in that row even when the shortest path to the next thing
     * is diagonal, and running off the end should come back on the other side rather than stopping,
     * because a wall in a grid of identical squares reads as a broken button.
     *
     * @return the target to move to, or null when the row holds nothing else
     */
    public static Target alongRow(List<Target> targets, float fromX, float fromY, int direction) {
        boolean forward = direction == RIGHT;
        Target nearest = null;
        float nearestDistance = Float.MAX_VALUE;
        Target wrapped = null;
        float wrappedExtent = 0f;
        for (int i = 0; i < targets.size(); i++) {
            Target t = targets.get(i);
            if (Math.abs(t.centreY() - fromY) > ROW_TOLERANCE) {
                continue;
            }
            float offset = t.centreX() - fromX;
            if (Math.abs(offset) < 1f) {
                continue; // that is where we already are
            }
            if (forward == (offset > 0f)) {
                float distance = Math.abs(offset);
                if (distance < nearestDistance) {
                    nearestDistance = distance;
                    nearest = t;
                }
            } else {
                // Behind us: remember the one furthest that way, which is the far end of the row and
                // therefore where a wrap should land.
                float extent = Math.abs(offset);
                if (extent > wrappedExtent) {
                    wrappedExtent = extent;
                    wrapped = t;
                }
            }
        }
        return nearest != null ? nearest : wrapped;
    }

    /**
     * The target nearest a point, used to place the focus the first time a screen opens.
     *
     * @return the closest target, or null when the list is empty
     */
    public static Target nearest(List<Target> targets, float toX, float toY) {
        Target best = null;
        float bestDistance = Float.MAX_VALUE;
        for (int i = 0; i < targets.size(); i++) {
            Target t = targets.get(i);
            float dx = t.centreX() - toX;
            float dy = t.centreY() - toY;
            float distance = dx * dx + dy * dy;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = t;
            }
        }
        return best;
    }
}
