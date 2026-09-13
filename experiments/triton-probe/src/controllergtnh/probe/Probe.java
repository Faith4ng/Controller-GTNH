package controllergtnh.probe;

import java.util.ArrayList;
import java.util.List;

/**
 * E2 probe: drive a Triton (Steam Controller 2026) straight over raw HID from Java
 * and report what actually comes back. See docs/EXPERIMENTS.md.
 *
 * <pre>
 *   --list                     enumerate 28DE:* devices and exit
 *   --transport=auto|panama|hid4java
 *   --seconds=N               run for N seconds (default 10)
 *   --imu                      enable the IMU (SETTING_IMU_MODE)
 *   --rumble=LEFT[,RIGHT]      send a haptic rumble report (0..65535)
 *   --rumble-at=SEC            write haptic reports only from t=SEC onward (E6: an id that
 *                                co-occurs with haptic writes must be tested inside one
 *                                session; --rumble-demo is not a control, its "silence"
 *                                step still writes rumble(0,0) at 25Hz)
 *   --rumble-dur=SEC           how long that window stays open (default 8)
 *   --rumble-demo              5x2s sequence: silence / low-freq / high-freq / both /
 *                              silence, so you can tell which motor is which by hand
 *   --print=all|state|events   output verbosity (default events)
 *   --no-lizard-off            do not disable lizard mode (to observe the default)
 *   --raw                      hex dump the first frames (see --raw-limit)
 *   --raw-limit=N              how many frames --raw dumps (default 20, 0 = all)
 *   --selftest                 offline protocol checks, no hardware needed
 * </pre>
 */
public final class Probe {

    private static int rawLimit = 20;

