package com.qunyu.feishu.core;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Process;

import com.qunyu.feishu.guard.GuardPrefs;

import java.util.Arrays;

/**
 * 向 LSP 保活模块（运行在 SystemUI 进程）提供 SIM 卡 PIN 码。
 * - directBootAware + 设备加密存储：开机首次解锁前（SIM PIN 界面阶段）即可被查询；
 * - 仅允许系统（uid 1000）、SystemUI、shell 与本应用访问，其他应用一律拒绝；
 * - 返回值仅在进程间内存传递，落盘始终为 AES 密文。
 *
 * query content://com.qunyu.feishu.guard/sim -> pin, auto（auto=1 自动解锁，0 关闭）
 */
public class GuardProvider extends ContentProvider {
    public static final String AUTHORITY = "com.qunyu.feishu.guard";
    public static final String PATH_SIM = "sim";
    public static final Uri URI_SIM = Uri.parse("content://" + AUTHORITY + "/" + PATH_SIM);

    @Override
    public boolean onCreate() {
        return true;
    }

    private boolean callerAllowed() {
        try {
            int uid = Binder.getCallingUid();
            if (uid == Process.SYSTEM_UID || uid == Process.myUid() || uid == 2000) return true;
            Context ctx = getContext();
            if (ctx == null) return false;
            String[] pkgs = ctx.getPackageManager().getPackagesForUid(uid);
            return pkgs != null && Arrays.asList(pkgs).contains("com.android.systemui");
        } catch (Throwable t) {
            return false;
        }
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        MatrixCursor c = new MatrixCursor(new String[]{"pin", "auto"});
        try {
            if (uri == null || !PATH_SIM.equals(uri.getLastPathSegment())) return c;
            if (!callerAllowed()) return c;
            Context ctx = getContext();
            if (ctx == null) return c;
            GuardPrefs gp = new GuardPrefs(ctx);
            String pin = gp.simAutoUnlock() ? gp.simPin() : "";
            c.addRow(new Object[]{pin == null ? "" : pin, gp.simAutoUnlock() ? "1" : "0"});
        } catch (Throwable ignored) {
        }
        return c;
    }

    @Override
    public String getType(Uri uri) {
        return "vnd.android.cursor.item/vnd.qunyufly.sim";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
