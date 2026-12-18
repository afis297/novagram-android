package org.telegram.novagram;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.content.pm.SigningInfo;
import android.os.Build;

import org.telegram.messenger.BuildVars;

import java.io.File;
import java.io.FileInputStream;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/** Build provenance and integrity helpers shown in the Trust & version screen. */
public final class NovagramTrust {

    private NovagramTrust() {
    }

    public static String getVersionName(Context context) {
        try {
            PackageInfo info = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0);
            return info.versionName != null ? info.versionName : "?";
        } catch (Throwable e) {
            return "?";
        }
    }

    public static long getVersionCode(Context context) {
        try {
            PackageInfo info = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                return info.getLongVersionCode();
            }
            return info.versionCode;
        } catch (Throwable e) {
            return 0;
        }
    }

    public static String getSigningCertSha256(Context context) {
        try {
            PackageManager pm = context.getPackageManager();
            Signature[] signatures;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageInfo info = pm.getPackageInfo(
                        context.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
                SigningInfo signingInfo = info.signingInfo;
                if (signingInfo == null) {
                    return "?";
                }
                signatures = signingInfo.hasMultipleSigners()
                        ? signingInfo.getApkContentsSigners()
                        : signingInfo.getSigningCertificateHistory();
            } else {
                PackageInfo info = pm.getPackageInfo(
                        context.getPackageName(), PackageManager.GET_SIGNATURES);
                signatures = info.signatures;
            }
            if (signatures == null || signatures.length == 0) {
                return "?";
            }
            return sha256Hex(signatures[0].toByteArray());
        } catch (Throwable e) {
            return "?";
        }
    }

    public static String getApkPath(Context context) {
        try {
            return context.getApplicationInfo().sourceDir;
        } catch (Throwable e) {
            return "";
        }
    }

    public static String sha256File(String path) {
        if (path == null || path.isEmpty()) {
            return "?";
        }
        FileInputStream in = null;
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            in = new FileInputStream(new File(path));
            byte[] buffer = new byte[128 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
            return toHex(digest.digest());
        } catch (Throwable e) {
            return "?";
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    public static String sha256Hex(byte[] data) {
        try {
            return toHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (Throwable e) {
            return "?";
        }
    }

    private static String toHex(byte[] bytes) {
        char[] hex = "0123456789abcdef".toCharArray();
        char[] out = new char[bytes.length * 2];
        for (int i = 0; i < bytes.length; i++) {
            int v = bytes[i] & 0xFF;
            out[i * 2] = hex[v >>> 4];
            out[i * 2 + 1] = hex[v & 0x0F];
        }
        return new String(out);
    }

    public static String formatBuildTime(long epochSeconds) {
        if (epochSeconds <= 0) {
            return "?";
        }
        SimpleDateFormat format = new SimpleDateFormat(
                "yyyy-MM-dd HH:mm:ss 'UTC'", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date(epochSeconds * 1000L));
    }

    public static String buildReport(
            Context context, String apkSha256, String certSha256) {
        return "NovaGram build report"
                + "\nversion=" + BuildVars.BUILD_VERSION_STRING
                + "\nversion_name=" + getVersionName(context)
                + "\nversion_code=" + getVersionCode(context)
                + "\npackage=" + context.getPackageName()
                + "\ncommit=" + BuildVars.NOVAGRAM_GIT_COMMIT
                + "\ndirty=" + BuildVars.NOVAGRAM_GIT_DIRTY
                + "\nbuild_time_utc=" + formatBuildTime(BuildVars.NOVAGRAM_BUILD_TIME)
                + "\nsigning_cert_sha256=" + certSha256
                + "\napk_path=" + getApkPath(context)
                + "\napk_sha256=" + (apkSha256 != null ? apkSha256 : "?");
    }
}
