package com.qunyu.feishu.lite.core;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** 开机只重新绑定通知监听，不启动任何常驻服务。 */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        try { NotifyListener.requestRebindNow(ctx); } catch (Throwable ignored) {}
        // 开机重新补一次 root 后台白名单（厂商重启后会清空部分 appops / 免冻结配置）
        RootKeep.fixAsync(ctx, null);
    }
}
