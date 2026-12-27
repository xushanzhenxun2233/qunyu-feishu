#!/system/bin/sh
# 群玉飞书 远程重启后自动输入一次锁屏密码（Magisk /data/adb/service.d，root 权限）
# 仅当 App 执行“重启手机”邮件指令前写入了 pending_remote_unlock=true 与 /data/adb/qy_unlock_pin 时才执行；
# 本地开机 / 手动重启没有该标记，直接退出，不会输入锁屏密码。
#
# 逻辑：
#   1) 读取 /data/user_de/0/com.qunyu.feishu/shared_prefs/guard.xml 的 pending_remote_unlock
#   2) 为 true 时立即改回 false（只执行一次），并等待 sys.boot_completed=1
#   3) 读取锁屏密码：/data/adb/qy_unlock_pin（App 远程重启前写入的 root-only 临时文件，0600），读完立即删除
#   4) 等 SIM 解锁（若装有 SIM PIN 自动解锁的 LSP 模块，这里只等 gsm.sim.state 变为 READY/LOADED）
#   5) 确认不是 SIM PIN 界面后，等锁屏界面出现；若已在桌面则结束
#   6) 唤醒 + 上滑 + 一次性 input text 锁屏密码，只试一次，不重试
#   7) 结果写入 App 的 DE files 目录 remote_unlock_result.txt，由 App 启动后记日志并回发执邮件
#
# 日志：/data/local/tmp/qy_remote_unlock.log

LOG=/data/local/tmp/qy_remote_unlock.log
PREFS=/data/user_de/0/com.qunyu.feishu/shared_prefs/guard.xml
PINFILE=/data/adb/qy_unlock_pin
RESDIR=/data/user_de/0/com.qunyu.feishu/files
RES=$RESDIR/remote_unlock_result.txt
LOCK=/data/local/tmp/qy_remote_unlock.lock

log() { echo "$(date '+%m-%d %H:%M:%S') $*" >> "$LOG"; }

APP_UID=$(stat -c %u "$RESDIR" 2>/dev/null)
[ -z "$APP_UID" ] && APP_UID=$(dumpsys package com.qunyu.feishu 2>/dev/null | grep -m1 userId= | sed 's/.*userId=//;s/ .*//')
[ -z "$APP_UID" ] && APP_UID=0

focus() { dumpsys window 2>/dev/null | grep mCurrentFocus | head -1; }
is_launcher() {
    case "$1" in
        *Launcher*|*launcher*|*com.android.home*) return 0 ;;
        *) return 1 ;;
    esac
}
is_keyguard() {
    case "$1" in
        *NotificationShade*|*Keyguard*|*StatusBar*|*SystemUI*) return 0 ;;
        *) return 1 ;;
    esac
}
write_result() {
    mkdir -p "$RESDIR" 2>/dev/null
    echo "$1" > "$RES" 2>/dev/null
    chown $APP_UID:$APP_UID "$RES" 2>/dev/null
    chmod 660 "$RES" 2>/dev/null
    restorecon "$RES" 2>/dev/null
}
# 当前是否停留在 SIM PIN / PUK 界面（避免把锁屏密码输入到 SIM 解锁框里）
sim_pin_ui() {
    timeout 6 uiautomator dump /data/local/tmp/qy_ui.xml >/dev/null 2>&1
    u=$(timeout 3 cat /data/local/tmp/qy_ui.xml 2>/dev/null)
    case "$u" in
        *"SIM 卡"*|*"SIM卡"*|*"SIM PIN"*|*"PIN 码"*|*"PIN码"*|*"输入 PIN"*|*"输入PIN"*|*"解锁 SIM"*|*"锁定 SIM"*) return 0 ;;
    esac
    return 1
}
# 多次确认是否已进入桌面（解锁后焦点可能短暂为空或 SystemUI 正在切换）
confirm_home() {
    i=0
    while [ $i -lt 6 ]; do
        f=$(focus)
        if is_launcher "$f"; then return 0; fi
        sleep 1
        i=$((i + 1))
    done
    return 1
}

