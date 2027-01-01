import 'package:flutter/widgets.dart';
import 'package:prism_ui/prism_ui.dart';

import '../app_state.dart';
import '../widgets/ui.dart';

class ListeningPage extends StatelessWidget {
  const ListeningPage({super.key, required this.appState});

  final AppState appState;

  @override
  Widget build(BuildContext context) {
    final stats = appState.snapshot.listening;
    return PageScroll(
      children: [
        const SectionHeader('听音统计', caption: '收听时长保存在本机'),
        Panel(
          glass: true,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text('今日听音', style: AppTextStyle.subheadline.of(context)),
              const SizedBox(height: 4),
              Text(
                formatMinutes(stats.todayMs),
                style: AppTextStyle.title1.of(context, emphasized: true),
              ),
              const SizedBox(height: 4),
              Text(
                '累计 ${formatMinutes(stats.totalMs)}',
                style: AppTextStyle.subheadline.of(context).copyWith(
                      color: context.colorScheme.onSurfaceVariant,
                    ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 8),
        Row(
          children: [
            Expanded(
              child: Panel(
                child: _StatValue(label: '活跃天数', value: '${stats.activeDays} 天'),
              ),
            ),
            const SizedBox(width: 8),
            Expanded(
              child: Panel(
                child: _StatValue(label: '连续天数', value: '${stats.streakDays} 天'),
              ),
            ),
          ],
        ),
        const SectionHeader('最近收听'),
        _ListeningHeatmap(stats: stats),
        const SectionHeader('统计说明'),
        Panel(
          child: Text(
            '应用连接耳机后开始记录听音时长，断开时保存本次记录。',
            style: AppTextStyle.body.of(context).copyWith(
                  color: context.colorScheme.onSurfaceVariant,
                ),
          ),
        ),
      ],
    );
  }
}

class _StatValue extends StatelessWidget {
  const _StatValue({required this.label, required this.value});

  final String label;
  final String value;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(label, style: AppTextStyle.footnote.of(context)),
        const SizedBox(height: 6),
        Text(value, style: AppTextStyle.title2.of(context, emphasized: true)),
      ],
    );
  }
}

class _ListeningHeatmap extends StatefulWidget {
  const _ListeningHeatmap({required this.stats});

  final ListeningSnapshot stats;

  @override
  State<_ListeningHeatmap> createState() => _ListeningHeatmapState();
}

class _ListeningHeatmapState extends State<_ListeningHeatmap> {
  DateTime? _selected;

  @override
  Widget build(BuildContext context) {
    final scheme = context.colorScheme;
    final now = DateTime.now();
    final today = DateTime(now.year, now.month, now.day);
    final monday = DateTime(today.year, today.month, today.day - today.weekday + 1);
    final selected = _selected ?? today;
    int duration(DateTime day) => day == today
        ? widget.stats.todayMs
        : widget.stats.dailyMs[_dateKey(day)] ?? 0;

    return Panel(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              for (final weekday in const ['一', '二', '三', '四', '五', '六', '日'])
                Expanded(child: Text(weekday, textAlign: TextAlign.center, style: context.listSubtitleStyle)),
            ],
          ),
          const SizedBox(height: 6),
          for (var week = -3; week <= 0; week++)
            Row(
              children: [
                for (var weekday = 0; weekday < 7; weekday++)
                  Expanded(
                    child: Builder(builder: (context) {
                      final day = DateTime(monday.year, monday.month, monday.day + week * 7 + weekday);
                      final ms = duration(day);
                      if (day.isAfter(today)) return const SizedBox(height: 44);
                      final alpha = ms == 0 ? 0.09 : ms < 1800000 ? 0.38 : ms < 3600000 ? 0.64 : 1.0;
                      return Semantics(
                        label: '${day.month}月${day.day}日，${formatMinutes(ms)}',
                        child: Padding(
                          padding: const EdgeInsets.all(2),
                          child: PressSurface(
                            shape: AppShape.all(AppCorner.sm).copyWith(
                              side: day == selected ? BorderSide(color: scheme.onSurface) : BorderSide.none,
                            ),
                            padding: EdgeInsets.zero,
                            minimum: const BoxConstraints(minHeight: 40),
                            selected: day == selected,
                            fill: scheme.primary.withValues(alpha: alpha),
                            onPressed: () => setState(() => _selected = day),
                            child: const SizedBox(height: 16),
                          ),
                        ),
                      );
                    }),
                  ),
              ],
            ),
          const SizedBox(height: 8),
          Text(
            '${selected.month}月${selected.day}日 · ${formatMinutes(duration(selected))}',
            style: context.listSubtitleStyle,
            textAlign: TextAlign.center,
          ),
        ],
      ),
    );
  }

  String _dateKey(DateTime day) =>
      '${day.year}-${day.month.toString().padLeft(2, '0')}-${day.day.toString().padLeft(2, '0')}';
}
