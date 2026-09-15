package com.controllergtnh.client;

import java.util.List;

import com.controllergtnh.client.focus.UiNode;

/**
 * The next target along the focus's own row, wrapping at the far end.
 *
 * <p>
 * D-pad traversal deliberately does not use {@link GuiFocus#next}: a wall in a grid of identical
 * squares reads as a broken button.
 */
final class RowWrap {

    private RowWrap() {}

    static UiNode next(List<? extends UiNode> targets, float fromX, float fromY, int direction) {
        boolean forward = direction == FocusGeometry.RIGHT;
        UiNode nearest = null;
        float nearestDistance = Float.MAX_VALUE;
        UiNode wrapped = null;
        float wrappedExtent = 0f;
        for (int i = 0; i < targets.size(); i++) {
            UiNode node = targets.get(i);
            if (Math.abs(node.centreY() - fromY) > FocusGeometry.ROW_TOLERANCE) {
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
}
