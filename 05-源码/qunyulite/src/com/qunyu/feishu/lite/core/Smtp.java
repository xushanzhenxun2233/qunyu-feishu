package com.qunyu.feishu.lite.core;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * 极简 SMTP 客户端（纯 Java，无第三方依赖）。
 * 支持 SSL（465）、STARTTLS（587）、不加密（25）三种方式，AUTH LOGIN 认证，可选附件。
 * 来源于魈守护 Smtp 类的通用化改造，同时供转发通道（EMAIL）与保活模块的告警/回执邮件使用。
 */
public final class Smtp {
    public static final String DEFAULT_HOST = "smtp.qq.com";
    public static final int DEFAULT_PORT = 465;
    public static final String DISPLAY_NAME = "群玉飞书";

    private Smtp() {}

    /** 兼容旧调用的 QQ 邮箱发信 */
    public static void send(String user, String pass, String to, String subject, String body) throws IOException {
        send(DEFAULT_HOST, DEFAULT_PORT, "SSL", user, pass, user, to, subject, body, 25000);
    }

    public static void send(String host, int port, String security, String user, String pass,
                            String from, String to, String subject, String body) throws IOException {
        send(host, port, security, user, pass, from, to, subject, body, 25000);
    }

    public static void send(String host, int port, String security, String user, String pass,
                            String from, String to, String subject, String body, int timeoutMs) throws IOException {
        Session s = open(host, port, security, user, pass, timeoutMs);
        try {
            s.mailFrom(from);
            for (String rcpt : splitAddrs(to)) s.rcptTo(rcpt);
            s.data(buildMessage(from, to, subject, body));
        } finally {
            s.close();
        }
    }

    public static void sendAttachment(String user, String pass, String to, String subject,
                                      String body, byte[] data, String filename) throws IOException {
        sendAttachment(user, pass, to, subject, body, data, filename, "image/png");
    }

    public static void sendAttachment(String user, String pass, String to, String subject,
                                      String body, byte[] data, String filename, String mime) throws IOException {
        sendAttachment(DEFAULT_HOST, DEFAULT_PORT, "SSL", user, pass, user, to, subject, body, data, filename, mime);
    }

    public static void sendAttachment(String host, int port, String security, String user, String pass,
                                      String from, String to, String subject, String body,
                                      byte[] data, String filename, String mime) throws IOException {
        if (data == null || data.length == 0) throw new IOException("附件为空");
        Session s = open(host, port, security, user, pass, 120000);
        try {
            s.mailFrom(from);
            for (String rcpt : splitAddrs(to)) s.rcptTo(rcpt);
            s.data(buildAttachmentMessage(from, to, subject, body, data, filename, mime));
        } finally {
            s.close();
        }
    }

    // ---------------- 会话 ----------------

    private static class Session {
        Socket plain;
        SSLSocket ssl;
        BufferedReader br;
        BufferedWriter bw;

        void write(String line) throws IOException {
            bw.write(line);
            bw.write("\r\n");
            bw.flush();
        }

        /** EHLO 优先；部分服务器（如 QQ 邮箱）对不合规主机名回 502/500 时回退 HELO */
        void hello(String domain) throws IOException {
            write("EHLO " + domain);
            try {
                expect(250);
            } catch (IOException e) {
                write("HELO " + domain);
                expect(250);
            }
        }

        void expect(int code) throws IOException {
            while (true) {
                String line = br.readLine();
                if (line == null) throw new IOException("SMTP 连接断开");
                if (line.length() < 3) continue;
                int c;
                try {
                    c = Integer.parseInt(line.substring(0, 3));
                } catch (Exception e) {
                    continue;
                }
                boolean last = line.length() == 3 || line.charAt(3) != '-';
                if (last) {
                    if (c != code) throw new IOException("SMTP 错误(期望 " + code + "，实际 " + c + "): " + line);
                    return;
                }
            }
        }

        void mailFrom(String from) throws IOException {
            write("MAIL FROM:<" + from + ">");
            expect(250);
        }

        void rcptTo(String to) throws IOException {
            write("RCPT TO:<" + to + ">");
            expect(250);
        }

        void data(String message) throws IOException {
            write("DATA");
            expect(354);
            // 按 SMTP 规范做点透明处理：行首的 '.' 需要写成 '..'
            String safe = message.replace("\r\n.", "\r\n..");
            if (safe.startsWith(".")) safe = "." + safe;
            bw.write(safe);
            bw.write("\r\n.\r\n");
            bw.flush();
            expect(250);
        }

        void close() {
            try { write("QUIT"); } catch (Exception ignored) {}
            try { if (ssl != null) ssl.close(); } catch (Exception ignored) {}
            try { if (plain != null) plain.close(); } catch (Exception ignored) {}
        }
    }

    /**
     * 连接 SMTP 服务器时优先使用 IPv4：QQ 邮箱等服务器会对 IPv6 来源直接回
     * "502 Invalid input from <ipv6> to ..."，导致发信失败。仅在无 IPv4 记录时才用 IPv6。
     */
    private static void connectPreferV4(Socket sock, String host, int port, int timeoutMs) throws IOException {
        InetAddress[] all = InetAddress.getAllByName(host);
        InetAddress v4 = null;
        InetAddress any = null;
        for (int i = 0; i < all.length; i++) {
            InetAddress a = all[i];
            if (any == null) any = a;
            if (a instanceof Inet4Address) { v4 = a; break; }
        }
        InetAddress target = v4 != null ? v4 : any;
        if (target == null) throw new IOException("无法解析 SMTP 服务器地址: " + host);
        sock.connect(new InetSocketAddress(target, port), timeoutMs);
    }

