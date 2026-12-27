package com.qunyu.feishu.lite.core;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;
import android.telephony.TelephonyManager;

/**
 * 来电转发（静态广播）：PHONE_STATE 是系统豁免的隐式广播，
 * 因此主力机无需前台服务 / 电话状态监听器常驻，收到时才短暂拉起进程，最省电。
 */
public class CallReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(final Context context, final Intent intent) {
        if (intent == null || !TelephonyManager.ACTION_PHONE_STATE_CHANGED.equals(intent.getAction())) return;
        if (!TelephonyManager.EXTRA_STATE_RINGING.equals(intent.getStringExtra(TelephonyManager.EXTRA_STATE))) return;
        final String number = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER);
        if (number == null || number.isEmpty()) return;
        final PendingResult pending = goAsync();
        final Context app = context.getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Model.Msg m = new Model.Msg();
                    m.type = Model.CALL;
                    m.from = number;
                    m.callType = "来电";
                    m.content = "来电号码：" + number;
                    m.contact = contact(app, number);
                    m.time = System.currentTimeMillis();
                    Forwarder.dispatch(app, m);
                } catch (Throwable ignored) {
                } finally {
                    try { pending.finish(); } catch (Throwable ignored) {}
                }
            }
        }, "qy-call").start();
    }

    private static String contact(Context c, String number) {
        if (!Perms.contacts(c)) return "";
        Cursor cur = null;
        try {
            Uri uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number));
            cur = c.getContentResolver().query(uri, new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME}, null, null, null);
            if (cur != null && cur.moveToFirst()) return cur.getString(0);
        } catch (Throwable ignored) {
        } finally {
            try { if (cur != null) cur.close(); } catch (Throwable ignored) {}
        }
        return "";
    }
}
