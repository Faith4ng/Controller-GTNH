package com.controllergtnh.triton;

import static com.controllergtnh.triton.TritonIds.*;
import static com.controllergtnh.triton.TritonScaling.*;

import com.controllergtnh.triton.TritonProtocol.Frame;
import com.controllergtnh.triton.TritonProtocol.Kind;

/**
 * Triton (Valve Steam Controller 2026) raw HID protocol, pure Java 8.
 *
 * <p>
 * Transcribed from {@code experiments/triton-probe}, which was itself transcribed from
 * SDL3's {@code src/joystick/hidapi/steam/controller_structs.h} and
 * {@code SDL_hidapi_steam_triton.c}, and then <b>confirmed field by field against a live
 * Puck link on Windows</b> (docs/findings-E2.md). Where upstream and hardware disagreed,
 * the hardware won: the wire format is the 54-byte {@code TritonMTUFull_t} including the
 * fused quaternion, which SDL itself parses past -- it gates on {@code NoQuat} and drops
 * the last 8 bytes.
 *
 * <p>
 * Two rules in this class are load-bearing and were each earned from a measured bug:
 * <ul>
 * <li><b>Never classify a report by its length.</b> Windows pads every input report to
 * {@code InputReportByteLength} (54 here), Linux hidraw returns the true length, so
 * the same 0x7B report is 54 bytes on one OS and 13 on another.</li>
 * <li><b>Never invent a report id.</b> An unrecognised leading byte means an unrecognised
 * report, full stop. The probe used to re-tag such buffers with the previous id and
 * shifted them right, which fabricated frames whose seq was pinned to 123 (0x7B) and
 * whose gyro read over a thousand deg/s. See docs/findings-E2.md S3.2.</li>
 * </ul>
 */
public final class TritonDecoder {

    private TritonDecoder() {}

    /* -------------------------------------------------------------- decoding */

    /**
     * Decode one report whose first byte is the report id.
     *
     * <p>
     * The buffer is never modified: a caller that has to retry or hand the bytes to a
     * second consumer must not see a shifted frame.
     */
    public static Frame parse(byte[] buf, int len) {
        if (buf == null || len < 1) {
            return new Frame(-1, Kind.UNDECODABLE, 0);
        }
        int id = u8(buf, 0);
        int payload = len - 1;
        switch (id) {
            case RPT_STATE:
            case RPT_STATE_BLE:
                if (payload < PAYLOAD_LEN_STATE) {
                    return new Frame(id, Kind.UNDECODABLE, payload);
                }
                return parseState(buf, id, payload, false);
            case RPT_STATE_TIMESTAMP:
                if (payload < PAYLOAD_LEN_STATE_TS) {
                    return new Frame(id, Kind.UNDECODABLE, payload);
                }
                return parseState(buf, id, payload, true);
            case RPT_BATTERY: {
                Frame f = new Frame(id, Kind.BATTERY, payload);
                if (payload >= 2) {
                    f.batteryChargeState = u8(buf, 1);
                    f.batteryLevel = u8(buf, 2);
                }
                return f;
            }
            case RPT_WIRELESS_STATUS:
            case RPT_WIRELESS_STATUS_X:
                return new Frame(id, Kind.WIRELESS, payload);
            default:
                // Includes 0x44 and 0x7B: real reports, unnamed, safely ignored.
                return new Frame(id, Kind.UNDECODABLE, payload);
        }
    }

    private static Frame parseState(byte[] d, int id, int payloadLen, boolean tsVariant) {
        Frame f = new Frame(id, tsVariant ? Kind.STATE_TIMESTAMP : Kind.STATE, payloadLen);

        // The 0x47 variant inserts a 16 bit trackpad timestamp before the pads and shrinks
        // the IMU timestamp from 32 to 16 bits in units of 32us; everything before offset
        // 18 and between the pads is shared with the plain variant.
        int p = 1;
        f.seq = u8(d, p);
        p += 1;
        f.buttons = (int) u32(d, p);
        p += 4;
        f.triggerLeftRaw = s16(d, p);
        p += 2;
        f.triggerRightRaw = s16(d, p);
        p += 2;
        f.stickLeftXRaw = s16(d, p);
        p += 2;
        f.stickLeftYRaw = s16(d, p);
        p += 2;
        f.stickRightXRaw = s16(d, p);
        p += 2;
        f.stickRightYRaw = s16(d, p);
        p += 2;

        if (tsVariant) {
            p += 2; // trackpad timestamp, unused for now
        }
        f.padLeftXRaw = s16(d, p);
        p += 2;
        f.padLeftYRaw = s16(d, p);
        p += 2;
        f.padLeftPressureRaw = u16(d, p);
        p += 2;
        f.padRightXRaw = s16(d, p);
        p += 2;
        f.padRightYRaw = s16(d, p);
        p += 2;
        f.padRightPressureRaw = u16(d, p);
        p += 2;

        if (tsVariant) {
            f.timestampUs = u16(d, p) * 32L;
            p += 2;
        } else {
            f.timestampUs = u32(d, p);
            p += 4;
        }

        int remaining = payloadLen + 1 - p;
        if (remaining >= 12) {
            f.accelXRaw = s16(d, p);
            p += 2;
            f.accelYRaw = s16(d, p);
            p += 2;
            f.accelZRaw = s16(d, p);
            p += 2;
            f.gyroXRaw = s16(d, p);
            p += 2;
            f.gyroYRaw = s16(d, p);
            p += 2;
            f.gyroZRaw = s16(d, p);
            p += 2;
            f.hasImu = true;
        }
        if (payloadLen + 1 - p >= 8) {
            f.quatWRaw = s16(d, p);
            p += 2;
            f.quatXRaw = s16(d, p);
            p += 2;
            f.quatYRaw = s16(d, p);
            p += 2;
            f.quatZRaw = s16(d, p);
            f.hasQuat = true;
        }
        return f;
    }

    /** Whether this id is one we can decode. Unknown ids are counted, never parsed. */
    public static boolean isDecodableReport(int id) {
        switch (id) {
            case RPT_STATE:
            case RPT_STATE_BLE:
            case RPT_STATE_TIMESTAMP:
            case RPT_BATTERY:
            case RPT_WIRELESS_STATUS:
            case RPT_WIRELESS_STATUS_X:
                return true;
            default:
                return false;
        }
    }
}