    public static void main(String[] args) throws Exception {
        List<String> list = new ArrayList<String>();
        for (String a : args) list.add(a);

        if (list.contains("--selftest")) {
            System.exit(selftest());
        }

        String transportName = opt(list, "--transport", "auto");
        int seconds = Integer.parseInt(opt(list, "--seconds", "10"));
        boolean wantImu = list.contains("--imu");
        boolean noLizardOff = list.contains("--no-lizard-off");
        boolean verboseRaw = list.contains("--raw");
        rawLimit = Integer.parseInt(opt(list, "--raw-limit", String.valueOf(rawLimit)));
        String printMode = opt(list, "--print", "events");
        String rumble = opt(list, "--rumble", null);
        int probeBudgetMs = Integer.parseInt(opt(list, "--probe-ms", "700"));
        final Stats stats = new Stats();

        Transport t = newTransport(transportName);
        System.out.println("transport   = " + t.name());
        System.out.println("java        = " + System.getProperty("java.version")
                + " (" + System.getProperty("os.name") + " " + System.getProperty("os.arch") + ")");

        List<Transport.Device> devices = t.enumerate(Triton.VID);
        if (devices.isEmpty()) {
            System.out.println("NO 28DE:* DEVICE FOUND.");
            System.out.println("Check: is the controller plugged in (wired / Puck dongle)?");
            System.out.println("       Is Steam running? (E1 is exactly about that -- for E2 the");
            System.out.println("       documented baseline is Steam NOT running.)");
            t.close();
            System.exit(2);
        }
        System.out.println("devices:");
        for (Transport.Device d : devices) System.out.println("  " + d);
        if (list.contains("--list")) { t.close(); return; }

        Transport.Device chosen = null;
        String forcePath = opt(list, "--path", null);
        if (forcePath != null) {
            for (Transport.Device d : devices) {
                if (d.path.toLowerCase().contains(forcePath.toLowerCase())) chosen = d;
            }
            if (chosen == null) {
                System.out.println("no device path contains --path=" + forcePath);
                t.close();
                System.exit(2);
            }
            System.out.println("forcing path (no streaming probe): " + chosen);
        } else if (devices.size() == 1) {
            chosen = devices.get(0);
        } else {
            // In lizard mode a 28DE device exposes several HID collections (boot mouse,
            // boot keyboard, vendor). They share VID/PID, so the only reliable way to find
            // the one carrying report 0x42 is to try each and see which actually streams.
            System.out.println(devices.size() + " collections share 28DE:* -- probing each for "
                    + probeBudgetMs + "ms");
            chosen = pickStreamingDevice(t, devices, probeBudgetMs);
            if (chosen == null) {
                System.out.println("NONE of the collections produced a 0x42 state report.");
                System.out.println("That means either lizard mode is still on, or Steam owns the");
                System.out.println("device (E1), or the vendor collection needs a feature report");
                System.out.println("we are not sending. Re-run with --raw and send the whole log.");
                t.close();
                System.exit(4);
            }
        }
        System.out.println("opening     = " + chosen);
        t.open(chosen);

        String caps = t.describeCaps();
        if (!caps.isEmpty()) {
            // Windows reports these per collection; they are the reason a 13-byte
            // link-status report can reach us as 54 bytes.
            System.out.println("hid caps      = " + caps);
        }

        if (!noLizardOff) {
            int rc = t.sendFeatureReport(Triton.disableLizardMode());
            System.out.println("lizard-off  = " + rc + " bytes (rc != 64 means the feature report was rejected)");
        } else {
            System.out.println("lizard-off  = SKIPPED (--no-lizard-off): expecting boot mouse/keyboard reports");
        }

        if (wantImu) {
            System.out.println("imu         = " + t.sendFeatureReport(Triton.enableImu()) + " bytes");
        }

        final Transport tf = t;
        final boolean vRaw = verboseRaw;
        final String pMode = printMode;
        final byte[] scratch = new byte[128];
        final byte[] buf = new byte[128];

        Thread reader = new Thread(new Runnable() {
            @Override public void run() {
                while (!Thread.currentThread().isInterrupted()) {
                    int n;
                    try {
                        n = tf.readReport(buf, 0);
                    } catch (Exception e) {
                        System.out.println("READ ENDED: " + e.getMessage());
                        stats.ioFailed = true;
                        return;
                    }
                    if (n <= 0) continue;
                    stats.lenHist.merge(n, 1, Integer::sum);
                    // Observed on the Puck link: len=108 == 2*54, i.e. the dongle coalesces
                    // two 54-byte state reports into one HID report. Split exact multiples so
                    // the seq monotonicity check measures the device, not our framing.
                    boolean split = n > 54 && n % 54 == 0;
                    if (split) stats.coalesced++;
                    for (int off = 0; off < n; off += (split ? 54 : n)) {
                        byte[] b;
                        int len;
                        if (split) {
                            b = scratch;
                            len = 54;
                            System.arraycopy(buf, off, b, 0, len);
                        } else {
                            b = buf;
                            len = n;
                        }
                        normalize(b, len, stats, tf.reportIdStrippedByOs());
                        Frame f = Triton.parse(b, len);
                        stats.count(f);
                        if (f == null) continue;
                        if (f.hasImu) stats.trackVibration(f);
                        if (vRaw && (rawLimit <= 0 || stats.total <= rawLimit)) {
                            System.out.println("  raw len=" + len + (split ? " (split) " : " ")
                                    + Triton.firstBytes(b, len, len));
                        } else if (vRaw && rawLimit > 0 && stats.total == rawLimit + 1) {
                            System.out.println("  raw: (first " + rawLimit + " frames only;"
                                    + " --raw-limit=0 dumps all)");
                        }
                        if (shouldPrint(f, pMode, stats)) System.out.println(f.summary());
                    }
                }
            }
        }, "triton-read");
        reader.setDaemon(true);
        reader.start();

        final long t0 = System.currentTimeMillis();
        long end = t0 + seconds * 1000L;
        long lastLizard = System.currentTimeMillis();
        // E6: write haptic reports only inside a window, so an id that co-occurs with them
        // can be told apart from one the link streams anyway. Note this is also the fix for
        // a mistake of ours: --rumble-demo's "silence (baseline)" step keeps sending
        // rumble(0,0) every 40ms, so it was never a haptic-free control.
        final double rumbleAt = optD(list, "--rumble-at", -1);
        final double rumbleDur = optD(list, "--rumble-dur", 8);
        boolean rumbleInWindow = false;
        while (System.currentTimeMillis() < end && !stats.ioFailed) {
            Thread.sleep(100);
            long now = System.currentTimeMillis();
            if (!noLizardOff && now - lastLizard >= 3000) {   // SDL refreshes every 3s vs an ~8s watchdog
                int rc = tf2Send(t, Triton.disableLizardMode());
                lastLizard = now;
                stats.lizardRefreshes++;
                if (rc != Triton.FEATURE_REPORT_BYTES) {
                    System.out.println("lizard heartbeat FAILED rc=" + rc);
                }
            }
            if (rumbleAt >= 0) {
                double elapsed = (now - t0) / 1000.0;
                boolean in = elapsed >= rumbleAt && elapsed < rumbleAt + rumbleDur;
                if (in && !rumbleInWindow) {
                    System.out.println(">>> RUMBLE WINDOW OPEN  t=" + String.format("%.1fs", elapsed)
                            + " (writing rumble(40000,40000) at 25Hz; watch id=0x44 onset)");
                }
                if (!in && rumbleInWindow) {
                    System.out.println(">>> RUMBLE WINDOW CLOSED t=" + String.format("%.1fs", elapsed)
                            + " (one stop frame; watch whether id=0x44 tails off or persists)");
                    t.sendOutputReport(Triton.rumble(0, 0));
                }
                if (in) {
                    for (int k = 0; k < 2; k++) {
                        t.sendOutputReport(Triton.rumble(40000, 40000));
                        Thread.sleep(40);
                    }
                }
                rumbleInWindow = in;
            }
        }

        if (list.contains("--rumble-demo")) {
            quietFrames = true;
            rumbleDemo(t, stats);
        } else if (rumble != null) {
            int comma = rumble.indexOf(',');
            int left = comma < 0 ? Integer.parseInt(rumble) : Integer.parseInt(rumble.substring(0, comma));
            int right = comma < 0 ? left : Integer.parseInt(rumble.substring(comma + 1));
            System.out.println("rumble left=" + left + " right=" + right + " rc="
                    + t.sendOutputReport(Triton.rumble(left, right)) + " (re-sent every 40ms for 1s)");
            long stop = System.currentTimeMillis() + 1000;
            while (System.currentTimeMillis() < stop) {
                t.sendOutputReport(Triton.rumble(left, right));
                Thread.sleep(40);
            }
        }

        stats.report(System.currentTimeMillis() - t0);
        t.close();
        System.exit(stats.stateFrames > 0 ? 0 : 3);
    }

