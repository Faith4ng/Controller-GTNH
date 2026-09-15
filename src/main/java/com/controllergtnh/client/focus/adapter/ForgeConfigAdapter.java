package com.controllergtnh.client.focus.adapter;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.gui.ControllerGtnhGuiBridge;
import net.minecraft.client.gui.GuiSlot;

import com.controllergtnh.client.focus.RectSink;
import com.controllergtnh.client.focus.ScreenAdapter;
import com.controllergtnh.client.focus.UiAction;
import com.controllergtnh.client.focus.UiAdjust;
import com.controllergtnh.client.focus.UiNode;
import com.controllergtnh.client.focus.UiNodeSink;
import com.controllergtnh.client.focus.UiRect;
import com.controllergtnh.client.focus.UiReveal;
import com.controllergtnh.client.focus.UiRole;

import cpw.mods.fml.client.config.GuiConfigEntries;

/** Forge config rows, which are vanilla lists with specialised control geometry and click handling. */
public final class ForgeConfigAdapter implements ScreenAdapter {

    private final List<GuiSlot> lists = new ArrayList<GuiSlot>();

    @Override
    public boolean supports(Object screen) {
        return screen != null;
    }

    @Override
    public void collect(Object screen, UiNodeSink out) {
        VanillaListAdapter.discoverLists(screen, lists);
        for (int l = 0; l < lists.size(); l++) {
            if (!GuiConfigEntries.class.isInstance(lists.get(l))) {
                continue;
            }
            GuiConfigEntries entries = GuiConfigEntries.class.cast(lists.get(l));
            int count = ControllerGtnhGuiBridge.entryCount(entries);
            for (int i = 0; i < count; i++) {
                int centreY = VanillaListAdapter.entryCentreY(entries, i);
                if (centreY < entries.top || centreY > entries.bottom) {
                    continue;
                }
                Object entry = entries.getListEntry(i);
                boolean category = GuiConfigEntries.CategoryEntry.class.isInstance(entry);
                UiRect rect = geometry(
                    category,
                    entries.controlX,
                    entries.controlWidth,
                    entries.getListWidth(),
                    centreY - entries.slotHeight / 2f);
                out.accept(new ConfigNode(entries, i, rect));
            }
        }
        // Reuse capacity next tick without retaining a closed config screen.
        lists.clear();
    }

    /** Config rows are focus-only, matching all other scrolling-list rows. */
    @Override
    public void visitSnapCandidates(Object screen, RectSink out) {}

    /**
     * Pure config geometry seam: category rows own a centred 300x18 child button, while ordinary
     * entries expose only Forge's control column. The row pitch does not become the control height.
     */
    public static UiRect geometry(boolean category, int controlX, int controlWidth, int listWidth, float rowTop) {
        return category ? new UiRect(listWidth / 2f - 150f, rowTop, 300f, 18f)
            : new UiRect(controlX, rowTop, Math.max(1, controlWidth), 18f);
    }

    private static final class ConfigNode implements UiNode {

        private final GuiConfigEntries entries;
        private final int index;
        private final UiRect rect;

        private ConfigNode(GuiConfigEntries entries, int index, UiRect rect) {
            this.entries = entries;
            this.index = index;
            this.rect = rect;
        }

        @Override
        public float x() {
            return rect.x;
        }

        @Override
        public float y() {
            // Follow scrolling while this node is retained long enough to select after reveal.
            return VanillaListAdapter.entryCentreY(entries, index) - entries.slotHeight / 2f;
        }

        @Override
        public float width() {
            return rect.width;
        }

        @Override
        public float height() {
            return rect.height;
        }

        @Override
        public UiRole role() {
            return UiRole.CONTROL;
        }

        @Override
        public boolean focusable() {
            return true;
        }

        @Override
        public boolean snappable() {
            return false;
        }

        @Override
        public boolean activate(UiAction action) {
            // Blank space between rows was consumed but never dispatched by the old list path.
            if (entries.func_148124_c(action.guiX, action.guiY) >= 0) {
                // Extended press first, then the config list's own explicit handler, then one release.
                // Omitting the middle call leaves category rows unable to open their child screens.
                entries.func_148179_a(action.guiX, action.guiY, action.button);
                entries.mouseClicked(action.guiX, action.guiY, action.button);
                entries.func_148181_b(action.guiX, action.guiY, action.button);
            }
            return true;
        }

        @Override
        public UiAdjust adjust(int units) {
            return VanillaListAdapter.adjustListControl(entries, (int) centreX(), (int) centreY(), units);
        }

        @Override
        public int pageSize() {
            int visibleHeight = entries.bottom - entries.top;
            return Math.max(1, visibleHeight / Math.max(1, entries.slotHeight));
        }

        @Override
        public UiReveal reveal(int step) {
            if (step == 0) {
                return UiReveal.UNSUPPORTED;
            }
            int current = entries.func_148124_c((int) centreX(), (int) centreY());
            int adjacent = current + step;
            if (current < 0 || adjacent < 0 || adjacent >= ControllerGtnhGuiBridge.entryCount(entries)) {
                return UiReveal.AT_END;
            }
            int adjacentY = VanillaListAdapter.entryCentreY(entries, adjacent);
            boolean outside = step > 0 ? adjacentY > entries.bottom : adjacentY < entries.top;
            if (!outside) {
                return UiReveal.UNSUPPORTED;
            }
            int wasScrolled = entries.getAmountScrolled();
            entries.scrollBy(step * entries.slotHeight);
            return entries.getAmountScrolled() == wasScrolled ? UiReveal.AT_END : UiReveal.MOVED;
        }

        @Override
        public Object region() {
            return entries;
        }

        @Override
        public Object identity() {
            return entries;
        }
    }
}
