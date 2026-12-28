#!/system/bin/sh
# 群玉飞书 进程存活兜底（Magisk /data/adb/service.d，root 权限）
# 背景：系统在内存紧张或熄屏清理时可能杀掉后台进程；
#       本脚本每 30 秒检查一次，进程不存在即以 root 拉起前台服务。
# 防冻结说明：ColorOS HANS/OFreezer 熄屏后会把后台进程冻进 do_freezer_trap，
#       root 广播 / start-foreground-service 无法解冻，只有系统闹钟可以。
#       防冻结由 App 内 AlarmManager 看门狗闹钟（60 秒，WatchdogReceiver -> ACTION_CHECK）负责，本脚本只做“进程没了就拉起”。
# 日志：/data/local/tmp/qy_keepalive.log（自动截断）

LOG=/data/local/tmp/qy_keepalive.log
PIDFILE=/data/local/tmp/qy_keepalive.pid
PREFS=/data/user_de/0/com.qunyu.feishu/shared_prefs/guard.xml
PKG=com.qunyu.feishu
SVC=com.qunyu.feishu/.core.QyService
A_START=com.qunyu.feishu.action.START

log() { echo "$(date '+%m-%d %H:%M:%S') $*" >> "$LOG"; }
trim_log() {
    n=$(wc -l < "$LOG" 2>/dev/null || echo 0)
    if [ "$n" -gt 200 ]; then
        tail -100 "$LOG" > "$LOG.tmp" 2>/dev/null && mv "$LOG.tmp" "$LOG" 2>/dev/null
    fi
}

# 单实例（pidfile 在 /data/local/tmp，重启后按 /proc 校验，避免残留锁）
if [ -f "$PIDFILE" ]; then
    old=$(cat "$PIDFILE" 2>/dev/null)
    if [ -n "$old" ] && [ -d "/proc/$old" ]; then
        grep -q "qy_keepalive" "/proc/$old/cmdline" 2>/dev/null && exit 0
    fi
fi
echo $$ > "$PIDFILE"

# 1) 等系统启动完成与 CE 存储可用
i=0
while [ "$(getprop sys.boot_completed)" != "1" ] && [ $i -lt 90 ]; do
    sleep 2
    i=$((i + 1))
done
i=0
while [ "$(getprop sys.user.0.ce_available)" != "true" ] && [ $i -lt 150 ]; do
    sleep 2
    i=$((i + 1))
done

ensure_white() {
    cur=$(settings get secure no_frozen 2>/dev/null)
    [ "$cur" = "null" ] && cur=""
    cur=$(echo "$cur" | sed 's/,,*/,/g; s/^,//; s/,$//')
    case ",$cur," in
        *,"$PKG",*) ;;
        *) settings put secure no_frozen "${cur:+$cur,}$PKG" 2>/dev/null ;;
    esac
    # Magisk 管理器被冻结时，熄屏后的 su 请求会一直等待授权，导致 root 指令卡死
    cur=$(settings get secure no_frozen 2>/dev/null)
    [ "$cur" = "null" ] && cur=""
    cur=$(echo "$cur" | sed 's/,,*/,/g; s/^,//; s/,$//')
    case ",$cur," in
        *,com.topjohnwu.magisk,*) ;;
        *) settings put secure no_frozen "${cur:+$cur,}com.topjohnwu.magisk" 2>/dev/null ;;
    esac
    dumpsys deviceidle whitelist +com.topjohnwu.magisk >/dev/null 2>&1
    # 企业微信 / 飞书 / 钉钉被冻结时收不到平台下发的远控指令通知
    for im in com.tencent.wework com.ss.android.lark com.alibaba.android.rimet; do
        cur=$(settings get secure no_frozen 2>/dev/null)
        [ "$cur" = "null" ] && cur=""
        cur=$(echo "$cur" | sed 's/,,*/,/g; s/^,//; s/,$//')
        case ",$cur," in
            *,"$im",*) ;;
            *) settings put secure no_frozen "${cur:+$cur,}$im" 2>/dev/null ;;
        esac
        dumpsys deviceidle whitelist "+$im" >/dev/null 2>&1
        cmd appops set "$im" RUN_ANY_IN_BACKGROUND allow >/dev/null 2>&1
    done
    dumpsys deviceidle whitelist "+$PKG" >/dev/null 2>&1
    cmd appops set "$PKG" RUN_ANY_IN_BACKGROUND allow >/dev/null 2>&1
    cmd appops set "$PKG" START_FOREGROUND allow >/dev/null 2>&1
}

