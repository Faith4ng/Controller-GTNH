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

    /** Targets within this much of the same line are treated as directly ahead. */
    private static final float ALIGNED_TOLERANCE = 10f;

    /** Maximum row offset considered by horizontal fallback navigation. */
    private static final float HORIZONTAL_NEAR_ROW_TOLERANCE = 18f;

    /**
     * How much further than the closest horizontal candidate a target may lie and still count as
     * being in the same fallback layer. Rows of buttons are not always evenly spaced or level.
     */
    private static final float LAYER_SLACK = 12f;

    /**
     * Vertical layers may differ by a standard slot pitch plus the four-pixel section gap. This lets
     * an aligned target in an adjacent container section beat a nearer sparse target far off-axis,
     * without letting navigation skip the next ordinary menu row.
     */
    private static final float VERTICAL_LAYER_SLACK = 22f;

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
     * Vertical movement first finds the nearest eligible row, then considers that row and nearby
     * layers using a forward-weighted score. Horizontal movement first prefers an aligned target,
     * otherwise choosing among targets no more than one slot row off-axis in the nearest horizontal
     * layer.
     *
     * @return the target to move to, or null when nothing lies that way
     */
    public static Target next(List<Target> targets, float fromX, float fromY, int direction) {
        float fromWidth = 0f;
        for (int i = 0; i < targets.size(); i++) {
            Target t = targets.get(i);
            if (Math.abs(t.centreX() - fromX) < 0.001f && Math.abs(t.centreY() - fromY) < 0.001f) {
                fromWidth = t.width;
                break;
            }
        }
        return next(targets, fromX, fromY, fromWidth, direction);
    }

    /**
     * The target a directional press should move to, with the focused rectangle's width supplied.
     *
     * <p>
     * Supplying the width makes vertical movement prefer targets whose horizontal bounds overlap the
     * focused rectangle. The four-argument overload infers it when the source is still in the list;
     * callers which retain the focused rectangle separately should use this overload.
     */
    public static Target next(List<Target> targets, float fromX, float fromY, float fromWidth, int direction) {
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
            float sourceLeft = fromX - Math.abs(fromWidth) / 2f;
            float sourceRight = fromX + Math.abs(fromWidth) / 2f;
            boolean hasOverlappingCandidate = false;
            for (int i = 0; i < targets.size(); i++) {
                Target t = targets.get(i);
                if (forward(t, fromX, fromY, direction) >= MIN_ROW_GAP
                    && overlapsHorizontally(t, sourceLeft, sourceRight)) {
                    hasOverlappingCandidate = true;
                    break;
                }
            }

            float nearestForward = Float.MAX_VALUE;
            for (int i = 0; i < targets.size(); i++) {
                Target t = targets.get(i);
                float forward = forward(t, fromX, fromY, direction);
                if (forward >= MIN_ROW_GAP
                    && (!hasOverlappingCandidate || overlapsHorizontally(t, sourceLeft, sourceRight))
                    && forward < nearestForward) {
                    nearestForward = forward;
                }
            }
            if (nearestForward == Float.MAX_VALUE) {
                return null;
            }

            Target best = null;
            float bestForward = Float.MAX_VALUE;
            float bestScore = Float.MAX_VALUE;
            for (int i = 0; i < targets.size(); i++) {
                Target t = targets.get(i);
                float forward = forward(t, fromX, fromY, direction);
                if (forward < MIN_ROW_GAP || forward > nearestForward + VERTICAL_LAYER_SLACK
                    || (hasOverlappingCandidate && !overlapsHorizontally(t, sourceLeft, sourceRight))) {
                    continue;
                }
                float sideways = Math.abs(sideways(t, fromX, fromY, direction));
                float score = forward * 2f + sideways;
                if (score < bestScore || (score == bestScore && forward < bestForward)) {
                    bestForward = forward;
                    bestScore = score;
                    best = t;
                }
            }
            return best;
        }
        // Left and right prefer whatever is on the same line, even if something diagonal is nearer.
        // Stepping sideways through a row of slots should stay in that row.
        Target aligned = null;
        float alignedForward = Float.MAX_VALUE;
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
        }
        if (aligned != null) {
            return aligned;
        }

        // A diagonal fallback is useful between slightly staggered slot rows, but must not jump to
        // an unrelated row merely because it is the only thing left in the pressed direction.
        float nearestForward = Float.MAX_VALUE;
        for (int i = 0; i < targets.size(); i++) {
            Target t = targets.get(i);
            float forward = forward(t, fromX, fromY, direction);
            float sideways = Math.abs(sideways(t, fromX, fromY, direction));
            if (forward > 0.5f && sideways <= HORIZONTAL_NEAR_ROW_TOLERANCE && forward < nearestForward) {
                nearestForward = forward;
            }
        }
        if (nearestForward == Float.MAX_VALUE) {
            return null;
        }

        Target best = null;
        float bestForward = Float.MAX_VALUE;
        float bestSideways = Float.MAX_VALUE;
        for (int i = 0; i < targets.size(); i++) {
            Target t = targets.get(i);
            float forward = forward(t, fromX, fromY, direction);
            float sideways = Math.abs(sideways(t, fromX, fromY, direction));
            if (forward <= 0.5f || sideways > HORIZONTAL_NEAR_ROW_TOLERANCE || forward > nearestForward + LAYER_SLACK) {
                continue;
            }
            if (sideways < bestSideways || (sideways == bestSideways && forward < bestForward)) {
                bestForward = forward;
                bestSideways = sideways;
                best = t;
            }
        }
        return best;
    }

    /** Whether a target occupies any of the focused rectangle's horizontal span. */
    private static boolean overlapsHorizontally(Target t, float sourceLeft, float sourceRight) {
        return t.x <= sourceRight && t.x + t.width >= sourceLeft;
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
     * The target a screen should open on: the topmost one, and the leftmost of those when several
     * share a row.
     *
     * <p>
     * A menu is read from the top down, and the button a player wants on opening one is almost always
     * the first: Back to Game, Singleplayer, Done. The middle of the screen is not where the eye is --
     * on the pause menu it is empty space between two rows of buttons -- and it put the focus on Open
     * to LAN, which is not where anyone's eye goes.
     *
     * <p>
     * A screen with no buttons at all -- every container -- has no such reading order, so the caller
     * falls back to the centre.
     */
    public static Target topmost(List<Target> targets) {
        Target best = null;
        for (int i = 0; i < targets.size(); i++) {
            Target t = targets.get(i);
            if (best == null || t.centreY() < best.centreY() - ROW_TOLERANCE
                || (Math.abs(t.centreY() - best.centreY()) <= ROW_TOLERANCE && t.centreX() < best.centreX())) {
                best = t;
            }
        }
        return best;
    }

    /**
     * The target nearest a point, used to place the focus in a container, where there is no reading
     * order to follow.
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
