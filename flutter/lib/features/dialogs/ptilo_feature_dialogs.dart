import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:flutter/services.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'iqdb/ptilo_iqdb.dart';

import 'package:ptilo_flutter/features/dialogs/ptilo_booru_diag_and_tag_tools.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/workspace/ptilo_download_opener.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

export 'package:ptilo_flutter/features/settings/ptilo_settings_feature_dialog_parts.dart'
    show
        showPtiloArtistDialog,
        showPtiloPrimeTagsDialog,
        showPtiloRankingDatePickerDialog,
        showPtiloRecommendedArtistsDialog;

/// 1:1 对齐 `60_dialog_series` (`PtiloSeriesDialog.kt`)：系列目录与章节快速跳转 / 空态占位。
Future<void> showPtiloSeriesDialog(
  BuildContext context, {
  required String seriesTitle,
  required String authorName,
  required List<({String id, String title, String summary})> chapters,
  required ValueChanged<String> onOpenChapter,
  String seriesId = '900',
}) {
  return showVenireOverlay<void>(
    context: context,
    energyFamily: VenireEnergyAccentFamily.blue,
    builder: (context) {
      final scheme = Theme.of(context).colorScheme;
      final tt = Theme.of(context).textTheme;
      final isWide = MediaQuery.sizeOf(context).width >= 680;
      return PtiloExpressiveDialogShell(
        key: const ValueKey('ptilo_series_dialog'),
        title: seriesTitle,
        subtitle:
            '${ptiloSettingTranslations(context).ptilo.series} #$seriesId · ${ptiloL10n(context, '共 ${chapters.length} 话', '${chapters.length} works')}',
        maxWidth: isWide ? 1120 : 560,
        minHeight: isWide ? 700 : 320,
        child: chapters.isEmpty
            ? Center(
                child: Container(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 36,
                    vertical: 28,
                  ),
                  decoration: BoxDecoration(
                    color: scheme.surfaceBright,
                    borderRadius: BorderRadius.circular(24),
                  ),
                  child: Column(
                    mainAxisSize: MainAxisSize.min,
                    children: [
                      M3EShapeContainer(
                        kind: M3EShapeKind.cookie9Sided,
                        width: 52,
                        height: 52,
                        color: scheme.tertiaryContainer,
                        child: GlyphIcon(
                          AppGlyphs.refresh,
                          color: scheme.onTertiaryContainer,
                        ),
                      ),
                      const SizedBox(height: 14),
                      Text(
                        ptiloL10n(
                          context,
                          '该系列暂无公开作品',
                          'No public works in this series',
                        ),
                        style: tt.titleMedium?.copyWith(
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                      const SizedBox(height: 6),
                      Text(
                        ptiloL10n(
                          context,
                          '请稍后重试或切换账号查看。',
                          'Please retry later or switch account.',
                        ),
                        style: tt.bodySmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                    ],
                  ),
                ),
              )
            : Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  for (var idx = 0; idx < chapters.length; idx++)
                    PtiloSegmentedTile(
                      index: idx,
                      count: chapters.length,
                      onTap: () {
                        Navigator.of(context).pop();
                        onOpenChapter(chapters[idx].id);
                      },
                      child: Row(
                        children: [
                          CircleAvatar(
                            radius: 13,
                            backgroundColor: scheme.primaryContainer,
                            child: Text(
                              '${idx + 1}',
                              style: tt.labelSmall?.copyWith(
                                color: scheme.onPrimaryContainer,
                                fontWeight: FontWeight.w800,
                              ),
                            ),
                          ),
                          const SizedBox(width: 12),
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(
                                  chapters[idx].title,
                                  style: tt.titleSmall?.copyWith(
                                    fontWeight: FontWeight.w700,
                                  ),
                                ),
                                Text(
                                  chapters[idx].summary,
                                  maxLines: 1,
                                  overflow: TextOverflow.ellipsis,
                                  style: tt.bodySmall?.copyWith(
                                    color: scheme.onSurfaceVariant,
                                  ),
                                ),
                              ],
                            ),
                          ),
                        ],
                      ),
                    ),
                ],
              ),
      );
    },
  );
}

