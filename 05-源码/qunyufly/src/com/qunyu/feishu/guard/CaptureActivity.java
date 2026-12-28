package com.qunyu.feishu.guard;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.qunyu.feishu.core.ChannelSender;
import com.qunyu.feishu.core.Model;
import com.qunyu.feishu.core.Smtp;
import com.qunyu.feishu.ui.Qy;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 远程拍照专用遮罩页（不是主程序界面）：
 * 解锁到桌面后拉起，全屏大字提示「正在执行远程拍照」，拦截所有触摸；
 * 拍完立即 finish 回到桌面并熄屏。ColorOS 禁止后台服务调用相机，必须前台可见才能通过策略。
 */
public class CaptureActivity extends Activity {
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        buildMaskUi();
        final String content = getIntent() == null ? "" : getIntent().getStringExtra("content");
        new Thread(new Runnable() {
            @Override
            public void run() {
                GuardPrefs prefs = new GuardPrefs(CaptureActivity.this);
                String reply;
                try {
                    try { Thread.sleep(400); } catch (Exception ignored) {}
                    byte[] data = FrontCamera.captureJpeg(CaptureActivity.this);
                    if (data == null || data.length < 1000) {
                        reply = "前置拍照失败: " + (FrontCamera.lastError.isEmpty() ? "未知错误" : FrontCamera.lastError);
                    } else {
                        int kb = data.length / 1024;
                        String savedLocal = "";
                        // 默认不落盘、不进相册；仅当用户主动打开「拍照后本地留存」时才存到应用私有目录
                        if (prefs.savePhotoLocal()) {
                            String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA).format(new Date());
                            File dir = new File(getExternalFilesDir(null), "qy_photos");
                            if (dir.exists() || dir.mkdirs()) {
                                File f = new File(dir, "qy_front_" + stamp + ".jpg");
                                try {
                                    FileOutputStream fos = new FileOutputStream(f);
                                    fos.write(data);
                                    fos.close();
                                    savedLocal = "；本机已留存 qy_photos/" + f.getName();
                                } catch (Exception e) {
                                    savedLocal = "；本机留存失败: " + e.getMessage();
                                }
                            }
                        }
                        // 默认走「旧机 → 新机」回执通道（企业微信直接回传图片）；
                        // 只有指令里显式附了邮箱，或回执通道本身就是邮件时，才改用邮件。
                        if (GuardEngine.useEmailForPhoto(CaptureActivity.this, prefs, content)) {
                            String to = GuardEngine.explicitEmail(content);
                            if (to.isEmpty()) to = recipient(prefs, content);
                            String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA).format(new Date());
                            String body = "群玉飞书 前置摄像头照片（Camera2 API 直拍）\n时间: " + now()
                                    + "\n大小: " + kb + " KB";
                            try {
                                Smtp.sendAttachment(prefs.email(), prefs.code(), to,
                                        "【群玉飞书】前置拍照", body, data,
                                        "qunyu_front_" + stamp + ".jpg", "image/jpeg");
                                reply = "已前置拍照并发送到邮箱 " + to + "（" + kb + " KB）" + savedLocal;
                            } catch (Exception e) {
                                reply = "拍照成功，但邮件发送失败: " + e.getMessage() + savedLocal;
                            }
                        } else {
                            Model.Channel ch = GuardEngine.replyChannel(CaptureActivity.this, prefs);
                            String label = ch == null ? "未配置" : (ch.name == null || ch.name.isEmpty() ? ch.type : ch.name);
                            ChannelSender.Result ir = GuardEngine.sendReplyImage(CaptureActivity.this, prefs, data);
                            if (ir.ok) {
                                reply = "已前置拍照，照片已通过回执通道「" + label + "」发回（" + kb + " KB，压缩后发送）" + savedLocal;
                            } else {
                                reply = "拍照成功（" + kb + " KB），但照片经回执通道发回失败: " + ir.detail + "（未改用邮箱）" + savedLocal;
                            }
                        }
                    }
                    prefs.addLog("前置拍照: " + reply);
                    // 文字回执单独发到「旧机 → 新机」通道，不依赖邮箱
                    GuardEngine.sendReplyToChannel(CaptureActivity.this, prefs, reply);
                } catch (Throwable t) {
                    prefs.addLog("前置拍照异常: " + t);
                    GuardEngine.sendReplyToChannel(CaptureActivity.this, prefs, "前置拍照异常: " + t.getMessage());
                } finally {
                    // 先退回桌面，再归还 ScreenKeeper 引用并熄屏
                    main.post(new Runnable() {
                        @Override
                        public void run() {
                            finish();
                            overridePendingTransition(0, 0);
                        }
                    });
                    ScreenKeeper.end(CaptureActivity.this, prefs);
                }
            }
        }).start();
        // 超时兜底：防止相机策略卡死导致遮罩页常驻
        main.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!isFinishing()) {
                    finish();
                    overridePendingTransition(0, 0);
                }
            }
        }, 30000);
    }

    @Override
    public void onBackPressed() {
        // 禁用用户退出，拍照完成后自动返回桌面
    }

    /** 纯黑背景，只有几行白字；消费所有触摸，不穿透到桌面 */
    private void buildMaskUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.BLACK);
        root.setPadding(Qy.dp(32), Qy.dp(48), Qy.dp(32), Qy.dp(48));
        root.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, android.view.MotionEvent e) {
                return true;
            }
        });

        TextView t1 = Qy.tv(this, "正在执行远程拍照", 24, Color.WHITE, 1);
        t1.setGravity(Gravity.CENTER);
        root.addView(t1);

        TextView t2 = Qy.tv(this, "请稍后", 18, Color.WHITE, 0);
        t2.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p2.topMargin = Qy.dp(16);
        root.addView(t2, p2);

        setContentView(root);
    }

    private static String recipient(GuardPrefs p, String content) {
        String to = "";
        String allow = p.allowFrom().trim();
        if (!allow.isEmpty()) {
            String[] parts = allow.split("[,，;；\\s]+");
            if (parts.length > 0) to = parts[0].trim();
        }
        if (to.isEmpty()) to = p.email();
        if (content != null) {
            Matcher em = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}").matcher(content);
            if (em.find()) to = em.group();
        }
        return to;
    }

    private static String now() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(new Date());
    }
}
