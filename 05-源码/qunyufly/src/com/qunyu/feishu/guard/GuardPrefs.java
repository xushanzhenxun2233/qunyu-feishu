package com.qunyu.feishu.guard;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 保活 / 远控模块配置存储（设备加密 DE 存储，开机首次解锁前也可读写）。
 * 键名沿用原「魈守护」的 guard.xml，老用户的配置可平滑迁移。
 */
public class GuardPrefs {
    private final SharedPreferences sp;

    public GuardPrefs(Context c) {
        Context de = c.createDeviceProtectedStorageContext();
        sp = de.getSharedPreferences("guard", Context.MODE_PRIVATE);
        migrateFromCeIfNeeded(c, sp);
        migratePinEnc(sp);
    }

    private static synchronized void migratePinEnc(SharedPreferences sp) {
        try {
            String v = sp.getString("pin", "");
            if (v != null && !v.isEmpty() && !Secret.isEncrypted(v)) {
                sp.edit().putString("pin", Secret.enc(v)).commit();
            }
        } catch (Throwable ignored) {}
    }

    @SuppressWarnings("unchecked")
    private static synchronized void migrateFromCeIfNeeded(Context c, SharedPreferences deSp) {
        try {
            if (deSp.getBoolean("de_migrated", false)) return;
            SharedPreferences ce;
            try {
                ce = c.getSharedPreferences("guard", Context.MODE_PRIVATE);
            } catch (Throwable t) {
                return;
            }
            SharedPreferences.Editor ed = deSp.edit();
            Map<String, ?> all = ce.getAll();
            if (all != null) {
                for (Map.Entry<String, ?> e : all.entrySet()) {
                    String k = e.getKey();
                    Object v = e.getValue();
                    if (k == null || "de_migrated".equals(k)) continue;
                    if (v instanceof String) ed.putString(k, (String) v);
                    else if (v instanceof Boolean) ed.putBoolean(k, (Boolean) v);
                    else if (v instanceof Integer) ed.putInt(k, (Integer) v);
                    else if (v instanceof Long) ed.putLong(k, (Long) v);
                    else if (v instanceof Float) ed.putFloat(k, (Float) v);
                    else if (v instanceof Set) ed.putStringSet(k, (Set<String>) v);
                }
            }
            ed.putBoolean("de_migrated", true);
            ed.commit();
        } catch (Throwable ignored) {}
    }

    public String email() { return sp.getString("email", ""); }

    public void setEmail(String v) {
        String old = email();
        SharedPreferences.Editor e = sp.edit().putString("email", v);
        if (!old.equals(v)) e.remove("uids").remove("last_uid").remove("last_uid_email");
        e.apply();
    }

    public long lastUid(String email) {
        if (!email.equals(sp.getString("last_uid_email", ""))) return 0;
        return sp.getLong("last_uid", 0);
    }

    public boolean hasBaseline(String email) {
        return email.equals(sp.getString("last_uid_email", ""));
    }

    public void setLastUid(String email, long uid) {
        sp.edit().putString("last_uid_email", email).putLong("last_uid", uid).apply();
    }

    public String code() { return sp.getString("code", ""); }
    public void setCode(String v) { sp.edit().putString("code", v).apply(); }

    public String allowFrom() { return sp.getString("allow_from", ""); }
    public void setAllowFrom(String v) { sp.edit().putString("allow_from", v).apply(); }

    /** 短信指令授权号码（多个用逗号分隔；留空则只信任「设备互传」通道的对端号码） */
    public String cmdFrom() { return sp.getString("cmd_from", ""); }
    public void setCmdFrom(String v) { sp.edit().putString("cmd_from", v).apply(); }

    /** 指令回执转发到的通道 id（可空：只用邮件 / 短信回执） */
    public String replyChannel() { return sp.getString("reply_channel", ""); }
    public void setReplyChannel(String v) { sp.edit().putString("reply_channel", v).apply(); }

    /** 局域网 HTTP 远控端口（默认 18876） */
    public int httpPort() {
        try {
            int p = Integer.parseInt(sp.getString("http_port", "18876").trim());
            return (p >= 1024 && p <= 65535) ? p : 18876;
        } catch (Exception e) {
            return 18876;
        }
    }
    public void setHttpPort(int p) { sp.edit().putString("http_port", String.valueOf(p)).apply(); }

    /** 局域网 HTTP 远控令牌（首次读取时自动生成 8 位十六进制，防止局域网内他人随意下发指令） */
    public String httpToken() {
        String t = sp.getString("http_token", "");
        if (t == null || t.trim().isEmpty()) {
            t = Long.toHexString(new java.util.Random().nextLong() & 0xFFFFFFFFL);
            if (t.length() < 8) t = ("00000000" + t).substring(t.length());
            sp.edit().putString("http_token", t).apply();
        }
        return t;
    }
    public void setHttpToken(String t) { sp.edit().putString("http_token", t == null ? "" : t.trim()).apply(); }

    /** 是否开启局域网 HTTP 远控服务（默认开启，仅局域网可达 + 令牌校验） */
    public boolean httpEnabled() { return sp.getBoolean("http_enabled", true); }
    public void setHttpEnabled(boolean v) { sp.edit().putBoolean("http_enabled", v).apply(); }

