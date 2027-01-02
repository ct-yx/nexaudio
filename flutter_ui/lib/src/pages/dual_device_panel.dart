import 'dart:math' as math;

import 'package:flutter/widgets.dart';
import 'package:prism_ui/prism_ui.dart';

import '../app_state.dart';
import '../widgets/ui.dart';

class DualDevicePanel extends StatelessWidget {
  const DualDevicePanel({super.key, required this.appState, this.showHistory = false});

  final AppState appState;
  final bool showHistory;

  @override
  Widget build(BuildContext context) {
    final snapshot = appState.snapshot;
    final device = snapshot.device;
    final enabled = device.dualConnectEnabled == true;
    final busy = appState.dualPendingAddress != null;
    final byAddress = {
      for (final row in device.dualConnectDevices)
        if (row.address.isNotEmpty) row.address: row,
    };
    final rows = byAddress.values.toList()
      ..sort((a, b) {
        if (a.preferred != b.preferred) return a.preferred ? -1 : 1;
        final byName = _name(a).compareTo(_name(b));
        return byName != 0 ? byName : a.address.compareTo(b.address);
      });
    final nameCounts = <String, int>{};
    for (final row in rows) {
      final name = _name(row);
      nameCounts.update(name, (count) => count + 1, ifAbsent: () => 1);
    }
    String label(DualDeviceSnapshot row) => nameCounts[_name(row)]! > 1
        ? '${_name(row)} · ${_shortId(row.address)}'
        : _name(row);

    final active = rows.where((row) => row.connected || row.playing).toList();
    final host = active.where((row) => row.address == snapshot.controlPhoneAddress).firstOrNull;
    final first = host ?? active.firstOrNull;
    final second = active.where((row) => row.address != first?.address).firstOrNull;
    final paired = rows.where((row) => !row.connected && !row.playing).toList();
    final canReplace = enabled && !busy && active.length <= 2 &&
        host != null && snapshot.connection.isReady;
    Future<void> mark(DualDeviceSnapshot row) async {
      final attemptId = snapshot.connection.attemptId;
      if (attemptId != null) await appState.run(appState.bridge.markControlPhone(row.address, attemptId));
    }

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (!showHistory)
          ActionRow(
            title: '启用双设备连接',
            subtitle: '在两个已配对设备之间保持连接',
            trailing: Switch(
              value: enabled,
              onChanged: device.dualConnectEnabled == null || busy
                  ? null
                  : (value) => appState.run(appState.bridge.setDualConnect(value)),
              semanticLabel: '启用双设备连接',
            ),
          ),
        if (enabled && rows.isNotEmpty) ...[
          if (!showHistory) const SizedBox(height: 8),
          Panel(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                LayoutBuilder(
                  builder: (context, constraints) {
                    final diameter = (constraints.maxWidth / 2).clamp(32.0, 108.0).toDouble();
                    return Row(
                      mainAxisAlignment: MainAxisAlignment.center,
                      children: [
                        if (first != null)
                          _activeBubble(first, label(first), diameter, first == host, busy, mark)
                        else
                          _Bubble(label: '等待连接', diameter: diameter),
                        Transform.translate(
                          offset: const Offset(-4, 0),
                          child: DragTarget<String>(
                            onWillAcceptWithDetails: (details) =>
                                showHistory && canReplace && paired.any((row) => row.address == details.data),
                            onAcceptWithDetails: (details) => appState.replaceSecondaryDevice(details.data),
                            builder: (context, candidates, _) {
                              final hovering = candidates.isNotEmpty && !context.disableAnimations;
                              return AnimatedSlide(
                                duration: context.motionDuration(const Duration(milliseconds: 180)),
                                curve: Curves.easeOutBack,
                                offset: Offset(hovering ? 0.08 : 0, 0),
                                child: AnimatedSwitcher(
                                  duration: context.motionDuration(const Duration(milliseconds: 220)),
                                  transitionBuilder: (child, animation) => ScaleTransition(
                                    scale: animation.drive(CurveTween(curve: Curves.easeOutBack))
                                        .drive(Tween<double>(begin: 0.93, end: 1)),
                                    child: FadeTransition(opacity: animation, child: child),
                                  ),
                                  child: KeyedSubtree(
                                    key: ValueKey(second?.address),
                                    child: second == null
                                        ? _Bubble(label: '空闲槽位', diameter: diameter, highlighted: hovering)
                                        : _activeBubble(second, label(second), diameter, false, busy, mark,
                                            highlighted: hovering),
                                  ),
                                ),
                              );
                            },
                          ),
                        ),
                      ],
                    );
                  },
                ),
                const SizedBox(height: 8),
                Text(
                  busy
                      ? '等待耳机确认连接'
                      : appState.dualMessage ??
                          (showHistory
                              ? host == null
                                  ? _identificationHint(snapshot.localBluetoothName)
                                  : '长按下方设备拖到右侧气泡，也可点选设备。'
                              : '在管理页替换另一个连接设备。'),
                  textAlign: TextAlign.center,
                  style: context.listSubtitleStyle,
                ),
                if (showHistory && paired.isNotEmpty) ...[
                  const SizedBox(height: 14),
                  Wrap(
                    alignment: WrapAlignment.center,
                    spacing: 6,
                    runSpacing: 6,
                    children: [
                      for (final row in paired) _pairedBubble(context, row, label(row), canReplace),
                    ],
                  ),
                ],
                if (!showHistory) ...[
                  const SizedBox(height: 8),
                  TextButton(
                    onPressed: () => Navigator.of(context).push<void>(
                      CardPageRoute<void>(builder: (_) => _detailsPage()),
                    ),
                    child: Text('管理设备（${rows.length}）'),
                  ),
                ],
              ],
            ),
          ),
        ] else if (showHistory)
          Panel(child: Text(enabled ? '尚未读取到配对设备。' : '双设备连接当前未开启。')),
      ],
    );
  }

  Widget _activeBubble(
    DualDeviceSnapshot row, String label, double diameter, bool protected, bool busy,
    Future<void> Function(DualDeviceSnapshot) mark, {bool highlighted = false}
  ) {
    Widget bubble(VoidCallback? onPressed) => _Bubble(
      diameter: diameter,
      label: label,
      detail: protected ? '本机' : row.playing ? '播放中' : '已连接',
      active: true,
      highlighted: highlighted,
      onPressed: onPressed,
    );
    if (!showHistory || busy) return bubble(null);
    return PopupAnchor(
      bare: true,
      targetBuilder: (open) => bubble(open),
      popupBuilder: (_) => PopupMenu(items: [
        if (!protected)
          PopupMenuItem(label: '这是本机，保留连接', onPressed: () => mark(row)),
        if (!row.preferred)
          PopupMenuItem(
            label: '设为优先设备',
            onPressed: () => appState.run(appState.bridge.setPreferredDevice(row.address)),
          ),
        if (row.autoConnect case final auto?)
          PopupMenuItem(
            label: auto ? '关闭自动连接' : '启用自动连接',
            onPressed: () => appState.run(appState.bridge.setDualDeviceOption(row.address, 'auto_connect', !auto)),
          ),
        if (protected && row.preferred && row.autoConnect == null)
          const PopupMenuItem(label: '本机连接会保留'),
      ]),
    );
  }

  Widget _pairedBubble(BuildContext context, DualDeviceSnapshot row, String label, bool canReplace) {
    const diameter = 70.0;
    final pending = row.address == appState.dualPendingAddress;
    final bubble = _Bubble(
      key: ValueKey(row.address),
      diameter: diameter,
      label: label,
      detail: pending ? '等待确认' : row.preferred ? '优先' : null,
      highlighted: pending,
      onPressed: canReplace ? () => appState.replaceSecondaryDevice(row.address) : null,
    );
    if (!canReplace) return bubble;
    return LongPressDraggable<String>(
      data: row.address,
      feedback: _Bubble(diameter: diameter, label: label, highlighted: true),
      childWhenDragging: Opacity(opacity: 0.35, child: bubble),
      child: bubble,
    );
  }

  Widget _detailsPage() => NexAudioScaffold(
    bar: PrismAppBar(
      leading: Builder(
        builder: (context) => IconButton(
          tooltip: '返回',
          onPressed: () => Navigator.of(context).pop(),
          icon: const GlyphIcon(Glyphs.arrowBack),
        ),
      ),
      title: const Text('双设备管理'),
    ),
    body: AnimatedBuilder(
      animation: appState,
      builder: (_, _) => PageScroll(
        children: [DualDevicePanel(appState: appState, showHistory: true)],
      ),
    ),
  );

  String _identificationHint(String? localName) => localName == null
      ? '点已连接气泡，先标记运行 NexAudio 的这台手机。'
      : '本机蓝牙名称为「$localName」。点对应气泡标记本机。';

  String _name(DualDeviceSnapshot row) {
    final name = row.name.trim();
    final looksLikeAddress = name.replaceAll(':', '').toLowerCase() ==
        row.address.replaceAll(':', '').toLowerCase();
    return name.isEmpty || name == '*' || looksLikeAddress ? '未命名设备' : name;
  }

  String _shortId(String address) =>
      address.substring(math.max(0, address.length - 4)).toUpperCase();
}

