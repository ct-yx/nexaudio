import 'dart:math' as math;
import 'dart:ui' as ui;

import 'package:flutter/widgets.dart';
import 'package:prism_ui/prism_ui.dart';

import 'wallpaper.dart';
export 'package:prism_ui/icons/icons.dart';
export 'sliding_segments.dart';
export 'wallpaper.dart' show NexAudioScaffold;

class PrismAppBar extends StatelessWidget implements PreferredSizeWidget {
  const PrismAppBar({
    super.key,
    this.leading,
    this.title,
    this.actions = const <Widget>[],
  });

  final Widget? leading;
  final Widget? title;
  final List<Widget> actions;

  @override
  Size get preferredSize => const Size.fromHeight(72);

  @override
  Widget build(BuildContext context) => AppBar(
        leading: leading,
        title: title,
        actions: actions,
      );
}

/// A small, platform-neutral earbud and charging case mark.
///
/// The old Android vector has too many details for a 24–32 dp list leading
/// icon. This outline keeps the case and both earbuds legible at small sizes
/// and lets the surrounding screen choose the semantic tint.
class EarbudIcon extends StatelessWidget {
  const EarbudIcon({super.key, this.size = 28, this.color});

  final double size;
  final Color? color;

  @override
  Widget build(BuildContext context) {
    final tint =
        color ?? IconTheme.of(context).color ?? context.colorScheme.primary;
    return ExcludeSemantics(
      child: SizedBox.square(
        dimension: size,
        child: CustomPaint(painter: _EarbudIconPainter(tint)),
      ),
    );
  }
}

class _EarbudIconPainter extends CustomPainter {
  const _EarbudIconPainter(this.color);

  final Color color;

  @override
  void paint(ui.Canvas canvas, Size size) {
    final scale = size.shortestSide / 24;
    canvas
      ..save()
      ..scale(scale, scale);

    final stroke = ui.Paint()
      ..color = color
      ..style = ui.PaintingStyle.stroke
      ..strokeWidth = 1.7
      ..strokeCap = ui.StrokeCap.round
      ..strokeJoin = ui.StrokeJoin.round;

    // Two simple buds above the case.
    canvas
      ..drawCircle(const ui.Offset(8, 5.5), 2.15, stroke)
      ..drawCircle(const ui.Offset(16, 5.5), 2.15, stroke)
      ..drawLine(const ui.Offset(8, 7.7), const ui.Offset(8, 10.8), stroke)
      ..drawLine(const ui.Offset(16, 7.7), const ui.Offset(16, 10.8), stroke);

    final caseRect = ui.RRect.fromRectAndRadius(
      const ui.Rect.fromLTRB(3, 10, 21, 20.5),
      const ui.Radius.circular(4),
    );
    canvas
      ..drawRRect(caseRect, stroke)
      ..drawLine(const ui.Offset(5.2, 10), const ui.Offset(18.8, 10), stroke)
      ..restore();
  }

  @override
  bool shouldRepaint(_EarbudIconPainter oldDelegate) =>
      oldDelegate.color != color;
}

class TabCardMotion extends InheritedWidget {
  const TabCardMotion({
    super.key, required this.progress, required this.direction, required super.child,
  });

  final Animation<double> progress;
  final double direction;

  static TabCardMotion? of(BuildContext context) =>
      context.dependOnInheritedWidgetOfExactType<TabCardMotion>();

  @override
  bool updateShouldNotify(TabCardMotion oldWidget) =>
      progress != oldWidget.progress || direction != oldWidget.direction;
}

class PageScroll extends StatelessWidget {
  const PageScroll({super.key, required this.children});

  final List<Widget> children;

