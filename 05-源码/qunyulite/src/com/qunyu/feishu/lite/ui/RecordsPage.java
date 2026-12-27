package com.qunyu.feishu.lite.ui;

import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.qunyu.feishu.lite.R;
import com.qunyu.feishu.lite.core.Model;
import com.qunyu.feishu.lite.core.Repo;

import java.util.ArrayList;
import java.util.List;

/** 转发记录页：按来源筛选、展示每条记录的规则 / 通道 / 结果，可清空。 */
class RecordsPage extends Page {
    private final Repo repo;
    private int filter = 0;
    private LinearLayout chipRow, listBox;
    private TextView subtitle;
    private static final String[] FILTER_LABELS = {"全部", "短信", "来电", "应用通知"};
    private static final String[] FILTER_TYPES = {null, Model.SMS, Model.CALL, Model.NOTIFY};

    RecordsPage(MainActivity act) {
        super(act);
        repo = Repo.get(act);
    }

    @Override
    View build() {
        ScrollView sv = Qy.scroll(c);
        LinearLayout root = Qy.col(c);
        root.setPadding(Qy.dp(16), 0, Qy.dp(16), Qy.dp(40));
        sv.addView(root, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));

        LinearLayout head = Qy.row(c);
        head.setPadding(Qy.dp(4), Qy.dp(22), 0, Qy.dp(10));
        LinearLayout headCol = Qy.col(c);
        headCol.addView(Qy.tv(c, "转发记录", 26, QyTheme.onSurface, 1));
        subtitle = Qy.tv(c, "", 13, QyTheme.onSurfaceVariant, 0);
        headCol.addView(subtitle, Qy.match(4));
        head.addView(headCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        ImageView clear = Qy.iconBtn(c, R.drawable.ic_delete_sweep, QyTheme.onSurfaceVariant, 0, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (repo.records().isEmpty()) {
                    Qy.snack(act, "暂无记录");
                    return;
                }
                Qy.confirmDanger(act, "清空转发记录", "将删除全部转发记录（不影响规则和通道配置），确定继续吗？", "清空", new Runnable() {
                    @Override
                    public void run() {
                        repo.clearRecords();
                        refresh();
                        Qy.snack(act, "记录已清空");
                    }
                });
            }
        });
        head.addView(clear);
        root.addView(head);

        HorizontalScrollView hs = new HorizontalScrollView(c);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        chipRow = Qy.row(c);
        hs.addView(chipRow);
        root.addView(hs, Qy.match());

        listBox = Qy.col(c);
        LinearLayout.LayoutParams llp = Qy.match(14);
        root.addView(listBox, llp);
        return sv;
    }

    @Override
    void onShow() {
        refresh();
    }

    @Override
    void onTick() {
        // 仅在记录数量变化时重建，避免打断阅读
        if (lastCount != repo.records().size()) refresh();
    }

    private int lastCount = -1;

    private void refresh() {
        chipRow.removeAllViews();
        for (int i = 0; i < FILTER_LABELS.length; i++) {
            final int idx = i;
            TextView chip = Qy.chip(c, FILTER_LABELS[i], filter == i);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            if (i > 0) lp.leftMargin = Qy.dp(8);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    filter = idx;
                    refresh();
                }
            });
            chipRow.addView(chip, lp);
        }

        List<Model.Record> all = repo.records();
        lastCount = all.size();
        subtitle.setText("最近 " + all.size() + " 条 · 今日 " + repo.todayCount(null) + " 条");

        listBox.removeAllViews();
        List<Model.Record> show = new ArrayList<Model.Record>();
        String type = FILTER_TYPES[filter];
        for (Model.Record r : all) {
            if (type == null || type.equals(r.type)) show.add(r);
        }
        if (show.isEmpty()) {
            LinearLayout card = Qy.card(c);
            LinearLayout empty = Qy.col(c);
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.setPadding(0, Qy.dp(18), 0, Qy.dp(18));
            LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(Qy.dp(52), Qy.dp(52));
            bp.gravity = Gravity.CENTER_HORIZONTAL;
            empty.addView(Qy.badge(c, R.drawable.ic_history, QyTheme.scHighest, QyTheme.onSurfaceVariant, 52), bp);
            TextView t = Qy.tv(c, "暂无转发记录", 15, QyTheme.onSurface, 1);
            LinearLayout.LayoutParams tp = Qy.match(12);
            tp.gravity = Gravity.CENTER_HORIZONTAL;
            empty.addView(t, tp);
            TextView d = Qy.tv(c, "每次转发（成功或失败）都会记录在这里", 12, QyTheme.onSurfaceVariant, 0);
            d.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams dp = Qy.match(6);
            dp.gravity = Gravity.CENTER_HORIZONTAL;
            empty.addView(d, dp);
            card.addView(empty);
            listBox.addView(card, Qy.match());
            return;
        }
        int limit = Math.min(show.size(), 100);
        for (int i = 0; i < limit; i++) {
            LinearLayout card = Qy.card(c, QyTheme.scLow, 16, 14);
            card.addView(RecordViews.row(c, show.get(i), false));
            listBox.addView(card, Qy.match(i == 0 ? 0 : 10));
        }
        if (show.size() > limit) {
            TextView more = Qy.tv(c, "仅显示最近 " + limit + " 条，共 " + show.size() + " 条", 12, QyTheme.onSurfaceVariant, 0);
            more.setGravity(Gravity.CENTER);
            listBox.addView(more, Qy.match(10));
        }
    }
}