/// 1:1 对齐 `66_dialog_mute` (`PtiloMuteDialog.kt`)：快捷屏蔽规则弹窗。
Future<void> showPtiloMuteDialog(
  BuildContext context,
  PtiloWorkspaceController controller, {
  required PtiloArtworkItem artwork,
}) {
  final customTagCtrl = TextEditingController();

  return showVenireOverlay<void>(
    context: context,
    energyFamily: VenireEnergyAccentFamily.red,
    builder: (ctx) => ListenableBuilder(
      listenable: controller,
      builder: (ctx, _) {
        final scheme = Theme.of(ctx).colorScheme;
        final tt = Theme.of(ctx).textTheme;
        final artistUid = artwork.numericArtistId;
        final workId = artwork.numericId;
        final artistMuted =
            artistUid > 0 && controller.mutedUserIds.contains(artistUid);
        final workMuted =
            workId > 0 && controller.mutedWorkIds.contains(workId);
        return PtiloExpressiveDialogShell(
          key: const ValueKey('ptilo_mute_dialog'),
          leading: Container(
            width: 36,
            height: 36,
            decoration: BoxDecoration(
              color: scheme.errorContainer,
              shape: BoxShape.circle,
            ),
            child: GlyphIcon(
              AppGlyphs.gavel,
              size: 18,
              color: scheme.onErrorContainer,
            ),
          ),
          title: ptiloL10n(ctx, '快捷屏蔽规则', 'Quick Mute Rules'),
          maxWidth: 520,
          footer: SizedBox(
            width: double.infinity,
            child: FilledButton(
              onPressed: () => Navigator.of(ctx).pop(),
              child: Text(t.ptilo.done),
            ),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              // 作品迷你摘要卡
              Container(
                padding: const EdgeInsets.all(12),
                decoration: BoxDecoration(
                  color: ptiloSettingsCardBackground(scheme),
                  borderRadius: BorderRadius.circular(16),
                ),
                child: Row(
                  children: [
                    Container(
                      width: 48,
                      height: 48,
                      decoration: BoxDecoration(
                        borderRadius: BorderRadius.circular(10),
                        gradient: LinearGradient(
                          colors: [artwork.topColor, artwork.bottomColor],
                        ),
                      ),
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            artwork.title,
                            maxLines: 1,
                            overflow: TextOverflow.ellipsis,
                            style: tt.titleSmall?.copyWith(
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                          Text(
                            '${ptiloL10n(ctx, '作者', 'Artist')}: ${artwork.artistName} (UID: ${artwork.artistId})',
                            style: tt.bodySmall?.copyWith(
                              color: scheme.onSurfaceVariant,
                            ),
                          ),
                        ],
                      ),
                    ),
                  ],
                ),
              ),
              const VenireDivider(height: 22),
              Text(
                ptiloL10n(ctx, '画师屏蔽', 'Mute Artist'),
                style: tt.labelLarge?.copyWith(
                  color: scheme.primary,
                  fontWeight: FontWeight.w800,
                ),
              ),
              const SizedBox(height: 6),
              Row(
                children: [
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          artwork.artistName,
                          style: tt.bodyMedium?.copyWith(
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                        Text(
                          'UID: ${artwork.artistId}',
                          style: tt.bodySmall?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                      ],
                    ),
                  ),
                  FilledButton(
                    key: const ValueKey('ptilo_mute_artist_btn'),
                    onPressed: artistUid <= 0
                        ? null
                        : () => artistMuted
                              ? controller.unmuteUser(artistUid)
                              : controller.muteUser(
                                  artistUid,
                                  userName: artwork.artistName,
                                ),
                    style: artistMuted
                        ? FilledButton.styleFrom(
                            backgroundColor: scheme.errorContainer,
                            foregroundColor: scheme.onErrorContainer,
                          )
                        : null,
                    child: Text(
                      artistMuted
                          ? ptiloL10n(ctx, '已屏蔽', 'Muted')
                          : ptiloL10n(ctx, '屏蔽此画师', 'Mute Artist'),
                    ),
                  ),
                ],
              ),
              const VenireDivider(height: 22),
              Text(
                ptiloL10n(ctx, '单品屏蔽', 'Mute Artwork'),
                style: tt.labelLarge?.copyWith(
                  color: scheme.primary,
                  fontWeight: FontWeight.w800,
                ),
              ),
              const SizedBox(height: 6),
              Row(
                children: [
                  Expanded(
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          artwork.title,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: tt.bodyMedium?.copyWith(
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                        Text(
                          'Work ID: ${artwork.id}',
                          style: tt.bodySmall?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                      ],
                    ),
                  ),
                  FilledButton(
                    key: const ValueKey('ptilo_mute_work_btn'),
                    onPressed: workId <= 0
                        ? null
                        : () => workMuted
                              ? controller.unmuteWork(
                                  workId,
                                  workType: artwork.mediaType.apiValue,
                                )
                              : controller.muteWork(
                                  workId,
                                  workType: artwork.mediaType.apiValue,
                                  title: artwork.title,
                                ),
                    style: workMuted
                        ? FilledButton.styleFrom(
                            backgroundColor: scheme.errorContainer,
                            foregroundColor: scheme.onErrorContainer,
                          )
                        : null,
                    child: Text(
                      workMuted
                          ? ptiloL10n(ctx, '已屏蔽', 'Muted')
                          : ptiloL10n(ctx, '屏蔽此作品', 'Mute Work'),
                    ),
                  ),
                ],
              ),
              const VenireDivider(height: 22),
              Text(
                ptiloL10n(ctx, '标签屏蔽 (点击加入/移出黑名单)', 'Tag Mute (Tap to toggle)'),
                style: tt.labelLarge?.copyWith(
                  color: scheme.primary,
                  fontWeight: FontWeight.w800,
                ),
              ),
              const SizedBox(height: 8),
              Wrap(
                spacing: 6,
                runSpacing: 6,
                children: [
                  for (final tag in artwork.tags)
                    Builder(
                      builder: (_) {
                        final muted = controller.mutedTags.any(
                          (m) =>
                              m.trim().toLowerCase() ==
                              tag.trim().toLowerCase(),
                        );
                        return VenireAnimatedPill(
                          label: '#$tag',
                          selected: muted,
                          onTap: () {
                            if (!muted) {
                              controller.addMuteTag(tag);
                            } else {
                              controller.removeMuteTag(tag);
                            }
                          },
                        );
                      },
                    ),
                ],
              ),
              const SizedBox(height: 12),
              Row(
                children: [
                  Expanded(
                    child: TextField(
                      controller: customTagCtrl,
                      decoration: InputDecoration(
                        isDense: true,
                        filled: true,
                        fillColor: scheme.surfaceContainerHigh,
                        contentPadding: const EdgeInsets.symmetric(
                          horizontal: 16,
                          vertical: 12,
                        ),
                        hintText: ptiloL10n(ctx, '输入自定义标签...', 'Custom tag...'),
                      ),
                    ),
                  ),
                  const SizedBox(width: 8),
                  FilledButton.tonal(
                    onPressed: () async {
                      final tag = customTagCtrl.text.trim();
                      if (tag.isEmpty) return;
                      await controller.addMuteTag(tag);
                      customTagCtrl.clear();
                    },
                    child: Text(t.ptilo.add),
                  ),
                ],
              ),
            ],
          ),
        );
      },
    ),
  );
}

