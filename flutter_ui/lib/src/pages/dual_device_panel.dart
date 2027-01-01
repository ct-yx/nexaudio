import 'dart:async';

import 'package:flutter/widgets.dart';
import 'package:prism_ui/prism_ui.dart';

import '../app_state.dart';
import '../widgets/ui.dart';

class DualDevicePanel extends StatefulWidget {
  const DualDevicePanel({super.key, required this.appState, this.showHistory = false});

  final AppState appState;
  final bool showHistory;

  @override
  State<DualDevicePanel> createState() => _DualDevicePanelState();
}

class _DualDevicePanelState extends State<DualDevicePanel> {
  String? _pendingAddress;
  String? _message;
  Timer? _timeout;
  bool Function(DeviceSnapshot)? _matches;

  AppState get _appState => widget.appState;

  @override
  void dispose() {
    _timeout?.cancel();
    _appState.removeListener(_checkReadback);
    super.dispose();
  }

  void _finish(String? message) {
    _timeout?.cancel();
    _appState.removeListener(_checkReadback);
    _matches = null;
    setState(() {
      _pendingAddress = null;
      _message = message;
    });
  }

  void _checkReadback() {
    if (_matches?.call(_appState.snapshot.device) == true) _finish(null);
  }

  Future<void> _write(
    DualDeviceSnapshot device,
    String option,
    bool enable,
  ) async {
    if (_pendingAddress != null) return;
    final attemptId = _appState.snapshot.connection.attemptId;
    _matches = (snapshot) {
      if (_appState.snapshot.connection.attemptId != attemptId) return false;
      for (final row in snapshot.dualConnectDevices) {
        if (row.address != device.address) continue;
        return switch (option) {
          'connected' => (row.connected || row.playing) == enable,
          'preferred' => row.preferred || snapshot.preferredDevice == row.address,
          'auto_connect' => row.autoConnect == enable,
          _ => false,
        };
      }
      return false;
    };
    setState(() {
      _pendingAddress = device.address;
      _message = null;
    });
    _appState.addListener(_checkReadback);
    _timeout = Timer(const Duration(seconds: 5), () {
      _finish('耳机未确认这次操作，请重试。');
    });
    try {
      if (option == 'preferred') {
        await _appState.bridge.setPreferredDevice(device.address);
      } else {
        await _appState.bridge.setDualDeviceOption(device.address, option, enable);
      }
      if (mounted) _checkReadback();
    } catch (_) {
      if (mounted && _pendingAddress == device.address) _finish('操作未完成，请重试。');
    }
  }

