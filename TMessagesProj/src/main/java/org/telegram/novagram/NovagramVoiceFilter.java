package org.telegram.novagram;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;

/**
 * 48 kHz mono 16-bit PCM voice-changer DSP processor.
 * Modes: 0=Normal, 1=Anonymous, 2=Dirty Anonymous, 3=Chipmunk, 4=Bass,
 * 5=Robot, 6=Echo, 7=Telephone, 8=Studio, 9=Radio.
 */
public class NovagramVoiceFilter {

    public static final int MODE_NORMAL = 0;
    public static final int MODE_ANONYMOUS = 1;
    public static final int MODE_DIRTY_ANON = 2;
    public static final int MODE_CHIPMUNK = 3;
    public static final int MODE_BASS = 4;
    public static final int MODE_ROBOT = 5;
    public static final int MODE_ECHO = 6;
    public static final int MODE_TELEPHONE = 7;
    public static final int MODE_STUDIO = 8;
    public static final int MODE_RADIO = 9;
    public static final int MODE_COUNT = 10;

    public static volatile int activeMode = MODE_NORMAL;

    public static void setActiveMode(int mode) {
        activeMode = clampMode(mode);
    }

    public static void resetActiveMode() {
        activeMode = clampMode(NovagramConfig.voiceFilterMode);
    }

    private static int clampMode(int mode) {
        return (mode >= MODE_NORMAL && mode < MODE_COUNT) ? mode : MODE_NORMAL;
    }

    public static java.io.File getLastRawPcmFile() {
        android.content.Context ctx = org.telegram.messenger.ApplicationLoader.applicationContext;
        if (ctx == null) return null;
        return new java.io.File(ctx.getCacheDir(), "novagram_last_voice.pcm");
    }

    public static void deleteLastRawPcmFile() {
        try {
            java.io.File f = getLastRawPcmFile();
            if (f != null && f.exists()) {
                f.delete();
            }
        } catch (Throwable ignored) {
        }
    }

    private static final int SAMPLE_RATE = 48000;
    private static final int PITCH_BUF_SIZE = 8192;
    private static final int PITCH_MASK = PITCH_BUF_SIZE - 1;
    private static final int WIN_LEN = 1536; // 32 ms @ 48 kHz
    private static final int HOP = WIN_LEN / 2; // 16 ms @ 48 kHz
    private static final int SEARCH_RANGE = 288; // +/- 6 ms correlation search (down to ~83 Hz)
    private static final int GRAIN_LAG = 2600; // safe margin for ratio <= 1.45
    private static final int ECHO_DELAY = 8880; // 185 ms @ 48 kHz
    private static final int COMB_DELAY = 360; // 7.5 ms metallic comb @ 48 kHz
    private static final int AP1_DELAY = 113; // ~2.35 ms phase diffuser
    private static final int AP2_DELAY = 179; // ~3.73 ms phase diffuser

    private static final float[] HANN_TABLE = new float[WIN_LEN];
    static {
        for (int i = 0; i < WIN_LEN; i++) {
            HANN_TABLE[i] = (float) (0.5 * (1.0 - Math.cos(2.0 * Math.PI * i / WIN_LEN)));
        }
    }

    private static final class Biquad {
        float b0 = 1f, b1 = 0f, b2 = 0f, a1 = 0f, a2 = 0f;
        float x1 = 0f, x2 = 0f, y1 = 0f, y2 = 0f;

        void reset() {
            x1 = x2 = y1 = y2 = 0f;
        }

        void setHighPass(float freqHz) {
            double w0 = 2.0 * Math.PI * freqHz / SAMPLE_RATE;
            double cosw = Math.cos(w0);
            double sinw = Math.sin(w0);
            double alpha = sinw / (2.0 * 0.70710678);
            double a0 = 1.0 + alpha;
            b0 = (float) (((1.0 + cosw) * 0.5) / a0);
            b1 = (float) ((-(1.0 + cosw)) / a0);
            b2 = b0;
            a1 = (float) ((-2.0 * cosw) / a0);
            a2 = (float) ((1.0 - alpha) / a0);
        }

        void setLowPass(float freqHz) {
            double w0 = 2.0 * Math.PI * freqHz / SAMPLE_RATE;
            double cosw = Math.cos(w0);
            double sinw = Math.sin(w0);
            double alpha = sinw / (2.0 * 0.70710678);
            double a0 = 1.0 + alpha;
            b0 = (float) (((1.0 - cosw) * 0.5) / a0);
            b1 = (float) ((1.0 - cosw) / a0);
            b2 = b0;
            a1 = (float) ((-2.0 * cosw) / a0);
            a2 = (float) ((1.0 - alpha) / a0);
        }