/// 1:1 对齐 `67_dialog_reverse_search` (`PtiloReverseSearchDialog.kt`)：
/// 6 大反向识图引擎（SauceNAO / Ascii2D / IQDB / TinEye / Google Lens / Yandex Visual）+ 一键全搜。
Future<void> showPtiloReverseSearchDialog(
  BuildContext context, {
  required String artworkTitle,
  required String imageUrl,
  PtiloWorkspaceController? controller,
  ValueChanged<PtiloArtworkItem>? onOpenArtwork,
  String authorName = '街子まき',
  String dimensions = '1000x1480',
}) async {
  final encoded = Uri.encodeComponent(imageUrl);
  final engines = [
    (
      name: 'SauceNAO',
      badge: '二次元首选',
      desc: '二次元插画与 Pixiv/Danbooru 综合高精度索引',
      url: 'https://saucenao.com/search.php?db=999&url=$encoded',
    ),
    (
      name: 'Ascii2D (二次元画像)',
      badge: '推特/P站',
      desc: '专攻 Pixiv 与 Twitter(X) 的色调/特征回溯比对',
      url: 'https://ascii2d.net/search/url/$encoded',
    ),
    (
      name: 'IQDB',
      badge: 'Booru图库',
      desc: 'Danbooru / Konachan / yande.re 动漫图库多合一比对',
      url: 'https://iqdb.org/?url=$encoded',
    ),
    (
      name: 'TinEye',
      badge: '指纹比对',
      desc: '全球精准图像指纹比对原图与改图出处',
      url: 'https://tineye.com/search?url=$encoded',
    ),
    (
      name: 'Google 智慧镜头 (Lens)',
      badge: '全网检索',
      desc: '谷歌多模态视觉识别与全网源网页追溯',
      url: 'https://lens.google.com/uploadbyurl?url=$encoded',
    ),
    (
      name: 'Yandex Visual',
      badge: '视觉比对',
      desc: 'Yandex 高灵敏度相似图像与插画比对',
      url: 'https://yandex.com/images/search?rpt=imageview&url=$encoded',
    ),
  ];

  final selected = await showVenireOverlay<PtiloArtworkItem>(
    context: context,
    energyFamily: VenireEnergyAccentFamily.yellow,
    builder: (ctx) {
      final scheme = Theme.of(ctx).colorScheme;
      final tt = Theme.of(ctx).textTheme;
      final isWide = MediaQuery.sizeOf(ctx).width >= 680;
      var searching = false;
      Future<void> openInBrowser(String url) async {
        if (controller != null) {
          await controller.openExternalUrl(url);
        } else {
          await PtiloDownloadOpener.openExternalUrl(url);
        }
      }

      return StatefulBuilder(
        builder: (ctx, update) {
          if (searching && controller != null) {
            return PtiloIqdbDialog(controller: controller, imageUrl: imageUrl);
          }
          return PtiloExpressiveDialogShell(
            key: const ValueKey('ptilo_reverse_search_dialog'),
            leading: Container(
              width: 36,
              height: 36,
              decoration: BoxDecoration(
                color: scheme.primaryContainer,
                shape: BoxShape.circle,
              ),
              child: GlyphIcon(
                AppGlyphs.globe,
                size: 20,
                color: scheme.onPrimaryContainer,
              ),
            ),
            title: ptiloL10n(
              ctx,
              '以图搜图 (Reverse Search)',
              'Reverse Image Search',
            ),
            subtitle: ptiloL10n(
              ctx,
              '跨 6 大主流引擎一键反向溯源',
              'Reverse search across 6 major engines',
            ),
            maxWidth: isWide ? 1120 : 540,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Container(
                  padding: const EdgeInsets.all(14),
                  decoration: BoxDecoration(
                    color: scheme.surfaceBright,
                    borderRadius: BorderRadius.circular(18),
                  ),
                  child: Row(
                    children: [
                      Container(
                        width: 52,
                        height: 52,
                        decoration: BoxDecoration(
                          color: scheme.tertiaryContainer,
                          borderRadius: BorderRadius.circular(12),
                        ),
                        child: GlyphIcon(
                          AppGlyphs.search,
                          color: scheme.onTertiaryContainer,
                        ),
                      ),
                      const SizedBox(width: 14),
                      Expanded(
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              artworkTitle,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: tt.titleMedium?.copyWith(
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                            Text(
                              '${ptiloL10n(ctx, '作者', 'Artist')}: $authorName · $dimensions',
                              style: tt.bodySmall?.copyWith(
                                color: scheme.onSurfaceVariant,
                              ),
                            ),
                          ],
                        ),
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 12),
                SizedBox(
                  width: double.infinity,
                  height: 44,
                  child: FilledButton.tonalIcon(
                    onPressed: () async {
                      for (final engine in engines) {
                        await openInBrowser(engine.url);
                      }
                      if (!ctx.mounted) return;
                      VenireToast.show(
                        ctx,
                        ptiloL10n(
                          ctx,
                          '已在浏览器中打开全网 6 大引擎检索页面',
                          'Opened all 6 reverse search pages in the browser',
                        ),
                        tone: VenireTone.success,
                      );
                    },
                    icon: const GlyphIcon(AppGlyphs.openExternal, size: 16),
                    label: Text(
                      ptiloL10n(
                        ctx,
                        '一键全搜（打开全部 6 大引擎）',
                        'Search All 6 Engines',
                      ),
                    ),
                  ),
                ),
                const SizedBox(height: 14),
                VenireDivider(
                  height: 1,
                  color: scheme.outlineVariant.withValues(alpha: 0.45),
                ),
                const SizedBox(height: 12),
                Text(
                  ptiloL10n(ctx, '独立引擎检索', 'Individual Engines'),
                  style: tt.labelLarge?.copyWith(
                    color: scheme.primary,
                    fontWeight: FontWeight.w800,
                  ),
                ),
                const SizedBox(height: 10),
                for (var i = 0; i < engines.length; i++)
                  if (engines[i].name == 'IQDB' && controller != null)
                    ListTile(
                      title: const Text('IQDB'),
                      subtitle: Text(iqdbText(ctx).notice),
                      trailing: FilledButton.icon(
                        key: const ValueKey('ptilo_iqdb_search'),
                        icon: const Icon(Icons.image_search_rounded),
                        label: Text(iqdbText(ctx).search),
                        onPressed: imageUrl.isEmpty
                            ? null
                            : () => update(() => searching = true),
                      ),
                    )
                  else
                    Padding(
                      padding: EdgeInsets.only(
                        bottom: i < engines.length - 1 ? 8 : 0,
                      ),
                      child: Container(
                        padding: const EdgeInsets.symmetric(
                          horizontal: 16,
                          vertical: 12,
                        ),
                        decoration: BoxDecoration(
                          color: scheme.surfaceContainerLowest,
                          borderRadius: BorderRadius.circular(16),
                        ),
                        child: Row(
                          children: [
                            Expanded(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Wrap(
                                    spacing: 6,
                                    crossAxisAlignment:
                                        WrapCrossAlignment.center,
                                    children: [
                                      Text(
                                        engines[i].name,
                                        style: tt.titleSmall?.copyWith(
                                          fontWeight: FontWeight.w700,
                                        ),
                                      ),
                                      Container(
                                        padding: const EdgeInsets.symmetric(
                                          horizontal: 8,
                                          vertical: 2,
                                        ),
                                        decoration: BoxDecoration(
                                          color: scheme.tertiaryContainer,
                                          borderRadius: BorderRadius.circular(
                                            999,
                                          ),
                                        ),
                                        child: Text(
                                          engines[i].badge,
                                          style: tt.labelSmall?.copyWith(
                                            fontSize: 10,
                                            color: scheme.onTertiaryContainer,
                                            fontWeight: FontWeight.w700,
                                          ),
                                        ),
                                      ),
                                    ],
                                  ),
                                  const SizedBox(height: 2),
                                  Text(
                                    engines[i].desc,
                                    maxLines: 2,
                                    overflow: TextOverflow.ellipsis,
                                    style: tt.bodySmall?.copyWith(
                                      color: scheme.onSurfaceVariant,
                                    ),
                                  ),
                                ],
                              ),
                            ),
                            const SizedBox(width: 12),
                            FilledButton.tonal(
                              onPressed: () {
                                Clipboard.setData(
                                  ClipboardData(text: engines[i].url),
                                );
                                VenireToast.show(
                                  ctx,
                                  t.ptilo.copied_e_1_search_link(
                                    ph1: engines[i].name,
                                  ),
                                  tone: VenireTone.success,
                                );
                              },
                              style: FilledButton.styleFrom(
                                minimumSize: const Size(0, 34),
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 14,
                                ),
                              ),
                              child: Text(
                                ptiloSettingTranslations(ctx).ptilo.copy,
                              ),
                            ),
                            const SizedBox(width: 8),
                            FilledButton.icon(
                              onPressed: () => openInBrowser(engines[i].url),
                              style: FilledButton.styleFrom(
                                minimumSize: const Size(0, 34),
                                padding: const EdgeInsets.symmetric(
                                  horizontal: 14,
                                ),
                              ),
                              icon: const GlyphIcon(
                                AppGlyphs.openExternal,
                                size: 15,
                              ),
                              label: Text(ptiloL10n(ctx, '搜图', 'Search')),
                            ),
                          ],
                        ),
                      ),
                    ),
              ],
            ),
          );
        },
      );
    },
  );
  if (context.mounted && selected != null) onOpenArtwork?.call(selected);
}