    private static volatile boolean quietFrames;

    /**
     * Differential haptic test: which motor is which. Triton's rumble report carries two
     * independent speeds -- the field SDL calls "left" is the low-frequency motor and
     * "right" the high-frequency one. Driving them separately is the only way to learn
     * which physical actuator (grip vs trackpad) each one is, by hand.
     */
    private static void rumbleDemo(Transport t, Stats stats) throws Exception {
        int[][] steps = {{0, 0}, {40000, 0}, {0, 40000}, {40000, 40000}, {0, 0}};
        String[] label = {"silence (baseline)", "LOW-FREQ only (report field 'left')",
                "HIGH-FREQ only (report field 'right')", "BOTH", "silence (stop)"};
        System.out.println("=== rumble demo: 2s per step, say which physical motor buzzes when ===");
        for (int i = 0; i < steps.length; i++) {
            System.out.println("  >>> STEP " + (i + 1) + "/" + steps.length + ": " + label[i]
                    + "  (" + System.currentTimeMillis() + ")");
            stats.resetVibration();
            long stop = System.currentTimeMillis() + 2000;
            while (System.currentTimeMillis() < stop) {
                t.sendOutputReport(Triton.rumble(steps[i][0], steps[i][1]));
                Thread.sleep(40);
            }
            double[] v = stats.vibrationRms();
            System.out.printf("      measured during that step: accel rms=%.4f g  gyro rms=%.1f dps%n",
                    v[0], v[1]);
        }
        System.out.println("=== demo done: compare the rms numbers -- a silent step must sit at the");
        System.out.println("    baseline and an actuating one should be clearly above it ===");
    }

    private static int tf2Send(Transport t, byte[] report) {
        try {
            return t.sendFeatureReport(report);
        } catch (Exception e) {
            System.out.println("feature write failed: " + e);
            return -1;
        }
    }

