#!/usr/bin/env bash
# k90pm/oneclick-root.sh
# Redmi K90 Pro Max (25102RKBEC / myron) 一键临时 root：CVE-2026-98260 -> SukiSU Nova LKM late-load
#
# 仅提供“本次开机内 uid=0”这一件事：不装模块、不起 Zygisk、不软重启、不写任何分区。
# 重启后 root 消失，下次开机重新执行本脚本即可。
#
# 用法：
#   bash k90pm/oneclick-root.sh              # 提权 + 验收（已有 root 时只验收）
#   bash k90pm/oneclick-root.sh --verify-only  # 只查状态，不触发利用
#   ADB=/path/to/adb bash k90pm/oneclick-root.sh
set -u
export MSYS_NO_PATHCONV=1 MSYS2_ARG_CONV_EXCL="*"

SELF_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd -W 2>/dev/null || pwd)
ASSETS="$SELF_DIR/assets"
ADB="${ADB:-adb}"
DT=/data/local/tmp
EXPECT_MODEL="25102RKBEC"
EXPECT_DEVICE="myron"
EXPECT_KERNEL="6.12.69-android16-6-g43b5ab7e247d-abogki561813157-4k"
NOVA_PKG="${NOVA_PKG:-com.sukisu.nova}"
# SukiSU Nova 3.0.0 的 ksud 在 APK 里的混淆库名；换管理器时可用 KSUD_LIB 覆盖
KSUD_LIB="${KSUD_LIB:-lib/arm64-v8a/liblaapkjdiji.so}"
POLL_MAX=300

MODE=root
for a in "$@"; do
    case "$a" in
        --verify-only) MODE=verify ;;
        -h|--help)
            sed -n '2,12p' "$0" | sed 's/^# \{0,1\}//'
            exit 0
            ;;
        *)
            printf '未知参数: %s（--help 查看用法）\n' "$a" >&2
            exit 64
            ;;
    esac
done

say() { printf '[%s] %s\n' "$(date +%H:%M:%S)" "$*"; }
die() { printf '[%s] FAIL: %s\n' "$(date +%H:%M:%S)" "$*" >&2; exit "${2:-1}"; }
sh_() { "$ADB" shell "$@" 2>&1 | tr -d '\r'; }
root_() { "$ADB" shell "su -c '$*'" 2>&1 | tr -d '\r'; }

# ---------- 0. 前置检查 ----------
command -v "$ADB" >/dev/null 2>&1 || die "找不到 adb（用 ADB=/path/to/adb 指定）" 4
"$ADB" start-server >/dev/null 2>&1
DEVS=$("$ADB" devices 2>/dev/null | awk 'NR>1 && $2=="device"{print $1}')
N=$(printf '%s\n' "$DEVS" | grep -c .)
[ "$N" -ge 1 ] || die "adb 里没有已授权设备（检查 USB 调试弹窗）" 4
if [ "$N" -gt 1 ] && [ -z "${ANDROID_SERIAL:-}" ]; then
    die "连接了多台设备，先设置 ANDROID_SERIAL=<序列号>" 4
fi

MODEL=$(sh_ 'getprop ro.product.model')
DEVICE=$(sh_ 'getprop ro.product.device')
REL=$(sh_ 'uname -r')
BUILD=$(sh_ 'getprop ro.build.version.incremental')
say "设备: $MODEL/$DEVICE  系统: $BUILD"
say "内核: $REL"

[ "$MODEL" = "$EXPECT_MODEL" ] || die "机型不匹配（期望 $EXPECT_MODEL，实际 $MODEL）；偏移与载荷是这台机器专用的，拒绝执行" 2
[ "$DEVICE" = "$EXPECT_DEVICE" ] || die "代号不匹配（期望 $EXPECT_DEVICE，实际 $DEVICE）" 2
[ "$REL" = "$EXPECT_KERNEL" ] || die "内核不匹配（期望 $EXPECT_KERNEL）；OTA 换内核后必须重新做 profile，拒绝执行" 2

# 已有 root 判定：su 可用且 uid=0
has_root() { [ "$(root_ 'id -u' | head -1)" = "0" ]; }

