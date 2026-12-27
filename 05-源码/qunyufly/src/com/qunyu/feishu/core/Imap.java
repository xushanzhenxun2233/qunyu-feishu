package com.qunyu.feishu.core;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * 极简 IMAP 客户端（纯 Java）。
 * 在魈守护 Imap 类基础上增强：
 *  - 支持 IMAP IDLE（RFC 2177）：连接保持期间服务器推送新邮件，实现“收到指令邮件立即执行”；
 *  - 可配置服务器地址/端口；
 *  - 支持外部中断（abort）以立即响应“手动检查邮箱”。
 */
public class Imap {
    public static final String DEFAULT_HOST = "imap.qq.com";
    public static final int DEFAULT_PORT = 993;

    public static class Mail {
        public String uid = "";
        public String from = "";
        public String subject = "";
        public String text = "";
    }

    private static final Pattern LITERAL = Pattern.compile("\\{(\\d+)\\}$");

    private final String host;
    private final int port;
    private final String user;
    private final String pass;
    private SSLSocket sock;
    private InputStream in;
    private OutputStream out;
    private int seq = 0;
    private volatile boolean aborted = false;

    public Imap(String user, String pass) {
        this(DEFAULT_HOST, DEFAULT_PORT, user, pass);
    }

    public Imap(String host, int port, String user, String pass) {
        this.host = host;
        this.port = port;
        this.user = user;
        this.pass = pass;
    }

    public void connect() throws IOException {
        SSLSocketFactory f = (SSLSocketFactory) SSLSocketFactory.getDefault();
        SSLSocket s = (SSLSocket) f.createSocket();
        s.connect(new InetSocketAddress(host, port), 15000);
        s.setSoTimeout(25000);
        sock = s;
        in = new BufferedInputStream(sock.getInputStream());
        out = sock.getOutputStream();
        String greet = readLine();
        if (greet == null || !greet.startsWith("* OK")) {
            throw new IOException("IMAP 握手失败: " + greet);
        }
        Resp r = cmd("LOGIN " + q(user) + " " + q(pass));
        if (!r.ok) throw new IOException("IMAP 登录失败: " + firstLine(r.text));
        r = cmd("SELECT \"INBOX\"");
        if (!r.ok) throw new IOException("打开收件箱失败: " + firstLine(r.text));
    }

    /** 外部中断：直接关闭底层 socket，使阻塞中的读操作立即抛出异常 */
    public void abort() {
        aborted = true;
        try { if (sock != null) sock.close(); } catch (Exception ignored) {}
    }

    public boolean isAborted() {
        return aborted;
    }

    public void close() {
        try {
            if (sock != null && !aborted) cmd("LOGOUT");
        } catch (Exception ignored) {}
        try { if (sock != null) sock.close(); } catch (Exception ignored) {}
        sock = null;
    }

    public List<String> unseenUids() throws IOException {
        Resp r = cmd("UID SEARCH UNSEEN");
        if (!r.ok) throw new IOException("搜索未读失败: " + firstLine(r.text));
        List<String> uids = new ArrayList<String>();
        for (String line : r.text.split("\n")) {
            if (line.startsWith("* SEARCH")) {
                String rest = line.substring(8).trim();
                if (rest.isEmpty()) continue;
                for (String s : rest.split("\\s+")) {
                    if (s.matches("\\d+")) uids.add(s);
                }
            }
        }
        return uids;
    }

    public Mail fetch(String uid) throws IOException {
        Resp fr = cmd("UID FETCH " + uid + " (BODY.PEEK[])");
        if (!fr.ok || fr.literals.isEmpty()) return null;
        byte[] raw = fr.literals.get(0);
        Mime.Parsed m = Mime.parse(raw);
        Mail mail = new Mail();
        mail.uid = uid;
        mail.from = m.from;
        mail.subject = m.subject;
        mail.text = m.text;
        return mail;
    }

    public void markSeen(String uid) {
        try {
            cmd("UID STORE " + uid + " +FLAGS (\\Seen)");
        } catch (Exception ignored) {}
    }

