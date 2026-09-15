package com.controllergtnh.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.ControllerGtnhGuiBridge;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraftforge.client.event.GuiScreenEvent;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;

import com.controllergtnh.api.ControllerState;
import com.controllergtnh.api.DeviceBackend;
import com.controllergtnh.config.ControllerSettings;
import com.controllergtnh.triton.TritonBackend;
import com.controllergtnh.triton.TritonProtocol;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent.ClientTickEvent;
import cpw.mods.fml.common.gameevent.TickEvent.Phase;
import cpw.mods.fml.common.gameevent.TickEvent.RenderTickEvent;

/**
 * The only place the controller meets Minecraft.
 *
 * <p>
 * Runs on the client tick, in the START phase, so the input it synthesises is visible to
 * the same tick's player update rather than arriving one tick late.
 *
 * <p>
 * Deliberately small: it moves a joystick reading into key presses and a camera delta,
 * reopens a vanished device on a slow retry, and keeps the firmware guard alive. Protocol
 * detail stays behind {@link DeviceBackend}; nothing here knows what a report looks like.
 */
public final class ControllerInputHandler {

    /** Re-probe for a controller every 5 s: hot-plug without a 265 Hz hunt on the game thread. */
    private static final int RETRY_TICKS = 100;
    private static final int DIAGNOSTIC_TICKS = 100;

    private final ControllerSettings settings;
    private BackendProvider provider;
    private final LookControl look = new LookControl();
    private final GuiNavigator guiNav = new GuiNavigator();

    private DeviceBackend backend;
    private GameKeyInjector keys;
    private int lastHurtTime;
    private long hapticUntilMs;
    private boolean menuWasDown;
    private int retryCountdown;
    private int diagnosticCountdown;
    private boolean loggedUnavailable;
    /**
     * Whether the scripted backend was allowed to run on the previous tick; the rising edge
     * starts a fresh run.
     */
    private boolean devScriptCouldRun;
    /**
     * Buttons seen since the last diagnostic line; a press between two samples is otherwise
     * invisible, and "the log shows nothing" would be mistaken for "the controller sent nothing".
     */
    private int buttonsSinceLastLog;

    /**
     * Rising edges per button bit since the last diagnostic line, plus the previous sample's bits
     * to detect them. A count answers "did my press arrive, and how many times", which a bitmask OR
     * could not: three presses and one held press look identical to it.
     */
    private final int[] buttonPresses = new int[32];

    private int previousButtons;

    /** Timestamp of the previous rendered frame, so stick look does not depend on frame rate. */
    private long lastRenderMs;

    /** Ticks before a held d-pad direction steps the hotbar again, and between repeats. */
    private static final int HOTBAR_REPEAT_DELAY = 8;

    private static final int HOTBAR_REPEAT_RATE = 4;

    private boolean dpadLeftWasDown;

    private boolean dpadRightWasDown;

    private int hotbarRepeatCountdown;

    /** Previous state of the inventory button, to catch the edge that closes a screen. */
    private boolean inventoryWasDown;

    /** Held from the moment the inventory button closes a screen until it is released again. */
    private boolean suppressInventory;

    public ControllerInputHandler(ControllerSettings settings, BackendProvider provider) {
        this.settings = settings;
        this.provider = provider;
    }

    @SubscribeEvent
    public void onClientTick(ClientTickEvent event) {
        if (event.phase != Phase.START || !settings.enabled) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.gameSettings == null) {
            return;
        }
        if (keys == null) {
            keys = new GameKeyInjector(mc.gameSettings);
        }
        if (!ensureBackend()) {
            keys.releaseAll();
            look.reset();
            return;
        }

        // The Triton firmware re-enables its mouse emulation ~8 s after our last refresh; the
        // backend throttles this to its own cadence, so calling it every tick is free.
        if (!backend.refreshGuard() && !settings.devFakeBackend) {
            com.controllergtnh.proxy.CommonProxy.log.warn("Controller guard refresh failed; dropping the device.");
            backend.close();
            backend = null;
            retryCountdown = RETRY_TICKS;
            return;
        }

        boolean guiOpen = mc.currentScreen != null;
        boolean inWorld = mc.inGameHasFocus && mc.thePlayer != null;
        driveDevScript(guiOpen, inWorld);

