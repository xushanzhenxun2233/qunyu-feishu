package com.qunyu.feishu.lite.ui;

import android.content.Context;
import android.view.View;

/** 主界面四个标签页的基类。 */
abstract class Page {
    final MainActivity act;
    final Context c;
    View root;

    Page(MainActivity act) {
        this.act = act;
        this.c = act;
    }

    abstract View build();

    /** 页面显示时刷新（每次切换回来、onResume 时调用） */
    void onShow() {}

    /** 页面可见期间的定时刷新（默认 1.5 秒一次，只更新轻量文本） */
    void onTick() {}
}
