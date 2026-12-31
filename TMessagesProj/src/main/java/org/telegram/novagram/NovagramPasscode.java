package org.telegram.novagram;

import android.app.job.JobScheduler;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.text.TextUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;

import java.io.File;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.MessageDigest;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

public class NovagramPasscode {

    public static final int KIND_NONE = 0;
    public static final int KIND_NORMAL = 1;
    public static final int KIND_PANIC = 2;
    public static final int KIND_MEGA_PANIC = 3;

    private static final String PREFS_NAME = "novagram_passcode";
    private static final String KEY_PANIC_HASH = "panic_hash";
    private static final String KEY_PANIC_SALT = "panic_salt";
    private static final String KEY_MEGA_PANIC_HASH = "mega_panic_hash";
    private static final String KEY_MEGA_PANIC_SALT = "mega_panic_salt";

    private static final String PBKDF2_PREFIX = "pbkdf2:";
    private static final String PBKDF2_SHA1_PREFIX = "pbkdf2sha1:";
    private static final int PBKDF2_ITERATIONS = 100_000;

    private static SharedPreferences getPrefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static boolean isPanicSet() {
        return !TextUtils.isEmpty(getPrefs().getString(KEY_PANIC_HASH, null));
    }

    public static boolean isMegaPanicSet() {
        return !TextUtils.isEmpty(getPrefs().getString(KEY_MEGA_PANIC_HASH, null));
    }

    private static final byte[] DUMMY_SALT = new byte[32];

    private static boolean checkCode(String hashKey, String saltKey, String passcode) {
        SharedPreferences prefs = getPrefs();
        String hash = prefs.getString(hashKey, null);
        String saltHex = prefs.getString(saltKey, null);
        if (TextUtils.isEmpty(hash) || TextUtils.isEmpty(saltHex)) {
            hashPasscode(passcode, DUMMY_SALT);
            return false;
        }
        byte[] salt = Utilities.hexToBytes(saltHex);
        String computed = hash.startsWith(PBKDF2_PREFIX)
                ? hashPasscodeAlgo(passcode, salt, "PBKDF2WithHmacSHA256", PBKDF2_PREFIX)
                : hash.startsWith(PBKDF2_SHA1_PREFIX)
                ? hashPasscodeAlgo(passcode, salt, "PBKDF2WithHmacSHA1", PBKDF2_SHA1_PREFIX)
                : hashPasscodeLegacy(passcode, salt);
        return MessageDigest.isEqual(
                hash.getBytes(StandardCharsets.UTF_8),
                computed.getBytes(StandardCharsets.UTF_8));
    }

    public static boolean checkPanicCode(String passcode) {
        return checkCode(KEY_PANIC_HASH, KEY_PANIC_SALT, passcode);
    }

    public static boolean checkMegaPanicCode(String passcode) {
        return checkCode(KEY_MEGA_PANIC_HASH, KEY_MEGA_PANIC_SALT, passcode);
    }

    public static int checkEnteredCode(String passcode) {
        if (TextUtils.isEmpty(passcode)) {
            return KIND_NONE;
        }
        // Skip dummy PBKDF2 work on the UI thread when no panic passcode is configured.
        if (!isPanicSet() && !isMegaPanicSet()) {
            return SharedConfig.checkPasscode(passcode) ? KIND_NORMAL : KIND_NONE;
        }
        boolean isMega = checkMegaPanicCode(passcode);
        boolean isPanic = checkPanicCode(passcode);
        if (isMega) {
            return KIND_MEGA_PANIC;
        }
        if (isPanic) {
            return KIND_PANIC;
        }
        if (SharedConfig.checkPasscode(passcode)) {
            return KIND_NORMAL;
        }
        return KIND_NONE;
    }

    private static boolean setCode(String hashKey, String saltKey, String otherHashKey, String otherSaltKey, String passcode) {
        if (TextUtils.isEmpty(passcode)) {
            getPrefs().edit().remove(hashKey).remove(saltKey).apply();
            return true;
        }
        if (SharedConfig.checkPasscode(passcode) || checkCode(otherHashKey, otherSaltKey, passcode)) {
            return false;
        }
        byte[] salt = new byte[16];
        Utilities.random.nextBytes(salt);
        String hash = hashPasscode(passcode, salt);
        getPrefs().edit()
                .putString(saltKey, Utilities.bytesToHex(salt))
                .putString(hashKey, hash)
                .apply();
        return true;
    }

