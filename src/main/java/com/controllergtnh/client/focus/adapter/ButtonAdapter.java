package com.controllergtnh.client.focus.adapter;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.SoundCategory;
import net.minecraft.client.gui.ControllerGtnhGuiBridge;
import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiOptionSlider;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.GuiScreenOptionsSounds;
import net.minecraft.client.settings.GameSettings;

import com.controllergtnh.client.focus.RectSink;
import com.controllergtnh.client.focus.ScreenAdapter;
import com.controllergtnh.client.focus.UiAction;
import com.controllergtnh.client.focus.UiAdjust;
import com.controllergtnh.client.focus.UiNode;
import com.controllergtnh.client.focus.UiNodeSink;
import com.controllergtnh.client.focus.UiReveal;
import com.controllergtnh.client.focus.UiRole;

import cpw.mods.fml.client.config.GuiSlider;

/** Screen buttons, including the native-unit adjustment behaviour of slider buttons. */
public final class ButtonAdapter implements ScreenAdapter {

    /** Reflection is cached because focus navigation asks this on every held-direction repeat. */
    private static final Map<Class<?>, Field> SLIDER_VALUE_FIELDS = new HashMap<Class<?>, Field>();

    private static boolean sliderReflectionWarning;

    /** One percent: what sound sliders display, and the floor for continuous options. */
    private static final float MIN_SLIDER_STEP = 0.01f;

    /** Step used for option sliders whose id is not an option ordinal. */
    private static final float LEGACY_SLIDER_STEP = 0.05f;

    private static final float[] STEP_PROBES = { 1f / 1024f, 1f / 512f, 1f / 256f, 1f / 128f, 1f / 64f, 1f / 32f,
        1f / 16f, 1f / 8f, 1f / 4f, 1f / 2f };

    @Override
    public boolean supports(Object screen) {
        return GuiScreen.class.isInstance(screen);
    }

    @Override
    public void collect(Object screen, UiNodeSink out) {
        List<GuiButton> buttons = ControllerGtnhGuiBridge.buttons(GuiScreen.class.cast(screen));
        if (buttons == null) {
            return;
        }
        for (int i = 0; i < buttons.size(); i++) {
            GuiButton button = buttons.get(i);
            if (button != null && button.visible && button.enabled) {
                out.accept(new ButtonNode(button));
            }
        }
    }

    @Override
    public void visitSnapCandidates(Object screen, RectSink out) {
        List<GuiButton> buttons = ControllerGtnhGuiBridge.buttons(GuiScreen.class.cast(screen));
        if (buttons == null) {
            return;
        }
        for (int i = 0; i < buttons.size(); i++) {
            GuiButton button = buttons.get(i);
            // A disabled button still occupies a useful visual target, but an invisible one does not.
            if (button != null && button.visible) {
                out.accept(button.xPosition, button.yPosition, button.width, button.height);
            }
        }
    }

    /** Adjusts a button by whole native slider units. */
    public static UiAdjust adjustButton(Minecraft mc, GuiButton button, int units) {
        if (units == 0 || !button.enabled || !button.visible) {
            return UiAdjust.UNSUPPORTED;
        }
        if (GuiSlider.class.isInstance(button)) {
            return adjustGuiSlider(GuiSlider.class.cast(button), units);
        }
        if (GuiOptionSlider.class.isInstance(button)) {
            Field valueField = sliderValueField(button.getClass());
            if (valueField == null) {
                warnSliderReflectionOnce(button.getClass());
                return UiAdjust.UNSUPPORTED;
            }
            try {
                float from = valueField.getFloat(button);
                GameSettings.Options option = GameSettings.Options.getEnumOptions(button.id);
                float step = option == null ? LEGACY_SLIDER_STEP : optionStep(option, from, units < 0 ? -1 : 1);
                return nudgeSlider(mc, button, from, step, units);
            } catch (Exception refused) {
                warnSliderReflectionOnce(button.getClass());
                return UiAdjust.UNSUPPORTED;
            }
        }
        if (isSoundSlider(mc, button)) {
            Field valueField = sliderValueField(button.getClass());
            if (valueField == null) {
                warnSliderReflectionOnce(button.getClass());
                return UiAdjust.UNSUPPORTED;
            }
            try {
                return nudgeSlider(mc, button, valueField.getFloat(button), MIN_SLIDER_STEP, units);
            } catch (Exception refused) {
                warnSliderReflectionOnce(button.getClass());
                return UiAdjust.UNSUPPORTED;
            }
        }
        return UiAdjust.UNSUPPORTED;
    }

    /** Moves a vanilla slider by whole steps, through the click vanilla itself applies. */
    private static UiAdjust nudgeSlider(Minecraft mc, GuiButton button, float from, float step, int units) {
        float target = clamp01(from + units * step);
        if (target == from) {
            return UiAdjust.AT_LIMIT;
        }
        // Rounding preserves up to one pixel of travel that truncation would lose, which can be the
        // entire one-unit step on a 150-pixel slider.
        int x = button.xPosition + 4 + Math.round(target * (button.width - 8));
        int y = button.yPosition + button.height / 2;
        button.mousePressed(mc, x, y);
        button.mouseReleased(x, y);
        return UiAdjust.MOVED;
    }

