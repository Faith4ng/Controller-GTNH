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
    private static final float OFF_AXIS_LIMIT = 2.5f;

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
        Target best = null;
        float bestScore = Float.MAX_VALUE;
        for (int i = 0; i < targets.size(); i++) {
            Target t = targets.get(i);
            float dx = t.centreX() - fromX;
            float dy = t.centreY() - fromY;
            float primary;
            float secondary;
            switch (direction) {
                case LEFT:
                    primary = -dx;
                    secondary = Math.abs(dy);
                    break;
                case RIGHT:
                    primary = dx;
                    secondary = Math.abs(dy);
                    break;
                case UP:
                    primary = -dy;
                    secondary = Math.abs(dx);
                    break;
                default:
                    primary = dy;
                    secondary = Math.abs(dx);
                    break;
            }
            if (primary <= 0.5f) {
                continue; // behind us
            }
            if (secondary > primary * OFF_AXIS_LIMIT) {
                continue; // off to the side rather than ahead
            }
            float score = primary + secondary * 2f;
            if (score < bestScore) {
                bestScore = score;
                best = t;
            }
        }
        return best;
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