/// 1:1 对齐原版 `PtiloTagWorkspaceDialog.kt`：收藏标签、黑名单与一键检索。
Future<void> showPtiloTagWorkspaceDialog(
  BuildContext context,
  PtiloWorkspaceController controller, {
  required ValueChanged<String> onSearchTag,
}) {
  return showVenireOverlay<void>(
    context: context,
    energyFamily: VenireEnergyAccentFamily.violet,
    builder: (context) => PtiloExpressiveDialogShell(
      key: const ValueKey('ptilo_tag_workspace_dialog'),
      title: t.ptilo.tag_workbench_favorite_tags_mute_rules,
      maxWidth: 480,
      footer: Align(
        alignment: Alignment.centerRight,
        child: FilledButton(
          onPressed: () => Navigator.of(context).pop(),
          child: Text(t.ptilo.close),
        ),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        mainAxisSize: MainAxisSize.min,
        children: [
          Text(
            t.ptilo.favorite_tags_controller_favoritetags_length(
              ph1: controller.favoriteTags.length,
            ),
            style: Theme.of(context).textTheme.labelLarge
                ?.copyWith(fontWeight: FontWeight.w700),
          ),
          const SizedBox(height: 8),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              for (final tag in controller.favoriteTags)
                InputChip(
                  label: Text('#$tag'),
                  onPressed: () {
                    Navigator.of(context).pop();
                    onSearchTag(tag);
                  },
                  deleteIcon: const GlyphIcon(AppGlyphs.connections, size: 16),
                  deleteButtonTooltipMessage: '标签共现与跨源映射分析',
                  onDeleted: () {
                    Navigator.of(context).pop();
                    showPtiloTagCooccurrenceAnalysisSheet(
                      context,
                      controller: controller,
                      seedTag: tag,
                      onSearchTag: onSearchTag,
                    );
                  },
                ),
            ],
          ),
          const VenireDivider(height: 22),
          Text(
            t.ptilo.muted_tags_controller_mutedtags_length(
              ph1: controller.mutedTags.length,
            ),
            style: Theme.of(context).textTheme.labelLarge
                ?.copyWith(fontWeight: FontWeight.w700),
          ),
          const SizedBox(height: 8),
          if (controller.mutedTags.isEmpty)
            Text(t.ptilo.no_muted_tags_yet)
          else
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                for (final tag in controller.mutedTags)
                  InputChip(
                    label: Text('#$tag'),
                    onDeleted: () => controller.removeMuteTag(tag),
                  ),
              ],
            ),
        ],
      ),
    ),
  );
}

