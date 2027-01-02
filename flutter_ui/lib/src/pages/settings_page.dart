import 'package:flutter/widgets.dart';
import 'package:prism_ui/prism_ui.dart';

import '../app_state.dart';
import '../widgets/ui.dart';
import 'compatibility_page.dart';
import 'legal_page.dart';
import 'permission_guide_page.dart';

class SettingsPage extends StatelessWidget {
  const SettingsPage({super.key, required this.appState});

  final AppState appState;

  @override
  Widget build(BuildContext context) {
    final settings = appState.snapshot.settings;
    final update = appState.snapshot.update;
    return PageScroll(
      children: [
        const SectionHeader('外观'),
        Panel(
          glass: true,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text('主题', style: AppTextStyle.subheadline.of(context, emphasized: true)),
              const SizedBox(height: 8),
              AdaptiveSegmentedControl<String>(
                segments: const [
                  ('system', '跟随系统'),
                  ('light', '浅色'),
                  ('dark', '深色'),
                ],
                value: settings.themeMode,
                onChanged: (value) => appState.run(
                  appState.bridge.setThemeMode(value),
                ),
              ),
              const SizedBox(height: 16),
              Text('通知与系统提示语言', style: AppTextStyle.subheadline.of(context, emphasized: true)),
              const SizedBox(height: 8),
              AdaptiveSegmentedControl<String>(
                segments: const [
                  ('zh-CN', '简体中文'),
                  ('en', 'English'),
                  ('zh-TW', '繁體中文'),
                ],
                value: settings.locale,
                onChanged: (value) => appState.run(
                  appState.bridge.setLocale(value),
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 8),
        ActionRow(
          title: '应用背景',
          subtitle: settings.wallpaperUri == null ? '选择本机图片' : '已设置图片',
          onPressed: () => appState.run(appState.bridge.chooseWallpaper()),
          trailing: const GlyphIcon(Glyphs.chevronForward, size: 18),
        ),
        if (settings.wallpaperUri != null) ...[
          const SizedBox(height: 8),
          Panel(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                const Text('图片显示范围'),
                const SizedBox(height: 8),
                AdaptiveSegmentedControl<String>(
                  segments: const [('all', '全部'), ('home', '设备'), ('settings', '设置')],
                  value: settings.wallpaperScope,
                  onChanged: (value) => appState.run(appState.bridge.setWallpaperScope(value)),
                ),
                TextButton(
                  onPressed: () => appState.run(appState.bridge.setWallpaperUri(null)),
                  child: const Text('移除背景图片'),
                ),
              ],
            ),
          ),
        ],
        const SectionHeader('耳机与连接'),
        ActionRow(
          title: '耳机兼容性',
          subtitle: '查看已登记机型和实测进度',
          trailing: const GlyphIcon(Glyphs.chevronForward, size: 18),
          onPressed: () => Navigator.of(context).push<void>(
            CardPageRoute<void>(builder: (_) => const CompatibilityPage()),
          ),
        ),
        const SizedBox(height: 8),
        ActionRow(
          title: '权限设置',
          subtitle: '查看扫描、连接和通知权限',
          onPressed: () => PermissionGuidePage.open(context, appState),
          trailing: const GlyphIcon(Glyphs.chevronForward, size: 18),
        ),
        const SizedBox(height: 8),
        ActionRow(
          title: '自动低延迟',
          subtitle: '连接支持低延迟的华为耳机后自动开启。手动开关在控制页。',
          trailing: Switch(
            value: settings.autoLowLatency,
            onChanged: (value) => appState.run(
              appState.bridge.setAutoLowLatency(value),
            ),
            semanticLabel: '自动低延迟',
          ),
        ),
        const SectionHeader('应用更新'),
        Panel(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Wrap(
                spacing: 8,
                runSpacing: 4,
                crossAxisAlignment: WrapCrossAlignment.center,
                children: [
                  Text('稳定版本', style: AppTextStyle.title3.of(context, emphasized: true)),
                  StatusBadge(_updateLabel(update.kind), positive: update.kind == 'up_to_date'),
                ],
              ),
              const SizedBox(height: 8),
              Text(
                _updateDescription(update),
                style: AppTextStyle.subheadline.of(context).copyWith(
                      color: update.kind == 'error'
                          ? context.colorScheme.error
                          : context.colorScheme.onSurfaceVariant,
                    ),
              ),
              if (update.kind == 'downloading') ...[
                const SizedBox(height: 12),
                LinearProgressIndicator(value: update.progress),
              ],
              const SizedBox(height: 12),
              Row(
                children: [
                  Expanded(
                    child: switch (update.kind) {
                      'available' => FilledButton(
                          onPressed: () => appState.run(appState.bridge.downloadUpdate()),
                          child: const Text('下载更新'),
                        ),
                      'downloading' => OutlinedButton(
                          onPressed: () => appState.run(
                            appState.bridge.cancelUpdateDownload(),
                          ),
                          child: const Text('取消下载'),
                        ),
                      'ready_to_install' => FilledButton(
                          onPressed: () => appState.run(appState.bridge.installUpdate()),
                          child: const Text('交给系统安装'),
                        ),
                      'checking' => const OutlinedButton(
                          onPressed: null,
                          child: Text('正在检查'),
                        ),
                      _ => OutlinedButton(
                          onPressed: () => appState.run(
                            appState.bridge.checkForUpdate(force: true),
                          ),
                          child: const Text('立即检查'),
                        ),
                    },
                  ),
                ],
              ),
            ],
          ),
        ),
        ActionRow(
          title: '自动检查更新',
          subtitle: '按更新间隔检查稳定版本',
          trailing: Switch(
            value: settings.autoCheckUpdates,
            onChanged: (value) => appState.run(
              appState.bridge.setUpdatePreferences(value, settings.autoDownloadUpdates),
            ),
            semanticLabel: '自动检查更新',
          ),
        ),
        const SizedBox(height: 8),
        ActionRow(
          title: '自动下载更新',
          subtitle: '发现新版本后自动下载 APK',
          trailing: Switch(
            value: settings.autoDownloadUpdates,
            onChanged: (value) => appState.run(
              appState.bridge.setUpdatePreferences(settings.autoCheckUpdates, value),
            ),
            semanticLabel: '自动下载更新',
          ),
        ),
        const SectionHeader('诊断'),
        ActionRow(
          title: '查看运行日志',
          subtitle: '读取本地连接与协议诊断信息',
          trailing: const GlyphIcon(Glyphs.chevronForward, size: 18),
          onPressed: () => Navigator.of(context).push(
            CardPageRoute<void>(
              builder: (_) => DiagnosticsPage(appState: appState),
            ),
          ),
        ),
        const SectionHeader('关于'),
        ActionRow(
          title: '法律与隐私',
          subtitle: '查看许可证、免责声明、日志隐私和反馈授权',
          trailing: const GlyphIcon(Glyphs.chevronForward, size: 18),
          onPressed: () => Navigator.of(context).push(
            CardPageRoute<void>(builder: (_) => const LegalPage()),
          ),
        ),
      ],
    );
  }
}

