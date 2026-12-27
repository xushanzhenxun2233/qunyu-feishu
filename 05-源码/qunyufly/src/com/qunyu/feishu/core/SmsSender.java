package com.qunyu.feishu.core;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.telephony.SmsManager;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** 用本机短信转发（支持指定卡槽 1/2）。 */
public final class SmsSender {
    private SmsSender() {}

    /** 系统发送结果广播（仅本应用内动态注册接收） */
    public static final String ACTION_SMS_SENT = "com.qunyu.feishu.action.SMS_SENT";

    private static SmsManager manager(Context ctx, int slot) {
        SmsManager sm;
        if (slot > 0) {
            int subId = -1;
            try {
                SubscriptionManager smr = (SubscriptionManager) ctx.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
                if (smr != null) {
                    List<SubscriptionInfo> list = smr.getActiveSubscriptionInfoList();
                    if (list != null) {
                        for (SubscriptionInfo si : list) {
                            if (si.getSimSlotIndex() == slot - 1) {
                                subId = si.getSubscriptionId();
                                break;
                            }
                        }
                    }
                }
            } catch (Exception ignored) {}
            sm = subId > 0 ? SmsManager.getSmsManagerForSubscriptionId(subId) : SmsManager.getDefault();
        } else {
            sm = SmsManager.getDefault();
        }
        return sm;
    }

    private static List<String> destinations(String mobiles) {
        List<String> out = new ArrayList<String>();
        if (mobiles == null) return out;
        for (String dest : mobiles.split("[,，;；\\s]+")) {
            String d = dest.trim();
            if (!d.isEmpty()) out.add(d);
        }
        return out;
    }

    /** 只提交不等待结果（转发等非关键路径使用） */
    public static void send(Context ctx, String mobiles, String content, int slot) {
        SmsManager sm = manager(ctx, slot);
        ArrayList<String> parts = sm.divideMessage(content);
        for (String d : destinations(mobiles)) {
            sm.sendMultipartTextMessage(d, null, parts, null, null);
        }
    }