        void setPeaking(float freqHz, float gainDb, float q) {
            double A = Math.pow(10.0, gainDb / 40.0);
            double w0 = 2.0 * Math.PI * freqHz / SAMPLE_RATE;
            double cosw = Math.cos(w0);
            double sinw = Math.sin(w0);
            double alpha = sinw / (2.0 * q);
            double a0 = 1.0 + alpha / A;
            b0 = (float) ((1.0 + alpha * A) / a0);
            b1 = (float) ((-2.0 * cosw) / a0);
            b2 = (float) ((1.0 - alpha * A) / a0);
            a1 = (float) ((-2.0 * cosw) / a0);
            a2 = (float) ((1.0 - alpha / A) / a0);
        }

        float tick(float x) {
            float y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
            x2 = x1;
            x1 = x;
            y2 = y1;
            y1 = y;
            return y;
        }
    }

    private final float[] inRing = new float[PITCH_BUF_SIZE];
    private final float[] olaBuf = new float[WIN_LEN];
    private final float[] prevTail = new float[HOP];
    private int pitchWritePos = 0;
    private int olaPos = 0;
    private boolean hasPrevTail = false;

    private double driftPhase1 = 0;
    private double driftPhase2 = 0;
    private double modPhase = 0;

    private final float[] echoBuf = new float[ECHO_DELAY];
    private int echoPos = 0;
    private float echoLp = 0f;

    private final float[] combBuf = new float[COMB_DELAY];
    private int combPos = 0;

    private final float[] ap1Buf = new float[AP1_DELAY];
    private int ap1Pos = 0;
    private final float[] ap2Buf = new float[AP2_DELAY];
    private int ap2Pos = 0;

    private float gateEnv = 0f;
    private float gateGain = 0.08f;

    private final Biquad inHp = new Biquad();
    private final Biquad eqLow = new Biquad();
    private final Biquad eqMid = new Biquad();
    private final Biquad postLp = new Biquad();
    private int lastMode = MODE_NORMAL;

    public synchronized void reset() {
        Arrays.fill(inRing, 0f);
        Arrays.fill(olaBuf, 0f);
        Arrays.fill(prevTail, 0f);
        pitchWritePos = 0;
        olaPos = 0;
        hasPrevTail = false;
        driftPhase1 = 0;
        driftPhase2 = 0;
        modPhase = 0;
        Arrays.fill(echoBuf, 0f);
        echoPos = 0;
        echoLp = 0f;
        Arrays.fill(combBuf, 0f);
        combPos = 0;
        Arrays.fill(ap1Buf, 0f);
        ap1Pos = 0;
        Arrays.fill(ap2Buf, 0f);
        ap2Pos = 0;
        gateEnv = 0f;
        gateGain = 0.08f;
        inHp.reset();
        eqLow.reset();
        eqMid.reset();
        postLp.reset();
        lastMode = MODE_NORMAL;
    }

    private void configureMode(int mode) {
        switch (mode) {
            case MODE_ANONYMOUS:
                inHp.setHighPass(110f);
                eqLow.setPeaking(250f, 3.0f, 0.9f);
                eqMid.setPeaking(1650f, -4.0f, 1.1f);
                postLp.setLowPass(4800f);
                break;
            case MODE_DIRTY_ANON:
                inHp.setHighPass(125f);
                eqLow.setPeaking(230f, 4.0f, 0.85f);
                eqMid.setPeaking(1550f, -5.0f, 1.0f);
                postLp.setLowPass(3900f);
                break;
            case MODE_CHIPMUNK:
                inHp.setHighPass(130f);
                postLp.setLowPass(6800f);
                break;
            case MODE_BASS:
                inHp.setHighPass(80f);
                eqLow.setPeaking(180f, 2.5f, 0.9f);
                postLp.setLowPass(4500f);
                break;
            case MODE_ROBOT:
                inHp.setHighPass(110f);
                postLp.setLowPass(4600f);
                break;
            case MODE_ECHO:
                inHp.setHighPass(90f);
                break;
            case MODE_TELEPHONE:
                inHp.setHighPass(340f);
                postLp.setLowPass(3200f);
                break;
            case MODE_STUDIO:
                inHp.setHighPass(85f);
                eqLow.setPeaking(190f, 1.8f, 0.9f);
                eqMid.setPeaking(3000f, 1.4f, 1.0f);
                postLp.setLowPass(7500f);
                break;
            case MODE_RADIO:
                inHp.setHighPass(460f);
                postLp.setLowPass(2650f);
                break;
        }
    }