    public static boolean setPanicCode(String passcode) {
        return setCode(KEY_PANIC_HASH, KEY_PANIC_SALT, KEY_MEGA_PANIC_HASH, KEY_MEGA_PANIC_SALT, passcode);
    }

    public static void clearPanicCode() {
        getPrefs().edit().remove(KEY_PANIC_HASH).remove(KEY_PANIC_SALT).apply();
    }

    public static boolean setMegaPanicCode(String passcode) {
        return setCode(KEY_MEGA_PANIC_HASH, KEY_MEGA_PANIC_SALT, KEY_PANIC_HASH, KEY_PANIC_SALT, passcode);
    }

    public static void clearMegaPanicCode() {
        getPrefs().edit().remove(KEY_MEGA_PANIC_HASH).remove(KEY_MEGA_PANIC_SALT).apply();
    }

    public static void clearAll() {
        clearPanicCode();
        clearMegaPanicCode();
    }

    private static String hashPasscode(String passcode, byte[] salt) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            return hashPasscodeAlgo(passcode, salt, "PBKDF2WithHmacSHA256", PBKDF2_PREFIX);
        }
        // PBKDF2WithHmacSHA256 was added in API 26; fall back to SHA-1 on API 23-25.
        return hashPasscodeAlgo(passcode, salt, "PBKDF2WithHmacSHA1", PBKDF2_SHA1_PREFIX);
    }

    private static String hashPasscodeAlgo(String passcode, byte[] salt, String algorithm, String prefix) {
        try {
            PBEKeySpec spec = new PBEKeySpec(passcode.toCharArray(), salt, PBKDF2_ITERATIONS, 256);
            SecretKeyFactory skf = SecretKeyFactory.getInstance(algorithm);
            byte[] derived = skf.generateSecret(spec).getEncoded();
            spec.clearPassword();
            return prefix + Utilities.bytesToHex(derived);
        } catch (Exception e) {
            FileLog.e(e);
            throw new IllegalStateException("PBKDF2 unavailable", e);
        }
    }

    private static String hashPasscodeLegacy(String passcode, byte[] salt) {
        try {
            byte[] passcodeBytes = passcode.getBytes(StandardCharsets.UTF_8);
            byte[] bytes = new byte[32 + passcodeBytes.length];
            System.arraycopy(salt, 0, bytes, 0, 16);
            System.arraycopy(passcodeBytes, 0, bytes, 16, passcodeBytes.length);
            System.arraycopy(salt, 0, bytes, passcodeBytes.length + 16, 16);
            return Utilities.bytesToHex(Utilities.computeSHA256(bytes, 0, bytes.length));
        } catch (Exception e) {
            FileLog.e(e);
            return "";
        }
    }

    private static void wipeNovagramStores(Context context) {
        wipeNovagramMemory();
        final Context ctx = ApplicationLoader.applicationContext != null ? ApplicationLoader.applicationContext : context;
        new Thread(() -> wipeNovagramDisk(ctx), "novagram-panic-wipe").start();
    }

    private static void wipeNovagramMemory() {
        NovagramE2EE.wipeAllKeys();
        NovagramChatVault.clearAll();
        NovagramDeletedMessages.clearMemoryCache();
        NovagramKeepConfig.resetForWipe();
    }

    private static void wipeNovagramDisk(Context ctx) {
        NovagramOfflinePreloader.getInstance().cancelAll();
        NovagramOfflineCache.getInstance().clearCache();
        NovagramHistoryStore.closeAndDelete(ctx);
        if (ctx != null) {
            wipeDirectorySecure(new File(ctx.getFilesDir(), "owp_deleted_media"));
            ctx.getSharedPreferences("novagram_local_tags", Context.MODE_PRIVATE).edit().clear().commit();
            ctx.getSharedPreferences("novagram_keep_messages", Context.MODE_PRIVATE).edit().clear().commit();
            ctx.getSharedPreferences("novagram_deleted_messages", Context.MODE_PRIVATE).edit().clear().commit();
            ctx.getSharedPreferences("novagram_sync_peer", Context.MODE_PRIVATE).edit().clear().commit();
            ctx.getSharedPreferences("novagram_config", Context.MODE_PRIVATE).edit()
                    .remove("stt_api_key")
                    .remove("translate_api_key")
                    .remove("emergency_proxy")
                    .commit();
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                try {
                    JobScheduler scheduler = (JobScheduler) ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE);
                    if (scheduler != null) {
                        scheduler.cancel(NovagramTags.SYNC_JOB_ID);
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
                ks.load(null);
                if (ks.containsAlias("novagram_sync_peer_key_v1")) {
                    ks.deleteEntry("novagram_sync_peer_key_v1");
                }
            } catch (Throwable e) {
                FileLog.e(e);
            }
        }
    }

    public static void executePanic(Context context) {
        try {
            // 1. Clear in-memory keys/stores immediately, then wipe disk off the UI thread.
            wipeNovagramStores(context);

            // 2. Revoke sessions on server for all accounts.
            for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                try {
                    if (UserConfig.getInstance(a).isClientActivated()) {
                        MessagesController.getInstance(a).performLogout(1);
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                }
            }

            // 3. Unlock app state so lock screen transitions to empty / login view
            SharedConfig.appLocked = false;
            SharedConfig.saveConfig();
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.didSetPasscode);
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.appDidLogout);
        } catch (Throwable e) {
            FileLog.e(e);
        }
    }

    public static void executeMegaPanic(Context context) {
        try {
            // 1. Clear in-memory stores synchronously and request server logout.
            wipeNovagramMemory();
            for (int a = 0; a < UserConfig.MAX_ACCOUNT_COUNT; a++) {
                try {
                    if (UserConfig.getInstance(a).isClientActivated()) {
                        MessagesController.getInstance(a).performLogout(1);
                    }
                } catch (Throwable ignore) {}
            }

            // 2. Clear passcodes
            clearAll();
            SharedConfig.clearConfig();
            SharedConfig.saveConfig();

            // 3. Wipe internal and external directories on background thread after giving logout a brief window to flush
            final Context appCtx = context != null
                    ? (context.getApplicationContext() != null ? context.getApplicationContext() : context)
                    : null;
            new Thread(() -> {
                try {
                    Thread.sleep(500);
                } catch (InterruptedException ignored) {}
                try {
                    wipeNovagramDisk(appCtx);
                    if (appCtx != null) {
                        wipeDirectorySecure(appCtx.getFilesDir());
                        wipeDirectorySecure(appCtx.getCacheDir());
                        if (android.os.Build.VERSION.SDK_INT >= 21) {
                            wipeDirectorySecure(appCtx.getCodeCacheDir());
                            wipeDirectorySecure(appCtx.getNoBackupFilesDir());
                        }

                        File dataDir = new File(appCtx.getApplicationInfo().dataDir);
                        wipeDirectorySecure(new File(dataDir, "databases"));
                        wipeDirectorySecure(new File(dataDir, "shared_prefs"));

                        File extCache = appCtx.getExternalCacheDir();
                        if (extCache != null) {
                            wipeDirectorySecure(extCache);
                        }
                        File extFiles = appCtx.getExternalFilesDir(null);
                        if (extFiles != null) {
                            wipeDirectorySecure(extFiles);
                        }
                    }
                } catch (Throwable e) {
                    FileLog.e(e);
                } finally {
                    android.os.Process.killProcess(android.os.Process.myPid());
                    System.exit(0);
                }
            }, "novagram-megapanic").start();
        } catch (Throwable e) {
            FileLog.e(e);
            android.os.Process.killProcess(android.os.Process.myPid());
            System.exit(0);
        }
    }

    private static void wipeDirectorySecure(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        if (file.isDirectory()) {
            File[] files = file.listFiles();
            if (files != null) {
                for (File f : files) {
                    wipeDirectorySecure(f);
                }
            }
            try {
                file.delete();
            } catch (Throwable ignored) {}
        } else {
            wipeFileSecure(file);
        }
    }

    private static void wipeFileSecure(File file) {
        if (file == null || !file.exists()) {
            return;
        }
        try {
            long length = file.length();
            if (length > 0 && length < 50 * 1024 * 1024) { // Don't block forever on gigantic files
                try (RandomAccessFile raf = new RandomAccessFile(file, "rw")) {
                    byte[] zeros = new byte[64 * 1024];
                    long written = 0;
                    while (written < length) {
                        int toWrite = (int) Math.min(zeros.length, length - written);
                        raf.write(zeros, 0, toWrite);
                        written += toWrite;
                    }
                    raf.getFD().sync();
                }
            }
        } catch (Throwable ignored) {
        }
        try {
            file.delete();
        } catch (Throwable ignored) {}
    }
}
