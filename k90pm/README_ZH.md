# k90pm 一键临时 root（Sesame fork 定制）

手机端 App：`k90pm-app/`（说明见 [`k90pm-app/README_ZH.md`](../k90pm-app/README_ZH.md)，预构建 APK：`k90pm-app/k90pm-root.apk`，包名 `com.k90pm.temproot`）。装好后手机点一下即可提权+验收（前提：Shizuku 服务已运行、SukiSU Nova 已安装）。

基于 [Sesame](https://github.com/Haoyu-UT/sesame-root)（Apache-2.0）的 Redmi K90 Pro Max 精简分支：
只保留「本次开机内拿到 uid=0」这一条能力，不装模块、不起 Zygisk/Shamiko、不软重启、不写任何分区。

## 适用条件（脚本逐字校验，不匹配拒绝执行）

| 项 | 值 |
|---|---|
| 机型 | Redmi K90 Pro Max `25102RKBEC`（`myron`） |
| 内核 | `6.12.69-android16-6-g43b5ab7e247d-abogki561813157-4k` |
| 系统 | HyperOS 4 / Android 17（`OS4.0.8.0.XPMCNXM` 实测；内核不变的其他构建亦可） |
| 管理器 | SukiSU Nova `com.sukisu.nova` v3.0.0（`ksud` 为 APK 内 `liblaapkjdiji.so`） |
| BL | 上锁可用，不需要解锁 |

## 用法

```bash
# 手机开 USB 调试并授权，连电脑
bash k90pm/oneclick-root.sh                # 无 root：提权 + 验收；已有 root：只验收
bash k90pm/oneclick-root.sh --verify-only  # 只查状态，不触发利用
```

设备上需要已有 `/data/local/tmp/ksud`，没有时脚本会从已装的 Nova APK 里提取。

## 与上游 Sesame 的差异

- 新增 `k90pm/`：PC 侧 adb 一键脚本 + 本机 `timer2` 载荷（`k90pm/assets/timer2`，sha256 `7efc3f98066368dd98b83c94bbe08879256eaba7726e33ccc9d5da086d2d0c45`）。
- 上游 App 的 timer 路线依赖 Shizuku 里跑 `libtimer.so` 并做 handoff；本定制沿用同一 K90pm timer profile（`app/src/main/assets/kernel_profiles/6.12.69-android16-6-g43b5ab7e247d-abogki561813157-4k.conf`），但直接走已验证的 `timer2 fake -> Nova ksud late-load` 链，不需要 Shizuku，也不需要装 APK。
- 不做隐藏层 / 模块 / 软重启，避免把「只要 root」变成整套环境改造。
- 硬性保护：机型、代号、内核整串逐字匹配；同一 boot 检测到残留 `timer2` 直接退出要求重启；固定只认 Nova 系 `ksud`。

## 使用限制

- 临时 root：LKM 与 fake cred 只在内存，硬重启消失；每次开机重新执行。
- 每次开机只有一次尝试机会。失败留下 `PARKED` 进程时不要 kill，硬重启后再试。
- 概率性：利用失败可能触发内核 panic 自动重启（不写分区，数据无损）。
- 内核/OTA 一变即失效，必须重做 profile 与载荷。
- 没有授权持久化：重启后 Nova 的 allowlist 为空，需要用管理器恢复授权（备份在 `/sdcard/Download/ksu_allowlist.bin`）。
- 脚本不开启 Zygisk/隐藏层；需要隐藏时再另行执行 `su -c` 的 post-fs-data / zygiskd / 软重启步骤。
