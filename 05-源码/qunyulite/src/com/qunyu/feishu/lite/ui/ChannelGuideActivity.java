package com.qunyu.feishu.lite.ui;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.qunyu.feishu.lite.R;
import com.qunyu.feishu.lite.core.ChannelGuide;
import com.qunyu.feishu.lite.core.ChannelSpec;

/** 通道配置教程：列表模式列出 8 种通道，详情模式展示「去哪找地址 / 密钥 / Token」。 */
public class ChannelGuideActivity extends Activity {
    public static final String EXTRA_TYPE = "channel_type";

    private String type;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        QyTheme.init(this);
        type = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_TYPE);
        if (!valid(type)) type = null;
        setContentView(buildUi());
        Qy.fullScreen(this);
    }

    private static boolean valid(String t) {
        if (t == null) return false;
        for (String s : ChannelSpec.TYPES) if (s.equals(t)) return true;
        return false;
    }

    private View buildUi() {
        LinearLayout root = Qy.col(this);
        root.setBackgroundColor(QyTheme.surface);

        LinearLayout bar = Qy.row(this);
        bar.setPadding(Qy.dp(8), Qy.dp(10), Qy.dp(12), Qy.dp(4));
        bar.addView(Qy.iconBtn(this, R.drawable.ic_arrow_back, QyTheme.onSurface, 0, new View.OnClickListener() {
            @Override
            public void onClick(View v) { finish(); }
        }));
        bar.addView(Qy.tv(this, type == null ? "通道配置教程" : ChannelGuide.title(type), 20, QyTheme.onSurface, 1),
                new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        if (type != null) {
            TextView all = Qy.textBtn(this, "全部通道", QyTheme.primary);
            all.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Intent i = new Intent(ChannelGuideActivity.this, ChannelGuideActivity.class);
                    i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    startActivity(i);
                    finish();
                }
            });
            bar.addView(all);
        }
        root.addView(bar);

        ScrollView sv = Qy.scroll(this);
        LinearLayout col = Qy.col(this);
        col.setPadding(Qy.dp(16), Qy.dp(8), Qy.dp(16), Qy.dp(40));
        sv.addView(col, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        if (type == null) {
            LinearLayout head = Qy.card(this, QyTheme.primaryContainer, 20, 18);
            head.addView(Qy.tv(this, "在哪里找地址、密钥、Token、授权码？", 17, QyTheme.onPrimaryContainer, 1));
            TextView d = Qy.tv(this, "按你要用的通道点进去，照着步骤复制对应的值，回到「添加转发通道」粘贴即可。每个教程最后都列了常见的失败原因。",
                    13, Qy.alpha(QyTheme.onPrimaryContainer, 0xDD), 0);
            d.setLineSpacing(Qy.dp(2), 1.15f);
            head.addView(d, Qy.match(8));
            col.addView(head, Qy.match(12));

            LinearLayout card = Qy.card(this);
            for (int i = 0; i < ChannelSpec.TYPES.length; i++) {
                final String t = ChannelSpec.TYPES[i];
                LinearLayout row = Qy.row(this);
                row.setPadding(0, Qy.dp(12), 0, Qy.dp(12));
                row.addView(Qy.badge(this, iconOf(ChannelSpec.icon(t)), QyTheme.secondaryContainer, QyTheme.onSecondaryContainer, 40));
                LinearLayout c = Qy.col(this);
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                clp.leftMargin = Qy.dp(14);
                clp.rightMargin = Qy.dp(8);
                row.addView(c, clp);
                c.addView(Qy.tv(this, ChannelSpec.label(t), 15, QyTheme.onSurface, 1));
                c.addView(Qy.tv(this, ChannelSpec.desc(t), 12, QyTheme.onSurfaceVariant, 0), Qy.match(2));
                row.addView(Qy.iconView(this, R.drawable.ic_chevron_right, QyTheme.onSurfaceVariant, 24));
                row.setClickable(true);
                row.setBackground(Qy.ripple(QyTheme.scLow, 12, Qy.alpha(QyTheme.onSurface, 0x14)));
                row.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        startActivity(new Intent(ChannelGuideActivity.this, ChannelGuideActivity.class).putExtra(EXTRA_TYPE, t));
                    }
                });
                card.addView(row);
                if (i < ChannelSpec.TYPES.length - 1) card.addView(Qy.divider(this));
            }
            col.addView(card, Qy.match(12));
        } else {
            LinearLayout head = Qy.card(this, QyTheme.primaryContainer, 20, 18);
            head.addView(Qy.tv(this, ChannelSpec.label(type), 19, QyTheme.onPrimaryContainer, 1));
            head.addView(Qy.tv(this, ChannelSpec.desc(type), 13, Qy.alpha(QyTheme.onPrimaryContainer, 0xDD), 0), Qy.match(6));
            col.addView(head, Qy.match(12));

            LinearLayout card = Qy.card(this);
            TextView text = Qy.tv(this, ChannelGuide.guide(type), 14, QyTheme.onSurface, 0);
            text.setLineSpacing(Qy.dp(4), 1.2f);
            card.addView(text);
            col.addView(card, Qy.match(12));

            TextView go = Qy.filled(this, "去配置这个通道", R.drawable.ic_add);
            go.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startActivity(new Intent(ChannelGuideActivity.this, ChannelEditActivity.class)
                            .putExtra(ChannelEditActivity.EXTRA_TYPE, type));
                }
            });
            col.addView(go, Qy.match(16));
            TextView tip = Qy.tv(this, "填完记得点「保存并发送测试」，收到测试消息才算配置成功。", 12, QyTheme.onSurfaceVariant, 0);
            tip.setPadding(Qy.dp(4), 0, Qy.dp(4), 0);
            col.addView(tip, Qy.match());
        }
        return root;
    }

    private static int iconOf(String name) {
        if ("mail".equals(name)) return R.drawable.ic_mail;
        if ("forum".equals(name)) return R.drawable.ic_forum;
        if ("webhook".equals(name)) return R.drawable.ic_webhook;
        if ("notifications".equals(name)) return R.drawable.ic_notifications;
        if ("sms".equals(name)) return R.drawable.ic_sms;
        return R.drawable.ic_send;
    }
}