    private static boolean shouldPrint(Frame f, String mode, Stats s) {
        if (quietFrames) return false;
        if ("all".equals(mode)) return true;
        boolean state = "state".equals(f.kind) || "state(ts)".equals(f.kind);
        if ("state".equals(mode)) return state && s.stateChanged(f);
        // events: only print state frames whose buttons changed, plus all non-state frames
        if (!state) return true;
        return s.stateChanged(f);
    }

    /**
     * If the OS stripped the report id (Windows does this when the top-level
     * collection has exactly one input report id), shift right and re-insert the id
     * we last saw.
     *
     * Measured 2026-09-13 (Windows + Puck): ids ARE present on Windows for this device
     * (5271 of 5316 frames) and the restored path was responsible for every bogus
     * "seq=123" frame -- the jump/stripped ratio was exactly 2:1, and a real state frame
     * never fails seq monotonicity. So when the OS is known *not* to strip (Windows),
     * an unrecognised first byte is now reported as an unknown report instead of being
     * re-tagged with the previous id.
     */
    private static void normalize(byte[] buf, int n, Stats stats, boolean strippedByOs) {
        int first = buf[0] & 0xFF;
        if (isKnownId(first)) {
            stats.idPresent++;
            stats.lastId = first;
            return;
        }
        // Does the *second* byte look like a report id? Then the stream is
        // self-describing and we just saw an unexpected leading byte.
        if (n > 1 && isKnownId(buf[1] & 0xFF)) {
            stats.idStrayLeading++;
            return;
        }
        if (!strippedByOs) {
            // A genuinely unknown report id on a link that carries ids: count it and
            // dump a few raw copies so we can name it, but never parse it as a frame.
            stats.mystery(first, buf, n);
            return;
        }
        if (stats.lastId != 0 && n + 1 <= buf.length) {
            System.arraycopy(buf, 0, buf, 1, n);
            buf[0] = (byte) stats.lastId;
            stats.idStripped++;
        } else {
            stats.idUnknown++;
        }
    }

    private static boolean isKnownId(int id) {
        return id == Triton.RPT_STATE || id == Triton.RPT_STATE_BLE
                || id == Triton.RPT_STATE_TIMESTAMP || id == Triton.RPT_BATTERY
                || id == Triton.RPT_WIRELESS_STATUS || id == Triton.RPT_WIRELESS_STATUS_X;
    }

    /** Reflective so the Java 8 build never links against the FFM classes. */
    private static Transport newTransport(String which) throws Exception {
        String os = System.getProperty("os.name", "").toLowerCase();
        if ("hid4java".equals(which)) return new Hid4JavaTransport();
        if ("panama".equals(which) || "auto".equals(which)) {
            String cls = os.contains("win")
                    ? "controllergtnh.probe.panama.WindowsHidTransport"
                    : (os.contains("linux") ? "controllergtnh.probe.panama.LinuxHidTransport" : null);
            if (cls != null) {
                try {
                    return (Transport) Class.forName(cls).getDeclaredConstructor().newInstance();
                } catch (Throwable e) {
                    if ("panama".equals(which)) throw new Exception("Panama transport unavailable: " + e, e);
                    System.out.println("panama transport unavailable (" + e + "), falling back to hid4java");
                }
            }
        }
        return new Hid4JavaTransport();
    }

    /** Numeric sibling of {@link #opt}: only the --key=value form, as the rest of the CLI uses. */
    private static double optD(List<String> args, String key, double def) {
        String v = opt(args, key, null);
        if (v == null) {
            return def;
        }
        try {
            return Double.parseDouble(v);
        } catch (NumberFormatException e) {
            System.out.println("ignoring unparseable " + key + "=" + v);
            return def;
        }
    }

    private static String opt(List<String> args, String key, String def) {
        for (String a : args) {
            if (a.startsWith(key + "=")) return a.substring(key.length() + 1);
        }
        return def;
    }

