package com.controllergtnh.client;

import java.util.ArrayList;
import java.util.List;

import com.controllergtnh.client.focus.RectSink;
import com.controllergtnh.client.focus.UiNode;
import com.controllergtnh.client.focus.UiNodeRegistry;
import com.controllergtnh.client.focus.UiNodeSink;

/** Owns the independently rebuilt focus-node container and delegates scans to ordered adapters. */
final class GuiTargetCollector {

    /** Everything focus can land on, rebuilt every tick rather than shared with render-frame snapping. */
    private final List<UiNode> targets = new ArrayList<UiNode>();
    private final UiNodeRegistry registry;

    private final UiNodeSink append = new UiNodeSink() {

        @Override
        public void accept(UiNode node) {
            targets.add(node);
        }
    };

    GuiTargetCollector() {
        this(new UiNodeRegistry());
    }

    GuiTargetCollector(UiNodeRegistry registry) {
        this.registry = registry;
    }

    /**
     * Rebuilt every tick: creative scrolling rebuilds slots and screens may add or remove controls.
     * A cached list would leave focus on stale, invisible geometry.
     */
    void rebuild(Object gui) {
        targets.clear();
        registry.collectFocus(gui, append);
    }

    List<UiNode> targets() {
        return targets;
    }

    /** Separate render-frame visitor; it never reuses or populates the tick-time node list. */
    void visitSnap(Object gui, RectSink out) {
        registry.visitSnap(gui, out);
    }

    boolean revealScreen(Object gui, int step) {
        return registry.revealScreen(gui, step);
    }

    void clear() {
        targets.clear();
    }
}
