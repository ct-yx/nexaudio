import 'dart:async';

import 'package:flutter/widgets.dart';
import 'package:prism_ui/prism_ui.dart';

import '../app_state.dart';

class WallpaperHost extends StatefulWidget {
  const WallpaperHost({super.key, required this.appState, required this.child});

  final AppState appState;
  final Widget child;

  @override
  State<WallpaperHost> createState() => _WallpaperHostState();
}

class _WallpaperHostState extends State<WallpaperHost> {
  String? _uri;
  String _scope = 'all';
  MemoryImage? _image;

  @override
  void initState() {
    super.initState();
    widget.appState.addListener(_refresh);
    _refresh();
  }

  @override
  void dispose() {
    widget.appState.removeListener(_refresh);
    super.dispose();
  }

  void _refresh() {
    final settings = widget.appState.snapshot.settings;
    final uri = settings.wallpaperUri;
    final uriChanged = uri != _uri;
    if (!uriChanged && settings.wallpaperScope == _scope) return;
    setState(() {
      _scope = settings.wallpaperScope;
      if (uriChanged) {
        _uri = uri;
        _image = null;
      }
    });
    if (uriChanged && uri != null) unawaited(_load(uri));
  }

  Future<void> _load(String uri) async {
    try {
      final bytes = await widget.appState.bridge.getWallpaperImage();
      if (mounted && _uri == uri && bytes != null) {
        setState(() => _image = MemoryImage(bytes));
      }
    } catch (_) {
      // Unavailable images keep the matte page surface.
    }
  }

  @override
  Widget build(BuildContext context) =>
      _Wallpaper(image: _image, scope: _scope, child: widget.child);
}

class _Wallpaper extends InheritedWidget {
  const _Wallpaper({required this.image, required this.scope, required super.child});

  final MemoryImage? image;
  final String scope;

  static MemoryImage? imageOf(BuildContext context, String? page) {
    final wallpaper = context.dependOnInheritedWidgetOfExactType<_Wallpaper>();
    return wallpaper?.scope == 'all' || wallpaper?.scope == page ? wallpaper?.image : null;
  }

  @override
  bool updateShouldNotify(_Wallpaper oldWidget) => image != oldWidget.image || scope != oldWidget.scope;
}

class CardMaterial extends InheritedWidget {
  const CardMaterial({super.key, required this.hasWallpaper, required super.child});

  final bool hasWallpaper;

  static bool wallpaperOf(BuildContext context) =>
      context.dependOnInheritedWidgetOfExactType<CardMaterial>()?.hasWallpaper ?? false;

  @override
  bool updateShouldNotify(CardMaterial oldWidget) => hasWallpaper != oldWidget.hasWallpaper;
}

class NexAudioScaffold extends StatelessWidget {
  const NexAudioScaffold({
    super.key,
    required this.bar,
    required this.body,
    this.foot,
    this.footInset = 0,
    this.wallpaperPage,
  });

  final PreferredSizeWidget bar;
  final Widget body;
  final Widget? foot;
  final double footInset;
  final String? wallpaperPage;

  @override
  Widget build(BuildContext context) {
    final image = _Wallpaper.imageOf(context, wallpaperPage);
    final scaffold = CardMaterial(
      hasWallpaper: image != null,
      child: PrismScaffold(
        bar: bar,
        body: body,
        foot: foot,
        footInset: footInset,
        backgroundColor: image == null ? null : const Color(0x00000000),
      ),
    );
    if (image == null) return scaffold;
    return Stack(
      fit: StackFit.expand,
      children: [
        Image(image: image, fit: BoxFit.cover, excludeFromSemantics: true),
        ColoredBox(
          color: context.colorScheme.surface.withValues(alpha: 0.56),
        ),
        scaffold,
      ],
    );
  }
}
