package com.qunyu.feishu.lite.core;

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
