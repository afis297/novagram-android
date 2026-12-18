package org.telegram.novagram;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * 48 kHz mono 16-bit PCM voice-changer DSP processor.
 * Modes: 0=Normal, 1=Anonymous (stable low pitch + formant warmth), 2=Chipmunk, 3=Bass, 4=Robot, 5=Echo, 6=Telephone.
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
    public static final int MODE_COUNT = 8;

    public static volatile int activeMode = MODE_NORMAL;

    public static void setActiveMode(int mode) {
        activeMode = (mode >= MODE_NORMAL && mode < MODE_COUNT) ? mode : MODE_NORMAL;
    }

    public static void resetActiveMode() {
        activeMode = (NovagramConfig.voiceFilterMode >= MODE_NORMAL && NovagramConfig.voiceFilterMode < MODE_COUNT)
                ? NovagramConfig.voiceFilterMode : MODE_NORMAL;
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

    // Power-of-two ring buffer; read head stays strictly behind pitchWritePos
    private static final int PITCH_BUF_SIZE = 4096;
    private static final int PITCH_MASK = PITCH_BUF_SIZE - 1;
    private static final int WIN_LEN = 1280;
    private static final int HALF_WIN = WIN_LEN / 2;
    private static final int SAFETY_LAG = 64;
    private static final float[] HANN_TABLE = new float[WIN_LEN];
    static {
        for (int i = 0; i < WIN_LEN; i++) {
            HANN_TABLE[i] = (float) (0.5 * (1.0 - Math.cos(2.0 * Math.PI * i / WIN_LEN)));
        }
    }

    private final short[] pitchRing = new short[PITCH_BUF_SIZE];
    private int pitchWritePos = 0;
    private double phase1 = 0;
    private double phase2 = HALF_WIN;

    // Robot ring-modulator phase
    private double robotPhase = 0;

    // Echo delay buffer (180 ms @ 48 kHz)
    private static final int ECHO_DELAY = 8640;
    private final short[] echoBuf = new short[ECHO_DELAY];
    private int echoPos = 0;

    // Warm / Telephone IIR filter states
    private float hpPrevIn = 0f;
    private float hpPrevOut = 0f;
    private float lpPrevOut = 0f;
    private float anonHpIn = 0f;
    private float anonHpOut = 0f;
    private float anonLpOut = 0f;

    public synchronized void reset() {
        java.util.Arrays.fill(pitchRing, (short) 0);
        pitchWritePos = 0;
        phase1 = 0;
        phase2 = HALF_WIN;
        robotPhase = 0;
        java.util.Arrays.fill(echoBuf, (short) 0);
        echoPos = 0;
        hpPrevIn = 0f;
        hpPrevOut = 0f;
        lpPrevOut = 0f;
        anonHpIn = 0f;
        anonHpOut = 0f;
        anonLpOut = 0f;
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
        buffer.order(ByteOrder.LITTLE_ENDIAN);
        int maxSamples = Math.min(byteCount / 2, buffer.capacity() / 2);

        for (int i = 0; i < maxSamples; i++) {
            int offset = i * 2;
            short s = buffer.getShort(offset);
            short out = s;
            switch (mode) {
                case MODE_ANONYMOUS:
                    out = processAnonymous(s);
                    break;
                case MODE_DIRTY_ANON:
                    out = processDirtyAnonymous(s);
                    break;
                case MODE_CHIPMUNK:
                    out = processPitch(s, 1.38);
                    break;
                case MODE_BASS:
                    out = processPitch(s, 0.72);
                    break;
                case MODE_ROBOT:
                    out = processRobot(s);
                    break;
                case MODE_ECHO:
                    out = processEcho(s);
                    break;
                case MODE_TELEPHONE:
                    out = processTelephone(s);
                    break;
            }
            buffer.putShort(offset, out);
        }
    }

    private short processAnonymous(short sample) {
        // Stable deep pitch shift (0.68x) + warm 95 Hz..4.2 kHz voice shaping
        float x = sample;
        float hp = 0.988f * (anonHpOut + x - anonHpIn);
        anonHpIn = x;
        anonHpOut = hp;
        float lp = anonLpOut + 0.38f * (hp - anonLpOut);
        anonLpOut = lp;
        return processPitch(clamp(lp * 1.15f), 0.68);
    }

    private short processDirtyAnonymous(short sample) {
        // Gritty intelligible anonymizer: 0.64x pitch + 28 Hz growl + bandpass + warm soft-clip
        float x = sample;
        float hp = 0.980f * (anonHpOut + x - anonHpIn);
        anonHpIn = x;
        anonHpOut = hp;
        float lp = anonLpOut + 0.34f * (hp - anonLpOut);
        anonLpOut = lp;
        short pitched = processPitch(clamp(lp * 1.25f), 0.64);
        double growl = 0.80 + 0.20 * Math.sin(robotPhase);
        robotPhase += 2.0 * Math.PI * 28.0 / SAMPLE_RATE;
        if (robotPhase >= 2.0 * Math.PI) robotPhase -= 2.0 * Math.PI;
        double driven = (pitched * growl) / 9000.0;
        return clamp((float) (Math.tanh(driven) * 23000.0));
    }

    private short processPitch(short sample, double ratio) {
        pitchRing[pitchWritePos] = sample;

        double delta = ratio - 1.0;
        phase1 += delta;
        phase2 += delta;
        while (phase1 >= WIN_LEN) phase1 -= WIN_LEN;
        while (phase1 < 0) phase1 += WIN_LEN;
        while (phase2 >= WIN_LEN) phase2 -= WIN_LEN;
        while (phase2 < 0) phase2 += WIN_LEN;

        float s1 = readRing(pitchWritePos - WIN_LEN - SAFETY_LAG + phase1);
        float s2 = readRing(pitchWritePos - WIN_LEN - SAFETY_LAG + phase2);

        int idx = (int) phase1;
        if (idx < 0) idx = 0;
        if (idx >= WIN_LEN) idx = WIN_LEN - 1;
        float w1 = HANN_TABLE[idx];
        float w2 = 1.0f - w1;
        float mixed = s1 * w1 + s2 * w2;

        pitchWritePos = (pitchWritePos + 1) & PITCH_MASK;
        return clamp(mixed);
    }

    private float readRing(double absPos) {
        while (absPos < 0) absPos += PITCH_BUF_SIZE;
        int i0 = ((int) absPos) & PITCH_MASK;
        int i1 = (i0 + 1) & PITCH_MASK;
        float frac = (float) (absPos - Math.floor(absPos));
        return pitchRing[i0] * (1f - frac) + pitchRing[i1] * frac;
    }

    private short processRobot(short sample) {
        double mod = Math.sin(robotPhase);
        robotPhase += 2.0 * Math.PI * 55.0 / SAMPLE_RATE;
        if (robotPhase >= 2.0 * Math.PI) robotPhase -= 2.0 * Math.PI;
        float val = (float) (sample * (0.35 + 0.65 * mod));
        int q = ((int) val) & ~0xFF;
        return clamp(q);
    }

    private short processEcho(short sample) {
        short delayed = echoBuf[echoPos];
        float mixed = sample + delayed * 0.45f;
        short out = clamp(mixed);
        echoBuf[echoPos] = out;
        echoPos++;
        if (echoPos >= ECHO_DELAY) echoPos = 0;
        return out;
    }

    private short processTelephone(short sample) {
        float x = sample;
        float hp = 0.955f * (hpPrevOut + x - hpPrevIn);
        hpPrevIn = x;
        hpPrevOut = hp;
        float lp = lpPrevOut + 0.30f * (hp - lpPrevOut);
        lpPrevOut = lp;
        float boosted = lp * 1.6f;
        return clamp((float) (Math.tanh(boosted / 16000.0) * 24000.0));
    }

    private static short clamp(float v) {
        if (v > 32767f) return 32767;
        if (v < -32768f) return -32768;
        return (short) v;
    }
}
