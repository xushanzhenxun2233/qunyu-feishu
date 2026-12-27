package com.qunyu.feishu.lite.core;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

/** 通知 / 悬浮气泡里的「一键填充」动作入口。 */
public class CodeFillReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        if (intent == null || !CodeFill.ACTION_FILL.equals(intent.getAction())) return;
        String code = intent.getStringExtra(CodeFill.EXTRA_CODE);
        if (code == null || code.isEmpty()) code = Repo.get(ctx).lastCode();
        Log.i("QunyuFill", "fill action received, code=" + code);
        CodeFill.fill(ctx, code);
    }
}
