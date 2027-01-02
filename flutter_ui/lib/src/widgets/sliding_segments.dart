import 'dart:math' as math;

import 'package:flutter/widgets.dart';
import 'package:prism_ui/prism_ui.dart';

/// One selection lens follows the finger. The device or settings write happens
/// once, when the user releases the lens in a slot.
class AdaptiveSegmentedControl<T> extends StatefulWidget {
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
  State<AdaptiveSegmentedControl<T>> createState() => _AdaptiveSegmentedControlState<T>();
}

class _AdaptiveSegmentedControlState<T> extends State<AdaptiveSegmentedControl<T>> {
  Offset? _drag;

  @override
  Widget build(BuildContext context) {
    final segments = widget.segments;
    if (segments.isEmpty) return const SizedBox.shrink();
    final scheme = context.colorScheme;
    final style = AppTextStyle.subheadline.of(context, emphasized: true);
    final direction = Directionality.of(context);
    final rtl = direction == TextDirection.rtl;
    final scaler = MediaQuery.textScalerOf(context);
    return DecoratedBox(
      decoration: ShapeDecoration(
        color: scheme.surfaceContainerLow.withValues(alpha: 0.82),
        shape: AppShape.all(AppCorner.xl).copyWith(
          side: BorderSide(color: scheme.onSurface.withValues(alpha: 0.15)),
        ),
      ),
      child: Padding(
        padding: const EdgeInsets.all(4),
        child: LayoutBuilder(builder: (context, constraints) {
          final count = segments.length;
          final columns = (constraints.maxWidth / 66).floor().clamp(1, count).toInt();
          final width = constraints.maxWidth / columns;
          final rows = (count / columns).ceil();
          double height = 44;
          for (final (_, label) in segments) {
            final painter = TextPainter(
              text: TextSpan(text: label, style: style),
              textDirection: direction,
              textScaler: scaler,
            )..layout(maxWidth: math.max(1.0, width - 16));
            height = math.max(height, painter.height + 14);
            painter.dispose();
          }
          int slot(Offset at) {
            final x = rtl ? constraints.maxWidth - at.dx : at.dx;
            final col = (x / width).floor().clamp(0, columns - 1).toInt();
            final row = (at.dy / height).floor().clamp(0, rows - 1).toInt();
            return math.min(count - 1, row * columns + col);
          }

          void select(int index) {
            final value = segments[index].$1;
            if (value != widget.value) widget.onChanged(value);
          }

          final drag = _drag;
          final index = drag == null
              ? segments.indexWhere((segment) => segment.$1 == widget.value)
              : slot(drag);
          final dragStart = drag == null ? null : rtl ? constraints.maxWidth - drag.dx : drag.dx;
          final left = dragStart == null
              ? (index % columns) * width
              : (dragStart - width / 2).clamp(0.0, constraints.maxWidth - width).toDouble();
          return GestureDetector(
            behavior: HitTestBehavior.opaque,
            onHorizontalDragStart: count < 2 ? null : (details) => setState(() => _drag = details.localPosition),
            onHorizontalDragUpdate: (details) => setState(() => _drag = details.localPosition),
            onHorizontalDragCancel: () => setState(() => _drag = null),
            onHorizontalDragEnd: (_) {
              final position = _drag;
              setState(() => _drag = null);
              if (position != null) select(slot(position));
            },
            child: SizedBox(
              height: rows * height,
              child: Stack(
                children: [
                  if (index >= 0)
                    AnimatedPositionedDirectional(
                      duration: drag == null
                          ? context.motionDuration(const Duration(milliseconds: 210))
                          : Duration.zero,
                      curve: Curves.easeOutCubic,
                      start: left,
                      top: (index ~/ columns) * height,
                      width: width,
                      height: height,
                      child: IgnorePointer(
                        child: DecoratedBox(
                          decoration: ShapeDecoration(
                            color: scheme.primaryContainer,
                            shape: AppShape.full.copyWith(
                              side: BorderSide(color: scheme.primary.withValues(alpha: 0.28)),
                            ),
                          ),
                        ),
                      ),
                    ),
                  for (var i = 0; i < count; i++)
                    PositionedDirectional(
                      start: (i % columns) * width,
                      top: (i ~/ columns) * height,
                      width: width,
                      height: height,
                      child: PressSurface(
                        fill: const Color(0x00000000),
                        shape: AppShape.full,
                        padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 7),
                        selected: segments[i].$1 == widget.value,
                        onPressed: () => select(i),
                        child: Center(
                          child: Text(
                            segments[i].$2,
                            textAlign: TextAlign.center,
                            style: style.copyWith(
                              fontWeight: i == index ? style.fontWeight : FontWeight.normal,
                              color: i == index ? scheme.onPrimaryContainer : scheme.onSurface,
                            ),
                          ),
                        ),
                      ),
                    ),
                ],
              ),
            ),
          );
        }),
      ),
    );
  }
}
