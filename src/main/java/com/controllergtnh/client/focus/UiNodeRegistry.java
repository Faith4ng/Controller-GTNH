package com.controllergtnh.client.focus;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.controllergtnh.client.focus.adapter.ButtonAdapter;
import com.controllergtnh.client.focus.adapter.ContainerSlotAdapter;
import com.controllergtnh.client.focus.adapter.CreativeScreenAdapter;
import com.controllergtnh.client.focus.adapter.ForgeConfigAdapter;
import com.controllergtnh.client.focus.adapter.ForgeListAdapter;
import com.controllergtnh.client.focus.adapter.TextFieldAdapter;
import com.controllergtnh.client.focus.adapter.VanillaListAdapter;

/** Ordered adapter registry shared by the independent tick-time focus and frame-time snap scans. */
public final class UiNodeRegistry {

    private final List<ScreenAdapter> adapters;
    private UiNodeSink focusOutput;

    private final UiNodeSink focusFilter = new UiNodeSink() {

        @Override
        public void accept(UiNode node) {
            if (node.focusable()) {
                focusOutput.accept(node);
            }
        }
    };

    public UiNodeRegistry() {
        List<ScreenAdapter> defaults = new ArrayList<ScreenAdapter>();
        // Equal-distance ties preserve this order: buttons, slots, vanilla rows/row controls, then
        // Forge rows. Config lists are a specialised vanilla-list stage and must precede Forge lists.
        // Opt-in text fields stay last so enabling them cannot change ties between established nodes.
        defaults.add(new ButtonAdapter());
        defaults.add(new ContainerSlotAdapter());
        defaults.add(new VanillaListAdapter());
        defaults.add(new ForgeConfigAdapter());
        defaults.add(new ForgeListAdapter());
        defaults.add(new CreativeScreenAdapter());
        defaults.add(new TextFieldAdapter());
        adapters = Collections.unmodifiableList(defaults);
    }

    public UiNodeRegistry(List<ScreenAdapter> adapters) {
        this.adapters = Collections.unmodifiableList(new ArrayList<ScreenAdapter>(adapters));
    }

    /** Collects only focusable nodes; the caller owns and reuses its output container. */
    public void collectFocus(Object screen, UiNodeSink out) {
        focusOutput = out;
        try {
            for (int i = 0; i < adapters.size(); i++) {
                ScreenAdapter adapter = adapters.get(i);
                if (adapter.supports(screen)) {
                    adapter.collect(screen, focusFilter);
                }
            }
        } finally {
            focusOutput = null;
        }
    }

    /** Visits snap rectangles directly, without building focus nodes or candidate objects. */
    public void visitSnap(Object screen, RectSink out) {
        for (int i = 0; i < adapters.size(); i++) {
            ScreenAdapter adapter = adapters.get(i);
            if (adapter.supports(screen)) {
                adapter.visitSnapCandidates(screen, out);
            }
        }
    }

    /** Gives ordered screen adapters the end-of-content reveal request. */
    public boolean revealScreen(Object screen, int step) {
        for (int i = 0; i < adapters.size(); i++) {
            ScreenAdapter adapter = adapters.get(i);
            if (adapter.supports(screen) && adapter.revealScreen(screen, step)) {
                return true;
            }
        }
        return false;
    }
}