  @override
  Widget build(BuildContext context) {
    final device = _appState.snapshot.device;
    final enabled = device.dualConnectEnabled == true;
    final byAddress = {
      for (final row in device.dualConnectDevices)
        if (row.address.isNotEmpty) row.address: row,
    };
    int rank(DualDeviceSnapshot row) =>
        row.playing ? 0 : row.connected ? 1 : row.preferred ? 2 : 3;
    final rows = byAddress.values.toList()
      ..sort((a, b) {
        final status = rank(a).compareTo(rank(b));
        if (status != 0) return status;
        final name = _name(a).compareTo(_name(b));
        return name != 0 ? name : a.address.compareTo(b.address);
      });
    final nameCounts = <String, int>{};
    for (final row in rows) {
      final name = _name(row);
      nameCounts.update(name, (count) => count + 1, ifAbsent: () => 1);
    }
    const previewCount = 4;
    final shown = widget.showHistory ? rows : rows.take(previewCount);

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        if (!widget.showHistory)
          ActionRow(
            title: '启用双设备连接',
            subtitle: '在两个已配对设备之间保持连接',
            trailing: Switch(
              value: enabled,
              onChanged: device.dualConnectEnabled == null
                  ? null
                  : (value) => _appState.run(_appState.bridge.setDualConnect(value)),
              semanticLabel: '启用双设备连接',
            ),
          ),
        if (enabled && rows.isNotEmpty) ...[
          if (!widget.showHistory) const SizedBox(height: 8),
          Panel(
            glass: !widget.showHistory,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Wrap(
                  spacing: 8,
                  runSpacing: 8,
                  children: [
                    for (final row in shown)
                      _bubble(
                        context,
                        row,
                        nameCounts[_name(row)]! > 1
                            ? '${_name(row)} · ${_shortId(row.address)}'
                            : _name(row),
                      ),
                  ],
                ),
                if (_message case final message?) ...[
                  const SizedBox(height: 8),
                  Text(message, style: context.listSubtitleStyle),
                ],
                if (!widget.showHistory) ...[
                  const SizedBox(height: 8),
                  TextButton(
                    onPressed: _pendingAddress == null
                        ? () => Navigator.of(context).push<void>(
                              CardPageRoute<void>(builder: (_) => _detailsPage()),
                            )
                        : null,
                    child: Text(
                      rows.length > previewCount
                          ? '管理设备（${rows.length}）'
                          : '管理设备',
                    ),
                  ),
                ],
              ],
            ),
          ),
        ] else if (enabled && widget.showHistory)
          const Panel(child: Text('尚未读取到配对设备。')),
      ],
    );
  }

  Widget _bubble(BuildContext context, DualDeviceSnapshot row, String label) {
    final scheme = context.colorScheme;
    final active = row.connected || row.playing;
    final pending = row.address == _pendingAddress;
    final status = [
      if (pending) '等待确认' else if (row.playing) '播放中' else if (active) '已连接' else '已配对',
      if (row.preferred) '优先',
    ].join(' · ');
    Widget chip(VoidCallback? onPressed) => PressSurface(
      selected: active,
      shape: AppShape.all(AppCorner.lg),
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
      minimum: const BoxConstraints(minHeight: 48),
      fill: active ? scheme.primaryContainer : scheme.surfaceContainer,
      onPressed: onPressed,
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(label, style: AppTextStyle.subheadline.of(context, emphasized: active)),
          Text(status, style: context.listSubtitleStyle),
        ],
      ),
    );
    if (_pendingAddress != null) return KeyedSubtree(key: ValueKey(row.address), child: chip(null));
    if (!widget.showHistory) {
      return KeyedSubtree(
        key: ValueKey(row.address),
        child: chip(() => _write(row, 'connected', !active)),
      );
    }
    return PopupAnchor(
      key: ValueKey(row.address),
      bare: true,
      targetBuilder: (context, open) => chip(open),
      popupBuilder: (context) => PopupMenu(items: [
        PopupMenuItem(
          label: active ? '断开连接' : '连接设备',
          onPressed: () => _write(row, 'connected', !active),
        ),
        if (!row.preferred)
          PopupMenuItem(
            label: '设为优先设备',
            onPressed: () => _write(row, 'preferred', true),
          ),
        if (row.autoConnect case final autoConnect?)
          PopupMenuItem(
            label: autoConnect ? '关闭自动连接' : '启用自动连接',
            onPressed: () => _write(row, 'auto_connect', !autoConnect),
          ),
      ]),
    );
  }

  Widget _detailsPage() => PrismScaffold(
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
      animation: _appState,
      builder: (context, _) => PageScroll(
        children: [DualDevicePanel(appState: _appState, showHistory: true)],
      ),
    ),
  );

  String _name(DualDeviceSnapshot row) {
    final name = row.name.trim();
    final rawAddress = row.address.replaceAll(':', '').toLowerCase();
    final looksLikeAddress = name.replaceAll(':', '').toLowerCase() == rawAddress;
    return name.isEmpty || name == '*' || looksLikeAddress ? '未命名设备' : name;
  }

  String _shortId(String address) =>
      address.length <= 4 ? address : address.substring(address.length - 4).toUpperCase();
}
