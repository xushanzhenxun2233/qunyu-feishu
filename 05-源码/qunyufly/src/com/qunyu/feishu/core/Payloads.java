package com.qunyu.feishu.core;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import org.json.JSONArray;
import org.json.JSONObject;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.ByteArrayOutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 各网络通道的请求构造（协议格式参考 SmsForwarder 源码：飞书/钉钉/企微/Bark/Telegram/Webhook）。
 * 纯 Java 实现，返回可直接发送的 Http.Req。
 */
public final class Payloads {
    private Payloads() {}

    /**
     * @return 网络类通道的请求；EMAIL / SMS 返回 null
     */
    public static Http.Req build(Model.Channel ch, String title, String content, String from, long timeMs) throws Exception {
        String t = ch.type == null ? "" : ch.type;
        if ("FEISHU".equals(t)) return feishu(ch, title, content, timeMs);
        if ("DINGTALK".equals(t)) return dingtalk(ch, title, content, timeMs);
        if ("WECOM".equals(t)) return wecom(ch, title, content);
        if ("WEBHOOK".equals(t)) return webhook(ch, title, content, from, timeMs);
        if ("BARK".equals(t)) return bark(ch, title, content);
        if ("TELEGRAM".equals(t)) return telegram(ch, title, content);
        return null;
    }

    // ---------------- 飞书 ----------------

    private static Http.Req feishu(Model.Channel ch, String title, String content, long timeMs) throws Exception {
        String url = ch.opt("url", "").trim();
        if (url.isEmpty()) throw new IllegalArgumentException("未填写飞书 Webhook 地址");
        String secret = ch.opt("secret", "").trim();
        JSONObject body = new JSONObject();
        if (!secret.isEmpty()) {
            long ts = timeMs / 1000L;
            String stringToSign = ts + "\n" + secret;
            String sign = hmacSha256Base64(stringToSign.getBytes(StandardCharsets.UTF_8), new byte[0]);
            body.put("timestamp", String.valueOf(ts));
            body.put("sign", sign);
        }
        if ("text".equals(ch.opt("msgType", "card"))) {
            body.put("msg_type", "text");
            JSONObject c = new JSONObject();
            c.put("text", title + "\n" + content);
            body.put("content", c);
        } else {
            body.put("msg_type", "interactive");
            JSONObject card = new JSONObject();
            JSONObject cfg = new JSONObject();
            cfg.put("wide_screen_mode", true);
            card.put("config", cfg);
            JSONObject header = new JSONObject();
            JSONObject ht = new JSONObject();
            ht.put("tag", "plain_text");
            ht.put("content", title);
            header.put("title", ht);
            header.put("template", "blue");
            card.put("header", header);
            JSONArray elements = new JSONArray();
            JSONObject div = new JSONObject();
            div.put("tag", "div");
            JSONObject txt = new JSONObject();
            txt.put("tag", "lark_md");
            txt.put("content", content);
            div.put("text", txt);
            elements.put(div);
            JSONObject note = new JSONObject();
            note.put("tag", "note");
            JSONArray noteEls = new JSONArray();
            JSONObject noteTxt = new JSONObject();
            noteTxt.put("tag", "plain_text");
            noteTxt.put("content", "群玉飞书 · 自动转发");
            noteEls.put(noteTxt);
            note.put("elements", noteEls);
            elements.put(note);
            card.put("elements", elements);
            body.put("card", card);
        }
        Http.Req req = new Http.Req();
        req.url = url;
        req.method = "POST";
        req.headers.put("Content-Type", "application/json; charset=utf-8");
        req.body = body.toString();
        return req;
    }

    // ---------------- 钉钉 ----------------

    private static Http.Req dingtalk(Model.Channel ch, String title, String content, long timeMs) throws Exception {
        String url = ch.opt("url", "").trim();
        if (url.isEmpty()) throw new IllegalArgumentException("未填写钉钉 Webhook 地址");
        if (!url.startsWith("http")) url = "https://oapi.dingtalk.com/robot/send?access_token=" + url;
        String secret = ch.opt("secret", "").trim();
        if (!secret.isEmpty()) {
            String stringToSign = timeMs + "\n" + secret;
            String sign = hmacSha256Base64(secret.getBytes(StandardCharsets.UTF_8), stringToSign.getBytes(StandardCharsets.UTF_8));
            url += (url.contains("?") ? "&" : "?") + "timestamp=" + timeMs + "&sign=" + URLEncoder.encode(sign, "UTF-8");
        }
        JSONObject body = new JSONObject();
        if ("text".equals(ch.opt("msgType", "markdown"))) {
            body.put("msgtype", "text");
            JSONObject t = new JSONObject();
            t.put("content", title + "\n" + content);
            body.put("text", t);
        } else {
            body.put("msgtype", "markdown");
            JSONObject md = new JSONObject();
            md.put("title", title);
            md.put("text", "### " + title + "\n\n" + content);
            body.put("markdown", md);
        }
        Http.Req req = new Http.Req();
        req.url = url;
        req.method = "POST";
        req.headers.put("Content-Type", "application/json; charset=utf-8");
        req.body = body.toString();
        return req;
    }

