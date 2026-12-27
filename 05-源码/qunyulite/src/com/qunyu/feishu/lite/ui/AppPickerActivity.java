package com.qunyu.feishu.lite.ui;

import com.qunyu.feishu.lite.R;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** 应用选择页：列出已安装应用，支持搜索与多选，用于「应用通知」类规则过滤来源应用。 */
public class AppPickerActivity extends Activity {
    public static final String EXTRA_SELECTED = "selected_apps";

    private final LinkedHashSet<String> selected = new LinkedHashSet<String>();
    private List<ApplicationInfo> allApps = new ArrayList<ApplicationInfo>();
    private String query = "";
    private LinearLayout listBox;
    private TextView tvCount;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        QyTheme.init(this);
        ArrayList<String> init = getIntent() == null ? null : getIntent().getStringArrayListExtra(EXTRA_SELECTED);
        if (init != null) selected.addAll(init);
        loadApps();
        setContentView(buildUi());
        Qy.fullScreen(this);
        renderList();
    }

    private void loadApps() {
        PackageManager pm = getPackageManager();
        List<ApplicationInfo> list = null;
        try {
            list = pm.getInstalledApplications(0);
        } catch (Exception ignored) {
        }
        if (list == null) list = new ArrayList<ApplicationInfo>();
        final Collator collator = Collator.getInstance(Locale.CHINA);
        final PackageManager fpm = pm;
        List<ApplicationInfo> filtered = new ArrayList<ApplicationInfo>();
        String self = getPackageName();
        for (ApplicationInfo ai : list) {
            if (self.equals(ai.packageName)) continue;
            if (ai.enabled == false) continue;
            filtered.add(ai);
        }
        Collections.sort(filtered, new Comparator<ApplicationInfo>() {
            @Override
            public int compare(ApplicationInfo a, ApplicationInfo b) {
                String la = String.valueOf(a.loadLabel(fpm));
                String lb = String.valueOf(b.loadLabel(fpm));
                int r = collator.compare(la, lb);
                return r != 0 ? r : a.packageName.compareTo(b.packageName);
            }
        });
        allApps = filtered;
    }

    private View buildUi() {
        LinearLayout root = Qy.col(this);
        root.setBackgroundColor(QyTheme.surface);

        LinearLayout bar = Qy.row(this);
        bar.setPadding(Qy.dp(8), Qy.dp(10), Qy.dp(12), Qy.dp(6));
        bar.addView(Qy.iconBtn(this, R.drawable.ic_arrow_back, QyTheme.onSurface, 0, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        }));
        bar.addView(Qy.tv(this, "选择应用", 22, QyTheme.onSurface, 1), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView done = Qy.textBtn(this, "完成", QyTheme.primary);
        done.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finishWithResult();
            }
        });
        bar.addView(done);
        root.addView(bar);

        LinearLayout head = Qy.col(this);
        head.setPadding(Qy.dp(20), Qy.dp(4), Qy.dp(20), Qy.dp(8));
        QyTextField search = new QyTextField(this, "搜索应用", "应用名称或包名", InputType.TYPE_CLASS_TEXT, false);
        search.edit().addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                query = s == null ? "" : s.toString().trim().toLowerCase(Locale.ROOT);
                renderList();
            }
        });
        head.addView(search, Qy.match());
        tvCount = Qy.tv(this, "", 12, QyTheme.onSurfaceVariant, 0);
        LinearLayout.LayoutParams cp = Qy.match(10);
        cp.leftMargin = Qy.dp(4);
        head.addView(tvCount, cp);
        root.addView(head);

        ScrollView sv = Qy.scroll(this);
        listBox = Qy.col(this);
        listBox.setPadding(Qy.dp(16), Qy.dp(0), Qy.dp(16), Qy.dp(40));
        sv.addView(listBox, new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        root.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        return root;
    }

    private void renderList() {
        if (listBox == null) return;
        listBox.removeAllViews();
        PackageManager pm = getPackageManager();
        int shown = 0;
        for (final ApplicationInfo ai : allApps) {
            final String label = String.valueOf(ai.loadLabel(pm));
            final String pkg = ai.packageName;
            if (!query.isEmpty()) {
                if (!label.toLowerCase(Locale.ROOT).contains(query) && !pkg.toLowerCase(Locale.ROOT).contains(query)) continue;
            }
            shown++;
            LinearLayout row = Qy.row(this);
            row.setPadding(Qy.dp(8), Qy.dp(8), Qy.dp(4), Qy.dp(8));
            row.setBackground(Qy.ripple(android.graphics.Color.TRANSPARENT, 12, Qy.alpha(QyTheme.onSurface, 0x1F)));
            row.setClickable(true);

            ImageView icon = new ImageView(this);
            try {
                Drawable d = pm.getApplicationIcon(ai);
                icon.setImageDrawable(d);
            } catch (Exception ignored) {
            }
            icon.setLayoutParams(new LinearLayout.LayoutParams(Qy.dp(40), Qy.dp(40)));
            row.addView(icon);

            LinearLayout texts = Qy.col(this);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            tlp.leftMargin = Qy.dp(12);
            texts.addView(Qy.tv(this, label, 15, QyTheme.onSurface, 1));
            TextView p = Qy.tv(this, pkg, 11, QyTheme.onSurfaceVariant, 0);
            p.setSingleLine(true);
            p.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
            texts.addView(p, Qy.match(2));
            row.addView(texts, tlp);

            final QySwitch sw = new QySwitch(this);
            sw.setChecked(selected.contains(pkg), false);
            sw.setListener(new QySwitch.Listener() {
                @Override
                public void onChanged(boolean checked) {
                    if (checked) selected.add(pkg);
                    else selected.remove(pkg);
                    updateCount();
                }
            });
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            slp.leftMargin = Qy.dp(8);
            row.addView(sw, slp);

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    sw.setChecked(!sw.isChecked(), true);
                }
            });
            listBox.addView(row, Qy.match(2));
        }
        if (shown == 0) {
            TextView empty = Qy.tv(this, query.isEmpty() ? "没有可选择的应用" : "没有匹配的应用", 14, QyTheme.onSurfaceVariant, 0);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, Qy.dp(48), 0, Qy.dp(48));
            listBox.addView(empty, Qy.match());
        }
        updateCount();
    }

    private void updateCount() {
        if (tvCount != null) tvCount.setText("共 " + allApps.size() + " 个应用 · 已选 " + selected.size() + " 个");
    }

    private void finishWithResult() {
        Intent data = new Intent();
        data.putStringArrayListExtra(EXTRA_SELECTED, new ArrayList<String>(selected));
        setResult(RESULT_OK, data);
        finish();
    }

    @Override
    public void onBackPressed() {
        // 返回键同样带回已选结果，避免用户误以为选择丢失
        finishWithResult();
    }
}
