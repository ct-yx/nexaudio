# NexAudio 新 UI 当前状态

> 更新时间：2027-01-01
> 当前分支：`codex/nexaudio-rebrand`
> GitHub 默认分支：`codex/nexaudio-rebrand`

当前开发测试版为 v3.0.14（versionCode 114）。SoundPEATS H3、EDIFIER、QCY、Baseus Bass BP1 Pro、一加 Buds 4 实验适配器和 Rose Technics Ceramics 首批 profile 已接入，新增厂商仍待 Android 真机验收。

这是当前 UI 重写的唯一状态入口。旧 Compose、玻璃渲染和壁纸路线只在
[`DEVELOPMENT_LOG_LEGACY.md`](./DEVELOPMENT_LOG_LEGACY.md)、[`docs/UI_BASELINE.md`](./UI_BASELINE.md)
和 [`docs/UI_ERROR_REPORT.md`](./UI_ERROR_REPORT.md) 中作为历史记录保留。

## 当前基线

- v3.0.12 接入了 Baseus BP1 Pro。Actions [`50594274337`](https://github.com/ct-yx/nexaudio/actions/runs/50594274337) 对提交 `ac7555c` 通过 Flutter analyze、UI contract、Gradle 测试和 Debug/Release APK。
- v3.0.13 的 Android 构建 [`53025925265`](https://github.com/ct-yx/nexaudio/actions/runs/53025925265) 和 Pages [`53025923046`](https://github.com/ct-yx/nexaudio/actions/runs/53025923046) 均通过，代码提交为 `37c1ba0`。
- v3.0.12 Release APK：47,295,392 bytes，SHA-256=`28415cf2ea7dd3752f587b0acbaea18937a55a3a3a9ee1989bae6c65bb0ee67b`；`com.freebuds.controller` / versionCode=112，APK v2 签名校验通过。
- 连接和设置已由 FreeBuds 6i 真机确认。提交 `583c93b` 调整了字体行高和模式标签，后续反馈确认底栏玻璃仍不明显。
- v3.0.13 使用 Prism 浮动玻璃底栏，让列表内容在玻璃下经过。玻璃效果、标签切换和列表末项操作待真机验收。
- P1 验收路径和结果表见 [`REAL_DEVICE_ACCEPTANCE_FREEBUDS_6I.md`](./REAL_DEVICE_ACCEPTANCE_FREEBUDS_6I.md)。

## v3.0.14 页面审查

| 页面 | 代码调整与验收重点 |
| --- | --- |
| 公共布局 | 列表起点避开透明顶栏，底部内容继续经过浮动玻璃。分组标题有读屏语义，选项触控目标至少 44 dp。高对比度模式采用实色表面。 |
| 设置 | 主题、通知与系统提示语言选项可换行。更新状态可换行，表单使用实色卡片。 |
| 首页、扫描 | 耳机名、连接状态分层显示。缺少授权时提供权限入口，已配对设备与附近发现分开处理。 |
| 控制 | 电量随可用宽度换行，固件信息可显示完整。降噪和音质保留设备读回的选中值。 |
| 手势 | 双击、三击、滑动和长按使用各自的设备选项，选择时显示动作名称。 |
| 统计、诊断、法律 | 统计缩小数字标题，诊断区分日志读取失败和空状态，法律正文保持可滚动、可选择。 |
| 权限引导 | 首页、扫描和设置可打开。新版本 Android 请求附近设备，旧版本仅为扫描请求位置，通知独立可选。系统授权和返回由原生状态更新。 |

布局和权限交互由 Flutter widget 测试覆盖关键路径。玻璃合成、设备权限弹窗及蓝牙发现结果仍按真机报告验收。[Android 蓝牙权限](https://developer.android.com/develop/connectivity/bluetooth/bt-permissions)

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
| 底栏与列表布局 | `NavigationDock.insetOf` 提供底栏尺寸，`PageScroll` 在列表末尾留出底栏空间，系统导航区由视口单独避让 |
| 耳机图标回归 | `flutter_ui/lib/src/widgets/ui.dart` 的 `EarbudIcon` 统一绘制双耳机和充电盒 |
| 默认分支切换 | `gh repo view` 已确认默认分支为 `codex/nexaudio-rebrand` |
| 真机截图驱动的布局修正 | `ActionRow` 自适应高度、语义化模式标签、Liquid Glass 卡片见提交 `583c93b`。底栏修正在 v3.0.13，待手机回归。 |
| SOUNDPEATS H3 原生协议接入 | `EarbudAdapter → EarbudSession → RfcommSppTransport`，独立 SoundPEATS 帧协议和写后读回 | 代码已接入 v3.0.10；依赖 OpenPeats MIT/H3 公开实测；Android 真机仍待验证 |
| EDIFIER W820NB / W820NB Double Gold / W200BT Plus 原生协议接入 | 服务记录 RFCOMM、AA/BB/CC 帧编解码、型号能力过滤和写后读回 | 代码已接入 v3.0.10；依据 EdifierCtrl MIT 公开协议；Android 真机仍待验证 |
| QCY BLE GATT 原生协议接入 | `BleGattTransport`、0xFF 帧编解码、MeloBuds Pro/HT08 能力表和写后读回 | 代码已接入 v3.0.10；依据 OpenQCY MIT 和 Quicky 公共协议；Android 真机仍待验证 |
| OPPO/一加/realme RFCOMM 实验接入 | OPPO/一加/realme 帧编解码、一加 Buds 4 型号能力和 ANC/低延迟读回路径 | 代码已接入 v3.0.11；依据 QuickBuds 公共协议；只覆盖一加 Buds 4 实验 profile，Android 真机仍待验证 |
| Rose Technics / RoseLink 首批接入 | RS Common V2、RFCOMM channel 6、Ceramics U/MK2 型号 profile、ANC/等级/电量/EQ/佩戴开关/双设备/语言读写回读 | 代码已接入 v3.0.11；依据公开协议说明独立重写；`enn` 无许可证，不复制其代码；Android 真机仍待验证 |
| Baseus Bass BP1 Pro 实验接入 | Baseus AA/BA SPP 帧、channel 1、ANC/等级、低延迟、自动暂停、左右耳/盒电量推送 | 代码已接入 v3.0.12；依据 Baseus Desktop 与 bp1pro-linux 的 MIT 公开协议独立重写；BP1 Ultra 不自动推断；Android 真机仍待验证 |

## 云端构建证据

v3.0.14 APK 在[正式测试版](https://github.com/ct-yx/nexaudio/releases/tag/v3.0.14)下载，构建报告见[开发分支 Actions](https://github.com/ct-yx/nexaudio/actions/workflows/build.yml?query=branch%3Acodex%2Fnexaudio-rebrand)。

v3.0.12 的 Run [`50594274337`](https://github.com/ct-yx/nexaudio/actions/runs/50594274337) 已成功生成 Debug/Release APK；Release APK 为 47,295,392 bytes，SHA-256=`28415cf2ea7dd3752f587b0acbaea18937a55a3a3a9ee1989bae6c65bb0ee67b`。

```text
NexAudio-UI_GLASS_BITMAP_FIX_V1-v3.0.12-112
NexAudio-debug-UI_GLASS_BITMAP_FIX_V1-v3.0.12-112
automated-test-report-UI_GLASS_BITMAP_FIX_V1-v3.0.12-112
```

该 v3.0.12 包含 Baseus BP1 Pro 代码，但仍不能作为 Baseus 真机兼容性结论。

云端构建证明 v3.0.12 源码能通过 Flutter 分析、静态契约、JVM 测试和 Android Debug/Release 打包；真机连接、写后读回、断线重连和性能数据仍待现场验收。

## 待完成

1. 在 FreeBuds 6i 真机安装 v3.0.14 Release APK，检查设置页最大字号、滚动时的顶栏和页尾，以及授权、拒绝、系统设置返回后的引导状态。
2. 使用 FreeBuds 6i 完成扫描、连接、断开、后台重连、ANC/音频/手势读回和日志导出路径。
3. 对 SOUNDPEATS H3、EDIFIER 三个型号、QCY MeloBuds Pro/HT08、一加 Buds 4、Baseus Bass BP1 Pro 分别收集 Android 连接、能力和写后读回实测日志。
4. 上述适配器已进入生产代码，但还没有真机连接、读回和重连报告；RoseLink 仅先收录 Ceramics U/MK2，Baseus 仅先收录 BP1 Pro，其他型号不自动推断。
5. 单 APK 当前包含 Flutter Engine、Dart AOT 和多 ABI 原生库；包体优化（ABI 分包或按 ABI 发布）另开任务处理，本轮没有把它误记为已完成。

## 文档使用规则

- 当前架构、阶段和验收边界：看本文件和 [`docs/REFACTOR_PLAN_UI_AND_BLUETOOTH.md`](./REFACTOR_PLAN_UI_AND_BLUETOOTH.md)。
- 版本号、稳定更新清单和 Release 基线：看 [`VERSION_MANAGEMENT.md`](../VERSION_MANAGEMENT.md) 与 [`docs/update.json`](./update.json)。
- 当前分支逐次变更：看 [`DEVELOPMENT_LOG.md`](../DEVELOPMENT_LOG.md)；旧提交、失败尝试和历史 UI 路线：看 [`DEVELOPMENT_LOG_LEGACY.md`](./DEVELOPMENT_LOG_LEGACY.md)。
- 上游协议与型号来源：看 [`docs/UPSTREAM_OPENFREEBUDS.md`](./UPSTREAM_OPENFREEBUDS.md)。
