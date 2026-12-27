package com.qunyu.feishu.lite.core;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 本地数据仓库：通道、规则、转发记录、全局开关。
 * 存储于设备加密（DE）存储，保证 directBootAware 的服务在开机首次解锁前也能读取。
 */
public class Repo {
    private static final String SP_NAME = "qy_store";
    private static final int MAX_RECORDS = 200;
    private static Repo inst;

    private final SharedPreferences sp;
    private final List<Model.Channel> channels = new ArrayList<Model.Channel>();
    private final List<Model.Rule> rules = new ArrayList<Model.Rule>();
    private final JSONArray records = new JSONArray();
    private final JSONObject settings = new JSONObject();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<Runnable> listeners = new CopyOnWriteArrayList<Runnable>();

    public static synchronized Repo get(Context c) {
        if (inst == null) inst = new Repo(c.getApplicationContext());
        return inst;
    }

    private Repo(Context c) {
        Context de = c.createDeviceProtectedStorageContext();
        sp = de.getSharedPreferences(SP_NAME, Context.MODE_PRIVATE);
        load();
    }

    private void load() {
        channels.clear();
        rules.clear();
        try {
            JSONArray a = new JSONArray(sp.getString("channels", "[]"));
            for (int i = 0; i < a.length(); i++) channels.add(Model.Channel.fromJson(a.getJSONObject(i)));
        } catch (Exception ignored) {}
        try {
            JSONArray a = new JSONArray(sp.getString("rules", "[]"));
            for (int i = 0; i < a.length(); i++) rules.add(Model.Rule.fromJson(a.getJSONObject(i)));
        } catch (Exception ignored) {}
        try {
            JSONArray a = new JSONArray(sp.getString("records", "[]"));
            for (int i = 0; i < a.length(); i++) records.put(a.get(i));
        } catch (Exception ignored) {}
        try {
            JSONObject o = new JSONObject(sp.getString("settings", "{}"));
            java.util.Iterator<String> it = o.keys();
            while (it.hasNext()) {
                String k = it.next();
                settings.put(k, o.get(k));
            }
        } catch (Exception ignored) {}
    }

    // ---------------- 监听 ----------------

    public void addListener(Runnable r) {
        if (r != null && !listeners.contains(r)) listeners.add(r);
    }

    public void removeListener(Runnable r) {
        listeners.remove(r);
    }

    public void notifyChanged() {
        main.post(new Runnable() {
            @Override
            public void run() {
                for (Runnable r : listeners) {
                    try { r.run(); } catch (Throwable ignored) {}
                }
            }
        });
    }

    // ---------------- 通道 ----------------

    public synchronized List<Model.Channel> channels() {
        return new ArrayList<Model.Channel>(channels);
    }

    public synchronized Model.Channel findChannel(String id) {
        for (Model.Channel c : channels) if (c.id != null && c.id.equals(id)) return c;
        return null;
    }

    public synchronized void upsertChannel(Model.Channel ch) {
        if (ch.id == null || ch.id.isEmpty()) ch.id = newId("c");
        boolean found = false;
        for (int i = 0; i < channels.size(); i++) {
            if (channels.get(i).id.equals(ch.id)) {
                channels.set(i, ch);
                found = true;
                break;
            }
        }
        if (!found) channels.add(ch);
        persistChannels();
        notifyChanged();
    }

    public synchronized void removeChannel(String id) {
        for (int i = channels.size() - 1; i >= 0; i--) {
            if (channels.get(i).id.equals(id)) channels.remove(i);
        }
        for (Model.Rule r : rules) r.channels.remove(id);
        persistChannels();
        persistRules();
        notifyChanged();
    }

    private void persistChannels() {
        JSONArray a = new JSONArray();
        for (Model.Channel c : channels) a.put(c.toJson());
        sp.edit().putString("channels", a.toString()).apply();
    }

    // ---------------- 规则 ----------------

    public synchronized List<Model.Rule> rules() {
        return new ArrayList<Model.Rule>(rules);
    }

