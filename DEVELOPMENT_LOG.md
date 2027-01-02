# Development History

> 当前页面只记录 `codex/nexaudio-rebrand` 分支从 `7273f2e`（2026-11-22）开始的新 UI 重构工作。旧 Android UI、玻璃渲染路线和更早版本记录已移至 [历史开发日志](docs/DEVELOPMENT_LOG_LEGACY.md)。
>
> 当前 UI 使用 Flutter Add-to-App + `prism_ui`，连接服务、RFCOMM/SPP 协议和型号适配器仍由原生层负责；本页只记录当前重构分支的可审计状态。

## v3.0.12 基线（2026-12-20）

- 当前分支为 codex/nexaudio-rebrand，GitHub 默认分支保持一致；当前开发基线为 v3.0.12，本地包含 Baseus BP1 Pro、OPPO 编译修复和 RoseLink Ceramics profile。
- UI 修复提交为 [`583c93b`](https://github.com/ct-yx/nexaudio/commit/583c93b400084ce08299a784f6b86b8728d3db88)；多厂商适配提交为 `e8e9ffd`、`6a06a76`、`0d722c9`。
- v3.0.12 Actions 为 50594274337（提交 ac7555c）；Flutter analyze、UI contract、Gradle 测试及 Debug/Release APK 均通过。
- v3.0.12 Release APK 为 47,295,392 bytes，SHA-256=`28415cf2ea7dd3752f587b0acbaea18937a55a3a3a9ee1989bae6c65bb0ee67b`；包名为 `com.freebuds.controller`，versionCode=112，APK v2 签名校验通过。
- QCY BLE、SOUNDPEATS H3、EDIFIER、Baseus BP1 Pro 四条国产厂商协议线已进入代码；一加 Buds 4 已加入实验性 OPPO/一加/realme RFCOMM 适配器；RoseLink Ceramics U/MK2 已加入实验 profile。它们都没有真机兼容结论。
- Pages 部署 50594273429 成功；当前 v3.0.12 文档将在下一次 Pages 发布后生效。
- 本轮 Release APK 为 47,262,608 bytes，SHA-256=`336a717356208e68f894af2f5da97d36d33acc41ae538d84d2dde6963f82a0f`；Debug APK 为 147,822,223 bytes，SHA-256=`d5886055daea972f3e70baf949a085632db2108cabbfe1d654625a4541e5755d`。Debug 包含调试运行时，不能作为正式包体基线。
- 本轮已将 `checkout`、`setup-java`、`cache`、`upload-artifact` 和 `setup-android` 升级到当前主线版本；该构建不再出现 Node.js 20 或 `setup-java@v4` 弃用警告。Android SDK、AGP、Kotlin 模板的独立弃用提示仍记录为后续工具链任务。
- 你提供的 FreeBuds 6i 真机截图确认连接和设置逻辑正常，并暴露字体重叠、模式标签截断、底部导航覆盖和玻璃层次不足；本轮已修复对应 Flutter 布局、语义标签和玻璃材质路径。新 APK 尚未由该手机再次验收。
- 当前真机测试基线为 HUAWEI FreeBuds 6i；本机 `adb devices` 未发现 Android 设备。验收矩阵和回填模板见 [`docs/REAL_DEVICE_ACCEPTANCE_FREEBUDS_6I.md`](docs/REAL_DEVICE_ACCEPTANCE_FREEBUDS_6I.md)。

## v4.7.3-ui.3 (2026-12-19)

### 真机截图驱动的 Flutter UI 修复

- `PageScroll` 把底部导航和系统手势区作为真实视口边界，最后一行不再被导航栏覆盖。
- `ActionRow` 在长文本和大字体下使用顶部对齐并自动增高，设备标题、副标题和自动低延迟说明不再互相重叠。
- ANC 模式、ANC 等级和音质选项使用可横向容纳的语义化标签；`dynamic`、`sqp_quality` 等协议值不再直接显示或截断。
- 主内容卡片和底部导航接入 `prism_ui` Liquid Glass，并保留 tint/opaque fallback；普通列表卡片不建立独立 shader 采样。
- AppShell 只构建当前标签页，避免后台状态刷新时同时重建四个页面。
- 本地 `git diff --check` 与 `python3 scripts/validate_ui_contract.py` 通过；Actions [`50506813363`](https://github.com/ct-yx/nexaudio/actions/runs/50506813363) 成功。

## v4.7.3-brand.2 (2026-12-04)

### 原始图标拟合与主题资产修正

- 撤掉上一版位置不准确的浅色图标拟合，改为以原始 `nexaudio-icon-primary.png` 为几何基准，拟合三块耳机轮廓和两个实际节点坐标。
- 浅色图标只交换原图的近黑背景与暖白波形，橙色节点保持原色；不再对整张图做 RGB 全量反色，因此不会变成冷白和蓝色节点。
- 清理深浅 PNG、favicon、Android 启动图标和生成预览的透明边缘，移除原图四周的白色哑边。
- 新增 `scripts/generate_brand_icons.py`，后续从原始 PNG 可重复生成 SVG、网站图标和 Android 图标。

## v4.7.3-brand.1 (2026-11-29)

### NexAudio｜声域品牌升级

- 产品对外名称统一为 **NexAudio｜声域**，新增品牌配置、Logo 源稿、Android/网站图标和品牌盘点文档。
- Android 显示身份、通知、诊断报告、Flutter 标题和设置页统一使用 NexAudio；`applicationId`、Kotlin namespace、Flutter module identifier、MethodChannel 和更新 URL 保持稳定，保证旧版本升级与运行时契约不被破坏。
- 网站改为内容优先的 NexAudio 深浅主题单页，使用正式图标的深色/浅色变体、单一暖橙强调色和响应式布局；旧仓库地址只作为更新 fallback。
- 法律与隐私文档、英文文档、README 和当前状态入口同步到多厂商耳机定位；历史日志和第三方研究快照保留原始事实。
- 本轮没有新增 Flutter 依赖或引入额外运行时库。APK 包体是否变化以本分支 GitHub Actions 产物为准，不能用文档或图标源稿大小推断最终包体。
- 上一阶段性复核构建为 GitHub Actions [46233216278](https://github.com/ct-yx/nexaudio/actions/runs/46233216278)，对应提交 `9315c3e`；该记录仅用于历史对照，当前最新证据以本节的 `47364694929` 为准。

## v4.7.3-ui.2 (2026-11-29)

### Flutter prism_ui UI 收口与云端验收

- `codex/nexaudio-rebrand` 已在云端构建通过后成为 GitHub 默认分支；旧的 `refactor/v2-alpha` 分支保留。
- 修复 `SectionHeader` 的 Flutter 语法错误，提交 `e446014` 已推送。
- 修复所有页面底部大块空白的布局链路：`PrismScaffold` 将 `NavigationBar.height` 传入 `footInset`，`PageScroll` 使用 prism_ui 的 `contentTopPadding` 和 `bottomInset`，不再把顶部安全区当作底部导航栏高度。
- 新增统一 `EarbudIcon` 自绘图标，首页、设备页、扫描页、保存设备列表和设置页共用双耳机/充电盒图形。
- 阶段性构建 GitHub Actions [46161073269](https://github.com/ct-yx/nexaudio/actions/runs/46161073269) 已通过 `git diff --check`、`flutter pub get`、`flutter analyze`、UI contract、Gradle 测试以及 Debug/Release APK 构建；该记录保留作历史对照。
- Release APK SHA-256=`6781a5f300f70b7752dc839606d56a781405b2daf5954cb969ef4f2b2b788ab0`；Debug APK SHA-256=`64ea52912b9f16ff8399599ff4404c3e1e9a1ba501d21940e78fd0a06529e410`。
- 构建和静态检查不等于真机 UI 或蓝牙验收；底部安全区、耳机图标、扫描连接、后台重连和无障碍仍需设备实测。

### 文档状态整理

- 新增 [`docs/UI_REWRITE_STATUS.md`](docs/UI_REWRITE_STATUS.md) 作为当前 UI 架构、阶段和证据的单一入口。
- README、英文 README、版本管理、重构计划、Pages 首页和更新清单已同步到当前分支、默认分支和稳定版本事实。
- 旧 Compose UI、Haze 和壁纸玻璃记录已移至 [`docs/DEVELOPMENT_LOG_LEGACY.md`](docs/DEVELOPMENT_LOG_LEGACY.md)，不再在当前日志页面展示。
- 清理公开文档中的本地绝对路径、JDK 路径、APK 本地路径和设备备份文件名；QQ 交流群作为公开反馈渠道保留在项目简介中。

### OpenFreebuds 新型号能力迁移

- 上游参考快照固定在 `249cf68a0fe4`，纳入 FreeBuds 3、HONOR Earbuds S2、FreeBuds Pro 5、FreeClip 2 的型号资料、端口和 Handler 组合。
- Android 适配器新增独立型号能力表：FreeBuds 3 使用上游专用双击动作码，HONOR Earbuds S2 使用 RFCOMM channel 1 且不注册手势/自动暂停，FreeClip 2 不注册 ANC 并启用额外长按动作，Pro 5 复用 Pro 3 能力组合。
- 型号识别和能力注册已接入原生 API；这些型号仍只有协议迁移证据，尚未升级为 Android 真机验证通过。

## v4.7.3-ui.1 (2026-11-28)

### prism_ui 重构工具链与运行时契约

- 删除旧 Compose 页面后，新增 `EarbudRuntime` / `RuntimeCommand` 作为 Flutter、前台服务和 Quick Settings Tile 共用的原生命令与快照入口；页面层不再直接持有 `EarbudConnectionManager` 或 `DeviceControlApi` 实例。
- 将宿主工具链对齐 Flutter 3.47 的兼容范围；Actions 继续负责云端编译。
- Actions `45002552667` 曾通过 Flutter 分析和 UI contract，但旧 Gradle 工具链在 AGP 9.1 阶段因 `BaseVariant` 失败；后续工具链修复后重新完成 Debug/Release APK 验收。

### 分支起点后的上游同步

- 上游参考快照更新到 `249cf68a0fe4`，新增型号能力迁移保持独立能力表，不把上游 Python 链路直接暴露给 UI。
- UI 只依赖类型化快照和语义命令，连接、协议和型号适配继续留在原生层。

## v4.7.3-ui.0 (2026-11-22)

### 新 UI 重构起点

- 提交 `7273f2e` 建立 Flutter Add-to-App + `prism_ui` 页面层，删除旧 Compose 页面生产入口。
- 新增 `NativeUiBridge`、`NativeUiController`、`EarbudRuntime`、`RuntimeCommand` 和 `RuntimeSnapshot`，把连接运行时与页面交互固定在类型化 API 边界。
- Flutter 页面覆盖首页、扫描、设备、手势、听音统计和设置；页面不读取蓝牙对象、原始 property key、协议 command id 或 Android 设置存储。
- GitHub Actions 继续作为 Android/Flutter 构建入口；本地只做不依赖 SDK 的静态检查。

### 当前验收边界

- 云端构建和静态契约只能证明源码可分析、测试可运行和 APK 可打包。
- 真机 UI 首帧、底部安全区、扫描连接、后台重连、设置读回和无障碍仍需单独验收。
- 单 APK 包含 Flutter Engine、Dart AOT 和多 ABI 原生库，包体优化另开任务，不在本轮日志中伪装为已完成。

## v3.0.8 (2026-12-20)

### 版本线调整
- NexAudio 品牌重构与 Flutter `prism_ui` 新 UI 使用 3.0.x 版本线。
- 当前开发版本为 `versionCode 108`；公开稳定清单仍指向 v4.6.0，待真机验收和新 Release 完成后再切换。
- 版本切换不代表新 UI 已完成真机验收；新 APK 需要由云端 Actions 重新构建。
- versionName: `3.0.8`
- tag: `v3.0.8` 预留，待真机验收后创建正式 Release。

## v3.0.9 (2026-12-20)

### 多厂商连接扩展与版本线
- 版本线继续使用 3.0.x，当前开发版本为 v3.0.9 / versionCode 109。
- EarbudAdapter 增加可选的原生 EarbudSession 创建入口；Huawei 继续走兼容桥，第三方协议不再伪装成 Huawei Handler。
- 新增 SOUNDPEATS H3 的 RFCOMM/SPP 帧编码、增量解码、读重试、单次写入和写后读回路径。
- 新增 EDIFIER W820NB / W820NB Double Gold / W200BT Plus 的服务记录 RFCOMM、AA/BB/CC 帧编解码、型号能力过滤和写后读回路径。
- H3 当前暴露设备信息、电量、ANC 模式、ANC 子模式、游戏/低延迟和双设备能力；透传等级、佩戴、手势和 EQ 不在本轮伪装为已支持。
- 代码接入证据来自 OpenPeats MIT 仓库和 H3 S5_20250605_V0.4.9 的公开实测记录；Android 真机连接、读回和重连仍待验证。
- versionCode: 109
- versionName: 3.0.9
- tag: v3.0.9

## v3.0.10 (2026-12-20)

### QCY 与版本线
- 新增 QCY BLE GATT 协议适配层，基于 OpenQCY MIT 客户端和 Quicky 公开协议说明独立重写。
- QCY 当前只按 `QCY MeloBuds Pro` / `HT08` 和实验性通用名称选择能力；真机连接、读回和重连仍待验收。
- 新增 OPPO/一加/realme RFCOMM 协议编解码和一加 Buds 4 实验性适配器，依据 QuickBuds 的公开协议文档独立实现；仅开放设备信息、电量、佩戴、ANC 和低延迟。
- 版本线继续保持 `3.0.x`：3.0.8 是品牌/UI 基线，3.0.9 是 SOUNDPEATS/EDIFIER，3.0.10 是 QCY 与 OPPO/一加实验适配器。
- versionCode: 110
- versionName: 3.0.10
- tag: v3.0.10

## v3.0.11 (2026-12-20)

### 发布
- 修复 OPPO/一加协议编译问题并接入 Rose Technics Ceramics 首批 profile
- versionCode: 111
- versionName: 3.0.11
- tag: v3.0.11

## v3.0.12 (2026-12-20)

### 发布
- 接入 Baseus Bass BP1 Pro 实验适配器并继续扩展 3.0.x 厂商路线
- 依据 Baseus Desktop 与 bp1pro-linux 的 MIT 公开协议资料独立实现 BP1 Pro RFCOMM channel 1、ANC、低延迟、自动暂停和状态推送解析；BP1 Ultra BLE 暂不纳入该 profile。
- 该版本仅代表代码和协议测试向量接入，Android 真机连接、写后读回、断线重连和不同固件兼容性仍待验收。
- versionCode: 112
- versionName: 3.0.12
- tag: v3.0.12

## v3.0.13 (2027-01-01)

### 开发测试
- 使用 Prism 浮动玻璃底栏。让列表内容在玻璃下滚动，列表末项可滑至底栏上方。
- FreeBuds 6i 真机待确认玻璃效果、标签切换及手势导航和三键导航下的末项操作。
- versionCode: 113
- versionName: 3.0.13

## v3.0.14 正式测试版（2027-01-01）

- 修正窄屏大字与顶栏重叠，补齐蓝牙和通知权限引导。
- 设置和控制页的选项可换行，手势页按耳机提供的双击、三击、滑动和长按选项显示。
- 权限从首页、扫描页和设置页进入，Android 11 及以下仍可在未授权扫描时选择已配对设备。不同 Android 版本的系统授权、返回刷新及真机视觉待验收。
- 测试包在 GitHub Releases 以预发布提供，稳定版更新入口仍指向 v4.6.0。[正式测试版](https://github.com/ct-yx/nexaudio/releases/tag/v3.0.14)
- versionCode: 114
- versionName: 3.0.14

## v3.0.15 (2027-01-01)

### 开发验证
- 修正单耳佩戴和电量状态，更新手势、双设备与设置界面，恢复听音热力图
- versionCode: 115
- versionName: 3.0.15
- Android 安装包由开发分支 Actions 生成，真机回归待验收。

## v3.0.16 (2027-01-03)

### 开发验证
- 统一拖动分段控件和卡片动效，增加壁纸材质切换、首次同步徽章与双设备替换
- versionCode: 116
- versionName: 3.0.16
- 手机回归包由开发分支 Actions 构建。
