import 'package:flutter/widgets.dart';
import 'package:prism_ui/prism_ui.dart';

import 'app_state.dart';
import 'pages/device_page.dart';
import 'pages/home_page.dart';
import 'pages/listening_page.dart';
import 'pages/permission_guide_page.dart';
import 'pages/scan_page.dart';
import 'pages/settings_page.dart';
import 'widgets/ui.dart';

const _destinations = [
  NavigationDockDestination(glyph: _headphones, label: '设备'),
  NavigationDockDestination(glyph: _sliders, label: '控制'),
  NavigationDockDestination(glyph: _chart, label: '统计'),
  NavigationDockDestination(glyph: _settings, label: '设置'),
];

const _headphones = Glyph([
  GlyphPath('M4.5 14 V11 A7.5 7.5 0 0 1 19.5 11 V14', role: GlyphRole.line),
  GlyphBox(4.5, 12.5, 8.5, 20, 1.8, role: GlyphRole.line),
  GlyphBox(15.5, 12.5, 19.5, 20, 1.8, role: GlyphRole.line),
]);

const _sliders = Glyph([
  GlyphPath(
    'M6 4 V9 M6 13 V20 M12 4 V13 M12 17 V20 M18 4 V6 M18 10 V20',
    role: GlyphRole.line,
  ),
  GlyphCircle(6, 11, 2, role: GlyphRole.line),
  GlyphCircle(12, 15, 2, role: GlyphRole.line),
  GlyphCircle(18, 8, 2, role: GlyphRole.line),
]);

const _chart = Glyph([
  GlyphPath('M5.5 19 V13 M12 19 V9 M18.5 19 V5', role: GlyphRole.line),
]);

const _settings = Glyph([
  GlyphPath(
    'M10 3 H14 L14.8 5.6 L17.2 6.9 L19.8 6.4 L21.8 9.8 L20 12 '
    'L21.8 14.2 L19.8 17.6 L17.2 17.1 L14.8 18.4 L14 21 H10 '
    'L9.2 18.4 L6.8 17.1 L4.2 17.6 L2.2 14.2 L4 12 L2.2 9.8 '
    'L4.2 6.4 L6.8 6.9 L9.2 5.6 Z',
    role: GlyphRole.line,
  ),
  GlyphCircle(12, 12, 3, role: GlyphRole.line),
]);

class AppShell extends StatefulWidget {
  const AppShell({super.key, required this.appState});

  final AppState appState;

  @override
  State<AppShell> createState() => _AppShellState();
}

class _AppShellState extends State<AppShell> {
  var selectedIndex = 0;
  var _direction = 1.0;

  void _select(int index) {
    if (index == selectedIndex) return;
    setState(() {
      _direction = index > selectedIndex ? 1 : -1;
      selectedIndex = index;
    });
  }

  void openScan() {
    Navigator.of(context).push(
      CardPageRoute<void>(
        builder: (_) => ScanPage(appState: widget.appState),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return AnimatedBuilder(
      animation: widget.appState,
      builder: (context, _) {
        // PageScroll leaves room for the system bar separately.
        final dockInset = NavigationDock.insetOf(context) -
            MediaQuery.paddingOf(context).bottom;
        return NexAudioScaffold(
          wallpaperPage: selectedIndex == 0 ? 'home' : selectedIndex == 3 ? 'settings' : null,
          bar: PrismAppBar(title: Text(_destinations[selectedIndex].label)),
          // Only the visible page listens to runtime updates. The previous
          // IndexedStack rebuilt every page on every battery/log event, which
          // made the new UI feel heavier than the native connection layer.
          body: AnimatedSwitcher(
            duration: context.disableAnimations
                ? const Duration(milliseconds: 100)
                : const Duration(milliseconds: 240),
            reverseDuration: const Duration(milliseconds: 105),
            layoutBuilder: (current, previous) => Stack(
              fit: StackFit.expand,
              children: [
                if (previous.isNotEmpty)
                  ExcludeSemantics(child: IgnorePointer(child: previous.last)),
                if (current != null) current,
              ],
            ),
            transitionBuilder: (child, animation) {
              return FadeTransition(
                opacity: animation.drive(CurveTween(curve: Curves.easeOutCubic)),
                child: TabCardMotion(
                  progress: animation,
                  direction: _direction,
                  child: child,
                ),
              );
            },
            child: KeyedSubtree(
              key: PageStorageKey<int>(selectedIndex),
              child: switch (selectedIndex) {
                0 => HomePage(
                    appState: widget.appState,
                    onOpenScan: openScan,
                    onOpenDevice: () => _select(1),
                    onOpenPermissions: () => PermissionGuidePage.open(context, widget.appState),
                  ),
                1 => DevicePage(appState: widget.appState, onOpenScan: openScan),
                2 => ListeningPage(appState: widget.appState),
                _ => SettingsPage(appState: widget.appState),
              },
            ),
          ),
          footInset: dockInset,
          foot: SafeArea(
            top: false,
            bottom: false,
            child: NavigationDock(
              selectedIndex: selectedIndex,
              onSelected: _select,
              destinations: _destinations,
            ),
          ),
        );
      },
    );
  }
}
