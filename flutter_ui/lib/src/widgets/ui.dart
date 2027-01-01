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
    final safePadding = MediaQuery.paddingOf(context);
    const contentGap = 12.0;
    final top = math.max(safePadding.top, context.contentTopPadding - contentGap);
    final dockInset = BottomInsetScope.of(context);
    return Padding(
      // The transparent app bar sits above the viewport. The glass dock at
      // the other end intentionally renders over scrolling cards.
      padding: EdgeInsets.only(top: top, bottom: safePadding.bottom),
      child: ListView(
        key: key,
        keyboardDismissBehavior: ScrollViewKeyboardDismissBehavior.onDrag,
        padding: EdgeInsets.fromLTRB(16, contentGap, 16, 24 + dockInset),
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
  Widget build(BuildContext context) {
    final shape = AppShape.all(AppCorner.xl).copyWith(
      side: BorderSide(
        color: context.colorScheme.outline.withValues(alpha: 0.14),
        width: 0.8,
      ),
    );
    final content = SizedBox(width: double.infinity, child: child);
    final card = Card(
      inert: onPressed == null,
      onPressed: onPressed,
      shape: shape,
      padding: const EdgeInsets.all(16),
      child: content,
    );
    if (!glass || !LiquidGlassScope.of(context)) {
      return card;
    }

    // Blur section panels that opt in. Rows share the section's visual hierarchy.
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
          child: content,
        ),
      ),
    );
    return LiquidGlass(
      style: LiquidGlassStyle.regular(context.colorScheme).copyWith(blur: 6),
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

class DeviceHeading extends StatelessWidget {
  const DeviceHeading({
    super.key,
    required this.title,
    required this.status,
    this.detail,
    this.connected = false,
  });

  final String title;
  final String status;
  final String? detail;
  final bool connected;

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
              StatusBadge(status, positive: connected),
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
    return Card(
      inert: onPressed == null,
      onPressed: onPressed,
      shape: AppShape.all(AppCorner.xl).copyWith(
        side: BorderSide(color: context.colorScheme.outline.withValues(alpha: 0.14), width: 0.8),
      ),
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

/// Keeps all options visible by letting labels size their targets and wrap.
class AdaptiveSegmentedControl<T> extends StatelessWidget {
  const AdaptiveSegmentedControl({
    super.key,
    required this.segments,
    required this.value,
    required this.onChanged,
  });

  final List<(T, String)> segments;
  final T? value;
  final ValueChanged<T> onChanged;

  @override
  Widget build(BuildContext context) {
    final scheme = context.colorScheme;
    final labelStyle = AppTextStyle.subheadline.of(context, emphasized: true);
    return LayoutBuilder(builder: (context, constraints) {
      final widestLabel = segments.fold<double>(0, (width, segment) {
        final painter = TextPainter(
          text: TextSpan(text: segment.$2, style: labelStyle),
          textDirection: Directionality.of(context),
          textScaler: MediaQuery.textScalerOf(context),
        )..layout();
        final result = math.max(width, painter.width);
        painter.dispose();
        return result;
      });
      final equalWidth = (constraints.maxWidth - 8 - (segments.length - 1) * 4) /
          segments.length;
      final minWidth = equalWidth.isFinite && equalWidth >= math.max(64.0, widestLabel + 24)
          ? equalWidth.floorToDouble()
          : 64.0;
      return DecoratedBox(
        decoration: ShapeDecoration(
          color: context.raisedSurfaceLevel.colorOf(scheme),
          shape: AppShape.all(AppCorner.xl),
        ),
        child: Padding(
          padding: const EdgeInsets.all(4),
          child: Wrap(
            spacing: 4,
            runSpacing: 4,
            children: [
              for (final (option, label) in segments)
                PressSurface(
                  fill: option == value ? scheme.primary : const Color(0x00000000),
                  shape: AppShape.full,
                  padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 8),
                  minimum: BoxConstraints(minWidth: minWidth, minHeight: 44),
                  look: option == value ? PressLook.none : PressLook.ink,
                  selected: option == value,
                  ringStandsOff: option == value,
                  onPressed: () {
                    if (option != value) onChanged(option);
                  },
                  child: Text(
                    label,
                    textAlign: TextAlign.center,
                    style: AppTextStyle.subheadline
                        .of(context, emphasized: option == value)
                        .copyWith(
                          color: option == value
                              ? scheme.onPrimary
                              : scheme.onSurfaceVariant,
                        ),
                  ),
                ),
            ],
          ),
        ),
      );
    });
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
