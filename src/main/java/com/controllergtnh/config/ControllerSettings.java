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

    public double stickDeadzone = 0.20;
    /** Fraction of stick travel that counts as "fully committed" for a digital action. */
    public double stickActivation = 0.55;
    /** Walk on the inner part of the left stick and sprint on the outer part, with no click. */
    public boolean sprintOnStickEdge = false;
    /** How far the stick must travel before that outer ring counts. */
    public double sprintThreshold = 0.90;

    public double lookSpeed = 1.0;
    /** Effective horizontal camera degrees per second at full right-stick deflection. */
    public double stickLookSpeed = 220.0;
    /** Independent scaled radial dead zone for right-stick camera movement. */
    public double stickLookDeadzone = 0.15;
    /** Right-stick response exponent; values above one retain fine control near the centre. */
    public double stickLookCurve = 1.5;
    /** Right-stick pitch speed as a ratio of yaw speed. */
    public double verticalLookRatio = 0.85;
    /** Pointer speed in GUIs, on top of the built-in gain. */
    public double guiCursorSpeed = 1.0;
    /**
     * Screen widths one full sweep of the controller's trackpad covers, before the cursor speed
     * multiplier. Relative to the screen on purpose: a fixed number of GUI pixels is half a screen at
     * one GUI scale and two at the next, which is how the trackpad came to feel far faster than the
     * stick beside it.
     */
    public double guiPadSweeps = 1.0;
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
     * Hide the system arrow while a screen is open, by binding a transparent native cursor. Not a
     * capture: a captured pointer cannot be placed, and the game draws its slot highlight, tooltip and
     * carried stack from the pointer position, so capturing it is what put the game's idea of the
     * pointer wherever the physical mouse had last been left.
     */
    public boolean hidePointer = true;
    /**
     * Move a highlight between buttons and slots with the stick, the way a console game does, instead
     * of steering a free pointer. Off falls back to the pointer and its snapping.
     */
    public boolean focusNavigation = true;
    /** Let focus navigation include visible vanilla 1.7.10 text fields. */
    public boolean focusTextFields = false;
    public boolean invertLookY = false;
    /** Use the right trackpad for look even when the IMU is streaming. */
    public boolean preferTrackpadLook = true;

    public boolean hapticsEnabled = true;
    public double hurtHapticStrength = 0.8;
    /** Milliseconds of rumble after taking damage. */
    public int hurtHapticMillis = 140;

    /** Drive the game from the scripted {@link com.controllergtnh.client.DevSignalBackend} instead of hardware. */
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
    private static ControllerSettings sharedSettings;

    public static Configuration sharedConfiguration() {
        return shared;
    }

    /** The live settings object reloaded by the config screen's Done event. */
    public static ControllerSettings sharedSettings() {
        return sharedSettings;
    }

    public void load() {
        sharedSettings = this;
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
            stickDeadzone = cfg
                .get(CAT_MOVEMENT, "stickDeadzone", 0.20, "Radial dead zone for left-stick digital movement actions.")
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
            stickLookSpeed = cfg.get(
                CAT_LOOK,
                "stickLookSpeed",
                220.0,
                "Effective horizontal camera degrees per second at full deflection when vanilla mouse sensitivity is 50% and lookSpeed is 1.0.")
                .getDouble(220.0);
            stickLookDeadzone = cfg.get(
                CAT_LOOK,
                "stickLookDeadzone",
                0.15,
                "Independent radial dead zone for right-stick look; travel outside it is scaled back to the full 0..1 range.")
                .getDouble(0.15);
            stickLookCurve = cfg
                .get(
                    CAT_LOOK,
                    "stickLookCurve",
                    1.5,
                    "Right-stick response curve exponent; values above 1 retain fine control near the centre.")
                .getDouble(1.5);
            verticalLookRatio = cfg
                .get(
                    CAT_LOOK,
                    "verticalLookRatio",
                    0.85,
                    "Right-stick pitch speed divided by yaw speed; this does not affect trackpad look.")
                .getDouble(0.85);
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
                "Hide the system arrow while a screen is open, by binding a transparent cursor. The pointer keeps working and keeps being placed on the focus, so the game's own highlight still follows. It comes back as soon as the mouse, the laptop touchpad or the controller's own touchpad is used, and turning the mod off on this screen hands the arrow back straight away.")
                .getBoolean(true);
            focusNavigation = cfg.get(
                CAT_LOOK,
                "focusNavigation",
                true,
                "Move a highlight from button to button and slot to slot with the right stick, the way a console game does. Off returns to a free-moving pointer.")
                .getBoolean(true);
            focusTextFields = cfg.get(
                CAT_LOOK,
                "focusTextFields",
                false,
                "Include visible vanilla text fields in focus navigation. Disabled by default; Minecraft 1.7.10 exposes visibility but not whether a text field is enabled.")
                .getBoolean(false);
            snapRadius = cfg.get(
                CAT_LOOK,
                "snapRadius",
                26.0,
                "How close the pointer must be, in GUI pixels, before a button or slot pulls it. The pull is weak on purpose: the stick always wins.")
                .getDouble(26.0);
            invertLookY = cfg.get(CAT_LOOK, "invertY", false, "Invert vertical look.")
                .getBoolean(false);
            guiCursorSpeed = cfg.get(
                CAT_LOOK,
                "guiCursorSpeed",
                1.0,
                "How fast the controller moves the pointer in menus and inventories, scaling the stick and the trackpad together.")
                .getDouble(1.0);
            guiPadSweeps = cfg.get(
                CAT_LOOK,
                "guiPadSweeps",
                1.0,
                "How much of the screen one full sweep of the right trackpad covers. One is the mapping a laptop touchpad uses, where crossing the whole pad crosses the whole screen. Lower is slower and finer; the stick has its own speed and is unaffected.")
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
        stickLookSpeed = bounded(stickLookSpeed, 30.0, 600.0);
        stickLookDeadzone = bounded(stickLookDeadzone, 0.0, 0.5);
        stickLookCurve = bounded(stickLookCurve, 1.0, 3.0);
        verticalLookRatio = bounded(verticalLookRatio, 0.25, 1.5);
        guiCursorSpeed = bounded(guiCursorSpeed, 0.1, 5.0);
        guiPadSweeps = bounded(guiPadSweeps, 0.1, 3.0);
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
