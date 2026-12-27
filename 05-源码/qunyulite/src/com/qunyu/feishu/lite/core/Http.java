package com.qunyu.feishu.lite.core;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/** 极简 HTTP 客户端（HttpURLConnection），纯 Java 实现。 */
public final class Http {
    public static class Req {
        public String url = "";
        public String method = "POST";
        public Map<String, String> headers = new LinkedHashMap<String, String>();
        public String body;
    }

    public static class Resp {
        public int code = -1;
        public String body = "";

        public boolean ok() {
            return code >= 200 && code < 300;
        }

        public String brief() {
            String b = body == null ? "" : body.replace('\n', ' ').replace('\r', ' ').trim();
            if (b.length() > 180) b = b.substring(0, 180) + "…";
            return code < 0 ? b : ("HTTP " + code + (b.isEmpty() ? "" : " " + b));
        }
    }

    private Http() {}

    public static Resp send(Req req, int timeoutMs) {
        Resp resp = new Resp();
        HttpURLConnection conn = null;
        try {
            URL u = new URL(req.url);
            conn = (HttpURLConnection) u.openConnection();
            conn.setConnectTimeout(Math.min(timeoutMs, 15000));
            conn.setReadTimeout(timeoutMs);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestMethod(req.method == null ? "POST" : req.method);
            conn.setRequestProperty("User-Agent", "QunyuFeishu/1.0");
            if (req.headers != null) {
                for (Map.Entry<String, String> e : req.headers.entrySet()) {
                    conn.setRequestProperty(e.getKey(), e.getValue());
                }
            }
            if (req.body != null && !"GET".equalsIgnoreCase(req.method)) {
                byte[] data = req.body.getBytes(StandardCharsets.UTF_8);
                conn.setDoOutput(true);
                conn.setFixedLengthStreamingMode(data.length);
                OutputStream os = conn.getOutputStream();
                os.write(data);
                os.flush();
                os.close();
            }
            resp.code = conn.getResponseCode();
            InputStream in = resp.code >= 400 ? conn.getErrorStream() : conn.getInputStream();
            resp.body = read(in, 8192);
        } catch (Exception e) {
            resp.code = -1;
            resp.body = String.valueOf(e.getMessage());
        } finally {
            if (conn != null) conn.disconnect();
        }
        return resp;
    }

    private static String read(InputStream in, int limit) {
        if (in == null) return "";
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[2048];
            int n;
            while ((n = in.read(buf)) > 0) {
                if (bos.size() < limit) bos.write(buf, 0, Math.min(n, limit - bos.size()));
                if (bos.size() >= limit) break;
            }
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        } finally {
            try { in.close(); } catch (Exception ignored) {}
        }
    }
}
