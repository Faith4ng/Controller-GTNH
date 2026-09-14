package com.controllergtnh.config;

import java.io.File;

import net.minecraftforge.common.config.Configuration;

/**
 * Forge config, read once at pre-init.
 *
 * <p>
 * There is deliberately <b>no key binding configuration here</b>. Every action is sent to
 * Minecraft by synthesising a press on whatever key the player already bound in the vanilla
 * menu (docs/DECISIONS.md N4), so rebinding happens in the vanilla controls screen and this
 * mod never owns a key code. What is left to tune is feel: dead zones, look speed, haptics.
 */
public final class ControllerSettings {

    private static final String CAT_GENERAL = "general";
    private static final String CAT_MOVEMENT = "movement";
    private static final String CAT_LOOK = "look";
    private static final String CAT_FEEDBACK = "feedback";
    private static final String CAT_DEBUG = "debug";

    public final File file;

    public boolean enabled = true;
    /** Ignore the physical keyboard while a pad key is held, so W does not double-fire. */
    public boolean exclusiveKeys = true;

    public double stickDeadzone = 0.20;
    /** Fraction of stick travel that counts as "fully committed" for a digital action. */
    public double stickActivation = 0.55;
    /** Walk on the inner part of the left stick and sprint on the outer part, with no click. */
    public boolean sprintOnStickEdge = false;
    /** How far the stick must travel before that outer ring counts. */
    public double sprintThreshold = 0.90;

    public double lookSpeed = 1.0;
    /** Pointer speed in GUIs, on top of the built-in gain. */
    public double guiCursorSpeed = 1.0;
    /**
     * Assisted cursor: a ring drawn around the pointer that drifts towards the button or slot it is
     * near. Off is the plain behaviour -- the system arrow, moved and clicked, with nothing added.
     * On by default, unlike the outer-ring sprint, because it is what makes a pad usable in a GUI
     * at all rather than a change to how something else already feels.
     */
    public boolean assistedCursor = true;
    /** How far, in GUI pixels, a button or slot starts pulling the pointer towards its centre. */
    public double snapRadius = 26.0;
    /**
     * Capture the mouse while a screen is open in a world, which is the only way 1.7.10 will hide
     * the arrow. Not done in the main menu on purpose: a grabbed pointer there would leave a player
     * with no way to click Options if anything went wrong with the pad.
     */
    public boolean hidePointer = true;
    /**
     * Move a highlight between buttons and slots with the stick, the way a console game does, instead
     * of steering a free pointer. Off falls back to the pointer and its snapping.
     */
    public boolean focusNavigation = true;
    public boolean invertLookY = false;
    /** Use the right trackpad for look even when the IMU is streaming. */
    public boolean preferTrackpadLook = true;

    public boolean hapticsEnabled = true;
    public double hurtHapticStrength = 0.8;
    /** Milliseconds of rumble after taking damage. */
    public int hurtHapticMillis = 140;

    /** Drive the game from {@link com.controllergtnh.api.FakeBackend} instead of hardware. */
    public boolean devFakeBackend = false;
    public boolean logDiagnostics = false;

    public ControllerSettings(File file) {
        this.file = file;
    }

    /**
     * The object the in-game config screen edits. Shared so that the screen and the mod talk about
     * the same values rather than each keeping a copy (Forge only enables the mod list's Config
     * button when a {@code guiFactory} is declared, and that screen needs a Configuration).
     */
    private static Configuration shared;

    public static Configuration sharedConfiguration() {
        return shared;
    }

