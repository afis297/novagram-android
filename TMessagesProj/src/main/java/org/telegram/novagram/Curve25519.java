package org.telegram.novagram;

import java.math.BigInteger;
import java.security.SecureRandom;
import java.util.Arrays;

/**
 * Clean RFC 7748 X25519 implementation in Java.
 * Fully compatible with OpenSSL EVP_PKEY_X25519.
 */
public final class Curve25519 {

    private static final BigInteger P = BigInteger.valueOf(2).pow(255).subtract(BigInteger.valueOf(19));
    private static final BigInteger A24 = BigInteger.valueOf(121665); // (486662 - 2) / 4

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
        k[0] &= 248;
        k[31] &= 127;
        k[31] |= 64;
    }

    public static byte[] scalarMult(byte[] scalar, byte[] uCoordinate) {
        byte[] clampedScalar = Arrays.copyOf(scalar, 32);
        clamp(clampedScalar);

        BigInteger x_1 = decodeLittleEndian(uCoordinate, 32);
        BigInteger x_2 = BigInteger.ONE;
        BigInteger z_2 = BigInteger.ZERO;
        BigInteger x_3 = x_1;
        BigInteger z_3 = BigInteger.ONE;
        int swap = 0;

        for (int t = 254; t >= 0; t--) {
            int k_t = (clampedScalar[t / 8] >>> (t % 8)) & 1;
            swap ^= k_t;

            if (swap == 1) {
                BigInteger tempX = x_2; x_2 = x_3; x_3 = tempX;
                BigInteger tempZ = z_2; z_2 = z_3; z_3 = tempZ;
            }
            swap = k_t;

            BigInteger A = x_2.add(z_2).mod(P);
            BigInteger AA = A.multiply(A).mod(P);
            BigInteger B = x_2.subtract(z_2).mod(P);
            BigInteger BB = B.multiply(B).mod(P);
            BigInteger E = AA.subtract(BB).mod(P);
            BigInteger C = x_3.add(z_3).mod(P);
            BigInteger D = x_3.subtract(z_3).mod(P);
            BigInteger DA = D.multiply(A).mod(P);
            BigInteger CB = C.multiply(B).mod(P);

            x_3 = DA.add(CB).mod(P);
            x_3 = x_3.multiply(x_3).mod(P);
            z_3 = DA.subtract(CB).mod(P);
            z_3 = x_1.multiply(z_3.multiply(z_3).mod(P)).mod(P);
            x_2 = AA.multiply(BB).mod(P);
            z_2 = E.multiply(AA.add(A24.multiply(E).mod(P)).mod(P)).mod(P);
        }

        if (swap == 1) {
            BigInteger tempX = x_2; x_2 = x_3; x_3 = tempX;
            BigInteger tempZ = z_2; z_2 = z_3; z_3 = tempZ;
        }
        Arrays.fill(clampedScalar, (byte) 0);

        if (z_2.signum() == 0 || z_2.mod(P).signum() == 0) {
            return null;
        }
        BigInteger result = x_2.multiply(z_2.modInverse(P)).mod(P);
        byte[] encoded = encodeLittleEndian(result, 32);
        boolean allZero = true;
        for (int i = 0; i < 32; i++) {
            if (encoded[i] != 0) {
                allZero = false;
                break;
            }
        }
        if (allZero) {
            return null;
        }
        return encoded;
    }

    private static BigInteger decodeLittleEndian(byte[] b, int len) {
        byte[] copy = new byte[len];
        for (int i = 0; i < len; i++) {
            copy[i] = b[len - 1 - i];
        }
        return new BigInteger(1, copy);
    }

    private static byte[] encodeLittleEndian(BigInteger n, int len) {
        byte[] raw = n.toByteArray();
        byte[] result = new byte[len];
        int rawLen = raw.length;
        for (int i = 0; i < len; i++) {
            int srcIdx = rawLen - 1 - i;
            if (srcIdx >= 0) {
                result[i] = raw[srcIdx];
            } else {
                result[i] = 0;
            }
        }
        return result;
    }
}