    /**
     * One minimum step of a vanilla option, as a fraction of the slider's travel.
     *
     * <p>
     * The step lives in the option's own units -- one degree of FOV, one chunk of render distance,
     * one level of mipmapping -- and the option snaps every value to it, so it cannot be read out.
     * It is measured instead: the option is asked what value a fraction more or less travel would
     * give, smallest fractions first, and the first fraction that changes the value is a step. That
     * follows the odd snapping rules for free, anisotropic filtering's round-up-to-a-power-of-two
     * included.
     *
     * @param direction +1 towards the option's maximum, -1 towards its minimum
     */
    public static float optionStep(GameSettings.Options option, float from, int direction) {
        float current = option.denormalizeValue(from);
        for (int i = 0; i < STEP_PROBES.length; i++) {
            float probe = clamp01(from + direction * STEP_PROBES[i]);
            if (probe != from && option.denormalizeValue(probe) != current) {
                return Math.max(STEP_PROBES[i], MIN_SLIDER_STEP);
            }
        }
        // Nothing that way, or an option that does not snap at all: one percent, which is the step
        // the percentage-labelled options display. The end of the range is caught by the clamp.
        return MIN_SLIDER_STEP;
    }

    private static UiAdjust adjustGuiSlider(GuiSlider slider, int units) {
        float step = forgeSliderStep(slider);
        double next = clamp01(slider.sliderValue + units * step);
        if (next == slider.sliderValue) {
            return UiAdjust.AT_LIMIT; // let the direction move focus off the end of the range
        }
        slider.sliderValue = next;
        slider.updateSlider(); // refreshes the label and tells the config entry, as a drag does
        return UiAdjust.MOVED;
    }

    /** One minimum step of a Forge slider, as a fraction of its travel. */
    public static float forgeSliderStep(GuiSlider slider) {
        double range = slider.maxValue - slider.minValue;
        if (!(range > 0d)) {
            return MIN_SLIDER_STEP;
        }
        double display = slider.showDecimal ? Math.pow(10d, -Math.max(0, Math.min(4, slider.precision))) : 1d;
        return (float) Math.max(display / range, (double) MIN_SLIDER_STEP);
    }

    /** Sound-category ids are slider ids only on the sound-options screen. */
    private static boolean isSoundSlider(Minecraft mc, GuiButton button) {
        if (mc == null || !GuiScreenOptionsSounds.class.isInstance(mc.currentScreen)) {
            return false;
        }
        SoundCategory[] categories = SoundCategory.values();
        for (int i = 0; i < categories.length; i++) {
            if (categories[i].getCategoryId() == button.id) {
                return true;
            }
        }
        return false;
    }

    /** Finds the one mutable float declared by either vanilla slider implementation. */
    private static Field sliderValueField(Class<?> sliderClass) {
        if (SLIDER_VALUE_FIELDS.containsKey(sliderClass)) {
            return SLIDER_VALUE_FIELDS.get(sliderClass);
        }
        Field value = null;
        Field[] fields = sliderClass.getDeclaredFields();
        for (int i = 0; i < fields.length; i++) {
            Field field = fields[i];
            int modifiers = field.getModifiers();
            if (field.getType() == Float.TYPE && !Modifier.isStatic(modifiers) && !Modifier.isFinal(modifiers)) {
                if (value != null) {
                    value = null;
                    break;
                }
                value = field;
            }
        }
        try {
            if (value != null) {
                value.setAccessible(true);
            }
        } catch (Exception refused) {
            value = null;
        }
        SLIDER_VALUE_FIELDS.put(sliderClass, value);
        return value;
    }

    private static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    private static double clamp01(double value) {
        return Math.max(0d, Math.min(1d, value));
    }

    static void warnSliderReflectionOnce(Class<?> sliderClass) {
        if (!sliderReflectionWarning) {
            sliderReflectionWarning = true;
            com.controllergtnh.proxy.CommonProxy.log
                .warn("Could not read " + sliderClass.getName() + "; controller left/right will navigate past it.");
        }
    }

    private static final class ButtonNode implements UiNode {

        private final GuiButton button;

        private ButtonNode(GuiButton button) {
            this.button = button;
        }

        @Override
        public float x() {
            return button.xPosition;
        }

        @Override
        public float y() {
            return button.yPosition;
        }

        @Override
        public float width() {
            return button.width;
        }

        @Override
        public float height() {
            return button.height;
        }

        @Override
        public UiRole role() {
            return UiRole.CONTROL;
        }

        @Override
        public boolean focusable() {
            return button.visible && button.enabled;
        }

        @Override
        public boolean snappable() {
            return button.visible;
        }

        @Override
        public boolean activate(UiAction action) {
            return false;
        }

        @Override
        public UiAdjust adjust(int units) {
            return adjustButton(Minecraft.getMinecraft(), button, units);
        }

        @Override
        public UiReveal reveal(int step) {
            return UiReveal.UNSUPPORTED;
        }

        @Override
        public Object identity() {
            return button;
        }
    }
}