  @override
  Widget build(BuildContext context) {
    final safePadding = MediaQuery.paddingOf(context);
    const contentGap = 12.0;
    final top = math.max(safePadding.top, context.contentTopPadding - contentGap);
    final dockInset = BottomInsetScope.of(context);
    final motion = TabCardMotion.of(context);
    final reduceMotion = context.disableAnimations;
    return Padding(
      // The transparent app bar sits above the viewport. The glass dock at
      // the other end intentionally renders over scrolling cards.
      padding: EdgeInsets.only(top: top, bottom: safePadding.bottom),
      child: ListView(
        key: key,
        keyboardDismissBehavior: ScrollViewKeyboardDismissBehavior.onDrag,
        padding: EdgeInsets.fromLTRB(16, contentGap, 16, 24 + dockInset),
        children: [
          for (final (index, child) in children.indexed)
            if (reduceMotion || motion == null)
              child
            else
              AnimatedBuilder(
                animation: motion.progress,
                child: child,
                builder: (_, child) {
                  if (motion.progress.status == AnimationStatus.reverse) return child!;
                  final delay = math.min(2, index ~/ 2) * 0.055;
                  final t = ((motion.progress.value - delay) / (1 - delay)).clamp(0.0, 1.0).toDouble();
                  final offset = 8 * (1 - Curves.easeOutBack.transform(t));
                  return Transform.translate(
                    offset: Offset(motion.direction * offset, offset * 0.18),
                    child: child,
                  );
                },
              ),
        ],
      ),
    );
  }
}

class SectionHeader extends StatelessWidget {
  const SectionHeader(this.title, {super.key, this.caption, this.leading});

  final String title;
  final String? caption;
  final Widget? leading;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.fromLTRB(4, 20, 4, 8),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          if (leading != null) ...[
            Padding(
              padding: const EdgeInsets.only(right: 8, top: 1),
              child: leading!,
            ),
          ],
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Semantics(
                  header: true,
                  child: Text(
                    title,
                    style: AppTextStyle.headline.of(context).copyWith(
                          color: context.colorScheme.onSurface,
                        ),
                  ),
                ),
                if (caption != null) ...[
                  const SizedBox(height: 3),
                  Text(
                    caption!,
                    style: AppTextStyle.footnote.of(context).copyWith(
                          color: context.colorScheme.onSurfaceVariant,
                        ),
                  ),
                ],
              ],
            ),
          ),
        ],
      ),
    );
  }
}

class Panel extends StatelessWidget {
  const Panel({
    super.key,
    required this.child,
    this.onPressed,
    this.glass = false,
  });

  final Widget child;
  final VoidCallback? onPressed;
  final bool glass;

  @override
  Widget build(BuildContext context) => _CardMaterialSurface(
        onPressed: onPressed,
        padding: const EdgeInsets.all(16),
        emphasized: glass,
        child: SizedBox(width: double.infinity, child: child),
      );
}

class _CardMaterialSurface extends StatelessWidget {
  const _CardMaterialSurface({
    required this.child,
    required this.padding,
    this.onPressed,
    this.emphasized = false,
  });

  final Widget child;
  final EdgeInsets padding;
  final VoidCallback? onPressed;
  final bool emphasized;

  @override
  Widget build(BuildContext context) {
    final scheme = context.colorScheme;
    final glass = CardMaterial.wallpaperOf(context) &&
        LiquidGlassScope.of(context) && !MediaQuery.highContrastOf(context);
    final shape = AppShape.all(AppCorner.xl).copyWith(
      side: BorderSide(color: scheme.onSurface.withValues(alpha: glass ? 0.23 : 0.12), width: 0.8),
    );
    final foreground = PressSurface(
      fill: glass ? scheme.surface.withValues(alpha: 0.26) : const Color(0x00000000),
      shape: shape,
      padding: Card.paddingOf(context, padding),
      minimum: Card.minimumOf(context),
      tapTarget: onPressed == null ? Size.zero : const Size(48, 48),
      onPressed: onPressed,
      inert: onPressed == null,
      child: DefaultTextStyle(
        style: AppTextStyle.subheadline.of(context).copyWith(color: scheme.onSurface),
        child: child,
      ),
    );
    if (glass) {
      return LiquidGlass(
        style: LiquidGlassStyle.regular(scheme),
        borderRadius: AppRadius.xl,
        child: foreground,
      );
    }
    return DecoratedBox(
      decoration: ShapeDecoration(
        gradient: LinearGradient(
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
          colors: [
            Color.alphaBlend(scheme.onSurface.withValues(alpha: emphasized ? 0.10 : 0.055), scheme.surfaceContainer),
            scheme.surfaceContainer,
          ],
        ),
        shape: shape,
      ),
      child: foreground,
    );
  }
}