    public void load() {
        Configuration cfg;
        if (shared == null) {
            // The constructor reads the file, creating it with defaults if it is not there yet.
            cfg = new Configuration(file);
            shared = cfg;
        } else {
            // Reached from the config screen's Done button. Save first: those edits are in this
            // object in memory, and load() rebuilds the categories from the file on disk.
            cfg = shared;
            cfg.save();
            cfg.load();
        }
        cfg.load();
        try {
            enabled = cfg
                .get(
                    CAT_GENERAL,
                    "enabled",
                    true,
                    "Master switch. With it off no controller is ever opened, so the mod costs nothing.")
                .getBoolean(true);
            exclusiveKeys = cfg.get(
                CAT_GENERAL,
                "exclusiveKeyInjection",
                true,
                "When the pad holds an action whose key is also physically bound, ignore the keyboard for that key. Turn off only to debug double input.")
                .getBoolean(true);
            stickDeadzone = cfg
                .get(
                    CAT_MOVEMENT,
                    "stickDeadzone",
                    0.20,
                    "Radial dead zone applied to both sticks before any action is read from them.")
                .getDouble(0.20);
            stickActivation = cfg
                .get(
                    CAT_MOVEMENT,
                    "stickActivation",
                    0.55,
                    "How far the stick must move for a digital action (walk, sneak) to count as pressed.")
                .getDouble(0.55);
            sprintOnStickEdge = cfg.get(
                CAT_MOVEMENT,
                "sprintOnStickEdge",
                false,
                "Push the left stick past sprintThreshold to sprint, instead of clicking it. Off by default: it changes how walking feels everywhere, not just while sprinting.")
                .getBoolean(false);
            sprintThreshold = cfg
                .get(
                    CAT_MOVEMENT,
                    "sprintThreshold",
                    0.90,
                    "Stick travel that counts as the outer ring, when sprintOnStickEdge is on.")
                .getDouble(0.90);
            lookSpeed = cfg
                .get(
                    CAT_LOOK,
                    "lookSpeed",
                    1.0,
                    "Multiplier on top of the vanilla mouse sensitivity, not a replacement for it.")
                .getDouble(1.0);
            assistedCursor = cfg.get(
                CAT_LOOK,
                "assistedCursor",
                true,
                "Draw a ring around the pointer in menus and inventories, and let it drift towards the button or slot it is near. Off returns to the plain arrow with no snapping.")
                .getBoolean(true);
            hidePointer = cfg.get(
                CAT_LOOK,
                "hidePointer",
                true,
                "Hide the system arrow while a screen is open in a world, by capturing the mouse. Buttons stop responding to hover, because a captured mouse reports movement rather than a position. Never applied in the main menu, so there is always a way back.")
                .getBoolean(true);
            focusNavigation = cfg.get(
                CAT_LOOK,
                "focusNavigation",
                true,
                "Move a highlight from button to button and slot to slot with the right stick, the way a console game does. Off returns to a free-moving pointer.")
                .getBoolean(true);
            snapRadius = cfg.get(
                CAT_LOOK,
                "snapRadius",
                26.0,
                "How close the pointer must be, in GUI pixels, before a button or slot pulls it. The pull is weak on purpose: the stick always wins.")
                .getDouble(26.0);
            invertLookY = cfg.get(CAT_LOOK, "invertY", false, "Invert vertical look.")
                .getBoolean(false);
            guiCursorSpeed = cfg
                .get(
                    CAT_LOOK,
                    "guiCursorSpeed",
                    1.0,
                    "How fast the controller moves the pointer in menus and inventories.")
                .getDouble(1.0);
            preferTrackpadLook = cfg.get(
                CAT_LOOK,
                "preferTrackpad",
                true,
                "Right trackpad steers the camera while a finger is on it, and the right stick takes over when it is not. Turn this off to use the stick only.")
                .getBoolean(true);
            hapticsEnabled = cfg
                .get(CAT_FEEDBACK, "haptics", true, "Send rumble to the controller when it supports it.")
                .getBoolean(true);
            hurtHapticStrength = cfg
                .get(CAT_FEEDBACK, "hurtStrength", 0.8, "0..1 rumble amplitude when the player takes damage.")
                .getDouble(0.8);
            hurtHapticMillis = cfg.get(CAT_FEEDBACK, "hurtMillis", 140, "How long that pulse lasts.", 0, 2000)
                .getInt(140);
            devFakeBackend = cfg
                .get(
                    CAT_DEBUG,
                    "fakeBackend",
                    false,
                    "Use the scripted backend. Lets the Minecraft-side logic run with no hardware and no driver.")
                .getBoolean(false);
            logDiagnostics = cfg.get(
                CAT_DEBUG,
                "logDiagnostics",
                false,
                "Every 5 s log report counts, seq continuity and battery. The Triton link measures ~265 Hz; a seq gap means frames are being mis-framed, not dropped by the controller.")
                .getBoolean(false);
        } finally {
            cfg.save();
        }
        clamp();
    }

    private void clamp() {
        stickDeadzone = bounded(stickDeadzone, 0.0, 0.9);
        stickActivation = bounded(stickActivation, 0.05, 1.0);
        sprintThreshold = bounded(sprintThreshold, 0.1, 1.0);
        lookSpeed = bounded(lookSpeed, 0.05, 8.0);
        guiCursorSpeed = bounded(guiCursorSpeed, 0.1, 5.0);
        snapRadius = bounded(snapRadius, 0.0, 80.0);
        hurtHapticStrength = bounded(hurtHapticStrength, 0.0, 1.0);
        if (hurtHapticMillis < 0) {
            hurtHapticMillis = 0;
        }
    }

    private static double bounded(double v, double lo, double hi) {
        if (Double.isNaN(v)) {
            return lo;
        }
        return v < lo ? lo : (v > hi ? hi : v);
    }
}