    /**
     * Open each candidate collection, send lizard-off, and count how many 0x42/0x45/0x47
     * state reports arrive within the budget. Returns the winner, or null if none streamed.
     *
     * <p>Reads are blocking on both transports, so each candidate gets its own daemon
     * thread that we abandon after the budget. On a probe that is acceptable (a handful of
     * leaked threads); the mod will need overlapped I/O or a cancelable read instead.
     */
    private static Transport.Device pickStreamingDevice(final Transport t,
            List<Transport.Device> candidates, int budgetMs) {
        Transport.Device best = null;
        long bestFrames = 0;
        for (final Transport.Device dev : candidates) {
            long frames;
            try {
                t.open(dev);
            } catch (Exception e) {
                System.out.println("  skip (cannot open): " + dev.path + " -- " + e.getMessage());
                continue;
            }
            try {
                t.sendFeatureReport(Triton.disableLizardMode());
            } catch (Exception e) {
                System.out.println("  skip (feature report rejected): " + dev.path
                        + " -- " + e.getMessage());
                try { t.close(); } catch (Throwable ignored) {}
                continue;
            }
            final long[] counter = new long[1];
            final byte[] buf = new byte[128];
            Thread probe = new Thread(new Runnable() {
                @Override public void run() {
                    while (!Thread.currentThread().isInterrupted()) {
                        int n;
                        try {
                            n = t.readReport(buf, 0);
                        } catch (Exception e) {
                            return;
                        }
                        if (n <= 0) continue;
                        int id = buf[0] & 0xFF;
                        if (id == Triton.RPT_STATE || id == Triton.RPT_STATE_BLE
                                || id == Triton.RPT_STATE_TIMESTAMP) counter[0]++;
                    }
                }
            }, "triton-pick");
            probe.setDaemon(true);
            probe.start();
            try {
                Thread.sleep(budgetMs);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
            }
            probe.interrupt();
            frames = counter[0];
            String caps = t.describeCaps();
            System.out.println("  " + (frames > 0 ? "STREAMS" : "silent ") + " " + frames
                    + " state frames -- " + dev.path
                    + (caps.isEmpty() ? "" : "\n      " + caps));
            try { t.close(); } catch (Throwable ignored) {}
            if (frames > bestFrames) {
                bestFrames = frames;
                best = dev;
            }
        }
        return best;
    }

    /* ------------------------------------------------------------ selftest */

