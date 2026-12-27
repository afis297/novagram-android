package org.telegram.novagram;

import android.text.TextUtils;

import com.neovisionaries.ws.client.WebSocket;
import com.neovisionaries.ws.client.WebSocketAdapter;
import com.neovisionaries.ws.client.WebSocketException;
import com.neovisionaries.ws.client.WebSocketFactory;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.SharedConfig;
import org.telegram.tgnet.ConnectionsManager;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import javax.net.ssl.HandshakeCompletedListener;
import javax.net.ssl.SNIHostName;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSession;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.security.MessageDigest;
import java.util.Arrays;

/**
 * Local MTProto (secret dd00...00) & SOCKS5 -> WebSocket Secure (wss://kws*.web.telegram.org/apiws)
 * bridge implementing the Flowseal tg-ws-proxy protocol.
 */
public class NovagramTgWsProxy {

    public static final String MTPROTO_SECRET = "dd00000000000000000000000000000000";

    /**
     * Public Cloudflare proxy domains (same default pool as Flowseal tg-ws-proxy).
     * Every kws{dc}.<domain> is proxied by Cloudflare to the matching Telegram DC and works
     * when direct TCP/SNI to that DC edge is blocked by DPI.
     */
    private static final String[] DEFAULT_CF_DOMAINS = {
        "pclead.co.uk",
        "offshor.co.uk",
        "cakeisalie.co.uk",
        "noskomnadzor.co.uk",
        "lovetrue.co.uk",
        "sorokdva.co.uk",
        "pyatdesyatdva.co.uk",
        "kartoshka.co.uk",
        "sorokodin.co.uk",
        "pyatdesyatodin.co.uk",
        "notelega.co.uk",
        "ebally.co.uk",
        "nebally.co.uk",
        "havegreatday.co.uk",
        "pomogite.co.uk",
        "fixtelega.co.uk",
        "sadnews.co.uk",
        "onedaychamp.co.uk",
        "stopblocking.co.uk",
        "nothingthere.co.uk"
    };
    private static final int MAX_LOG_LINES = 120;
    private static final java.util.LinkedList<String> logLines = new java.util.LinkedList<>();
    private static final java.util.concurrent.ConcurrentHashMap<Integer, String> lastGoodHostByDc = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.ConcurrentHashMap<Integer, String> lastGoodCfDomainByDc = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.ConcurrentHashMap<String, Long> cfDomainFailedUntil = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.ConcurrentHashMap<String, Long> wsHostFailedUntil = new java.util.concurrent.ConcurrentHashMap<>();
    private static final long CF_DOMAIN_FAILURE_COOLDOWN_MS = 30_000L;
    /** Direct/worker/custom hosts are skipped for this long after a failed WebSocket connect. */
    private static final long DIRECT_HOST_FAILURE_COOLDOWN_MS = 20_000L;
    private static final int DIRECT_CONNECT_TIMEOUT_MS = 7000;
    private static final int CF_CONNECT_TIMEOUT_MS = 5000;
    private static final int TCP_RELAY_CONNECT_TIMEOUT_MS = 8000;
    private static final long WS_PING_INTERVAL_MS = 20_000L;
    private static final long WS_IDLE_TIMEOUT_MS = 90_000L;
    private static final long ALL_HOSTS_PROBE_INTERVAL_MS = 5_000L;
    private static final int MAX_BUFFERED_PACKET_BYTES = 2 * 1024 * 1024;
    private static final AtomicLong lastAllHostsProbeAtMs = new AtomicLong(0L);

    private static volatile NovagramTgWsProxy instance;

    private volatile boolean running = false;
    private ServerSocket serverSocket;
    private Thread acceptThread;
    private volatile ThreadPoolExecutor clientExecutor;
    private volatile ScheduledExecutorService watchdogExecutor;
    private volatile int activePort = 1080;
    private final Set<Socket> clientSockets = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final Set<WebSocket> webSockets = Collections.newSetFromMap(new ConcurrentHashMap<>());
    private final Object metricsLock = new Object();

    // Lightweight metrics updated from connection threads (atomics only, no locks).
    private final AtomicInteger activeConnections = new AtomicInteger();
    private final AtomicInteger peakConnections = new AtomicInteger();
    private final AtomicLong totalAccepted = new AtomicLong();
    private final AtomicLong totalSuccess = new AtomicLong();
    private final AtomicLong totalFailed = new AtomicLong();
    private final AtomicLong bytesUp = new AtomicLong();
    private final AtomicLong bytesDown = new AtomicLong();
    private volatile long startedAtElapsedMs = 0L;
    private volatile long lastSuccessAtMs = 0L;
    private volatile long lastErrorAtMs = 0L;
    private volatile long lastPingMs = -1L;
    private volatile int lastDc = 0;
    private volatile String lastError = "";
    private volatile String lastHost = "";
    private volatile String lastPath = "";

    private NovagramTgWsProxy() {
    }

    public static NovagramTgWsProxy getInstance() {
        if (instance == null) {
            synchronized (NovagramTgWsProxy.class) {
                if (instance == null) {
                    instance = new NovagramTgWsProxy();
                }
            }
        }
        return instance;
    }

