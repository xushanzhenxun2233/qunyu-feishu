package com.qunyu.feishu.lite.core;

import java.util.Locale;
import java.util.regex.Pattern;

/** 规则匹配引擎（参考 SmsForwarder 的规则匹配语义并精简）。 */
public final class Rules {
    private Rules() {}

    public static boolean matches(Model.Rule r, Model.Msg m) {
        if (r == null || m == null) return false;
        if (!r.source.equals(m.type)) return false;
        if (Model.NOTIFY.equals(m.type) && r.apps != null && !r.apps.isEmpty()) {
            if (m.pkg == null || !r.apps.contains(m.pkg)) return false;
        }
        String field = r.field == null ? "all" : r.field;
        if ("all".equals(field)) return true;
        String text = textFor(field, m);
        String mode = r.mode == null ? "all" : r.mode;
        String pattern = r.pattern == null ? "" : r.pattern;
        if ("all".equals(mode) || pattern.isEmpty()) return true;
        return matchText(text, mode, pattern);
    }

    public static String textFor(String field, Model.Msg m) {
        if ("sender".equals(field)) return m.from == null ? "" : m.from;
        if ("content".equals(field)) return m.content == null ? "" : m.content;
        if ("title".equals(field)) return m.title == null ? "" : m.title;
        if ("app".equals(field)) {
            if (m.appName != null && !m.appName.isEmpty()) return m.appName;
            return m.pkg == null ? "" : m.pkg;
        }
        return "";
    }

    public static boolean matchText(String text, String mode, String pattern) {
        String t = text == null ? "" : text;
        if ("contains".equals(mode)) return t.toLowerCase(Locale.ROOT).contains(pattern.toLowerCase(Locale.ROOT));
        if ("notContains".equals(mode)) return !t.toLowerCase(Locale.ROOT).contains(pattern.toLowerCase(Locale.ROOT));
        if ("equals".equals(mode)) return t.trim().equalsIgnoreCase(pattern.trim());
        if ("prefix".equals(mode)) return t.toLowerCase(Locale.ROOT).startsWith(pattern.toLowerCase(Locale.ROOT));
        if ("regex".equals(mode)) {
            try {
                return Pattern.compile(pattern, Pattern.CASE_INSENSITIVE).matcher(t).find();
            } catch (Exception e) {
                return false;
            }
        }
        return true;
    }
}
