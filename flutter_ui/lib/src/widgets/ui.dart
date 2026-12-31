import 'dart:math' as math;
import 'dart:ui' as ui;

import 'package:flutter/widgets.dart';
import 'package:prism_ui/prism_ui.dart';
export 'package:prism_ui/icons/icons.dart';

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

class PageScroll extends StatelessWidget {
  const PageScroll({super.key, required this.children});

  final List<Widget> children;

  @override
  Widget build(BuildContext context) {
    // PrismScaffold already reserves the app bar in MediaQuery.padding.
    // Use that actual inset instead of the floating status-bar scope, which
    // left the first card under the toolbar on some Android window modes.
    final mediaTop = MediaQuery.paddingOf(context).top;
    final top = math.max(mediaTop + 12, context.contentTopPadding).toDouble();
    final systemBottom = MediaQuery.paddingOf(context).bottom;
    final dockInset = BottomInsetScope.of(context);
    return Padding(
      padding: EdgeInsets.only(bottom: systemBottom),
      child: ListView(
        key: key,
        keyboardDismissBehavior: ScrollViewKeyboardDismissBehavior.onDrag,
        // Keep the viewport behind the glass and add room to scroll the last
        // row above it once the list reaches the end.
        padding: EdgeInsets.fromLTRB(16, top, 16, 24 + dockInset),
        children: children,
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
                Text(
                  title,
                  style: AppTextStyle.headline.of(context).copyWith(
                        color: context.colorScheme.onSurface,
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
  Widget build(BuildContext context) {
    final shape = AppShape.all(AppCorner.xl).copyWith(
      side: BorderSide(
        color: context.colorScheme.outline.withValues(alpha: 0.14),
        width: 0.8,
      ),
    );
    final card = Card(
      inert: onPressed == null,
      onPressed: onPressed,
      shape: shape,
      padding: const EdgeInsets.all(16),
      child: child,
    );
    if (!glass || !LiquidGlassScope.of(context)) {
      return card;
    }

    // Only the page's primary/hero surface gets a shader pane. Regular cards
    // stay cheap and opaque; the navigation dock and these few surfaces carry
    // the material hierarchy without turning every list row into a blur pass.
    final panel = PressSurface(
      fill: context.colorScheme.surfaceBright.withValues(alpha: 0.62),
      shape: shape,
      padding: Card.paddingOf(context, const EdgeInsets.all(16)),
      minimum: Card.minimumOf(context),
      tapTarget: onPressed == null ? Size.zero : const Size(48, 48),
      onPressed: onPressed,
      inert: onPressed == null,
      child: DefaultTextStyle(
        style: AppTextStyle.subheadline.of(context),
        child: IconTheme(
          data: IconTheme.of(context),
          child: child,
        ),
      ),
    );
    return LiquidGlass(
      style: LiquidGlassStyle.regular(context.colorScheme),
      borderRadius: AppRadius.xl,
      child: panel,
    );
  }
}

class StatusBadge extends StatelessWidget {
  const StatusBadge(this.label, {super.key, this.positive = false});

  final String label;
  final bool positive;

  @override
  Widget build(BuildContext context) {
    final scheme = context.colorScheme;
    return DecoratedBox(
      decoration: ShapeDecoration(
        color: positive ? scheme.primaryContainer : scheme.surfaceContainerHighest,
        shape: AppShape.full,
      ),
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
        child: Text(
          label,
          style: AppTextStyle.caption1.of(context, emphasized: true).copyWith(
                color: positive ? scheme.onPrimaryContainer : scheme.onSurfaceVariant,
              ),
        ),
      ),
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
    return Card(
      inert: onPressed == null,
      onPressed: onPressed,
      padding: EdgeInsets.zero,
      child: ListRow(
        leading: leading,
        title: Text(title),
        subtitle: subtitle == null ? null : Text(subtitle!),
        trailing: trailing,
        alignment: ListRowAlignment.top,
        minVerticalPadding: 12,
      ),
    );
  }
}

/// A segmented control that keeps every semantic label readable at larger
/// text sizes. The upstream control is fixed-height and ellipsizes labels;
/// protocol values such as `dynamic` then become misleading on real devices.
class AdaptiveSegmentedControl<T> extends StatelessWidget {
  const AdaptiveSegmentedControl({
    super.key,
    required this.segments,
    required this.value,
    required this.onChanged,
  });

  final List<(T, String)> segments;
  final T value;
  final ValueChanged<T> onChanged;

  @override
  Widget build(BuildContext context) {
    final scheme = context.colorScheme;
    final scale =
        MediaQuery.textScalerOf(context).scale(1).clamp(1.0, 1.8).toDouble();
    final height = 44 * scale;
    final children = <Widget>[
      for (final (option, label) in segments)
        SizedBox(
          width: math
              .max(72.0, math.min(132.0, (label.runes.length * 14 + 24) * scale))
              .toDouble(),
          height: height,
          child: PressSurface(
            fill: option == value ? scheme.primary : const Color(0x00000000),
            shape: AppShape.full,
            look: option == value ? PressLook.none : PressLook.ink,
            selected: option == value,
            ringStandsOff: option == value,
            onPressed: option == value ? () {} : () => onChanged(option),
            child: Center(
              child: Padding(
                padding: const EdgeInsets.symmetric(horizontal: 8),
                child: Text(
                  label,
                  textAlign: TextAlign.center,
                  maxLines: 2,
                  softWrap: true,
                  style: AppTextStyle.subheadline
                      .of(context, emphasized: option == value)
                      .copyWith(
                        color: option == value
                            ? scheme.onPrimary
                            : scheme.onSurfaceVariant,
                      ),
                ),
              ),
            ),
          ),
        ),
    ];
    return DecoratedBox(
      decoration: ShapeDecoration(
        color: context.raisedSurfaceLevel.colorOf(scheme),
        shape: AppShape.full,
      ),
      child: ClipRRect(
        borderRadius: BorderRadius.circular(1000),
        child: SingleChildScrollView(
          scrollDirection: Axis.horizontal,
          padding: const EdgeInsets.all(4),
          child: Row(mainAxisSize: MainAxisSize.min, children: children),
        ),
      ),
    );
  }
}

Widget valueText(BuildContext context, String? value) => Text(
      value ?? '—',
      style: AppTextStyle.subheadline.of(context).copyWith(
            color: context.colorScheme.onSurfaceVariant,
          ),
    );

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