    public static String getModeName(int mode) {
        switch (mode) {
            case MODE_ANONYMOUS: return "Анонимный (чистый)";
            case MODE_DIRTY_ANON: return "Грязный аноним";
            case MODE_CHIPMUNK: return "Бурундук (высокий)";
            case MODE_BASS: return "Бас (низкий)";
            case MODE_ROBOT: return "Робот";
            case MODE_ECHO: return "Эхо";
            case MODE_TELEPHONE: return "Телефон";
            case MODE_STUDIO: return "Студийный";
            case MODE_RADIO: return "Радио";
            default: return "Обычный";
        }
    }

    public static String getShortModeName(int mode) {
        switch (mode) {
            case MODE_ANONYMOUS: return "Аноним";
            case MODE_DIRTY_ANON: return "Грязный";
            case MODE_CHIPMUNK: return "Бурундук";
            case MODE_BASS: return "Бас";
            case MODE_ROBOT: return "Робот";
            case MODE_ECHO: return "Эхо";
            case MODE_TELEPHONE: return "Телефон";
            case MODE_STUDIO: return "Студия";
            case MODE_RADIO: return "Радио";
            default: return "Фильтр";
        }
    }

    public synchronized void process(ByteBuffer buffer, int byteCount) {
        process(buffer, byteCount, activeMode);
    }

    public synchronized void process(ByteBuffer buffer, int byteCount, int mode) {
        if (mode == MODE_NORMAL || buffer == null || byteCount < 2) {
            return;
        }
        mode = clampMode(mode);
        if (mode != lastMode) {
            reset();
            configureMode(mode);
            lastMode = mode;
        }
        buffer.order(ByteOrder.LITTLE_ENDIAN);
        int maxSamples = Math.min(byteCount / 2, buffer.capacity() / 2);

        for (int i = 0; i < maxSamples; i++) {
            int offset = i * 2;
            float s = buffer.getShort(offset);
            float out = s;
            switch (mode) {
                case MODE_ANONYMOUS:
                    out = processAnonymous(s);
                    break;
                case MODE_DIRTY_ANON:
                    out = processDirtyAnonymous(s);
                    break;
                case MODE_CHIPMUNK: {
                    float clean = applyNoiseGate(inHp.tick(s));
                    float shifted = processWsola(clean, 1.38);
                    out = softLimitUnity(postLp.tick(shifted), 26000f);
                    break;
                }
                case MODE_BASS: {
                    float clean = applyNoiseGate(inHp.tick(s));
                    float shifted = processWsola(clean, 0.76);
                    out = softLimitUnity(postLp.tick(eqLow.tick(shifted)), 26000f);
                    break;
                }
                case MODE_ROBOT:
                    out = processRobot(s);
                    break;
                case MODE_ECHO:
                    out = processEcho(s);
                    break;
                case MODE_TELEPHONE:
                    out = processTelephone(s);
                    break;
                case MODE_STUDIO:
                    out = processStudio(s);
                    break;
                case MODE_RADIO:
                    out = processRadio(s);
                    break;
            }
            buffer.putShort(offset, clamp(out));
        }
    }

    // Smooth downward expander: suppresses room hiss/hum below ~-42 dBFS without clipping words.
    private float applyNoiseGate(float x) {
        float mag = Math.abs(x);
        float envCoeff = (mag > gateEnv) ? 0.008f : 0.00018f;
        gateEnv += envCoeff * (mag - gateEnv);

        final float kOpen = 620f;
        final float kThresh = 260f;
        final float kFloor = 0.06f;
        float target = 1f;
        if (gateEnv < kOpen) {
            if (gateEnv <= kThresh * 0.25f) {
                target = kFloor;
            } else {
                float t = (gateEnv - kThresh * 0.25f) / (kOpen - kThresh * 0.25f);
                if (t < 0f) t = 0f;
                if (t > 1f) t = 1f;
                target = kFloor + (1f - kFloor) * (t * t);
            }
        }
        float gainCoeff = (target > gateGain) ? 0.006f : 0.00035f;
        gateGain += gainCoeff * (target - gateGain);
        return x * gateGain;
    }

