package com.controllergtnh.client.focus.adapter;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

import com.controllergtnh.client.focus.RectSink;
import com.controllergtnh.client.focus.ScreenAdapter;
import com.controllergtnh.client.focus.UiAction;
import com.controllergtnh.client.focus.UiAdjust;
import com.controllergtnh.client.focus.UiNode;
import com.controllergtnh.client.focus.UiNodeSink;
import com.controllergtnh.client.focus.UiReveal;
import com.controllergtnh.client.focus.UiRole;

import cpw.mods.fml.client.GuiScrollingList;

/**
 * Forge's separate scrolling-list implementation used by mod and in-game mod-option screens.
 *
 * <p>
 * It is not a {@code GuiSlot}. Without its entries, no mod can be selected and controls that appear
 * only after selection -- notably Config on the mod list -- remain unreachable.
 */
public final class ForgeListAdapter implements ScreenAdapter {

    /**
     * Reflection handles for Forge's protected and private list internals.
     *
     * <p>
     * A bridge class cannot be placed in {@code cpw.mods.fml.client}: Forge ships its jar signed, and
     * the JVM refuses to load an unsigned class into that package. The names below come from the
     * shipped class file. A reflective string is not reobfuscated, so the remapped list-width field is
     * deliberately avoided and the public hit test is probed instead.
     */
    private static final Field FORGE_LEFT = forgeField("left");
    private static final Field FORGE_TOP = forgeField("top");
    private static final Field FORGE_HEADER_PADDING = forgeField("field_27261_r");
    private static final Field FORGE_BOTTOM = forgeField("bottom");
    private static final Field FORGE_SLOT_HEIGHT = forgeField("slotHeight");
    private static final Field FORGE_SCROLL_DISTANCE = forgeField("scrollDistance");
    private static final Method FORGE_APPLY_SCROLL_LIMITS = forgeMethod("applyScrollLimits");
    private static final Method FORGE_GET_SIZE = forgeMethod("getSize");
    private static final Method FORGE_ELEMENT_CLICKED = forgeMethod("elementClicked", int.class, boolean.class);

    private final List<GuiScrollingList> lists = new ArrayList<GuiScrollingList>();

    @Override
    public boolean supports(Object screen) {
        return screen != null && readable();
    }

    @Override
    public void collect(Object screen, UiNodeSink out) {
        discoverLists(screen, lists);
        for (int l = 0; l < lists.size(); l++) {
            GuiScrollingList list = lists.get(l);
            int count = entryCount(list);
            int left = left(list);
            int height = slotHeight(list);
            int right = left;
            for (int i = 0; i < count; i++) {
                int entryTop = entryTop(list, i);
                if (entryTop < 0) {
                    continue;
                }
                if (right <= left) {
                    // Every entry spans the same columns, so one bounded binary probe is enough.
                    right = entryRight(list, entryTop + height / 2, left);
                }
                out.accept(new ForgeEntryNode(list, i, left, right - left, height));
            }
        }
        // Reuse capacity next tick without retaining a closed Forge screen.
        lists.clear();
    }

    /** Forge rows are focus targets but deliberately never free-pointer snap targets. */
    @Override
    public void visitSnapCandidates(Object screen, RectSink out) {}

    private static Field forgeField(String name) {
        try {
            Field field = GuiScrollingList.class.getDeclaredField(name);
            field.setAccessible(true);
            return field;
        } catch (Exception absent) {
            return null;
        }
    }

    private static Method forgeMethod(String name, Class<?>... parameters) {
        try {
            Method method = GuiScrollingList.class.getDeclaredMethod(name, parameters);
            method.setAccessible(true);
            return method;
        } catch (Exception absent) {
            return null;
        }
    }

    /** Failure is intentionally silent and disables only this list family. */
    public static boolean readable() {
        return FORGE_LEFT != null && FORGE_TOP != null
            && FORGE_HEADER_PADDING != null
            && FORGE_BOTTOM != null
            && FORGE_SLOT_HEIGHT != null
            && FORGE_SCROLL_DISTANCE != null
            && FORGE_GET_SIZE != null
            && FORGE_ELEMENT_CLICKED != null;
    }

    private static boolean scrollable() {
        return FORGE_SCROLL_DISTANCE != null && FORGE_APPLY_SCROLL_LIMITS != null;
    }

    private static void discoverLists(Object screen, List<GuiScrollingList> found) {
        found.clear();
        for (Class<?> type = screen.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            Field[] fields = type.getDeclaredFields();
            for (int i = 0; i < fields.length; i++) {
                try {
                    fields[i].setAccessible(true);
                    Object value = fields[i].get(screen);
                    if (GuiScrollingList.class.isInstance(value) && !found.contains(value)) {
                        found.add(GuiScrollingList.class.cast(value));
                    }
                } catch (Exception ignored) {
                    // This list alone is omitted; controller pointer input remains available.
                }
            }
        }
    }

    public static int left(GuiScrollingList list) {
        return forgeInt(FORGE_LEFT, list);
    }

    private static int top(GuiScrollingList list) {
        return forgeInt(FORGE_TOP, list);
    }

    private static int bottom(GuiScrollingList list) {
        return forgeInt(FORGE_BOTTOM, list);
    }

    private static int slotHeight(GuiScrollingList list) {
        return forgeInt(FORGE_SLOT_HEIGHT, list);
    }

    private static int headerPadding(GuiScrollingList list) {
        return forgeInt(FORGE_HEADER_PADDING, list);
    }