/// 1:1 对齐原版 `PtiloSubscriptionCenterDialog.kt` & `PtiloFollowingExportSheet.kt`。
Future<void> showPtiloSubscriptionCenterDialog(
  BuildContext context,
  PtiloWorkspaceController controller,
) {
  return showVenireOverlay<void>(
    context: context,
    energyFamily: VenireEnergyAccentFamily.cyan,
    builder: (context) => PtiloExpressiveDialogShell(
      key: const ValueKey('ptilo_subscription_center_dialog'),
      title: t.ptilo.subscription_center_followed_artist_export,
      maxWidth: 460,
      footer: Align(
        alignment: Alignment.centerRight,
        child: FilledButton(
          onPressed: () => Navigator.of(context).pop(),
          child: Text(t.ptilo.close),
        ),
      ),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            t.ptilo
                .on_demand_tag_pool_subscriptions_controller_localpools_length(
                  ph1: controller.localPools.length,
                ),
          ),
          const SizedBox(height: 6),
          Text(
            t.ptilo.following_feed_loaded_controller_activefollowinglist_length(
              ph1: controller.activeFollowingList.length,
            ),
          ),
          const SizedBox(height: 12),
          FilledButton.tonalIcon(
            key: const ValueKey('ptilo_following_export_btn'),
            onPressed: () {
              final ids = {
                for (final a in controller.activeFollowingList)
                  '${a.artistId}\t${a.artistName}',
              }.join('\n');
              Clipboard.setData(ClipboardData(text: ids));
              VenireToast.show(
                context,
                t.ptilo.followed_artist_list_copied_to_clipboard,
                tone: VenireTone.success,
              );
            },
            icon: const GlyphIcon(AppGlyphs.download, size: 16),
            label: Text(t.ptilo.export_followed_artist_list),
          ),
        ],
      ),
    ),
  );
}
