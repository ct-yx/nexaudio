# NexAudio 新 UI 当前状态

> 更新时间：2026-12-20
> 当前分支：`codex/nexaudio-rebrand`
> GitHub 默认分支：`codex/nexaudio-rebrand`

当前应用开发版本：`v3.0.9 / versionCode 109`。SoundPEATS H3 代码已接入；本版本 APK 尚未由 Actions 生成。

这是当前 UI 重写的唯一状态入口。旧 Compose、玻璃渲染和壁纸路线只在
[`DEVELOPMENT_LOG_LEGACY.md`](./DEVELOPMENT_LOG_LEGACY.md)、[`docs/UI_BASELINE.md`](./UI_BASELINE.md)
和 [`docs/UI_ERROR_REPORT.md`](./UI_ERROR_REPORT.md) 中作为历史记录保留。

## 当前基线

- 代码基线：[`583c93b`](https://github.com/ct-yx/nexaudio/commit/583c93b400084ce08299a784f6b86b8728d3db88)。
- 版本切换前的 Android 云端构建：Actions [`50506813363`](https://github.com/ct-yx/nexaudio/actions/runs/50506813363)，成功，对应 v4.7.3 / 107；Pages 部署：[`50506812454`](https://github.com/ct-yx/nexaudio/actions/runs/50506812454)，成功。v3.0.9 需要重新构建。
- Release APK：47,262,608 bytes，SHA-256=`336a717356208e68f894af2f5da97d36d33acc41ae538d84d2dde6963f82a0f`；Debug APK：147,822,223 bytes，SHA-256=`d5886055daea972f3e70baf949a085632db2108cabbfe1d654625a4541e5755d`。
- 连接和设置已由 FreeBuds 6i 真机确认；上一版截图发现的字体重叠、模式标签截断、底部覆盖和玻璃不可见问题已在提交 `583c93b` 修复。新 APK 的手机回归仍待用户安装后确认。
- P1 验收路径和结果表见 [`REAL_DEVICE_ACCEPTANCE_FREEBUDS_6I.md`](./REAL_DEVICE_ACCEPTANCE_FREEBUDS_6I.md)。

## 当前架构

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
| 真机截图驱动的布局修复 | `PageScroll` 视口边界、`ActionRow` 自适应高度、语义化模式标签、Liquid Glass 卡片/dock | 提交 `583c93b` 与 Actions `50506813363`；新 APK 尚待手机回归 |
| SOUNDPEATS H3 原生协议接入 | `EarbudAdapter → EarbudSession → RfcommSppTransport`，独立 SoundPEATS 帧协议和写后读回 | 代码已接入 v3.0.9；依赖 OpenPeats MIT/H3 公开实测；Android 真机仍待验证 |

## 云端构建证据

版本切换前的品牌升级构建：Run [`50506813363`](https://github.com/ct-yx/nexaudio/actions/runs/50506813363)，文档提交基于 `583c93b`，Flutter 分析、UI contract、Gradle 测试和 Debug/Release APK 全部成功。该运行对应 v4.7.3 / 107，产物名称为：

```text
NexAudio-UI_GLASS_BITMAP_FIX_V1-v4.7.3-107
NexAudio-debug-UI_GLASS_BITMAP_FIX_V1-v4.7.3-107
automated-test-report-UI_GLASS_BITMAP_FIX_V1-v4.7.3-107
```

该历史运行的 Actions artifact ZIP 大小为：Release 22,441,816 bytes、Debug 67,454,650 bytes。下载后的 APK 文件大小分别为 47,262,608 bytes 和 147,822,223 bytes；这些数据不能作为 v3.0.9 新包的构建证据。

云端构建证明源码能通过 Flutter 分析、静态契约、JVM 测试和 Android 打包。它不证明真实设备上的首帧布局、底部空白、蓝牙连接、后台重连或无障碍体验已经验收。

## 待完成

1. 在 FreeBuds 6i 真机安装本轮 Release APK，检查所有页面的底部安全区、字体、模式标签和 Liquid Glass。
2. 使用 FreeBuds 6i 完成扫描、连接、断开、后台重连、ANC/音频/手势读回和日志导出路径。
3. 对新增型号分别收集 Android 连接与能力实测日志。
4. SOUNDPEATS H3 适配器已进入生产代码，但还没有真机连接、读回和重连报告。
5. 单 APK 当前包含 Flutter Engine、Dart AOT 和多 ABI 原生库；包体优化（ABI 分包或按 ABI 发布）另开任务处理，本轮没有把它误记为已完成。

## 文档使用规则

- 当前架构、阶段和验收边界：看本文件和 [`docs/REFACTOR_PLAN_UI_AND_BLUETOOTH.md`](./REFACTOR_PLAN_UI_AND_BLUETOOTH.md)。
- 版本号、稳定更新清单和 Release 基线：看 [`VERSION_MANAGEMENT.md`](../VERSION_MANAGEMENT.md) 与 [`docs/update.json`](./update.json)。
- 当前分支逐次变更：看 [`DEVELOPMENT_LOG.md`](../DEVELOPMENT_LOG.md)；旧提交、失败尝试和历史 UI 路线：看 [`DEVELOPMENT_LOG_LEGACY.md`](./DEVELOPMENT_LOG_LEGACY.md)。
- 上游协议与型号来源：看 [`docs/UPSTREAM_OPENFREEBUDS.md`](./UPSTREAM_OPENFREEBUDS.md)。