    private static int selftest() {
        int fails = 0;
        // 1. feature report layout
        byte[] fr = Triton.disableLizardMode();
        fails += check("feature report length", fr.length, 64);
        fails += check("feature report id", fr[0] & 0xFF, 0x01);
        fails += check("msg type", fr[1] & 0xFF, 0x87);
        fails += check("msg length", fr[2] & 0xFF, 3);
        fails += check("SETTING_LIZARD_MODE", fr[3] & 0xFF, 9);
        fails += check("LIZARD_MODE_OFF", (fr[4] & 0xFF) | ((fr[5] & 0xFF) << 8), 0);
        byte[] imu = Triton.enableImu();
        fails += check("SETTING_IMU_MODE", imu[3] & 0xFF, 48);
        fails += check("GYRO_MODE_RAW", (imu[4] & 0xFF) | ((imu[5] & 0xFF) << 8), 0x18);

        // 2. rumble report
        byte[] rb = Triton.rumble(0x1234, 0x5678);
        fails += check("rumble length", rb.length, 10);
        fails += check("rumble id", rb[0] & 0xFF, 0x80);
        fails += check("rumble left", (rb[4] & 0xFF) | ((rb[5] & 0xFF) << 8), 0x1234);
        fails += check("rumble right", (rb[7] & 0xFF) | ((rb[8] & 0xFF) << 8), 0x5678);

        // 3. synthesise a 0x42 frame and check every offset round-trips
        byte[] rpt = new byte[1 + Triton.PAYLOAD_LEN_STATE];
        rpt[0] = (byte) Triton.RPT_STATE;
        int p = 1;
        rpt[p++] = 7;                                     // seq
        putU32(rpt, p, Triton.BTN_A | Triton.BTN_TOUCH_LEFT_PAD); p += 4;
        putS16(rpt, p, (short) 16384); p += 2;            // left trigger
        putS16(rpt, p, (short) 0); p += 2;                // right trigger
        putS16(rpt, p, (short) -1234); p += 2;            // LX
        putS16(rpt, p, (short) 500); p += 2;              // LY
        putS16(rpt, p, (short) 100); p += 2;              // RX
        putS16(rpt, p, (short) -200); p += 2;             // RY
        putS16(rpt, p, (short) 20000); p += 2;            // padL X
        putS16(rpt, p, (short) -10000); p += 2;           // padL Y
        putS16(rpt, p, (short) 1234); p += 2;             // padL pressure
        putS16(rpt, p, (short) 300); p += 2;              // padR X
        putS16(rpt, p, (short) 400); p += 2;              // padR Y
        putS16(rpt, p, (short) 0); p += 2;                // padR pressure
        putU32(rpt, p, 987654L); p += 4;                  // imu ts
        putS16(rpt, p, (short) 10); p += 2;               // ax
        putS16(rpt, p, (short) 20); p += 2;               // ay
        putS16(rpt, p, (short) -16384); p += 2;           // az
        putS16(rpt, p, (short) 1000); p += 2;             // gx
        putS16(rpt, p, (short) 2000); p += 2;             // gy
        putS16(rpt, p, (short) 3000);                     // gz
        fails += check("payload length == 45", p + 2 - 1, Triton.PAYLOAD_LEN_STATE);

        Frame f = Triton.parse(rpt, rpt.length);
        fails += check("parse kind", f.kind, "state");
        fails += check("parse seq", f.seq, 7);
        fails += check("parse buttons", Integer.toHexString(f.buttons), Integer.toHexString(Triton.BTN_A | Triton.BTN_TOUCH_LEFT_PAD));
        fails += check("parse stickLX", f.stickLeftX, -1234);
        fails += check("parse stickRY", f.stickRightY, -200);
        fails += check("parse padLX", f.padLeftX, 20000);
        fails += check("parse padRpressure", f.padRightPressure, 0);
        fails += check("parse imu present", f.hasImu, true);
        fails += check("parse gz", f.gyroZ, 3000);
        fails += check("imu ts", (int) f.imuTimestamp, 987654);
        System.out.println("decoded     = " + f.summary());
        System.out.println("canonical   = " + f.canonical());

        // 4. scaling sanity (matches SDL's formulas)
        fails += check("padX(0) == .5", Float.toString(Triton.padX((short) 0)), "0.5");
        fails += check("padY sign flip", Float.toString(Triton.padY((short) -32768)), "1.0");
        fails += check("stick(-32768)", Float.toString(Triton.stick((short) -32768)), "-1.0");
        fails += check("trigger released (raw 0)", Float.toString(Triton.trigger((short) 0)), "0.0");
        fails += check("trigger half", Float.toString(Triton.trigger((short) 16384)), "0.5");
        fails += checkNear("trigger full", Triton.trigger((short) 32767), 1.0f, 0.001f);

        // 5. the 54-byte "Full" MTU (with fused quaternion) is what the Puck link
        // actually delivered on 2026-09-13, so lock its offsets too
        byte[] full = new byte[1 + 53];
        full[0] = (byte) Triton.RPT_STATE;
        System.arraycopy(rpt, 1, full, 1, 45);   // reuse the common payload prefix
        full[1] = 5;                              // seq
        putS16(full, 46, (short) 16384);                      // quat W
        putS16(full, 48, (short) -1);                         // quat X
        putS16(full, 50, (short) 2);                          // quat Y
        putS16(full, 52, (short) 3);                          // quat Z
        Frame fq = Triton.parse(full, full.length);
        fails += check("full mtu hasImu", fq.hasImu, true);
        fails += check("full mtu hasQuat", fq.hasQuat, true);
        fails += check("quatW offset", fq.quatW, 16384);
        // Hardware says the identity quaternion is carried as W=0x7FFF -> Q15 unit scale.
        fails += checkNear("quat identity scale", Triton.quatUnit((short) 0x7FFF), 1.0f, 0.001f);
        fails += check("quatZ offset", fq.quatZ, 3);

        // 6. short report must not throw
        byte[] truncated = new byte[8];
        truncated[0] = (byte) Triton.RPT_STATE;
        fails += check("truncated handled", Triton.parse(truncated, truncated.length).kind, "TOO_SHORT");

        System.out.println(fails == 0 ? "SELFTEST PASS" : "SELFTEST FAIL (" + fails + ")");
        return fails == 0 ? 0 : 1;
    }