    // ---------------- 企业微信 ----------------

    private static Http.Req wecom(Model.Channel ch, String title, String content) throws Exception {
        String url = ch.opt("url", "").trim();
        if (url.isEmpty()) throw new IllegalArgumentException("未填写企业微信 Webhook 地址");
        JSONObject body = new JSONObject();
        if ("markdown".equals(ch.opt("msgType", "text"))) {
            body.put("msgtype", "markdown");
            JSONObject md = new JSONObject();
            md.put("content", "### " + title + "\n" + content);
            body.put("markdown", md);
        } else {
            body.put("msgtype", "text");
            JSONObject t = new JSONObject();
            t.put("content", title + "\n" + content);
            body.put("text", t);
        }
        Http.Req req = new Http.Req();
        req.url = url;
        req.method = "POST";
        req.headers.put("Content-Type", "application/json; charset=utf-8");
        req.body = body.toString();
        return req;
    }

    /** 企业微信机器人图片消息：base64 + md5，用于拍照 / 截图经回执通道直接回传 */
    public static Http.Req wecomImage(Model.Channel ch, byte[] jpeg) throws Exception {
        String url = ch.opt("url", "").trim();
        if (url.isEmpty()) throw new IllegalArgumentException("未填写企业微信 Webhook 地址");
        byte[] img = fitJpeg(jpeg, 1_600_000);
        if (img == null || img.length < 100) throw new IllegalArgumentException("照片数据无效");
        JSONObject body = new JSONObject();
        body.put("msgtype", "image");
        JSONObject image = new JSONObject();
        image.put("base64", Base64.getEncoder().encodeToString(img));
        image.put("md5", md5Hex(img));
        body.put("image", image);
        Http.Req req = new Http.Req();
        req.url = url;
        req.method = "POST";
        req.headers.put("Content-Type", "application/json; charset=utf-8");
        req.body = body.toString();
        return req;
    }

    /** 将 JPEG 压缩到指定字节数以内（企微限制图片 base64 前不超过 2MB） */
    public static byte[] fitJpeg(byte[] src, int maxBytes) {
        if (src == null) return null;
        if (src.length <= maxBytes) return src;
        Bitmap bmp = BitmapFactory.decodeByteArray(src, 0, src.length);
        if (bmp == null) return null;
        try {
            int maxDim = 1280;
            if (bmp.getWidth() > maxDim || bmp.getHeight() > maxDim) {
                float s = Math.min((float) maxDim / bmp.getWidth(), (float) maxDim / bmp.getHeight());
                Bitmap scaled = Bitmap.createScaledBitmap(bmp,
                        Math.max(1, (int) (bmp.getWidth() * s)),
                        Math.max(1, (int) (bmp.getHeight() * s)), true);
                bmp.recycle();
                bmp = scaled;
            }
            int[] qs = {90, 80, 70, 60, 50, 40, 30};
            byte[] out = null;
            for (int q : qs) {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                bmp.compress(Bitmap.CompressFormat.JPEG, q, bos);
                out = bos.toByteArray();
                if (out.length <= maxBytes) return out;
            }
            return out;
        } finally {
            bmp.recycle();
        }
    }

    public static String md5Hex(byte[] data) throws Exception {
        byte[] d = MessageDigest.getInstance("MD5").digest(data);
        StringBuilder sb = new StringBuilder(d.length * 2);
        for (byte b : d) sb.append(String.format("%02x", b & 0xff));
        return sb.toString();
    }

    // ---------------- 自定义 Webhook ----------------

