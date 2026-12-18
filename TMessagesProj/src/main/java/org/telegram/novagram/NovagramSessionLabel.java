package org.telegram.novagram;

import org.telegram.messenger.BuildVars;
import org.telegram.tgnet.TLRPC;

/**
 * The server names sessions after the API ID owner ("svoigramdesktop", "tdesktop"), which looks wrong
 * in the device list. This maps our own sessions to the product names we actually ship.
 */
public final class NovagramSessionLabel {

    public static final String ANDROID_NAME = "Novagram android";
    public static final String DESKTOP_NAME = "Novagram desktop";

    private NovagramSessionLabel() {
    }

    private static boolean isNovagramDesktop(TLRPC.TL_authorization session) {
        if (session.api_id == 20449245) {
            return true;
        }
        final String name = session.app_name != null ? session.app_name.toLowerCase(java.util.Locale.ROOT) : "";
        return name.contains("svoigram") || name.contains("novagram") || name.contains("owpengram");
    }

    public static String appName(TLRPC.TL_authorization session) {
        if (session == null) {
            return "";
        }
        if (session.current) {
            return ANDROID_NAME;
        }
        if (isNovagramDesktop(session)) {
            return DESKTOP_NAME;
        }
        return session.app_name != null ? session.app_name : "";
    }

    public static String appVersion(TLRPC.TL_authorization session) {
        if (session == null) {
            return "";
        }
        if (session.current) {
            return BuildVars.BUILD_VERSION_STRING;
        }
        if (isNovagramDesktop(session)) {
            return session.app_version != null && !session.app_version.isEmpty()
                    ? session.app_version
                    : "";
        }
        return session.app_version != null ? session.app_version : "";
    }

    public static String full(TLRPC.TL_authorization session) {
        final String name = appName(session);
        final String version = appVersion(session);
        return version.isEmpty() ? name : name + " " + version;
    }
}