        backend.poll();
        ControllerState s = backend.state();
        buttonsSinceLastLog |= s.buttons;
        int rising = s.buttons & ~previousButtons;
        for (int bit = 0; bit < 32; bit++) {
            if ((rising & (1 << bit)) != 0) {
                buttonPresses[bit]++;
            }
        }
        previousButtons = s.buttons;

        // Before sampling, not after: closing a screen must not queue an inventory press, because
        // the isPressed() loop that opens the inventory runs later in this same tick, and a queued
        // press cannot be recalled once it is there.
        applyInventoryToggle(mc, s, guiOpen);
        keys.setInventorySuppressed(suppressInventory);
        keys.logInjections = settings.logDiagnostics;
        keys.sample(s, settings, !guiOpen);
        keys.commit();

        if (inWorld) {
            applyHaptics(mc);
        }
        if (guiOpen) {
            // A screen owns the pointer and the camera must stay put: turning the view behind an
            // open inventory is exactly the kind of thing that makes a controller feel broken.
            look.reset();
            // Buttons only here; the pointer is moved from onRenderTick so it keeps up with the
            // mouse instead of stepping twenty times a second.
            guiNav.update(mc, s, settings);
        } else {
            guiNav.reset();
            if (!inWorld) {
                look.reset();
            }
            // In the world the camera is driven from onRenderTick instead, because twenty ticks a
            // second is a visibly steppy camera while the mouse runs at frame rate.
        }
        applyMenuToggle(mc, s, guiOpen);
        applyHotbarStep(mc, s, guiOpen);
        maybeLogDiagnostics(s);
    }

    /**
     * Drives the camera once per rendered frame.
     *
     * <p>
     * The controller reports at roughly 250 Hz and the mouse path in {@code EntityRenderer} also runs
     * per frame, so reading the pad only on the twenty-tick loop threw most of those samples away and
     * left the camera moving in visible steps. Polling here as well as on the tick keeps the newest
     * report in hand for every frame, and the stick path scales by real frame time so its speed does
     * not depend on frame rate.
     */
    @SubscribeEvent
    public void onRenderTick(RenderTickEvent event) {
        if (event.phase != Phase.END || !settings.enabled || backend == null) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc == null || mc.thePlayer == null) {
            lastRenderMs = 0L;
            return;
        }
        boolean inGui = mc.currentScreen != null;
        if (!inGui && !mc.inGameHasFocus) {
            lastRenderMs = 0L;
            return;
        }
        backend.poll();
        long now = Minecraft.getSystemTime();
        float seconds = lastRenderMs == 0L ? 0.016f : (now - lastRenderMs) / 1000f;
        lastRenderMs = now;
        if (seconds <= 0f || seconds > 0.1f) {
            seconds = 0.016f; // after a stall, do not lurch
        }
        if (inGui) {
            capturePointer(mc);
            // Same reason as the camera: the pointer has to move on the frame. In focus mode this
            // returns immediately, because the pointer is placed on the focus by the tick instead.
            guiNav.updatePointer(mc, backend.state(), settings, seconds);
        } else {
            applyLook(mc, backend.state(), seconds);
        }
    }

    /**
     * Hides the system arrow by capturing the mouse, which is the only mechanism available.
     *
     * <p>
     * 1.7.10 has no cursor API and Minecraft deliberately does not grab the mouse in a GUI, so
     * asking LWJGL to capture it is the one lever that hides the pointer. Minecraft itself releases
     * it when the screen closes -- it grabs the mouse again for the world -- so nothing here ever
     * calls setGrabbed(false), because doing that on the way out would unlock the camera.
     *
     * <p>
     * Applied everywhere except one screen: Forge's config GUI is the way out of a controller that has
     * stopped working, so its pointer is always left visible and reachable. Anywhere else a captured
     * pointer is a nuisance at worst, because the pad can still drive every control on screen.
     */
    private void capturePointer(Minecraft mc) {
        if (!settings.hidePointer || isConfigScreen(mc)) {
            return;
        }
        if (!Display.isActive()) {
            // The window is in the background, so whoever is using the mouse is using it elsewhere.
            // A grabbed pointer is grabbed for the whole desktop, not just for this window, so
            // release it here; the next frame of actual play grabs it straight back.
            if (Mouse.isGrabbed() && mc.currentScreen != null) {
                Mouse.setGrabbed(false);
            }
            return;
        }
        if (!Mouse.isGrabbed()) {
            Mouse.setGrabbed(true);
        }
    }

    /**
     * True on Forge's config screen, which is deliberately exempt from pointer capture.
     *
     * <p>
     * It is the one screen a player may need the real mouse on: turning the mod off from here is how a
     * controller that has stopped cooperating gets fixed, and it is not somewhere to hide the pointer
     * on a guess about whether the pad still works.
     */
    private static boolean isConfigScreen(Minecraft mc) {
        return mc.currentScreen instanceof cpw.mods.fml.client.config.GuiConfig;
    }

    /**
     * Draws the assisted cursor's highlight over whatever screen is open.
     *
     * <p>
     * A post-draw event rather than a frame event, because anything drawn from the frame would end
     * up underneath the screen the game is about to paint.
     */
    @SubscribeEvent
    public void onDrawScreen(GuiScreenEvent.DrawScreenEvent.Post event) {
        if (!settings.enabled || !settings.assistedCursor || event.gui == null) {
            return;
        }
        guiNav.drawHighlight(event.gui);
    }

    /**
     * Drives the scripted backend's single run.
     *
     * <p>
     * It plays only in the world and never while a screen is open: its A taps reach the GUI
     * navigator as clicks wherever the pointer happens to be, which is a ghost operating the menu
     * on the player's behalf. Leaving and re-entering the world starts a fresh run, so the
     * demonstration is repeatable without ever looping.
     */
    private void driveDevScript(boolean guiOpen, boolean inWorld) {
        if (!(backend instanceof DevSignalBackend)) {
            devScriptCouldRun = false;
            return;
        }
        DevSignalBackend dev = (DevSignalBackend) backend;
        boolean couldRun = inWorld && !guiOpen;
        if (!couldRun) {
            dev.stop();
        } else if (!devScriptCouldRun) {
            dev.restart();
        }
        devScriptCouldRun = couldRun;
    }

    /**
     * Swap in a different provider and drop whatever device is open, so a config change takes
     * effect on the next tick instead of at the next launch.
     */
    public void useProvider(BackendProvider replacement) {
        if (backend != null) {
            backend.close();
            backend = null;
        }
        provider = replacement;
        // Retry at once rather than waiting out the backoff, and let the new provider speak for
        // itself in the log even if the old one already reported that nothing was there.
        retryCountdown = 0;
        loggedUnavailable = false;
        devScriptCouldRun = false;
    }

    private boolean ensureBackend() {
        if (backend != null) {
            if (backend.isPresent()) {
                return true;
            }
            com.controllergtnh.proxy.CommonProxy.log.info("Controller disappeared: " + backend.name());
            backend.close();
            backend = null;
            retryCountdown = RETRY_TICKS;
        }
        if (retryCountdown > 0) {
            retryCountdown--;
            return false;
        }
        retryCountdown = RETRY_TICKS;
        DeviceBackend candidate = provider.create();
        if (candidate == null) {
            if (!loggedUnavailable) {
                loggedUnavailable = true;
                com.controllergtnh.proxy.CommonProxy.log.info(
                    "No controller backend available; "
                        + "set debug.fakeBackend=true to exercise the input path without hardware.");
            }
            return false;
        }
        if (!candidate.open()) {
            candidate.close();
            return false;
        }
        backend = candidate;
        loggedUnavailable = false;
        com.controllergtnh.proxy.CommonProxy.log.info("Controller online: " + backend.name());
        return true;
    }

    /** Names for the diagnostic line, so press counts read without a bitmask table to hand. */
    private static String buttonName(int bit) {
        switch (1 << bit) {
            case 0x1:
                return "A";
            case 0x2:
                return "B";
            case 0x4:
                return "X";
            case 0x8:
                return "Y";
            case 0x10:
                return "QAM";
            case 0x20:
                return "R3";
            case 0x40:
                return "View";
            case 0x80:
                return "R4";
            case 0x100:
                return "R5";
            case 0x200:
                return "R1";
            case 0x400:
                return "DpadDown";
            case 0x800:
                return "DpadRight";
            case 0x1000:
                return "DpadLeft";
            case 0x2000:
                return "DpadUp";
            case 0x4000:
                return "Menu";
            case 0x8000:
                return "L3";
            case 0x10000:
                return "Steam";
            case 0x20000:
                return "L4";
            case 0x40000:
                return "L5";
            case 0x80000:
                return "L1";
            case 0x100000:
                return "StickRTouch";
            case 0x200000:
                return "PadTouch";
            case 0x400000:
                return "PadClick";
            case 0x800000:
                return "R2click";
            case 0x1000000:
                return "StickLTouch";
            case 0x2000000:
                return "PadLTouch";
            case 0x4000000:
                return "PadLClick";
            case 0x8000000:
                return "L2click";
            case 0x10000000:
                return "GripR";
            case 0x20000000:
                return "GripL";
            default:
                return "bit" + bit;
        }
    }

    private static String round(float v) {
        return String.format(java.util.Locale.ROOT, "%.3f", v);
    }

    private void applyLook(Minecraft mc, ControllerState s, float seconds) {
        look.update(
            s,
            settings.preferTrackpadLook,
            seconds,
            settings.stickLookSpeed,
            settings.stickLookDeadzone,
            settings.stickLookCurve,
            settings.verticalLookRatio);
        float yaw = look.consumeYaw();
        float pitch = look.consumePitch();
        if (yaw == 0f && pitch == 0f) {
            return;
        }
        float scale = LookControl.sensitivityScale(mc.gameSettings.mouseSensitivity) * (float) settings.lookSpeed;
        float invert = settings.invertLookY ? -1f : 1f;
        // Entity.setAngles(yaw, pitch) takes mouse-input units and internally multiplies them by
        // LookControl.ENTITY_ANGLE_SCALE. Its pitch argument is signed the same way the mouse's is:
        // positive looks up, because setAngles *subtracts* it from rotationPitch. Passing -pitch
        // here made the camera move opposite to the stick.
        mc.thePlayer.setAngles(yaw * scale, pitch * scale * invert);
    }

    private void applyHaptics(Minecraft mc) {
        if (!settings.hapticsEnabled) {
            return;
        }
        long now = Minecraft.getSystemTime();
        if (mc.thePlayer.hurtTime > lastHurtTime) {
            hapticUntilMs = now + settings.hurtHapticMillis;
        }
        lastHurtTime = mc.thePlayer.hurtTime;
        boolean ringing = now < hapticUntilMs;
        backend.setHaptics(
            ringing ? (float) settings.hurtHapticStrength : 0f,
            ringing ? (float) settings.hurtHapticStrength : 0f);
    }

    /**
     * Menu button opens and closes the pause screen. This is the one action that has no
     * vanilla key binding behind it, so it goes straight to {@code displayGuiScreen}; the
     * D-pad cursor and list scrolling need synthesised key events and are not here yet.
     */
    private void applyMenuToggle(Minecraft mc, ControllerState s, boolean guiOpen) {
        boolean menu = (s.buttons & TritonProtocol.BTN_RIGHT_SMALL) != 0;
        if (menu == menuWasDown) {
            return;
        }
        menuWasDown = menu;
        if (!menu) {
            return;
        }
        // One press, one edge, and only this method sees it -- the GUI navigator no longer looks at
        // Menu at all, so a single press cannot both open the screen and close it again.
        if (guiOpen) {
            // Ask the screen to close itself rather than clearing it, so "are you sure" prompts
            // still get their say.
            ControllerGtnhGuiBridge.key(mc.currentScreen, '\0', 1);
        } else if (mc.inGameHasFocus && mc.thePlayer != null) {
            mc.displayGuiScreen(new GuiIngameMenu());
        }
    }

    /**
     * The d-pad's left and right step through the held item, doing what the mouse wheel does.
     *
     * <p>
     * Not a key press: the wheel is not a key, and Minecraft applies it by calling
     * {@code changeCurrentItem}, which wraps around the nine slots and sends the packet that tells the
     * server what is now in hand. Calling the same method gets the same behaviour, wrap and packet
     * included, rather than approximating it with the number keys.
     */
    private void applyHotbarStep(Minecraft mc, ControllerState s, boolean guiOpen) {
        boolean left = (s.buttons & TritonProtocol.BTN_DPAD_LEFT) != 0;
        boolean right = (s.buttons & TritonProtocol.BTN_DPAD_RIGHT) != 0;
        if (guiOpen || mc.thePlayer == null || !mc.inGameHasFocus) {
            dpadLeftWasDown = left;
            dpadRightWasDown = right;
            hotbarRepeatCountdown = 0;
            return;
        }
        int step = 0;
        if (left && !dpadLeftWasDown) {
            step = 1; // wheel up: the previous slot
            hotbarRepeatCountdown = HOTBAR_REPEAT_DELAY;
        } else if (right && !dpadRightWasDown) {
            step = -1; // wheel down: the next one
            hotbarRepeatCountdown = HOTBAR_REPEAT_DELAY;
        } else if (left || right) {
            // Held: step again on a delay, because nine slots is a long way to press nine times.
            if (--hotbarRepeatCountdown <= 0) {
                step = left ? 1 : -1;
                hotbarRepeatCountdown = HOTBAR_REPEAT_RATE;
            }
        }
        if (step != 0) {
            mc.thePlayer.inventory.changeCurrentItem(step);
        }
        dpadLeftWasDown = left;
        dpadRightWasDown = right;
    }

    /**
     * Lets the inventory button close a screen as well as open one.
     *
     * <p>
     * In the world the injected key binding is enough: Minecraft polls {@code isPressed()} itself.
     * With a screen open it is not, because GuiContainer only closes on a real {@code keyTyped}
     * event, so the close has to be requested explicitly.
     */
    private void applyInventoryToggle(Minecraft mc, ControllerState s, boolean guiOpen) {
        boolean down = (s.buttons & TritonProtocol.BTN_Y) != 0;
        if (down && !inventoryWasDown && guiOpen) {
            // Minecraft reopens the inventory from the isPressed() poll in this very tick, so the
            // key has to stop reading as held before the screen goes away. Otherwise the close is
            // undone immediately and the button appears to only ever open inventories.
            suppressInventory = true;
            keys.release(GameKeyInjector.INVENTORY);
            ControllerGtnhGuiBridge.close(mc);
        }
        if (!down) {
            suppressInventory = false;
        }
        inventoryWasDown = down;
    }

    private void maybeLogDiagnostics(ControllerState s) {
        if (!settings.logDiagnostics) {
            return;
        }
        if (--diagnosticCountdown > 0) {
            return;
        }
        diagnosticCountdown = DIAGNOSTIC_TICKS;
        StringBuilder presses = new StringBuilder();
        for (int bit = 0; bit < 32; bit++) {
            if (buttonPresses[bit] > 0) {
                presses.append(' ')
                    .append(buttonName(bit))
                    .append('=')
                    .append(buttonPresses[bit]);
                buttonPresses[bit] = 0;
            }
        }
        com.controllergtnh.proxy.CommonProxy.log.info(
            "input: presses=[" + presses
                + " ] held=0x"
                + Integer.toHexString(buttonsSinceLastLog)
                + " stickL=("
                + round(s.stickLeftX)
                + ","
                + round(s.stickLeftY)
                + ")"
                + " stickR=("
                + round(s.stickRightX)
                + ","
                + round(s.stickRightY)
                + ")"
                + " trg=("
                + round(s.triggerLeft)
                + ","
                + round(s.triggerRight)
                + ")"
                + " padR=("
                + round(s.padRightX)
                + ","
                + round(s.padRightY)
                + ","
                + round(s.padRightPressure)
                + ")");
        buttonsSinceLastLog = 0;
        if (backend instanceof TritonBackend) {
            TritonBackend t = (TritonBackend) backend;
            com.controllergtnh.proxy.CommonProxy.log.info(
                "triton: " + t.stream()
                    .diagnostics() + " battery=" + t.batteryLevel() + "% imu=" + t.isImuEnabled());
        } else {
            com.controllergtnh.proxy.CommonProxy.log.info("backend: " + backend.name());
        }
    }
}