    private static Http.Req webhook(Model.Channel ch, String title, String content, String from, long timeMs) throws Exception {
        String url = ch.opt("url", "").trim();
        if (url.isEmpty()) throw new IllegalArgumentException("未填写 Webhook 地址");
        String method = ch.opt("method", "POST").trim().toUpperCase(Locale.ROOT);
        Http.Req req = new Http.Req();
        req.method = "GET".equals(method) ? "GET" : "POST";
        if ("GET".equals(req.method)) {
            StringBuilder sb = new StringBuilder(url);
            sb.append(url.contains("?") ? "&" : "?");
            sb.append("title=").append(enc(title)).append("&content=").append(enc(content)).append("&from=").append(enc(from));
            req.url = sb.toString();
            req.body = null;
            return req;
        }
        String headers = ch.opt("headers", "Content-Type: application/json");
        for (String line : headers.split("\n")) {
            int i = line.indexOf(':');
            if (i <= 0) continue;
            String k = line.substring(0, i).trim();
            String v = line.substring(i + 1).trim();
            if (!k.isEmpty()) req.headers.put(k, v);
        }
        if (!req.headers.containsKey("Content-Type")) req.headers.put("Content-Type", "application/json; charset=utf-8");
        String tpl = ch.opt("body", "{\"title\":\"{title_json}\",\"content\":\"{content_json}\",\"from\":\"{from_json}\",\"time\":\"{time}\"}");
        String body = tpl.replace("{title_json}", jsonEscape(title))
                .replace("{content_json}", jsonEscape(content))
                .replace("{from_json}", jsonEscape(from))
                .replace("{title}", title)
                .replace("{content}", content)
                .replace("{from}", from)
                .replace("{time}", Tpl.fmt(timeMs));
        req.url = url;
        req.body = body;
        return req;
    }

    // ---------------- Bark ----------------

    private static Http.Req bark(Model.Channel ch, String title, String content) throws Exception {
        String server = ch.opt("server", "https://api.day.app").trim();
        if (server.isEmpty()) server = "https://api.day.app";
        while (server.endsWith("/")) server = server.substring(0, server.length() - 1);
        String key = ch.opt("key", "").trim();
        JSONObject body = new JSONObject();
        if (!key.isEmpty()) body.put("device_key", key);
        body.put("title", title);
        body.put("body", content);
        String group = ch.opt("group", "群玉飞书").trim();
        if (!group.isEmpty()) body.put("group", group);
        Http.Req req = new Http.Req();
        req.url = server + "/push";
        req.method = "POST";
        req.headers.put("Content-Type", "application/json; charset=utf-8");
        req.body = body.toString();
        return req;
    }

    // ---------------- Telegram ----------------

    private static Http.Req telegram(Model.Channel ch, String title, String content) throws Exception {
        String token = ch.opt("token", "").trim();
        if (token.isEmpty()) throw new IllegalArgumentException("未填写 Bot Token");
        String url;
        if (token.startsWith("http")) {
            url = token;
        } else {
            String base = ch.opt("apiBase", "https://api.telegram.org").trim();
            if (base.isEmpty()) base = "https://api.telegram.org";
            while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
            url = base + "/bot" + token + "/sendMessage";
        }
        JSONObject body = new JSONObject();
        body.put("chat_id", ch.opt("chatId", "").trim());
        body.put("text", title + "\n" + content);
        body.put("disable_web_page_preview", true);
        Http.Req req = new Http.Req();
        req.url = url;
        req.method = "POST";
        req.headers.put("Content-Type", "application/json; charset=utf-8");
        req.body = body.toString();
        return req;
    }

    // ---------------- 工具 ----------------

    /** HMAC-SHA256，结果 Base64（无换行） */
    public static String hmacSha256Base64(byte[] key, byte[] data) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return Base64.getEncoder().encodeToString(mac.doFinal(data));
    }

    public static String enc(String s) {
        try {
            return URLEncoder.encode(s == null ? "" : s, "UTF-8");
        } catch (Exception e) {
            return s == null ? "" : s;
        }
    }

    public static String jsonEscape(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
                    else sb.append(c);
            }
        }
        return sb.toString();
    }

    /** 判断通道返回体是否成功（飞书/钉钉/企微在 HTTP 200 时仍可能返回业务错误码） */
    public static boolean bodyOk(String type, String body) {
        if (body == null || body.trim().isEmpty()) return true;
        try {
            JSONObject o = new JSONObject(body);
            if ("FEISHU".equals(type)) {
                if (o.has("code")) return o.optInt("code", 0) == 0;
                if (o.has("StatusCode")) return o.optInt("StatusCode", 0) == 0;
                return true;
            }
            if ("DINGTALK".equals(type) || "WECOM".equals(type)) {
                if (o.has("errcode")) return o.optInt("errcode", 0) == 0;
                return true;
            }
            if ("TELEGRAM".equals(type)) {
                return o.optBoolean("ok", true);
            }
            if ("BARK".equals(type)) {
                if (o.has("code")) return o.optInt("code", 200) == 200;
                return true;
            }
        } catch (Exception ignored) {}
        return true;
    }
}
