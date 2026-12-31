package org.telegram.novagram;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import android.util.LruCache;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;

import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.Mac;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public class NovagramE2EE {

    public static final String MARKER = "owp_e2ee_v1";
    public static final String INVITE_PREFIX = "owp1-";
    public static final String REPLY_PREFIX = "owp2-";

    public static final String[] INVITE_PREFIXES = { "owp1", "nova1", "OWP1", "NOVA1" };
    public static final String[] REPLY_PREFIXES = { "owp2", "nova2", "OWP2", "NOVA2" };

    private static final String PREFS_NAME = "novagram_e2ee";
    private static final String KEY_RECORDS = "records";
    private static final String KEY_SENT_KEYS = "sent_keys";
    private static final String KEYSTORE_ALIAS = "novagram_e2ee_store_v2";
    private static final String ENC_PREFIX = "v2:";
    private static final int MAX_SENT_KEYS = 4096;

    private static final SecureRandom random = new SecureRandom();

    public static class PairRecord {
        public long ownerId;
        public long peerId;
        public byte[] ownPrivate;
        public byte[] ownPublic;
        public byte[] peerPublic;
        public byte[] secret;
        public boolean ready;
        public boolean verified;
        public boolean enabled = true;

        public boolean isValid() {
            return ownPrivate != null && ownPrivate.length == 32
                    && ownPublic != null && ownPublic.length == 32
                    && secret != null && secret.length == 32
                    && (!ready || (peerPublic != null && peerPublic.length == 32));
        }
    }

    private static final Map<String, PairRecord> records = new ConcurrentHashMap<>();
    private static final Map<String, byte[]> sentKeys = Collections.synchronizedMap(
            new LinkedHashMap<String, byte[]>(128, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, byte[]> eldest) {
                    return size() > MAX_SENT_KEYS;
                }
            });
    private static final LruCache<String, String> plainCache = new LruCache<>(512);

    private static boolean loaded = false;
    private static boolean storeWritable = false;

    public static boolean isSupported() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.M;
    }

    private static SecretKey getOrCreateStoreKey() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return null;
        }
        try {
            KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
            ks.load(null);
            if (ks.containsAlias(KEYSTORE_ALIAS)) {
                return (SecretKey) ks.getKey(KEYSTORE_ALIAS, null);
            }
            KeyGenerator kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            kg.init(new KeyGenParameterSpec.Builder(
                    KEYSTORE_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build());
            return kg.generateKey();
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static String encryptStore(String plainJson) {
        try {
            SecretKey key = getOrCreateStoreKey();
            if (key == null) {
                return null;
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key);
            byte[] iv = cipher.getIV();
            byte[] ct = cipher.doFinal(plainJson.getBytes(StandardCharsets.UTF_8));
            byte[] packed = new byte[1 + iv.length + ct.length];
            packed[0] = (byte) iv.length;
            System.arraycopy(iv, 0, packed, 1, iv.length);
            System.arraycopy(ct, 0, packed, 1 + iv.length, ct.length);
            return ENC_PREFIX + Base64.encodeToString(packed, Base64.NO_WRAP);
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static String decryptStore(String stored) {
        if (stored == null || !stored.startsWith(ENC_PREFIX)) {
            return stored;
        }
        try {
            SecretKey key = getOrCreateStoreKey();
            if (key == null) {
                return null;
            }
            byte[] packed = Base64.decode(stored.substring(ENC_PREFIX.length()), Base64.NO_WRAP);
            int ivLen = packed[0] & 0xFF;
            if (ivLen < 12 || packed.length <= 1 + ivLen) {
                return null;
            }
            byte[] iv = Arrays.copyOfRange(packed, 1, 1 + ivLen);
            byte[] ct = Arrays.copyOfRange(packed, 1 + ivLen, packed.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
            return new String(cipher.doFinal(ct), StandardCharsets.UTF_8);
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static String pairKey(long owner, long peer) {
        return owner + "_" + peer;
    }

    public static synchronized void ensureLoaded() {
        if (loaded || ApplicationLoader.applicationContext == null) {
            return;
        }
        try {
            SharedPreferences prefs = ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            String rawRec = prefs.getString(KEY_RECORDS, null);
            boolean needsReencrypt = rawRec != null && !rawRec.startsWith(ENC_PREFIX);
            String recJson = decryptStore(rawRec);
            String rawSent = prefs.getString(KEY_SENT_KEYS, null);
            needsReencrypt = needsReencrypt || (rawSent != null && !rawSent.startsWith(ENC_PREFIX));
            String sentJson = decryptStore(rawSent);
            if ((rawRec != null && recJson == null) || (rawSent != null && sentJson == null)) {
                // Keystore key was lost/reset or the file is corrupt: start from an empty store
                // so new pairings and sent keys can be saved again instead of being ignored.
                FileLog.e("NovagramE2EE: unreadable encrypted store, resetting it");
                prefs.edit().remove(KEY_RECORDS).remove(KEY_SENT_KEYS).apply();
                records.clear();
                sentKeys.clear();
                loaded = true;
                storeWritable = true;
                return;
            }
            if (recJson != null) {
                JSONArray arr = new JSONArray(recJson);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject obj = arr.getJSONObject(i);
                    PairRecord r = new PairRecord();
                    r.ownerId = obj.getLong("owner");
                    r.peerId = obj.getLong("peer");
                    r.ownPrivate = Base64.decode(obj.getString("priv"), Base64.DEFAULT);
                    r.ownPublic = Base64.decode(obj.getString("pub"), Base64.DEFAULT);
                    if (obj.has("peerPub")) {
                        r.peerPublic = Base64.decode(obj.getString("peerPub"), Base64.DEFAULT);
                    }
                    r.secret = Base64.decode(obj.getString("secret"), Base64.DEFAULT);
                    r.ready = obj.getBoolean("ready");
                    r.verified = obj.optBoolean("verified", false);
                    r.enabled = obj.optBoolean("enabled", true);
                    if (r.isValid()) {
                        records.put(pairKey(r.ownerId, r.peerId), r);
                    }
                }
            }

            if (sentJson != null) {
                JSONArray arr = new JSONArray(sentJson);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject obj = arr.getJSONObject(i);
                    String key = obj.getString("k");
                    byte[] val = Base64.decode(obj.getString("v"), Base64.DEFAULT);
                    sentKeys.put(key, val);
                }
            }
            loaded = true;
            storeWritable = true;
            if (needsReencrypt) {
                saveState();
            }
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    private static final java.util.concurrent.atomic.AtomicBoolean saveScheduled =
            new java.util.concurrent.atomic.AtomicBoolean(false);
    private static final java.util.concurrent.ScheduledExecutorService saveScheduler =
            java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "NovagramE2EESave");
                t.setDaemon(true);
                return t;
            });

    private static volatile java.util.concurrent.ScheduledFuture<?> pendingSaveFuture;

    private static void scheduleSaveState() {
        if (ApplicationLoader.applicationContext == null || !storeWritable) {
            return;
        }
        if (!saveScheduled.compareAndSet(false, true)) {
            return;
        }
        pendingSaveFuture = saveScheduler.schedule(() -> {
            saveScheduled.set(false);
            saveState();
        }, 150, java.util.concurrent.TimeUnit.MILLISECONDS);
    }

    public static synchronized void saveState() {
        if (ApplicationLoader.applicationContext == null || !storeWritable) {
            return;
        }
        try {
            JSONArray arr = new JSONArray();
            for (PairRecord r : records.values()) {
                if (!r.isValid()) continue;
                JSONObject obj = new JSONObject();
                obj.put("owner", r.ownerId);
                obj.put("peer", r.peerId);
                obj.put("priv", Base64.encodeToString(r.ownPrivate, Base64.NO_WRAP));
                obj.put("pub", Base64.encodeToString(r.ownPublic, Base64.NO_WRAP));
                if (r.peerPublic != null) {
                    obj.put("peerPub", Base64.encodeToString(r.peerPublic, Base64.NO_WRAP));
                }
                obj.put("secret", Base64.encodeToString(r.secret, Base64.NO_WRAP));
                obj.put("ready", r.ready);
                obj.put("verified", r.verified);
                obj.put("enabled", r.enabled);
                arr.put(obj);
            }

            JSONArray sentArr = new JSONArray();
            synchronized (sentKeys) {
                for (Map.Entry<String, byte[]> entry : sentKeys.entrySet()) {
                    JSONObject obj = new JSONObject();
                    obj.put("k", entry.getKey());
                    obj.put("v", Base64.encodeToString(entry.getValue(), Base64.NO_WRAP));
                    sentArr.put(obj);
                }
            }

            String encRec = encryptStore(arr.toString());
            String encSent = encryptStore(sentArr.toString());
            if (encRec == null || encSent == null) {
                return;
            }
            SharedPreferences prefs = ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            prefs.edit()
                    .putString(KEY_RECORDS, encRec)
                    .putString(KEY_SENT_KEYS, encSent)
                    .apply();
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    public static PairRecord getRecord(long ownerId, long peerId) {
        ensureLoaded();
        return records.get(pairKey(ownerId, peerId));
    }

    public static String getFingerprint(long ownerId, long peerId) {
        ensureLoaded();
        PairRecord r = records.get(pairKey(ownerId, peerId));
        if (r == null || r.peerPublic == null || r.ownPublic == null || r.secret == null) return "";
        try {
            java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
            byte[] first = compareBytes(r.ownPublic, r.peerPublic) < 0 ? r.ownPublic : r.peerPublic;
            byte[] second = compareBytes(r.ownPublic, r.peerPublic) < 0 ? r.peerPublic : r.ownPublic;
            md.update("owp_fp_v1".getBytes(StandardCharsets.UTF_8));
            md.update(first);
            md.update(second);
            md.update(r.secret);
            byte[] digest = md.digest();
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 16; i++) {
                if (i > 0 && i % 2 == 0) sb.append(' ');
                sb.append(String.format("%02X", digest[i]));
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private static int compareBytes(byte[] a, byte[] b) {
        for (int i = 0; i < Math.min(a.length, b.length); i++) {
            int cmp = (a[i] & 0xFF) - (b[i] & 0xFF);
            if (cmp != 0) return cmp;
        }
        return a.length - b.length;
    }

    public static boolean isE2EEActive(long ownerId, long peerId) {
        ensureLoaded();
        PairRecord r = records.get(pairKey(ownerId, peerId));
        return r != null && r.ready && r.peerPublic != null;
    }

    public static boolean isE2EEVerified(long ownerId, long peerId) {
        ensureLoaded();
        PairRecord r = records.get(pairKey(ownerId, peerId));
        return r != null && r.ready && r.verified;
    }

    public static boolean isE2EEEnabled(long ownerId, long peerId) {
        ensureLoaded();
        PairRecord r = records.get(pairKey(ownerId, peerId));
        return r != null && r.ready && r.verified && r.enabled;
    }

    public static void setE2EEVerified(long ownerId, long peerId, boolean verified) {
        ensureLoaded();
        PairRecord r = records.get(pairKey(ownerId, peerId));
        if (r != null && r.ready) {
            r.verified = verified;
            saveState();
        }
    }

    public static void setE2EEEnabled(long ownerId, long peerId, boolean enabled) {
        ensureLoaded();
        PairRecord r = records.get(pairKey(ownerId, peerId));
        if (r != null) {
            r.enabled = enabled;
            saveState();
        }
    }

    private static byte[] replyProof(byte[] secret, byte[] inviterPublic, byte[] responderPublic) {
        if (secret == null || inviterPublic == null || responderPublic == null) {
            return null;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            mac.update("owp_reply_v1|".getBytes(StandardCharsets.UTF_8));
            mac.update(inviterPublic);
            mac.update((byte) '|');
            mac.update(responderPublic);
            return mac.doFinal();
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        }
    }

    public static String createInvitation(long ownerId, long peerId) {
        ensureLoaded();
        if (!isSupported()) {
            return null;
        }
        PairRecord r = records.get(pairKey(ownerId, peerId));
        if (r != null && r.ready) {
            return null;
        }
        if (r == null || !r.isValid()) {
            r = new PairRecord();
            r.ownerId = ownerId;
            r.peerId = peerId;
            r.ownPrivate = Curve25519.generatePrivateKey(random);
            r.ownPublic = Curve25519.generatePublicKey(r.ownPrivate);
            r.secret = new byte[32];
            random.nextBytes(r.secret);
            r.ready = false;
            r.verified = false;
            records.put(pairKey(ownerId, peerId), r);
            saveState();
        }

        byte[] payload = new byte[64];
        System.arraycopy(r.ownPublic, 0, payload, 0, 32);
        System.arraycopy(r.secret, 0, payload, 32, 32);
        return INVITE_PREFIX + Base64.encodeToString(payload, Base64.NO_WRAP | Base64.URL_SAFE);
    }

    public static byte[] decodePayload(String code, String[] prefixes, int expectedSize) {
        if (code == null) return null;
        String clean = code.trim();

        if (clean.contains("code=")) {
            int idx = clean.indexOf("code=");
            clean = clean.substring(idx + 5);
            int amp = clean.indexOf('&');
            if (amp != -1) {
                clean = clean.substring(0, amp);
            }
            clean = clean.trim();
        }

        boolean matched = false;
        for (String p : prefixes) {
            if (clean.regionMatches(true, 0, p, 0, p.length())) {
                clean = clean.substring(p.length()).trim();
                matched = true;
                break;
            }
        }
        if (!matched) {
            return null;
        }

        while (!clean.isEmpty() && (clean.charAt(0) == '-' || clean.charAt(0) == ':' || clean.charAt(0) == '=' || Character.isWhitespace(clean.charAt(0)))) {
            clean = clean.substring(1).trim();
        }
        while (!clean.isEmpty() && (clean.charAt(clean.length() - 1) == '.' || clean.charAt(clean.length() - 1) == ',' || clean.charAt(clean.length() - 1) == ';' || Character.isWhitespace(clean.charAt(clean.length() - 1)))) {
            clean = clean.substring(0, clean.length() - 1).trim();
        }

        try {
            byte[] res = Base64.decode(clean, Base64.URL_SAFE);
            if (res != null && res.length == expectedSize) {
                return res;
            }
        } catch (Exception ignored) {}

        try {
            byte[] res = Base64.decode(clean, Base64.DEFAULT);
            if (res != null && res.length == expectedSize) {
                return res;
            }
        } catch (Exception ignored) {}

        try {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < clean.length(); i++) {
                char c = clean.charAt(i);
                if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '-' || c == '_' || c == '+' || c == '/' || c == '=') {
                    sb.append(c);
                }
            }
            String filtered = sb.toString();
            byte[] res = Base64.decode(filtered, Base64.URL_SAFE);
            if (res != null && res.length == expectedSize) {
                return res;
            }
            res = Base64.decode(filtered, Base64.DEFAULT);
            if (res != null && res.length == expectedSize) {
                return res;
            }
        } catch (Exception ignored) {}

        return null;
    }

    public static synchronized String acceptCode(long ownerId, long peerId, String code) {
        ensureLoaded();
        if (!isSupported() || code == null) return null;
        code = code.trim();

        byte[] invitePayload = decodePayload(code, INVITE_PREFIXES, 64);
        if (invitePayload != null) {
            PairRecord existing = records.get(pairKey(ownerId, peerId));
            // Refuse to overwrite an existing pending invite: mutual invites would otherwise
            // both replace their own keys and leave the pair mismatched forever.
            if (existing != null) {
                return null;
            }
            byte[] peerPub = Arrays.copyOfRange(invitePayload, 0, 32);
            byte[] secret = Arrays.copyOfRange(invitePayload, 32, 64);

            PairRecord r = new PairRecord();
            r.ownerId = ownerId;
            r.peerId = peerId;
            r.ownPrivate = Curve25519.generatePrivateKey(random);
            r.ownPublic = Curve25519.generatePublicKey(r.ownPrivate);
            r.peerPublic = peerPub;
            r.secret = secret;
            byte[] sharedCheck = Curve25519.scalarMult(r.ownPrivate, r.peerPublic);
            if (sharedCheck == null) {
                Arrays.fill(r.ownPrivate, (byte) 0);
                Arrays.fill(r.secret, (byte) 0);
                return null;
            }
            Arrays.fill(sharedCheck, (byte) 0);
            r.ready = true;
            r.verified = false;
            records.put(pairKey(ownerId, peerId), r);
            saveState();

            byte[] proof = replyProof(r.secret, r.peerPublic, r.ownPublic);
            if (proof == null) {
                return null;
            }
            byte[] reply = new byte[64];
            System.arraycopy(r.ownPublic, 0, reply, 0, 32);
            System.arraycopy(proof, 0, reply, 32, 32);
            return REPLY_PREFIX + Base64.encodeToString(reply, Base64.NO_WRAP | Base64.URL_SAFE);
        }

        byte[] replyPayload = decodePayload(code, REPLY_PREFIXES, 64);
        if (replyPayload != null) {
            PairRecord r = records.get(pairKey(ownerId, peerId));
            if (r == null || !r.isValid() || r.ownPrivate == null || r.ownPublic == null) {
                return null;
            }
            byte[] peerPub = Arrays.copyOfRange(replyPayload, 0, 32);
            byte[] proof = Arrays.copyOfRange(replyPayload, 32, 64);
            byte[] expected = replyProof(r.secret, r.ownPublic, peerPub);
            if (expected == null || !MessageDigest.isEqual(expected, proof)) {
                return null;
            }
            if (r.ready && r.peerPublic != null && MessageDigest.isEqual(r.peerPublic, peerPub)) {
                return "";
            }
            if (r.ready) {
                return null;
            }
            byte[] sharedCheck = Curve25519.scalarMult(r.ownPrivate, peerPub);
            if (sharedCheck == null) {
                return null;
            }
            Arrays.fill(sharedCheck, (byte) 0);
            r.peerPublic = peerPub;
            r.ready = true;
            r.verified = false;
            records.put(pairKey(ownerId, peerId), r);
            saveState();
            return "";
        }

        return null;
    }

    /** Strict prefix check for send/edit guards so plaintext base64/hex tokens are still encrypted. */
    public static boolean hasEncryptedPrefix(String message) {
        return message != null && message.startsWith(MARKER + ":");
    }

    public static boolean isEncrypted(String message) {
        if (message == null) return false;
        if (message.startsWith(MARKER + ":")) return true;
        if (message.length() < 80 || message.contains(" ") || message.contains("\n")) return false;
        for (int i = 0; i < message.length(); i++) {
            char c = message.charAt(i);
            if (!((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '-' || c == '_' || c == '=')) {
                return false;
            }
        }
        return true;
    }

    private static byte[] buildInfo(String marker, byte[] senderPub, byte[] receiverPub) {
        byte[] m = marker.getBytes(StandardCharsets.UTF_8);
        byte[] res = new byte[m.length + 1 + senderPub.length + 1 + receiverPub.length];
        System.arraycopy(m, 0, res, 0, m.length);
        res[m.length] = (byte) '|';
        System.arraycopy(senderPub, 0, res, m.length + 1, senderPub.length);
        res[m.length + 1 + senderPub.length] = (byte) '|';
        System.arraycopy(receiverPub, 0, res, m.length + 1 + senderPub.length + 1, receiverPub.length);
        return res;
    }

    private static byte[] buildAad(String marker, byte[] ephPub, byte[] nonce) {
        byte[] m = marker.getBytes(StandardCharsets.UTF_8);
        byte[] res = new byte[m.length + 1 + ephPub.length + nonce.length];
        System.arraycopy(m, 0, res, 0, m.length);
        res[m.length] = (byte) '|';
        System.arraycopy(ephPub, 0, res, m.length + 1, ephPub.length);
        System.arraycopy(nonce, 0, res, m.length + 1 + ephPub.length, nonce.length);
        return res;
    }

    public static String encryptMessage(long ownerId, long peerId, String plainText) {
        ensureLoaded();
        PairRecord r = records.get(pairKey(ownerId, peerId));
        if (r == null || !r.ready || !r.verified || r.peerPublic == null) {
            return null;
        }

        byte[] ephPriv = null;
        byte[] sharedSecret = null;
        try {
            ephPriv = Curve25519.generatePrivateKey(random);
            byte[] ephPub = Curve25519.generatePublicKey(ephPriv);
            sharedSecret = Curve25519.scalarMult(ephPriv, r.peerPublic);
            if (sharedSecret == null) {
                return null;
            }

            byte[] info = buildInfo(MARKER, r.ownPublic, r.peerPublic);
            byte[] aesKey = deriveKey(sharedSecret, r.secret, info);

            byte[] nonce = new byte[12];
            random.nextBytes(nonce);

            byte[] aad = buildAad(MARKER, ephPub, nonce);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            GCMParameterSpec spec = new GCMParameterSpec(128, nonce);
            SecretKeySpec keySpec = new SecretKeySpec(aesKey, "AES");
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, spec);
            cipher.updateAAD(aad);

            byte[] plainBytes = plainText.getBytes(StandardCharsets.UTF_8);
            byte[] cipherBytes = cipher.doFinal(plainBytes);

            String ephStr = Base64.encodeToString(ephPub, Base64.NO_WRAP | Base64.URL_SAFE | Base64.NO_PADDING);
            String nonceStr = Base64.encodeToString(nonce, Base64.NO_WRAP | Base64.URL_SAFE | Base64.NO_PADDING);
            String sealedStr = Base64.encodeToString(cipherBytes, Base64.NO_WRAP | Base64.URL_SAFE | Base64.NO_PADDING);
            String result = MARKER + ":" + ephStr + ":" + nonceStr + ":" + sealedStr;

            String sentKeyLookup = ownerId + "_" + peerId + "_" + nonceStr;
            sentKeys.put(sentKeyLookup, aesKey);
            scheduleSaveState();

            plainCache.put(plainCacheKey(ownerId, peerId, true, result), plainText);
            return result;
        } catch (Exception e) {
            FileLog.e(e);
            return null;
        } finally {
            if (ephPriv != null) {
                Arrays.fill(ephPriv, (byte) 0);
            }
            if (sharedSecret != null) {
                Arrays.fill(sharedSecret, (byte) 0);
            }
        }
    }

    private static byte[] decodeBase64Flexible(String str) {
        if (str == null) return null;
        try {
            byte[] b = Base64.decode(str, Base64.URL_SAFE);
            if (b != null && b.length > 0) return b;
        } catch (Exception ignored) {}
        try {
            byte[] b = Base64.decode(str, Base64.DEFAULT);
            if (b != null && b.length > 0) return b;
        } catch (Exception ignored) {}
        return null;
    }

    private static String tryDecryptWithKey(byte[] key, byte[] nonce, byte[] aad, byte[] cipherBytes) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            GCMParameterSpec spec = new GCMParameterSpec(128, nonce);
            SecretKeySpec keySpec = new SecretKeySpec(key, "AES");
            cipher.init(Cipher.DECRYPT_MODE, keySpec, spec);
            if (aad != null && aad.length > 0) {
                cipher.updateAAD(aad);
            }
            byte[] plainBytes = cipher.doFinal(cipherBytes);
            return new String(plainBytes, StandardCharsets.UTF_8);
        } catch (Exception ignored) {
            return null;
        }
    }

    public static String decryptMessage(long ownerId, long peerId, String ciphertext) {
        return decryptMessage(ownerId, peerId, ciphertext, false);
    }

    public static String decryptMessage(long ownerId, long peerId, String ciphertext, boolean isOutgoing) {
        if (!isEncrypted(ciphertext)) {
            return ciphertext;
        }
        ensureLoaded();
        final boolean hasMarkerPrefix = ciphertext.startsWith(MARKER + ":");

        final String cacheKey = plainCacheKey(ownerId, peerId, isOutgoing, ciphertext);
        String cached = plainCache.get(cacheKey);
        if (cached != null) {
            return cached;
        }

        try {
            byte[] ephPub = null;
            byte[] nonce = null;
            byte[] cipherBytes = null;
            String nonceStr = null;

            if (hasMarkerPrefix) {
                String[] parts = ciphertext.split(":");
                if (parts.length == 4) {
                    ephPub = decodeBase64Flexible(parts[1]);
                    nonce = decodeBase64Flexible(parts[2]);
                    cipherBytes = decodeBase64Flexible(parts[3]);
                    nonceStr = parts[2];
                }
            } else {
                byte[] packed = decodeBase64Flexible(ciphertext);
                if (packed != null && packed.length >= 32 + 12 + 16) {
                    ephPub = Arrays.copyOfRange(packed, 0, 32);
                    nonce = Arrays.copyOfRange(packed, 32, 44);
                    cipherBytes = Arrays.copyOfRange(packed, 44, packed.length);
                    nonceStr = Base64.encodeToString(nonce, Base64.NO_WRAP | Base64.URL_SAFE | Base64.NO_PADDING);
                }
            }

            if (ephPub == null || nonce == null || cipherBytes == null) {
                return hasMarkerPrefix ? "[Расшифровка недоступна]" : ciphertext;
            }

            PairRecord r = records.get(pairKey(ownerId, peerId));

            // Only outgoing messages may consult sentKeys, blocking reflection of our own ciphertext.
            if (isOutgoing && nonceStr != null) {
                String sentKeyLookup = ownerId + "_" + peerId + "_" + nonceStr;
                byte[] aesKey = sentKeys.get(sentKeyLookup);

                if (aesKey != null) {
                    byte[] aadDesktop = buildAad(MARKER, ephPub, nonce);
                    String dec = tryDecryptWithKey(aesKey, nonce, aadDesktop, cipherBytes);
                    if (dec != null) {
                        plainCache.put(cacheKey, dec);
                        return dec;
                    }
                }
            }

            if (r == null || !r.ready || !r.verified || !r.isValid() || r.ownPrivate == null || r.peerPublic == null) {
                return hasMarkerPrefix ? "[Зашифрованное сообщение]" : ciphertext;
            }

            byte[] sharedSecret = null;
            try {
                sharedSecret = Curve25519.scalarMult(r.ownPrivate, ephPub);
                if (sharedSecret == null) {
                    return hasMarkerPrefix ? "[Расшифровка недоступна]" : ciphertext;
                }

                // Decrypt with Desktop-standard format only (no legacy downgrade fallback)
                byte[] info = buildInfo(MARKER, r.peerPublic, r.ownPublic);
                byte[] keyDesktop = deriveKey(sharedSecret, r.secret, info);
                byte[] aadDesktop = buildAad(MARKER, ephPub, nonce);
                String decrypted = tryDecryptWithKey(keyDesktop, nonce, aadDesktop, cipherBytes);

                if (decrypted != null) {
                    plainCache.put(cacheKey, decrypted);
                    return decrypted;
                }
                return hasMarkerPrefix ? "[Расшифровка недоступна]" : ciphertext;
            } finally {
                if (sharedSecret != null) {
                    Arrays.fill(sharedSecret, (byte) 0);
                }
            }
        } catch (Exception e) {
            return hasMarkerPrefix ? "[Расшифровка недоступна]" : ciphertext;
        }
    }

    public static synchronized void forgetKeys(long ownerId, long peerId) {
        ensureLoaded();
        PairRecord r = records.remove(pairKey(ownerId, peerId));
        if (r != null) {
            if (r.ownPrivate != null) Arrays.fill(r.ownPrivate, (byte) 0);
            if (r.secret != null) Arrays.fill(r.secret, (byte) 0);
        }
        String prefix = ownerId + "_" + peerId + "_";
        synchronized (sentKeys) {
            java.util.Iterator<Map.Entry<String, byte[]>> it = sentKeys.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<String, byte[]> entry = it.next();
                if (entry.getKey() != null && entry.getKey().startsWith(prefix)) {
                    if (entry.getValue() != null) {
                        Arrays.fill(entry.getValue(), (byte) 0);
                    }
                    it.remove();
                }
            }
        }
        plainCache.evictAll();
        saveState();
    }

    private static String plainCacheKey(long ownerId, long peerId, boolean isOutgoing, String ciphertext) {
        return ownerId + ":" + peerId + ":" + (isOutgoing ? "1" : "0") + ":" + ciphertext;
    }

    public static synchronized void wipeAllKeys() {
        for (PairRecord r : records.values()) {
            if (r.ownPrivate != null) Arrays.fill(r.ownPrivate, (byte) 0);
            if (r.secret != null) Arrays.fill(r.secret, (byte) 0);
        }
        synchronized (sentKeys) {
            for (byte[] k : sentKeys.values()) {
                Arrays.fill(k, (byte) 0);
            }
            sentKeys.clear();
        }
        records.clear();
        plainCache.evictAll();
        loaded = false;
        storeWritable = false;
        saveScheduled.set(false);
        java.util.concurrent.ScheduledFuture<?> pending = pendingSaveFuture;
        if (pending != null) {
            pending.cancel(false);
            pendingSaveFuture = null;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
                ks.load(null);
                if (ks.containsAlias(KEYSTORE_ALIAS)) {
                    ks.deleteEntry(KEYSTORE_ALIAS);
                }
            } catch (Throwable ignored) {}
        }
        if (ApplicationLoader.applicationContext != null) {
            SharedPreferences prefs = ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            prefs.edit().clear().commit();
        }
    }

    /**
     * HKDF-Extract and HKDF-Expand with SHA-256.
     */
    private static byte[] deriveKey(byte[] ikm, byte[] salt, byte[] info) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        if (salt == null || salt.length == 0) {
            salt = new byte[32];
        }
        mac.init(new SecretKeySpec(salt, "HmacSHA256"));
        byte[] prk = mac.doFinal(ikm);

        mac.init(new SecretKeySpec(prk, "HmacSHA256"));
        mac.update(info);
        mac.update((byte) 1);
        byte[] okm = mac.doFinal();

        return Arrays.copyOf(okm, 32);
    }
}
