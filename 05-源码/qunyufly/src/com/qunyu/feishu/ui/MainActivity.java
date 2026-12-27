package com.qunyu.feishu.ui;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.qunyu.feishu.R;
import com.qunyu.feishu.core.Perms;
import com.qunyu.feishu.core.QyService;
import com.qunyu.feishu.core.Repo;
import com.qunyu.feishu.guard.Guard;
import com.qunyu.feishu.guard.Repair;

/** 主界面：四个标签页（首页 / 规则 / 记录 / 设置）+ 底部导航栏 + 扩展 FAB + 首次强制 Root 授权门禁。 */
public class MainActivity extends Activity {
    public static final String EXTRA_TAB = "open_tab";
    public static final String EXTRA_SCROLL_GUARD = "scroll_guard";

    private FrameLayout content;
    private QyNavBar nav;
    private TextView fab;
    private final Page[] pages = new Page[4];
    private int tab = 0;
    private boolean appliedDark = false;
    private boolean resumedOnce = false;
    private final Handler handler = new Handler(Looper.getMainLooper());

    /** 首次使用强制门禁：两个依赖 Root 的模块（验证码一键填充 / 保活与远控）必须先授权 Root 才能使用 */
    private View rootGate;
    private TextView gateStatus;
    private boolean gateBusy = false;
    private boolean gateAutoTried = false;
    private boolean gateGuideOpened = false;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            Page p = pages[tab];
            if (p != null) {
                try { p.onTick(); } catch (Throwable ignored) {}
            }
            handler.postDelayed(this, 1500);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        QyTheme.init(this);
        appliedDark = QyTheme.dark;
        setContentView(buildUi());
        Qy.fullScreen(this);

