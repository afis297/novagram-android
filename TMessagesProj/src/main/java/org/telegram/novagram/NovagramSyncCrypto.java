package org.telegram.novagram;

import android.text.TextUtils;
import android.util.Base64;

import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Locale;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/** Package-private AES-256-GCM and HMAC-SHA256 helpers for LAN sync payloads. */
final class NovagramSyncCrypto {
    private static final long SYNC_AUTH_WINDOW_MS = 5 * 60_000L;
    private static final SecureRandom syncRandom = new SecureRandom();

    private NovagramSyncCrypto() {
    }

    static byte[] deriveSyncKey(String secret) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        md.update(("novagram_sync_v1|" + secret).getBytes(StandardCharsets.UTF_8));
        return md.digest();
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
        mac.init(new SecretKeySpec(deriveSyncKey(secret), "HmacSHA256"));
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
        if (TextUtils.isEmpty(secret) || TextUtils.isEmpty(header)) {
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
            return MessageDigest.isEqual(
                    expected.getBytes(StandardCharsets.UTF_8),
                    provided.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            return false;
        }
    }

    static JSONObject sealSyncPayload(JSONObject plainObj, String secret) throws Exception {
        byte[] key = deriveSyncKey(secret);
        byte[] nonce = new byte[12];
        syncRandom.nextBytes(nonce);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
        byte[] ct = cipher.doFinal(plainObj.toString().getBytes(StandardCharsets.UTF_8));
        byte[] blob = new byte[12 + ct.length];
        System.arraycopy(nonce, 0, blob, 0, 12);
        System.arraycopy(ct, 0, blob, 12, ct.length);
        JSONObject wrapper = new JSONObject();
        wrapper.put("enc", Base64.encodeToString(blob, Base64.NO_WRAP));
        return wrapper;
    }

    static JSONObject openSyncPayload(String rawJson, String secret) throws Exception {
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
        byte[] key = deriveSyncKey(secret);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
        byte[] plain = cipher.doFinal(ct);
        return new JSONObject(new String(plain, StandardCharsets.UTF_8));
    }
}
