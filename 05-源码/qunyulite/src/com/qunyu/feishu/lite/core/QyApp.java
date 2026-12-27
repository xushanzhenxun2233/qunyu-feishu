package com.qunyu.feishu.lite.core;

import android.app.Application;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.os.Build;

import com.qunyu.feishu.lite.ui.Qy;
import com.qunyu.feishu.lite.ui.QyTheme;

/** 主力机轻量版：初始化 + 验证码填充通知渠道；不创建前台服务、不创建守护。 */
public class QyApp extends Application {
    public static final String CH_CODE = "qy_code";

    @Override
    public void onCreate() {
        super.onCreate();
        Qy.initApp(this);
        QyTheme.init(this);
        Repo.get(this);
        createChannels();
    }

    private void createChannels() {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        NotificationChannel code = new NotificationChannel(CH_CODE, "验证码一键填充", NotificationManager.IMPORTANCE_HIGH);
        code.setDescription("识别到验证码后的快捷填充通知（来自短信 / 企业微信 / 任意转发软件）");
        nm.createNotificationChannel(code);
    }
}