    /**
     * 进入 IDLE 并等待新邮件事件（EXISTS / RECENT / EXPUNGE）。
     * 最多等待 sliceMs 毫秒；期间服务器推送任何邮箱变化都会立刻返回 true。
     * 服务器不支持 IDLE 时抛出 IOException("IDLE_NOT_SUPPORTED")。
     */
    public boolean idleOnce(long sliceMs) throws IOException {
        if (aborted) throw new IOException("aborted");
        seq++;
        final String tag = "A" + seq;
        out.write((tag + " IDLE\r\n").getBytes(StandardCharsets.ISO_8859_1));
        out.flush();
        int oldTimeout = sock.getSoTimeout();
        sock.setSoTimeout((int) Math.max(1000, Math.min(sliceMs, Integer.MAX_VALUE)));
        boolean event = false;
        boolean started = false;
        try {
            while (true) {
                String line = readLine();
                if (line == null) throw new IOException("IMAP 连接断开");
                if (!started) {
                    if (line.startsWith("+")) {
                        started = true;
                        continue;
                    }
                    if (line.startsWith(tag + " ")) {
                        // 服务器直接拒绝 IDLE（如 BAD/NO）
                        throw new IOException("IDLE_NOT_SUPPORTED: " + line);
                    }
                    continue;
                }
                if (line.startsWith("* ") && (line.contains(" EXISTS") || line.contains(" RECENT") || line.contains(" EXPUNGE"))) {
                    event = true;
                    break;
                }
                if (line.startsWith("BYE")) throw new IOException("IMAP 连接被服务器关闭: " + line);
            }
        } catch (SocketTimeoutException te) {
            // 时间片内没有新邮件，正常结束本次 IDLE
        } finally {
            try { sock.setSoTimeout(Math.max(5000, oldTimeout)); } catch (Exception ignored) {}
        }
        // 结束 IDLE：发送 DONE 并读取到标签行
        try {
            out.write("DONE\r\n".getBytes(StandardCharsets.ISO_8859_1));
            out.flush();
            while (true) {
                String line = readLine();
                if (line == null) break;
                if (line.startsWith(tag + " ")) break;
            }
        } catch (SocketTimeoutException te) {
            throw new IOException("IDLE 结束超时");
        }
        return event;
    }

    private static class Resp {
        boolean ok;
        String text = "";
        List<byte[]> literals = new ArrayList<byte[]>();
    }

    private Resp cmd(String command) throws IOException {
        if (aborted) throw new IOException("aborted");
        seq++;
        String tag = "A" + seq;
        out.write((tag + " " + command + "\r\n").getBytes(StandardCharsets.ISO_8859_1));
        out.flush();
        Resp resp = new Resp();
        StringBuilder sb = new StringBuilder();
        while (true) {
            String line = readLine();
            if (line == null) throw new IOException("IMAP 连接断开");
            sb.append(line).append("\n");
            Matcher m = LITERAL.matcher(line);
            if (m.find()) {
                int n = Integer.parseInt(m.group(1));
                resp.literals.add(readFully(n));
                continue;
            }
            if (line.startsWith(tag + " ")) {
                resp.ok = line.startsWith(tag + " OK");
                break;
            }
        }
        resp.text = sb.toString();
        return resp;
    }

    private String readLine() throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int c;
        boolean any = false;
        while ((c = in.read()) != -1) {
            any = true;
            if (c == '\n') break;
            if (c != '\r') b.write(c);
        }
        if (!any) return null;
        return new String(b.toByteArray(), StandardCharsets.ISO_8859_1);
    }

    private byte[] readFully(int n) throws IOException {
        byte[] data = new byte[n];
        int off = 0;
        while (off < n) {
            int k = in.read(data, off, n - off);
            if (k < 0) throw new IOException("IMAP 数据不完整");
            off += k;
        }
        return data;
    }

    private static String q(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private static String firstLine(String s) {
        if (s == null) return "";
        int i = s.indexOf('\n');
        return i < 0 ? s : s.substring(0, i);
    }
}
