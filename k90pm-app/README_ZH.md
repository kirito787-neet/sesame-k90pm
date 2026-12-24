# K90PM 一键Root（手机端 APK）

Redmi K90 Pro Max（`25102RKBEC` / `myron`）手机端一键临时 root：装好后在手机上点一下「一键获取临时 Root」，自动完成提权与验收。只提供本次开机内的临时 root，不写分区、不装模块、不软重启。

## 前置条件

- 内核必须是 `6.12.69-android16-6-g43b5ab7e247d-abogki561813157-4k`（OS4.0.8.0.XPMCNXM 实测），脚本逐字校验，不匹配拒绝执行。
- 已安装 SukiSU Nova 管理器（`com.sukisu.nova`），用于提供 `ksud`（`lib/arm64-v8a/liblaapkjdiji.so`）。设备上 `/data/local/tmp/ksud` 存在时直接使用。
- **Shizuku 服务已启动**（`moe.shizuku.privileged.api`）。App 通过 Shizuku UserService 以 shell（uid 2000）身份跑利用；应用自身无法在无 root 时拉起 Shizuku，开机后需先启动 Shizuku（之前配对过的无线调试或 adb 均可）。
- 首次打开会弹 Shizuku 授权，允许即可（授权会记住）。

## 安装与使用

```bash
adb push k90pm-root.apk /data/local/tmp/k90pm-root.apk
adb shell su -c 'pm install -r /data/local/tmp/k90pm-root.apk'   # 有 root 时
# 无 root 时直接手机点 APK 安装（或先开 USB 安装权限）
```

打开 App 后无需任何设置：自动连接 Shizuku，检测到无 root 就自动跑 exploit 并验收；也可以手动点一次「一键获取临时 Root」。

## 行为

1. 校验机型 / 代号 / 内核整串。
2. 已 root：直接显示 `已获取临时 Root（重启后失效）` 和 `id` / SELinux / `kernelsu` 状态。
3. 未 root：检查是否有残留 `timer2`（有则要求先重启）；确保 `ksud`；把 APK 内置 `timer2` 写到 `/data/local/tmp/timer2` 并启动 `setsid taskset f ./timer2 fake`。
4. 轮询 `/data/local/tmp/t.log`：看到 `KSU_LOADED`、`late-load rc=0` 或 `fake cred page held` 即进入验收；看到 `child did not reach euid 0` / `child uid is not 0` / `KSU_MISSING` 立即判失败，不再空等 300 秒。
5. 以 `su -c 'id; id -Z; getenforce; grep kernelsu /proc/modules'` 为准，`uid=0` + `u:r:ksu:s0` 才算成功。

## 实测记录（2026-12-24 08:30）

- 冷启动等待约 90 秒后启动 Shizuku → 打开 App（自动执行）→ 08:30:51 启动 timer2 → 08:30:54 日志出现 `late-load rc=0`，root 到位；实测 `uid=0(root)`、`u:r:ksu:s0`、`Enforcing`、`kernelsu 540672 Live`、`ksud 3.0.0`。
- 失败尝试：同一天开机后立刻执行的 4 次都停在 `child uid is not 0: cred write did not land`（计时器 UAF 竞争失败，日志停在 PARKED；该 boot 内不能重试，重启即可清掉持有页的 `timer2`）。所以成功时几秒，失败时需硬重启重来；不要在同一次开机反复点。

## 限制

- 仅临时 root，硬重启消失；每次重启需重来。
- 依赖 Shizuku 已运行；App 不会也不能自动启动 Shizuku 服务。
- 概率性：计时器竞争失败会留下 `timer2` 进程（PARKED），不要 kill，硬重启后再试；多次失败时等系统稳定几分钟再运行成功率更高。
- OTA 换内核即失效；不提供隐藏层 / 模块 / 授权持久化。
- 构建：`bash build.sh`（需要 Android build-tools、platform android-36 与 Shizuku API/Provider 13.1.5 的 `api`、`aidl`、`shared`、`provider` classes.jar；默认路径在 `H:/shuaji/.work/build`，可用环境变量覆盖）。
