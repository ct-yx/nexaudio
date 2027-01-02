import 'dart:async';

import 'package:flutter/widgets.dart';
import 'package:prism_ui/prism_ui.dart';

import '../app_state.dart';
import '../widgets/ui.dart';
import 'permission_guide_page.dart';

class ScanPage extends StatefulWidget {
  const ScanPage({super.key, required this.appState});

  final AppState appState;

  @override
  State<ScanPage> createState() => _ScanPageState();
}

class _ScanPageState extends State<ScanPage> {
  @override
  void initState() {
    super.initState();
    unawaited(widget.appState.run(widget.appState.bridge.startScan()));
  }

  @override
  void dispose() {
    unawaited(widget.appState.run(widget.appState.bridge.stopScan()));
    super.dispose();
  }

  Future<void> _openPermissions() async {
    await PermissionGuidePage.open(context, widget.appState);
    if (mounted && widget.appState.snapshot.permissions?.canConnect == true) {
      await widget.appState.run(widget.appState.bridge.startScan());
    }
  }

  @override
  Widget build(BuildContext context) {
    return AnimatedBuilder(
      animation: widget.appState,
      builder: (context, _) {
        final snapshot = widget.appState.snapshot;
        final permissions = snapshot.permissions;
        final needsPermission = permissions?.canScan == false;
        final devices = [...snapshot.scanDevices]
          ..sort((a, b) {
            if (a.connected != b.connected) return a.connected ? -1 : 1;
            if (a.bonded != b.bonded) return a.bonded ? -1 : 1;
            return b.rssi.compareTo(a.rssi);
          });
        return NexAudioScaffold(
          bar: PrismAppBar(
            leading: IconButton(
              tooltip: '返回',
              onPressed: () => Navigator.of(context).pop(),
              icon: const GlyphIcon(Glyphs.arrowBack),
            ),
            title: const Text('选择设备'),
            actions: [
              IconButton(
                tooltip: snapshot.scanning ? '停止扫描' : '重新扫描',
                onPressed: snapshot.scanning
                    ? () => widget.appState.run(
                          widget.appState.bridge.stopScan(),
                        )
                    : needsPermission
                        ? null
                        : () => widget.appState.run(widget.appState.bridge.startScan()),
                icon: snapshot.scanning ? const GlyphIcon(Glyphs.close) : const Text('↻'),
              ),
            ],
          ),
          body: PageScroll(
            children: [
              if (snapshot.connection.isReady &&
                  snapshot.connection.deviceName != null)
                Panel(
                  glass: true,
                  child: DeviceHeading(
                    title: snapshot.connection.deviceName!,
                    status: snapshot.connection.label,
                    connected: true,
                  ),
                ),
              if (permissions != null && !permissions.canScan) ...[
                const SectionHeader('扫描权限'),
                ActionRow(
                  title: '允许访问${permissions.discoveryPermissionName}',
                  subtitle: '授权后可以发现附近的新设备。',
                  onPressed: _openPermissions,
                  trailing: const GlyphIcon(Glyphs.chevronForward, size: 18),
                ),
              ],
              if (permissions?.canConnect != false)
                SectionHeader(needsPermission ? '已配对设备' : '可连接设备'),
              if (snapshot.scanning)
                const Panel(
                  child: Row(
                    children: [
                      Expanded(child: LinearProgressIndicator()),
                      SizedBox(width: 12),
                      Text('扫描中'),
                    ],
                  ),
                ),
              if (!snapshot.scanning && devices.isEmpty && permissions?.canConnect != false)
                ActionRow(
                  title: needsPermission ? '没有已配对的设备' : '没有发现设备',
                  subtitle: needsPermission
                      ? '可以先在系统蓝牙设置中配对。'
                      : '确认蓝牙已开启，耳机处于配对状态，再点按重新扫描。',
                  onPressed: needsPermission
                      ? null
                      : () => widget.appState.run(widget.appState.bridge.startScan()),
                ),
              ...devices.map(
                (device) => Padding(
                  padding: const EdgeInsets.only(bottom: 8),
                  child: ActionRow(
                    title: device.name,
                    subtitle: device.address,
                    leading: EarbudIcon(
                      size: 28,
                      color: device.connected
                          ? context.colorScheme.primary
                          : context.colorScheme.onSurfaceVariant,
                    ),
                    trailing: StatusBadge(
                      device.connected
                          ? '系统已连接'
                          : device.bonded
                              ? '已配对'
                              : '附近',
                      positive: device.connected,
                    ),
                    onPressed: () async {
                      await widget.appState.run(
                        widget.appState.bridge.connect(device.address),
                      );
                      if (context.mounted) Navigator.of(context).pop();
                    },
                  ),
                ),
              ),
            ],
          ),
        );
      },
    );
  }
}