    private static Session open(String host, int port, String security, String user, String pass, int timeoutMs) throws IOException {
        String sec = security == null ? "SSL" : security.toUpperCase(Locale.ROOT);
        Session s = new Session();
        try {
            if ("SSL".equals(sec)) {
                SSLSocket sock = (SSLSocket) SSLSocketFactory.getDefault().createSocket();
                connectPreferV4(sock, host, port, 15000);
                sock.setSoTimeout(timeoutMs);
                s.ssl = sock;
                s.br = new BufferedReader(new InputStreamReader(sock.getInputStream(), StandardCharsets.ISO_8859_1));
                s.bw = new BufferedWriter(new OutputStreamWriter(sock.getOutputStream(), StandardCharsets.ISO_8859_1));
                s.expect(220);
                s.hello("qunyufly.com");
            } else {
                Socket sock = new Socket();
                connectPreferV4(sock, host, port, 15000);
                sock.setSoTimeout(timeoutMs);
                s.plain = sock;
                s.br = new BufferedReader(new InputStreamReader(sock.getInputStream(), StandardCharsets.ISO_8859_1));
                s.bw = new BufferedWriter(new OutputStreamWriter(sock.getOutputStream(), StandardCharsets.ISO_8859_1));
                s.expect(220);
                s.hello("qunyufly.com");
                if ("STARTTLS".equals(sec)) {
                    s.write("STARTTLS");
                    s.expect(220);
                    SSLSocket ssl = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault())
                            .createSocket(sock, host, port, true);
                    ssl.setSoTimeout(timeoutMs);
                    ssl.startHandshake();
                    s.ssl = ssl;
                    s.br = new BufferedReader(new InputStreamReader(ssl.getInputStream(), StandardCharsets.ISO_8859_1));
                    s.bw = new BufferedWriter(new OutputStreamWriter(ssl.getOutputStream(), StandardCharsets.ISO_8859_1));
                    s.hello("qunyufly.com");
                }
            }
            if (user != null && !user.isEmpty()) {
                s.write("AUTH LOGIN");
                s.expect(334);
                s.write(b64(user));
                s.expect(334);
                s.write(b64(pass == null ? "" : pass));
                s.expect(235);
            }
            return s;
        } catch (IOException e) {
            try { if (s.ssl != null) s.ssl.close(); } catch (Exception ignored) {}
            try { if (s.plain != null) s.plain.close(); } catch (Exception ignored) {}
            throw e;
        }
    }

    // ---------------- 报文构造 ----------------

    public static String buildMessage(String from, String to, String subject, String body) {
        String date = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US).format(new Date());
        String b64body = mimeB64((body == null ? "" : body).getBytes(StandardCharsets.UTF_8));
        return "From: =?UTF-8?B?" + b64(DISPLAY_NAME) + "?= <" + from + ">\r\n" +
                "To: " + to + "\r\n" +
                "Subject: =?UTF-8?B?" + b64(subject) + "?=\r\n" +
                "Date: " + date + "\r\n" +
                "MIME-Version: 1.0\r\n" +
                "Content-Type: text/plain; charset=UTF-8\r\n" +
                "Content-Transfer-Encoding: base64\r\n" +
                "\r\n" + b64body;
    }

    public static String buildAttachmentMessage(String from, String to, String subject, String body,
                                                byte[] data, String filename, String mime) {
        String date = new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z", Locale.US).format(new Date());
        String b64body = mimeB64((body == null ? "" : body).getBytes(StandardCharsets.UTF_8));
        String b64file = mimeB64(data);
        String encodedName = "=?UTF-8?B?" + b64(filename) + "?=";
        String boundary = "----=_QunyuFeishuBoundary_7f3a";
        return "From: =?UTF-8?B?" + b64(DISPLAY_NAME) + "?= <" + from + ">\r\n" +
                "To: " + to + "\r\n" +
                "Subject: =?UTF-8?B?" + b64(subject) + "?=\r\n" +
                "Date: " + date + "\r\n" +
                "MIME-Version: 1.0\r\n" +
                "Content-Type: multipart/mixed; boundary=\"" + boundary + "\"\r\n" +
                "\r\n" +
                "--" + boundary + "\r\n" +
                "Content-Type: text/plain; charset=UTF-8\r\n" +
                "Content-Transfer-Encoding: base64\r\n" +
                "\r\n" + b64body + "\r\n" +
                "--" + boundary + "\r\n" +
                "Content-Type: " + mime + "; name=\"" + encodedName + "\"\r\n" +
                "Content-Transfer-Encoding: base64\r\n" +
                "Content-Disposition: attachment; filename=\"" + encodedName + "\"\r\n" +
                "\r\n" + b64file + "\r\n" +
                "--" + boundary + "--";
    }

    private static String mimeB64(byte[] raw) {
        return Base64.getMimeEncoder(76, "\r\n".getBytes(StandardCharsets.ISO_8859_1)).encodeToString(raw);
    }

    private static String b64(String s) {
        return Base64.getEncoder().encodeToString(s.getBytes(StandardCharsets.UTF_8));
    }

    public static List<String> splitAddrs(String to) {
        List<String> list = new ArrayList<String>();
        if (to == null) return list;
        for (String p : to.split("[,，;；\\s]+")) {
            String a = p.trim();
            if (!a.isEmpty()) list.add(a);
        }
        return list;
    }
}
