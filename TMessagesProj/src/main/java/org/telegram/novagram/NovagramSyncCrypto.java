package org.telegram.novagram;

import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.text.TextUtils;
import android.util.Base64;

import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Package-private AES-256-GCM, HMAC-SHA256, replay guard, and Keystore secret helpers for LAN sync. */
final class NovagramSyncCrypto {
    private static final long SYNC_AUTH_WINDOW_MS = 5 * 60_000L;
    private static final int MAX_SEEN_AUTH_TAGS = 1024;
    private static final String SECRET_KEYSTORE_ALIAS = "novagram_sync_peer_key_v1";
    private static final String SECRET_ENC_PREFIX = "enc:";
    private static final SecureRandom syncRandom = new SecureRandom();
    private static final LinkedHashMap<String, Long> seenAuthTags = new LinkedHashMap<>();

    private NovagramSyncCrypto() {
    }

    private static byte[] deriveSyncSubkey(String secret, String purpose) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        md.update(("novagram_sync_v1|" + purpose + "|" + secret).getBytes(StandardCharsets.UTF_8));
        return md.digest();
    }

    static byte[] deriveSyncEncKey(String secret) throws Exception {
        return deriveSyncSubkey(secret, "enc");
    }

    static byte[] deriveSyncAuthKey(String secret) throws Exception {
        return deriveSyncSubkey(secret, "auth");
    }

    static String makeSyncNonce() {
        byte[] raw = new byte[16];
        syncRandom.nextBytes(raw);
        return hexBytes(raw);
    }

    static byte[] buildSyncAad(String direction, String method, String path, String requestNonce) {
        String m = method != null ? method.toUpperCase(Locale.ROOT) : "";
        String p = path != null ? path : "";
        String n = requestNonce != null ? requestNonce : "";
        return (direction + "|" + m + "|" + p + "|" + n).getBytes(StandardCharsets.UTF_8);
    }

    private static String hexBytes(byte[] bytes) {
        char[] hex = "0123456789abcdef".toCharArray();
        StringBuilder sb = new StringBuilder(bytes.length * 2);
        for (byte b : bytes) {
            int v = b & 0xFF;
            sb.append(hex[v >>> 4]).append(hex[v & 0x0F]);
        }
        return sb.toString();
    }

    private static byte[] syncAuthTag(String secret, String method, String path, byte[] body, String timestamp) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(deriveSyncAuthKey(secret), "HmacSHA256"));
        mac.update(timestamp.getBytes(StandardCharsets.UTF_8));
        mac.update((byte) '\n');
        mac.update(method.toUpperCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));
        mac.update((byte) '\n');
        mac.update(path.getBytes(StandardCharsets.UTF_8));
        mac.update((byte) '\n');
        if (body != null && body.length > 0) {
            mac.update(body);
        }
        return mac.doFinal();
    }

    static String buildSyncAuth(String secret, String method, String path, byte[] body) throws Exception {
        String ts = String.valueOf(System.currentTimeMillis());
        return ts + ":" + hexBytes(syncAuthTag(secret, method, path, body, ts));
    }

    static boolean verifySyncAuth(String secret, String method, String path, byte[] body, String header) {
        if (secret == null || secret.isEmpty() || header == null || header.isEmpty()) {
            return false;
        }
        int colon = header.indexOf(':');
        if (colon <= 0 || colon >= header.length() - 1) {
            return false;
        }
        String ts = header.substring(0, colon).trim();
        String provided = header.substring(colon + 1).trim().toLowerCase(Locale.ROOT);
        long tsMs;
        try {
            tsMs = Long.parseLong(ts);
        } catch (NumberFormatException e) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (Math.abs(now - tsMs) > SYNC_AUTH_WINDOW_MS) {
            return false;
        }
        try {
            String expected = hexBytes(syncAuthTag(secret, method, path, body, ts));
            if (!MessageDigest.isEqual(
                    expected.getBytes(StandardCharsets.UTF_8),
                    provided.getBytes(StandardCharsets.UTF_8))) {
                return false;
            }
        } catch (Exception e) {
            return false;
        }
        // Reject replayed auth tags within the validity window.
        synchronized (seenAuthTags) {
            Iterator<Map.Entry<String, Long>> it = seenAuthTags.entrySet().iterator();
            while (it.hasNext()) {
                if (now - it.next().getValue() > SYNC_AUTH_WINDOW_MS) {
                    it.remove();
                }
            }
            String replayKey = ts + ":" + provided;
            if (seenAuthTags.containsKey(replayKey)) {
                return false;
            }
            while (seenAuthTags.size() >= MAX_SEEN_AUTH_TAGS) {
                Iterator<Map.Entry<String, Long>> oldest = seenAuthTags.entrySet().iterator();
                if (oldest.hasNext()) {
                    oldest.next();
                    oldest.remove();
                }
            }
            seenAuthTags.put(replayKey, now);
        }
        return true;
    }

    static JSONObject sealSyncPayload(JSONObject plainObj, String secret, byte[] aad) throws Exception {
        byte[] key = deriveSyncEncKey(secret);
        byte[] nonce = new byte[12];
        syncRandom.nextBytes(nonce);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
        if (aad != null && aad.length > 0) {
            cipher.updateAAD(aad);
        }
        byte[] ct = cipher.doFinal(plainObj.toString().getBytes(StandardCharsets.UTF_8));
        byte[] blob = new byte[12 + ct.length];
        System.arraycopy(nonce, 0, blob, 0, 12);
        System.arraycopy(ct, 0, blob, 12, ct.length);
        JSONObject wrapper = new JSONObject();
        wrapper.put("enc", Base64.encodeToString(blob, Base64.NO_WRAP));
        return wrapper;
    }

    static JSONObject openSyncPayload(String rawJson, String secret, byte[] aad) throws Exception {
        if (TextUtils.isEmpty(secret) || TextUtils.isEmpty(rawJson)) {
            return null;
        }
        JSONObject wrap = new JSONObject(rawJson);
        if (!wrap.has("enc")) {
            return null;
        }
        byte[] blob = Base64.decode(wrap.getString("enc"), Base64.DEFAULT);
        if (blob.length < 12 + 16) {
            return null;
        }
        byte[] nonce = Arrays.copyOfRange(blob, 0, 12);
        byte[] ct = Arrays.copyOfRange(blob, 12, blob.length);
        byte[] key = deriveSyncEncKey(secret);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
        if (aad != null && aad.length > 0) {
            cipher.updateAAD(aad);
        }
        byte[] plain = cipher.doFinal(ct);
        return new JSONObject(new String(plain, StandardCharsets.UTF_8));
    }

    private static SecretKey getOrCreatePeerSecretKey() throws Exception {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return null;
        }
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(SECRET_KEYSTORE_ALIAS)) {
            return (SecretKey) ks.getKey(SECRET_KEYSTORE_ALIAS, null);
        }
        KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        kg.init(new KeyGenParameterSpec.Builder(
                SECRET_KEYSTORE_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build());
        return kg.generateKey();
    }

    static String sealSecret(String plainSecret) {
        if (TextUtils.isEmpty(plainSecret)) {
            return "";
        }
        try {
            SecretKey key = getOrCreatePeerSecretKey();
            if (key == null) {
                return "";
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key);
            byte[] iv = cipher.getIV();
            byte[] ct = cipher.doFinal(plainSecret.getBytes(StandardCharsets.UTF_8));
            byte[] blob = new byte[1 + iv.length + ct.length];
            blob[0] = (byte) iv.length;
            System.arraycopy(iv, 0, blob, 1, iv.length);
            System.arraycopy(ct, 0, blob, 1 + iv.length, ct.length);
            return SECRET_ENC_PREFIX + Base64.encodeToString(blob, Base64.NO_WRAP);
        } catch (Exception ignored) {
            return "";
        }
    }

    static String openSecret(String stored) {
        if (TextUtils.isEmpty(stored)) {
            return "";
        }
        if (!stored.startsWith(SECRET_ENC_PREFIX)) {
            return "";
        }
        try {
            SecretKey key = getOrCreatePeerSecretKey();
            if (key == null) {
                return "";
            }
            byte[] blob = Base64.decode(stored.substring(SECRET_ENC_PREFIX.length()), Base64.NO_WRAP);
            if (blob.length < 2) {
                return "";
            }
            int ivLen = blob[0] & 0xFF;
            if (ivLen <= 0 || 1 + ivLen + 16 > blob.length) {
                return "";
            }
            byte[] iv = Arrays.copyOfRange(blob, 1, 1 + ivLen);
            byte[] ct = Arrays.copyOfRange(blob, 1 + ivLen, blob.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(ct), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
            return "";
        }
    }
}