class _Bubble extends StatelessWidget {
  const _Bubble({
    super.key,
    required this.diameter,
    required this.label,
    this.detail,
    this.active = false,
    this.highlighted = false,
    this.onPressed,
  });

  final double diameter;
  final String label;
  final String? detail;
  final bool active;
  final bool highlighted;
  final VoidCallback? onPressed;

  @override
  Widget build(BuildContext context) {
    final scheme = context.colorScheme;
    return Semantics(
      label: detail == null ? label : '$label，$detail',
      child: SizedBox.square(
        dimension: diameter,
        child: PressSurface(
          shape: AppShape.full,
          side: BorderSide(color: scheme.primary.withValues(alpha: highlighted ? 0.9 : 0.32)),
          fill: highlighted || active ? scheme.primaryContainer : scheme.surfaceContainerHigh,
          inert: onPressed == null,
          onPressed: onPressed,
          padding: const EdgeInsets.all(8),
          child: Center(
            child: ExcludeSemantics(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Flexible(
                    child: Text(
                      label,
                      textAlign: TextAlign.center,
                      maxLines: detail == null ? 3 : 2,
                      overflow: TextOverflow.ellipsis,
                      style: AppTextStyle.caption1.of(context, emphasized: active),
                    ),
                  ),
                  if (detail != null && MediaQuery.textScalerOf(context).scale(12) < 22)
                    Text(detail!, maxLines: 1, overflow: TextOverflow.ellipsis, style: AppTextStyle.caption2.of(context)),
                ],
              ),
            ),
          ),
        ),
      ),
    );
  }
}
