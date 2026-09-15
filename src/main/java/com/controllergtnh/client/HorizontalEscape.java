package com.controllergtnh.client;

import java.util.List;

import com.controllergtnh.client.focus.UiNode;

/**
 * Horizontal navigation with a deliberately last-resort cross-row escape.
 *
 * <p>
 * {@link GuiFocus#next} retains first refusal, including both its aligned-row and near-row rules.
 * Only when neither rule finds anything does this choose a node genuinely on the pressed side,
 * ordering candidates lexicographically by absolute cross-axis offset and then forward distance.
 * Keeping the fallback outside {@code next} preserves every existing vertical rule and lets callers
 * opt into the broader horizontal escape explicitly.
 */
final class HorizontalEscape {

    private HorizontalEscape() {}

    static UiNode next(List<? extends UiNode> targets, float fromX, float fromY, int direction) {
        UiNode best = null;
        float bestSideways = Float.MAX_VALUE;
        float bestForward = Float.MAX_VALUE;
        for (int i = 0; i < targets.size(); i++) {
            UiNode node = targets.get(i);
            float forward = FocusGeometry.forward(node, fromX, fromY, direction);
            if (forward <= 0.5f) {
                continue;
            }
            float sideways = Math.abs(FocusGeometry.sideways(node, fromX, fromY, direction));
            if (sideways < bestSideways || (sideways == bestSideways && forward < bestForward)) {
                best = node;
                bestSideways = sideways;
                bestForward = forward;
            }
        }
        return best;
    }
}
