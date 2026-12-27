package com.qunyu.feishu.guard;

/** 保活 / 远控模块用到的自身包名与组件名常量。 */
public final class Guard {
    public static final String PKG = "com.qunyu.feishu";
    public static final String SERVICE = "com.qunyu.feishu.core.QyService";
    public static final String LISTENER = "com.qunyu.feishu.core.NotifyListener";
    public static final String LISTENER_COMP = PKG + "/" + LISTENER;
    public static final String CAPTURE = "com.qunyu.feishu/.guard.CaptureActivity";
    public static final String ACTION_START = "com.qunyu.feishu.action.START";
    public static final String ACTION_CHECK = "com.qunyu.feishu.action.CHECK";
    public static final String ACTION_CHECK_MAIL = "com.qunyu.feishu.action.CHECK_MAIL";
    public static final String ACTION_REPAIR = "com.qunyu.feishu.action.REPAIR";
    public static final String ACTION_RELOAD = "com.qunyu.feishu.action.RELOAD";
    public static final String ACTION_TEST_MAIL = "com.qunyu.feishu.action.TEST_MAIL";
    public static final String ACTION_STOP_GUARD = "com.qunyu.feishu.action.STOP_GUARD";
    public static final String ACTION_STOP = "com.qunyu.feishu.action.STOP";

    private Guard() {}
}
