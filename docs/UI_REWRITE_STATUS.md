# NexAudio 新 UI 当前状态

> 更新时间：2026-12-20
> 当前分支：`codex/nexaudio-rebrand`
> GitHub 默认分支：`codex/nexaudio-rebrand`

当前应用开发版本：v3.0.11 / versionCode 111。SoundPEATS H3、EDIFIER、QCY、一加 Buds 4 实验适配器和 Rose Technics Ceramics 首批 profile 已接入；所有新增厂商仍待 Android 真机验收。

这是当前 UI 重写的唯一状态入口。旧 Compose、玻璃渲染和壁纸路线只在
[`DEVELOPMENT_LOG_LEGACY.md`](./DEVELOPMENT_LOG_LEGACY.md)、[`docs/UI_BASELINE.md`](./UI_BASELINE.md)
和 [`docs/UI_ERROR_REPORT.md`](./UI_ERROR_REPORT.md) 中作为历史记录保留。

## 当前基线

- 代码基线：v3.0.11 修复提交待推送；Actions [`50589731863`](https://github.com/ct-yx/nexaudio/actions/runs/50589731863) 已通过 Kotlin 编译、Flutter、UI contract 和 APK 打包，但 `OppoProtocolTest` 的两个解析断言失败；失败原因是 ByteArray 分组辅助函数的作用域错误，已在本地修复。
- Pages 部署 [`50586879159`](https://github.com/ct-yx/nexaudio/actions/runs/50586879159) 成功。
- 上一轮 v3.0.10 Release APK：47,279,008 bytes，SHA-256=10a7cd28cb7a9868fb8a349271509efdcd168cc1f36d0a614a379375356eb8f0；v3.0.11 尚未生成 APK，Debug APK 不能作为正式包体基线。
- 连接和设置已由 FreeBuds 6i 真机确认；上一版截图发现的字体重叠、模式标签截断、底部覆盖和玻璃不可见问题已在提交 `583c93b` 修复。新 APK 的手机回归仍待用户安装后确认。
- P1 验收路径和结果表见 [`REAL_DEVICE_ACCEPTANCE_FREEBUDS_6I.md`](./REAL_DEVICE_ACCEPTANCE_FREEBUDS_6I.md)。

## 当前架构

上一轮成功 artifact（提交 `0d722c9`，不能代表当前提交）：
```text
Flutter prism_ui 页面
    ↓ 类型化快照 / 语义命令
NativeUiBridge
    ↓
NativeUiController
    ↓
EarbudRuntime
    ↓
DeviceRepository / SettingsRepository / UpdateRepository
    ↓
EarbudConnectionManager / RFCOMM-SPP / 型号适配器
```

- `flutter_ui/lib/src/` 只负责页面、导航、主题和用户意图。
- `app/src/main/java/com/freebuds/controller/nativeui/` 负责 Flutter 通道适配。
- `app/src/main/java/com/freebuds/controller/runtime/` 是 Flutter、前台服务和 Quick Settings Tile 共用的语义命令入口。
- 页面不读取蓝牙对象、原始 property key、协议 command id 或 Android 设置存储。
- `reference/openfreebuds/` 只作为固定 commit 的协议和型号研究快照，不进入 APK。

## 已完成

| 项目 | 证据 |
| --- | --- |
| 旧 Compose 页面从生产图删除 | `scripts/validate_ui_contract.py` 阻止旧 UI 文件、Compose import 和旧测试目录回流 |
| Flutter `prism_ui` 页面接入 | `flutter_ui/lib/src/pages/` 覆盖首页、扫描、设备、手势、统计和设置 |
| 原生连接 API 规范化 | `EarbudRuntime`、`RuntimeCommand`、`RuntimeSnapshot` 和 `NativeUiController` 已建立 |
| 上游新型号能力迁移 | FreeBuds 3、HONOR Earbuds S2、FreeBuds Pro 5、FreeClip 2 已进入原生能力表；仍待各型号 Android 实测 |
| 底部空白布局修复 | `PrismScaffold.footInset` 使用导航栏高度；`PageScroll` 使用 `contentTopPadding` 和 `bottomInset` |
| 耳机图标回归 | `flutter_ui/lib/src/widgets/ui.dart` 的 `EarbudIcon` 统一绘制双耳机和充电盒 |
| 默认分支切换 | `gh repo view` 已确认默认分支为 `codex/nexaudio-rebrand` |
| 真机截图驱动的布局修复 | `PageScroll` 视口边界、`ActionRow` 自适应高度、语义化模式标签、Liquid Glass 卡片/dock | 提交 `583c93b`；下一包 v3.0.11 等待云端构建，尚待手机回归 |
| SOUNDPEATS H3 原生协议接入 | `EarbudAdapter → EarbudSession → RfcommSppTransport`，独立 SoundPEATS 帧协议和写后读回 | 代码已接入 v3.0.10；依赖 OpenPeats MIT/H3 公开实测；Android 真机仍待验证 |
| EDIFIER W820NB / W820NB Double Gold / W200BT Plus 原生协议接入 | 服务记录 RFCOMM、AA/BB/CC 帧编解码、型号能力过滤和写后读回 | 代码已接入 v3.0.10；依据 EdifierCtrl MIT 公开协议；Android 真机仍待验证 |
| QCY BLE GATT 原生协议接入 | `BleGattTransport`、0xFF 帧编解码、MeloBuds Pro/HT08 能力表和写后读回 | 代码已接入 v3.0.10；依据 OpenQCY MIT 和 Quicky 公共协议；Android 真机仍待验证 |
| OPPO/一加/realme RFCOMM 实验接入 | OPPO/一加/realme 帧编解码、一加 Buds 4 型号能力和 ANC/低延迟读回路径 | 代码已接入 v3.0.11；依据 QuickBuds 公共协议；只覆盖一加 Buds 4 实验 profile，Android 真机仍待验证 |
| Rose Technics / RoseLink 首批接入 | RS Common V2、RFCOMM channel 6、Ceramics U/MK2 型号 profile、ANC/等级/电量/EQ/佩戴开关/双设备/语言读写回读 | 代码已接入 v3.0.11；依据公开协议说明独立重写；`enn` 无许可证，不复制其代码；Android 真机仍待验证 |

## 云端构建证据

v3.0.11 的上一轮 Run [`50589731863`](https://github.com/ct-yx/nexaudio/actions/runs/50589731863) 已生成 Debug APK，但因 `OppoProtocolTest` 两个解析断言失败而未生成可交付 Release APK；Flutter、UI contract、diff-check、Kotlin 编译和 APK 打包步骤本身已通过。

```text
NexAudio-UI_GLASS_BITMAP_FIX_V1-v3.0.10-110
NexAudio-debug-UI_GLASS_BITMAP_FIX_V1-v3.0.10-110
automated-test-report-UI_GLASS_BITMAP_FIX_V1-v3.0.10-110
```

上一轮 v3.0.10 Release APK 为 47,279,008 bytes；该包不含 RoseLink 和 OPPO 编译修复，不能作为 v3.0.11 安装包或性能结论。

上一轮云端构建证明 v3.0.10 源码能通过 Flutter 分析、静态契约、JVM 测试和 Android Debug/Release 打包；v3.0.11 仍需新的 Actions 结果。

## 待完成

1. 等待修复后的 v3.0.11 Actions 成功后，在 FreeBuds 6i 真机安装 Release APK，检查所有页面的底部安全区、字体、模式标签和 Liquid Glass。
2. 使用 FreeBuds 6i 完成扫描、连接、断开、后台重连、ANC/音频/手势读回和日志导出路径。
3. 对 SOUNDPEATS H3、EDIFIER 三个型号、QCY MeloBuds Pro/HT08 和一加 Buds 4 分别收集 Android 连接、能力和写后读回实测日志。
4. 上述适配器已进入生产代码，但还没有真机连接、读回和重连报告；RoseLink 仅先收录 Ceramics U/MK2，其他 Rose Technics 型号不自动推断。
5. 单 APK 当前包含 Flutter Engine、Dart AOT 和多 ABI 原生库；包体优化（ABI 分包或按 ABI 发布）另开任务处理，本轮没有把它误记为已完成。

## 文档使用规则

- 当前架构、阶段和验收边界：看本文件和 [`docs/REFACTOR_PLAN_UI_AND_BLUETOOTH.md`](./REFACTOR_PLAN_UI_AND_BLUETOOTH.md)。
- 版本号、稳定更新清单和 Release 基线：看 [`VERSION_MANAGEMENT.md`](../VERSION_MANAGEMENT.md) 与 [`docs/update.json`](./update.json)。
- 当前分支逐次变更：看 [`DEVELOPMENT_LOG.md`](../DEVELOPMENT_LOG.md)；旧提交、失败尝试和历史 UI 路线：看 [`DEVELOPMENT_LOG_LEGACY.md`](./DEVELOPMENT_LOG_LEGACY.md)。
- 上游协议与型号来源：看 [`docs/UPSTREAM_OPENFREEBUDS.md`](./UPSTREAM_OPENFREEBUDS.md)。
