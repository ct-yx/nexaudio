import 'package:flutter/widgets.dart';
import 'package:prism_ui/prism_ui.dart';

import '../app_state.dart';
import '../widgets/ui.dart';
import 'dual_device_panel.dart';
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
    final hasComponentBattery = device.supports('BATTERY_COMPONENTS') ||
        [device.batteryLeft, device.batteryRight, device.batteryCase].any((value) => value != null);

    return PageScroll(
      children: [
        Panel(
          glass: true,
          child: DeviceHeading(
            title: connection.deviceName ?? device.model ?? '当前耳机',
            status: connection.isReady ? '已连接' : connection.label,
            detail: connection.isReady && connection.stage == 'degraded' ? connection.label : null,
            connected: connection.isReady,
            connecting: connection.isConnecting,
          ),
        ),
        if (device.supports('BATTERY') ||
            [device.batteryLeft, device.batteryRight, device.batteryCase, device.batteryGlobal].any((value) => value != null)) ...[
          const SectionHeader('电量'),
          Panel(
            glass: true,
            child: Wrap(
              spacing: 18,
              runSpacing: 14,
              children: [
                if (hasComponentBattery) ...[
                  _BatteryValue(label: '左耳', value: device.batteryLeft, glyph: _leftBud),
                  _BatteryValue(label: '右耳', value: device.batteryRight, glyph: _rightBud),
                  _BatteryValue(label: '充电盒', value: device.batteryCase, glyph: _batteryCase),
                ],
                if (!hasComponentBattery || device.batteryGlobal != null)
                  _BatteryValue(label: '整体', value: device.batteryGlobal),
              ],
            ),
          ),
        ],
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
        if (device.supports('DUAL_CONNECT') || device.dualConnectEnabled != null) ...[
          const SectionHeader('双设备连接'),
          DualDevicePanel(appState: appState),
        ],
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
              if (device.supports('WEAR_DETECTION') || device.inEar != null)
                InfoRow(label: '佩戴状态', value: _wearingLabel(device)),
            ],
          ),
        ),
      ],
    );
  }
}

String? _wearingLabel(DeviceSnapshot device) => switch (
      (device.inEarLeft, device.inEarRight, device.inEar)
    ) {
      (true, true, _) => '双耳已佩戴',
      (true, _, _) => '左耳已佩戴',
      (_, true, _) => '右耳已佩戴',
      (_, _, true) => '已佩戴',
      (_, _, false) => '未佩戴',
      _ => null,
    };

const _leftBud = Glyph([
  GlyphPath('M4 7.5 C4 5 6 3 9 3 H12 C15 3 17 5 17 8 C17 10 16 12 14 12 '
      'V19 C14 20.1 13.1 21 12 21 H11 C9.9 21 9 20.1 9 19 V12 C6 12 4 10 4 7.5 Z M7.5 6.5 H10'),
]);
const _rightBud = Glyph([
  GlyphPath('M20 7.5 C20 5 18 3 15 3 H12 C9 3 7 5 7 8 C7 10 8 12 10 12 '
      'V19 C10 20.1 10.9 21 12 21 H13 C14.1 21 15 20.1 15 19 V12 C18 12 20 10 20 7.5 Z M14 6.5 H16.5'),
]);
const _batteryCase = Glyph([
  GlyphPath('M3 10 Q3 5 8 5 H16 Q21 5 21 10 V15 Q21 20 16 20 H8 Q3 20 3 15 Z M3 11 H21 M11 15.5 H13'),
]);

class _BatteryValue extends StatelessWidget {
  const _BatteryValue({required this.label, required this.value, this.glyph});

  final String label;
  final int? value;
  final Glyph? glyph;

  @override
  Widget build(BuildContext context) {
    return Column(
      children: [
        ExcludeSemantics(
          child: glyph == null
              ? const EarbudIcon(size: 28)
              : GlyphIcon(glyph!, size: 28, color: context.colorScheme.primary),
        ),
        const SizedBox(height: 6),
        Text(
          value == null ? '待同步' : percent(value),
          style: value == null
              ? context.listSubtitleStyle
              : AppTextStyle.title3.of(context, emphasized: true),
        ),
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
