package com.qunyu.feishu.guard;

import android.app.AlarmManager;
import android.app.KeyguardManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.PowerManager;

import com.qunyu.feishu.core.ChannelSender;
import com.qunyu.feishu.core.Imap;
import com.qunyu.feishu.core.Model;
import com.qunyu.feishu.core.Repo;
import com.qunyu.feishu.core.SmsSender;
import com.qunyu.feishu.core.Smtp;
import com.qunyu.feishu.core.WatchdogReceiver;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 保活 + 邮件远控引擎（由 QyService 托管，随前台服务一起运行）。
 *
 * 相比原「魈守护」的增强：
 *  1. 邮件收取改为 IMAP IDLE 实时推送：新指令邮件到达即触发处理；IDLE 不可用时自动降级为定时轮询；
 *  2. 执行远控指令前在被控手机上弹出悬浮窗提醒，延时 1 秒后再执行；
 *  3. 守护对象从 SmsForwarder 改为群玉飞书自身（自检、自修复、自拉起）。
 */
public class GuardEngine {
    public interface Host {
        void updateGuardNotification(String text);
    }

    private final Context ctx;
    private final GuardPrefs prefs;
    private final Host host;

    private volatile boolean running = false;
    private volatile boolean idleSupported = true;
    private volatile boolean manualMail = false;
    private volatile boolean rebootRequested = false;
    private volatile Imap currentImap;
    private ScheduledExecutorService healthExec;
    private ScheduledExecutorService mailExec;
    private long lastHealthAt = 0;
    /** 后台定时体检涉及 su（Magisk 每次授权都会弹提示），默认拉长到 10 分钟一次；手动「状态体检」不受限 */
    private static final long ROOT_HEALTH_INTERVAL_MS = 10 * 60 * 1000L;
    private long lastRepairAt = 0;
    private long repairWindowStart = 0;
    private int repairCount = 0;
    private long lastFullCheck = 0;
    private PowerManager.WakeLock wakeLock;

    public GuardEngine(Context ctx, GuardPrefs prefs, Host host) {
        this.ctx = ctx.getApplicationContext();
        this.prefs = prefs;
        this.host = host;
    }

    public boolean isRunning() {
        return running;
    }

