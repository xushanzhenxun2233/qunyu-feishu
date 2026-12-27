package com.qunyu.feishu.lite.ui;

import android.content.Context;
import android.text.TextUtils;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.qunyu.feishu.lite.R;
import com.qunyu.feishu.lite.core.Model;
import com.qunyu.feishu.lite.core.Tpl;

/** 转发记录行（首页“最近转发”和“记录”页共用）。 */
final class RecordViews {
    private RecordViews() {}

    static int sourceIcon(String type) {
        if (Model.CALL.equals(type)) return R.drawable.ic_call;
        if (Model.NOTIFY.equals(type)) return R.drawable.ic_notifications;
        return R.drawable.ic_sms;
    }

    static View row(Context c, Model.Record r, boolean compact) {
        LinearLayout row = Qy.row(c);
        row.setPadding(0, Qy.dp(9), 0, Qy.dp(9));

        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(Qy.dp(36), Qy.dp(36));
        row.addView(Qy.badge(c, sourceIcon(r.type),
                r.ok ? QyTheme.secondaryContainer : QyTheme.errorContainer,
                r.ok ? QyTheme.onSecondaryContainer : QyTheme.onErrorContainer, 36), bp);

        LinearLayout col = Qy.col(c);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        clp.leftMargin = Qy.dp(12);
        row.addView(col, clp);

        LinearLayout titleRow = Qy.row(c);
        TextView title = Qy.tv(c, r.title == null || r.title.isEmpty() ? "（无标题）" : r.title, 14, QyTheme.onSurface, 1);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        titleRow.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView time = Qy.tv(c, Tpl.fmtShort(r.time), 11, QyTheme.onSurfaceVariant, 0);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.leftMargin = Qy.dp(8);
        titleRow.addView(time, tlp);
        col.addView(titleRow);

        if (r.content != null && !r.content.isEmpty()) {
            TextView content = Qy.tv(c, r.content.replace('\n', ' '), 12, QyTheme.onSurfaceVariant, 0);
            content.setMaxLines(compact ? 1 : 2);
            content.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams pl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            pl.topMargin = Qy.dp(2);
            col.addView(content, pl);
        }

        String meta = (r.rule == null || r.rule.isEmpty() ? "未命名规则" : r.rule) + " → " + (r.channel == null || r.channel.isEmpty() ? "通道" : r.channel);
        TextView mt = Qy.tv(c, meta, 11, QyTheme.onSurfaceVariant, 0);
        LinearLayout.LayoutParams ml = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        ml.topMargin = Qy.dp(3);
        col.addView(mt, ml);

        if (!r.ok) {
            TextView err = Qy.tv(c, "发送失败：" + (r.detail == null || r.detail.isEmpty() ? "未知错误" : r.detail), 11, QyTheme.error, 0);
            err.setMaxLines(2);
            err.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams el = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            el.topMargin = Qy.dp(2);
            col.addView(err, el);
        }

        ImageView st = Qy.iconView(c, r.ok ? R.drawable.ic_check_circle : R.drawable.ic_error, r.ok ? QyTheme.primary : QyTheme.error, 20);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(Qy.dp(20), Qy.dp(20));
        slp.leftMargin = Qy.dp(8);
        row.addView(st, slp);
        return row;
    }
}