class StatusBadge extends StatelessWidget {
  const StatusBadge(this.label, {
    super.key, this.positive = false, this.accent,
  });

  final String label;
  final bool positive;
  final Color? accent;

  @override
  Widget build(BuildContext context) {
    final scheme = context.colorScheme;
    return AnimatedContainer(
      duration: context.motionDuration(const Duration(milliseconds: 180)),
      decoration: ShapeDecoration(
        color: accent?.withValues(alpha: 0.18) ??
            (positive ? scheme.primaryContainer : scheme.surfaceContainerHighest),
        shape: AppShape.full.copyWith(
          side: accent == null ? BorderSide.none : BorderSide(color: accent!.withValues(alpha: 0.32)),
        ),
      ),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
        child: Text(
          label,
          style: AppTextStyle.caption1.of(context, emphasized: true).copyWith(
                color: accent ?? (positive ? scheme.onPrimaryContainer : scheme.onSurfaceVariant),
              ),
        ),
      ),
    );
  }
}

class DeviceHeading extends StatelessWidget {
  const DeviceHeading({
    super.key,
    required this.title,
    required this.status,
    this.detail,
    this.connected = false,
    this.connecting = false,
  });

  final String title;
  final String status;
  final String? detail;
  final bool connected;
  final bool connecting;

  @override
  Widget build(BuildContext context) {
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        EarbudIcon(size: 30, color: context.colorScheme.primary),
        const SizedBox(width: 12),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(title, style: AppTextStyle.title2.of(context, emphasized: true)),
              if (detail != null) ...[
                const SizedBox(height: 4),
                Text(detail!, style: context.listSubtitleStyle),
              ],
              const SizedBox(height: 8),
              StatusBadge(
                status,
                accent: connecting
                    ? context.colorScheme.error
                    : connected
                        ? context.colorScheme.brightness == Brightness.dark
                            ? const Color(0xff83d7a2)
                            : const Color(0xff156638)
                        : null,
              ),
            ],
          ),
        ),
      ],
    );
  }
}

class ActionRow extends StatelessWidget {
  const ActionRow({
    super.key,
    required this.title,
    this.subtitle,
    this.leading,
    this.trailing,
    this.onPressed,
  });

  final String title;
  final String? subtitle;
  final Widget? leading;
  final Widget? trailing;
  final VoidCallback? onPressed;

  @override
  Widget build(BuildContext context) {
    return _CardMaterialSurface(
      onPressed: onPressed,
      padding: EdgeInsets.zero,
      child: ListRow(
        leading: leading,
        title: Text(title),
        subtitle: subtitle == null ? null : Text(subtitle!),
        trailing: trailing,
        alignment: ListRowAlignment.center,
        minVerticalPadding: 12,
      ),
    );
  }
}

String percent(int? value) => value == null ? '—' : '$value%';

String formatMinutes(int milliseconds) {
  final minutes = (milliseconds / 60000).round();
  if (minutes < 60) return '$minutes 分钟';
  final hours = minutes ~/ 60;
  final rest = minutes % 60;
  return rest == 0 ? '$hours 小时' : '$hours 小时 $rest 分钟';
}

String readableMode(String? raw) {
  switch (raw) {
    case 'cancellation':
      return '降噪';
    case 'awareness':
      return '透传';
    case 'normal':
      return '关闭';
    case 'dynamic':
      return '动态';
    default:
      return raw ?? '未知';
  }
}

String readableLevel(String raw) {
  switch (raw) {
    case 'comfort':
      return '舒适';
    case 'normal':
      return '标准';
    case 'ultra':
      return '强力';
    case 'dynamic':
      return '动态';
    case 'light':
      return '轻度';
    case 'strong':
      return '强度';
    default:
      return raw;
  }
}

String readableSoundQuality(String raw) {
  switch (raw) {
    case 'sqp_connectivity':
      return '连接优先';
    case 'sqp_quality':
      return '音质优先';
    default:
      return readableLevel(raw);
  }
}