    private static void putS16(byte[] b, int off, short v) {
        b[off] = (byte) (v & 0xFF);
        b[off + 1] = (byte) ((v >> 8) & 0xFF);
    }

    private static void putU32(byte[] b, int off, long v) {
        b[off] = (byte) (v & 0xFF);
        b[off + 1] = (byte) ((v >> 8) & 0xFF);
        b[off + 2] = (byte) ((v >> 16) & 0xFF);
        b[off + 3] = (byte) ((v >> 24) & 0xFF);
    }

    private static int checkNear(String what, float actual, float expected, float tol) {
        boolean ok = Math.abs(actual - expected) <= tol;
        System.out.println((ok ? "  ok   " : "  FAIL ") + what + " = " + actual
                + (ok ? "" : " (expected " + expected + " +/- " + tol + ")"));
        return ok ? 0 : 1;
    }

    private static int check(String what, Object actual, Object expected) {
        boolean ok = String.valueOf(actual).equals(String.valueOf(expected));
        System.out.println((ok ? "  ok   " : "  FAIL ") + what + " = " + actual
                + (ok ? "" : " (expected " + expected + ")"));
        return ok ? 0 : 1;
    }

    /* --------------------------------------------------------------- stats */

    private static final class Stats {
        long total, stateFrames, batteryFrames, wirelessFrames, unknownFrames, tooShort;
        long lastButtons = -1;
        int idPresent, idStripped, idStrayLeading, idUnknown;
        int lastId;
        int lizardRefreshes;
        long coalesced;
        final java.util.Map<Integer, Integer> mystery = new java.util.TreeMap<Integer, Integer>();
        /** id -> {count, firstSeenMs, lastSeenMs} relative to {@link #t0Ms}. Onset matters:
         *  an id that only appears while we are writing haptic reports is not the same kind
         *  of finding as one that streams all session. */
        final java.util.Map<Integer, long[]> mysterySpan = new java.util.TreeMap<Integer, long[]>();
        final long t0Ms = System.currentTimeMillis();
        final java.util.Map<Integer, Integer> mysteryPrinted = new java.util.HashMap<Integer, Integer>();
        final java.util.Map<Integer, Integer> lenHist = new java.util.TreeMap<Integer, Integer>();
        // seq is a u8 counter on state reports: tracking it tells us whether the byte
        // stream we are slicing is actually well framed.
        int lastSeq = -1;
        long seqInOrder, seqDup, seqJump;
        volatile boolean ioFailed;

        boolean stateChanged(Frame f) {
            if (f.buttons != lastButtons) {
                lastButtons = f.buttons;
                return true;
            }
            return false;
        }

        void trackSeq(Frame f) {
            if (f.seq < 0) return;
            if (lastSeq >= 0) {
                int delta = (f.seq - lastSeq + 256) & 0xFF;
                if (delta == 1) seqInOrder++;
                else if (delta == 0) seqDup++;
                else seqJump++;
            }
            lastSeq = f.seq;
        }

        void count(Frame f) {
            if (f == null) return;
            total++;
            if ("state".equals(f.kind) || "state(ts)".equals(f.kind)) {
                stateFrames++;
                trackSeq(f);
            } else if ("battery".equals(f.kind)) batteryFrames++;
            else if ("wireless".equals(f.kind)) wirelessFrames++;
            else if ("TOO_SHORT".equals(f.kind)) tooShort++;
            else unknownFrames++;
        }

        /** An unrecognised report id: count it, and dump a few raw copies so it can be named. */
        /* ---- vibration, so the haptic test does not depend on the user's palm ----
         * An idling LRA shows up as wideband accelerometer noise around the gravity
         * vector, so the metric has to be the *variance* per axis (one-pass E[x^2]-E[x]^2),
         * not the RMS around zero -- otherwise the ~1 g of gravity swamps the effect.
         */
        private long vibN;
        private double accelSumSq, gyroSumSq;
        private double sumX, sumY, sumZ;
        private double sumXX, sumYY, sumZZ;

