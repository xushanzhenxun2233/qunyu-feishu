package com.qunyu.feishu.core;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.ContactsContract;
import android.telephony.PhoneStateListener;
import android.telephony.TelephonyManager;

import com.qunyu.feishu.R;
import com.qunyu.feishu.guard.Guard;
import com.qunyu.feishu.guard.GuardEngine;
import com.qunyu.feishu.guard.GuardPrefs;
import com.qunyu.feishu.ui.MainActivity;

/**
 * 前台常驻服务：
 *  - 维持进程存活（常驻通知 + 看门狗闹钟 + root 守护脚本兜底）；
 *  - 注册电话状态监听，实现来电 / 未接来电转发；
 *  - 托管保活 / 邮件远控引擎（GuardEngine）。
 */
public class QyService extends Service implements GuardEngine.Host {
    public static volatile boolean alive = false;
    public static volatile long startedAt = 0;

    /** 向服务发送指令（启动 / 体检 / 检查邮箱 / 修复 / 停止守护等） */
    public static void startAction(Context c, String action) {
        try {
            Intent i = new Intent(c, QyService.class);
            i.setAction(action);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
        } catch (Throwable ignored) {}
    }

    /**
     * 外部远控入口（短信指令 / 互传指令 / 主力机 App 下发）：同步执行并返回回执文本。
     * 必须在后台线程调用（内部可能等待 root、悬浮窗延时 1 秒）。执行结果会自动发到「指令回执通道」。
     */
    public static String runCommand(Context c, String content) {
        if (content == null || content.trim().isEmpty()) return "";
        GuardEngine e = sEngine;
        if (e == null) {
            synchronized (QyService.class) {
                e = sEngine;
                if (e == null) {
                    Context app = c.getApplicationContext();
                    e = new GuardEngine(app, new GuardPrefs(app), null);
                    sEngine = e;
                }
            }
        }
        return e.runExternalCommand(content.trim());
    }

    private static final int NOTI_ID = 1001;

    private GuardPrefs gprefs;
    private GuardEngine engine;
    private static volatile GuardEngine sEngine;
    private Repo repo;
    private Handler handler;
    private TelephonyManager tm;
    private PhoneStateListener phoneListener;

    private int lastCallState = TelephonyManager.CALL_STATE_IDLE;
    private boolean isIncoming = false;
    private String savedNumber = "";
    private volatile String guardText = "";

    @Override
    public void onCreate() {
        super.onCreate();
        alive = true;
        startedAt = System.currentTimeMillis();
        gprefs = new GuardPrefs(this);
        repo = Repo.get(this);
        handler = new Handler(Looper.getMainLooper());
        startForeground(NOTI_ID, buildNotification(baseText()));
        registerPhoneListener();
        if (gprefs.running()) ensureEngine();
        scheduleWatchdog();
        repo.addListener(uiListener);
    }

    private final Runnable uiListener = new Runnable() {
        @Override
        public void run() {
            if (engine == null || !engine.isRunning()) updateNotification(baseText());
        }
    };

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent == null ? null : intent.getAction();
        if (Guard.ACTION_STOP.equals(a)) {
            gprefs.setRunning(false);
            stopEngine();
            stopForeground(true);
            stopSelf();
            return START_NOT_STICKY;
        }
        // 每次收到启动/看门狗指令都确保处于前台
        try {
            startForeground(NOTI_ID, buildNotification(currentText()));
        } catch (Throwable ignored) {}
        if (Guard.ACTION_START.equals(a) || a == null) {
            registerPhoneListener();
            if (gprefs.running()) ensureEngine();
        } else if (Guard.ACTION_RELOAD.equals(a)) {
            registerPhoneListener();
            if (NotifyListener.connected) {
                try { NotifyListener.requestRebindNow(this); } catch (Throwable ignored) {}
            }
            if (gprefs.running()) ensureEngine();
        } else if (Guard.ACTION_CHECK.equals(a)) {
            if (engine != null && engine.isRunning()) engine.doHealth(true);
        } else if (Guard.ACTION_CHECK_MAIL.equals(a)) {
            if (engine != null && engine.isRunning()) engine.kickMail();
        } else if (Guard.ACTION_REPAIR.equals(a)) {
            if (engine != null && engine.isRunning()) engine.doRepair();
        } else if (Guard.ACTION_TEST_MAIL.equals(a)) {
            if (engine != null && engine.isRunning()) engine.testMail();
        } else if (Guard.ACTION_STOP_GUARD.equals(a)) {
            stopEngine();
            updateNotification(baseText());
        }
        scheduleWatchdog();
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        alive = false;
        repo.removeListener(uiListener);
        unregisterPhoneListener();
        stopEngine();
        super.onDestroy();
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        scheduleWatchdog();
        super.onTaskRemoved(rootIntent);
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    // ---------------- GuardEngine.Host ----------------

    @Override
    public void updateGuardNotification(String text) {
        guardText = text == null ? "" : text;
        updateNotification(currentText());
    }

