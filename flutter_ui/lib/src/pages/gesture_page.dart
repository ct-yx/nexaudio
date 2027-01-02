import 'package:flutter/widgets.dart';
import 'package:prism_ui/prism_ui.dart';

import '../app_state.dart';
import '../widgets/ui.dart';

class GesturePage extends StatefulWidget {
  const GesturePage({super.key, required this.appState});

  final AppState appState;

  @override
  State<GesturePage> createState() => _GesturePageState();
}

class _GesturePageState extends State<GesturePage> {
  String? _pending;
  String? _error;

  Future<void> _apply(String target, String selected) async {
    if (_pending != null) return;
    setState(() {
      _pending = target;
      _error = null;
    });
    await widget.appState.run(widget.appState.bridge.setGesture(target, selected));
    if (!mounted) return;
    setState(() {
      _pending = null;
      if (widget.appState.lastError != null) _error = target;
    });
  }

  @override
  Widget build(BuildContext context) {
    final appState = widget.appState;
    return AnimatedBuilder(
      animation: appState,
      builder: (context, _) {
        final device = appState.snapshot.device;
        final rows = [
          ('左耳双击', 'double_tap_left', device.doubleTapLeft, device.gestureOptions),
          ('右耳双击', 'double_tap_right', device.doubleTapRight, device.gestureOptions),
          ('左耳三击', 'triple_tap_left', device.tripleTapLeft, device.tripleTapOptions),
          ('右耳三击', 'triple_tap_right', device.tripleTapRight, device.tripleTapOptions),
          ('滑动', 'swipe_gesture', device.swipeGesture, device.swipeGestureOptions),
          ('长按', 'long_tap', device.longTap, device.longTapOptions),
          ('左耳长按', 'long_tap_left', device.longTapLeft, device.longTapOptions),
          ('右耳长按', 'long_tap_right', device.longTapRight, device.longTapOptions),
          ('通话时长按', 'long_tap_in_call', device.longTapInCall, device.longTapInCallOptions),
          ('左耳降噪组合', 'noise_control_left', device.noiseControlLeft, device.noiseControlOptions),
          ('右耳降噪组合', 'noise_control_right', device.noiseControlRight, device.noiseControlOptions),
        ];
        return NexAudioScaffold(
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
              if (rows.every((row) => row.$3 == null))
                const Panel(child: Text('还没有读取到当前耳机的手势设置。')),
              for (final (title, target, value, options) in rows)
                if (value != null) ...[
                  Padding(
                    padding: const EdgeInsets.only(bottom: 8),
                    child: _GestureOptions(
                      title: title,
                      value: value,
                      options: options,
                      pending: _pending != null,
                      error: target == _error,
                      updating: target == _pending,
                      onChanged: (action) => _apply(target, action),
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
    required this.title,
    required this.value,
    required this.options,
    required this.pending,
    required this.error,
    required this.updating,
    required this.onChanged,
  });

  final String title;
  final String value;
  final List<String> options;
  final bool pending;
  final bool error;
  final bool updating;
  final ValueChanged<String> onChanged;

  @override
  Widget build(BuildContext context) {
    final choices = [
      for (final action in options.toSet())
        if (action != 'noise_control_off_an')
          if (_gestureLabel(action) case final String label) (action, label),
    ];
    final current = _gestureLabel(value) ?? '耳机自定义动作';
    final subtitle = updating
        ? '$current · 等待耳机确认'
        : error
            ? '$current · 设置未确认，请重试'
            : current;
    if (choices.isEmpty || pending) return ActionRow(title: title, subtitle: subtitle);
    final selector = PopupAnchor(
      key: ValueKey(title),
      bare: true,
      targetBuilder: (open) => PressSurface(
        shape: AppShape.full,
        fill: context.colorScheme.surfaceContainerHighest.withValues(alpha: 0.78),
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 7),
        minimum: const BoxConstraints(minHeight: 44),
        onPressed: open,
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            Flexible(
              child: Text(
                current,
                maxLines: 3,
                overflow: TextOverflow.ellipsis,
                style: AppTextStyle.subheadline.of(context),
              ),
            ),
            const SizedBox(width: 4),
            const Text('▾'),
          ],
        ),
      ),
      popupBuilder: (context) => PopupMenu(
        items: [
          for (final (option, label) in choices)
            PopupMenuItem(
              label: label,
              checked: option == value,
              onPressed: () {
                if (option != value) onChanged(option);
              },
            ),
        ],
      ),
    );
    return Panel(
      child: Row(
        children: [
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(title, style: context.listTitleStyle),
                if (error) Text('设置未确认，请重试', style: context.listSubtitleStyle),
              ],
            ),
          ),
          const SizedBox(width: 10),
          Expanded(
            child: Align(alignment: AlignmentDirectional.centerEnd, child: selector),
          ),
        ],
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
      'noise_control_off_an' => '耳机自定义组合',
      _ => null,
    };
