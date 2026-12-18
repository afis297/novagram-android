package org.telegram.novagram;

import java.security.SecureRandom;
import java.util.Arrays;

/**
 * Constant-time RFC 7748 X25519 implementation using 16-bit limbs
 * (TweetNaCl-style field arithmetic, no BigInteger).
 */
public final class Curve25519 {

    private static final long[] A24 = new long[16];

    static {
        A24[0] = 121665;
    }

    public static byte[] generatePrivateKey(SecureRandom random) {
        byte[] k = new byte[32];
        random.nextBytes(k);
        clamp(k);
        return k;
    }

    public static byte[] generatePublicKey(byte[] privateKey) {
        byte[] basePoint = new byte[32];
        basePoint[0] = 9;
        return scalarMult(privateKey, basePoint);
    }

    public static void clamp(byte[] k) {
        if (k == null || k.length < 32) {
            return;
        }
        k[0] &= (byte) 248;
        k[31] &= 127;
        k[31] |= 64;
    }

    public static byte[] scalarMult(byte[] scalar, byte[] uCoordinate) {
        if (scalar == null || scalar.length != 32
                || uCoordinate == null || uCoordinate.length != 32) {
            return null;
        }
        byte[] z = Arrays.copyOf(scalar, 32);
        clamp(z);
        try {
            long[] x = new long[16];
            long[] a = new long[16];
            long[] b = new long[16];
            long[] c = new long[16];
            long[] d = new long[16];
            long[] e = new long[16];
            long[] f = new long[16];
            unpack25519(x, uCoordinate);
            for (int i = 0; i < 16; i++) {
                b[i] = x[i];
                d[i] = 0;
                a[i] = 0;
                c[i] = 0;
            }
            a[0] = 1;
            d[0] = 1;
            for (int i = 254; i >= 0; --i) {
                int r = ((z[i >>> 3] & 0xFF) >>> (i & 7)) & 1;
                sel25519(a, b, r);
                sel25519(c, d, r);
                A(e, a, c);
                Z(a, a, c);
                A(c, b, d);
                Z(b, b, d);
                S(d, e);
                S(f, a);
                M(a, c, a);
                M(c, b, e);
                A(e, a, c);
                Z(a, a, c);
                S(b, a);
                Z(c, d, f);
                M(a, c, A24);
                A(a, a, d);
                M(c, c, a);
                M(a, d, f);
                M(d, b, x);
                S(b, e);
                sel25519(a, b, r);
                sel25519(c, d, r);
            }
            inv25519(c, c);
            M(a, a, c);
            byte[] out = new byte[32];
            pack25519(out, a);
            boolean allZero = true;
            for (int i = 0; i < 32; i++) {
                if (out[i] != 0) {
                    allZero = false;
                    break;
                }
            }
            return allZero ? null : out;
        } finally {
            Arrays.fill(z, (byte) 0);
        }
    }

    private static void car25519(long[] o) {
        for (int i = 0; i < 16; i++) {
            o[i] += (1L << 16);
            long c = o[i] >> 16;
            int next = (i < 15) ? (i + 1) : 0;
            long carry = c - 1;
            o[next] += carry + 37 * carry * (i == 15 ? 1 : 0);
            o[i] -= c << 16;
        }
    }

    private static void sel25519(long[] p, long[] q, long b) {
        long c = ~(b - 1);
        for (int i = 0; i < 16; i++) {
            long t = c & (p[i] ^ q[i]);
            p[i] ^= t;
            q[i] ^= t;
        }
    }

    private static void pack25519(byte[] o, long[] n) {
        long[] m = new long[16];
        long[] t = new long[16];
        for (int i = 0; i < 16; i++) {
            t[i] = n[i];
        }
        car25519(t);
        car25519(t);
        car25519(t);
        for (int j = 0; j < 2; j++) {
            m[0] = t[0] - 0xffed;
            for (int i = 1; i < 15; i++) {
                m[i] = t[i] - 0xffff - ((m[i - 1] >> 16) & 1);
                m[i - 1] &= 0xffff;
            }
            m[15] = t[15] - 0x7fff - ((m[14] >> 16) & 1);
            long b = (m[15] >> 16) & 1;
            m[14] &= 0xffff;
            sel25519(t, m, 1 - b);
        }
        for (int i = 0; i < 16; i++) {
            o[2 * i] = (byte) (t[i] & 0xff);
            o[2 * i + 1] = (byte) (t[i] >> 8);
        }
    }

    private static void unpack25519(long[] o, byte[] n) {
        for (int i = 0; i < 16; i++) {
            o[i] = (n[2 * i] & 0xffL) + ((n[2 * i + 1] & 0xffL) << 8);
        }
        o[15] &= 0x7fff;
    }

    private static void A(long[] o, long[] a, long[] b) {
        for (int i = 0; i < 16; i++) {
            o[i] = a[i] + b[i];
        }
    }

    private static void Z(long[] o, long[] a, long[] b) {
        for (int i = 0; i < 16; i++) {
            o[i] = a[i] - b[i];
        }
    }

    private static void M(long[] o, long[] a, long[] b) {
        long[] t = new long[31];
        for (int i = 0; i < 16; i++) {
            long ai = a[i];
            for (int j = 0; j < 16; j++) {
                t[i + j] += ai * b[j];
            }
        }
        for (int i = 0; i < 15; i++) {
            t[i] += 38 * t[i + 16];
        }
        for (int i = 0; i < 16; i++) {
            o[i] = t[i];
        }
        car25519(o);
        car25519(o);
    }

    private static void S(long[] o, long[] a) {
        M(o, a, a);
    }

    private static void inv25519(long[] o, long[] in) {
        long[] c = new long[16];
        for (int i = 0; i < 16; i++) {
            c[i] = in[i];
        }
        for (int a = 253; a >= 0; a--) {
            S(c, c);
            if (a != 2 && a != 4) {
                M(c, c, in);
            }
        }
        for (int i = 0; i < 16; i++) {
            o[i] = c[i];
        }
    }
}