    /**
     * 同步发送并等待系统返回每个号码的真实发送结果（sentIntent 回调）。
     * 返回 null 表示全部发送成功；否则返回失败原因（含号码与错误说明）。
     *
     * 注意：ColorOS 在锁屏（keyguard 未解除）时会直接拒绝 SEND_SMS（behind keyguard, reject it!），
     * 所以调用前必须先由调用方确保已解锁到桌面，否则这里会收到 SecurityException / 失败回调。
     */
    public static String sendSync(Context ctx, String mobiles, String content, int slot, long timeoutMs) {
        final List<String> dests = destinations(mobiles);
        if (dests.isEmpty()) return "没有有效的收件号码";
        SmsManager sm = manager(ctx, slot);
        final ArrayList<String> parts = sm.divideMessage(content);
        if (parts == null || parts.isEmpty()) return "短信内容为空";
        final int total = dests.size() * parts.size();
        final CountDownLatch latch = new CountDownLatch(total);
        final List<String> errors = Collections.synchronizedList(new ArrayList<String>());

        final BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context c, Intent intent) {
                String d = intent.getStringExtra("dest");
                int code = getResultCode();
                int err = 0;
                try {
                    Bundle b = intent.getExtras();
                    if (b != null) err = b.getInt("android.telephony.extra.SMS_ERROR_CODE", 0);
                } catch (Throwable ignored) {}
                if (code != Activity.RESULT_OK) {
                    errors.add((d == null || d.isEmpty() ? "收件人" : d) + "：" + describe(code, err));
                }
                latch.countDown();
            }
        };
        IntentFilter filter = new IntentFilter(ACTION_SMS_SENT);
        try {
            if (Build.VERSION.SDK_INT >= 33) ctx.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
            else ctx.registerReceiver(receiver, filter);
        } catch (Throwable t) {
            return "无法注册发送结果监听: " + t.getMessage();
        }
        try {
            // 先启动 root 自动点弹窗脚本（独立 root 进程，不受应用被 ColorOS 冻结影响）
            startAutoConfirm();
            int req = 4100;
            for (String d : dests) {
                ArrayList<PendingIntent> sentList = new ArrayList<PendingIntent>();
                for (int i = 0; i < parts.size(); i++) {
                    Intent sent = new Intent(ACTION_SMS_SENT).setPackage(ctx.getPackageName());
                    sent.putExtra("dest", d);
                    int flags = PendingIntent.FLAG_ONE_SHOT
                            | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
                    sentList.add(PendingIntent.getBroadcast(ctx, req++, sent, flags));
                }
                try {
                    sm.sendMultipartTextMessage(d, null, parts, sentList, null);
                } catch (Throwable t) {
                    for (int i = 0; i < parts.size(); i++) {
                        errors.add(d + "：" + describeException(t));
                        latch.countDown();
                    }
                }
            }
            try {
                latch.await(timeoutMs, TimeUnit.MILLISECONDS);
            } catch (InterruptedException ignored) {}
        } finally {
            try { ctx.unregisterReceiver(receiver); } catch (Throwable ignored) {}
        }
        if (latch.getCount() > 0) {
            return "等待系统发送回执超时（" + (timeoutMs / 1000) + " 秒），短信可能未发出";
        }
        if (!errors.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (String e : errors) {
                if (sb.length() > 0) sb.append("；");
                sb.append(e);
            }
            return sb.toString();
        }
        return null;
    }

    /**
     * ColorOS 对第三方应用发短信会弹出系统确认框（com.oplus.securitypermission 的 "Permission Intercept" 窗口：
     * 「“群玉飞书”将发短信至 10010  内容：…  [取消（7）] [发送]」，7 秒不点就自动取消）。
     * 这里用独立 root shell 循环检测该弹窗，一出现就用键盘事件（TAB 聚焦到「发送」+ ENTER 确认）点掉：
     * 键盘事件不会像坐标 tap 那样在弹窗消失瞬间点到下面的桌面 App 图标，更安全。
     */
    private static void startAutoConfirm() {
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    // 焦点顺序：topPanel → 取消(button2) → 发送(button1)，两次 TAB 后 ENTER 即「发送」
                    String cmd = "i=0; while [ $i -lt 60 ]; do "
                            + "if dumpsys window 2>/dev/null | grep -q \"Permission Intercept\"; then "
                            + "input keyevent 61; sleep 0.06; input keyevent 61; sleep 0.06; input keyevent 66; "
                            + "sleep 0.25; "
                            + "dumpsys window 2>/dev/null | grep -q \"Permission Intercept\" && input keyevent 66; "
                            + "fi; sleep 0.15; i=$((i+1)); done";
                    com.qunyu.feishu.guard.Root.exec(cmd);
                } catch (Throwable ignored) {}
            }
        }, "qy-sms-confirm");
        t.setDaemon(true);
        t.start();
    }

    private static String describeException(Throwable t) {
        String msg = t == null ? "" : String.valueOf(t.getMessage());
        if (t instanceof SecurityException || msg.contains("Permission Denial") || msg.contains("SEND_SMS")) {
            return "系统拒绝发送（多为锁屏状态下 ColorOS 禁止发短信，或未授予短信权限）";
        }
        return msg.isEmpty() ? t.getClass().getSimpleName() : msg;
    }

    /** 系统短信发送结果码 → 中文说明 */
    private static String describe(int code, int err) {
        String suffix = err != 0 ? "，错误码 " + err : "";
        switch (code) {
            case SmsManager.RESULT_ERROR_GENERIC_FAILURE:
                return "发送失败（通用错误" + suffix + "）";
            case SmsManager.RESULT_ERROR_RADIO_OFF:
                return "飞行模式或射频已关闭";
            case SmsManager.RESULT_ERROR_NULL_PDU:
                return "短信内容为空（PDU 为空）";
            case SmsManager.RESULT_ERROR_NO_SERVICE:
                return "无蜂窝信号/无服务";
            case SmsManager.RESULT_ERROR_LIMIT_EXCEEDED:
                return "超出短信发送条数限制";
            case SmsManager.RESULT_ERROR_FDN_CHECK_FAILURE:
                return "固定拨号（FDN）限制";
            case SmsManager.RESULT_ERROR_SHORT_CODE_NOT_ALLOWED:
                return "短号码被系统禁止发送";
            case SmsManager.RESULT_ERROR_SHORT_CODE_NEVER_ALLOWED:
                return "短号码被永久禁止发送";
            case 11:
                return "参数无效";
            case 12:
                return "网络错误";
            case 13:
                return "系统错误";
            default:
                return "发送失败（结果码 " + code + suffix + "）";
        }
    }
}
