package com.qunyu.feishu.core;

import android.app.Application;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.os.Build;

import com.qunyu.feishu.ui.Qy;
import com.qunyu.feishu.ui.QyTheme;

public class QyApp extends Application {
    public static final String CH_SERVICE = "qy_service";
    public static final String CH_NOTICE = "qy_guard_notice";
    public static final String CH_CODE = "qy_code";
    public static final String CH_LINK = "qy_link";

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
        NotificationChannel svc = new NotificationChannel(CH_SERVICE, "转发守护", NotificationManager.IMPORTANCE_LOW);
        svc.setDescription("群玉飞书前台服务常驻通知");
        svc.setShowBadge(false);
        svc.setSound(null, null);
        nm.createNotificationChannel(svc);
        NotificationChannel notice = new NotificationChannel(CH_NOTICE, "远程指令提醒", NotificationManager.IMPORTANCE_HIGH);
        notice.setDescription("执行远程指令前的提醒（未授予悬浮窗权限时使用）");
        nm.createNotificationChannel(notice);
        NotificationChannel code = new NotificationChannel(CH_CODE, "验证码一键填充", NotificationManager.IMPORTANCE_HIGH);
        code.setDescription("识别到验证码后的快捷填充通知");
        nm.createNotificationChannel(code);
        NotificationChannel link = new NotificationChannel(CH_LINK, "双机互传消息", NotificationManager.IMPORTANCE_HIGH);
        link.setDescription("来自另一台设备的短信 / 来电 / 通知");
        nm.createNotificationChannel(link);
    }
}
