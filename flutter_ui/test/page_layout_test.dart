import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:nexaudio_ui/src/app_shell.dart';
import 'package:nexaudio_ui/src/app_state.dart';
import 'package:nexaudio_ui/src/native_bridge.dart';
import 'package:nexaudio_ui/src/pages/gesture_page.dart';
import 'package:nexaudio_ui/src/pages/settings_page.dart';
import 'package:nexaudio_ui/src/prism_localizations.dart';
import 'package:nexaudio_ui/src/widgets/ui.dart';
import 'package:prism_ui/prism_ui.dart';

void main() {
  testWidgets('settings options stay visible and tappable at large text sizes', (tester) async {
    final bridge = _TestBridge();
    final state = _TestAppState(bridge);
    await _pumpPage(tester, PrismScaffold(
      bar: const PrismAppBar(title: Text('设置')),
      body: SettingsPage(appState: state),
    ));

    for (final label in ['跟随系统', '浅色', '深色', '简体中文', 'English', '繁體中文']) {
      final text = find.text(label);
      expect(text.hitTestable(), findsOneWidget, reason: label);
      final target = find.ancestor(of: text, matching: find.byType(PressSurface)).first;
      expect(tester.getSize(target).height, greaterThanOrEqualTo(44));
    }
    await tester.tap(find.text('繁體中文'));
    await tester.pumpAndSettle();
    expect(bridge.calls, ['locale:zh-TW']);
    expect(tester.takeException(), isNull);
  });

  testWidgets('a segment drag writes only the final slot', (tester) async {
    final selected = <String>[];
    await _pumpPage(tester, PrismScaffold(
      bar: const PrismAppBar(title: Text('设置')),
      body: PageScroll(children: [
        AdaptiveSegmentedControl<String>(
          segments: const [('auto', '自动'), ('light', '浅色'), ('dark', '深色')],
          value: 'auto',
          onChanged: selected.add,
        ),
      ]),
    ), textScale: 1);
    final start = tester.getCenter(find.text('自动'));
    final end = tester.getCenter(find.text('深色'));
    final drag = await tester.startGesture(start);
    await drag.moveTo(tester.getCenter(find.text('浅色')));
    await tester.pump();
    expect(selected, isEmpty);
    await drag.moveTo(end);
    await drag.up();
    await tester.pumpAndSettle();
    expect(selected, ['dark']);
  });

  test('initial sync is independent of later handler refreshes', () {
    ConnectionSnapshot parse(String stage, bool finished) => ConnectionSnapshot.fromMap({
      'stage': stage,
      'initial_sync_finished': finished,
      'pending_handlers': ['battery'],
    });
    expect(parse('degraded', false).label, '连接中');
    expect(parse('initializingdeferred', false).isReady, isFalse);
    expect(parse('ready', true).label, '已连接');
    expect(parse('ready', true).isConnecting, isFalse);
    expect(parse('degraded', true).isReady, isTrue);
  });

  test('multipoint replacement waits for readback and keeps the control phone', () async {
    final bridge = _TestBridge();
    final state = _TestAppState(bridge);
    addTearDown(state.dispose);

    state.setDualDevices(connected: {'phone', 'old'});
    await state.replaceSecondaryDevice('new');
    expect(bridge.calls, isEmpty);

    state.setDualDevices(connected: {'phone', 'old'}, controlPhone: 'phone');
    final replacing = state.replaceSecondaryDevice('new');
    await Future<void>.delayed(Duration.zero);
    expect(bridge.calls, ['connected:old:false:attempt-1']);
    expect(state.dualPendingAddress, 'new');

    state.setDualDevices(connected: {'phone'}, controlPhone: 'phone');
    await Future<void>.delayed(Duration.zero);
    expect(bridge.calls, [
      'connected:old:false:attempt-1',
      'connected:new:true:attempt-1',
    ]);
    expect(state.dualPendingAddress, 'new');

    state.setDualDevices(connected: {'phone', 'new'}, controlPhone: 'phone');
    await replacing;
    expect(state.dualPendingAddress, isNull);
    expect(state.dualMessage, isNull);
  });

  testWidgets('settings can scroll the last action clear of the bottom dock', (tester) async {
    final state = _TestAppState(_TestBridge());
    await _pumpPage(tester, AppShell(appState: state), textScale: 1.6);
    final dock = find.byType(NavigationDock);
    tester.widget<NavigationDock>(dock).onSelected(3);
    await tester.pumpAndSettle();

    final list = find.byType(ListView);
    expect(tester.getTopLeft(list).dy,
        greaterThanOrEqualTo(tester.getBottomLeft(find.byType(PrismAppBar)).dy));
    expect(tester.getBottomLeft(list).dy, greaterThan(tester.getTopLeft(dock).dy));
    final legal = find.text('法律与隐私');
    final scrollable = find.descendant(of: list, matching: find.byType(Scrollable));
    await tester.scrollUntilVisible(legal, 300, scrollable: scrollable);
    final position = tester.state<ScrollableState>(scrollable).position;
    position.jumpTo(position.maxScrollExtent);
    await tester.pumpAndSettle();
    expect(tester.getBottomLeft(legal).dy, lessThan(tester.getTopLeft(dock).dy));
    expect(legal.hitTestable(), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('permission guidance waits for an action and keeps notifications optional', (tester) async {
    final bridge = _TestBridge();
    final state = _TestAppState(bridge)..setPermissions(discoveryGranted: false);
    await _pumpPage(tester, AppShell(appState: state), textScale: 1.6);

    expect(bridge.calls, isEmpty);
    await tester.tap(find.text('设置蓝牙权限'));
    await tester.pumpAndSettle();
    expect(find.text('稍后设置'), findsOneWidget);
    await tester.tap(find.text('授权附近设备'));
    await tester.pumpAndSettle();
    expect(bridge.calls, ['discovery']);

    state.setPermissions(discoveryGranted: true);
    await tester.pumpAndSettle();
    expect(find.text('已开启'), findsOneWidget);
    expect(find.text('授权附近设备'), findsNothing);
    expect(find.text('开启连接通知'), findsOneWidget);
    await tester.tap(find.text('打开系统应用设置'));
    await tester.pumpAndSettle();
    expect(bridge.calls, ['discovery', 'system settings']);
    expect(tester.takeException(), isNull);
  });

  testWidgets('gesture choices are limited to the options for that gesture', (tester) async {
    final bridge = _TestBridge();
    final state = _TestAppState(bridge)
      ..snapshot = NativeSnapshot.fromMap({
        'device': {
          'gesture_options': ['tap_action_next'],
          'swipe_gesture': 'tap_action_off',
          'swipe_gesture_options': ['tap_action_off', 'tap_action_change_volume'],
          'long_tap_left': 'tap_action_switch_anc',
          'long_tap_options': ['tap_action_off', 'tap_action_switch_anc'],
          'noise_control_left': 'noise_control_off_on',
          'noise_control_options': ['noise_control_off_on', 'noise_control_off_aw'],
        },
      });
    await _pumpPage(tester, GesturePage(appState: state));

    expect(find.text('长按'), findsNothing);
    expect(find.text('右耳长按'), findsNothing);
    expect(find.text('下一曲'), findsNothing);
    await tester.tap(find.text('关闭'));
    await tester.pumpAndSettle();
    expect(find.text('切换降噪模式'), findsOneWidget);
    await tester.tap(find.text('调节音量'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('关闭 / 降噪'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('关闭 / 透传'));
    await tester.pumpAndSettle();
    expect(bridge.calls, [
      'gesture:swipe_gesture:tap_action_change_volume',
      'gesture:noise_control_left:noise_control_off_aw',
    ]);
    expect(tester.takeException(), isNull);
  });
}

Future<void> _pumpPage(WidgetTester tester, Widget home, {double textScale = 2}) async {
  const size = Size(320, 900);
  const safePadding = FakeViewPadding(top: 24, bottom: 48);
  tester.view.devicePixelRatio = 1;
  tester.view.physicalSize = size;
  tester.view.padding = safePadding;
  tester.view.viewPadding = safePadding;
  addTearDown(() {
    tester.view.resetDevicePixelRatio();
    tester.view.resetPhysicalSize();
    tester.view.resetPadding();
    tester.view.resetViewPadding();
  });
  await tester.pumpWidget(PrismApp(
    home: home,
    textScale: textScale,
    localizationsDelegates: const [NexAudioPrismLocalizations.delegate],
    builder: (_, child) => ViewScope(size: size, isMobile: true, child: child!),
  ));
  await tester.pumpAndSettle();
}

class _TestAppState extends AppState {
  _TestAppState(super.bridge);

  void setDualDevices({required Set<String> connected, String? controlPhone}) {
    snapshot = NativeSnapshot.fromMap({
      'connection': {'stage': 'ready', 'attempt_id': 'attempt-1'},
      'control_phone_address': controlPhone,
      'device': {
        'dual_connect_devices': [
          for (final address in ['phone', 'old', 'new'])
            {'address': address, 'connected': connected.contains(address)},
        ],
      },
    });
    notifyListeners();
  }

  void setPermissions({required bool discoveryGranted}) {
    snapshot = NativeSnapshot.fromMap({
      'permissions': {
        'can_scan': discoveryGranted,
        'can_connect': discoveryGranted,
        'uses_nearby_devices': true,
        'notifications_enabled': false,
      },
    });
    notifyListeners();
  }
}

class _TestBridge extends NativeBridge {
  final calls = <String>[];

  @override
  Future<void> setLocale(String value) async => calls.add('locale:$value');

  @override
  Future<void> requestDiscoveryPermissions() async => calls.add('discovery');

  @override
  Future<void> openPermissionSettings() async => calls.add('system settings');

  @override
  Future<void> setGesture(String target, String value) async => calls.add('gesture:$target:$value');

  @override
  Future<void> setDualDeviceOption(
    String address,
    String option,
    bool enabled, {
    String? attemptId,
  }) async => calls.add('$option:$address:$enabled:$attemptId');
}
