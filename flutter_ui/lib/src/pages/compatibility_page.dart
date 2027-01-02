import 'package:flutter/widgets.dart';
import 'package:prism_ui/prism_ui.dart';

import '../widgets/ui.dart';

// Keep the in-app list aligned with the compatibility table in README.md.
const _brands = [
  ('HUAWEI', [
    ('FreeBuds 6i', '真机回归基线'),
    ('FreeBuds 7i', '部分功能待实测'),
    ('FreeBuds 3、4i、5i、Pro、Pro 2、Pro 3、Pro 4、Pro 5', '已接入，待实测'),
    ('FreeBuds SE、SE 2、SE 4、Studio', '已接入，待实测'),
    ('FreeClip、FreeClip 2、FreeLace Pro、FreeLace Pro 2', '已接入，待实测'),
  ]),
  ('HONOR 荣耀', [
    ('Earbuds S2、Earbuds 2、2 Lite、2 SE', '已接入，待实测'),
  ]),
  ('SOUNDPEATS', [
    ('H3', '已接入，待实测'),
  ]),
  ('EDIFIER 漫步者', [
    ('W820NB、W820NB Double Gold、W200BT Plus', '已接入，待实测'),
  ]),
  ('QCY', [
    ('MeloBuds Pro（HT08）', '已接入，待实测'),
  ]),
  ('OnePlus 一加', [
    ('Buds 4', '实验接入，待实测'),
  ]),
  ('Rose Technics 弱水时砂', [
    ('Ceramics U、Ceramics MK2', '实验接入，待实测'),
  ]),
  ('Baseus 倍思', [
    ('Bass BP1 Pro', '实验接入，待实测'),
  ]),
];

class CompatibilityPage extends StatelessWidget {
  const CompatibilityPage({super.key});

  @override
  Widget build(BuildContext context) => NexAudioScaffold(
      wallpaperPage: 'settings',
    bar: PrismAppBar(
      leading: IconButton(
        tooltip: '返回',
        onPressed: () => Navigator.of(context).pop(),
        icon: const GlyphIcon(Glyphs.arrowBack),
      ),
      title: const Text('耳机兼容性'),
    ),
    body: PageScroll(
      children: [
        Text('可用功能取决于型号和固件版本。', style: context.listSubtitleStyle),
        for (final (brand, models) in _brands) ...[
          SectionHeader(brand),
          Panel(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                for (final (model, status) in models)
                  ListRow(padding: EdgeInsets.zero, title: Text(model), subtitle: Text(status)),
              ],
            ),
          ),
        ],
      ],
    ),
  );
}
