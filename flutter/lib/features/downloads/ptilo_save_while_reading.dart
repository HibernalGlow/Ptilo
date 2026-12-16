import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

/// 分站点「边看边存」设置键前缀（每个站点独立持久化到 Rust `settings.set`）。
const String kPtiloSaveWhileReadingKeyPrefix = 'download.saveWhileReading.';

typedef PtiloSaveWhileReadingSiteDef = ({
  String id,
  String labelZh,
  String labelEn,
});

/// 优先适配 X 与 Telegram，同时为其他站点提供统一的按站点开关目录。
const List<PtiloSaveWhileReadingSiteDef> kPtiloSaveWhileReadingSites = [
  (id: 'x', labelZh: 'X / Twitter', labelEn: 'X / Twitter'),
  (id: 'telegram', labelZh: 'Telegram', labelEn: 'Telegram'),
  (id: 'pixiv', labelZh: 'Pixiv', labelEn: 'Pixiv'),
  (id: 'danbooru', labelZh: 'Danbooru', labelEn: 'Danbooru'),
  (id: 'yandere', labelZh: 'Yande.re', labelEn: 'Yande.re'),
  (id: 'gelbooru', labelZh: 'Gelbooru', labelEn: 'Gelbooru'),
  (id: 'pawchive', labelZh: 'Pawchive', labelEn: 'Pawchive'),
];

String normalizePtiloSaveWhileReadingSiteId(String sourceId) =>
    sourceId.trim().toLowerCase();

String ptiloSaveWhileReadingSettingKey(String sourceId) =>
    '$kPtiloSaveWhileReadingKeyPrefix${normalizePtiloSaveWhileReadingSiteId(sourceId)}';

bool isPtiloSaveWhileReadingEnabled(PtiloSettingsStore store, String sourceId) {
  final normalized = normalizePtiloSaveWhileReadingSiteId(sourceId);
  if (normalized.isEmpty) return false;
  return store.boolValue(ptiloSaveWhileReadingSettingKey(normalized), false);
}

Set<String> readPtiloSaveWhileReadingSites(
  PtiloSettingsStore store, {
  Iterable<String> extraSiteIds = const [],
}) {
  final enabled = <String>{};
  final candidates = <String>{
    for (final site in kPtiloSaveWhileReadingSites) site.id,
    for (final id in extraSiteIds)
      if (id.trim().isNotEmpty) normalizePtiloSaveWhileReadingSiteId(id),
  };
  for (final siteId in candidates) {
    if (isPtiloSaveWhileReadingEnabled(store, siteId)) {
      enabled.add(siteId);
    }
  }
  return enabled;
}

List<PtiloSaveWhileReadingSiteDef> ptiloSaveWhileReadingSitesFor(
  Iterable<String> siteIds,
) {
  final known = {for (final site in kPtiloSaveWhileReadingSites) site.id: site};
  final normalizedIds = <String>{
    for (final id in siteIds)
      if (normalizePtiloSaveWhileReadingSiteId(id).isNotEmpty)
        normalizePtiloSaveWhileReadingSiteId(id),
  };
  return [
    for (final id in normalizedIds)
      known[id] ?? (id: id, labelZh: id, labelEn: id),
  ];
}

Future<void> setPtiloSaveWhileReadingEnabled(
  PtiloSettingsStore store,
  String sourceId,
  bool enabled,
) async {
  final normalized = normalizePtiloSaveWhileReadingSiteId(sourceId);
  if (normalized.isEmpty) return;
  await store.setValue(ptiloSaveWhileReadingSettingKey(normalized), enabled);
}

/// 下载设置页中的「分站点边看边存」开关区。
class PtiloSaveWhileReadingSettingsSection extends StatelessWidget {
  const PtiloSaveWhileReadingSettingsSection({
    super.key,
    required this.settingsStore,
    this.siteIds = const [],
    this.onToggle,
  });

  final PtiloSettingsStore settingsStore;
  final List<String> siteIds;

  /// When supplied, the owner updates runtime state and persistence together.
  final Future<void> Function(String sourceId, bool enabled)? onToggle;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          ptiloL10n(
            context,
            '边看边存（发送到阅读器时自动保存）',
            'Save While Reading (Auto-Save on Reader)',
          ),
          style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
        ),
        const SizedBox(height: 4),
        Text(
          ptiloL10n(
            context,
            '已下载的作品优先直读本地文件；未下载的直接打开阅读并后台自动加入下载中心，中断后自动续传。',
            'Opens local downloaded files first; uncached works view immediately and enqueue to Download Center with auto-resume.',
          ),
          style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant),
        ),
        const SizedBox(height: 8),
        Wrap(
          key: const ValueKey('download_save_while_reading_sites'),
          spacing: 6,
          runSpacing: 6,
          children: [
            for (final site in ptiloSaveWhileReadingSitesFor([
              ...kPtiloSaveWhileReadingSites.map((site) => site.id),
              ...siteIds,
            ]))
              FilterChip(
                key: ValueKey('dl_save_while_reading_${site.id}'),
                selected: isPtiloSaveWhileReadingEnabled(
                  settingsStore,
                  site.id,
                ),
                label: Text(ptiloL10n(context, site.labelZh, site.labelEn)),
                onSelected: (enabled) =>
                    (onToggle ??
                    (id, value) => setPtiloSaveWhileReadingEnabled(
                      settingsStore,
                      id,
                      value,
                    ))(site.id, enabled),
              ),
          ],
        ),
      ],
    );
  }
}
