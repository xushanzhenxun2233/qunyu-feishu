package com.qunyu.feishu.lite.core;

import android.content.Context;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 转发调度：去重 → 规则匹配 → 模板渲染 → 异步发送 → 写转发记录。
 */
public final class Forwarder {
    private static final ExecutorService POOL = Executors.newFixedThreadPool(4);
    private static final Map<String, Long> RECENT = Collections.synchronizedMap(new LinkedHashMap<String, Long>());
    private static final long DEDUPE_MS = 8000L;

    private Forwarder() {}

    public static void dispatch(final Context ctx, final Model.Msg m) {
        if (ctx == null || m == null) return;
        final Repo repo = Repo.get(ctx);
        if (!repo.sourceOn(m.type)) return;
        if (m.time <= 0) m.time = System.currentTimeMillis();

        List<Model.Rule> matched = new ArrayList<Model.Rule>();
        for (Model.Rule r : repo.rules()) {
            if (r.enabled && Rules.matches(r, m)) matched.add(r);
        }
        if (matched.isEmpty()) return;

        final String key = m.type + "|" + m.from + "|" + m.title + "|" + m.content + "|" + m.callType;
        final long now = System.currentTimeMillis();
        synchronized (RECENT) {
            Long last = RECENT.get(key);
            if (last != null && now - last < DEDUPE_MS) return;
            RECENT.put(key, now);
            if (RECENT.size() > 60) {
                Iterator<String> it = RECENT.keySet().iterator();
                if (it.hasNext()) { it.next(); it.remove(); }
            }
        }

        final String device = repo.deviceName();
        final Context app = ctx.getApplicationContext();
        for (final Model.Rule r : matched) {
            final String title = Tpl.title(r, m, device);
            final String content = Tpl.content(r, m, device);
            for (String cid : new ArrayList<String>(r.channels)) {
                final Model.Channel ch = repo.findChannel(cid);
                if (ch == null || !ch.enabled) continue;
                // 互传消息不再回发互传通道，避免两台设备无限循环
                if (m.fromLink && "QYLINK".equals(ch.type)) continue;
                final String ruleName = r.name == null ? "" : r.name;
                final String chName = ch.name == null ? "" : ch.name;
                POOL.execute(new Runnable() {
                    @Override
                    public void run() {
                        ChannelSender.Result res = ChannelSender.send(app, ch, title, content, m.from, m.time, m.type);
                        Model.Record rec = new Model.Record();
                        rec.time = System.currentTimeMillis();
                        rec.type = m.type;
                        rec.from = m.from == null ? "" : m.from;
                        rec.title = title;
                        rec.content = content;
                        rec.rule = ruleName;
                        rec.channel = chName;
                        rec.ok = res.ok;
                        rec.detail = res.detail == null ? "" : res.detail;
                        repo.addRecord(rec);
                    }
                });
            }
        }
    }
}
