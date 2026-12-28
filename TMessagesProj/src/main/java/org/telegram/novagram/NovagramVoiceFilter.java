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

    // Power-of-two ring buffer; read head stays strictly behind pitchWritePos.
    private static final int PITCH_BUF_SIZE = 8192;
    private static final int PITCH_MASK = PITCH_BUF_SIZE - 1;
    private static final int WIN_LEN = 2048;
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

    private double modPhase = 0;

    // Echo delay buffer (185 ms @ 48 kHz)
    private static final int ECHO_DELAY = 8880;
    private final float[] echoBuf = new float[ECHO_DELAY];
    private int echoPos = 0;
    private float echoLp = 0f;

    // Robot metallic comb delay buffer (7.5 ms @ 48 kHz)
    private static final int COMB_DELAY = 360;
    private final float[] combBuf = new float[COMB_DELAY];
    private int combPos = 0;

    private float hpPrevIn = 0f;
    private float hpPrevOut = 0f;
    private float lpPrevOut = 0f;
    private float postLpOut = 0f;
    private int lastMode = MODE_NORMAL;

    public synchronized void reset() {
        Arrays.fill(pitchRing, (short) 0);
        pitchWritePos = 0;
        phase1 = 0;
        phase2 = HALF_WIN;
        modPhase = 0;
        Arrays.fill(echoBuf, 0f);
        echoPos = 0;
        echoLp = 0f;
        Arrays.fill(combBuf, 0f);
        combPos = 0;
        hpPrevIn = 0f;
        hpPrevOut = 0f;
        lpPrevOut = 0f;
        postLpOut = 0f;
        lastMode = MODE_NORMAL;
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
            lastMode = mode;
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
                    out = processPitch(clamp(applyHp(s, 0.984f)), 1.42);
                    break;
                case MODE_BASS: {
                    float pitched = processPitch(s, 0.74);
                    postLpOut += 0.51f * (pitched - postLpOut);
                    out = clamp(softLimit(postLpOut * 1.12f, 24000f, 29000f));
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
            buffer.putShort(offset, out);
        }
    }

    private float applyHp(float x, float coeff) {
        float hp = coeff * (hpPrevOut + x - hpPrevIn);
        hpPrevIn = x;
        hpPrevOut = hp;
        return hp;
    }

    private short processAnonymous(short sample) {
        // High-pass before pitch shift, low-pass after so intelligibility stays high (~4.6 kHz).
        float hp = applyHp(sample, 0.988f);
        float pitched = processPitch(clamp(hp), 0.69);
        postLpOut += 0.45f * (pitched - postLpOut);
        return clamp(softLimit(postLpOut * 1.18f, 24000f, 29000f));
    }

    private short processDirtyAnonymous(short sample) {
        float hp = applyHp(sample, 0.986f);
        float pitched = processPitch(clamp(hp), 0.63);
        double growl = 0.84 + 0.16 * Math.sin(modPhase);
        modPhase += 2.0 * Math.PI * 31.0 / SAMPLE_RATE;
        if (modPhase >= 2.0 * Math.PI) modPhase -= 2.0 * Math.PI;
        float driven = softLimit((float) (pitched * growl * 1.25), 13500f, 25500f);
        postLpOut += 0.41f * (driven - postLpOut);
        return clamp(postLpOut);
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
        // Clean 110 Hz ring modulation + 7.5 ms metallic comb + symmetric quantization.
        double mod = Math.sin(modPhase);
        modPhase += 2.0 * Math.PI * 110.0 / SAMPLE_RATE;
        if (modPhase >= 2.0 * Math.PI) modPhase -= 2.0 * Math.PI;
        float ring = (float) (sample * (0.25 + 0.75 * mod));
        float delayed = combBuf[combPos];
        float comb = softLimit(ring + delayed * 0.42f, 24000f, 30000f);
        combBuf[combPos] = comb;
        combPos++;
        if (combPos >= COMB_DELAY) combPos = 0;
        float quantized = Math.round(comb / 128f) * 128f;
        return clamp(quantized);
    }

    private short processEcho(short sample) {
        // Damped feedback (~3.4 kHz LPF) keeps repeats warm and prevents harsh clipping.
        float delayed = echoBuf[echoPos];
        echoLp += 0.36f * (delayed - echoLp);
        float out = softLimit(sample + echoLp * 0.46f, 28000f, 31500f);
        echoBuf[echoPos] = softLimit(sample + echoLp * 0.42f, 26000f, 30000f);
        echoPos++;
        if (echoPos >= ECHO_DELAY) echoPos = 0;
        return clamp(out);
    }

    private short processTelephone(short sample) {
        // ~340 Hz .. ~3.2 kHz bandpass with gentle saturation.
        float hp = applyHp(sample, 0.955f);
        lpPrevOut += 0.34f * (hp - lpPrevOut);
        return clamp(softLimit(lpPrevOut * 1.45f, 17000f, 25000f));
    }

    private short processStudio(short sample) {
        // Gentle 85 Hz rumble cut, subtle upper-mid presence, and soft loudness leveling.
        float hp = applyHp(sample, 0.989f);
        lpPrevOut += 0.21f * (hp - lpPrevOut);
        float presence = hp + 0.18f * (hp - lpPrevOut);
        return clamp(softLimit(presence * 1.15f, 20000f, 28000f));
    }

    private short processRadio(short sample) {
        // Tight ~480 Hz .. ~2.65 kHz walkie-talkie bandpass with crisp compression.
        float hp = applyHp(sample, 0.939f);
        lpPrevOut += 0.29f * (hp - lpPrevOut);
        float driven = softLimit(lpPrevOut * 1.9f, 14000f, 24000f);
        postLpOut += 0.38f * (driven - postLpOut);
        return clamp(postLpOut);
    }

    private static float softLimit(float x, float drive, float ceiling) {
        return (float) (Math.tanh((double) x / (double) drive) * (double) ceiling);
    }

    private static short clamp(float v) {
        if (v > 32767f) return 32767;
        if (v < -32768f) return -32768;
        return (short) v;
    }
}
