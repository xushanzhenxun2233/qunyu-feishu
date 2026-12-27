package com.qunyu.feishu.lite.core;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 标题 / 内容模板渲染。 */
public final class Tpl {
    private Tpl() {}

    public static String defaultTitle(String source) {
        if (Model.CALL.equals(source)) return "【{callType}】{from}";
        if (Model.NOTIFY.equals(source)) return "【{app}】{title}";
        return "【短信】{from}";
    }

    public static String defaultContent(String source) {
        if (Model.CALL.equals(source)) {
            return "号码：{from}\n联系人：{contact}\n类型：{callType}\n时间：{time}\n设备：{device}";
        }
        if (Model.NOTIFY.equals(source)) {
            return "{content}\n\n应用：{app}\n时间：{time}\n设备：{device}";
        }
        return "{content}\n\n时间：{time}\n设备：{device}";
    }

    /** 规则模板为空时回落到该来源的默认模板 */
    public static String title(Model.Rule r, Model.Msg m, String device) {
        String tpl = r != null && r.titleTpl != null && !r.titleTpl.trim().isEmpty() ? r.titleTpl : defaultTitle(m.type);
        return render(tpl, r, m, device);
    }

    public static String content(Model.Rule r, Model.Msg m, String device) {
        String tpl = r != null && r.contentTpl != null && !r.contentTpl.trim().isEmpty() ? r.contentTpl : defaultContent(m.type);
        return render(tpl, r, m, device);
    }

    public static String render(String tpl, Model.Rule r, Model.Msg m, String device) {
        if (tpl == null) return "";
        String s = tpl;
        String from = m.from == null ? "" : m.from;
        String content = m.content == null ? "" : m.content;
        String title = m.title == null ? "" : m.title;
        String app = m.appName == null ? "" : m.appName;
        if (Model.NOTIFY.equals(m.type) && app.isEmpty()) app = m.pkg == null ? "" : m.pkg;
        s = s.replace("{from}", from);
        s = s.replace("{content}", content);
        s = s.replace("{title}", title);
        s = s.replace("{app}", app);
        s = s.replace("{pkg}", m.pkg == null ? "" : m.pkg);
        s = s.replace("{time}", fmt(m.time));
        s = s.replace("{device}", device == null ? "" : device);
        s = s.replace("{type}", Model.sourceLabel(m.type));
        s = s.replace("{rule}", r == null || r.name == null ? "" : r.name);
        s = s.replace("{callType}", m.callType == null ? "" : m.callType);
        s = s.replace("{contact}", m.contact == null || m.contact.isEmpty() ? "未知号码" : m.contact);
        s = s.replace("{sim}", m.sim == null ? "" : m.sim);
        return s;
    }

    public static String fmt(long timeMs) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(new Date(timeMs));
    }

    public static String fmtShort(long timeMs) {
        return new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(new Date(timeMs));
    }
}
