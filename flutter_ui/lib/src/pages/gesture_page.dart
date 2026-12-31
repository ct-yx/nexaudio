import 'package:flutter/widgets.dart';
import 'package:prism_ui/prism_ui.dart';

import '../app_state.dart';
import '../widgets/ui.dart';

class GesturePage extends StatelessWidget {
  const GesturePage({super.key, required this.appState});

  final AppState appState;

  @override
  Widget build(BuildContext context) {
    return AnimatedBuilder(
      animation: appState,
      builder: (context, _) {
        final device = appState.snapshot.device;
        final gestures = [
          (
            '左耳双击',
            'double_tap_left',
            device.doubleTapLeft,
            device.gestureOptions,
          ),
          (
            '右耳双击',
            'double_tap_right',
            device.doubleTapRight,
            device.gestureOptions,
          ),
          (
            '左耳三击',
            'triple_tap_left',
            device.tripleTapLeft,
            device.tripleTapOptions,
          ),
          (
            '右耳三击',
            'triple_tap_right',
            device.tripleTapRight,
            device.tripleTapOptions,
          ),
          ('滑动', 'swipe_gesture', device.swipeGesture, device.swipeGestureOptions),
          ('长按', 'long_tap', device.longTap, device.longTapOptions),
        ].where((gesture) => gesture.$3 != null || gesture.$4.isNotEmpty).toList();

        return PrismScaffold(
          bar: PrismAppBar(
            leading: IconButton(
              tooltip: '返回',
              onPressed: () => Navigator.of(context).pop(),
              icon: const GlyphIcon(Glyphs.arrowBack),
            ),
            title: const Text('手势设置'),
          ),
          body: PageScroll(
            children: [
              if (gestures.isEmpty)
                const Panel(child: Text('还没有读取到当前耳机的手势设置。')),
              for (final (title, target, value, options) in gestures) ...[
                SectionHeader(title),
                _GestureOptions(
                  value: value,
                  options: options,
                  onChanged: (action) => appState.run(
                    appState.bridge.setGesture(target, action),
                  ),
                ),
              ],
            ],
          ),
        );
      },
    );
  }
}

class _GestureOptions extends StatelessWidget {
  const _GestureOptions({
    required this.value,
    required this.options,
    required this.onChanged,
  });

  final String? value;
  final List<String> options;
  final ValueChanged<String> onChanged;

  @override
  Widget build(BuildContext context) {
    final choices = [
      for (final action in options)
        if (_gestureLabel(action) case final String label) (action, label),
    ];
    return Panel(
      child: choices.isEmpty
          ? Text(_gestureLabel(value) ?? '动作未读取')
          : AdaptiveSegmentedControl<String>(
              segments: choices,
              value: value,
              onChanged: onChanged,
            ),
    );
  }
}

String? _gestureLabel(String? value) => switch (value) {
      'tap_action_pause' => '播放 / 暂停',
      'tap_action_next' => '下一曲',
      'tap_action_prev' => '上一曲',
      'tap_action_assistant' => '语音助手',
      'tap_action_answer' => '接听来电',
      'tap_action_change_volume' => '调节音量',
      'tap_action_vol_up' => '提高音量',
      'tap_action_vol_down' => '降低音量',
      'tap_action_switch_anc' => '切换降噪模式',
      'tap_action_switch_device' => '切换设备',
      'tap_action_off' || 'noise_control_disabled' => '关闭',
      'noise_control_off_on' => '关闭 / 降噪',
      'noise_control_off_on_aw' => '关闭 / 降噪 / 透传',
      'noise_control_on_aw' => '降噪 / 透传',
      'noise_control_off_aw' => '关闭 / 透传',
      'noise_control_off_an' => '其他降噪组合',
      _ => null,
    };