    /**
     * 锁屏密码 / SIM PIN 的出厂默认值。
     * 本仓库不包含任何真实密码：默认留空（需使用者自行在设置页填写一次）。
     * 若想编译出带默认值的包，可自行把下面的常量改成你的 PIN。
     */
    public static final String DEFAULT_PIN = "";

    public String pin() {
        String v = Secret.dec(sp.getString("pin", ""));
        return v.isEmpty() ? DEFAULT_PIN : v;
    }
    public boolean hasPin() { return !pin().isEmpty(); }
    public void setPin(String v) { sp.edit().putString("pin", Secret.enc(v)).commit(); }

    /** SIM 卡 PIN 码（开机自动解锁 SIM 用，加密存储；未设置时使用默认值） */
    public String simPin() {
        String v = Secret.dec(sp.getString("sim_pin", ""));
        return v.isEmpty() ? DEFAULT_PIN : v;
    }
    public void setSimPin(String v) { sp.edit().putString("sim_pin", Secret.enc(v)).commit(); }

    /** SIM PIN 自动解锁总开关（本地开机 / 本地重启 / 远程重启都生效，默认开启） */
    public boolean simAutoUnlock() { return sp.getBoolean("sim_auto_unlock", true); }
    public void setSimAutoUnlock(boolean v) { sp.edit().putBoolean("sim_auto_unlock", v).commit(); }

    /** 远程拍照是否在本机应用私有目录留存（默认关闭，照片只走回执通道，不落盘不进相册） */
    public boolean savePhotoLocal() { return sp.getBoolean("save_photo_local", false); }
    public void setSavePhotoLocal(boolean v) { sp.edit().putBoolean("save_photo_local", v).commit(); }

    public boolean pendingRemoteUnlock() { return sp.getBoolean("pending_remote_unlock", false); }
    public void setPendingRemoteUnlock(boolean v) { sp.edit().putBoolean("pending_remote_unlock", v).commit(); }

    public int savedTimeout() { return sp.getInt("saved_timeout", 0); }
    public void setSavedTimeout(int v) { sp.edit().putInt("saved_timeout", v).apply(); }

    public int intervalMin() {
        try {
            return Math.max(1, Integer.parseInt(sp.getString("interval_min", "3").trim()));
        } catch (Exception e) {
            return 3;
        }
    }
    public void setIntervalMin(int v) { sp.edit().putString("interval_min", String.valueOf(v)).apply(); }

    public boolean autoRepair() { return sp.getBoolean("auto_repair", true); }
    public void setAutoRepair(boolean v) { sp.edit().putBoolean("auto_repair", v).apply(); }

    public boolean alertMail() { return sp.getBoolean("alert_mail", true); }
    public void setAlertMail(boolean v) { sp.edit().putBoolean("alert_mail", v).apply(); }

    public boolean replyMail() { return sp.getBoolean("reply_mail", true); }
    public void setReplyMail(boolean v) { sp.edit().putBoolean("reply_mail", v).apply(); }

    /** IMAP IDLE 实时收取（默认开启）：收到指令邮件立即执行 */
    public boolean idle() { return sp.getBoolean("idle", true); }
    public void setIdle(boolean v) { sp.edit().putBoolean("idle", v).apply(); }

    /** 执行远控指令前可选的原生顶部轻提示（默认关闭，绝不拉起主程序前台） */
    public boolean overlay() { return sp.getBoolean("overlay", false); }
    public void setOverlay(boolean v) { sp.edit().putBoolean("overlay", v).apply(); }

    public boolean running() { return sp.getBoolean("running", false); }
    public void setRunning(boolean v) { sp.edit().putBoolean("running", v).apply(); }

    public long lastCheck() { return sp.getLong("last_check", 0); }
    public void setLastCheck(long v) { sp.edit().putLong("last_check", v).apply(); }

    public String lastStatus() { return sp.getString("last_status", "尚未体检"); }
    public void setLastStatus(String v) { sp.edit().putString("last_status", v).apply(); }

    public long lastMailCheck() { return sp.getLong("last_mail_check", 0); }
    public void setLastMailCheck(long v) { sp.edit().putLong("last_mail_check", v).apply(); }

    public String lastMailResult() { return sp.getString("last_mail_result", "尚未检查"); }
    public void setLastMailResult(String v) { sp.edit().putString("last_mail_result", v).apply(); }

    public String log() { return sp.getString("log", ""); }

    public synchronized void addLog(String line) {
        String ts = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.CHINA).format(new Date());
        String all = ts + "  " + line + "\n" + sp.getString("log", "");
        if (all.length() > 12000) all = all.substring(0, 12000);
        sp.edit().putString("log", all).apply();
    }

    public synchronized void clearLog() {
        sp.edit().putString("log", "").apply();
    }

    public boolean isProcessedUid(String uid) {
        String s = "," + sp.getString("uids", "") + ",";
        return s.contains("," + uid + ",");
    }

    public synchronized void addProcessedUid(String uid) {
        String s = sp.getString("uids", "");
        if (s.isEmpty()) {
            s = uid;
        } else {
            String[] arr = s.split(",");
            StringBuilder sb = new StringBuilder(uid);
            int start = Math.max(0, arr.length - 199);
            for (int i = start; i < arr.length; i++) sb.append(',').append(arr[i]);
            s = sb.toString();
        }
        sp.edit().putString("uids", s).apply();
    }
}