    private static final ThreadLocal<java.text.SimpleDateFormat> LOG_DF =
            ThreadLocal.withInitial(() -> new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.US));

    public static void log(String msg) {
        String ts = LOG_DF.get().format(new java.util.Date());
        String line = ts + " " + msg;
        synchronized (logLines) {
            logLines.addLast(line);
            while (logLines.size() > MAX_LOG_LINES) {
                logLines.removeFirst();
            }
        }
        FileLog.d("TgWs: " + msg);
    }

    public static String getLogsText() {
        synchronized (logLines) {
            if (logLines.isEmpty()) {
                return "Лог пуст.";
            }
            StringBuilder sb = new StringBuilder();
            for (String s : logLines) {
                if (sb.length() > 0) sb.append('\n');
                sb.append(s);
            }
            return sb.toString();
        }
    }

    public static void clearLogs() {
        synchronized (logLines) {
            logLines.clear();
        }
    }

    public interface TestCallback {
        void onResult(boolean ok, String message);
    }

    public static void testDomain(String domain, TestCallback callback) {
        final String host = sanitizeHost(domain);
        if (host.isEmpty()) {
            if (callback != null) callback.onResult(false, "Укажите домен");
            return;
        }
        Thread t = new Thread(() -> {
            long start = android.os.SystemClock.elapsedRealtime();
            boolean ok = false;
            String msg;
            try (Socket tcp = new Socket()) {
                tcp.connect(new InetSocketAddress(host, 443), 4500);
                tcp.setSoTimeout(4500);
                try (SSLSocket ssl = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(tcp, host, 443, true)) {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                        SSLParameters params = ssl.getSSLParameters();
                        params.setServerNames(java.util.Collections.singletonList(new SNIHostName(host)));
                        params.setEndpointIdentificationAlgorithm("HTTPS");
                        ssl.setSSLParameters(params);
                    }
                    ssl.setSoTimeout(4500);
                    ssl.startHandshake();
                    byte[] keyBytes = new byte[16];
                    new java.security.SecureRandom().nextBytes(keyBytes);
                    String wsKey = android.util.Base64.encodeToString(keyBytes, android.util.Base64.NO_WRAP);
                    String req = "GET /apiws?dc=2 HTTP/1.1\r\n"
                            + "Host: " + host + "\r\n"
                            + "Upgrade: websocket\r\n"
                            + "Connection: Upgrade\r\n"
                            + "Sec-WebSocket-Key: " + wsKey + "\r\n"
                            + "Sec-WebSocket-Version: 13\r\n\r\n";
                    OutputStream out = ssl.getOutputStream();
                    out.write(req.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                    out.flush();
                    StringBuilder sb = new StringBuilder();
                    InputStream in = ssl.getInputStream();
                    while (sb.length() < 4096) {
                        int c = in.read();
                        if (c == -1) break;
                        sb.append((char) c);
                        if (sb.length() >= 4 && sb.charAt(sb.length() - 4) == '\r' && sb.charAt(sb.length() - 3) == '\n'
                                && sb.charAt(sb.length() - 2) == '\r' && sb.charAt(sb.length() - 1) == '\n') {
                            break;
                        }
                    }
                    String resp = sb.toString();
                    if (resp.startsWith("HTTP/1.1 101")) {
                        ok = true;
                        msg = "OK (" + (android.os.SystemClock.elapsedRealtime() - start) + " мс)";
                    } else {
                        msg = "Ответ не 101 WebSocket";
                    }
                }
            } catch (Exception e) {
                msg = e.getMessage() != null ? e.getMessage() : "Таймаут подключения";
            }
            final boolean resultOk = ok;
            final String resultMsg = msg;
            AndroidUtilities.runOnUIThread(() -> {
                if (callback != null) callback.onResult(resultOk, resultMsg);
            });
        }, "TgWsTest");
        t.setDaemon(true);
        t.start();
    }

    public synchronized boolean isRunning() {
        return running && serverSocket != null && !serverSocket.isClosed();
    }

    public int getActivePort() {
        return activePort;
    }

    /** Immutable snapshot of proxy health/statistics for the settings screen. */
    public static final class MetricsSnapshot {
        public final boolean running;
        public final int port;
        public final int activeConnections;
        public final int peakConnections;
        public final long totalAccepted;
        public final long totalSuccess;
        public final long totalFailed;
        public final String lastError;
        public final long lastErrorAtMs;
        public final String lastHost;
        public final String lastPath;
        public final int lastDc;
        public final long lastPingMs;
        public final long bytesUp;
        public final long bytesDown;
        public final long uptimeMs;
        public final long lastSuccessAtMs;

        MetricsSnapshot(boolean running, int port, int activeConnections, int peakConnections,
                        long totalAccepted, long totalSuccess, long totalFailed,
                        String lastError, long lastErrorAtMs, String lastHost, String lastPath,
                        int lastDc, long lastPingMs, long bytesUp, long bytesDown,
                        long uptimeMs, long lastSuccessAtMs) {
            this.running = running;
            this.port = port;
            this.activeConnections = activeConnections;
            this.peakConnections = peakConnections;
            this.totalAccepted = totalAccepted;
            this.totalSuccess = totalSuccess;
            this.totalFailed = totalFailed;
            this.lastError = lastError != null ? lastError : "";
            this.lastErrorAtMs = lastErrorAtMs;
            this.lastHost = lastHost != null ? lastHost : "";
            this.lastPath = lastPath != null ? lastPath : "";
            this.lastDc = lastDc;
            this.lastPingMs = lastPingMs;
            this.bytesUp = bytesUp;
            this.bytesDown = bytesDown;
            this.uptimeMs = uptimeMs;
            this.lastSuccessAtMs = lastSuccessAtMs;
        }
    }

    public MetricsSnapshot getMetricsSnapshot() {
        long uptime;
        long started = startedAtElapsedMs;
        uptime = started > 0L
                ? Math.max(0L, android.os.SystemClock.elapsedRealtime() - started)
                : 0L;
        int active = Math.max(0, activeConnections.get());
        int peak = Math.max(active, peakConnections.get());
        long accepted = totalAccepted.get();
        long success = totalSuccess.get();
        long failed = totalFailed.get();
        long up = bytesUp.get();
        long down = bytesDown.get();
        String error;
        long errorAt;
        String host;
        String path;
        int dc;
        long ping;
        long successAt;
        synchronized (metricsLock) {
            error = lastError;
            errorAt = lastErrorAtMs;
            host = lastHost;
            path = lastPath;
            dc = lastDc;
            ping = lastPingMs;
            successAt = lastSuccessAtMs;
        }
        return new MetricsSnapshot(
                isRunning(),
                activePort,
                active,
                peak,
                accepted,
                success,
                failed,
                error,
                errorAt,
                host,
                path,
                dc,
                ping,
                up,
                down,
                uptime,
                successAt);
    }

    private void updatePeakConnections(int active) {
        int peak = peakConnections.get();
        while (active > peak && !peakConnections.compareAndSet(peak, active)) {
            peak = peakConnections.get();
        }
    }

    private void recordSuccess(int dc, String host, String path, long pingMs) {
        totalSuccess.incrementAndGet();
        synchronized (metricsLock) {
            lastDc = dc;
            lastHost = host != null ? host : "";
            lastPath = path != null ? path : "";
            lastPingMs = pingMs;
            lastSuccessAtMs = System.currentTimeMillis();
        }
    }

    private void recordFailure(String message) {
        totalFailed.incrementAndGet();
        String msg = message != null && !message.isEmpty() ? message : "unknown error";
        if (msg.length() > 240) {
            msg = msg.substring(0, 240) + "…";
        }
        synchronized (metricsLock) {
            lastError = msg;
            lastErrorAtMs = System.currentTimeMillis();
        }
    }

    private static String hostKey(String host) {
        return sanitizeHost(host).toLowerCase(java.util.Locale.US);
    }

    private static void pruneExpiredCooldowns(Map<String, Long> map, long now) {
        for (Map.Entry<String, Long> entry : map.entrySet()) {
            Long until = entry.getValue();
            if (until != null && until <= now) {
                map.remove(entry.getKey(), until);
            }
        }
    }

    public synchronized void start() {
        int desiredPort = (NovagramConfig.tgWsProxyPort > 0 && NovagramConfig.tgWsProxyPort <= 65535)
                ? NovagramConfig.tgWsProxyPort : 1080;
        if (isRunning()) {
            if (activePort == desiredPort) {
                return;
            }
            stop();
        }
        activePort = desiredPort;
        try {
            ServerSocket ss = new ServerSocket();
            ss.setReuseAddress(true);
            ss.bind(new InetSocketAddress(InetAddress.getByAddress(new byte[]{127, 0, 0, 1}), activePort), 64);
            serverSocket = ss;
            running = true;
            startedAtElapsedMs = android.os.SystemClock.elapsedRealtime();
            peakConnections.set(Math.max(0, activeConnections.get()));
            wsHostFailedUntil.clear();
            cfDomainFailedUntil.clear();
            lastAllHostsProbeAtMs.set(0L);
            clientExecutor = new ThreadPoolExecutor(0, 64, 60L, TimeUnit.SECONDS,
                    new SynchronousQueue<>(), r -> {
                        Thread t = new Thread(r, "NovagramTgWsClient");
                        t.setDaemon(true);
                        return t;
                    });
            clientExecutor.allowCoreThreadTimeOut(true);
            watchdogExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "NovagramTgWsWatchdog");
                t.setDaemon(true);
                return t;
            });
            acceptThread = new Thread(() -> acceptLoop(ss), "NovagramTgWsAccept");
            acceptThread.setDaemon(true);
            acceptThread.start();
            log("started on 127.0.0.1:" + activePort);
        } catch (Exception e) {
            log("start failed: " + e.getMessage());
            FileLog.e("NovagramTgWsProxy start failed", e);
            stop();
        }
    }

    public synchronized void stop() {
        running = false;
        startedAtElapsedMs = 0L;
        if (serverSocket != null) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
            }
            serverSocket = null;
        }
        for (WebSocket ws : webSockets) {
            closeWebSocket(ws);
        }
        webSockets.clear();
        for (Socket socket : clientSockets) {
            closeQuietly(socket);
        }
        clientSockets.clear();
        ScheduledExecutorService watchdog = watchdogExecutor;
        watchdogExecutor = null;
        if (watchdog != null) {
            watchdog.shutdownNow();
        }
        ThreadPoolExecutor executor = clientExecutor;
        clientExecutor = null;
        if (executor != null) {
            executor.shutdownNow();
        }
    }

    private static void closeQuietly(Socket socket) {
        if (socket == null) return;
        try {
            socket.close();
        } catch (IOException ignored) {
        }
    }

    /** Disconnects a WebSocket and closes its underlying socket immediately so reader/writer threads exit. */
    private static void closeWebSocket(WebSocket ws) {
        if (ws == null) return;
        try {
            ws.disconnect();
        } catch (Throwable ignored) {
        }
        try {
            closeQuietly(ws.getSocket());
        } catch (Throwable ignored) {
        }
    }

    private static final String PREF_STOPPED_FOR_BG = "tg_ws_stopped_bg";
    private static volatile boolean stoppedForBackground = false;

    /** Returns true once if stopForBackground() turned off the local bridge. */
    public static boolean consumeStoppedForBackground() {
        android.content.SharedPreferences prefs = MessagesController.getGlobalMainSettings();
        boolean was = stoppedForBackground || prefs.getBoolean(PREF_STOPPED_FOR_BG, false);
        stoppedForBackground = false;
        if (was) {
            prefs.edit().remove(PREF_STOPPED_FOR_BG).apply();
        }
        return was;
    }

    /** Stops the local bridge in background and turns the Telegram proxy off so it does not retry a dead port. */
    public static void stopForBackground() {
        if (!NovagramConfig.tgWsProxyEnabled) {
            return;
        }
        try {
            NovagramOfflinePreloader.getInstance().cancelBackgroundPreloads();
        } catch (Throwable ignored) {
        }
        SharedConfig.ProxyInfo current = SharedConfig.currentProxy;
        boolean usingLocal = isLocalProxy(current);
        getInstance().stop();
        if (usingLocal && SharedConfig.isProxyEnabled()) {
            stoppedForBackground = true;
            MessagesController.getGlobalMainSettings().edit()
                    .putBoolean(PREF_STOPPED_FOR_BG, true)
                    .putBoolean("proxy_enabled", false)
                    .apply();
            ConnectionsManager.setProxySettings(false, null);
            NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged);
        } else {
            stoppedForBackground = false;
            MessagesController.getGlobalMainSettings().edit().remove(PREF_STOPPED_FOR_BG).apply();
        }
    }

    public synchronized void restart() {
        stop();
        if (NovagramConfig.tgWsProxyEnabled) {
            start();
        }
    }

    private static final AtomicBoolean autoCheckInProgress = new AtomicBoolean(false);

    /**
     * Before login, if general internet is reachable but Telegram DC IPs are unreachable,
     * automatically enable and apply the local tg-ws-proxy bridge.
     */
    public static void autoEnableIfBlockedBeforeLogin() {
        if (NovagramConfig.tgWsProxyEnabled || SharedConfig.isProxyEnabled()) {
            return;
        }
        for (int a = 0; a < org.telegram.messenger.UserConfig.MAX_ACCOUNT_COUNT; a++) {
            if (org.telegram.messenger.UserConfig.getInstance(a).isClientActivated()) {
                return;
            }
        }
        if (!autoCheckInProgress.compareAndSet(false, true)) {
            return;
        }
        Thread t = new Thread(() -> {
            try {
                boolean hasInternet = canConnect("1.1.1.1", 443, 2000) || canConnect("8.8.8.8", 53, 2000);
                if (!hasInternet) {
                    return;
                }
                boolean tgReachable = canConnect("149.154.167.50", 443, 2500) || canConnect("149.154.175.50", 443, 2500);
                if (tgReachable) {
                    return;
                }
                org.telegram.messenger.AndroidUtilities.runOnUIThread(() -> {
                    if (!NovagramConfig.tgWsProxyEnabled && !SharedConfig.isProxyEnabled()) {
                        NovagramConfig.setTgWsProxyEnabled(true);
                        applyProxyToTelegram(true);
                        log("auto-enabled before login (Telegram DCs unreachable)");
                    }
                });
            } finally {
                autoCheckInProgress.set(false);
            }
        }, "NovagramTgWsAutoCheck");
        t.setDaemon(true);
        t.start();
    }

    private static boolean canConnect(String host, int port, int timeoutMs) {
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(host, port), timeoutMs);
            return true;
        } catch (Exception ignored) {
            return false;
        }
    }

    public static boolean isLocalProxy(SharedConfig.ProxyInfo info) {
        if (info == null) {
            return false;
        }
        int port = NovagramConfig.tgWsProxyPort > 0 ? NovagramConfig.tgWsProxyPort : 1080;
        return "127.0.0.1".equals(info.settings.getAddress())
                && info.settings.getPort() == port
                && MTPROTO_SECRET.equalsIgnoreCase(info.settings.getSecret());
    }

    public static boolean applyProxyToTelegram(boolean enable) {
        stoppedForBackground = false;
        int port = NovagramConfig.tgWsProxyPort > 0 ? NovagramConfig.tgWsProxyPort : 1080;
        if (enable) {
            getInstance().start();
            if (!getInstance().isRunning()) {
                return false;
            }
            SharedConfig.loadProxyList();
            SharedConfig.ProxyInfo info = null;
            for (int i = 0; i < SharedConfig.proxyList.size(); i++) {
                SharedConfig.ProxyInfo p = SharedConfig.proxyList.get(i);
                if (p != null && "127.0.0.1".equals(p.settings.getAddress())
                        && p.settings.getPort() == port
                        && MTPROTO_SECRET.equalsIgnoreCase(p.settings.getSecret())) {
                    info = p;
                    break;
                }
            }
            if (info == null) {
                info = SharedConfig.addProxy(new SharedConfig.ProxyInfo("127.0.0.1", port, "", "", MTPROTO_SECRET));
            }
            for (int i = SharedConfig.proxyList.size() - 1; i >= 0; i--) {
                SharedConfig.ProxyInfo p = SharedConfig.proxyList.get(i);
                if (p != null && p != info
                        && "127.0.0.1".equals(p.settings.getAddress())
                        && MTPROTO_SECRET.equalsIgnoreCase(p.settings.getSecret())
                        && p.settings.getPort() != port) {
                    SharedConfig.proxyList.remove(i);
                }
            }
            info.pinned = true;
            SharedConfig.currentProxy = info;
            android.content.SharedPreferences.Editor editor = MessagesController.getGlobalMainSettings().edit();
            info.settings.toSharedPreferences(editor);
            editor.putBoolean("proxy_enabled", true).commit();
            SharedConfig.saveProxyList();
            ConnectionsManager.setProxySettings(true, info.settings);
        } else {
            getInstance().stop();
            if (isLocalProxy(SharedConfig.currentProxy)) {
                MessagesController.getGlobalMainSettings().edit().putBoolean("proxy_enabled", false).commit();
                ConnectionsManager.setProxySettings(false, null);
            }
        }
        NotificationCenter.getGlobalInstance().postNotificationName(NotificationCenter.proxySettingsChanged);
        return !enable || getInstance().isRunning();
    }

    private void acceptLoop(ServerSocket ss) {
        while (running && ss == serverSocket) {
            try {
                Socket client = ss.accept();
                if (!running || ss != serverSocket) {
                    closeQuietly(client);
                    break;
                }
                totalAccepted.incrementAndGet();
                clientSockets.add(client);
                ThreadPoolExecutor exec = clientExecutor;
                if (exec != null && !exec.isShutdown()) {
                    try {
                        exec.execute(() -> handleClient(client));
                    } catch (RejectedExecutionException e) {
                        recordFailure("connection pool busy");
                        clientSockets.remove(client);
                        closeQuietly(client);
                    }
                } else {
                    clientSockets.remove(client);
                    closeQuietly(client);
                }
            } catch (IOException e) {
                if (running && ss == serverSocket) {
                    FileLog.e(e);
                }
                break;
            }
        }
    }

    private static final int PROTO_ABRIDGED = 0xefefefef;
    private static final int PROTO_INTERMEDIATE = 0xeeeeeeee;
    private static final int PROTO_PADDED_INTERMEDIATE = 0xdddddddd;

    /**
     * Telegram's /apiws endpoint expects one WebSocket binary message to contain one complete
     * MTProto transport packet. A local TCP stream is a byte stream, so read chunks may contain
     * several packets or only part of a packet; forward them as separate completed packets.
     */
    private static final class MsgSplitter {
        private final int proto;
        private byte[] buf = new byte[65536];
        private int len = 0;
        private boolean disabled = false;

        MsgSplitter(int proto) {
            this.proto = proto;
            this.disabled = proto != PROTO_ABRIDGED
                    && proto != PROTO_INTERMEDIATE
                    && proto != PROTO_PADDED_INTERMEDIATE;
        }

        private boolean append(byte[] data) {
            if ((long) len + data.length > MAX_BUFFERED_PACKET_BYTES) {
                return false;
            }
            if (len + data.length > buf.length) {
                int next = Math.min(MAX_BUFFERED_PACKET_BYTES, Math.max(buf.length * 2, len + data.length));
                buf = Arrays.copyOf(buf, next);
            }
            System.arraycopy(data, 0, buf, len, data.length);
            len += data.length;
            return true;
        }

        private int nextPacketLen(int off, int avail) {
            if (proto == PROTO_ABRIDGED) {
                if (avail < 1) return -1;
                int first = buf[off] & 0xFF;
                int payloadLen;
                int headerLen;
                if (first == 0x7F || first == 0xFF) {
                    if (avail < 4) return -1;
                    int l = (buf[off + 1] & 0xFF)
                            | ((buf[off + 2] & 0xFF) << 8)
                            | ((buf[off + 3] & 0xFF) << 16);
                    payloadLen = l * 4;
                    headerLen = 4;
                } else {
                    payloadLen = (first & 0x7F) * 4;
                    headerLen = 1;
                }
                if (payloadLen <= 0) return 0;
                long total = (long) headerLen + payloadLen;
                if (total > MAX_BUFFERED_PACKET_BYTES) return 0;
                return avail < total ? -1 : (int) total;
            } else if (proto == PROTO_INTERMEDIATE || proto == PROTO_PADDED_INTERMEDIATE) {
                if (avail < 4) return -1;
                int l = (buf[off] & 0xFF)
                        | ((buf[off + 1] & 0xFF) << 8)
                        | ((buf[off + 2] & 0xFF) << 16)
                        | ((buf[off + 3] & 0xFF) << 24);
                int payloadLen = l & 0x7FFFFFFF;
                if (payloadLen <= 0) return 0;
                long total = 4L + payloadLen;
                if (total > MAX_BUFFERED_PACKET_BYTES) return 0;
                return avail < total ? -1 : (int) total;
            }
            return 0;
        }

        ArrayList<byte[]> split(byte[] data) {
            ArrayList<byte[]> parts = new ArrayList<>();
            if (data == null || data.length == 0) return parts;
            if (disabled) {
                parts.add(data);
                return parts;
            }
            if (!append(data)) {
                if (len > 0) {
                    parts.add(Arrays.copyOf(buf, len));
                    len = 0;
                }
                parts.add(data);
                disabled = true;
                return parts;
            }
            int offset = 0;
            while (offset < len) {
                int avail = len - offset;
                int packetLen = nextPacketLen(offset, avail);
                if (packetLen == -1) break;
                if (packetLen == 0) {
                    parts.add(Arrays.copyOfRange(buf, offset, len));
                    offset = len;
                    disabled = true;
                    break;
                }
                parts.add(Arrays.copyOfRange(buf, offset, offset + packetLen));
                offset += packetLen;
            }
            if (offset > 0) {
                if (offset < len) {
                    System.arraycopy(buf, offset, buf, 0, len - offset);
                }
                len -= offset;
            }
            return parts;
        }

        ArrayList<byte[]> flush() {
            ArrayList<byte[]> parts = new ArrayList<>();
            if (len > 0) {
                parts.add(Arrays.copyOfRange(buf, 0, len));
                len = 0;
            }
            return parts;
        }
    }

    private static final class MtprotoBridge {
        final Cipher cliDec;
        final Cipher cliEnc;
        final Cipher wsEnc;
        final Cipher wsDec;
        final byte[] wsInit;
        final int dc;
        final boolean isMedia;
        final MsgSplitter splitter;

        MtprotoBridge(Cipher cliDec, Cipher cliEnc, Cipher wsEnc, Cipher wsDec,
                      byte[] wsInit, int dc, boolean isMedia, int protoTag) {
            this.cliDec = cliDec;
            this.cliEnc = cliEnc;
            this.wsEnc = wsEnc;
            this.wsDec = wsDec;
            this.wsInit = wsInit;
            this.dc = dc;
            this.isMedia = isMedia;
            this.splitter = new MsgSplitter(protoTag);
        }

        List<byte[]> clientToServer(byte[] data) {
            ArrayList<byte[]> out = new ArrayList<>();
            if (data == null || data.length == 0) return out;
            byte[] plain = cliDec.update(data);
            if (plain == null || plain.length == 0) return out;
            for (byte[] packet : splitter.split(plain)) {
                byte[] encrypted = wsEnc.update(packet);
                if (encrypted != null && encrypted.length > 0) {
                    out.add(encrypted);
                }
            }
            return out;
        }

        ArrayList<byte[]> flushClient() {
            ArrayList<byte[]> out = new ArrayList<>();
            for (byte[] packet : splitter.flush()) {
                byte[] encrypted = wsEnc.update(packet);
                if (encrypted != null && encrypted.length > 0) {
                    out.add(encrypted);
                }
            }
            return out;
        }

        byte[] serverToClient(byte[] data) {
            if (data == null || data.length == 0) return data;
            byte[] plain = wsDec.update(data);
            return cliEnc.update(plain);
        }
    }

    private static byte[] generateRelayInit(int protoTag, int rawDc) {
        java.security.SecureRandom rng = new java.security.SecureRandom();
        byte[] rnd = new byte[64];
        while (true) {
            rng.nextBytes(rnd);
            int b0 = rnd[0] & 0xFF;
            if (b0 == 0xEF) continue;
            int start = ((rnd[0] & 0xFF) << 24) | ((rnd[1] & 0xFF) << 16)
                    | ((rnd[2] & 0xFF) << 8) | (rnd[3] & 0xFF);
            if (start == 0x48454144 // HEAD
                    || start == 0x504F5354 // POST
                    || start == 0x47455420 // GET 
                    || start == 0xEEEEEEEE
                    || start == 0xDDDDDDDD
                    || start == 0x16030102
                    || start == 0x4F505449) { // OPTI
                continue;
            }
            if (rnd[4] == 0 && rnd[5] == 0 && rnd[6] == 0 && rnd[7] == 0) continue;
            break;
        }
        try {
            Cipher enc = Cipher.getInstance("AES/CTR/NoPadding");
            enc.init(Cipher.ENCRYPT_MODE,
                    new SecretKeySpec(Arrays.copyOfRange(rnd, 8, 40), "AES"),
                    new IvParameterSpec(Arrays.copyOfRange(rnd, 40, 56)));
            byte[] encryptedFull = enc.update(rnd);
            byte[] tailPlain = new byte[8];
            tailPlain[0] = (byte) (protoTag & 0xFF);
            tailPlain[1] = (byte) ((protoTag >> 8) & 0xFF);
            tailPlain[2] = (byte) ((protoTag >> 16) & 0xFF);
            tailPlain[3] = (byte) ((protoTag >> 24) & 0xFF);
            tailPlain[4] = (byte) (rawDc & 0xFF);
            tailPlain[5] = (byte) ((rawDc >> 8) & 0xFF);
            tailPlain[6] = 0;
            tailPlain[7] = 0;
            byte[] result = Arrays.copyOf(rnd, 64);
            for (int i = 0; i < 8; i++) {
                byte keystream = (byte) (encryptedFull[56 + i] ^ rnd[56 + i]);
                result[56 + i] = (byte) (tailPlain[i] ^ keystream);
            }
            return result;
        } catch (Exception e) {
            return rnd;
        }
    }

    private static MtprotoBridge setupMtprotoBridge(byte[] init) {
        if (init == null || init.length < 64) return null;
        try {
            byte[] secret = new byte[16];
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            sha.update(init, 8, 32);
            sha.update(secret, 0, 16);
            byte[] cliDecKey = sha.digest();

            byte[] cliDecIv = Arrays.copyOfRange(init, 40, 56);
            Cipher probe = Cipher.getInstance("AES/CTR/NoPadding");
            probe.init(Cipher.DECRYPT_MODE, new SecretKeySpec(cliDecKey, "AES"), new IvParameterSpec(cliDecIv));
            byte[] dec64 = probe.update(init, 0, 64);
            int[] dcAndMedia = parseDec64Dc(dec64);
            int dc = dcAndMedia[0];
            if (dc <= 0) return null;
            int protoTag = ByteBuffer.wrap(dec64, 56, 4).order(ByteOrder.LITTLE_ENDIAN).getInt();

            byte[] rev48 = new byte[48];
            for (int i = 0; i < 48; i++) {
                rev48[i] = init[55 - i];
            }
            sha.reset();
            sha.update(rev48, 0, 32);
            sha.update(secret, 0, 16);
            byte[] cliEncKey = sha.digest();
            byte[] cliEncIv = Arrays.copyOfRange(rev48, 32, 48);

            Cipher cliDec = Cipher.getInstance("AES/CTR/NoPadding");
            cliDec.init(Cipher.DECRYPT_MODE, new SecretKeySpec(cliDecKey, "AES"), new IvParameterSpec(cliDecIv));
            cliDec.update(init, 0, 64);

            Cipher cliEnc = Cipher.getInstance("AES/CTR/NoPadding");
            cliEnc.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(cliEncKey, "AES"), new IvParameterSpec(cliEncIv));

            // Build a fresh standard-obfuscation init for the Telegram WS endpoint, like Flowseal
            // tg-ws-proxy does, and derive the relay ciphers from it rather than reusing the
            // client's proxy-secret init bytes.
            int rawDc = dcAndMedia[1] == 1 ? -dc : dc;
            byte[] wsInit = generateRelayInit(protoTag, rawDc);
            byte[] relayRev = new byte[48];
            for (int i = 0; i < 48; i++) {
                relayRev[i] = wsInit[55 - i];
            }
            Cipher wsEnc = Cipher.getInstance("AES/CTR/NoPadding");
            wsEnc.init(Cipher.ENCRYPT_MODE,
                    new SecretKeySpec(Arrays.copyOfRange(wsInit, 8, 40), "AES"),
                    new IvParameterSpec(Arrays.copyOfRange(wsInit, 40, 56)));
            wsEnc.update(new byte[64]);
            Cipher wsDec = Cipher.getInstance("AES/CTR/NoPadding");
            wsDec.init(Cipher.DECRYPT_MODE,
                    new SecretKeySpec(Arrays.copyOfRange(relayRev, 0, 32), "AES"),
                    new IvParameterSpec(Arrays.copyOfRange(relayRev, 32, 48)));

            return new MtprotoBridge(cliDec, cliEnc, wsEnc, wsDec, wsInit, dc, dcAndMedia[1] == 1, protoTag);
        } catch (Exception e) {
            return null;
        }
    }

    private void handleClient(Socket client) {
        int active = activeConnections.incrementAndGet();
        updatePeakConnections(active);
        try {
            handleClientInternal(client);
        } finally {
            activeConnections.decrementAndGet();
            clientSockets.remove(client);
            try {
                client.close();
            } catch (IOException ignored) {
            }
        }
    }

    private void handleClientInternal(Socket client) {
        try {
            client.setTcpNoDelay(true);
            client.setSoTimeout(30000);
            InputStream in = client.getInputStream();
            OutputStream out = client.getOutputStream();

            int b0 = in.read();
            if (b0 == -1) {
                client.close();
                return;
            }

            String destHost = null;
            int destPort = 0;
            byte[] init;

            if (b0 == 0x05) {
                // 1. SOCKS5 greeting
                int nMethods = in.read();
                if (nMethods <= 0) {
                    client.close();
                    return;
                }
                byte[] methods = readExact(in, nMethods);
                if (methods == null) {
                    client.close();
                    return;
                }
                out.write(new byte[]{0x05, 0x00});
                out.flush();

                // 2. SOCKS5 CONNECT request
                byte[] reqHead = readExact(in, 4);
                if (reqHead == null || reqHead[0] != 0x05 || reqHead[1] != 0x01) {
                    out.write(new byte[]{0x05, 0x07, 0x00, 0x01, 0, 0, 0, 0, 0, 0});
                    client.close();
                    return;
                }
                int atyp = reqHead[3] & 0xFF;
                if (atyp == 0x01) {
                    byte[] addr = readExact(in, 4);
                    if (addr == null) { client.close(); return; }
                    destHost = (addr[0] & 0xFF) + "." + (addr[1] & 0xFF) + "." + (addr[2] & 0xFF) + "." + (addr[3] & 0xFF);
                } else if (atyp == 0x03) {
                    int len = in.read();
                    if (len <= 0) { client.close(); return; }
                    byte[] hostBytes = readExact(in, len);
                    if (hostBytes == null) { client.close(); return; }
                    destHost = new String(hostBytes);
                } else if (atyp == 0x04) {
                    byte[] addr = readExact(in, 16);
                    if (addr == null) { client.close(); return; }
                    destHost = InetAddress.getByAddress(addr).getHostAddress();
                } else {
                    client.close();
                    return;
                }
                byte[] portBytes = readExact(in, 2);
                if (portBytes == null) { client.close(); return; }
                destPort = ((portBytes[0] & 0xFF) << 8) | (portBytes[1] & 0xFF);

                // Reply SOCKS5 success; keep read timeout while awaiting MTProto/TLS init bytes.
                out.write(new byte[]{0x05, 0x00, 0x00, 0x01, 0, 0, 0, 0, 0, 0});
                out.flush();

                init = readExact(in, 64);
                if (init == null) {
                    client.close();
                    return;
                }
                client.setSoTimeout(0);
            } else {
                // Direct MTProto proxy handshake (secret dd00000000000000000000000000000000)
                byte[] rest = readExact(in, 63);
                if (rest == null) {
                    client.close();
                    return;
                }
                client.setSoTimeout(0);
                init = new byte[64];
                init[0] = (byte) b0;
                System.arraycopy(rest, 0, init, 1, 63);
            }

            MtprotoBridge bridge = setupMtprotoBridge(init);
            if (bridge != null) {
                relayOverWebSocket(client, in, out, bridge.dc, bridge.isMedia, bridge.wsInit, bridge);
                return;
            }

            int[] dcAndMedia = extractDcFromInit(init);
            int dc = dcAndMedia[0];
            boolean isMedia = dcAndMedia[1] == 1;
            if (dc == 0) {
                dc = guessDcFromIp(destHost);
            }

            if (dc <= 0) {
                if (destHost != null && destPort > 0) {
                    relayDirectTcp(client, in, out, destHost, destPort, init);
                } else {
                    client.close();
                }
                return;
            }

            relayOverWebSocket(client, in, out, dc, isMedia, init, null);
        } catch (Exception e) {
            try {
                client.close();
            } catch (IOException ignored) {
            }
        }
    }

    private static int[] parseDec64Dc(byte[] dec) {
        if (dec == null || dec.length < 64) return new int[]{0, 0};
        int tag = ByteBuffer.wrap(dec, 56, 4).order(ByteOrder.LITTLE_ENDIAN).getInt();
        if (tag == 0xefefefef || tag == 0xeeeeeeee || tag == 0xdddddddd) {
            short rawDc = ByteBuffer.wrap(dec, 60, 2).order(ByteOrder.LITTLE_ENDIAN).getShort();
            int dc = Math.abs((int) rawDc);
            if (dc >= 1 && dc <= 5 || dc == 203) {
                return new int[]{dc, rawDc < 0 ? 1 : 0};
            }
        }
        return new int[]{0, 0};
    }

    private static int[] extractDcFromInit(byte[] init) {
        try {
            byte[] key = new byte[32];
            byte[] iv = new byte[16];
            System.arraycopy(init, 8, key, 0, 32);
            System.arraycopy(init, 40, iv, 0, 16);
            Cipher cipher = Cipher.getInstance("AES/CTR/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new IvParameterSpec(iv));
            return parseDec64Dc(cipher.doFinal(init));
        } catch (Exception ignored) {
        }
        return new int[]{0, 0};
    }

    private static String defaultDcIpForDc(int dc) {
        switch (dc) {
            case 1: return "149.154.175.50";
            case 2: return "149.154.167.51";
            case 3: return "149.154.175.100";
            case 4: return "149.154.167.91";
            case 5: return "149.154.171.5";
            case 203: return "91.105.192.100";
            default: return "";
        }
    }

    private static String sanitizeHost(String host) {
        if (host == null) return "";
        return host.trim().replace("\r", "").replace("\n", "");
    }

    private static int guessDcFromIp(String ip) {
        if (ip == null) return 0;
        if (ip.startsWith("149.154.175.5") || ip.startsWith("149.154.175.10") || ip.startsWith("149.154.175.20")) return 1;
        if (ip.startsWith("149.154.167.5") || ip.startsWith("149.154.167.22")) return 2;
        if (ip.startsWith("149.154.175.100")) return 3;
        if (ip.startsWith("149.154.167.9") || ip.startsWith("149.154.165.")) return 4;
        if (ip.startsWith("91.108.56.")) return 5;
        return 0;
    }

    private static boolean isTelegramDcIp(String host) {
        if (TextUtils.isEmpty(host)) return false;
        String ip = host.trim();
        if (ip.indexOf(':') >= 0) {
            if (ip.startsWith("[") && ip.endsWith("]")) {
                ip = ip.substring(1, ip.length() - 1);
            }
            String lower = ip.toLowerCase(java.util.Locale.US);
            return lower.startsWith("2001:b28:f23d:")
                    || lower.startsWith("2001:b28:f23f:")
                    || lower.startsWith("2001:b28:f23c:")
                    || lower.startsWith("2001:67c:4e8:");
        }
        String[] parts = ip.split("\\.");
        if (parts.length != 4) return false;
        int[] o = new int[4];
        try {
            for (int i = 0; i < 4; i++) {
                o[i] = Integer.parseInt(parts[i]);
                if (o[i] < 0 || o[i] > 255) return false;
            }
        } catch (NumberFormatException e) {
            return false;
        }
        int a = o[0], b = o[1], c = o[2];
        if (a == 149 && b == 154 && c >= 160 && c <= 175) return true; // 149.154.160.0/20
        if (a == 91 && b == 108 && ((c >= 4 && c <= 23) || (c >= 56 && c <= 59))) return true;
        if (a == 91 && b == 105 && (c == 192 || c == 193)) return true; // 91.105.192.0/23
        if (a == 95 && b == 161 && c >= 64 && c <= 79) return true; // 95.161.64.0/20
        if (a == 185 && b == 76 && c == 151) return true; // 185.76.151.0/24
        return false;
    }

    private void relayDirectTcp(Socket client, InputStream in, OutputStream out, String host, int port, byte[] init) {
        if (!isTelegramDcIp(host)) {
            recordFailure("TCP blocked non-Telegram host " + host + ":" + port);
            log("TCP blocked " + host + ":" + port);
            try { client.close(); } catch (IOException ignored) {}
            return;
        }
        long start = android.os.SystemClock.elapsedRealtime();
        try (Socket remote = new Socket()) {
            remote.connect(new InetSocketAddress(host, port), TCP_RELAY_CONNECT_TIMEOUT_MS);
            if (client.isClosed()) {
                return;
            }
            remote.setTcpNoDelay(true);
            remote.setKeepAlive(true);
            remote.setSoTimeout(0);
            OutputStream rOut = remote.getOutputStream();
            InputStream rIn = remote.getInputStream();
            rOut.write(init);
            rOut.flush();
            recordSuccess(0, host + ":" + port, "tcp",
                    android.os.SystemClock.elapsedRealtime() - start);
            Thread t = new Thread(() -> pipeHalfClose(rIn, out, remote, client, bytesDown), "TgWsTcpDown");
            t.setDaemon(true);
            t.start();
            pipeHalfClose(in, rOut, client, remote, bytesUp);
            try {
                t.join(2000);
            } catch (InterruptedException ignored) {
            }
        } catch (Exception e) {
            recordFailure("TCP " + host + ":" + port + ": " + e.getMessage());
            log("TCP fail " + host + ":" + port + ": " + e.getMessage());
        } finally {
            try { client.close(); } catch (IOException ignored) {}
        }
    }

    private static void pipeHalfClose(InputStream src, OutputStream dst, Socket srcSock, Socket dstSock, AtomicLong counter) {
        byte[] buf = new byte[16384];
        try {
            int n;
            while ((n = src.read(buf)) != -1) {
                if (counter != null) counter.addAndGet(n);
                dst.write(buf, 0, n);
                dst.flush();
            }
            try {
                dstSock.shutdownOutput();
            } catch (IOException ignored) {
            }
        } catch (IOException ignored) {
            try { srcSock.close(); } catch (IOException ignored2) {}
            try { dstSock.close(); } catch (IOException ignored2) {}
        }
    }

    private void relayOverWebSocket(Socket client, InputStream in, OutputStream out, int dc, boolean isMedia, byte[] init, MtprotoBridge bridge) {
        Map<Integer, String> dcIps = parseDcIpMap(NovagramConfig.tgWsDcMap);
        String mapped = dcIps.get(dc);
        if (TextUtils.isEmpty(mapped) && (dc == 2 || dc == 4)) {
            // Flowseal tg-ws-proxy default redirect for DC2/DC4: the .220 edge serves the
            // kws2/kws4 vhosts and avoids blocked DNS-resolved .99 IPs.
            mapped = "149.154.167.220";
        }
        String customDomain = dcIps.get(0); // optional "domain:example.com"

        ArrayList<String> candidateHosts = new ArrayList<>();
        ArrayList<String> workerDomains = new ArrayList<>();
        ArrayList<String> cfHosts = new ArrayList<>();
        if (NovagramConfig.cfWorkerEnabled) {
            String raw = NovagramConfig.cfWorkerDomains;
            if (!TextUtils.isEmpty(raw)) {
                for (String w : raw.split("[,;\\s]+")) {
                    String domain = sanitizeHost(w);
                    if (!domain.isEmpty()) {
                        candidateHosts.add(domain);
                        workerDomains.add(domain);
                    }
                }
            }
        }
        if (NovagramConfig.cfProxyEnabled && NovagramConfig.cfProxyCustomDomain
                && !TextUtils.isEmpty(NovagramConfig.cfProxyDomain.trim())) {
            String customCf = sanitizeHost(NovagramConfig.cfProxyDomain.trim());
            if (!customCf.isEmpty()) {
                cfHosts.add(customCf.toLowerCase(java.util.Locale.US).startsWith("kws")
                        ? customCf
                        : ("kws" + dc + "." + customCf));
            }
        }
        final int cacheKey = isMedia ? -dc : dc;
        String cachedCf = lastGoodCfDomainByDc.get(cacheKey);
        if (!TextUtils.isEmpty(cachedCf)) {
            cfHosts.add(0, cachedCf);
        }
        for (String base : DEFAULT_CF_DOMAINS) {
            cfHosts.add("kws" + dc + "." + base);
        }
        long nowCf = System.currentTimeMillis();
        for (int i = cfHosts.size() - 1; i >= 0; i--) {
            String key = hostKey(cfHosts.get(i));
            Long until = cfDomainFailedUntil.get(key);
            if (until != null && until <= nowCf) {
                cfDomainFailedUntil.remove(key, until);
            }
        }
        if (!TextUtils.isEmpty(customDomain)) {
            candidateHosts.add(customDomain);
        } else {
            ArrayList<String> wsHosts = new ArrayList<>();
            String cached = lastGoodHostByDc.get(cacheKey);
            if (!TextUtils.isEmpty(cached)
                    && (isMedia || !cached.startsWith("kws" + dc + "-1."))) {
                wsHosts.add(cached);
            }
            if (isMedia) {
                wsHosts.add("kws" + dc + "-1.web.telegram.org");
            }
            wsHosts.add("kws" + dc + ".web.telegram.org");
            // On this network the .220 edge only serves the DC2/DC4 WebSocket vhosts;
            // other DC hosts are blocked directly, so route them through Cloudflare first.
            if (dc == 2 || dc == 4) {
                candidateHosts.addAll(wsHosts);
                candidateHosts.addAll(cfHosts);
            } else {
                candidateHosts.addAll(cfHosts);
                candidateHosts.addAll(wsHosts);
            }
        }

        // Fail fast: skip any host that recently failed (direct 20s, CF 30s) instead of
        // hanging on it for the full connect timeout on every new connection. Expired
        // entries are dropped here so healthy hosts recover automatically after cooldown.
        long nowHost = System.currentTimeMillis();
        ArrayList<String> availableHosts = new ArrayList<>();
        String probeHost = null;
        long probeUntil = Long.MAX_VALUE;
        for (String h : candidateHosts) {
            String key = hostKey(h);
            if (key.isEmpty()) continue;
            long cooldownUntil = 0L;
            Long wsUntil = wsHostFailedUntil.get(key);
            if (wsUntil != null) {
                if (wsUntil > nowHost) {
                    cooldownUntil = Math.max(cooldownUntil, wsUntil);
                } else {
                    wsHostFailedUntil.remove(key, wsUntil);
                }
            }
            Long cfUntil = cfDomainFailedUntil.get(key);
            if (cfUntil != null) {
                if (cfUntil > nowHost) {
                    cooldownUntil = Math.max(cooldownUntil, cfUntil);
                } else {
                    cfDomainFailedUntil.remove(key, cfUntil);
                }
            }
            if (cooldownUntil > nowHost) {
                if (cooldownUntil < probeUntil) {
                    probeUntil = cooldownUntil;
                    probeHost = h;
                }
                continue;
            }
            availableHosts.add(h);
        }
        if (availableHosts.isEmpty() && probeHost != null) {
            // All known hosts are cooling down. Allow one probe periodically so a restored
            // network recovers before cooldowns expire, while still failing fast otherwise.
            long nowProbe = System.currentTimeMillis();
            long lastProbe = lastAllHostsProbeAtMs.get();
            if (nowProbe - lastProbe >= ALL_HOSTS_PROBE_INTERVAL_MS
                    && lastAllHostsProbeAtMs.compareAndSet(lastProbe, nowProbe)) {
                availableHosts.add(probeHost);
            }
        }
        candidateHosts = availableHosts;

        WebSocket ws = null;
        String connectedHost = null;
        String connectedPath = null;
        boolean connectedCf = false;
        long connectedPingMs = -1L;
        Exception lastErr = null;
        for (int i = 0; i < candidateHosts.size(); i++) {
            String h = sanitizeHost(candidateHosts.get(i));
            if (h.isEmpty()) continue;
            if (i > 0 && candidateHosts.subList(0, i).contains(h)) continue;
            boolean isTelegramWs = h.toLowerCase(java.util.Locale.US).endsWith(".web.telegram.org");
            boolean isWorker = false;
            for (String w : workerDomains) {
                if (w.equalsIgnoreCase(h)) {
                    isWorker = true;
                    break;
                }
            }
            boolean isCf = cfHosts.contains(h);
            String path;
            if (isWorker) {
                path = "/apiws?dst=" + defaultDcIpForDc(dc) + "&dc=" + dc;
            } else if (isTelegramWs || isCf) {
                path = "/apiws";
            } else {
                path = "/apiws?dc=" + dc;
            }
            String url = "wss://" + h + path;
            String connectIp = isTelegramWs ? mapped : null;
            long attemptStart = android.os.SystemClock.elapsedRealtime();
            try {
                ws = connectWebSocket(url, h, connectIp, isCf ? CF_CONNECT_TIMEOUT_MS : DIRECT_CONNECT_TIMEOUT_MS);
                connectedHost = h;
                connectedCf = isCf;
                connectedPingMs = android.os.SystemClock.elapsedRealtime() - attemptStart;
                if (isCf) {
                    connectedPath = "cf";
                } else if (isWorker) {
                    connectedPath = "worker";
                } else if (isTelegramWs) {
                    connectedPath = "direct";
                } else {
                    connectedPath = "custom";
                }
                String key = hostKey(h);
                cfDomainFailedUntil.remove(key);
                wsHostFailedUntil.remove(key);
                break;
            } catch (Exception e) {
                lastErr = e;
                if (client.isClosed()) {
                    return;
                }
                String key = hostKey(h);
                long now = System.currentTimeMillis();
                if (isCf) {
                    if (cfDomainFailedUntil.size() > 128) {
                        pruneExpiredCooldowns(cfDomainFailedUntil, now);
                    }
                    cfDomainFailedUntil.put(key, now + CF_DOMAIN_FAILURE_COOLDOWN_MS);
                    lastGoodCfDomainByDc.remove(cacheKey, h);
                } else {
                    if (wsHostFailedUntil.size() > 128) {
                        pruneExpiredCooldowns(wsHostFailedUntil, now);
                    }
                    wsHostFailedUntil.put(key, now + DIRECT_HOST_FAILURE_COOLDOWN_MS);
                }
                if (h.equals(lastGoodHostByDc.get(cacheKey))) {
                    lastGoodHostByDc.remove(cacheKey, h);
                }
                log("DC" + dc + " fail " + h + ": " + e.getMessage());
            }
        }
        if (ws == null) {
            if (client.isClosed()) {
                return;
            }
            String errText = lastErr != null
                    ? (lastErr.getMessage() != null ? lastErr.getMessage() : lastErr.toString())
                    : "all hosts in cooldown";
            recordFailure("DC" + dc + ": " + errText);
            FileLog.e("NovagramTgWsProxy WS connect failed for DC" + dc, lastErr);
            if (lastErr == null) {
                log("DC" + dc + " fail: " + errText);
            }
            closeQuietly(client);
            return;
        }
        if (client.isClosed()) {
            closeWebSocket(ws);
            return;
        }
        log("DC" + dc + (isMedia ? "m" : "") + " -> " + connectedHost
                + (connectedCf ? " (CF)"
                : ("worker".equals(connectedPath) ? " (Worker)"
                : (TextUtils.isEmpty(mapped) ? "" : " (" + mapped + ")"))));

        final WebSocket activeWs = ws;
        webSockets.add(activeWs);
        if (!running || client.isClosed()) {
            webSockets.remove(activeWs);
            closeWebSocket(activeWs);
            return;
        }
        final long connectedAtMs = android.os.SystemClock.elapsedRealtime();
        final String dcLabel = "DC" + dc + (isMedia ? "m" : "");
        final String discHost = connectedHost != null ? connectedHost : "";
        final boolean discCf = connectedCf;
        final AtomicBoolean discLogged = new AtomicBoolean(false);
        final AtomicLong lastInboundAt = new AtomicLong(connectedAtMs);
        activeWs.addListener(new WebSocketAdapter() {
            @Override
            public void onBinaryMessage(WebSocket websocket, byte[] binary) {
                lastInboundAt.set(android.os.SystemClock.elapsedRealtime());
                try {
                    bytesDown.addAndGet(binary.length);
                    byte[] outBytes = bridge != null ? bridge.serverToClient(binary) : binary;
                    synchronized (out) {
                        out.write(outBytes);
                        out.flush();
                    }
                } catch (IOException e) {
                    closeWebSocket(websocket);
                    closeQuietly(client);
                }
            }

            @Override
            public void onPingFrame(WebSocket websocket, com.neovisionaries.ws.client.WebSocketFrame frame) {
                lastInboundAt.set(android.os.SystemClock.elapsedRealtime());
            }

            @Override
            public void onPongFrame(WebSocket websocket, com.neovisionaries.ws.client.WebSocketFrame frame) {
                lastInboundAt.set(android.os.SystemClock.elapsedRealtime());
            }

            @Override
            public void onDisconnected(WebSocket websocket,
                                       com.neovisionaries.ws.client.WebSocketFrame serverCloseFrame,
                                       com.neovisionaries.ws.client.WebSocketFrame clientCloseFrame,
                                       boolean closedByServer) {
                long livedMs = android.os.SystemClock.elapsedRealtime() - connectedAtMs;
                if (closedByServer && livedMs < 5000L && discLogged.compareAndSet(false, true)) {
                    int code = serverCloseFrame != null ? serverCloseFrame.getCloseCode() : -1;
                    String reason = serverCloseFrame != null && serverCloseFrame.getCloseReason() != null
                            ? serverCloseFrame.getCloseReason() : "";
                    log(dcLabel + " closed " + discHost + " (" + livedMs + "ms, code=" + code
                            + (reason.isEmpty() ? "" : ", " + reason) + ")");
                    String k = hostKey(discHost);
                    if (!TextUtils.isEmpty(k)) {
                        long until = System.currentTimeMillis();
                        if (discCf) {
                            if (cfDomainFailedUntil.size() > 128) {
                                pruneExpiredCooldowns(cfDomainFailedUntil, until);
                            }
                            cfDomainFailedUntil.put(k, until + CF_DOMAIN_FAILURE_COOLDOWN_MS);
                            lastGoodCfDomainByDc.remove(cacheKey, discHost);
                        } else {
                            if (wsHostFailedUntil.size() > 128) {
                                pruneExpiredCooldowns(wsHostFailedUntil, until);
                            }
                            wsHostFailedUntil.put(k, until + DIRECT_HOST_FAILURE_COOLDOWN_MS);
                            lastGoodHostByDc.remove(cacheKey, discHost);
                        }
                    }
                }
                webSockets.remove(websocket);
                closeQuietly(client);
            }

            @Override
            public void onError(WebSocket websocket, WebSocketException cause) {
                if (discLogged.compareAndSet(false, true)) {
                    log(dcLabel + " err " + discHost + ": "
                            + (cause != null ? cause.getMessage() : "unknown"));
                }
                webSockets.remove(websocket);
                closeQuietly(client);
            }
        });

        try {
            activeWs.sendBinary(init);
            bytesUp.addAndGet(init.length);
        } catch (Throwable t) {
            webSockets.remove(activeWs);
            closeWebSocket(activeWs);
            closeQuietly(client);
            String key = hostKey(connectedHost);
            if (!TextUtils.isEmpty(key)) {
                long until = System.currentTimeMillis();
                if (connectedCf) {
                    cfDomainFailedUntil.put(key, until + CF_DOMAIN_FAILURE_COOLDOWN_MS);
                    if (connectedHost != null) {
                        lastGoodCfDomainByDc.remove(cacheKey, connectedHost);
                    }
                } else {
                    wsHostFailedUntil.put(key, until + DIRECT_HOST_FAILURE_COOLDOWN_MS);
                    if (connectedHost != null) {
                        lastGoodHostByDc.remove(cacheKey, connectedHost);
                    }
                }
            }
            recordFailure("DC" + dc + " send init: " + (t.getMessage() != null ? t.getMessage() : t.toString()));
            return;
        }
        if (connectedHost != null) {
            if (connectedCf) {
                lastGoodCfDomainByDc.put(cacheKey, connectedHost);
            } else if (TextUtils.isEmpty(customDomain)) {
                lastGoodHostByDc.put(cacheKey, connectedHost);
            }
        }
        recordSuccess(dc, connectedHost, connectedPath, connectedPingMs);

        final AtomicBoolean watchdogTripped = new AtomicBoolean(false);
        final String watchHost = connectedHost != null ? connectedHost : "";
        ScheduledFuture<?> watchFuture = null;
        ScheduledExecutorService watchdog = watchdogExecutor;
        if (watchdog != null) {
            try {
                watchFuture = watchdog.scheduleAtFixedRate(() -> {
                    try {
                        if (android.os.SystemClock.elapsedRealtime() - lastInboundAt.get() > WS_IDLE_TIMEOUT_MS
                                && watchdogTripped.compareAndSet(false, true)) {
                            recordFailure("DC" + dc + " timeout: " + watchHost);
                            log("DC" + dc + " timeout " + watchHost + " (no WS pong)");
                            closeWebSocket(activeWs);
                            closeQuietly(client);
                        }
                    } catch (Throwable ignored) {
                    }
                }, WS_PING_INTERVAL_MS, WS_PING_INTERVAL_MS, TimeUnit.MILLISECONDS);
            } catch (RejectedExecutionException ignored) {
            }
        }

        byte[] buf = new byte[32768];
        try {
            int n;
            while ((n = in.read(buf)) != -1) {
                byte[] frame = Arrays.copyOf(buf, n);
                if (bridge != null) {
                    for (byte[] part : bridge.clientToServer(frame)) {
                        activeWs.sendBinary(part);
                        bytesUp.addAndGet(part.length);
                    }
                } else {
                    activeWs.sendBinary(frame);
                    bytesUp.addAndGet(frame.length);
                }
            }
            if (bridge != null) {
                for (byte[] part : bridge.flushClient()) {
                    activeWs.sendBinary(part);
                    bytesUp.addAndGet(part.length);
                }
            }
        } catch (IOException ignored) {
        } finally {
            if (watchFuture != null) {
                watchFuture.cancel(false);
            }
            webSockets.remove(activeWs);
            closeWebSocket(activeWs);
            closeQuietly(client);
        }
    }


    private static final class MappedSSLSocketFactory extends SSLSocketFactory {
        private final SSLSocketFactory base = (SSLSocketFactory) SSLSocketFactory.getDefault();
        private final String mappedIp;
        private final String sniHost;

        MappedSSLSocketFactory(String mappedIp, String sniHost) {
            this.mappedIp = mappedIp;
            this.sniHost = sniHost;
        }

        private SSLSocket prepare() throws IOException {
            SSLSocket ssl = (SSLSocket) base.createSocket();
            if (!TextUtils.isEmpty(sniHost)
                    && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
                SSLParameters params = ssl.getSSLParameters();
                params.setServerNames(Collections.singletonList(new SNIHostName(sniHost)));
                ssl.setSSLParameters(params);
            }
            return ssl;
        }

        @Override
        public String[] getDefaultCipherSuites() {
            return base.getDefaultCipherSuites();
        }

        @Override
        public String[] getSupportedCipherSuites() {
            return base.getSupportedCipherSuites();
        }

        @Override
        public Socket createSocket() throws IOException {
            return new MappedSSLSocket(prepare(), mappedIp);
        }

        @Override
        public Socket createSocket(Socket s, String host, int port, boolean autoClose) throws IOException {
            return new MappedSSLSocket((SSLSocket) base.createSocket(s, host, port, autoClose), mappedIp);
        }

        private Socket connectPrepared(SSLSocket ssl, InetSocketAddress local, SocketAddress remote) throws IOException {
            try {
                if (local != null) {
                    ssl.bind(local);
                }
                ssl.connect(remote, DIRECT_CONNECT_TIMEOUT_MS);
                return new MappedSSLSocket(ssl, mappedIp);
            } catch (IOException e) {
                try {
                    ssl.close();
                } catch (IOException ignored) {
                }
                throw e;
            }
        }

        @Override
        public Socket createSocket(String host, int port) throws IOException {
            SSLSocket ssl = prepare();
            return connectPrepared(ssl, null, new InetSocketAddress(mappedIp, port));
        }

        @Override
        public Socket createSocket(String host, int port, InetAddress localHost, int localPort) throws IOException {
            SSLSocket ssl = prepare();
            return connectPrepared(ssl, new InetSocketAddress(localHost, localPort), new InetSocketAddress(mappedIp, port));
        }

        @Override
        public Socket createSocket(InetAddress host, int port) throws IOException {
            SSLSocket ssl = prepare();
            return connectPrepared(ssl, null, new InetSocketAddress(mappedIp, port));
        }

        @Override
        public Socket createSocket(InetAddress address, int port, InetAddress localAddress, int localPort) throws IOException {
            SSLSocket ssl = prepare();
            return connectPrepared(ssl, new InetSocketAddress(localAddress, localPort), new InetSocketAddress(mappedIp, port));
        }
    }

    private static final class MappedSSLSocket extends SSLSocket {
        private final SSLSocket delegate;
        private final String mappedIp;

        MappedSSLSocket(SSLSocket delegate, String mappedIp) {
            this.delegate = delegate;
            this.mappedIp = mappedIp;
        }

        private SocketAddress rewrite(SocketAddress endpoint) {
            if (endpoint instanceof InetSocketAddress) {
                InetSocketAddress inet = (InetSocketAddress) endpoint;
                return new InetSocketAddress(mappedIp, inet.getPort());
            }
            return endpoint;
        }

        @Override
        public void connect(SocketAddress endpoint) throws IOException {
            delegate.connect(rewrite(endpoint), DIRECT_CONNECT_TIMEOUT_MS);
        }

        @Override
        public void connect(SocketAddress endpoint, int timeout) throws IOException {
            delegate.connect(rewrite(endpoint), timeout > 0 ? timeout : DIRECT_CONNECT_TIMEOUT_MS);
        }

        @Override
        public void bind(SocketAddress bindpoint) throws IOException {
            delegate.bind(bindpoint);
        }

        // Android 6 (API 23) SNIHelper looks up this method reflectively on the socket class.
        public void setHostname(String hostname) {
            if (hostname == null) return;
            try {
                java.lang.reflect.Method m = delegate.getClass().getMethod("setHostname", String.class);
                m.invoke(delegate, hostname);
            } catch (Throwable ignored) {
            }
        }

        @Override
        public InputStream getInputStream() throws IOException {
            return delegate.getInputStream();
        }

        @Override
        public OutputStream getOutputStream() throws IOException {
            return delegate.getOutputStream();
        }

        @Override
        public void close() throws IOException {
            delegate.close();
        }

        @Override
        public void setSoTimeout(int timeout) throws java.net.SocketException {
            delegate.setSoTimeout(timeout);
        }

        @Override
        public int getSoTimeout() throws java.net.SocketException {
            return delegate.getSoTimeout();
        }

        @Override
        public void setTcpNoDelay(boolean on) throws java.net.SocketException {
            delegate.setTcpNoDelay(on);
        }

        @Override
        public boolean getTcpNoDelay() throws java.net.SocketException {
            return delegate.getTcpNoDelay();
        }

        @Override
        public void setKeepAlive(boolean on) throws java.net.SocketException {
            delegate.setKeepAlive(on);
        }

        @Override
        public boolean getKeepAlive() throws java.net.SocketException {
            return delegate.getKeepAlive();
        }

        @Override
        public void setSoLinger(boolean on, int linger) throws java.net.SocketException {
            delegate.setSoLinger(on, linger);
        }

        @Override
        public int getSoLinger() throws java.net.SocketException {
            return delegate.getSoLinger();
        }

        @Override
        public void setReuseAddress(boolean on) throws java.net.SocketException {
            delegate.setReuseAddress(on);
        }

        @Override
        public boolean getReuseAddress() throws java.net.SocketException {
            return delegate.getReuseAddress();
        }

        @Override
        public void shutdownInput() throws IOException {
            delegate.shutdownInput();
        }

        @Override
        public void shutdownOutput() throws IOException {
            delegate.shutdownOutput();
        }

        @Override
        public InetAddress getInetAddress() {
            return delegate.getInetAddress();
        }

        @Override
        public InetAddress getLocalAddress() {
            return delegate.getLocalAddress();
        }

        @Override
        public int getPort() {
            return delegate.getPort();
        }

        @Override
        public int getLocalPort() {
            return delegate.getLocalPort();
        }

        @Override
        public SocketAddress getRemoteSocketAddress() {
            return delegate.getRemoteSocketAddress();
        }

        @Override
        public SocketAddress getLocalSocketAddress() {
            return delegate.getLocalSocketAddress();
        }

        @Override
        public boolean isConnected() {
            return delegate.isConnected();
        }

        @Override
        public boolean isBound() {
            return delegate.isBound();
        }

        @Override
        public boolean isClosed() {
            return delegate.isClosed();
        }

        @Override
        public boolean isInputShutdown() {
            return delegate.isInputShutdown();
        }

        @Override
        public boolean isOutputShutdown() {
            return delegate.isOutputShutdown();
        }

        @Override
        public String[] getSupportedCipherSuites() {
            return delegate.getSupportedCipherSuites();
        }

        @Override
        public String[] getEnabledCipherSuites() {
            return delegate.getEnabledCipherSuites();
        }

        @Override
        public void setEnabledCipherSuites(String[] suites) {
            delegate.setEnabledCipherSuites(suites);
        }

        @Override
        public String[] getSupportedProtocols() {
            return delegate.getSupportedProtocols();
        }

        @Override
        public String[] getEnabledProtocols() {
            return delegate.getEnabledProtocols();
        }

        @Override
        public void setEnabledProtocols(String[] protocols) {
            delegate.setEnabledProtocols(protocols);
        }

        @Override
        public SSLSession getSession() {
            return delegate.getSession();
        }

        @Override
        public SSLSession getHandshakeSession() {
            return delegate.getHandshakeSession();
        }

        @Override
        public void addHandshakeCompletedListener(HandshakeCompletedListener listener) {
            delegate.addHandshakeCompletedListener(listener);
        }

        @Override
        public void removeHandshakeCompletedListener(HandshakeCompletedListener listener) {
            delegate.removeHandshakeCompletedListener(listener);
        }

        @Override
        public void startHandshake() throws IOException {
            delegate.startHandshake();
        }

        @Override
        public void setUseClientMode(boolean mode) {
            delegate.setUseClientMode(mode);
        }

        @Override
        public boolean getUseClientMode() {
            return delegate.getUseClientMode();
        }

        @Override
        public void setNeedClientAuth(boolean need) {
            delegate.setNeedClientAuth(need);
        }

        @Override
        public boolean getNeedClientAuth() {
            return delegate.getNeedClientAuth();
        }

        @Override
        public void setWantClientAuth(boolean want) {
            delegate.setWantClientAuth(want);
        }

        @Override
        public boolean getWantClientAuth() {
            return delegate.getWantClientAuth();
        }

        @Override
        public void setEnableSessionCreation(boolean flag) {
            delegate.setEnableSessionCreation(flag);
        }

        @Override
        public boolean getEnableSessionCreation() {
            return delegate.getEnableSessionCreation();
        }

        @Override
        public SSLParameters getSSLParameters() {
            return delegate.getSSLParameters();
        }

        @Override
        public void setSSLParameters(SSLParameters params) {
            delegate.setSSLParameters(params);
        }
    }

    private static WebSocket connectWebSocket(String url, String sniHost, String mappedIp, int timeoutMs) throws Exception {
        WebSocketFactory factory = new WebSocketFactory();
        factory.setConnectionTimeout(timeoutMs);
        // Also bound TLS/WebSocket upgrade reads; cleared to 0 once the tunnel is open.
        factory.setSocketTimeout(timeoutMs);
        if (!TextUtils.isEmpty(sniHost)) {
            factory.setServerName(sniHost);
        }
        if (!TextUtils.isEmpty(mappedIp)) {
            factory.setSSLSocketFactory(new MappedSSLSocketFactory(mappedIp, sniHost));
        }
        WebSocket ws = factory.createSocket(url);
        ws.addProtocol("binary");
        ws.addHeader("Origin", "https://web.telegram.org");
        ws.addHeader("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36");
        // Periodic WS ping frames keep NAT/Cloudflare idle timers alive; the library
        // also answers server pings with pongs automatically.
        ws.setPingInterval(WS_PING_INTERVAL_MS);
        ws.connect();
        try {
            Socket raw = ws.getSocket();
            if (raw != null) {
                raw.setSoTimeout(0);
                raw.setTcpNoDelay(true);
                raw.setKeepAlive(true);
            }
        } catch (Throwable ignored) {
        }
        return ws;
    }

    private static Map<Integer, String> parseDcIpMap(String raw) {
        Map<Integer, String> map = new HashMap<>();
        if (TextUtils.isEmpty(raw)) return map;
        for (String part : raw.split("[,;\\s]+")) {
            int idx = part.indexOf(':');
            if (idx <= 0 || idx >= part.length() - 1) continue;
            String k = part.substring(0, idx).trim();
            String v = part.substring(idx + 1).trim();
            if ("domain".equalsIgnoreCase(k)) {
                map.put(0, v);
            } else {
                try {
                    map.put(Integer.parseInt(k), v);
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return map;
    }

    private static byte[] readExact(InputStream in, int len) throws IOException {
        byte[] buf = new byte[len];
        int off = 0;
        while (off < len) {
            int r = in.read(buf, off, len - off);
            if (r == -1) return null;
            off += r;
        }
        return buf;
    }
}