        if (com.qunyu.feishu.core.Repo.get(this).agreed()) {
            afterAgree();
        } else {
            showAgreement();
        }
        selectTab(0);
        handleIntent(getIntent());
    }

    /** 处理外部传入的跳转参数（如配置引导跳转到「设置 → 保活与远控」） */
    private void handleIntent(Intent intent) {
        if (intent == null) return;
        int t = intent.getIntExtra(EXTRA_TAB, -1);
        if (t >= 0 && t <= 3) selectTab(t);
        if (intent.getBooleanExtra(EXTRA_SCROLL_GUARD, false)) {
            intent.removeExtra(EXTRA_SCROLL_GUARD);
            Page p = pages[3];
            if (p instanceof SettingsPage) {
                try { ((SettingsPage) p).scrollToGuard(); } catch (Throwable ignored) {}
            }
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    /** 同意用户协议后：启动前台服务并申请通知权限；Root 未授权时显示强制授权门禁 */
    private void afterAgree() {
        QyService.startAction(this, Guard.ACTION_START);
        // 多任务管理界面隐藏本应用，减少被一键清理 / 杀后台的概率
        Perms.hideFromRecents(this);
        if (Build.VERSION.SDK_INT >= 33 && !Perms.notifications(this)) {
            try {
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 200);
            } catch (Throwable ignored) {}
        }
        ensureRootGate();
    }

    /** 首次进入软件：用户协议与免责声明（不同意则退出） */
    private void showAgreement() {
        String msg = "欢迎使用「群玉飞书」。开始使用前，请仔细阅读并同意以下条款：\n\n" +
                "1. 本软件的核心功能是将你手机收到的短信、来电记录、应用通知等内容，通过网络转发到你自行配置的第三方服务（飞书、钉钉、企业微信、邮件、Webhook、Bark、Telegram 等），并可接收邮件指令执行远程控制操作（解锁、截图、拍照、重启等）。\n\n" +
                "2. 上述信息属于高度敏感的个人信息，转发过程会经过第三方服务器，存在信息泄露、被他人窃取或滥用的风险；远程控制功能若被他人利用，可能导致设备被操作、数据被查看或财产损失。\n\n" +
                "3. 请妥善保管你的转发通道地址、邮箱授权码、锁屏密码、SIM 卡 PIN 码，仅在可信的网络与设备环境中按需使用；不使用时请及时关闭转发与守护功能。\n\n" +
                "4. 本软件按“现状”提供，作者「椰子味」不对任何功能（包括但不限于转发成功率、实时性、保活效果、远程控制结果）作任何明示或默示的担保，也不承担因使用或无法使用本软件而造成的任何直接或间接损失（包括但不限于信息泄露、财产损失、数据丢失、设备损坏等）。\n\n" +
                "5. 请确保使用行为符合当地法律法规，因违规使用产生的一切责任由使用者自行承担。\n\n" +
                "点击「同意并继续」即表示你已阅读、理解并接受上述全部内容；如不同意，请点击「不同意并退出」。";
        Qy.choose(this, "用户协议与免责声明", msg, "不同意并退出", "同意并继续",
                new Runnable() {
                    @Override
                    public void run() {
                        finishAffinity();
                    }
                },
                new Runnable() {
                    @Override
                    public void run() {
                        com.qunyu.feishu.core.Repo.get(MainActivity.this).setAgreed(true);
                        afterAgree();
                        // 首次同意协议后先强制完成 Root 授权（门禁），授权成功后才进入配置引导
                    }
                });
    }

    private View buildUi() {
        FrameLayout shell = new FrameLayout(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(QyTheme.surface);

        FrameLayout wrap = new FrameLayout(this);
        content = new FrameLayout(this);
        wrap.addView(content, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        fab = Qy.btn(this, "新建规则", QyTheme.primaryContainer, QyTheme.onPrimaryContainer, R.drawable.ic_add, false);
        fab.setElevation(Qy.dp(3));
        fab.setPadding(Qy.dp(20), Qy.dp(16), Qy.dp(22), Qy.dp(16));
        fab.setTextSize(15);
        FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, Qy.dp(56));
        flp.gravity = Gravity.BOTTOM | Gravity.END;
        flp.setMargins(0, 0, Qy.dp(16), Qy.dp(16));
        fab.setLayoutParams(flp);
        fab.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, RuleEditActivity.class));
            }
        });
        wrap.addView(fab);
        root.addView(wrap, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        nav = new QyNavBar(this,
                new int[]{R.drawable.ic_home, R.drawable.ic_rule, R.drawable.ic_history, R.drawable.ic_settings},
                new String[]{"首页", "规则", "记录", "设置"},
                new QyNavBar.Listener() {
                    @Override
                    public void onTab(int index) {
                        selectTab(index);
                    }
                });
        root.addView(nav, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Qy.dp(76)));
        shell.addView(root, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        rootGate = buildRootGate();
        rootGate.setVisibility(View.GONE);
        shell.addView(rootGate, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        return shell;
    }

    /* ======================= 首次强制 Root 授权门禁 ======================= */

    /** 构建全屏 Root 授权门禁：两个依赖 Root 的模块必须授权后才能继续使用 */
    private View buildRootGate() {
        ScrollView sv = Qy.scroll(this);
        sv.setBackgroundColor(QyTheme.surface);
        sv.setClickable(true);
        sv.setFocusable(true);
        LinearLayout col = Qy.col(this);
        col.setPadding(Qy.dp(24), Qy.dp(44), Qy.dp(24), Qy.dp(32));
        sv.addView(col, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));

        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.gravity = Gravity.CENTER_HORIZONTAL;
        col.addView(Qy.badge(this, R.drawable.ic_shield, QyTheme.errorContainer, QyTheme.onErrorContainer, 68), blp);

        TextView title = Qy.tv(this, "先完成 Root 授权", 24, QyTheme.onSurface, 1);
        title.setGravity(Gravity.CENTER);
        col.addView(title, Qy.match(18));

        TextView sub = Qy.tv(this, "群玉飞书的以下两个核心模块必须要有 Root 权限，授权成功后才能继续使用：", 14, QyTheme.onSurfaceVariant, 0);
        sub.setGravity(Gravity.CENTER);
        sub.setLineSpacing(Qy.dp(2), 1.15f);
        col.addView(sub, Qy.match(12));

        LinearLayout card = Qy.card(this);
        LinearLayout r1 = Qy.row(this);
        r1.setPadding(0, Qy.dp(8), 0, Qy.dp(8));
        r1.addView(Qy.badge(this, R.drawable.ic_bolt, QyTheme.secondaryContainer, QyTheme.onSecondaryContainer, 40));
        LinearLayout c1 = Qy.col(this);
        LinearLayout.LayoutParams c1lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        c1lp.leftMargin = Qy.dp(14);
        r1.addView(c1, c1lp);
        c1.addView(Qy.tv(this, "① 验证码一键填充", 15, QyTheme.onSurface, 1));
        c1.addView(Qy.tv(this, "识别到验证码后，点「一键填充」通过 root 把验证码直接输入当前输入框", 12, QyTheme.onSurfaceVariant, 0), Qy.match(2));
        card.addView(r1);
        card.addView(Qy.divider(this));
        LinearLayout r2 = Qy.row(this);
        r2.setPadding(0, Qy.dp(8), 0, Qy.dp(8));
        r2.addView(Qy.badge(this, R.drawable.ic_shield, QyTheme.tertiaryContainer, QyTheme.onTertiaryContainer, 40));
        LinearLayout c2 = Qy.col(this);
        LinearLayout.LayoutParams c2lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        c2lp.leftMargin = Qy.dp(14);
        r2.addView(c2, c2lp);
        c2.addView(Qy.tv(this, "② 保活与远控", 15, QyTheme.onSurface, 1));
        c2.addView(Qy.tv(this, "自动修复权限与白名单、远程解锁 / 重启 / 截图 / 前置拍照 / 充电限制", 12, QyTheme.onSurfaceVariant, 0), Qy.match(2));
        card.addView(r2);
        col.addView(card, Qy.match(16));

        gateStatus = Qy.tv(this, "尚未授权", 13, QyTheme.error, 1);
        gateStatus.setGravity(Gravity.CENTER);
        gateStatus.setLineSpacing(Qy.dp(2), 1.15f);
        col.addView(gateStatus, Qy.match(16));

        TextView btnRoot = Qy.filled(this, "获取 Root 权限并修复", R.drawable.ic_shield);
        btnRoot.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                checkRootGate();
            }
        });
        col.addView(btnRoot, Qy.match(0));

        TextView btnMagisk = Qy.outlined(this, "打开 Magisk 授权", 0);
        btnMagisk.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openRootManager();
            }
        });
        col.addView(btnMagisk, Qy.match(10));

        TextView steps = Qy.tv(this, "操作步骤：\n" +
                "1. 点「获取 Root 权限并修复」，手机会弹出「超级用户请求」，点「允许」；\n" +
                "2. 如果没弹出，点「打开 Magisk 授权」→ 左侧「超级用户」→ 找到「群玉飞书」并打开开关（KernelSU 在「超级用户」里允许）；\n" +
                "3. 回到本应用会自动重新检测，授权成功后即可进入配置引导。\n\n" +
                "Root 权限仅用于上述两个模块：补齐权限与后台白名单、验证码注入、远控指令（解锁 / 重启 / 截图 / 拍照 / 充电限制），不会上传任何数据。", 12, QyTheme.onSurfaceVariant, 0);
        steps.setLineSpacing(Qy.dp(3), 1.15f);
        col.addView(steps, Qy.match(18));

        TextView quit = Qy.textBtn(this, "退出应用", QyTheme.onSurfaceVariant);
        quit.setGravity(Gravity.CENTER);
        quit.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finishAffinity();
            }
        });
        col.addView(quit, Qy.match(8));
        return sv;
    }

    private void setGateStatus(String text, boolean good) {
        if (gateStatus == null) return;
        gateStatus.setText(text);
        gateStatus.setTextColor(good ? QyTheme.primary : QyTheme.error);
    }

    private void showRootGate() {
        if (rootGate == null) return;
        if (rootGate.getVisibility() != View.VISIBLE) {
            rootGate.setVisibility(View.VISIBLE);
            setGateStatus("尚未授权，点下方按钮获取 Root 权限", false);
        }
    }

    private void hideRootGate() {
        if (rootGate != null) rootGate.setVisibility(View.GONE);
    }

    /** 同意协议后 / 每次回到界面：Root 未授权就强制显示门禁，并自动发起一次授权请求 */
    private void ensureRootGate() {
        if (!Repo.get(this).agreed()) return;
        // 已经成功授权过（持久化标记）就不再显示门禁，避免每次进入应用都闪一下
        if (Perms.rootCached() || Repo.get(this).rootGranted()) {
            hideRootGate();
            return;
        }
        // 从未授权过：先在后台静默检测，确认拿不到 Root 才显示全屏门禁
        if (!gateAutoTried) {
            gateAutoTried = true;
            checkRootGate();
        }
    }

    /** 后台检测 / 请求 Root，成功后顺手执行一次完整修复并放行 */
    private void checkRootGate() {
        if (gateBusy) return;
        gateBusy = true;
        setGateStatus("正在请求 Root 权限，请在弹出的「超级用户请求」中点「允许」…", false);
        new Thread(new Runnable() {
            @Override
            public void run() {
                final boolean ok = Perms.checkRoot();
                if (ok) {
                    try { Repair.fullRepair(); } catch (Throwable ignored) {}
                    QyService.startAction(MainActivity.this, Guard.ACTION_RELOAD);
                }
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        gateBusy = false;
                        if (ok) {
                            Repo.get(MainActivity.this).setRootGranted(true);
                            setGateStatus("Root 已授权，正在进入…", true);
                            hideRootGate();
                            openGuideOnce();
                        } else {
                            showRootGate();
                            setGateStatus("未获取到 Root 权限：请在弹窗中点「允许」；没有弹窗就点「打开 Magisk 授权」→ 超级用户 → 打开「群玉飞书」的开关，再回来重试", false);
                        }
                    }
                });
            }
        }).start();
    }

    /** 打开 Root 管理器（Magisk / KernelSU / APatch），方便用户手动允许本应用 */
    private void openRootManager() {
        String[] pkgs = {"com.topjohnwu.magisk", "me.weishu.kernelsu", "me.bmax.apatch"};
        for (String pkg : pkgs) {
            try {
                Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
                if (i != null) {
                    startActivity(i);
                    return;
                }
            } catch (Throwable ignored) {}
        }
        Qy.snack(this, "没有找到 Magisk / KernelSU，请手动打开 Root 管理器允许本应用");
    }

    /** Root 授权通过后，首次进入自动打开配置引导（已配置过通道/规则则不再打扰） */
    private void openGuideOnce() {
        if (gateGuideOpened) return;
        Repo r = Repo.get(this);
        if (r.channels().isEmpty() && r.rules().isEmpty()) {
            gateGuideOpened = true;
            try { startActivity(new Intent(this, GuideActivity.class)); } catch (Throwable ignored) {}
        }
    }

    private Page createPage(int index) {
        if (index == 0) return new HomePage(this);
        if (index == 1) return new RulesPage(this);
        if (index == 2) return new RecordsPage(this);
        return new SettingsPage(this);
    }

    public void selectTab(int index) {
        if (index < 0 || index > 3) return;
        tab = index;
        nav.select(index);
        content.removeAllViews();
        if (pages[index] == null) {
            pages[index] = createPage(index);
            pages[index].root = pages[index].build();
        }
        content.addView(pages[index].root, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        try { pages[index].onShow(); } catch (Throwable ignored) {}
        fab.setVisibility(index == 0 || index == 1 ? View.VISIBLE : View.GONE);
    }

    public int getTab() {
        return tab;
    }

    @Override
    protected void onResume() {
        super.onResume();
        QyTheme.init(this);
        if (resumedOnce && QyTheme.dark != appliedDark) {
            recreate();
            return;
        }
        resumedOnce = true;
        Qy.fullScreen(this);
        Perms.hideFromRecents(this);
        if (Repo.get(this).agreed()) {
            if (Perms.rootCached() || Repo.get(this).rootGranted()) hideRootGate();
            else ensureRootGate();
        }
        Page p = pages[tab];
        if (p != null) {
            try { p.onShow(); } catch (Throwable ignored) {}
        }
        handler.removeCallbacks(ticker);
        handler.postDelayed(ticker, 1500);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(ticker);
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (rootGate != null && rootGate.getVisibility() == View.VISIBLE) {
            Qy.snack(this, "请先完成 Root 授权，否则验证码填充与保活远控都无法使用");
            return;
        }
        if (tab != 0) {
            selectTab(0);
            return;
        }
        super.onBackPressed();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        Page p = pages[tab];
        if (p != null) {
            try { p.onShow(); } catch (Throwable ignored) {}
        }
        Qy.snack(this, "权限状态已更新");
    }
}