    public synchronized Model.Rule findRule(String id) {
        for (Model.Rule r : rules) if (r.id != null && r.id.equals(id)) return r;
        return null;
    }

    public synchronized void upsertRule(Model.Rule r) {
        if (r.id == null || r.id.isEmpty()) r.id = newId("r");
        boolean found = false;
        for (int i = 0; i < rules.size(); i++) {
            if (rules.get(i).id.equals(r.id)) {
                rules.set(i, r);
                found = true;
                break;
            }
        }
        if (!found) rules.add(r);
        persistRules();
        notifyChanged();
    }

    public synchronized void removeRule(String id) {
        for (int i = rules.size() - 1; i >= 0; i--) {
            if (rules.get(i).id.equals(id)) rules.remove(i);
        }
        persistRules();
        notifyChanged();
    }

    private void persistRules() {
        JSONArray a = new JSONArray();
        for (Model.Rule r : rules) a.put(r.toJson());
        sp.edit().putString("rules", a.toString()).apply();
    }

    public static String newId(String prefix) {
        return prefix + Long.toString(System.currentTimeMillis(), 36) + Integer.toString((int) (Math.random() * 1296), 36);
    }

    // ---------------- 记录 ----------------

    public synchronized List<Model.Record> records() {
        List<Model.Record> list = new ArrayList<Model.Record>();
        for (int i = 0; i < records.length(); i++) {
            JSONObject o = records.optJSONObject(i);
            if (o != null) list.add(Model.Record.fromJson(o));
        }
        return list;
    }

    public void addRecord(Model.Record r) {
        synchronized (this) {
            JSONArray next = new JSONArray();
            next.put(r.toJson());
            for (int i = 0; i < records.length() && i < MAX_RECORDS - 1; i++) next.put(records.opt(i));
            while (records.length() > 0) records.remove(0);
            for (int i = 0; i < next.length(); i++) records.put(next.opt(i));
            sp.edit().putString("records", records.toString()).apply();
        }
        notifyChanged();
    }

    public void clearRecords() {
        synchronized (this) {
            while (records.length() > 0) records.remove(0);
            sp.edit().putString("records", "[]").apply();
        }
        notifyChanged();
    }

    /** 今日某来源的转发条数 */
    public synchronized int todayCount(String type) {
        long start = todayStart();
        int n = 0;
        for (int i = 0; i < records.length(); i++) {
            JSONObject o = records.optJSONObject(i);
            if (o == null) continue;
            if (o.optLong("t", 0) >= start && (type == null || type.equals(o.optString("type")))) n++;
        }
        return n;
    }

    public synchronized long lastRecordTime() {
        JSONObject o = records.optJSONObject(0);
        return o == null ? 0 : o.optLong("t", 0);
    }

    private static long todayStart() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    // ---------------- 设置 ----------------

    public synchronized boolean sourceOn(String type) {
        return settings.optBoolean("on_" + type, true);
    }

    public void setSourceOn(String type, boolean on) {
        synchronized (this) {
            try { settings.put("on_" + type, on); } catch (Exception ignored) {}
            persistSettings();
        }
        notifyChanged();
    }

    public synchronized String deviceName() {
        String v = settings.optString("device", "");
        if (v == null || v.trim().isEmpty()) {
            String m = Build.MODEL == null ? "Android" : Build.MODEL;
            return m;
        }
        return v;
    }

    public void setDeviceName(String name) {
        synchronized (this) {
            try { settings.put("device", name == null ? "" : name.trim()); } catch (Exception ignored) {}
            persistSettings();
        }
        notifyChanged();
    }

    /** 0 跟随系统 / 1 浅色 / 2 深色 */
    public synchronized int themeMode() {
        return settings.optInt("theme", 0);
    }

    public void setThemeMode(int mode) {
        synchronized (this) {
            try { settings.put("theme", mode); } catch (Exception ignored) {}
            persistSettings();
        }
        notifyChanged();
    }

    private void persistSettings() {
        sp.edit().putString("settings", settings.toString()).apply();
    }

