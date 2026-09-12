package controllergtnh.probe;

/** Decoded Triton input report. Java 8 source level only (shared with the mod later). */
public final class Frame {
    public final int reportId;
    public String kind = "raw";

    public int seq = -1;
    public int buttons;
    public short triggerLeft, triggerRight;
    public short stickLeftX, stickLeftY, stickRightX, stickRightY;
    public short padLeftX, padLeftY, padRightX, padRightY;
    public int padLeftPressure, padRightPressure;
    public int trackpadTimestamp16 = -1;

    public long imuTimestamp = -1;
    public boolean hasImu;
    public short accelX, accelY, accelZ, gyroX, gyroY, gyroZ;
    public boolean hasQuat;
    public short quatW, quatX, quatY, quatZ;

    public int batteryChargeState = -1, batteryLevel = -1;
    public int wirelessState = -1;
    public String raw;

    Frame(int reportId) { this.reportId = reportId; }

    static Frame shortReport(int id, int payloadLen, int totalLen, byte[] d) {
        Frame f = new Frame(id);
        f.kind = "TOO_SHORT";
        f.raw = "payload=" + payloadLen + " len=" + totalLen + " " + Triton.firstBytes(d, totalLen, 16);
        return f;
    }

    public boolean held(int mask) { return (buttons & mask) != 0; }

    /** One-line human readable summary, used by the probe and (later) the debug HUD. */
    public String summary() {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("id=0x%02X %-10s seq=%-3d btn=0x%08X", reportId, kind, seq, buttons));
        if ("state".equals(kind) || "state(ts)".equals(kind)) {
            sb.append(String.format(" | trig %.2f/%.2f | stick %.3f,%.3f %.3f,%.3f",
                    Triton.trigger(triggerLeft), Triton.trigger(triggerRight),
                    Triton.stick(stickLeftX), Triton.stick(stickLeftY),
                    Triton.stick(stickRightX), Triton.stick(stickRightY)));
            sb.append(String.format(" | padL %.3f,%.3f p=%.2f%s | padR %.3f,%.3f p=%.2f%s",
                    Triton.padX(padLeftX), Triton.padY(padLeftY), Triton.pressure(padLeftPressure),
                    held(Triton.BTN_TOUCH_LEFT_PAD) ? "T" : (held(Triton.BTN_CLICK_LEFT_PAD) ? "C" : "-"),
                    Triton.padX(padRightX), Triton.padY(padRightY), Triton.pressure(padRightPressure),
                    held(Triton.BTN_TOUCH_RIGHT_PAD) ? "T" : (held(Triton.BTN_CLICK_RIGHT_PAD) ? "C" : "-")));
            if (hasImu) {
                sb.append(String.format(" | gyro %.1f,%.1f,%.1f dps accel %.2f,%.2f,%.2f g ts=%dus",
                        Triton.gyroDps(gyroX), Triton.gyroDps(gyroY), Triton.gyroDps(gyroZ),
                        Triton.accelG(accelX), Triton.accelG(accelY), Triton.accelG(accelZ), imuTimestamp));
                if (hasQuat) {
                    sb.append(String.format(" quat %.3f,%.3f,%.3f,%.3f",
                            Triton.quatUnit(quatW), Triton.quatUnit(quatX),
                            Triton.quatUnit(quatY), Triton.quatUnit(quatZ)));
                }
            }
        } else if ("battery".equals(kind)) {
            sb.append(String.format(" | chargeState=%d level=%d%%", batteryChargeState, batteryLevel));
        } else if ("wireless".equals(kind)) {
            sb.append(String.format(" | state=%d", wirelessState));
        }
        return sb.toString();
    }

    /** Compact field dump for snapshot tests. */
    public String canonical() {
        return kind + "|" + seq + "|" + Integer.toHexString(buttons)
                + "|" + triggerLeft + "," + triggerRight
                + "|" + stickLeftX + "," + stickLeftY + "," + stickRightX + "," + stickRightY
                + "|" + padLeftX + "," + padLeftY + "," + padLeftPressure
                + "|" + padRightX + "," + padRightY + "," + padRightPressure
                + "|" + (hasImu ? accelX + "," + accelY + "," + accelZ + "," + gyroX + "," + gyroY + "," + gyroZ : "-");
    }
}
