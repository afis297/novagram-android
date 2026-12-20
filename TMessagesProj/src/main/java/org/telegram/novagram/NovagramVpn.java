package org.telegram.novagram;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.os.Build;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.SharedConfig;
import org.telegram.tgnet.ConnectionsManager;

/**
 * Turns the Telegram proxy off while a system VPN is the active network, and back on when it goes away.
 * Ported from Nagram's ProxyUtil.
 */
public final class NovagramVpn {

    private static ConnectivityManager.NetworkCallback registeredCallback;
    private static volatile boolean vpnDisabledProxy = false;

    private NovagramVpn() {
    }

    public static boolean isVpnEnabled() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return false;
        }
        try {
            final ConnectivityManager manager = (ConnectivityManager) ApplicationLoader.applicationContext
                    .getSystemService(Context.CONNECTIVITY_SERVICE);
            if (manager == null) {
                return false;
            }
            final Network network = manager.getActiveNetwork();
            final NetworkCapabilities capabilities = manager.getNetworkCapabilities(network);
            return capabilities != null && capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
        } catch (Exception ignored) {
            return false;
        }
    }

    /** Keeps the proxy state in sync with VPN while the app is running. */
    public static void registerNetworkCallback() {
        if (registeredCallback != null) {
            return;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            return;
        }
        final ConnectivityManager manager = (ConnectivityManager) ApplicationLoader.applicationContext
                .getSystemService(Context.CONNECTIVITY_SERVICE);
        if (manager == null) {
            return;
        }
        final ConnectivityManager.NetworkCallback callback = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onAvailable(Network network) {
                try {
                    final NetworkCapabilities capabilities = manager.getNetworkCapabilities(network);
                    if (capabilities == null) {
                        return;
                    }
                    final boolean vpn = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
                    org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
                        if (!NovagramConfig.disableProxyWhenVpn) {
                            return;
                        }
                        if (vpn && SharedConfig.isProxyEnabled()) {
                            vpnDisabledProxy = true;
                            setProxyEnabled(false);
                        } else if (!vpn && vpnDisabledProxy && !SharedConfig.isProxyEnabled()) {
                            vpnDisabledProxy = false;
                            setProxyEnabled(true);
                        }
                    });
                } catch (Exception ignored) {
                }
            }
        };
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                manager.registerDefaultNetworkCallback(callback);
            } else {
                final NetworkRequest request = new NetworkRequest.Builder()
                        .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                        .build();
                manager.registerNetworkCallback(request, callback);
            }
            registeredCallback = callback;
        } catch (Exception ignored) {
        }
    }

    /** Applies the current VPN state once and keeps listening for network changes. */
    public static void applyNow() {
        org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
            if (!NovagramConfig.disableProxyWhenVpn) {
                if (vpnDisabledProxy && !SharedConfig.isProxyEnabled()) {
                    vpnDisabledProxy = false;
                    setProxyEnabled(true);
                }
                return;
            }
            if (isVpnEnabled()) {
                if (SharedConfig.isProxyEnabled()) {
                    vpnDisabledProxy = true;
                    setProxyEnabled(false);
                }
            } else if (vpnDisabledProxy && !SharedConfig.isProxyEnabled()) {
                vpnDisabledProxy = false;
                setProxyEnabled(true);
            }
            registerNetworkCallback();
        });
    }

    public static void setProxyEnabled(boolean enabled) {
        final SharedPreferences preferences = MessagesController.getGlobalMainSettings();
        final SharedPreferences.Editor editor = preferences.edit();
        if (enabled) {
            if (SharedConfig.currentProxy == null) {
                if (SharedConfig.proxyList.isEmpty()) {
                    return;
                }
                SharedConfig.currentProxy = SharedConfig.proxyList.get(0);
            }
            SharedConfig.currentProxy.settings.toSharedPreferences(editor);
            editor.putBoolean("proxy_enabled", true);
            editor.apply();
            ConnectionsManager.setProxySettings(true, SharedConfig.currentProxy.settings);
        } else {
            editor.putBoolean("proxy_enabled", false);
            editor.apply();
            ConnectionsManager.setProxySettings(false, null);
        }
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged);
    }
}
