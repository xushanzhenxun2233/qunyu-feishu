package com.qunyu.feishu.guard;

import android.content.Context;

import com.qunyu.feishu.core.QyService;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 局域网 HTTP 远控服务（备用机端，零费用）：主力机轻量版在同一 Wi-Fi / 热点下直接 POST 指令，
 * 旧手机校验令牌后执行并返回回执，不需要短信、邮箱或任何公网服务器。
 *
 * 接口：
 *   GET  /ping?token=xxx            → {"ok":true,"reply":"群玉飞书 · 机型"}
 *   POST /cmd?token=xxx  body=指令   → {"ok":true,"reply":"执行结果"}
 * 仅在守护服务运行期间监听；默认端口 18876，令牌见「设置 → 保活与远控 → 网络远控令牌」。
 */
public final class RemoteHttp {
    private static ServerSocket server;
    private static Thread acceptThread;
    private static ExecutorService pool;
    private static volatile boolean running = false;
    private static int port = 0;

    private RemoteHttp() {}

    public static synchronized boolean isRunning() { return running; }

    public static synchronized int port() { return port; }

    public static synchronized void start(final Context ctx, final GuardPrefs prefs) {
        stop();
        if (!prefs.httpEnabled()) return;
        final Context app = ctx.getApplicationContext();
        final int p = prefs.httpPort();
        Throwable lastErr = null;
        for (int attempt = 0; attempt < 5; attempt++) {
            try {
                server = new ServerSocket();
                server.setReuseAddress(true);
                server.bind(new InetSocketAddress("0.0.0.0", p));
                lastErr = null;
                break;
            } catch (Throwable t) {
                lastErr = t;
                try { if (server != null) server.close(); } catch (Throwable ignored) {}
                server = null;
                // 守护重启时旧进程/旧监听可能尚未完全释放端口，稍等后重试
                try { Thread.sleep(300); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); break; }
            }
        }
        if (server == null) {
            prefs.addLog("网络远控服务启动失败（端口 " + p + "）：" + (lastErr == null ? "未知错误" : lastErr.getMessage()));
            return;
        }
        running = true;
        port = p;
        pool = Executors.newCachedThreadPool();
        acceptThread = new Thread(new Runnable() {
            @Override
            public void run() {
                while (running) {
                    try {
                        final Socket s = server.accept();
                        ExecutorService ex = pool;
                        if (ex != null) ex.execute(new Runnable() {
                            @Override
                            public void run() { handle(app, prefs, s); }
                        });
                        else try { s.close(); } catch (Throwable ignored) {}
                    } catch (Throwable t) {
                        if (!running) break;
                    }
                }
            }
        }, "qy-remote-http");
        acceptThread.setDaemon(true);
        acceptThread.start();
        prefs.addLog("网络远控服务已启动：端口 " + p);
    }

    public static synchronized void stop() {
        running = false;
        try { if (server != null) server.close(); } catch (Throwable ignored) {}
        server = null;
        try { if (pool != null) pool.shutdownNow(); } catch (Throwable ignored) {}
        pool = null;
        acceptThread = null;
    }

    /** 本机可被局域网访问的 IPv4 地址（Wi-Fi / 热点 / 有线） */
    public static List<String> localIps() {
        List<String> out = new ArrayList<String>();
        try {
            Enumeration<NetworkInterface> nis = NetworkInterface.getNetworkInterfaces();
            while (nis != null && nis.hasMoreElements()) {
                NetworkInterface ni = nis.nextElement();
                if (ni == null || !ni.isUp() || ni.isLoopback()) continue;
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs != null && addrs.hasMoreElements()) {
                    InetAddress a = addrs.nextElement();
                    if (a instanceof Inet4Address && !a.isLoopbackAddress() && a.isSiteLocalAddress()) {
                        String ip = a.getHostAddress();
                        if (ip != null && !ip.isEmpty() && !out.contains(ip)) out.add(ip);
                    }
                }
            }
        } catch (Throwable ignored) {}
        return out;
    }

    private static void handle(Context app, GuardPrefs prefs, Socket s) {
        try {
            s.setSoTimeout(12000);
            InputStream in = s.getInputStream();
            ByteArrayOutputStream head = new ByteArrayOutputStream();
            int state = 0;
            int b;
            while ((b = in.read()) >= 0) {
                head.write(b);
                if (state == 0 && b == '\r') state = 1;
                else if (state == 1 && b == '\n') state = 2;
                else if (state == 2 && b == '\r') state = 3;
                else if (state == 3 && b == '\n') break;
                else state = (b == '\r') ? 1 : 0;
                if (head.size() > 16384) break;
            }
            String h = new String(head.toByteArray(), "UTF-8");
            String[] lines = h.split("\r\n");
            if (lines.length == 0) { respond(s, 400, "{\"ok\":false,\"reply\":\"bad request\"}"); return; }
            String[] rl = lines[0].split(" ");
            String method = rl.length > 0 ? rl[0].toUpperCase(Locale.US) : "";
            String target = rl.length > 1 ? rl[1] : "/";
            int cl = 0;
            for (int i = 1; i < lines.length; i++) {
                String line = lines[i];
                int c = line.indexOf(':');
                if (c > 0 && line.substring(0, c).trim().equalsIgnoreCase("Content-Length")) {
                    try { cl = Integer.parseInt(line.substring(c + 1).trim()); } catch (Exception ignored) {}
                }
            }
            if (cl > 65536) cl = 65536;
            String body = "";
            if (cl > 0) {
                byte[] buf = new byte[cl];
                int off = 0;
                while (off < cl) {
                    int n = in.read(buf, off, cl - off);
                    if (n <= 0) break;
                    off += n;
                }
                body = new String(buf, 0, off, "UTF-8");
            }

            String path = target;
            String query = "";
            int q = target.indexOf('?');
            if (q >= 0) { path = target.substring(0, q); query = target.substring(q + 1); }
            String token = param(query, "token");
            String cmd = body.trim();
            if (cmd.isEmpty()) cmd = param(query, "cmd").trim();

            if (!prefs.httpToken().equals(token)) {
                respond(s, 401, "{\"ok\":false,\"reply\":\"令牌错误\"}");
                return;
            }
            if ("/ping".equals(path)) {
                respond(s, 200, json(true, "群玉飞书 · " + android.os.Build.MODEL + " · 网络远控在线"));
                return;
            }
            if (!"/cmd".equals(path) || !"POST".equals(method)) {
                respond(s, 404, "{\"ok\":false,\"reply\":\"not found\"}");
                return;
            }
            if (cmd.isEmpty()) {
                respond(s, 400, "{\"ok\":false,\"reply\":\"缺少指令内容\"}");
                return;
            }
            String reply;
            try {
                reply = QyService.runCommand(app, cmd);
            } catch (Throwable t) {
                reply = "指令执行失败: " + t;
            }
            if (reply == null) reply = "";
            if (reply.startsWith("__SENT__")) reply = reply.substring("__SENT__".length());
            prefs.addLog("网络远控指令: " + (cmd.length() > 40 ? cmd.substring(0, 40) + "…" : cmd));
            respond(s, 200, json(true, reply));
        } catch (Throwable ignored) {
        } finally {
            try { s.close(); } catch (Throwable ignored) {}
        }
    }

    private static String param(String query, String key) {
        if (query == null || query.isEmpty()) return "";
        for (String kv : query.split("&")) {
            int e = kv.indexOf('=');
            String k = e >= 0 ? kv.substring(0, e) : kv;
            if (!key.equals(k)) continue;
            String v = e >= 0 ? kv.substring(e + 1) : "";
            try { return URLDecoder.decode(v, "UTF-8"); } catch (Exception ex) { return v; }
        }
        return "";
    }

    private static String json(boolean ok, String reply) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"ok\":").append(ok).append(",\"reply\":\"");
        String r = reply == null ? "" : reply;
        for (int i = 0; i < r.length(); i++) {
            char c = r.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) sb.append(' ');
                    else sb.append(c);
            }
        }
        sb.append("\"}");
        return sb.toString();
    }

    private static void respond(Socket s, int code, String json) {
        try {
            OutputStream os = s.getOutputStream();
            byte[] body = json.getBytes("UTF-8");
            String head = "HTTP/1.1 " + code + " " + (code == 200 ? "OK" : "ERR") + "\r\n"
                    + "Content-Type: application/json; charset=utf-8\r\n"
                    + "Content-Length: " + body.length + "\r\n"
                    + "Connection: close\r\n\r\n";
            os.write(head.getBytes("UTF-8"));
            os.write(body);
            os.flush();
        } catch (Throwable ignored) {}
    }
}
