package com.controllergtnh.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiIngameMenu;

import com.controllergtnh.api.ControllerState;
import com.controllergtnh.api.DeviceBackend;
import com.controllergtnh.config.ControllerSettings;
import com.controllergtnh.triton.TritonBackend;
import com.controllergtnh.triton.TritonProtocol;

import cpw.mods.fml.common.eventhandler.SubscribeEvent;
import cpw.mods.fml.common.gameevent.TickEvent.ClientTickEvent;
import cpw.mods.fml.common.gameevent.TickEvent.Phase;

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

        keys.sample(s, settings, !guiOpen);
        keys.commit();

        if (inWorld) {
            applyHaptics(mc);
        }
        if (guiOpen) {
            // A screen owns the pointer and the camera must stay put: turning the view behind an
            // open inventory is exactly the kind of thing that makes a controller feel broken.
            look.reset();
            guiNav.update(mc, s, settings, 0.05f);
        } else {
            guiNav.reset();
            if (inWorld) {
                applyLook(mc, s);
            } else {
                look.reset();
            }
        }
        applyMenuToggle(mc, s, guiOpen);
        maybeLogDiagnostics(s);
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

    private static String round(float v) {
        return String.format(java.util.Locale.ROOT, "%.3f", v);
    }

    private void applyLook(Minecraft mc, ControllerState s) {
        look.update(s, settings.preferTrackpadLook, 0.05f);
        float yaw = look.consumeYaw();
        float pitch = look.consumePitch();
        if (yaw == 0f && pitch == 0f) {
            return;
        }
        float scale = LookControl.sensitivityScale(mc.gameSettings.mouseSensitivity) * (float) settings.lookSpeed;
        float invert = settings.invertLookY ? -1f : 1f;
        // Entity.setAngles(yaw, pitch) takes deltas in degrees, same call EntityRenderer uses
        // for the mouse, so no patch is needed to move the camera.
        mc.thePlayer.setAngles(yaw * scale, -pitch * scale * invert);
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
        boolean menu = (s.buttons & TritonProtocol.BTN_MENU) != 0;
        if (menu == menuWasDown) {
            return;
        }
        menuWasDown = menu;
        if (!menu) {
            return;
        }
        if (guiOpen) {
            mc.displayGuiScreen(null);
        } else if (mc.inGameHasFocus && mc.thePlayer != null) {
            mc.displayGuiScreen(new GuiIngameMenu());
        }
    }

    private void maybeLogDiagnostics(ControllerState s) {
        if (!settings.logDiagnostics) {
            return;
        }
        if (--diagnosticCountdown > 0) {
            return;
        }
        diagnosticCountdown = DIAGNOSTIC_TICKS;
        com.controllergtnh.proxy.CommonProxy.log.info(
            "input: buttons seen=0x" + Integer.toHexString(buttonsSinceLastLog)
                + " now=0x"
                + Integer.toHexString(s.buttons)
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