    public synchronized void start() {
        if (running) return;
        running = true;
        healthExec = Executors.newSingleThreadScheduledExecutor();
        mailExec = Executors.newSingleThreadScheduledExecutor();
        if (prefs.savedTimeout() > 0) ScreenKeeper.restore(prefs);
        if (prefs.pendingRemoteUnlock()) {
            prefs.setPendingRemoteUnlock(false);
            prefs.addLog("检测到远程重启标记：开机后将自动输入一次锁屏密码");
        }
        healthExec.scheduleWithFixedDelay(new Runnable() {
            @Override
            public void run() {
                try {
                    doHealth(false);
                } catch (Throwable t) {
                    prefs.addLog("体检异常: " + shortMsg(t));
                }
            }
        }, 3, 60, TimeUnit.SECONDS);
        healthExec.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    checkRemoteUnlockResult();
                    autoUnlockAfterRemoteReboot();
                } catch (Throwable t) {
                    prefs.addLog("远程解锁检查异常: " + shortMsg(t));
                }
            }
        });
        mailExec.execute(new Runnable() {
            @Override
            public void run() {
                mailLoop();
            }
        });
        scheduleWatchdog();
        try { RemoteHttp.start(ctx, prefs); } catch (Throwable t) { prefs.addLog("网络远控服务启动异常: " + shortMsg(t)); }
        prefs.addLog("群玉飞书守护已启动（实时收取模式：" + (prefs.idle() ? "IMAP IDLE" : "定时轮询") + "）");
    }

    public synchronized void stop() {
        if (!running) return;
        running = false;
        if (healthExec != null) healthExec.shutdownNow();
        if (mailExec != null) mailExec.shutdownNow();
        abortImap();
        releaseWake();
        try { RemoteHttp.stop(); } catch (Throwable ignored) {}
        prefs.addLog("群玉飞书守护已停止");
    }

    /** 立即检查邮箱：中断当前 IDLE 等待并重连处理 */
    public void kickMail() {
        manualMail = true;
        abortImap();
    }

    private void abortImap() {
        Imap m = currentImap;
        if (m != null) {
            try { m.abort(); } catch (Throwable ignored) {}
        }
    }

    public void testMail() {
        if (!running) return;
        // 注意：mailExec 单线程已被 mailLoop() 长期占用，测试发信必须用独立线程，否则会一直排队、点了没反应
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                String email = prefs.email();
                String code = prefs.code();
                if (email.isEmpty() || code.isEmpty()) {
                    prefs.addLog("测试发信失败: 未配置邮箱账号或授权码");
                    return;
                }
                try {
                    Smtp.send(email, code, email, "【群玉飞书】测试邮件",
                            "这是一封来自群玉飞书的测试邮件。\n\n时间: " + now() + "\n如果你收到这封邮件，说明邮箱配置正确。");
                    prefs.addLog("测试邮件已发送到 " + email);
                } catch (Exception e) {
                    prefs.addLog("测试发信失败: " + shortMsg(e));
                }
            }
        }, "qy-test-mail");
        t.setDaemon(true);
        t.start();
    }

    // ---------------- 邮件循环（IDLE 优先） ----------------

    private void mailLoop() {
        long backoff = 2000;
        while (running) {
            String email = prefs.email();
            String code = prefs.code();
            if (email.isEmpty() || code.isEmpty()) {
                sleep(3000);
                continue;
            }
            Imap imap = null;
            try {
                imap = new Imap(Imap.DEFAULT_HOST, Imap.DEFAULT_PORT, email, code);
                currentImap = imap;
                imap.connect();
                backoff = 2000;
                processUnseen(imap);
                lastFullCheck = System.currentTimeMillis();
                while (running && !imap.isAborted()) {
                    if (manualMail) {
                        manualMail = false;
                        processUnseen(imap);
                        lastFullCheck = System.currentTimeMillis();
                    }
                    long now = System.currentTimeMillis();
                    long interval = Math.max(1, prefs.intervalMin()) * 60000L;
                    if (now - lastFullCheck >= interval) {
                        processUnseen(imap);
                        lastFullCheck = now;
                    }
                    if (prefs.idle() && idleSupported) {
                        boolean hasNew;
                        try {
                            hasNew = imap.idleOnce(30000);
                        } catch (Exception ie) {
                            String m = String.valueOf(ie.getMessage());
                            if (m.contains("IDLE_NOT_SUPPORTED")) {
                                idleSupported = false;
                                prefs.addLog("邮箱服务器不支持 IDLE 实时推送，已降级为每 " + prefs.intervalMin() + " 分钟检查一次");
                                continue;
                            }
                            throw ie;
                        }
                        if (hasNew) {
                            prefs.addLog("实时推送：检测到新邮件，立即处理");
                            processUnseen(imap);
                            lastFullCheck = System.currentTimeMillis();
                        }
                    } else {
                        sleep(1000);
                    }
                }
            } catch (Throwable t) {
                if (!running) break;
                boolean manual = manualMail;
                manualMail = false;
                if (imap != null && imap.isAborted()) {
                    // 被手动检查或停止中断：快速重连
                    if (manual) {
                        sleep(300);
                        backoff = 2000;
                    }
                } else {
                    prefs.setLastMailResult("重连中: " + shortMsg(t));
                    prefs.addLog("邮箱连接异常: " + shortMsg(t));
                    sleep(backoff);
                    backoff = Math.min(30000, backoff * 2);
                }
            } finally {
                if (imap != null) imap.close();
                if (currentImap == imap) currentImap = null;
            }
        }
    }

    private void processUnseen(Imap imap) {
        String email = prefs.email();
        String code = prefs.code();
        acquireWake(120000);
        try {
            List<String> uids = imap.unseenUids();
            int total = uids.size();
            int handled = 0;
            long base;
            if (!prefs.hasBaseline(email)) {
                // 首次接入：把当前已有未读邮件记为基线，不处理历史邮件
                long mx = 0;
                for (String s : uids) {
                    try { mx = Math.max(mx, Long.parseLong(s)); } catch (Exception ignored) {}
                }
                prefs.setLastUid(email, mx);
                base = mx;
            } else {
                base = prefs.lastUid(email);
            }
            long maxUid = base;
            for (int idx = total - 1; idx >= 0; idx--) {
                String uid = uids.get(idx);
                long u;
                try { u = Long.parseLong(uid); } catch (Exception e) { continue; }
                if (u > maxUid) maxUid = u;
                if (u <= base) continue;
                if (prefs.isProcessedUid(uid)) continue;
                Imap.Mail m = imap.fetch(uid);
                if (m == null) {
                    prefs.addProcessedUid(uid);
                    continue;
                }
                String subject = m.subject == null ? "" : m.subject.trim();
                String content = subject + "\n" + (m.text == null ? "" : m.text);
                if (isSelfMail(subject)) {
                    prefs.addProcessedUid(uid);
                    continue;
                }
                if (!isCommand(content)) {
                    prefs.addProcessedUid(uid);
                    continue;
                }
                String fromAddr = extractAddr(m.from);
                if (!allowSender(fromAddr)) {
                    prefs.addProcessedUid(uid);
                    prefs.addLog("忽略非白名单指令邮件: " + fromAddr);
                    continue;
                }
                prefs.addLog("收到指令邮件(" + fromAddr + "): " + subject);
                // 先亮屏再弹悬浮窗，指令结束后统一熄屏并压回 30 秒自动锁屏
                ScreenKeeper.begin(ctx, prefs);
                String reply;
                try {
                    reply = runWithNotice(content);
                } finally {
                    ScreenKeeper.end(ctx, prefs);
                }
                prefs.addProcessedUid(uid);
                try { imap.markSeen(uid); } catch (Exception ignored) {}
                handled++;
                if (prefs.replyMail() && !fromAddr.isEmpty() && !reply.startsWith("__SENT__")) {
                    try {
                        Smtp.send(email, code, fromAddr, "【群玉飞书】指令回执", reply);
                    } catch (Exception e) {
                        prefs.addLog("回执邮件发送失败: " + shortMsg(e));
                    }
                }
                if (rebootRequested) {
                    rebootRequested = false;
                    prefs.addLog("执行重启手机");
                    Root.exec("sleep 2; svc power reboot");
                    break;
                }
            }
            prefs.setLastMailCheck(System.currentTimeMillis());
            prefs.setLastMailResult(handled > 0 ? ("处理指令 " + handled + " 条") : ("未读 " + total + " 封，无新指令"));
            prefs.setLastUid(email, maxUid);
        } catch (Exception e) {
            prefs.setLastMailCheck(System.currentTimeMillis());
            prefs.setLastMailResult("失败: " + shortMsg(e));
            prefs.addLog("邮箱检查失败: " + shortMsg(e));
        } finally {
            releaseWake();
        }
    }

    private static boolean isSelfMail(String subject) {
        return subject.startsWith("【群玉飞书】") || subject.startsWith("[群玉飞书]")
                || subject.startsWith("【魈守护】") || subject.startsWith("[魈守护]");
    }

    private static boolean isCommand(String content) {
        String lower = content.toLowerCase(Locale.US);
        return content.contains("群玉飞书") || content.contains("魈守护") || lower.contains("xiaoguard")
                || lower.contains("qunyu") || content.contains("帮助") || lower.contains("help");
    }

    /** 供短信 / 互传入口判断一段文本是否是远控指令 */
    public static boolean isCommandText(String content) {
        return content != null && !content.trim().isEmpty() && isCommand(content);
    }

    private static boolean isHelp(String content) {
        return content.contains("帮助") || content.toLowerCase(Locale.US).contains("help");
    }

    /** 执行前：悬浮窗提醒 + 延时 1 秒 */
    private String runWithNotice(String content) {
        if (isHelp(content)) return executeCommand(content);
        String label = commandLabel(content);
        boolean showCard = prefs.overlay();
        if (showCard) {
            OverlayNotice.show(ctx, "远程指令", "收到指令：" + label, 2600);
            sleep(1000);
        } else if (host != null) {
            host.updateGuardNotification("收到远程指令：" + label);
        }
        prefs.addLog("收到远程指令：" + label + "（" + (showCard ? "静默亮屏 + 顶部轻提示" : "静默亮屏，无弹窗") + "）");
        return executeCommand(content);
    }

    private static String commandLabel(String c) {
        if (c.contains("发短信") || c.contains("发送短信")) return "发送短信";
        if (c.contains("解锁") || c.contains("进入桌面") || c.contains("回桌面") || c.contains("桌面")) return "解锁并回到桌面";
        if (c.contains("常亮") || c.contains("屏幕不黑") || c.contains("保持亮屏")) return "开启屏幕常亮";
        if (c.contains("恢复锁屏") || c.contains("锁屏时间")) return "恢复自动锁屏";
        if (c.contains("删除照片") || c.contains("清除照片")) return "删除本机拍照留存";
        if (c.contains("拍照") || c.contains("自拍") || c.contains("前置") || c.toLowerCase(Locale.US).contains("photo")) return "前置拍照并回传";
        if (c.contains("截图") || c.contains("截屏") || c.toLowerCase(Locale.US).contains("screenshot")) return "截取屏幕并回传";
        if (c.contains("重启手机") || c.contains("手机重启") || c.contains("重启设备") || c.contains("重启系统") || c.contains("重启一下")) return "重启手机";
        if (c.contains("充电") || c.contains("限充") || c.contains("功率")) return "充电控制";
        if (c.contains("电量") || c.contains("电池")) return "查询电量";
        if (c.contains("重启")) return "重新加载群玉飞书服务";
        if (c.contains("修复") || c.contains("保活")) return "自检并修复";
        if (c.contains("状态") || c.contains("体检") || c.contains("自检")) return "状态体检";
        return "执行远程指令";
    }

    private String executeCommand(String content) {
        if (content.contains("帮助") || content.toLowerCase(Locale.US).contains("help")) {
            return helpText();
        }
        if (content.contains("删除照片") || content.contains("清除照片")) {
            return deleteLocalPhotos(ctx, prefs);
        }
        if (content.contains("发短信") || content.contains("发送短信")) {
            String r = sendSmsCommand(content);
            if (r != null) return r;
        }
        if (content.contains("解锁") || content.contains("进入桌面") || content.contains("回桌面")
                || content.contains("桌面")) {
            return "已执行解锁:\n" + Unlock.unlockToHome(prefs.pin()) + "\n\n时间: " + now();
        }
        if (content.contains("常亮") || content.contains("屏幕不黑") || content.contains("保持亮屏")) {
            ScreenKeeper.markExplicit();
            ScreenKeeper.setTimeout(0);
            prefs.setSavedTimeout(0);
            return "已开启屏幕常亮（不会自动锁屏）。\n\n需要恢复时发送：恢复锁屏";
        }
        if (content.contains("恢复锁屏") || content.contains("锁屏时间")) {
            Integer sec = firstNumber(content);
            int ms = sec != null ? Math.max(5, Math.min(3600, sec)) * 1000 : 15000;
            ScreenKeeper.markExplicit();
            ScreenKeeper.setTimeout(ms);
            prefs.setSavedTimeout(0);
            return "已设置自动锁屏时间 " + (ms / 1000) + " 秒。";
        }
        if (content.contains("拍照") || content.contains("自拍") || content.contains("前置")
                || content.toLowerCase(Locale.US).contains("photo")) {
            return capturePhotoAndSend(content);
        }
        if (content.contains("截图") || content.contains("截屏")
                || content.toLowerCase(Locale.US).contains("screenshot")) {
            return captureAndSend(content);
        }
        if (content.contains("重启手机") || content.contains("手机重启") || content.contains("重启设备")
                || content.contains("重启系统") || content.contains("重启一下")) {
            rebootRequested = true;
            prefs.setPendingRemoteUnlock(true);
            writeUnlockPinFile(prefs.pin());
            return "已执行：重启手机，约 5 秒后开始重启。\n\n重启完成后群玉飞书会自动恢复（约 1–2 分钟），并自动输入一次锁屏密码进入桌面。\n\n时间: " + now();
        }
        if (content.contains("充电") || content.contains("限充") || content.contains("功率")) {
            return chargeCommand(content);
        }
        if (content.contains("电量") || content.contains("电池")) {
            return "手机电量与充电状态:\n\n" + Battery.report() + "\n\n时间: " + now();
        }
        if (content.contains("重启")) {
            restartAndReport("远程重启");
            Health h = Health.check();
            return "已执行：重新加载群玉飞书服务。\n\n" + h.summary() + "\n\n时间: " + now();
        }
        if (content.contains("修复") || content.contains("保活")) {
            doRepair();
            Health h = Health.check();
            return "已执行：修复（重新授权 + 重新加载）。\n\n" + h.summary() + "\n\n时间: " + now();
        }
        if (content.contains("状态") || content.contains("体检") || content.contains("自检")) {
            Health h = Health.check();
            prefs.setLastCheck(System.currentTimeMillis());
            prefs.setLastStatus(h.summary());
            return "当前状态:\n\n" + h.summary() + "\n\n时间: " + now();
        }
        return "未识别的指令。\n\n" + helpText();
    }

    private String defaultRecipient(String content) {
        String to = "";
        String allow = prefs.allowFrom().trim();
        if (!allow.isEmpty()) {
            String[] parts = allow.split("[,，;；\\s]+");
            if (parts.length > 0) to = parts[0].trim();
        }
        if (to.isEmpty()) to = prefs.email();
        Matcher em = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}").matcher(content);
        if (em.find()) to = em.group();
        return to;
    }

    /** 删除本机所有远程拍照留存（默认不留存；开启留存后存在应用私有 files/qy_photos） */
    public static String deleteLocalPhotos(Context ctx, GuardPrefs prefs) {
        int n = 0;
        try {
            File dir = new File(ctx.getExternalFilesDir(null), "qy_photos");
            if (dir != null && dir.isDirectory()) {
                File[] fs = dir.listFiles();
                if (fs != null) {
                    for (File f : fs) {
                        if (f.isFile() && f.delete()) n++;
                    }
                }
            }
            File legacy = new File(ctx.getExternalFilesDir(null), "qy_front_last.jpg");
            if (legacy.isFile() && legacy.delete()) n++;
        } catch (Throwable ignored) {}
        String msg = "已删除本机拍照留存 " + n + " 张" + (n == 0 ? "（原本就没有本地留存，照片只走回执通道）" : "");
        if (prefs != null) prefs.addLog(msg);
        return msg;
    }

    /** 解锁到桌面 → 拉起专用大字遮罩页（禁用触摸）→ 拍照回执 → 自动回桌面并熄屏 */
    private String capturePhotoAndSend(String content) {
        Unlock.unlockToHome(prefs.pin());
        ScreenKeeper.begin(ctx, prefs);
        Root.exec("am start -n " + Guard.CAPTURE + " --es content '" + content.replace("'", "") + "'");
        Model.Channel ch = replyChannel(ctx, prefs);
        String target = useEmailForPhoto(ctx, prefs, content)
                ? "邮箱 " + (explicitEmail(content).isEmpty() ? defaultRecipient(content) : explicitEmail(content))
                : ("回执通道「" + (ch == null ? "未配置" : channelLabel(ch)) + "」");
        return "__SENT__已开始前置拍照，照片将通过" + target + "发回";
    }

    private String captureAndSend(String content) {
        String path = "/data/local/tmp/qy_shot.png";
        Root.Result r = Root.exec("input keyevent 224; sleep 0.8; screencap -p " + path);
        if (r.code != 0) return "截图失败: " + r.out;
        byte[] png = readFile(path);
        try { new File(path).delete(); } catch (Throwable ignored) {}
        if (png == null || png.length < 100) return "截图失败: 文件为空";
        int kb = png.length / 1024;
        if (useEmailForPhoto(ctx, prefs, content)) {
            String to = explicitEmail(content).isEmpty() ? defaultRecipient(content) : explicitEmail(content);
            String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA).format(new Date());
            String body = "群玉飞书 屏幕截图\n时间: " + now() + "\n大小: " + kb + " KB";
            try {
                Smtp.sendAttachment(prefs.email(), prefs.code(), to, "【群玉飞书】屏幕截图", body, png, "qunyu_" + stamp + ".png");
                return "已截图并发送到邮箱 " + to + "（" + kb + " KB）";
            } catch (Exception e) {
                return "截图成功，但邮件发送失败: " + e.getMessage();
            }
        }
        ChannelSender.Result ir = sendReplyImage(ctx, prefs, png);
        if (ir.ok) return "已截图，图片已通过回执通道发回（" + kb + " KB，压缩后发送）";
        return "截图成功（" + kb + " KB），但图片回执失败: " + ir.detail + "（未改用邮箱）";
    }

    private static byte[] readFile(String path) {
        FileInputStream fis = null;
        try {
            fis = new FileInputStream(new File(path));
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = fis.read(buf)) > 0) bos.write(buf, 0, n);
            return bos.toByteArray();
        } catch (Exception e) {
            return null;
        } finally {
            if (fis != null) try { fis.close(); } catch (Exception ignored) {}
        }
    }

    private String chargeCommand(String content) {
        Matcher wm = Pattern.compile("(\\d+)\\s*(?:W|w|瓦)").matcher(content);
        Matcher pm = Pattern.compile("(\\d+)\\s*%").matcher(content);
        Integer w = wm.find() ? Integer.valueOf(wm.group(1)) : null;
        Integer p = pm.find() ? Integer.valueOf(pm.group(1)) : null;
        Integer num = firstNumber(content);
        String lower = content.toLowerCase(Locale.US);
        boolean off = content.contains("关闭") || content.contains("取消") || content.contains("不限")
                || content.contains("恢复") || content.contains("关掉") || lower.contains("off");
        boolean on = content.contains("开启") || content.contains("打开") || lower.contains("on");
        boolean socWord = content.contains("上限") || content.contains("百分比") || content.contains("充到")
                || content.contains("%") || p != null;
        boolean levelWord = content.contains("档位");

        if (levelWord) {
            if (off || content.contains("自动") || lower.contains("auto")) {
                cl("level auto");
                return "已恢复按瓦数自动换算档位。\n\n" + chargeSummary();
            }
            if (num != null) {
                cl("level " + num);
                return "已设置手动档位 " + num + "。\n\n" + chargeSummary();
            }
            return "请带上档位数字，例如：群玉飞书 充电档位 3";
        }
        if (socWord) {
            if (off) {
                cl("soc off");
                return "已关闭充电上限。\n\n" + chargeSummary();
            }
            if (num != null) {
                if (num < 10 || num > 100) return "充电上限需在 10–100 之间，例如：群玉飞书 充电上限 80";
                cl("soc " + num);
                return "已设置充电上限 " + num + "%（回落到 " + Math.max(0, num - 3) + "% 自动恢复充电）。\n\n" + chargeSummary();
            }
            return "请带上百分比，例如：群玉飞书 充电上限 80";
        }
        if (off) {
            cl("off");
            return "已关闭功率限制（恢复原厂满速）。\n\n" + chargeSummary();
        }
        if (on && w == null && num == null) {
            cl("on");
            return "已开启功率限制。\n\n" + chargeSummary();
        }
        Integer target = w != null ? w : num;
        if (target != null) {
            if (target < 5 || target > 150) return "目标功率需在 5–150W 之间，例如：群玉飞书 限制充电 30W";
            cl("set " + target);
            return "已设置目标充电功率 " + target + "W。\n\n" + chargeSummary();
        }
        if (content.contains("状态") || content.contains("详情") || content.contains("查询")) {
            String st = Battery.statusText();
            if (!st.isEmpty()) return "充电模块状态:\n\n" + st + "\n\n时间: " + now();
        }
        return chargeSummary();
    }

    private static void cl(String args) {
        Root.exec("sh " + Battery.CL + " " + args);
    }

    private static Integer firstNumber(String s) {
        Matcher m = Pattern.compile("(\\d+)").matcher(s);
        return m.find() ? Integer.valueOf(m.group(1)) : null;
    }

    private static String chargeSummary() {
        String j = Battery.json();
        if (j.isEmpty() || !j.startsWith("{")) return "ChargeLimit 模块不可用（未安装或路径变化）";
        String enabled = Battery.get(j, "enabled");
        String limitW = Battery.get(j, "limit_w");
        String level = Battery.get(j, "level");
        String soc = Battery.get(j, "soc_limit");
        String cap = Battery.get(j, "cap");
        String power = Battery.get(j, "power");
        String status = Battery.get(j, "status");
        String temp = Battery.get(j, "temp");
        StringBuilder sb = new StringBuilder();
        sb.append("当前状态:\n");
        sb.append("功率限制: ").append("1".equals(enabled) ? "开启 · 目标 " + limitW + "W（档位 " + level + "）" : "已关闭（原厂满速）").append('\n');
        sb.append("充电上限: ").append("0".equals(soc) || soc.isEmpty() ? "关闭" : soc + "%").append('\n');
        sb.append("电池: ").append(cap).append("% · ").append(temp).append("℃ · ")
                .append(Battery.reportStatus(status)).append(" · 实测 ").append(power).append("W");
        return sb.toString();
    }

    /**
     * 远程发短信指令：发短信 手机号 短信内容（号码与内容都可远程任意修改，多个号码用逗号分隔）。
     * 注意：示例号只写中文占位，不写真实手机号，避免复制后误发短信产生费用。
     */
    private String sendSmsCommand(String content) {
        String rest = content;
        int idx = rest.indexOf("发短信");
        int kwLen = 3;
        if (idx < 0) { idx = rest.indexOf("发送短信"); kwLen = 4; }
        if (idx < 0) return null;
        rest = rest.substring(idx + kwLen).trim();
        if (rest.startsWith("：") || rest.startsWith(":")) rest = rest.substring(1).trim();
        if (rest.isEmpty()) return "请按格式发送：发短信 手机号 短信内容";
        int sp = 0;
        while (sp < rest.length() && !Character.isWhitespace(rest.charAt(sp)) && rest.charAt(sp) != '：' && rest.charAt(sp) != ':') sp++;
        String numbers = rest.substring(0, sp).trim();
        String text = rest.substring(sp).trim();
        if (text.startsWith("：") || text.startsWith(":")) text = text.substring(1).trim();
        if (numbers.isEmpty() || !numbers.matches("[0-9+\\-,，\\s]{5,60}")) {
            return "手机号格式不对，格式：发短信 手机号 短信内容（多个号码用逗号分隔）";
        }
        if (text.isEmpty()) return "请带上要发送的短信内容，格式：发短信 手机号 短信内容";

        // ColorOS 在锁屏（keyguard 未解除）时会直接拒绝 SEND_SMS：
        //   OplusPermissionInterceptPolicy: behind keyguard, reject it! app is com.qunyu.feishu
        //   CheckPermission: Permission Denial: can't send sms
        // 所以发短信前必须先把屏幕解锁到桌面（有锁屏密码时用已保存的密码解锁）。
        String lockErr = ensureUnlockedForSms();
        if (lockErr != null) {
            prefs.addLog("远程发短信失败（未发送）→ " + numbers + "：" + lockErr);
            return "短信发送失败（未发出）：\n收件人: " + numbers + "\n内容: " + text + "\n原因: " + lockErr + "\n\n时间: " + now();
        }

        String err;
        try {
            err = SmsSender.sendSync(ctx, numbers, text, 0, 25000);
        } catch (Throwable t) {
            err = shortMsg(t);
        }
        if (err != null && !err.isEmpty()) {
            prefs.addLog("远程发短信失败 → " + numbers + "：" + err);
            return "短信发送失败：\n收件人: " + numbers + "\n内容: " + text + "\n原因: " + err + "\n\n时间: " + now();
        }
        boolean saved = recordSentSms(numbers, text);
        prefs.addLog("远程发短信 → " + numbers + "：" + (text.length() > 30 ? text.substring(0, 30) + "…" : text));
        return "已通过本机 SIM 卡发送短信：\n收件人: " + numbers + "\n内容: " + text
                + (saved ? "\n已写入系统短信「已发送」记录" : "") + "\n\n时间: " + now();
    }

    /** 发短信前确保已解锁到桌面（ColorOS 锁屏时禁止第三方发短信）。返回 null 表示已解锁。 */
    private String ensureUnlockedForSms() {
        try {
            KeyguardManager km = (KeyguardManager) ctx.getSystemService(Context.KEYGUARD_SERVICE);
            if (km == null || !km.isKeyguardLocked()) return null;
            String pin = prefs.pin();
            if (pin != null && !pin.trim().isEmpty()) {
                String r = Unlock.unlockToHome(pin);
                prefs.addLog("发短信前自动解锁: " + (r == null ? "无返回" : r.replace('\n', ' ')));
                sleep(700);
                KeyguardManager km2 = (KeyguardManager) ctx.getSystemService(Context.KEYGUARD_SERVICE);
                if (km2 == null || !km2.isKeyguardLocked()) return null;
                return "手机处于锁屏状态且自动解锁失败（" + (r == null ? "未知原因" : r.split("\n")[0]) + "）。ColorOS 禁止锁屏状态下发短信。";
            }
            // 没保存锁屏密码：如果设备本身没有安全锁屏，尝试直接划掉 keyguard
            Root.exec("input keyevent 224; sleep 0.3; wm dismiss-keyguard; sleep 0.3; input swipe 540 2000 540 500 250; sleep 0.8");
            sleep(600);
            KeyguardManager km3 = (KeyguardManager) ctx.getSystemService(Context.KEYGUARD_SERVICE);
            if (km3 == null || !km3.isKeyguardLocked()) return null;
            return "手机处于锁屏状态，ColorOS 禁止锁屏状态下发短信。请先在「群玉飞书 → 设置 → 保活与远控」里设置锁屏密码（远控自动解锁用），再重新发送。";
        } catch (Throwable t) {
            return "检查锁屏状态失败: " + shortMsg(t);
        }
    }

    /** 把已发出的短信写入系统短信数据库的「已发送」，否则系统短信 App 里看不到发出去的记录 */
    private boolean recordSentSms(String numbers, String text) {
        try {
            long now = System.currentTimeMillis();
            boolean any = false;
            for (String dest : numbers.split("[,，;；\\s]+")) {
                String d = dest.trim();
                if (d.isEmpty()) continue;
                String cmd = "content insert --uri content://sms/sent"
                        + " --bind address:s:" + shQuote(d)
                        + " --bind body:s:" + shQuote(text)
                        + " --bind date:l:" + now
                        + " --bind date_sent:l:" + now
                        + " --bind read:i:1 --bind seen:i:1 --bind status:i:-1";
                Root.Result r = Root.exec(cmd);
                if (r.code == 0 && (r.out == null || !r.out.toLowerCase(Locale.US).contains("error"))) any = true;
            }
            return any;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String shQuote(String s) {
        if (s == null) return "''";
        return "'" + s.replace("'", "'\\''") + "'";
    }

    /** 外部指令入口（短信指令 / 主力机 App 下发）：带悬浮窗提醒 + 1 秒延时 + 回执通道 */
    public String runExternalCommand(String content) {
        synchronized (this) {
            String reply;
            // 任何指令都要先亮屏再弹悬浮窗，否则黑屏时悬浮窗根本看不见
            ScreenKeeper.begin(ctx, prefs);
            try {
                reply = runWithNotice(content);
            } finally {
                ScreenKeeper.end(ctx, prefs);
            }
            if (reply != null && !reply.startsWith("__SENT__")) {
                try { sendToReplyChannel(reply); } catch (Throwable ignored) {}
            }
            if (rebootRequested) {
                rebootRequested = false;
                prefs.addLog("执行重启手机（外部指令）");
                Root.exec("sleep 2; svc power reboot");
            }
            return reply;
        }
    }

    /** 把执行结果同时发到配置的转发通道（企业微信 / 飞书 / 钉钉 / 邮件等），实现不依赖邮箱的回执 */
    private void sendToReplyChannel(String text) {
        sendReplyToChannel(ctx, prefs, text);
    }

    public static Model.Channel replyChannel(Context ctx, GuardPrefs prefs) {
        try {
            String cid = prefs.replyChannel();
            if (cid == null || cid.isEmpty()) return null;
            Model.Channel ch = Repo.get(ctx).findChannel(cid);
            return (ch != null && ch.enabled) ? ch : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** 所有文字回执统一首行带此标记，本机通知监听据此跳过回执，避免回执内容被当成新指令执行 */
    public static final String REPLY_MARK = "群玉飞书 · 指令回执";

    public static void sendReplyToChannel(Context ctx, GuardPrefs prefs, String text) {
        try {
            Model.Channel ch = replyChannel(ctx, prefs);
            if (ch == null || text == null || text.isEmpty()) return;
            // 企业微信单条文本上限 2048 字节，帮助等长回执必须分段，否则整条被拒、看起来像“没反应”
            int limit = "WECOM".equals(ch.type) ? 1700 : 3500;
            List<String> parts = splitByUtf8(text, limit);
            for (int i = 0; i < parts.size(); i++) {
                String head = parts.size() > 1
                        ? (REPLY_MARK + " [" + (i + 1) + "/" + parts.size() + "]\n")
                        : (REPLY_MARK + "\n");
                String body = head + parts.get(i);
                ChannelSender.Result r = ChannelSender.send(ctx, ch, REPLY_MARK,
                        body, "远程指令", System.currentTimeMillis(), Model.NOTIFY);
                prefs.addLog("回执通道(" + channelLabel(ch) + "): " + (r.ok ? "已发送" : r.detail));
            }
        } catch (Throwable t) {
            prefs.addLog("回执通道发送失败: " + shortMsg(t));
        }
    }

    /** 尽量按换行切分，保证每段 UTF-8 字节数不超过 maxBytes */
    private static List<String> splitByUtf8(String text, int maxBytes) {
        List<String> out = new java.util.ArrayList<String>();
        String[] lines = text.split("\n", -1);
        StringBuilder cur = new StringBuilder();
        int curBytes = 0;
        for (String line : lines) {
            int lb = line.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
            int sep = cur.length() > 0 ? 1 : 0;
            if (curBytes + sep + lb <= maxBytes) {
                if (sep > 0) { cur.append('\n'); curBytes += 1; }
                cur.append(line);
                curBytes += lb;
                continue;
            }
            if (cur.length() > 0) {
                out.add(cur.toString());
                cur.setLength(0);
                curBytes = 0;
            }
            if (lb <= maxBytes) {
                cur.append(line);
                curBytes = lb;
            } else {
                // 单行本身超长：按字符硬切
                StringBuilder buf = new StringBuilder();
                int b = 0;
                for (int i = 0; i < line.length(); i++) {
                    char c = line.charAt(i);
                    int cb = String.valueOf(c).getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
                    if (b + cb > maxBytes) {
                        out.add(buf.toString());
                        buf.setLength(0);
                        b = 0;
                    }
                    buf.append(c);
                    b += cb;
                }
                cur = buf;
                curBytes = b;
            }
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out.isEmpty() ? java.util.Collections.singletonList(text) : out;
    }

    /** 把照片直接发到「旧机 → 新机」回执通道，不再默认走邮箱 */
    public static ChannelSender.Result sendReplyImage(Context ctx, GuardPrefs prefs, byte[] jpeg) {
        try {
            Model.Channel ch = replyChannel(ctx, prefs);
            if (ch == null) return new ChannelSender.Result(false, "未启用回执通道");
            ChannelSender.Result r = ChannelSender.sendImage(ch, jpeg);
            prefs.addLog("回执通道图片(" + channelLabel(ch) + "): " + (r.ok ? "已发送" : r.detail));
            return r;
        } catch (Throwable t) {
            return new ChannelSender.Result(false, shortMsg(t));
        }
    }

    private static String channelLabel(Model.Channel ch) {
        return ch.name == null || ch.name.isEmpty() ? ch.type : ch.name;
    }

    /** 仅当用户指令里显式附了邮箱，或回执通道本身就是 EMAIL 时，才允许邮件发送照片 */
    public static String explicitEmail(String content) {
        if (content == null) return "";
        Matcher em = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}").matcher(content);
        return em.find() ? em.group() : "";
    }

    public static boolean useEmailForPhoto(Context ctx, GuardPrefs prefs, String content) {
        if (!explicitEmail(content).isEmpty()) return true;
        Model.Channel ch = replyChannel(ctx, prefs);
        return ch != null && "EMAIL".equals(ch.type);
    }

    /** 纯可复制指令清单：每行直接复制发送即可执行，不写功能说明 */
    public static String helpText() {
        return                 "QYCMD:拍照\n" +
                "QYCMD:截图\n" +
                "QYCMD:删除照片\n" +
                "QYCMD:手机电量\n" +
                "QYCMD:状态体检\n" +
                "QYCMD:解锁\n" +
                "QYCMD:重启手机\n" +
                "QYCMD:重启\n" +
                "QYCMD:修复\n" +
                "QYCMD:发短信 手机号 短信内容\n" +
                "QYCMD:限制充电 30W\n" +
                "QYCMD:充电上限 80\n" +
                "QYCMD:取消充电上限\n" +
                "QYCMD:关闭充电限制\n" +
                "QYCMD:开启充电限制\n" +
                "QYCMD:充电档位 3\n" +
                "QYCMD:充电档位自动\n" +
                "QYCMD:充电状态\n" +
                "QYCMD:屏幕常亮\n" +
                "QYCMD:恢复锁屏 30\n" +
                "QYCMD:帮助";
    }

    private boolean allowSender(String addr) {
        if (addr == null || addr.isEmpty()) return false;
        String allow = prefs.allowFrom().trim();
        // 未填写白名单时只信任配置的邮箱自己，防止他人伪造指令邮件
        if (allow.isEmpty()) return addr.equalsIgnoreCase(prefs.email().trim());
        for (String s : allow.split("[,，;；\\s]+")) {
            String a = s.trim();
            if (!a.isEmpty() && a.equalsIgnoreCase(addr)) return true;
        }
        return false;
    }

    private static String extractAddr(String from) {
        if (from == null) return "";
        int l = from.indexOf('<');
        int r = from.indexOf('>', l + 1);
        if (l >= 0 && r > l) return from.substring(l + 1, r).trim();
        return from.trim();
    }

    // ---------------- 体检与自动修复 ----------------

    public void doHealth(boolean force) {
        long now = System.currentTimeMillis();
        try { ScreenKeeper.sweep(ctx, prefs); } catch (Throwable ignored) {}
        if (!force && now - lastHealthAt < ROOT_HEALTH_INTERVAL_MS) return;
        lastHealthAt = now;
        try { checkRemoteUnlockResult(); } catch (Throwable ignored) {}
        Health h = Health.check();
        prefs.setLastCheck(now);
        prefs.setLastStatus(h.summary());
        host.updateGuardNotification(h.ok() ? "群玉飞书运行正常" : "检测到异常：" + h.problems.get(0));
        if (h.ok()) return;
        prefs.addLog("体检发现异常: " + h.problemsText());
        if (!prefs.autoRepair()) return;
        if (now - lastRepairAt < 30000) {
            prefs.addLog("距离上次修复不足30秒，等待下次体检");
            return;
        }
        if (now - repairWindowStart > 15 * 60 * 1000L) {
            repairWindowStart = now;
            repairCount = 0;
        }
        if (repairCount >= 5) {
            prefs.addLog("15分钟内已修复5次，暂停自动修复至窗口结束");
            return;
        }
        repairCount++;
        lastRepairAt = now;
        doRepairInternal("自动修复", h);
    }

    public void doRepair() {
        lastRepairAt = System.currentTimeMillis();
        repairWindowStart = lastRepairAt;
        repairCount = 0;
        Health h = Health.check();
        doRepairInternal("手动修复", h);
    }

    private void doRepairInternal(String reason, Health before) {
        prefs.addLog(reason + "开始，修复前: " + before.problemsText());
        Repair.fullRepair();
        sleep(3000);
        Health after = Health.check();
        prefs.setLastCheck(System.currentTimeMillis());
        prefs.setLastStatus(after.summary());
        String line = reason + "完成: " + (after.ok() ? "已恢复正常" : "仍异常: " + after.problemsText());
        prefs.addLog(line);
        host.updateGuardNotification(after.ok() ? "群玉飞书运行正常" : "修复后仍异常：" + after.problems.get(0));
        if (prefs.alertMail() && !prefs.email().isEmpty() && !prefs.code().isEmpty()) {
            try {
                String subject = "【群玉飞书】" + (after.ok() ? "已自动修复群玉飞书" : "自动修复后仍异常");
                String body = "时间: " + now() + "\n原因: " + reason + "\n修复前: " + before.problemsText() +
                        "\n\n修复后:\n" + after.summary() + "\n";
                Smtp.send(prefs.email(), prefs.code(), prefs.email(), subject, body);
            } catch (Exception e) {
                prefs.addLog("告警邮件发送失败: " + shortMsg(e));
            }
        }
    }

    private void restartAndReport(String reason) {
        prefs.addLog(reason + "群玉飞书服务");
        Repair.restartForwarder();
        sleep(3000);
        Health h = Health.check();
        prefs.setLastCheck(System.currentTimeMillis());
        prefs.setLastStatus(h.summary());
        host.updateGuardNotification(h.ok() ? "群玉飞书运行正常" : "重启后异常：" + h.problems.get(0));
        prefs.addLog(reason + "结果: " + (h.ok() ? "已恢复正常" : h.problemsText()));
    }

    /** 开机脚本完成“远程重启自动输锁屏密码”后会把结果写到 DE files 目录，守护启动后读取并回执 */
    private void checkRemoteUnlockResult() {
        try {
            Context de = ctx.createDeviceProtectedStorageContext();
            File dir = de.getFilesDir();
            if (dir == null) return;
            File f = new File(dir, "remote_unlock_result.txt");
            if (!f.exists()) return;
            String res = "";
            try (FileInputStream fis = new FileInputStream(f)) {
                byte[] b = new byte[1024];
                int n = fis.read(b);
                if (n > 0) res = new String(b, 0, n, "UTF-8").trim();
            } catch (Throwable ignored) {}
            try { f.delete(); } catch (Throwable ignored) {}
            if (!res.isEmpty()) {
                prefs.addLog("远程重启后自动解锁: " + res);
                notifyRemoteUnlock(res);
            }
        } catch (Throwable t) {
            prefs.addLog("读取自动解锁结果失败: " + shortMsg(t));
        }
    }

    /** 把锁屏密码以 root-only 临时文件交给开机脚本（仅远程重启前写入） */
    public static void writeUnlockPinFile(String pin) {
        try {
            if (pin == null || pin.isEmpty() || !pin.matches("[0-9]+")) {
                Root.exec("rm -f /data/adb/qy_unlock_pin");
                return;
            }
            Root.exec("umask 077; printf '%s' '" + pin + "' > /data/adb/qy_unlock_pin; chmod 600 /data/adb/qy_unlock_pin");
        } catch (Throwable ignored) {}
    }

    private void autoUnlockAfterRemoteReboot() {
        try {
            // 仅“远程重启”（邮件指令）会在重启前写入 /data/adb/qy_unlock_pin；本地重启没有该文件，不处理
            String ls = Root.exec("ls /data/adb/qy_unlock_pin 2>/dev/null").out;
            if (ls == null || !ls.contains("qy_unlock_pin")) return;
            autoUnlockInner();
        } catch (Throwable t) {
            prefs.addLog("远程重启后自动解锁异常: " + shortMsg(t));
        } finally {
            try { Root.exec("rm -f /data/adb/qy_unlock_pin"); } catch (Throwable ignored) {}
        }
    }

    private void autoUnlockInner() {
        try {
            long deadline = System.currentTimeMillis() + 90000L;
            while (System.currentTimeMillis() < deadline && running) {
                String bc = Root.exec("getprop sys.boot_completed").out;
                if (bc != null && "1".equals(bc.trim())) break;
                sleep(2000);
            }
            sleep(1500);
            String pin = prefs.pin();
            for (int i = 0; i < 40 && running; i++) {
                String focus = Root.exec("dumpsys window | grep mCurrentFocus").out;
                focus = focus == null ? "" : focus;
                if (isLauncherFocus(focus)) {
                    String r = "已在桌面，无需输入锁屏密码";
                    prefs.addLog("远程重启后自动解锁: " + r);
                    notifyRemoteUnlock(r);
                    return;
                }
                if (Unlock.isSimPinFocus(focus)) {
                    sleep(2000);
                    continue;
                }
                if (!isKeyguardFocus(focus)) {
                    sleep(1500);
                    continue;
                }
                String ui = Unlock.dumpUi();
                if (Unlock.isSimPinScreen(ui)) {
                    sleep(2000);
                    continue;
                }
                sleep(1200);
                String res = Unlock.unlockToHome(pin);
                boolean ok = res != null && res.contains("已解锁");
                prefs.addLog("远程重启后自动解锁: " + (res == null ? "无返回" : res.replace('\n', ' ')));
                notifyRemoteUnlock(ok ? "已自动输入锁屏密码并进入桌面" : res);
                return;
            }
            String r = "等待锁屏界面超时，未自动输入锁屏密码";
            prefs.addLog("远程重启后自动解锁: " + r);
            notifyRemoteUnlock(r);
        } catch (Throwable t) {
            prefs.addLog("远程重启后自动解锁异常: " + shortMsg(t));
        }
    }

    private static boolean isLauncherFocus(String focus) {
        if (focus == null) return false;
        String f = focus.toLowerCase(Locale.US);
        return f.contains("launcher") || f.contains("com.android.home") || f.contains("home");
    }

    private static boolean isKeyguardFocus(String focus) {
        if (focus == null) return false;
        String f = focus.toLowerCase(Locale.US);
        return f.contains("keyguard") || f.contains("notificationshade")
                || f.contains("systemui") || f.contains("statusbar");
    }

    private void notifyRemoteUnlock(String result) {
        try {
            if (!prefs.replyMail()) return;
            String email = prefs.email();
            String code = prefs.code();
            if (email.isEmpty() || code.isEmpty()) return;
            String to = defaultRecipient("");
            if (to == null || to.isEmpty()) return;
            Smtp.send(email, code, to, "【群玉飞书】远程重启后自动解锁",
                    "手机已完成远程重启。\n\n自动解锁结果: " + result + "\n时间: " + now());
        } catch (Throwable t) {
            prefs.addLog("自动解锁通知邮件发送失败: " + shortMsg(t));
        }
    }

    // ---------------- 看门狗与唤醒锁 ----------------

    public void scheduleWatchdog() {
        try {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            Intent i = new Intent(ctx, WatchdogReceiver.class).setAction(Guard.ACTION_CHECK);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getBroadcast(ctx, 100, i, flags);
            long at = System.currentTimeMillis() + 60000L;
            boolean exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
        } catch (Throwable t) {
            prefs.addLog("设置守护闹钟失败: " + shortMsg(t));
        }
    }

    private void acquireWake(long ms) {
        try {
            PowerManager pm = (PowerManager) ctx.getSystemService(Context.POWER_SERVICE);
            if (pm == null) return;
            if (wakeLock == null) wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "qunyu:work");
            wakeLock.setReferenceCounted(false);
            wakeLock.acquire(ms);
        } catch (Throwable ignored) {}
    }

    private void releaseWake() {
        try {
            if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        } catch (Throwable ignored) {}
    }

    private static void sleep(long ms) {
        try { Thread.sleep(ms); } catch (InterruptedException ignored) {}
    }

    private static String now() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(new Date());
    }

    private static String shortMsg(Throwable t) {
        String m = t.getMessage();
        if (m == null || m.isEmpty()) m = t.getClass().getSimpleName();
        return m.length() > 120 ? m.substring(0, 120) : m;
    }
}
