package com.qunyu.feishu.lite.core;

import android.content.Context;
import android.telephony.SmsManager;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;

import java.util.ArrayList;
import java.util.List;

/** 用本机短信转发（支持指定卡槽 1/2）。 */
public final class SmsSender {
    private SmsSender() {}

    public static void send(Context ctx, String mobiles, String content, int slot) {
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
        ArrayList<String> parts = sm.divideMessage(content);
        for (String dest : mobiles.split("[,，;；\\s]+")) {
            String d = dest.trim();
            if (d.isEmpty()) continue;
            sm.sendMultipartTextMessage(d, null, parts, null, null);
        }
    }
}