    private String baseText() {
        int n = repo.todayCount(null);
        String s = n > 0 ? ("转发守护中 · 今日已转发 " + n + " 条") : "转发守护中 · 等待短信 / 来电 / 通知";
        return s;
    }

    private String currentText() {
        if (engine != null && engine.isRunning() && guardText != null && !guardText.isEmpty()) return guardText;
        return baseText();
    }

    // ---------------- 通知 ----------------

    private Notification buildNotification(String text) {
        Intent i = new Intent(this, MainActivity.class);
        i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent pi = PendingIntent.getActivity(this, 0, i, flags);
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) b = new Notification.Builder(this, QyApp.CH_SERVICE);
        else b = new Notification.Builder(this);
        b.setSmallIcon(R.drawable.ic_stat_qy)
                .setContentTitle("群玉飞书")
                .setContentText(text == null || text.isEmpty() ? "转发守护中" : text)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setContentIntent(pi);
        return b.build();
    }

    private void updateNotification(final String text) {
        if (handler == null) return;
        handler.post(new Runnable() {
            @Override
            public void run() {
                if (!alive) return;
                try {
                    NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
                    if (nm != null) nm.notify(NOTI_ID, buildNotification(text));
                } catch (Throwable ignored) {}
            }
        });
    }

    // ---------------- 引擎 ----------------

    private synchronized void ensureEngine() {
        if (engine == null) engine = new GuardEngine(this, gprefs, this);
        sEngine = engine;
        if (!engine.isRunning()) engine.start();
    }

    private synchronized void stopEngine() {
        if (engine != null) {
            engine.stop();
            if (sEngine == engine) sEngine = null;
            engine = null;
        }
        guardText = "";
    }

    private void scheduleWatchdog() {
        try {
            AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Intent i = new Intent(this, WatchdogReceiver.class).setAction(Guard.ACTION_CHECK);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getBroadcast(this, 100, i, flags);
            long at = System.currentTimeMillis() + 60000L;
            boolean exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        } catch (Throwable ignored) {}
    }

    // ---------------- 电话状态监听 ----------------

    private void registerPhoneListener() {
        try {
            if (tm == null) tm = (TelephonyManager) getSystemService(Context.TELEPHONY_SERVICE);
            if (tm == null) return;
            if (phoneListener != null) {
                try { tm.listen(phoneListener, PhoneStateListener.LISTEN_NONE); } catch (Throwable ignored) {}
            }
            phoneListener = new PhoneStateListener() {
                @Override
                public void onCallStateChanged(int state, String phoneNumber) {
                    handleCallState(state, phoneNumber);
                }
            };
            tm.listen(phoneListener, PhoneStateListener.LISTEN_CALL_STATE);
        } catch (Throwable ignored) {}
    }

    private void unregisterPhoneListener() {
        try {
            if (tm != null && phoneListener != null) tm.listen(phoneListener, PhoneStateListener.LISTEN_NONE);
        } catch (Throwable ignored) {}
        phoneListener = null;
    }

    private void handleCallState(int state, String number) {
        if (state == lastCallState) {
            if (state == TelephonyManager.CALL_STATE_RINGING && number != null && !number.isEmpty()) savedNumber = number;
            return;
        }
        if (state == TelephonyManager.CALL_STATE_RINGING) {
            isIncoming = true;
            savedNumber = number == null ? "" : number;
            dispatchCall(savedNumber, "来电");
        } else if (state == TelephonyManager.CALL_STATE_OFFHOOK) {
            isIncoming = lastCallState == TelephonyManager.CALL_STATE_RINGING;
        } else if (state == TelephonyManager.CALL_STATE_IDLE) {
            if (lastCallState == TelephonyManager.CALL_STATE_RINGING) {
                dispatchCall(savedNumber, "未接来电");
            }
            isIncoming = false;
        }
        lastCallState = state;
    }

    private void dispatchCall(final String rawNumber, final String callType) {
        if (!repo.sourceOn(Model.CALL)) return;
        final String number = (rawNumber == null || rawNumber.trim().isEmpty()) ? "未知号码" : rawNumber.trim();
        final Context app = getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String contact = lookupContact(app, number);
                    Model.Msg m = new Model.Msg();
                    m.type = Model.CALL;
                    m.from = number;
                    m.callType = callType;
                    m.contact = contact;
                    m.content = callType + (contact.isEmpty() ? "" : " · " + contact);
                    m.time = System.currentTimeMillis();
                    Forwarder.dispatch(app, m);
                } catch (Throwable ignored) {}
            }
        }).start();
    }

    private static String lookupContact(Context ctx, String number) {
        if (number == null || number.isEmpty() || "未知号码".equals(number)) return "";
        Cursor c = null;
        try {
            Uri uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number));
            c = ctx.getContentResolver().query(uri, new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME}, null, null, null);
            if (c != null && c.moveToFirst()) {
                String n = c.getString(0);
                return n == null ? "" : n;
            }
        } catch (Throwable ignored) {
        } finally {
            if (c != null) try { c.close(); } catch (Throwable ignored) {}
        }
        return "";
    }
}
