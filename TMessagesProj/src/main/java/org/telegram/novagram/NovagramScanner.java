package org.telegram.novagram;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.json.JSONArray;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.SharedConfig.ProxyInfo;
import org.telegram.messenger.voip.VoIPService;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public class NovagramScanner {

    private static final String PREFS_NAME = "novagram_scanner";
    private static final String KEY_SOURCES = "sources";
    private static final long THREE_DAYS_MS = 3L * 24 * 60 * 60 * 1000L;

    private static final String[] DEFAULT_SOURCES = {
        "https://raw.githubusercontent.com/Grim1313/mtproto-for-telegram/refs/heads/master/all_proxies.txt",
        "https://raw.githubusercontent.com/SoliSpirit/mtproto/refs/heads/master/all_proxies.txt",
        "https://raw.githubusercontent.com/suryadev-sm/free-mtproto-proxy-list/master/proxies.txt"
    };

    public static class ScanStats {
        public int totalProxies = 0;
        public int userProxies = 0;
        public int scannerProxies = 0;
        public int deadScannerProxies = 0;
        public int activeChecks = 0;
        public boolean isScanning = false;
        public String lastScanStatus = "";
    }

    private static NovagramScanner instance;

    public static synchronized NovagramScanner getInstance() {
        if (instance == null) {
            instance = new NovagramScanner();
        }
        return instance;
    }

    private final List<String> sources = new ArrayList<>();
    private final AtomicBoolean scanning = new AtomicBoolean(false);
    private final AtomicInteger activeThreads = new AtomicInteger(0);
    private ExecutorService executor;
    private String lastStatus = "";

    private NovagramScanner() {
        loadSources();
    }

    private SharedPreferences getPrefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private void loadSources() {
        sources.clear();
        boolean changed = false;
        String json = getPrefs().getString(KEY_SOURCES, null);
        boolean hadSavedSources = !TextUtils.isEmpty(json);
        if (hadSavedSources) {
            try {
                JSONArray arr = new JSONArray(json);
                for (int i = 0; i < arr.length(); i++) {
                    String s = arr.getString(i).trim();
                    // Clean out legacy socks5 sources
                    String lower = s.toLowerCase();
                    if (lower.contains("socks5") || lower.contains("socks_list") || lower.contains("/socks")) {
                        changed = true;
                        continue;
                    }
                    if ("https://raw.githubusercontent.com/SoliSpirit/mtproto/master/all_proxies.txt".equals(s)) {
                        s = "https://raw.githubusercontent.com/SoliSpirit/mtproto/refs/heads/master/all_proxies.txt";
                        changed = true;
                    }
                    if (!TextUtils.isEmpty(s) && !sources.contains(s)) {
                        sources.add(s);
                    }
                }
            } catch (Exception e) {
                FileLog.e(e);
            }
        }
        if (!hadSavedSources) {
            for (String def : DEFAULT_SOURCES) {
                if (!sources.contains(def)) {
                    sources.add(def);
                    changed = true;
                }
            }
        }
        if (changed) {
            saveSources();
        }
    }

    public synchronized void saveSources() {
        try {
            JSONArray arr = new JSONArray();
            for (String s : sources) {
                arr.put(s);
            }
            getPrefs().edit().putString(KEY_SOURCES, arr.toString()).apply();
        } catch (Exception e) {
            FileLog.e(e);
        }
    }

    public synchronized List<String> getSources() {
        return new ArrayList<>(sources);
    }

    public synchronized boolean addSource(String url) {
        if (TextUtils.isEmpty(url)) return false;
        url = url.trim();
        String lower = url.toLowerCase(java.util.Locale.ROOT);
        if (!lower.startsWith("https://")) {
            return false;
        }
        if (!sources.contains(url)) {
            sources.add(url);
            saveSources();
            return true;
        }
        return false;
    }

    public synchronized boolean removeSource(String url) {
        if (sources.remove(url)) {
            saveSources();
            return true;
        }
        return false;
    }

    public boolean isScanning() {
        return scanning.get();
    }

    public ScanStats getStats() {
        ScanStats stats = new ScanStats();
        List<ProxyInfo> snapshot;
        synchronized (SharedConfig.proxyList) {
            snapshot = new ArrayList<>(SharedConfig.proxyList);
        }
        stats.totalProxies = snapshot.size();
        stats.isScanning = scanning.get();
        stats.activeChecks = activeThreads.get();
        stats.lastScanStatus = lastStatus;

        long now = System.currentTimeMillis();
        for (ProxyInfo p : snapshot) {
            if ("scanner".equals(p.source)) {
                stats.scannerProxies++;
                if ((!p.available || !NovagramProxyHelper.isMtproto(p)) && (now - p.lastSeen > THREE_DAYS_MS)) {
                    stats.deadScannerProxies++;
                }
            } else {
                stats.userProxies++;
            }
        }
        return stats;
    }

    /**
     * CRITICAL INVARIANT: Proxies with source == "user" MUST NEVER BE DELETED!
     * Only scanner proxies older than 3 days (dead) or legacy non-mtproto are removed.
     */
    public static int pruneOldScannerProxies() {
        long now = System.currentTimeMillis();
        List<ProxyInfo> toRemove = new ArrayList<>();

        List<ProxyInfo> snapshot;
        synchronized (SharedConfig.proxyList) {
            snapshot = new ArrayList<>(SharedConfig.proxyList);
        }
        for (ProxyInfo p : snapshot) {
            // STRICT INVARIANT: user-added proxies are never touched!
            if ("user".equals(p.source) || TextUtils.isEmpty(p.source)) {
                continue;
            }

            if ("scanner".equals(p.source)) {
                // If it's not MTProto (e.g. legacy socks5 added by old scanner), prune immediately!
                if (!NovagramProxyHelper.isMtproto(p)) {
                    toRemove.add(p);
                    continue;
                }
                if (p.lastSeen > 0 && (now - p.lastSeen > THREE_DAYS_MS)) {
                    toRemove.add(p);
                }
            }
        }

        for (ProxyInfo p : toRemove) {
            SharedConfig.deleteProxy(p);
        }
        if (!toRemove.isEmpty()) {
            SharedConfig.saveConfig();
        }
        return toRemove.size();
    }

    public interface ScanCallback {
        void onProgress(String log);
        void onFinished(int aliveFound, int totalTested);
    }

    private static String normalizeHost(String host) {
        if (host == null) return "";
        host = host.trim().toLowerCase(java.util.Locale.US);
        while (host.endsWith(".")) {
            host = host.substring(0, host.length() - 1);
        }
        return host;
    }

    private static ProxyInfo findProxyByEndpoint(String host, int port, String secret) {
        String normalized = normalizeHost(host);
        String sec = secret != null ? secret : "";
        List<ProxyInfo> snapshot;
        synchronized (SharedConfig.proxyList) {
            snapshot = new ArrayList<>(SharedConfig.proxyList);
        }
        for (ProxyInfo info : snapshot) {
            if (info != null
                    && info.settings.getPort() == port
                    && normalizeHost(info.settings.getAddress()).equals(normalized)
                    && sec.equals(info.settings.getSecret())) {
                return info;
            }
        }
        return null;
    }

    public synchronized void startScan(final ScanCallback callback) {
        if (scanning.get()) {
            return;
        }
        scanning.set(true);
        lastStatus = "Scanning started...";
        final ExecutorService scanExecutor = Executors.newFixedThreadPool(32);
        executor = scanExecutor;

        scanExecutor.execute(() -> {
            final AtomicInteger aliveCount = new AtomicInteger(0);
            final AtomicInteger testedCount = new AtomicInteger(0);
            try {
                // First prune old dead scanner proxies on UI thread where proxyList is owned
                CountDownLatch pruneLatch = new CountDownLatch(1);
                AndroidUtilities.runOnUIThread(() -> {
                    try {
                        pruneOldScannerProxies();
                    } finally {
                        pruneLatch.countDown();
                    }
                });
                pruneLatch.await(10, TimeUnit.SECONDS);

                List<String> currentSources = getSources();
                List<ProxyInfo> candidates = new ArrayList<>();
                Set<String> candidateKeys = new HashSet<>();

                for (String sourceUrl : currentSources) {
                    if (!scanning.get()) break;
                    if (VoIPService.getSharedInstance() != null) {
                        Thread.sleep(2000);
                        continue;
                    }
                    try {
                        String content = fetchUrl(sourceUrl);
                        if (!TextUtils.isEmpty(content)) {
                            List<ProxyInfo> parsed = NovagramProxyHelper.parseMtprotoProxies(content);
                            for (ProxyInfo p : parsed) {
                                if (NovagramProxyHelper.isMtproto(p)) {
                                    String key = NovagramProxyHelper.getProxyKey(p);
                                    if (!candidateKeys.contains(key)) {
                                        candidateKeys.add(key);
                                        p.source = "scanner";
                                        candidates.add(p);
                                    }
                                }
                            }
                        }
                    } catch (Throwable e) {
                        FileLog.e(e);
                    }
                }

                AndroidUtilities.runOnUIThread(() -> NovagramProxyHelper.deduplicateProxies());

                List<ProxyInfo> toTest = new ArrayList<>();
                for (ProxyInfo candidate : candidates) {
                    if (NovagramProxyHelper.isMtproto(candidate)) {
                        toTest.add(candidate);
                    }
                }

                if (callback != null) {
                    final String progress = "Found " + toTest.size() + " candidates. Testing...";
                    AndroidUtilities.runOnUIThread(() -> callback.onProgress(progress));
                }

                CountDownLatch latch = new CountDownLatch(toTest.size());
                for (ProxyInfo candidate : toTest) {
                    if (!scanning.get()) {
                        latch.countDown();
                        continue;
                    }
                    scanExecutor.execute(() -> {
                        boolean counted = false;
                        try {
                            if (!scanning.get() || VoIPService.getSharedInstance() != null) {
                                return;
                            }
                            activeThreads.incrementAndGet();
                            counted = true;
                            long ping = testProxyTcp(candidate.settings.getAddress(), candidate.settings.getPort(), 2000);
                            int tested = testedCount.incrementAndGet();
                            if (ping > 0 && scanning.get()) {
                                candidate.ping = ping;
                                candidate.available = true;
                                candidate.availableCheckTime = System.currentTimeMillis();
                                candidate.lastSeen = System.currentTimeMillis();
                                candidate.source = "scanner";
                                if (NovagramProxyHelper.isWifi()) {
                                    candidate.pingWifi = ping;
                                    candidate.availableWifi = true;
                                } else {
                                    candidate.pingMobile = ping;
                                    candidate.availableMobile = true;
                                }

                                int alive = aliveCount.incrementAndGet();
                                AndroidUtilities.runOnUIThread(() -> {
                                    ProxyInfo existing = findProxyByEndpoint(candidate.settings.getAddress(), candidate.settings.getPort(), candidate.settings.getSecret());
                                    if (existing == null) {
                                        candidate.source = "scanner";
                                        SharedConfig.addProxy(candidate);
                                    } else if ("scanner".equals(existing.source)) {
                                        existing.ping = candidate.ping;
                                        existing.available = true;
                                        existing.availableCheckTime = candidate.availableCheckTime;
                                        existing.lastSeen = candidate.lastSeen;
                                        if (NovagramProxyHelper.isWifi()) {
                                            existing.pingWifi = candidate.pingWifi;
                                            existing.availableWifi = true;
                                        } else {
                                            existing.pingMobile = candidate.pingMobile;
                                            existing.availableMobile = true;
                                        }
                                    }
                                });
                                if (callback != null) {
                                    AndroidUtilities.runOnUIThread(() -> callback.onProgress("Alive: " + alive + " (" + tested + "/" + toTest.size() + ")"));
                                }
                            } else if (tested % 25 == 0 && callback != null) {
                                AndroidUtilities.runOnUIThread(() -> callback.onProgress("Tested: " + tested + "/" + toTest.size() + " (alive: " + aliveCount.get() + ")"));
                            }
                        } catch (Throwable t) {
                            FileLog.e(t);
                        } finally {
                            if (counted) {
                                activeThreads.decrementAndGet();
                            }
                            latch.countDown();
                        }
                    });
                }

                latch.await(300, TimeUnit.SECONDS);
            } catch (Throwable e) {
                FileLog.e(e);
            } finally {
                final boolean wasCancelled = !scanning.getAndSet(false);
                scanExecutor.shutdown();
                if (executor == scanExecutor) {
                    executor = null;
                }
                if (!wasCancelled) {
                    lastStatus = "Finished: " + aliveCount.get() + " alive / " + testedCount.get() + " tested";
                }
                final int finalAlive = aliveCount.get();
                final int finalTested = testedCount.get();
                AndroidUtilities.runOnUIThread(() -> {
                    SharedConfig.saveProxyList();
                    if (callback != null) {
                        callback.onFinished(finalAlive, finalTested);
                    }
                });
            }
        });
    }

    public synchronized void stopScan() {
        scanning.set(false);
        lastStatus = "Stopped";
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
    }

    private static final int MAX_FETCH_CHARS = 1024 * 1024;

    private static String fetchUrl(String urlString) {
        StringBuilder sb = new StringBuilder();
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlString);
            String protocol = url.getProtocol();
            if (!"https".equalsIgnoreCase(protocol) && !"http".equalsIgnoreCase(protocol)) {
                return "";
            }
            String host = url.getHost();
            if (TextUtils.isEmpty(host)) {
                return "";
            }
            java.net.InetAddress addr = java.net.InetAddress.getByName(host);
            if (addr.isLoopbackAddress() || addr.isAnyLocalAddress()
                    || addr.isLinkLocalAddress() || addr.isSiteLocalAddress()
                    || addr.isMulticastAddress()) {
                return "";
            }
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(6000);
            conn.setRequestProperty("User-Agent", "Novagram-Mobile/1.0");
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream()))) {
                char[] buf = new char[4096];
                int n;
                while (sb.length() < MAX_FETCH_CHARS
                        && (n = reader.read(buf, 0, Math.min(buf.length, MAX_FETCH_CHARS - sb.length()))) != -1) {
                    sb.append(buf, 0, n);
                }
            }
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            if (conn != null) {
                try {
                    conn.disconnect();
                } catch (Throwable ignored) {}
            }
        }
        return sb.toString();
    }

    private static long testProxyTcp(String host, int port, int timeoutMs) {
        if (TextUtils.isEmpty(host) || port <= 0) return -1;
        long start = System.currentTimeMillis();
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), timeoutMs);
            return System.currentTimeMillis() - start;
        } catch (Throwable e) {
            return -1;
        }
    }
}
