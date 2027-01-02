import 'package:flutter/widgets.dart';
import 'package:prism_ui/prism_ui.dart';

import '../app_state.dart';
import '../widgets/ui.dart';

class PermissionGuidePage extends StatelessWidget {
  const PermissionGuidePage({super.key, required this.appState});

  final AppState appState;

  static Future<void> open(BuildContext context, AppState appState) =>
      Navigator.of(context).push<void>(
        CardPageRoute<void>(builder: (_) => PermissionGuidePage(appState: appState)),
      );

  @override
  Widget build(BuildContext context) {
    return AnimatedBuilder(
      animation: appState,
      builder: (context, _) {
        final permissions = appState.snapshot.permissions;
        return NexAudioScaffold(
      wallpaperPage: 'settings',
          bar: PrismAppBar(
            leading: IconButton(
              tooltip: '返回',
              onPressed: () => Navigator.of(context).pop(),
              icon: const GlyphIcon(Glyphs.arrowBack),
            ),
            title: const Text('权限设置'),
          ),
          body: PageScroll(
            children: [
              if (permissions == null)
                Panel(child: Text(appState.lastError == null ? '正在读取系统权限…' : '无法读取系统权限'))
              else ...[
                const SectionHeader('发现耳机'),
                _PermissionCard(
                  title: permissions.discoveryPermissionName,
                  description: permissions.usesNearbyDevices
                      ? '用于查找、连接和控制蓝牙耳机。'
                      : '此 Android 版本要求授权位置才能扫描附近的蓝牙设备。已配对的设备仍可连接。',
                  enabled: permissions.canScan,
                  actionLabel: permissions.usesNearbyDevices ? '授权附近设备' : '授权扫描位置',
                  onPressed: () => appState.run(appState.bridge.requestDiscoveryPermissions()),
                ),
                const SectionHeader('连接通知'),
                _PermissionCard(
                  title: '通知（可选）',
                  description: '显示耳机连接状态，并在通知栏提供降噪快捷操作。',
                  enabled: permissions.notificationsEnabled,
                  actionLabel: '开启连接通知',
                  onPressed: () => appState.run(appState.bridge.requestNotificationPermission()),
                  primary: false,
                ),
              ],
              if (appState.lastError != null) ...[
                const SizedBox(height: 12),
                Text(
                  '无法完成权限操作，可在系统设置中查看应用权限。',
                  style: AppTextStyle.footnote.of(context).copyWith(
                        color: context.colorScheme.error,
                      ),
                ),
              ] else if (permissions?.canScan == false || permissions?.notificationsEnabled == false) ...[
                const SizedBox(height: 12),
                Text('如果系统未弹出授权窗口，可以在系统设置中开启。', style: context.listSubtitleStyle),
              ],
              const SizedBox(height: 16),
              if (permissions?.canScan == true)
                FilledButton(
                  onPressed: () => Navigator.of(context).pop(),
                  child: const Text('完成'),
                ),
              if (permissions?.canScan == true) const SizedBox(height: 8),
              OutlinedButton(
                onPressed: () => appState.run(appState.bridge.openPermissionSettings()),
                child: const Text('打开系统应用设置'),
              ),
              if (permissions?.canScan != true) ...[
                const SizedBox(height: 8),
                TextButton(
                  onPressed: () => Navigator.of(context).pop(),
                  child: const Text('稍后设置'),
                ),
              ],
            ],
          ),
        );
      },
    );
  }
}

class _PermissionCard extends StatelessWidget {
  const _PermissionCard({
    required this.title,
    required this.description,
    required this.enabled,
    required this.actionLabel,
    required this.onPressed,
    this.primary = true,
  });

  final String title;
  final String description;
  final bool enabled;
  final String actionLabel;
  final VoidCallback onPressed;
  final bool primary;

  @override
  Widget build(BuildContext context) {
    return Panel(
      glass: primary,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Wrap(
            spacing: 8,
            runSpacing: 4,
            crossAxisAlignment: WrapCrossAlignment.center,
            children: [
              Text(title, style: AppTextStyle.headline.of(context)),
              StatusBadge(enabled ? '已开启' : '未开启', positive: enabled),
            ],
          ),
          const SizedBox(height: 8),
          Text(description, style: context.listSubtitleStyle),
          if (!enabled) ...[
            const SizedBox(height: 12),
            if (primary)
              FilledButton(onPressed: onPressed, child: Text(actionLabel))
            else
              OutlinedButton(onPressed: onPressed, child: Text(actionLabel)),
          ],
        ],
      ),
    );
  }
}