# 单实例
if ! mkdir "$LOCK" 2>/dev/null; then exit 0; fi

# 1) 判断是否远程重启
if [ ! -f "$PREFS" ]; then
    log "no guard prefs, local boot -> skip"
    rmdir "$LOCK" 2>/dev/null
    exit 0
fi
if ! grep -q 'name="pending_remote_unlock" value="true"' "$PREFS"; then
    # 本地开机 / 重启：不自动输入锁屏密码；顺手清掉可能残留的临时密码文件
    rm -f "$PINFILE" 2>/dev/null
    rmdir "$LOCK" 2>/dev/null
    exit 0
fi

# 2) 立即消费标记（保证只执行一次；即使后面失败，下次本地重启也不会再自动解锁）
sed -i 's/name="pending_remote_unlock" value="true"/name="pending_remote_unlock" value="false"/' "$PREFS" 2>/dev/null
chown $APP_UID:$APP_UID "$PREFS" 2>/dev/null
chmod 660 "$PREFS" 2>/dev/null
restorecon "$PREFS" 2>/dev/null
log "remote reboot flag detected and consumed"

# 3) 读取锁屏密码（root-only 临时文件，读完即删）
PIN=""
if [ -f "$PINFILE" ]; then
    PIN=$(tr -d '\r\n ' < "$PINFILE" 2>/dev/null)
    rm -f "$PINFILE" 2>/dev/null
    log "pin loaded from root-only temp file"
fi
case "$PIN" in
    ''|*[!0-9]*)
        log "no valid lock password, skip auto unlock"
        write_result "未设置锁屏密码，跳过自动解锁"
        rmdir "$LOCK" 2>/dev/null
        exit 0
        ;;
esac

# 4) 等系统启动完成
i=0
while [ "$(getprop sys.boot_completed)" != "1" ] && [ $i -lt 60 ]; do
    sleep 2
    i=$((i + 1))
done
log "boot_completed=$(getprop sys.boot_completed) after ${i}x2s"

# 5) 等 SIM 解锁（注意 NOT_READY 也包含 READY 字样，必须排除）
i=0
while [ $i -lt 60 ]; do
    st=$(getprop gsm.sim.state)
    case "$st" in
        *NOT_READY*) ;;
        *READY*|*LOADED*) break ;;
    esac
    sleep 2
    i=$((i + 1))
done
log "sim state=$(getprop gsm.sim.state) after ${i}x2s"

# 若仍停在 SIM PIN 界面，绝不把锁屏密码输进去（避免锁卡 / 输错）
if sim_pin_ui; then
    log "sim pin screen still showing, skip lock password input"
    write_result "SIM PIN 尚未解锁，已跳过锁屏密码输入"
    rmdir "$LOCK" 2>/dev/null
    exit 0
fi

# 6) 等锁屏界面出现（或已在桌面）
i=0
while [ $i -lt 12 ]; do
    f=$(focus)
    if is_launcher "$f"; then
        log "already at launcher, no password needed: $f"
        write_result "已在桌面，无需输入锁屏密码"
        rmdir "$LOCK" 2>/dev/null
        exit 0
    fi
    if is_keyguard "$f"; then break; fi
    sleep 1.5
    i=$((i + 1))
done
sleep 1.5

# 7) 唤醒 + 上滑 + 一次性输入锁屏密码（只试一次，不重试）
f=$(focus)
log "unlocking, focus before: $f"
input keyevent 224
sleep 1
input swipe 540 1900 540 600 250
sleep 1
input text "$PIN"
sleep 2
input keyevent 3
sleep 0.4
input keyevent 3
sleep 0.8
if confirm_home; then
    f=$(focus)
    log "unlock ok: $f"
    write_result "已自动输入锁屏密码并进入桌面"
else
    f=$(focus)
    log "unlock not confirmed: $f"
    write_result "自动输入锁屏密码后未确认进入桌面，当前焦点: $f"
fi
rmdir "$LOCK" 2>/dev/null
exit 0
