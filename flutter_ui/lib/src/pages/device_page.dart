import 'package:flutter/widgets.dart';
import 'package:prism_ui/prism_ui.dart';

import '../app_state.dart';
import '../widgets/ui.dart';
import 'gesture_page.dart';

class DevicePage extends StatelessWidget {
  const DevicePage({super.key, required this.appState, required this.onOpenScan});

  final AppState appState;
  final VoidCallback onOpenScan;

  void _run(Future<void> action) => appState.run(action);

  @override
  Widget build(BuildContext context) {
    final snapshot = appState.snapshot;
    final connection = snapshot.connection;
    final device = snapshot.device;
    final available = connection.isReady || connection.deviceName != null;
    if (!available) {
      return PageScroll(
        children: [
          Panel(
            child: Column(
              children: [
                Text('连接后管理耳机', style: AppTextStyle.title2.of(context, emphasized: true)),
                const SizedBox(height: 8),
                Text(
                  '这里会显示电量、降噪、音频、双设备和手势控制。',
                  textAlign: TextAlign.center,
                  style: AppTextStyle.subheadline.of(context).copyWith(
                        color: context.colorScheme.onSurfaceVariant,
                      ),
                ),
                const SizedBox(height: 12),
                FilledButton(onPressed: onOpenScan, child: const Text('选择耳机')),
              ],
            ),
          ),
        ],
      );
    }

    final ancModes = device.ancModeOptions;
    final soundOptions = device.soundQualityOptions;

    return PageScroll(
      children: [
        Panel(
          glass: true,
          child: DeviceHeading(
            title: connection.deviceName ?? device.model ?? '当前耳机',
            status: connection.label,
            connected: connection.isReady,
          ),
        ),
        const SectionHeader('电量'),
        Panel(
          child: Wrap(
            spacing: 12,
            runSpacing: 10,
            alignment: WrapAlignment.spaceBetween,
            children: [
              _BatteryValue(label: '左耳', value: device.batteryLeft),
              _BatteryValue(label: '右耳', value: device.batteryRight),
              _BatteryValue(label: '充电盒', value: device.batteryCase),
              if (device.batteryGlobal != null)
                _BatteryValue(label: '整体', value: device.batteryGlobal),
            ],
          ),
        ),
        const SectionHeader('降噪与通透'),
        Panel(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              if (ancModes.isEmpty)
                Text(
                  device.ancMode == null ? '暂无可用的降噪模式选项' : readableMode(device.ancMode!),
                  style: context.listSubtitleStyle,
                )
              else
                AdaptiveSegmentedControl<String>(
                  segments: ancModes.map((value) => (value, readableMode(value))).toList(),
                  value: device.ancMode,
                  onChanged: (value) => _run(appState.bridge.setAncMode(value)),
                ),
              if (device.ancLevelOptions.isNotEmpty) ...[
                const SizedBox(height: 16),
                Text('强度', style: AppTextStyle.subheadline.of(context, emphasized: true)),
                const SizedBox(height: 8),
                AdaptiveSegmentedControl<String>(
                  segments: device.ancLevelOptions
                      .map((value) => (value, readableLevel(value)))
                      .toList(),
                  value: device.ancLevel,
                  onChanged: (value) => _run(appState.bridge.setAncLevel(value)),
                ),
              ],
            ],
          ),
        ),
        const SectionHeader('音频'),
        if (soundOptions.isNotEmpty)
          Panel(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text('音质偏好', style: AppTextStyle.subheadline.of(context, emphasized: true)),
                const SizedBox(height: 8),
                AdaptiveSegmentedControl<String>(
                  segments: soundOptions
                      .map((value) => (value, readableSoundQuality(value)))
                      .toList(),
                  value: device.soundQuality,
                  onChanged: (value) => _run(appState.bridge.setSoundQuality(value)),
                ),
              ],
            ),
          ),
        const SizedBox(height: 8),
        ActionRow(
          title: '摘下自动暂停',
          subtitle: '检测到离耳后暂停播放',
          trailing: Switch(
            value: device.autoPause ?? false,
            onChanged: device.autoPause == null
                ? null
                : (value) => _run(appState.bridge.setAutoPause(value)),
            semanticLabel: '摘下自动暂停',
          ),
        ),
        const SizedBox(height: 8),
        ActionRow(
          title: '低延迟模式',
          subtitle: '减少游戏和视频中的音画延迟',
          trailing: Switch(
            value: device.lowLatency ?? false,
            onChanged: device.lowLatency == null
                ? null
                : (value) => _run(appState.bridge.setLowLatency(value)),
            semanticLabel: '低延迟模式',
          ),
        ),
        const SectionHeader('双设备连接'),
        ActionRow(
          title: '启用双设备连接',
          subtitle: '在两个已配对设备之间保持连接',
          trailing: Switch(
            value: device.dualConnectEnabled ?? false,
            onChanged: device.dualConnectEnabled == null
                ? null
                : (value) => _run(appState.bridge.setDualConnect(value)),
            semanticLabel: '启用双设备连接',
          ),
        ),
        ...device.dualConnectDevices.map(
          (dual) => Padding(
            padding: const EdgeInsets.only(top: 8),
            child: ActionRow(
              title: dual.name,
              subtitle: dual.playing ? '播放中' : dual.address,
              leading: Text(dual.preferred ? '★' : '☆'),
              trailing: Switch(
                value: dual.autoConnect ?? false,
                onChanged: (value) => _run(
                  appState.bridge.setDualDeviceOption(dual.address, 'auto_connect', value),
                ),
                semanticLabel: '自动连接 ${dual.name}',
              ),
            ),
          ),
        ),
        const SectionHeader('手势与设备信息'),
        ActionRow(
          title: '手势设置',
          subtitle: '查看当前耳机的触控动作',
          trailing: const GlyphIcon(Glyphs.chevronForward, size: 18),
          onPressed: () => Navigator.of(context).push(
            CardPageRoute<void>(builder: (_) => GesturePage(appState: appState)),
          ),
        ),
        const SizedBox(height: 8),
        Panel(
          child: Column(
            children: [
              InfoRow(label: '型号', value: device.model),
              InfoRow(label: '固件版本', value: device.firmwareVersion),
              InfoRow(label: '佩戴状态', value: device.inEar == null ? null : (device.inEar! ? '已佩戴' : '未佩戴')),
            ],
          ),
        ),
      ],
    );
  }
}

class _BatteryValue extends StatelessWidget {
  const _BatteryValue({required this.label, required this.value});

  final String label;
  final int? value;

  @override
  Widget build(BuildContext context) {
    return Column(
      children: [
        Text(percent(value), style: AppTextStyle.title3.of(context, emphasized: true)),
        const SizedBox(height: 4),
        Text(
          label,
          style: AppTextStyle.caption1.of(context).copyWith(
                color: context.colorScheme.onSurfaceVariant,
              ),
        ),
      ],
    );
  }
}

class InfoRow extends StatelessWidget {
  const InfoRow({super.key, required this.label, required this.value});

  final String label;
  final String? value;

  @override
  Widget build(BuildContext context) {
    return ListRow(
      padding: EdgeInsets.zero,
      title: Text(label),
      subtitle: Text(value ?? '未读取'),
    );
  }
}