    private static float scrollDistance(GuiScrollingList list) {
        try {
            return FORGE_SCROLL_DISTANCE.getFloat(list);
        } catch (Exception ignored) {
            return 0f;
        }
    }

    private static int forgeInt(Field field, GuiScrollingList list) {
        try {
            return field.getInt(list);
        } catch (Exception ignored) {
            return 0;
        }
    }

    public static int entryCount(GuiScrollingList list) {
        try {
            return (Integer) FORGE_GET_SIZE.invoke(list);
        } catch (Exception ignored) {
            return 0;
        }
    }

    /**
     * Top edge of an entry, or {@code -1} when its centre is outside the visible band.
     *
     * <p>
     * Arithmetic uses the list's own fields rather than searching through {@code func_27256_c}.
     * That hit test answers with a row for y positions at or below the first row, so clamping a search
     * to the list edge shifts a partly clipped marker into the next row's band. The focus then reads
     * back as the wrong row and an upward press can do nothing. Returning where Forge really draws
     * the entry avoids that mismatch. Centre visibility matches vanilla lists: half an entry at an
     * edge is not offered, and the next press scrolls the adjacent logical row into view.
     */
    public static int entryTop(GuiScrollingList list, int index) {
        int rowTop = entryRowTop(list, index);
        int centre = rowTop + slotHeight(list) / 2;
        if (centre < top(list) || centre > bottom(list)) {
            return -1;
        }
        return rowTop;
    }

    /** Middle of an entry whether or not it is currently visible. */
    public static int entryCentreY(GuiScrollingList list, int index) {
        return entryRowTop(list, index) + slotHeight(list) / 2;
    }

    private static int entryRowTop(GuiScrollingList list, int index) {
        return top(list) + headerPadding(list) + index * slotHeight(list) - (int) scrollDistance(list) + 4;
    }

    /**
     * Right edge found through the list's own hit test. The 1024-pixel cap is retained so a broken
     * hit test cannot turn a render tick into an unbounded search.
     */
    public static int entryRight(GuiScrollingList list, int probeY, int left) {
        int low = left;
        int high = left + 1024;
        while (low < high) {
            int mid = (low + high + 1) / 2;
            if (list.func_27256_c(mid, probeY) >= 0) {
                low = mid;
            } else {
                high = mid - 1;
            }
        }
        return low;
    }

    /**
     * Moves one row and lets Forge's own private limiter clamp the result.
     *
     * @return false when reflection is unavailable or the limiter clamps the request away entirely;
     *         a direction that visibly moved nothing must fall through to ordinary focus navigation
     */
    public static boolean scrollByRow(GuiScrollingList list, int direction) {
        if (!scrollable()) {
            return false;
        }
        float previous = 0f;
        boolean changed = false;
        try {
            previous = FORGE_SCROLL_DISTANCE.getFloat(list);
            FORGE_SCROLL_DISTANCE.setFloat(list, previous + direction * FORGE_SLOT_HEIGHT.getInt(list));
            changed = true;
            FORGE_APPLY_SCROLL_LIMITS.invoke(list);
            return FORGE_SCROLL_DISTANCE.getFloat(list) != previous;
        } catch (Exception refused) {
            if (changed) {
                try {
                    FORGE_SCROLL_DISTANCE.setFloat(list, previous);
                } catch (Exception ignored) {
                    // Pointer input remains usable even if best-effort rollback is refused.
                }
            }
            return false;
        }
    }

    private static void elementClicked(GuiScrollingList list, int index, boolean doubleClick) {
        try {
            FORGE_ELEMENT_CLICKED.invoke(list, index, doubleClick);
        } catch (Exception ignored) {
            // A list that refuses its protected operation simply does not respond.
        }
    }

    private static final class ForgeEntryNode implements UiNode {

        private final GuiScrollingList list;
        private final int index;
        private final int left;
        private final int width;
        private final int height;

        private ForgeEntryNode(GuiScrollingList list, int index, int left, int width, int height) {
            this.list = list;
            this.index = index;
            this.left = left;
            this.width = width;
            this.height = height;
        }

        @Override
        public float x() {
            return left;
        }

        @Override
        public float y() {
            return entryRowTop(list, index);
        }

        @Override
        public float width() {
            return width;
        }

        @Override
        public float height() {
            return height;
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
            int actual = list.func_27256_c(action.guiX, action.guiY);
            if (actual >= 0) {
                elementClicked(list, actual, false);
                if (action.doubleClick) {
                    elementClicked(list, actual, true);
                }
            }
            return true;
        }

        @Override
        public UiAdjust adjust(int units) {
            return UiAdjust.UNSUPPORTED;
        }

        @Override
        public int pageSize() {
            int visibleHeight = bottom(list) - top(list);
            return Math.max(1, visibleHeight / Math.max(1, slotHeight(list)));
        }

        @Override
        public UiReveal reveal(int step) {
            if (step == 0) {
                return UiReveal.UNSUPPORTED;
            }
            int current = list.func_27256_c((int) centreX(), (int) centreY());
            int adjacent = current + step;
            if (current < 0 || adjacent < 0 || adjacent >= entryCount(list)) {
                return UiReveal.AT_END;
            }
            if (entryTop(list, adjacent) >= 0) {
                return UiReveal.UNSUPPORTED;
            }
            return scrollByRow(list, step) ? UiReveal.MOVED : UiReveal.AT_END;
        }

        @Override
        public Object region() {
            return list;
        }

        @Override
        public Object identity() {
            return list;
        }
    }
}