String _updateLabel(String kind) {
  switch (kind) {
    case 'checking':
      return '检查中';
    case 'up_to_date':
      return '已是最新';
    case 'available':
      return '有新版本';
    case 'downloading':
      return '下载中';
    case 'ready_to_install':
      return '可安装';
    case 'error':
      return '失败';
    default:
      return '未检查';
  }
}

String _updateDescription(UpdateSnapshot update) {
  switch (update.kind) {
    case 'checking':
      return '正在获取稳定版本信息';
    case 'up_to_date':
      return '当前已是最新版本 ${update.versionName ?? ''}';
    case 'available':
      return '发现版本 ${update.versionName ?? '新版本'}';
    case 'downloading':
      return '正在下载 ${update.versionName ?? '更新'}';
    case 'ready_to_install':
      return '校验完成，可以交给 Android 系统确认安装';
    case 'error':
      return update.message ?? '更新检查失败';
    default:
      return '尚未检查更新';
  }
}

class DiagnosticsPage extends StatefulWidget {
  const DiagnosticsPage({super.key, required this.appState});

  final AppState appState;

  @override
  State<DiagnosticsPage> createState() => _DiagnosticsPageState();
}

class _DiagnosticsPageState extends State<DiagnosticsPage> {
  late Future<String> logs;

  @override
  void initState() {
    super.initState();
    logs = widget.appState.bridge.getLogs();
  }

  void reload() {
    setState(() => logs = widget.appState.bridge.getLogs());
  }

  @override
  Widget build(BuildContext context) {
    return NexAudioScaffold(
      wallpaperPage: 'settings',
      bar: PrismAppBar(
        leading: IconButton(
          tooltip: '返回',
          onPressed: () => Navigator.of(context).pop(),
          icon: const GlyphIcon(Glyphs.arrowBack),
        ),
        title: const Text('运行日志'),
        actions: [
          IconButton(
            tooltip: '刷新',
            onPressed: reload,
            icon: const Text('↻'),
          ),
        ],
      ),
      body: PageScroll(
        children: [
          Row(
            children: [
              Expanded(
                child: OutlinedButton(
                  onPressed: () async {
                    await widget.appState.bridge.shareLog();
                  },
                  child: const Text('分享日志'),
                ),
              ),
              const SizedBox(width: 8),
              Expanded(
                child: OutlinedButton(
                  onPressed: () async {
                    await widget.appState.bridge.clearLogs();
                    reload();
                  },
                  child: const Text('清空'),
                ),
              ),
            ],
          ),
          const SizedBox(height: 12),
          Panel(
            child: FutureBuilder<String>(
              future: logs,
              builder: (context, snapshot) {
                if (snapshot.connectionState != ConnectionState.done) {
                  return const LinearProgressIndicator();
                }
                if (snapshot.hasError) {
                  return ActionRow(title: '日志读取失败', subtitle: '点按重试', onPressed: reload);
                }
                return SelectableText(
                  snapshot.data?.isNotEmpty == true ? snapshot.data! : '暂无日志',
                  style: AppTextStyle.caption2.of(context).copyWith(
                        fontFamily: 'monospace',
                        color: context.colorScheme.onSurface,
                      ),
                );
              },
            ),
          ),
        ],
      ),
    );
  }
}