    // Two cascaded Schroeder all-pass stages: flat magnitude (no hiss/echo), scrambles phase fingerprint.
    private float applyAllPass(float x, float g) {
        float d1 = ap1Buf[ap1Pos];
        float v1 = x + g * d1;
        ap1Buf[ap1Pos] = v1;
        if (++ap1Pos >= AP1_DELAY) ap1Pos = 0;
        float y1 = d1 - g * v1;

        float d2 = ap2Buf[ap2Pos];
        float v2 = y1 + g * d2;
        ap2Buf[ap2Pos] = v2;
        if (++ap2Pos >= AP2_DELAY) ap2Pos = 0;
        return d2 - g * v2;
    }

    private float readRingLinear(double absPos) {
        while (absPos < 0.0) absPos += PITCH_BUF_SIZE;
        int i0 = ((int) absPos) & PITCH_MASK;
        int i1 = (i0 + 1) & PITCH_MASK;
        float frac = (float) (absPos - Math.floor(absPos));
        return inRing[i0] * (1f - frac) + inRing[i1] * frac;
    }

    // Catmull-Rom 4-point cubic interpolation avoids resampling hiss/aliasing on pitch shifts.
    private float readRingCubic(double absPos) {
        while (absPos < 0.0) absPos += PITCH_BUF_SIZE;
        int i1 = ((int) absPos) & PITCH_MASK;
        int i0 = (i1 - 1) & PITCH_MASK;
        int i2 = (i1 + 1) & PITCH_MASK;
        int i3 = (i1 + 2) & PITCH_MASK;
        float t = (float) (absPos - Math.floor(absPos));
        float y0 = inRing[i0];
        float y1 = inRing[i1];
        float y2 = inRing[i2];
        float y3 = inRing[i3];
        float c1 = 0.5f * (y2 - y0);
        float c2 = y0 - 2.5f * y1 + 2.0f * y2 - 0.5f * y3;
        float c3 = 0.5f * (y3 - y0) + 1.5f * (y1 - y2);
        return ((c3 * t + c2) * t + c1) * t + y1;
    }

    private float evalGrainScore(double nomStart, int offset, double ratio, float prevEnergy) {
        double base = nomStart + offset;
        float dot = 0f;
        float candEnergy = 0f;
        for (int k = 0; k < HOP; k += 16) {
            float p = prevTail[k];
            float c = readRingLinear(base + k * ratio);
            dot += p * c;
            candEnergy += c * c;
        }
        float denom = (float) Math.sqrt(prevEnergy * candEnergy) + 1.0e-3f;
        float penalty = 1f - 0.00018f * Math.abs(offset);
        return (dot / denom) * penalty;
    }

    private void synthesizeGrain(double ratio) {
        double nomStart = (double) (pitchWritePos - GRAIN_LAG);
        int bestOffset = 0;

        if (hasPrevTail) {
            float prevEnergy = 0f;
            for (int k = 0; k < HOP; k += 16) {
                float p = prevTail[k];
                prevEnergy += p * p;
            }
            if (prevEnergy > 1.0e5f) {
                float bestScore = -1f;
                for (int off = -SEARCH_RANGE; off <= SEARCH_RANGE; off += 4) {
                    float score = evalGrainScore(nomStart, off, ratio, prevEnergy);
                    if (score > bestScore) {
                        bestScore = score;
                        bestOffset = off;
                    }
                }
                int coarse = bestOffset;
                int startOff = Math.max(-SEARCH_RANGE, coarse - 3);
                int endOff = Math.min(SEARCH_RANGE, coarse + 3);
                for (int off = startOff; off <= endOff; off++) {
                    if (off == coarse) continue;
                    float score = evalGrainScore(nomStart, off, ratio, prevEnergy);
                    if (score > bestScore) {
                        bestScore = score;
                        bestOffset = off;
                    }
                }
            }
        }

        double start = nomStart + bestOffset;
        for (int k = 0; k < WIN_LEN; k++) {
            float s = readRingCubic(start + k * ratio);
            olaBuf[k] += s * HANN_TABLE[k];
            if (k >= HOP) {
                prevTail[k - HOP] = s;
            }
        }
        hasPrevTail = true;
    }