report_status() {
    say "================ 临时 root 状态 ================"
    say "id         : $(root_ 'id' | head -1)"
    say "context    : $(root_ 'id -Z' | head -1)"
    say "selinux    : $(sh_ 'getenforce')"
    say "kernelsu   : $(sh_ 'grep -c kernelsu /proc/modules')  ($(sh_ 'grep kernelsu /proc/modules' | head -1))"
    say "ksud       : $(sh_ "$DT/ksud -V 2>/dev/null | head -1")"
    say "uptime     : $(sh_ 'cat /proc/uptime' | awk '{print $1}') s"
    say "manager    : $(sh_ "dumpsys package $NOVA_PKG 2>/dev/null | grep -m1 versionName" | awk '{print $1}')"
    say "临时性     : LKM 与 fake cred 只在本次开机内存中，重启即失效"
    say "================================================"
}

if has_root; then
    say "已有临时 root，跳过提权"
    report_status
    exit 0
fi

if [ "$MODE" = "verify" ]; then
    say "当前无 root（su 不可用）"
    exit 1
fi

# ---------- 1. 就绪检查：timer2 + Nova ksud ----------
# 上一次失败会在内核里留 PARKED 并常驻 timer2 进程；同一 boot 不能再打第二发。
if sh_ "ps -A -o NAME | grep -qx timer2 && echo yes" | grep -q yes; then
    die "本 boot 已有 timer2 在跑（大概率是上次失败留下的 PARKED，持有 zombie）。不要 kill，硬重启后再跑" 3
fi

LOCAL_TIMER="$ASSETS/timer2"
[ -f "$LOCAL_TIMER" ] || die "仓库缺 $LOCAL_TIMER" 4
LOCAL_SHA=$(sha256sum "$LOCAL_TIMER" | awk '{print $1}')
DEV_SHA=$(sh_ "test -x $DT/timer2 && sha256sum $DT/timer2 | awk '{print \$1}'")
if [ "$LOCAL_SHA" != "$DEV_SHA" ]; then
    say "推送 timer2（sha256 $LOCAL_SHA）"
    "$ADB" push "$LOCAL_TIMER" "$DT/timer2" >/dev/null || die "push timer2 失败" 4
    sh_ "chmod 755 $DT/timer2" >/dev/null
fi

if ! sh_ "test -x $DT/ksud && echo yes" | grep -q yes; then
    APK=$(sh_ "pm path $NOVA_PKG" | sed -n 's/^package://p' | head -1)
    [ -n "$APK" ] || die "设备没装 SukiSU Nova（$NOVA_PKG），且 $DT/ksud 不存在；先装管理器 APK" 4
    say "从已装管理器 APK 提取 ksud：$APK -> $DT/ksud"
    sh_ "unzip -p '$APK' '$KSUD_LIB' > $DT/ksud && chmod 755 $DT/ksud && test -s $DT/ksud && echo ok" | grep -q ok \
        || die "从 APK 提取 $KSUD_LIB 失败（管理器版本不对？）" 4
fi
say "timer2 + Nova ksud 就绪：$(sh_ "ls -l $DT/timer2 $DT/ksud | awk '{print \$5, \$9}'" | tr '\n' ' ')"

# ---------- 2. 提权：timer2 fake -> Nova ksud late-load ----------
say "启动 timer2 fake（内存态利用，最长等 ${POLL_MAX}s；失败会 PARKED，别 kill 进程）"
# 本地 timeout 防止后台进程继承 adb shell 管道导致本命令挂着不退
timeout 5 "$ADB" shell "cd $DT && rm -f t.log && (setsid taskset f ./timer2 fake > t.log 2>&1 </dev/null &) ; echo launched" >/dev/null 2>&1 || true

HIT=0
for i in $(seq 1 $((POLL_MAX / 5))); do
    sleep 5
    if sh_ "grep -q KSU_LOADED $DT/t.log 2>/dev/null && echo yes" | grep -q yes; then
        HIT=1
        say "KSU_LOADED（约 $((i * 5))s）"
        break
    fi
done

if [ "$HIT" != 1 ]; then
    say "timer2 日志尾部："
    sh_ "tail -20 $DT/t.log 2>/dev/null" | sed 's/^/    /'
    die "未在 ${POLL_MAX}s 内看到 KSU_LOADED；设备上的 timer2 进程不要 kill，硬重启后再试" 1
fi

sleep 2
if ! has_root; then
    say "timer2 日志尾部："
    sh_ "tail -20 $DT/t.log 2>/dev/null" | sed 's/^/    /'
    die "模块已加载但 su 不可用（检查 /data/adb/ksu 与管理器状态）" 1
fi

say "root OK"
report_status