# 2) 补一份 ColorOS 免冻结白名单与电池优化白名单（部分 ColorOS 版本读取，重启后生效；无效也不影响主方案）
ensure_white

log "watchdog started pid=$$"

# 3) 主循环：每 1 秒检查「亮屏哨兵」，每 30 秒检查进程，每 5 分钟补一次白名单。
# ColorOS 会丢弃本应用的屏幕 WakeLock，且熄屏时 Magisk 管理器被冻结会导致 su 卡住；
# 由 root 守护脚本直接 input keyevent 224 点亮屏幕，不经过 su 授权，彻底解决黑屏弹悬浮窗的问题。
WAKE_FLAG="/sdcard/Android/data/$PKG/files/qy_wake"
# 远控执行期间（App 的 ScreenKeeper 写入，结束后删除）：ColorOS HANS 在亮屏后约 8 秒仍会冻结本应用，
# 会导致自动解锁、等待短信确认弹窗时进程卡死，所以在此期间每秒用 am start-foreground-service 解冻一次。
ACTIVE_FLAG="/sdcard/Android/data/$PKG/files/qy_active"
CMD_NOTIF_FILE=/data/local/tmp/qy_last_cmd_notif
i=0
while true; do
    [ $((i % 10)) -eq 0 ] && ensure_white
    p=$(pidof "$PKG" 2>/dev/null)
    if [ -z "$p" ]; then
        if [ ! -f /data/adb/qy_keepalive_off ]; then
            am start-foreground-service -n "$SVC" -a "$A_START" >/dev/null 2>&1
            log "not running, restarted"
        fi
    fi
    j=0
    while [ $j -lt 30 ]; do
        if [ -f "$WAKE_FLAG" ]; then
            rm -f "$WAKE_FLAG" 2>/dev/null
            input keyevent 224 >/dev/null 2>&1
            # ColorOS AOD 下偶发 224 只维持 Dozing，0.4 秒后仍未唤醒则补一次电源键
            sleep 0.4
            w=$(dumpsys power 2>/dev/null | grep -m1 'mWakefulness=')
            case "$w" in
                *Awake*) ;;
                *) input keyevent 26 >/dev/null 2>&1 ;;
            esac
        fi
        if [ -f "$ACTIVE_FLAG" ]; then
            mt=$(stat -c %Y "$ACTIVE_FLAG" 2>/dev/null)
            now=$(date +%s)
            if [ -n "$mt" ] && [ $((now - mt)) -lt 120 ]; then
                am start-foreground-service -n "$SVC" -a "$A_START" >/dev/null 2>&1
            fi
        fi
        sleep 1
        j=$((j + 1))
        # ColorOS 熄屏会同时冻结企业微信与本应用，通知监听收不到 QYCMD。
        # root 每 3 秒查看一次企业微信通知，发现新指令即唤醒本应用服务解冻监听。
        if [ $((j % 3)) -eq 0 ]; then
            seen=$(dumpsys notification --noredact 2>/dev/null | grep -m1 'tickerText=.*QYCMD:' | sed 's/^[[:space:]]*//')
            if [ -n "$seen" ]; then
                if [ ! -f "$CMD_NOTIF_FILE" ] || ! grep -qxF "$seen" "$CMD_NOTIF_FILE"; then
                    echo "$seen" > "$CMD_NOTIF_FILE"
                    am start-foreground-service -n "$SVC" -a "$A_START" >/dev/null 2>&1
                    log "QYCMD notification seen, thawed listener"
                fi
            fi
        fi
    done
    i=$((i + 1))
    [ $((i % 10)) -eq 0 ] && trim_log
done
