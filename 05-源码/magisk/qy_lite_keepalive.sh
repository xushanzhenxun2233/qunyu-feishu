#!/system/bin/sh
# 群玉飞书 · 主力机轻量版 进程存活兜底（KernelSU / Magisk /data/adb/service.d，root 权限）
# 背景：轻量版无常驻服务，靠静态广播 / 通知监听被系统拉起；
#       但 ColorOS 杀进程（或内存回收）后进程处于 stopped，系统重绑通知监听会失败（Unable to bind xflg=0x4），
#       应用自身没有任何唤醒手段，会一直掉线。
#       本脚本每 60 秒检查一次，进程不存在时以 root 用 am start 拉起主界面（singleTop，自动回后台），
#       拉起后系统会自动重新绑定 NotifyListener，恢复通知转发。
# 注意：只拉起进程，不常驻服务、不做前台服务；应用被 force-stop（stopped=true）时 am start 无效，
#       需要用户手动打开一次应用或重启手机。
# 日志：/data/local/tmp/qy_lite_keepalive.log（自动截断）

LOG=/data/local/tmp/qy_lite_keepalive.log
PIDFILE=/data/local/tmp/qy_lite_keepalive.pid
PKG=com.qunyu.feishu.lite
ACT=$PKG/.ui.MainActivity

log() { echo "$(date '+%m-%d %H:%M:%S') $*" >> "$LOG"; }
trim_log() {
    n=$(wc -l < "$LOG" 2>/dev/null || echo 0)
    if [ "$n" -gt 200 ]; then
        tail -100 "$LOG" > "$LOG.tmp" 2>/dev/null && mv "$LOG.tmp" "$LOG" 2>/dev/null
    fi
}

# 单实例
if [ -f "$PIDFILE" ]; then
    old=$(cat "$PIDFILE" 2>/dev/null)
    if [ -n "$old" ] && [ -d "/proc/$old" ]; then
        grep -q "qy_lite_keepalive" "/proc/$old/cmdline" 2>/dev/null && exit 0
    fi
fi
echo $$ > "$PIDFILE"

# 等系统启动完成
i=0
while [ "$(getprop sys.boot_completed)" != "1" ] && [ $i -lt 90 ]; do
    sleep 2
    i=$((i + 1))
done
sleep 5

ensure_white() {
    cur=$(settings get secure no_frozen 2>/dev/null)
    [ "$cur" = "null" ] && cur=""
    cur=$(echo "$cur" | sed 's/,,*/,/g; s/^,//; s/,$//')
    case ",$cur," in
        *,"$PKG",*) ;;
        *) settings put secure no_frozen "${cur:+$cur,}$PKG" 2>/dev/null ;;
    esac
    dumpsys deviceidle whitelist "+$PKG" >/dev/null 2>&1
    cmd appops set "$PKG" RUN_ANY_IN_BACKGROUND allow >/dev/null 2>&1
    cmd appops set "$PKG" START_FOREGROUND allow >/dev/null 2>&1
}

ensure_white
log "watchdog started pid=$$"

# 主循环：每 60 秒检查一次进程，不存在即拉起
i=0
while true; do
    p=$(pidof "$PKG" 2>/dev/null)
    if [ -z "$p" ]; then
        # 仅当应用不是被 force-stop 时才拉起（stopped=true 时 am start 会被系统拒绝）
        stopped=$(dumpsys package "$PKG" 2>/dev/null | grep -m1 'stopped=' | grep -o 'stopped=[a-z]*')
        if [ "$stopped" = "stopped=true" ]; then
            log "not running (force-stopped), skip"
        else
            am start -n "$ACT" >/dev/null 2>&1
            log "not running, restarted"
        fi
    fi
    sleep 60
    i=$((i + 1))
    [ $((i % 30)) -eq 0 ] && ensure_white
    [ $((i % 10)) -eq 0 ] && trim_log
done