        void trackVibration(Frame f) {
            if (!f.hasImu) return;
            double a = Triton.accelG(f.accelX), b = Triton.accelG(f.accelY), c = Triton.accelG(f.accelZ);
            sumX += a; sumY += b; sumZ += c;
            sumXX += a * a; sumYY += b * b; sumZZ += c * c;
            gyroSumSq += sq(Triton.gyroDps(f.gyroX)) + sq(Triton.gyroDps(f.gyroY))
                       + sq(Triton.gyroDps(f.gyroZ));
            vibN++;
        }

        private static double sq(double v) { return v * v; }

        private static double variance(double sum, double sumSq, long n) {
            if (n <= 0) return 0;
            double mean = sum / n;
            return Math.max(0.0, sumSq / n - mean * mean);
        }

        void resetVibration() {
            vibN = 0; accelSumSq = gyroSumSq = 0;
            sumX = sumY = sumZ = sumXX = sumYY = sumZZ = 0;
        }

        /** @return {accel jitter rms in g, gyro rms in dps} since the last reset. */
        double[] vibrationRms() {
            if (vibN == 0) return new double[] { 0, 0 };
            accelSumSq = variance(sumX, sumXX, vibN) + variance(sumY, sumYY, vibN)
                       + variance(sumZ, sumZZ, vibN);
            return new double[] {
                Math.sqrt(accelSumSq / 3.0),
                Math.sqrt(gyroSumSq / vibN)
            };
        }

        void mystery(int id, byte[] buf, int n) {
            mystery.merge(id, 1, Integer::sum);
            long rel = System.currentTimeMillis() - t0Ms;
            long[] span = mysterySpan.get(id);
            if (span == null) {
                mysterySpan.put(id, new long[] { 1, rel, rel });
            } else {
                span[0]++;
                span[2] = rel;
            }
            Integer printed = mysteryPrinted.get(id);
            int seen = printed == null ? 0 : printed;
            if (seen < 3) {                       // per id: 0x7B must not crowd out 0x44
                mysteryPrinted.put(id, seen + 1);
                System.out.println("  UNKNOWN REPORT id=0x" + Integer.toHexString(id) + " len=" + n
                        + " " + Triton.firstBytes(buf, n, Math.min(n, 24)));
            }
        }

        void report(long elapsedMs) {
            System.out.println("---------------- E2 result ----------------");
            System.out.printf("frames           : %d in %.2fs (~%.1f Hz)%n", total,
                    elapsedMs / 1000.0, total * 1000.0 / Math.max(1, elapsedMs));
            System.out.printf("  state (0x42/45): %d  [%s]%n", stateFrames,
                    stateFrames > 0 ? "LIZARD MODE IS OFF -- raw state reports flowing" : "NONE -- still in lizard mode or device silent");
            System.out.printf("  battery/wireless: %d/%d  unknown: %d  too-short: %d%n",
                    batteryFrames, wirelessFrames, unknownFrames, tooShort);
            System.out.printf("read lengths     : %s  coalesced-splits=%d%n", lenHist, coalesced);
            System.out.printf("unknown reports  : %s  (skipped, never parsed as frames)%n", mystery);
            for (java.util.Map.Entry<Integer, long[]> e : mysterySpan.entrySet()) {
                long[] v = e.getValue();
                double dur = Math.max(1L, v[2] - v[1]) / 1000.0;
                System.out.printf("                   id=0x%02X: %d reports, t=%.1fs..%.1fs, %.1f Hz over its own span%n",
                        e.getKey().intValue(), v[0], v[1] / 1000.0, v[2] / 1000.0, v[0] / dur);
            }
            System.out.printf("seq framing      : +1=%d dup=%d jump=%d  (jump>0 means the byte stream is NOT cleanly framed)%n",
                    seqInOrder, seqDup, seqJump);
            System.out.printf("report-id bytes  : present-in-stream=%d stripped-by-OS=%d stray-leading=%d unknown=%d%n",
                    idPresent, idStripped, idStrayLeading, idUnknown);
            System.out.printf("lizard heartbeats: %d (3s interval, watchdog is ~8s)%n", lizardRefreshes);
            System.out.println("-------------------------------------------");
        }
    }
}
