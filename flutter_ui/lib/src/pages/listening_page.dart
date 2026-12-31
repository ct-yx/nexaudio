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