    /** 远程控制方式：channel = 通过选定的转发平台下发（默认）；http = 局域网直连；email 视作 channel */
    public synchronized String remoteMode() {
        String v = settings.optString("remote_mode", "channel");
        return "http".equals(v) ? "http" : "channel";
    }

    public void setRemoteMode(String mode) {
        synchronized (this) {
            try { settings.put("remote_mode", "http".equals(mode) ? "http" : "channel"); } catch (Exception ignored) {}
            persistSettings();
        }
        notifyChanged();
    }

    /** 局域网直连：旧手机地址（IP 或 IP:端口） */
    public synchronized String remoteHost() { return settings.optString("remote_host", ""); }
    public void setRemoteHost(String v) {
        synchronized (this) {
            try { settings.put("remote_host", v == null ? "" : v.trim()); } catch (Exception ignored) {}
            persistSettings();
        }
        notifyChanged();
    }

    /** 局域网直连：旧手机「网络远控令牌」 */
    public synchronized String remoteToken() { return settings.optString("remote_token", ""); }
    public void setRemoteToken(String v) {
        synchronized (this) {
            try { settings.put("remote_token", v == null ? "" : v.trim()); } catch (Exception ignored) {}
            persistSettings();
        }
        notifyChanged();
    }

    /** 邮箱下发：旧手机的指令邮箱 */
    public synchronized String oldEmail() { return settings.optString("old_email", ""); }
    public void setOldEmail(String v) {
        synchronized (this) {
            try { settings.put("old_email", v == null ? "" : v.trim()); } catch (Exception ignored) {}
            persistSettings();
        }
        notifyChanged();
    }

    /** 邮箱下发：用哪个已配置的「邮件 SMTP」通道作为发件账号 */
    public synchronized String emailChannelId() { return settings.optString("email_channel", ""); }
    public void setEmailChannelId(String v) {
        synchronized (this) {
            try { settings.put("email_channel", v == null ? "" : v.trim()); } catch (Exception ignored) {}
            persistSettings();
        }
        notifyChanged();
    }

    /** 远程控制：旧手机（备用机全功能版）的手机号（旧版短信指令方式保留兼容，不再使用） */
    public synchronized String oldPhone() {
        return settings.optString("old_phone", "");
    }

    public void setOldPhone(String phone) {
        synchronized (this) {
            try { settings.put("old_phone", phone == null ? "" : phone.trim()); } catch (Exception ignored) {}
            persistSettings();
        }
        notifyChanged();
    }

    /** 远程控制：发送指令使用的卡槽（0 默认 / 1 卡1 / 2 卡2） */
    public synchronized int oldSlot() {
        return settings.optInt("old_slot", 0);
    }

    public void setOldSlot(int slot) {
        synchronized (this) {
            try { settings.put("old_slot", Math.max(0, Math.min(2, slot))); } catch (Exception ignored) {}
            persistSettings();
        }
        notifyChanged();
    }

    /** 验证码助手（默认开启）：识别通知 / 短信 / 转发来的验证码并弹出「一键填充」 */
    public synchronized boolean codeFill() {
        return settings.optBoolean("code_fill", true);
    }

    public void setCodeFill(boolean on) {
        synchronized (this) {
            try { settings.put("code_fill", on); } catch (Exception ignored) {}
            persistSettings();
        }
        notifyChanged();
    }

    public synchronized String lastCode() {
        return sp.getString("last_code", "");
    }

    public void setLastCode(String code) {
        sp.edit().putString("last_code", code == null ? "" : code).apply();
    }

    /** 首次启动的用户协议是否已同意 */
    public boolean agreed() {
        return sp.getBoolean("user_agreed", false);
    }

    public void setAgreed(boolean v) {
        sp.edit().putBoolean("user_agreed", v).apply();
    }

    public static String agoText(long t) {
        if (t <= 0) return "—";
        long d = System.currentTimeMillis() - t;
        if (d < 0) d = 0;
        if (d < 60000) return "刚刚";
        if (d < 3600000) return (d / 60000) + " 分钟前";
        if (d < 86400000L) return (d / 3600000) + " 小时前";
        return (d / 86400000L) + " 天前";
    }
}