    private float processWsola(float x, double ratio) {
        inRing[pitchWritePos] = x;
        pitchWritePos = (pitchWritePos + 1) & PITCH_MASK;

        if (olaPos == 0) {
            synthesizeGrain(ratio);
        }
        float out = olaBuf[olaPos];
        olaPos++;
        if (olaPos >= HOP) {
            System.arraycopy(olaBuf, HOP, olaBuf, 0, HOP);
            Arrays.fill(olaBuf, HOP, WIN_LEN, 0f);
            olaPos = 0;
        }
        return out;
    }

    private float processAnonymous(float x) {
        float clean = applyNoiseGate(inHp.tick(x));
        double drift = 0.022 * Math.sin(driftPhase1) + 0.013 * Math.sin(driftPhase2);
        driftPhase1 += 2.0 * Math.PI * 0.55 / SAMPLE_RATE;
        driftPhase2 += 2.0 * Math.PI * 1.31 / SAMPLE_RATE;
        if (driftPhase1 >= 2.0 * Math.PI) driftPhase1 -= 2.0 * Math.PI;
        if (driftPhase2 >= 2.0 * Math.PI) driftPhase2 -= 2.0 * Math.PI;

        float shifted = processWsola(clean, 0.74 + drift);
        float shaped = postLp.tick(eqMid.tick(eqLow.tick(shifted)));
        float diffused = applyAllPass(shaped, 0.35f);
        return softLimitUnity(diffused, 25000f);
    }

    private float processDirtyAnonymous(float x) {
        float clean = applyNoiseGate(inHp.tick(x));
        double drift = 0.032 * Math.sin(driftPhase1) + 0.018 * Math.sin(driftPhase2);
        driftPhase1 += 2.0 * Math.PI * 0.73 / SAMPLE_RATE;
        driftPhase2 += 2.0 * Math.PI * 1.79 / SAMPLE_RATE;
        if (driftPhase1 >= 2.0 * Math.PI) driftPhase1 -= 2.0 * Math.PI;
        if (driftPhase2 >= 2.0 * Math.PI) driftPhase2 -= 2.0 * Math.PI;

        float shifted = processWsola(clean, 0.66 + drift);
        float shaped = postLp.tick(eqMid.tick(eqLow.tick(shifted)));
        float diffused = applyAllPass(shaped, 0.45f);
        return softLimitUnity(diffused, 22000f);
    }

    private float processRobot(float x) {
        float clean = applyNoiseGate(inHp.tick(x));
        double mod = Math.sin(modPhase);
        modPhase += 2.0 * Math.PI * 110.0 / SAMPLE_RATE;
        if (modPhase >= 2.0 * Math.PI) modPhase -= 2.0 * Math.PI;
        float ring = (float) (clean * (0.28 + 0.72 * mod));
        float delayed = combBuf[combPos];
        float comb = softLimitUnity(ring + delayed * 0.42f, 26000f);
        combBuf[combPos] = comb;
        if (++combPos >= COMB_DELAY) combPos = 0;
        return postLp.tick(comb * 1.35f);
    }

    private float processEcho(float x) {
        float clean = applyNoiseGate(inHp.tick(x));
        float delayed = echoBuf[echoPos];
        echoLp += 0.34f * (delayed - echoLp);
        float out = softLimitUnity(clean + echoLp * 0.46f, 29000f);
        echoBuf[echoPos] = softLimitUnity(clean + echoLp * 0.40f, 27000f);
        if (++echoPos >= ECHO_DELAY) echoPos = 0;
        return out;
    }

    private float processTelephone(float x) {
        float clean = applyNoiseGate(inHp.tick(x));
        return softLimitUnity(postLp.tick(clean) * 1.5f, 23000f);
    }

    private float processStudio(float x) {
        float clean = applyNoiseGate(inHp.tick(x));
        float shaped = postLp.tick(eqMid.tick(eqLow.tick(clean)));
        return softLimitUnity(shaped, 26000f);
    }

    private float processRadio(float x) {
        float clean = applyNoiseGate(inHp.tick(x));
        return softLimitUnity(postLp.tick(clean) * 1.8f, 21000f);
    }

    // Unity small-signal gain limiter: never boosts quiet background noise.
    private static float softLimitUnity(float x, float ceiling) {
        return (float) (Math.tanh((double) x / (double) ceiling) * (double) ceiling);
    }

    private static short clamp(float v) {
        if (v > 32767f) return 32767;
        if (v < -32768f) return -32768;
        return (short) Math.round(v);
    }
}
