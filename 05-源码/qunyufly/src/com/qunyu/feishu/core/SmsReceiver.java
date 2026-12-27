package com.qunyu.feishu.core;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Telephony;
import android.telephony.SmsMessage;

/**
 * 短信广播接收器（参考 SmsForwarder 的 SmsReceiver）：解析多段短信 → 组装 Msg → 交给 Forwarder。
 */
public class SmsReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(final Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        if (!Telephony.Sms.Intents.SMS_RECEIVED_ACTION.equals(intent.getAction())) return;
        final PendingResult pending = goAsync();
        final Context app = context.getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    handle(app, intent);
                } catch (Throwable ignored) {
                } finally {
                    try { pending.finish(); } catch (Throwable ignored) {}
                }
            }
        }).start();
    }

    private void handle(Context ctx, Intent intent) {
        StringBuilder body = new StringBuilder();
        String from = "";
        long time = 0;
        SmsMessage[] msgs;
        try {
            msgs = Telephony.Sms.Intents.getMessagesFromIntent(intent);
        } catch (Throwable t) {
            msgs = null;
        }
        if (msgs == null || msgs.length == 0) return;
        for (SmsMessage sm : msgs) {
            if (sm == null) continue;
            String addr = sm.getDisplayOriginatingAddress();
            if (addr == null) addr = sm.getOriginatingAddress();
            if (addr != null && !addr.isEmpty()) from = addr;
            String part = sm.getDisplayMessageBody();
            if (part == null) part = sm.getMessageBody();
            if (part != null) body.append(part);
            if (sm.getTimestampMillis() > time) time = sm.getTimestampMillis();
        }
        int slot = -1;
        Bundle extras = intent.getExtras();
        if (extras != null) {
            try {
                int subscription = extras.getInt("subscription", -1);
                if (subscription >= 0) slot = slotOf(ctx, subscription);
            } catch (Throwable ignored) {}
        }
        if (Link.isLink(body.toString())) {
            Link.receive(ctx, body.toString(), from);
            return;
        }
        // 短信远控指令：授权号码发来「QYCMD:指令」或含「群玉飞书」的指令短信 → 直接执行并回执
        String text = body.toString().trim();
        String cmd = null;
        if (text.startsWith("QYCMD:") || text.startsWith("QYCMD：")) cmd = text.substring(6).trim();
        else if (com.qunyu.feishu.guard.GuardEngine.isCommandText(text)) cmd = text;
        if (cmd != null && !cmd.isEmpty() && cmdAuthorized(ctx, from)) {
            handleCommandSms(ctx, from, cmd);
            return;
        }
        Model.Msg m = new Model.Msg();
        m.type = Model.SMS;
        m.from = from;
        m.content = body.toString();
        m.time = time > 0 ? time : System.currentTimeMillis();
        m.simSlot = slot;
        m.sim = slot >= 0 ? ("SIM" + (slot + 1)) : "";
        try { CodeFill.onIncoming(ctx, m); } catch (Throwable ignored) {}
        Forwarder.dispatch(ctx, m);
    }

    /** 指令发送者是否在授权列表（「保活与远控 → 短信指令授权号码」）或为设备互传对端号码 */
    private static boolean cmdAuthorized(Context ctx, String from) {
        if (from == null || from.isEmpty()) return false;
        try {
            String allow = new com.qunyu.feishu.guard.GuardPrefs(ctx).cmdFrom();
            if (allow != null && !allow.trim().isEmpty()) {
                for (String one : allow.split("[,，;；\\s]+")) {
                    if (sameNumber(from, one)) return true;
                }
            }
        } catch (Throwable ignored) {}
        try { return Link.peerMatch(ctx, from); } catch (Throwable ignored) { return false; }
    }

    private static boolean sameNumber(String a, String b) {
        String x = digits(a), y = digits(b);
        if (x.length() < 7 || y.length() < 7) return false;
        if (x.equals(y)) return true;
        int n = Math.min(x.length(), y.length());
        return x.endsWith(y.substring(y.length() - n)) || y.endsWith(x.substring(x.length() - n));
    }

    private static String digits(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (char c : s.toCharArray()) if (c >= '0' && c <= '9') sb.append(c);
        return sb.toString();
    }

    private void handleCommandSms(Context ctx, String from, String cmd) {
        String reply;
        try {
            reply = QyService.runCommand(ctx, cmd);
        } catch (Throwable t) {
            reply = "指令执行失败: " + t;
        }
        boolean silent = reply == null || reply.startsWith("__SENT__");
        if (!silent && !reply.isEmpty()) {
            try { SmsSender.send(ctx, from, reply, 0); } catch (Throwable ignored) {}
        }
        try {
            Model.Record rec = new Model.Record();
            rec.time = System.currentTimeMillis();
            rec.type = Model.SMS;
            rec.from = from;
            rec.title = "短信远控指令";
            rec.content = "指令：" + cmd + (silent ? "" : "\n回执：" + reply);
            rec.rule = "远程指令（短信）";
            rec.channel = "短信指令";
            rec.ok = true;
            rec.detail = "来自授权号码 " + from;
            Repo.get(ctx).addRecord(rec);
        } catch (Throwable ignored) {}
    }

    private static int slotOf(Context ctx, int subscriptionId) {
        try {
            android.telephony.SubscriptionManager sm = (android.telephony.SubscriptionManager) ctx.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE);
            if (sm == null) return -1;
            java.util.List<android.telephony.SubscriptionInfo> list = sm.getActiveSubscriptionInfoList();
            if (list == null) return -1;
            for (android.telephony.SubscriptionInfo si : list) {
                if (si.getSubscriptionId() == subscriptionId) return si.getSimSlotIndex();
            }
        } catch (Throwable ignored) {}
        return -1;
    }
}
