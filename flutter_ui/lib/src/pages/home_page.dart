import 'package:flutter/widgets.dart';
import 'package:prism_ui/prism_ui.dart';

import '../app_state.dart';
import '../widgets/ui.dart';

class HomePage extends StatelessWidget {
  const HomePage({
    super.key,
    required this.appState,
    required this.onOpenScan,
    required this.onOpenDevice,
    required this.onOpenPermissions,
  });

  final AppState appState;
  final VoidCallback onOpenScan;
  final VoidCallback onOpenDevice;
  final VoidCallback onOpenPermissions;

  @override
  Widget build(BuildContext context) {
    final snapshot = appState.snapshot;
    final connection = snapshot.connection;
    final needsPermission = snapshot.permissions?.canConnect == false;
    final (actionLabel, openNextPage) = needsPermission
        ? ('设置蓝牙权限', onOpenPermissions)
        : connection.isReady
            ? ('打开设备', onOpenDevice)
            : ('扫描并连接', onOpenScan);

    return PageScroll(
      children: [
        Panel(
          glass: true,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              DeviceHeading(
                title: connection.deviceName ?? '连接耳机',
                detail: needsPermission
                    ? '允许访问附近设备后，即可扫描和控制蓝牙耳机。'
                    : connection.deviceName == null
                        ? '扫描附近设备，或连接已经配对的耳机。'
                        : connection.systemLink == 'connected'
                            ? '系统蓝牙已连接'
                            : '等待系统蓝牙连接',
                status: needsPermission ? '等待授权' : connection.isReady ? '已连接' : connection.label,
                connected: !needsPermission && connection.isReady,
                connecting: !needsPermission && connection.isConnecting,
              ),
              if (connection.isFailed && connection.reason != null) ...[
                const SizedBox(height: 12),
                Text(
                  connection.reason!,
                  style: AppTextStyle.footnote.of(context).copyWith(
                        color: context.colorScheme.error,
                      ),
                ),
              ],
              const SizedBox(height: 18),
              Row(
                children: [
                  Expanded(
                    child: FilledButton(
                      onPressed: !needsPermission && connection.isBusy ? null : openNextPage,
                      child: Text(actionLabel),
                    ),
                  ),
                  if (connection.isReady) ...[
                    const SizedBox(width: 10),
                    IconButton.filled(
                      tooltip: '断开连接',
                      onPressed: () => appState.run(appState.bridge.disconnect()),
                      icon: const Text('×'),
                    ),
                  ],
                ],
              ),
            ],
          ),
        ),
        const SectionHeader('已保存设备'),
        if (snapshot.savedDevices.isEmpty)
          Panel(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text('还没有保存的设备', style: AppTextStyle.body.of(context)),
                const SizedBox(height: 6),
                Text(
                  '扫描附近设备并完成一次连接，之后可以从这里快速重连。',
                  style: AppTextStyle.subheadline.of(context).copyWith(
                        color: context.colorScheme.onSurfaceVariant,
                      ),
                ),
              ],
            ),
          )
        else
          ...snapshot.savedDevices.map(
            (saved) => Padding(
              padding: const EdgeInsets.only(bottom: 8),
              child: ActionRow(
                title: saved.name,
                subtitle: saved.controlConnected
                    ? '控制通道已连接'
                    : saved.systemConnected
                        ? '系统蓝牙已连接'
                        : saved.address,
                leading: EarbudIcon(
                  size: 28,
                  color: saved.controlConnected
                      ? context.colorScheme.primary
                      : context.colorScheme.onSurfaceVariant,
                ),
                trailing: StatusBadge(
                  saved.controlConnected
                      ? '已连接'
                      : saved.systemConnected
                          ? '可连接'
                          : '已保存',
                  positive: saved.controlConnected,
                ),
                onPressed: needsPermission
                    ? onOpenPermissions
                    : () => appState.run(appState.bridge.connect(saved.address)),
              ),
            ),
          ),
        if (connection.isReady && !needsPermission) ...[
          const SizedBox(height: 8),
          ActionRow(
            title: '连接其他耳机',
            subtitle: '查看已配对和附近的设备',
            onPressed: onOpenScan,
            trailing: const GlyphIcon(Glyphs.chevronForward, size: 18),
          ),
        ],
      ],
    );
  }
}
