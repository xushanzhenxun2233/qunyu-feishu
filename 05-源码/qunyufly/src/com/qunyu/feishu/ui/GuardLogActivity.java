package com.qunyu.feishu.ui;

import com.qunyu.feishu.R;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.qunyu.feishu.guard.GuardPrefs;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 守护日志页：查看保活 / 远控模块的最近运行日志，可手动刷新或清空。 */
public class GuardLogActivity extends Activity {
    private GuardPrefs prefs;
    private TextView tvLog;
    private TextView tvEmpty;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final SimpleDateFormat clock = new SimpleDateFormat("HH:mm:ss", Locale.CHINA);

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, 2000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        QyTheme.init(this);
        prefs = new GuardPrefs(this);
        setContentView(buildUi());
        Qy.fullScreen(this);
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.removeCallbacks(ticker);
        handler.postDelayed(ticker, 2000);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
    }

    private View buildUi() {
        LinearLayout root = Qy.col(this);
        root.setBackgroundColor(QyTheme.surface);

        LinearLayout bar = Qy.row(this);
        bar.setPadding(Qy.dp(8), Qy.dp(10), Qy.dp(8), Qy.dp(6));
        bar.addView(Qy.iconBtn(this, R.drawable.ic_arrow_back, QyTheme.onSurface, 0, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        }));
        bar.addView(Qy.tv(this, "守护日志", 22, QyTheme.onSurface, 1), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(Qy.iconBtn(this, R.drawable.ic_refresh, QyTheme.onSurfaceVariant, 0, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                refresh();
                Qy.snack(GuardLogActivity.this, "已刷新");
            }
        }));
        bar.addView(Qy.iconBtn(this, R.drawable.ic_delete_sweep, QyTheme.onSurfaceVariant, 0, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Qy.confirmDanger(GuardLogActivity.this, "清空日志", "确定清空全部守护日志吗？此操作不可恢复。", "清空", new Runnable() {
                    @Override
                    public void run() {
                        prefs.clearLog();
                        refresh();
                    }
                });
            }
        }));
        root.addView(bar);

        LinearLayout info = Qy.col(this);
        info.setPadding(Qy.dp(20), Qy.dp(2), Qy.dp(20), Qy.dp(10));
        info.addView(Qy.tv(this, "记录远程指令接收、悬浮窗提醒、命令执行与体检修复等事件，最新记录在最上方。", 12, QyTheme.onSurfaceVariant, 0));
        root.addView(info);

        ScrollView sv = Qy.scroll(this);
        LinearLayout wrap = Qy.col(this);
        wrap.setPadding(Qy.dp(16), Qy.dp(0), Qy.dp(16), Qy.dp(40));

        LinearLayout card = Qy.card(this, QyTheme.scLow, 16, 16);
        tvLog = Qy.mono(this, "", 12, QyTheme.onSurface);
        card.addView(tvLog, Qy.match());
        tvEmpty = Qy.tv(this, "暂无日志。启动守护后，远程指令与体检记录会显示在这里。", 13, QyTheme.onSurfaceVariant, 0);
        tvEmpty.setPadding(0, Qy.dp(8), 0, Qy.dp(8));
        card.addView(tvEmpty, Qy.match());

        wrap.addView(card, Qy.match());
        sv.addView(wrap, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        return root;
    }

    private void refresh() {
        if (tvLog == null) return;
        String log = prefs.log();
        if (log == null) log = "";
        boolean empty = log.trim().isEmpty();
        tvEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        tvLog.setVisibility(empty ? View.GONE : View.VISIBLE);
        if (!empty) {
            String cur = tvLog.getText() == null ? "" : tvLog.getText().toString();
            if (!log.equals(cur)) {
                tvLog.setText(log);
            }
        }
    }
}
