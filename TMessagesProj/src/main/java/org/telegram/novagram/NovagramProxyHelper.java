package org.telegram.novagram;

import android.net.Uri;
import android.text.TextUtils;
import android.util.Base64;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.SharedConfig.ProxyInfo;
import org.telegram.tgnet.ConnectionsManager;
import org.telegram.utils.proxy.ProxySettings;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class NovagramProxyHelper {

    public static boolean isWifi() {
        try {
            return ApplicationLoader.isConnectedToWiFi();
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean isValidMtprotoSecret(String secret) {
        if (TextUtils.isEmpty(secret)) {
            return false;
        }
        secret = secret.trim();
        // 32+ hex characters (typical MTProto secret, dd+secret, or ee+secret+domain)
        if (secret.matches("^[0-9a-fA-F]{32,}$")) {
            return true;
        }
        // Base64 / Base64URL secret (minimum 16 bytes encoded is 22-24 chars)
        if (secret.length() >= 22 && secret.matches("^[a-zA-Z0-9_=-]+$")) {
            return true;
        }
        return false;
    }

    public static boolean isMtproto(ProxyInfo info) {
        return info != null && !TextUtils.isEmpty(info.settings.getAddress()) && info.settings.getPort() > 0 && !TextUtils.isEmpty(info.settings.getSecret()) && isValidMtprotoSecret(info.settings.getSecret());
    }

    public static List<ProxyInfo> parseMtprotoProxies(String text) {
        List<ProxyInfo> result = new ArrayList<>();
        if (TextUtils.isEmpty(text)) {
            return result;
        }

        // Check if entire text is base64 encoded
        String trimmed = text.trim();
        if (!trimmed.contains(" ") && !trimmed.contains("\n") && trimmed.length() > 20 && !trimmed.startsWith("http") && !trimmed.startsWith("tg://")) {
            try {
                byte[] decoded = Base64.decode(trimmed, Base64.DEFAULT);
                if (decoded != null && decoded.length > 0) {
                    String decodedStr = new String(decoded, StandardCharsets.UTF_8);
                    if (decodedStr.contains("proxy") || decodedStr.contains("secret") || decodedStr.contains(":")) {
                        text = decodedStr;
                    }
                }
            } catch (Exception ignored) {
            }
        }

        Set<String> seen = new HashSet<>();

        // 1. Regex match tg://proxy?... or https?://t.me/proxy?...
        Pattern pTg = Pattern.compile("(?:tg://proxy\\?|https?://t\\.me/proxy\\?)([^\\s\"'<>]+)", Pattern.CASE_INSENSITIVE);
        Matcher mTg = pTg.matcher(text);
        while (mTg.find()) {
            try {
                String fullUrl = mTg.group(0);
                Uri uri = Uri.parse(fullUrl);
                String server = uri.getQueryParameter("server");
                if (TextUtils.isEmpty(server)) {
                    server = uri.getQueryParameter("host");
                }
                String portStr = uri.getQueryParameter("port");
                String secret = uri.getQueryParameter("secret");
                if (TextUtils.isEmpty(secret)) {
                    secret = uri.getQueryParameter("password");
                }
                if (!TextUtils.isEmpty(server) && !TextUtils.isEmpty(portStr) && !TextUtils.isEmpty(secret)) {
                    server = server.trim();
                    while (server.endsWith(".")) {
                        server = server.substring(0, server.length() - 1);
                    }
                    int port = Integer.parseInt(portStr.trim());
                    secret = secret.trim();
                    if (port > 0 && isValidMtprotoSecret(secret)) {
                        String key = server.toLowerCase() + ":" + port;
                        if (!seen.contains(key)) {
                            seen.add(key);
                            result.add(new ProxyInfo(server, port, "", "", secret));
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        // 2. Regex match direct host:port:secret (at least 22 char secret)
        Pattern pDirect = Pattern.compile("([a-zA-Z0-9.-]+):(\\d{2,5}):([a-zA-Z0-9_-]{22,})");
        Matcher mDirect = pDirect.matcher(text);
        while (mDirect.find()) {
            try {
                String server = mDirect.group(1).trim();
                while (server.endsWith(".")) {
                    server = server.substring(0, server.length() - 1);
                }
                int port = Integer.parseInt(mDirect.group(2).trim());
                String secret = mDirect.group(3).trim();
                if (!TextUtils.isEmpty(server) && port > 0 && isValidMtprotoSecret(secret)) {
                    String key = server.toLowerCase() + ":" + port;
                    if (!seen.contains(key)) {
                        seen.add(key);
                        result.add(new ProxyInfo(server, port, "", "", secret));
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        return result;
    }

    public static List<ProxyInfo> parseProxies(String text) {
        List<ProxyInfo> result = new ArrayList<>();
        if (TextUtils.isEmpty(text)) {
            return result;
        }

        // Check if entire text is base64 encoded
        String trimmed = text.trim();
        if (!trimmed.contains(" ") && !trimmed.contains("\n") && trimmed.length() > 20 && !trimmed.startsWith("http") && !trimmed.startsWith("tg://")) {
            try {
                byte[] decoded = Base64.decode(trimmed, Base64.DEFAULT);
                if (decoded != null && decoded.length > 0) {
                    String decodedStr = new String(decoded, StandardCharsets.UTF_8);
                    if (decodedStr.contains("proxy") || decodedStr.contains("socks") || decodedStr.contains(":")) {
                        text = decodedStr;
                    }
                }
            } catch (Exception ignored) {
            }
        }

        String[] lines = text.split("[\r\n]+");
        for (String line : lines) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }

            ProxyInfo info = parseSingleProxy(line);
            if (info != null) {
                result.add(info);
            }
        }
        return result;
    }

    public static ProxyInfo parseSingleProxy(String line) {
        try {
            line = line.trim();
            if (line.startsWith("tg://proxy?") || line.startsWith("https://t.me/proxy?") || line.startsWith("http://t.me/proxy?")) {
                Uri uri = Uri.parse(line);
                String server = uri.getQueryParameter("server");
                if (TextUtils.isEmpty(server)) {
                    server = uri.getQueryParameter("host");
                }
                String portStr = uri.getQueryParameter("port");
                String secret = uri.getQueryParameter("secret");
                if (TextUtils.isEmpty(secret)) {
                    secret = uri.getQueryParameter("password");
                }
                if (!TextUtils.isEmpty(server) && !TextUtils.isEmpty(portStr) && !TextUtils.isEmpty(secret)) {
                    server = server.trim();
                    if (server.endsWith(".")) {
                        server = server.substring(0, server.length() - 1);
                    }
                    int port = Integer.parseInt(portStr.trim());
                    return new ProxyInfo(server, port, "", "", secret.trim());
                }
            } else if (line.startsWith("tg://socks?") || line.startsWith("https://t.me/socks?") || line.startsWith("http://t.me/socks?")) {
                Uri uri = Uri.parse(line);
                String server = uri.getQueryParameter("server");
                if (TextUtils.isEmpty(server)) {
                    server = uri.getQueryParameter("host");
                }
                String portStr = uri.getQueryParameter("port");
                String user = uri.getQueryParameter("user");
                String pass = uri.getQueryParameter("pass");
                if (!TextUtils.isEmpty(server) && !TextUtils.isEmpty(portStr)) {
                    server = server.trim();
                    if (server.endsWith(".")) {
                        server = server.substring(0, server.length() - 1);
                    }
                    int port = Integer.parseInt(portStr.trim());
                    return new ProxyInfo(server, port, user != null ? user : "", pass != null ? pass : "", "");
                }
            } else if (line.startsWith("socks5://") || line.startsWith("socks://")) {
                Uri uri = Uri.parse(line);
                String host = uri.getHost();
                if (host != null && host.endsWith(".")) {
                    host = host.substring(0, host.length() - 1);
                }
                int port = uri.getPort();
                String userInfo = uri.getUserInfo();
                String user = "";
                String pass = "";
                if (!TextUtils.isEmpty(userInfo)) {
                    String[] up = userInfo.split(":", 2);
                    user = URLDecoder.decode(up[0], "UTF-8");
                    if (up.length > 1) {
                        pass = URLDecoder.decode(up[1], "UTF-8");
                    }
                }
                if (!TextUtils.isEmpty(host) && port > 0) {
                    return new ProxyInfo(host, port, user, pass, "");
                }
            } else {
                // Try format host:port:secret (MTProto) or host:port:user:pass or host:port
                String[] parts = line.split(":");
                if (parts.length == 3) {
                    String host = parts[0].trim();
                    if (host.endsWith(".")) {
                        host = host.substring(0, host.length() - 1);
                    }
                    int port = Integer.parseInt(parts[1].trim());
                    String secret = parts[2].trim();
                    if (!TextUtils.isEmpty(host) && port > 0 && isValidMtprotoSecret(secret)) {
                        return new ProxyInfo(host, port, "", "", secret);
                    }
                } else if (parts.length == 2) {
                    String host = parts[0].trim();
                    if (host.endsWith(".")) {
                        host = host.substring(0, host.length() - 1);
                    }
                    int port = Integer.parseInt(parts[1].trim());
                    return new ProxyInfo(host, port, "", "", "");
                } else if (parts.length == 4) {
                    String host = parts[0].trim();
                    if (host.endsWith(".")) {
                        host = host.substring(0, host.length() - 1);
                    }
                    int port = Integer.parseInt(parts[1].trim());
                    String user = parts[2].trim();
                    String pass = parts[3].trim();
                    return new ProxyInfo(host, port, user, pass, "");
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    public static int importProxies(String text) {
        List<ProxyInfo> parsed = parseProxies(text);
        if (parsed.isEmpty()) {
            return 0;
        }

        Set<String> existing = new HashSet<>();
        for (ProxyInfo info : SharedConfig.proxyList) {
            existing.add(getProxyKey(info));
        }

        int added = 0;
        for (ProxyInfo p : parsed) {
            String key = getProxyKey(p);
            if (!existing.contains(key)) {
                existing.add(key);
                SharedConfig.addProxy(p);
                added++;
            }
        }
        if (added > 0) {
            SharedConfig.saveConfig();
        }
        return added;
    }

    public static String getProxyKey(ProxyInfo p) {
        if (p == null || TextUtils.isEmpty(p.settings.getAddress())) {
            return "";
        }
        String addr = p.settings.getAddress().trim().toLowerCase();
        while (addr.endsWith(".")) {
            addr = addr.substring(0, addr.length() - 1);
        }
        return addr + ":" + p.settings.getPort();
    }

    public static int deduplicateProxies() {
        if (SharedConfig.proxyList == null || SharedConfig.proxyList.size() <= 1) {
            return 0;
        }
        java.util.Map<String, Integer> seenIndex = new java.util.HashMap<>();
        List<ProxyInfo> deduped = new ArrayList<>(SharedConfig.proxyList.size());
        int removed = 0;
        boolean modified = false;

        String currentKey = SharedConfig.currentProxy != null ? getProxyKey(SharedConfig.currentProxy) : null;
        ProxyInfo newCurrent = SharedConfig.currentProxy;

        for (ProxyInfo p : SharedConfig.proxyList) {
            if (p == null || TextUtils.isEmpty(p.settings.getAddress()) || p.settings.getPort() <= 0) {
                removed++;
                modified = true;
                continue;
            }
            String addr = p.settings.getAddress().trim();
            if (addr.endsWith(".")) {
                while (addr.endsWith(".")) {
                    addr = addr.substring(0, addr.length() - 1);
                }
                p.settings = ProxySettings.builder()
                        .setAddress(addr)
                        .setPort(p.settings.getPort())
                        .setUser(p.settings.getUser())
                        .setPassword(p.settings.getPassword())
                        .setSecret(p.settings.getSecret())
                        .setType(p.settings.getType())
                        .build();
                modified = true;
            }

            String key = getProxyKey(p);
            Integer existingIdx = seenIndex.get(key);
            if (existingIdx == null) {
                seenIndex.put(key, deduped.size());
                deduped.add(p);
                if (key.equals(currentKey)) {
                    newCurrent = p;
                }
            } else {
                removed++;
                modified = true;
                ProxyInfo existing = deduped.get(existingIdx);
                boolean isCurrent = key.equals(currentKey);
                boolean existingIsUser = !"scanner".equals(existing.source);
                boolean pIsUser = !"scanner".equals(p.source);
                if (!existingIsUser && pIsUser) {
                    deduped.set(existingIdx, p);
                    if (isCurrent) newCurrent = p;
                } else if (existingIsUser && !pIsUser) {
                    // Keep existing user proxy
                } else {
                    long existingPing = existing.ping > 0 ? existing.ping : (existing.pingWifi > 0 ? existing.pingWifi : existing.pingMobile);
                    long pPing = p.ping > 0 ? p.ping : (p.pingWifi > 0 ? p.pingWifi : p.pingMobile);
                    if (pPing > 0 && (existingPing <= 0 || pPing < existingPing)) {
                        deduped.set(existingIdx, p);
                        if (isCurrent) newCurrent = p;
                    }
                }
            }
        }

        if (modified) {
            SharedConfig.proxyList.clear();
            SharedConfig.proxyList.addAll(deduped);
            if (SharedConfig.currentProxy != null && newCurrent != null) {
                SharedConfig.currentProxy = newCurrent;
            }
            SharedConfig.saveConfig();
        }
        return removed;
    }

    public static final int DELETE_MODE_CURRENT_NET = 0;
    public static final int DELETE_MODE_BOTH_NET = 1;
    public static final int DELETE_MODE_ANY = 2;

    public static void sortProxiesByPing() {
        if (SharedConfig.proxyList.size() <= 1) {
            return;
        }
        boolean wifi = isWifi();
        boolean separate = NovagramConfig.separateNetworkProxies;

        Collections.sort(SharedConfig.proxyList, (p1, p2) -> {
            boolean a1 = separate ? (wifi ? (p1.availableWifi || p1.pingWifi > 0) : (p1.availableMobile || p1.pingMobile > 0)) : p1.available;
            boolean a2 = separate ? (wifi ? (p2.availableWifi || p2.pingWifi > 0) : (p2.availableMobile || p2.pingMobile > 0)) : p2.available;

            if (a1 != a2) {
                return a1 ? -1 : 1;
            }
            if (a1 && a2) {
                long ping1 = separate ? (wifi ? p1.pingWifi : p1.pingMobile) : p1.ping;
                long ping2 = separate ? (wifi ? p2.pingWifi : p2.pingMobile) : p2.ping;
                if (ping1 <= 0) ping1 = p1.ping;
                if (ping2 <= 0) ping2 = p2.ping;
                return Long.compare(ping1, ping2);
            }
            return 0;
        });
        SharedConfig.saveConfig();
    }

    public static int deleteUnavailableProxies() {
        return deleteUnavailableProxies(DELETE_MODE_ANY);
    }

    public static int deleteUnavailableProxies(int mode) {
        List<ProxyInfo> toRemove = new ArrayList<>();
        boolean wifi = isWifi();

        for (ProxyInfo info : SharedConfig.proxyList) {
            if (mode == DELETE_MODE_CURRENT_NET) {
                boolean dead = wifi ? (!info.availableWifi && info.pingWifi <= 0) : (!info.availableMobile && info.pingMobile <= 0);
                if (dead && !info.available && info.ping <= 0) {
                    toRemove.add(info);
                }
            } else if (mode == DELETE_MODE_BOTH_NET) {
                boolean deadWifi = (!info.availableWifi && info.pingWifi <= 0);
                boolean deadMobile = (!info.availableMobile && info.pingMobile <= 0);
                if (deadWifi && deadMobile && !info.available && info.ping <= 0) {
                    toRemove.add(info);
                }
            } else {
                if (!info.available && info.ping <= 0) {
                    toRemove.add(info);
                }
            }
        }
        for (ProxyInfo info : toRemove) {
            SharedConfig.deleteProxy(info);
        }
        if (!toRemove.isEmpty()) {
            SharedConfig.saveConfig();
        }
        return toRemove.size();
    }

    public static ProxyInfo findBestProxy() {
        return findBestProxyForNetwork(isWifi());
    }

    public static ProxyInfo findBestProxyForNetwork(boolean isWifi) {
        ProxyInfo best = null;
        long bestPing = Long.MAX_VALUE;

        for (ProxyInfo info : SharedConfig.proxyList) {
            long p = isWifi ? info.pingWifi : info.pingMobile;
            if (p <= 0) p = info.ping;
            boolean avail = isWifi ? (info.availableWifi || info.pingWifi > 0) : (info.availableMobile || info.pingMobile > 0);
            if (!avail && info.available) avail = true;

            if (avail && p > 0 && p < bestPing) {
                bestPing = p;
                best = info;
            }
        }
        return best;
    }

    public static ProxyInfo checkAndSwitchProxyOnNetworkChange() {
        if (!NovagramConfig.proxyAutoSwitch || SharedConfig.proxyList.isEmpty()) {
            return null;
        }
        boolean wifi = isWifi();
        ProxyInfo current = SharedConfig.currentProxy;
        if (current != null) {
            boolean currentAlive = wifi ? (current.availableWifi || current.pingWifi > 0) : (current.availableMobile || current.pingMobile > 0);
            if (!currentAlive && (wifi ? current.pingWifi <= 0 : current.pingMobile <= 0)) {
                ProxyInfo best = findBestProxyForNetwork(wifi);
                if (best != null && best != current) {
                    SharedConfig.currentProxy = best;
                    ConnectionsManager.setProxySettings(true, best.settings);
                    SharedConfig.saveProxyList();
                    return best;
                }
            }
        }
        return null;
    }
}
