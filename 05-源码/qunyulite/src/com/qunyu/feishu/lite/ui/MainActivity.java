package com.qunyu.feishu.lite.ui;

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
import android.widget.TextView;

import com.qunyu.feishu.lite.R;
import com.qunyu.feishu.lite.core.Perms;
import com.qunyu.feishu.lite.core.Repo;

/** 主力机轻量版主界面：首页 / 规则 / 记录 / 设置，无常驻服务。 */
public class MainActivity extends Activity {
    public static final String EXTRA_TAB = "open_tab";

    private FrameLayout content;
    private QyNavBar nav;
    private TextView fab;
    private final Page[] pages = new Page[4];
    private int tab = 0;
    private boolean appliedDark = false;
    private boolean resumedOnce = false;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            Page p = pages[tab];
            if (p != null) { try { p.onTick(); } catch (Throwable ignored) {} }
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
        if (Repo.get(this).agreed()) {
            afterAgree();
        } else {
            showAgreement();
        }
        selectTab(0);
        handleIntent(getIntent());
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        int t = intent.getIntExtra(EXTRA_TAB, -1);
        if (t >= 0 && t <= 3) selectTab(t);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    private void afterAgree() {
        // Root 是可选增强：启动时绝不自动申请 su（否则每次打开都会弹「未授予 Root 权限」提示）。
        // 仅当旧版曾部署过「每 60 秒 am start」的看门狗脚本时，这里静默清理一次，防止应用被自动拉到前台。
        com.qunyu.feishu.lite.core.RootKeep.cleanupLegacyAsync(this);
        if (Build.VERSION.SDK_INT >= 33 && !Perms.notifications(this)) {
            try { requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 200); }
            catch (Throwable ignored) {}
        }
    }

    private void showAgreement() {
        String msg = "欢迎使用「群玉飞书 · 主力机」。开始使用前，请仔细阅读并同意以下条款：\n\n"
                + "1. 本软件会把手机收到的短信、来电、应用通知转发到你自行配置的第三方服务或另一台手机。\n\n"
                + "2. 上述信息属于高度敏感的个人信息，转发过程会经过第三方服务器或短信通道，存在信息泄露、被他人窃取或滥用的风险。\n\n"
                + "3. 请妥善保管转发通道地址、密钥与授权码，按需开启转发功能；不使用请及时关闭。\n\n"
                + "4. 本软件按“现状”提供，作者「椰子味」不对任何功能（包括转发成功率、实时性）作任何明示或默示的担保，也不承担因使用或无法使用本软件造成的任何直接或间接损失（包括信息泄露、财产损失、数据丢失等）。\n\n"
                + "5. 请确保使用行为符合当地法律法规，违规使用的责任由使用者自行承担。\n\n"
                + "点击「同意并继续」即表示你已阅读并接受上述内容；不同意请退出。";
        Qy.choose(this, "用户协议与免责声明", msg, "不同意并退出", "同意并继续",
                new Runnable() {
                    @Override
                    public void run() { finishAffinity(); }
                },
                new Runnable() {
                    @Override
                    public void run() {
                        Repo.get(MainActivity.this).setAgreed(true);
                        afterAgree();
                    }
                });
    }

    private View buildUi() {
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
            public void onClick(View v) { startActivity(new Intent(MainActivity.this, RuleEditActivity.class)); }
        });
        wrap.addView(fab);
        root.addView(wrap, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        nav = new QyNavBar(this,
                new int[]{R.drawable.ic_home, R.drawable.ic_rule, R.drawable.ic_history, R.drawable.ic_settings},
                new String[]{"首页", "规则", "记录", "设置"},
                new QyNavBar.Listener() {
                    @Override
                    public void onTab(int index) { selectTab(index); }
                });
        root.addView(nav, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Qy.dp(76)));
        return root;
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

    public int getTab() { return tab; }

    @Override
    protected void onResume() {
        super.onResume();
        QyTheme.init(this);
        if (resumedOnce && QyTheme.dark != appliedDark) { recreate(); return; }
        resumedOnce = true;
        Qy.fullScreen(this);
        Page p = pages[tab];
        if (p != null) { try { p.onShow(); } catch (Throwable ignored) {} }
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
        if (tab != 0) { selectTab(0); return; }
        super.onBackPressed();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        Page p = pages[tab];
        if (p != null) { try { p.onShow(); } catch (Throwable ignored) {} }
        Qy.snack(this, "权限状态已更新");
    }
}
