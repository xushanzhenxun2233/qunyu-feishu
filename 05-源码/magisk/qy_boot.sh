#!/system/bin/sh
# 群玉飞书 开机自启兜底（Magisk /data/adb/service.d，root 权限）
# 背景：ColorOS / 部分厂商系统会在 BOOT_COMPLETED 阶段拦截应用自启，
#       导致 App 自己的 BootReceiver 拉不起前台服务。
# 方案：等系统启动完成、用户首次解锁后，由 root 直接 start-foreground-service 拉起群玉飞书，
#       重试直到进程存活；与 App 自身的 BootReceiver 互不冲突（重复启动是幂等的）。
# 日志：/data/local/tmp/qy_boot.log

LOG=/data/local/tmp/qy_boot.log
PKG=com.qunyu.feishu
SVC=com.qunyu.feishu/.core.QyService
ACT=com.qunyu.feishu.action.START

log() { echo "$(date '+%m-%d %H:%M:%S') $*" >> "$LOG"; }

# 1) 等系统启动完成（最多 3 分钟）
i=0
while [ "$(getprop sys.boot_completed)" != "1" ] && [ $i -lt 90 ]; do
    sleep 2
    i=$((i + 1))
done
log "boot_completed=$(getprop sys.boot_completed) after ${i}x2s"

# 2) 等用户首次解锁（CE 存储可用），最多 5 分钟；超时后也尝试启动（服务本身是 directBootAware）
i=0
while [ "$(getprop sys.user.0.ce_available)" != "true" ] && [ $i -lt 150 ]; do
    sleep 2
    i=$((i + 1))
done
log "ce_available=$(getprop sys.user.0.ce_available) after ${i}x2s"

# 3) 拉起群玉飞书前台服务（最多重试 8 次）
if [ -f /data/adb/qy_keepalive_off ]; then
    log "qy_keepalive_off present, skip boot start"
    exit 0
fi
i=0
while [ $i -lt 8 ]; do
    p=$(pidof "$PKG" 2>/dev/null)
    if [ -n "$p" ]; then
        log "already running pid=$p"
        exit 0
    fi
    am start-foreground-service -n "$SVC" -a "$ACT" >/dev/null 2>&1
    sleep 3
    p=$(pidof "$PKG" 2>/dev/null)
    if [ -n "$p" ]; then
        log "started by root boot script pid=$p"
        exit 0
    fi
    i=$((i + 1))
done
log "start failed after $i retries"
exit 0
