import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/downloads/ptilo_download_automation_section.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_download_path_planner_card.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_save_while_reading.dart';
import 'package:ptilo_flutter/features/reactions/ptilo_reaction_store.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 收藏互动与卡片按钮行为演练舞台（替代原 `bookmark.*` 11 个残留 Kotlin 原始字段）。
class PtiloBookmarkInteractionStage extends StatefulWidget {
  const PtiloBookmarkInteractionStage({super.key, required this.settingsStore});

  final PtiloSettingsStore settingsStore;

  @override
  State<PtiloBookmarkInteractionStage> createState() =>
      _PtiloBookmarkInteractionStageState();
}

class _PtiloBookmarkInteractionStageState
    extends State<PtiloBookmarkInteractionStage> {
  bool _inMyCollection = false;
  bool _starred = false;
  final List<String> _actionTrace = <String>[];

  PtiloSettingsStore get _store => widget.settingsStore;

  void _triggerBookmarkTest() {
    final privateStar = _store.boolValue('bookmark.privateStar', false);
    final showDialog = _store.boolValue('bookmark.showPixivDialog', true);
    final selectAllTags = _store.boolValue(
      'bookmark.starWithTagSelectAll',
      false,
    );
    final haptic = _store.boolValue('bookmark.likeHapticEnable', true);
    final showRelated = _store.boolValue('bookmark.showRelatedWhenStar', true);
    final autoFollow = _store.boolValue('bookmark.autoFollowAfterStar', false);
    final autoDl = _store.boolValue('bookmark.autoDownloadAfterStar', false);

    setState(() {
      _starred = !_starred;
      _actionTrace.clear();
      if (!_starred) {
        _actionTrace.add(ptiloL10n(context, '已取消收藏', 'Unbookmarked'));
        return;
      }
      _actionTrace.add(
        privateStar
            ? ptiloL10n(context, '私密收藏成功', 'Private Bookmark')
            : ptiloL10n(context, '公开收藏成功', 'Public Bookmark'),
      );
      if (showDialog) {
        _actionTrace.add(
          selectAllTags
              ? ptiloL10n(context, '弹出标签框(默认全选)', 'Tag Dialog (Select All)')
              : ptiloL10n(context, '弹出标签框', 'Tag Dialog'),
        );
      }
      if (haptic) _actionTrace.add(ptiloL10n(context, '触觉反馈', 'Haptic'));
      if (showRelated)
        _actionTrace.add(ptiloL10n(context, '插入相关推荐', 'Related'));
      if (autoFollow)
        _actionTrace.add(ptiloL10n(context, '自动关注画师', 'Auto Follow'));
      if (autoDl)
        _actionTrace.add(ptiloL10n(context, '自动加入下载', 'Auto Download'));
    });
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final privateStar = _store.boolValue('bookmark.privateStar', false);
    final showPixivDialog = _store.boolValue('bookmark.showPixivDialog', true);
    final showLike = _store.boolValue('bookmark.showLikeButton', true);
    final likeHaptic = _store.boolValue('bookmark.likeHapticEnable', true);
    final showCardStar = _store.boolValue(
      'bookmark.showIllustCardBookmarkButton',
      true,
    );
    final hideInCollection = _store.boolValue(
      'bookmark.hideStarButtonAtMyCollection',
      false,
    );
    final selectAllTags = _store.boolValue(
      'bookmark.starWithTagSelectAll',
      false,
    );
    final showRelated = _store.boolValue('bookmark.showRelatedWhenStar', true);
    final autoFollow = _store.boolValue('bookmark.autoFollowAfterStar', false);
    final autoDownload = _store.boolValue(
      'bookmark.autoDownloadAfterStar',
      false,
    );

    final starVisible = showCardStar && !(_inMyCollection && hideInCollection);

    final stage = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Row(
          children: [
            SizedBox(
              width: 112,
              height: 112,
              child: VenireStageArtworkTile(
                seed: 3,
                radius: 16,
                overlay: Stack(
                  children: [
                    if (showLike)
                      Positioned(
                        left: 6,
                        bottom: 6,
                        child: Container(
                          padding: const EdgeInsets.all(5),
                          decoration: BoxDecoration(
                            color: Colors.black.withValues(alpha: 0.52),
                            shape: BoxShape.circle,
                          ),
                          child: const GlyphIcon(
                            AppGlyphs.star,
                            fill: 1.0,
                            size: 13,
                            color: Colors.white,
                          ),
                        ),
                      ),
                    if (starVisible)
                      Positioned(
                        right: 6,
                        bottom: 6,
                        child: InkWell(
                          key: const ValueKey('bookmark_stage_star_btn'),
                          onTap: _triggerBookmarkTest,
                          child: Container(
                            padding: const EdgeInsets.all(6),
                            decoration: BoxDecoration(
                              color: _starred
                                  ? scheme.primary
                                  : Colors.black.withValues(alpha: 0.56),
                              shape: BoxShape.circle,
                            ),
                            child: VenireAutoGlyphIcon.fromIconData(
                              _starred
                                  ? Icons.favorite_rounded
                                  : Icons.favorite_border_rounded,
                              size: 14,
                              color: _starred ? scheme.onPrimary : Colors.white,
                            ),
                          ),
                        ),
                      ),
                  ],
                ),
              ),
            ),
            const SizedBox(width: 12),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    ptiloL10n(context, '互动链路实时追踪', 'Interaction Action Trace'),
                    style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
                  ),
                  const SizedBox(height: 6),
                  if (_actionTrace.isEmpty)
                    Text(
                      ptiloL10n(
                        context,
                        '点击左侧卡片爱心，实时检验收藏后的联动动作。',
                        'Tap the heart on the card to test the bookmark action chain.',
                      ),
                      style: tt.bodySmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                    )
                  else
                    Wrap(
                      key: const ValueKey('bookmark_stage_trace'),
                      spacing: 5,
                      runSpacing: 5,
                      children: [
                        for (final step in _actionTrace)
                          VenireStageStatusChip(label: step, emphasized: true),
                      ],
                    ),
                ],
              ),
            ),
          ],
        ),
      ],
    );

    final controls = Column(
      children: [
        PtiloSegmentedSwitchTile(
          tileKey: const ValueKey('bookmark_private_star'),
          index: 0,
          count: 8,
          icon: Icons.lock_outline_rounded,
          title: ptiloL10n(
            context,
            '默认私密收藏 (privateStar)',
            'Private Bookmark Default',
          ),
          value: privateStar,
          onChanged: (v) => _store.setValue('bookmark.privateStar', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 1,
          count: 8,
          icon: Icons.label_outline_rounded,
          title: ptiloL10n(context, '收藏时弹出标签分类弹窗', 'Show Pixiv Tag Dialog'),
          value: showPixivDialog,
          onChanged: (v) => _store.setValue('bookmark.showPixivDialog', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 2,
          count: 8,
          icon: Icons.done_all_rounded,
          title: ptiloL10n(
            context,
            '标签弹窗默认全选作品标签',
            'Select All Tags in Dialog',
          ),
          value: selectAllTags,
          onChanged: (v) => _store.setValue('bookmark.starWithTagSelectAll', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 3,
          count: 8,
          icon: Icons.favorite_border_rounded,
          title: ptiloL10n(
            context,
            '插画卡片显示收藏与点赞按钮',
            'Show Card Bookmark & Like',
          ),
          value: showCardStar && showLike,
          onChanged: (v) => _store.setValues({
            'bookmark.showIllustCardBookmarkButton': v,
            'bookmark.showLikeButton': v,
          }),
        ),
        PtiloSegmentedSwitchTile(
          index: 4,
          count: 8,
          icon: Icons.visibility_off_outlined,
          title: ptiloL10n(
            context,
            '「我的收藏」内隐藏卡片爱心',
            'Hide Star in My Collection',
          ),
          value: hideInCollection,
          onChanged: (v) =>
              _store.setValue('bookmark.hideStarButtonAtMyCollection', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 5,
          count: 8,
          icon: Icons.vibration_rounded,
          title: ptiloL10n(context, '点赞 / 收藏触觉反馈', 'Like / Bookmark Haptic'),
          value: likeHaptic,
          onChanged: (v) => _store.setValue('bookmark.likeHapticEnable', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 6,
          count: 8,
          icon: Icons.person_add_alt_1_outlined,
          title: ptiloL10n(
            context,
            '收藏后自动关注画师 · 插入相关推荐',
            'Auto-Follow & Related on Star',
          ),
          value: autoFollow || showRelated,
          onChanged: (v) => _store.setValues({
            'bookmark.autoFollowAfterStar': v,
            'bookmark.showRelatedWhenStar': v,
          }),
        ),
        PtiloSegmentedSwitchTile(
          tileKey: const ValueKey('bookmark_auto_download'),
          index: 7,
          count: 8,
          icon: Icons.download_outlined,
          title: ptiloL10n(context, '收藏后自动加入下载队列', 'Auto-Download After Star'),
          value: autoDownload,
          onChanged: (v) =>
              _store.setValue('bookmark.autoDownloadAfterStar', v),
        ),
      ],
    );

    return VenirePreviewStage(
      key: const ValueKey('bookmark_interaction_stage'),
      title: ptiloL10n(
        context,
        '收藏互动与卡片按钮演练台',
        'Bookmark Interaction & Card Action Studio',
      ),
      subtitle: ptiloL10n(
        context,
        '完整接管 BookmarkSettings · 点击卡片爱心实时追踪联动事件',
        'Full BookmarkSettings UI · tap card heart to trace live action chain',
      ),
      icon: Icons.favorite_rounded,
      stage: stage,
      controls: controls,
      actions: [
        VenireAnimatedPill(
          key: const ValueKey('bookmark_stage_collection_ctx'),
          label: ptiloL10n(context, '模拟「我的收藏」场景', 'Simulate My Collection'),
          selected: _inMyCollection,
          onTap: () => setState(() => _inMyCollection = !_inMyCollection),
        ),
      ],
    );
  }
}

/// 小说卡片过滤判定（与 `NovelReaderSettings.kt` 对齐）。
bool passesPtiloNovelFilter({
  required int textLength,
  required List<String> tags,
  required int minLen,
  required int maxLen,
  required int maxTagLen,
}) {
  if (minLen > 0 && textLength < minLen) return false;
  if (maxLen > 0 && textLength > maxLen) return false;
  if (maxTagLen > 0 && tags.any((t) => t.length > maxTagLen)) return false;
  return true;
}

/// 小说卡片显示、字数过滤与导出格式预览舞台（替代原 `novelReader.*` 残留 Kotlin 原始字段）。
class PtiloNovelCardAndFilterStage extends StatefulWidget {
  const PtiloNovelCardAndFilterStage({super.key, required this.settingsStore});

  final PtiloSettingsStore settingsStore;

  @override
  State<PtiloNovelCardAndFilterStage> createState() =>
      _PtiloNovelCardAndFilterStageState();
}

class _PtiloNovelCardAndFilterStageState
    extends State<PtiloNovelCardAndFilterStage> {
  static const _novels =
      <({String title, int chars, List<String> tags, List<String> zhTags})>[
        (
          title: '晨雾中的短篇手记',
          chars: 850,
          tags: ['Arknights', 'Ptilopsis'],
          zhTags: ['明日方舟', '白面鸮'],
        ),
        (
          title: '抚云间外传 · 中篇',
          chars: 4600,
          tags: ['Original', 'SciFi', 'Healing'],
          zhTags: ['原创', '科幻', '治愈'],
        ),
        (
          title: '星轨长卷 · 终章',
          chars: 22400,
          tags: ['LongFormStoryCollectionTag'],
          zhTags: ['长篇合集超长标签'],
        ),
      ];

  String? _tapTrace;

  PtiloSettingsStore get _store => widget.settingsStore;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final showTags = _store.boolValue('novelReader.showNovelCardTags', true);
    final showTrans = _store.boolValue(
      'novelReader.showNovelCardTagTranslations',
      false,
    );
    final collapseTags = _store.boolValue(
      'novelReader.collapseNovelCardTags',
      true,
    );
    final directToReader = _store.boolValue(
      'novelReader.novelListDirectToReader',
      false,
    );
    final minLen = _store.intValue('novelReader.novelFilterMinTextLength', 0);
    final maxLen = _store.intValue('novelReader.novelFilterMaxTextLength', 0);
    final maxTagLen = _store.intValue(
      'novelReader.novelFilterMaxTagNameLength',
      0,
    );
    final exportFmt = _store.stringValue(
      'novelReader.defaultNovelExportFormat',
      'TXT',
    );

    final passed = _novels
        .where(
          (n) => passesPtiloNovelFilter(
            textLength: n.chars,
            tags: n.tags,
            minLen: minLen,
            maxLen: maxLen,
            maxTagLen: maxTagLen,
          ),
        )
        .toList(growable: false);

    final stage = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            VenireStageStatusChip(
              label: ptiloL10n(
                context,
                '通过 ${passed.length}/${_novels.length}',
                'Passed ${passed.length}/${_novels.length}',
              ),
              icon: Icons.menu_book_rounded,
              emphasized: true,
            ),
            VenireStageStatusChip(
              label: directToReader
                  ? ptiloL10n(context, '点卡直达阅读', 'Direct Reader')
                  : ptiloL10n(context, '点卡进详情', 'Open Detail'),
              icon: Icons.touch_app_rounded,
            ),
            VenireStageStatusChip(
              label:
                  '${ptiloL10n(context, '导出', 'Export')}: ${exportFmt.isEmpty ? 'TXT' : exportFmt}',
              icon: Icons.file_download_outlined,
            ),
          ],
        ),
        const SizedBox(height: 10),
        for (final n in _novels) ...[
          Builder(
            builder: (context) {
              final ok = passed.contains(n);
              final visibleTags = showTrans ? n.zhTags : n.tags;
              final displayTags = collapseTags
                  ? visibleTags.take(2).toList()
                  : visibleTags;
              return Padding(
                padding: const EdgeInsets.only(bottom: 6),
                child: InkWell(
                  key: ValueKey('novel_stage_card_${n.chars}'),
                  borderRadius: BorderRadius.circular(12),
                  onTap: () => setState(() {
                    _tapTrace = directToReader
                        ? ptiloL10n(
                            context,
                            '直达阅读器打开《${n.title}》',
                            'Opened "${n.title}" directly in Reader',
                          )
                        : ptiloL10n(
                            context,
                            '进入详情页查看《${n.title}》',
                            'Opened "${n.title}" Detail Page',
                          );
                  }),
                  child: Container(
                    padding: const EdgeInsets.all(10),
                    decoration: BoxDecoration(
                      color: ok
                          ? scheme.surfaceBright
                          : scheme.errorContainer.withValues(alpha: 0.35),
                      borderRadius: BorderRadius.circular(12),
                    ),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Row(
                          children: [
                            Expanded(
                              child: Text(
                                n.title,
                                style: tt.labelLarge?.copyWith(
                                  fontWeight: FontWeight.w700,
                                  decoration: ok
                                      ? null
                                      : TextDecoration.lineThrough,
                                ),
                              ),
                            ),
                            Text(
                              '${n.chars} ${ptiloL10n(context, '字', 'chars')}',
                              style: tt.labelSmall?.copyWith(
                                color: ok ? scheme.primary : scheme.error,
                                fontWeight: FontWeight.w700,
                              ),
                            ),
                          ],
                        ),
                        if (showTags) ...[
                          const SizedBox(height: 4),
                          Wrap(
                            spacing: 4,
                            runSpacing: 4,
                            children: [
                              for (final tag in displayTags)
                                VenireStageStatusChip(label: '#$tag'),
                            ],
                          ),
                        ],
                      ],
                    ),
                  ),
                ),
              );
            },
          ),
        ],
        if (_tapTrace != null)
          Text(
            _tapTrace!,
            key: const ValueKey('novel_stage_tap_trace'),
            style: tt.labelSmall?.copyWith(
              color: scheme.primary,
              fontWeight: FontWeight.w700,
            ),
          ),
      ],
    );

    final controls = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        PtiloSegmentedSwitchTile(
          tileKey: const ValueKey('novel_card_show_tags'),
          index: 0,
          count: 4,
          icon: Icons.sell_outlined,
          title: ptiloL10n(context, '小说卡片显示标签', 'Show Novel Card Tags'),
          value: showTags,
          onChanged: (v) => _store.setValue('novelReader.showNovelCardTags', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 1,
          count: 4,
          icon: Icons.translate_rounded,
          title: ptiloL10n(context, '卡片标签优先显示翻译', 'Show Translated Novel Tags'),
          value: showTrans,
          onChanged: (v) =>
              _store.setValue('novelReader.showNovelCardTagTranslations', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 2,
          count: 4,
          icon: Icons.unfold_less_rounded,
          title: ptiloL10n(context, '折叠过长的小说卡片标签', 'Collapse Novel Card Tags'),
          value: collapseTags,
          onChanged: (v) =>
              _store.setValue('novelReader.collapseNovelCardTags', v),
        ),
        PtiloSegmentedSwitchTile(
          tileKey: const ValueKey('novel_direct_to_reader'),
          index: 3,
          count: 4,
          icon: Icons.flash_on_rounded,
          title: ptiloL10n(context, '小说列表点击直达阅读器', 'List Tap Direct to Reader'),
          value: directToReader,
          onChanged: (v) =>
              _store.setValue('novelReader.novelListDirectToReader', v),
        ),
        const SizedBox(height: 8),
        PtiloLabeledSliderRow(
          sliderKey: const ValueKey('novel_min_len_slider'),
          label: ptiloL10n(context, '最小字数过滤', 'Min Text Length Filter'),
          valueText: minLen == 0 ? ptiloL10n(context, '不限', 'Off') : '$minLen',
          value: minLen.toDouble(),
          min: 0,
          max: 10000,
          divisions: 10,
          onChanged: (v) => _store.setValue(
            'novelReader.novelFilterMinTextLength',
            v.round(),
          ),
        ),
        PtiloLabeledSliderRow(
          label: ptiloL10n(context, '最大字数过滤（0 为不限）', 'Max Text Length (0=Off)'),
          valueText: maxLen == 0 ? ptiloL10n(context, '不限', 'Off') : '$maxLen',
          value: maxLen.toDouble(),
          min: 0,
          max: 30000,
          divisions: 10,
          onChanged: (v) => _store.setValue(
            'novelReader.novelFilterMaxTextLength',
            v.round(),
          ),
        ),
        PtiloLabeledSliderRow(
          label: ptiloL10n(context, '单标签最大字符数（0 为不限）', 'Max Tag Name Length'),
          valueText: maxTagLen == 0
              ? ptiloL10n(context, '不限', 'Off')
              : '$maxTagLen',
          value: maxTagLen.toDouble(),
          min: 0,
          max: 30,
          divisions: 6,
          onChanged: (v) => _store.setValue(
            'novelReader.novelFilterMaxTagNameLength',
            v.round(),
          ),
        ),
        const SizedBox(height: 8),
        PtiloConnectedPillGroup<String>(
          keyPrefix: 'novel_export_fmt',
          selectedValue: exportFmt.isEmpty ? 'TXT' : exportFmt,
          onSelected: (v) =>
              _store.setValue('novelReader.defaultNovelExportFormat', v),
          options: const [
            (value: 'TXT', label: 'TXT', icon: null),
            (value: 'EPUB', label: 'EPUB', icon: null),
            (value: 'MD', label: 'Markdown', icon: null),
          ],
        ),
      ],
    );

    return VenirePreviewStage(
      key: const ValueKey('novel_card_filter_stage'),
      title: ptiloL10n(
        context,
        '小说卡片展示、字数过滤与导出工坊',
        'Novel Card, Length Filter & Export Studio',
      ),
      subtitle: ptiloL10n(
        context,
        '完整接管 NovelReaderSettings · 点击样例卡片测试直达阅读器',
        'Full NovelReaderSettings UI · tap sample cards to test filter & direct reader',
      ),
      icon: Icons.auto_stories_rounded,
      stage: stage,
      controls: controls,
      showTestHint: false,
    );
  }
}

/// 根据下载配置与当前路径模板实时推导输出路径（与 Kotlin `DownloadSettings` 路径规划一致）。
String resolvePtiloPreviewDownloadPath(PtiloSettingsStore store) {
  final tpl = store.stringValue(
    'download.pathTemplate',
    '{id}_{title}_p{page}.{ext}',
  );
  return buildPtiloPathPreview(tpl, settingsStore: store).fullPath;
}

/// 下载管线、日期分组、自动快照与缓存配额工坊（替代原 `download.*` 39 个残留 Kotlin 原始字段）。
class PtiloDownloadPipelineStage extends StatefulWidget {
  const PtiloDownloadPipelineStage({
    super.key,
    required this.settingsStore,
    this.siteIds = const [],
    this.workspaceController,
  });

  final PtiloSettingsStore settingsStore;
  final List<String> siteIds;
  final PtiloWorkspaceController? workspaceController;

  @override
  State<PtiloDownloadPipelineStage> createState() =>
      _PtiloDownloadPipelineStageState();
}

class _PtiloDownloadPipelineStageState
    extends State<PtiloDownloadPipelineStage> {
  List<String> _pipelineLog = const [];

  PtiloSettingsStore get _store => widget.settingsStore;

  void _simulateDownload() {
    final catalog = PtiloReactionScope.maybeOf(context)?.catalog;
    final steps = <String>[
      resolvePtiloPreviewDownloadPath(_store),
      if (_store.boolValue('download.directDownloadAllImage', true))
        ptiloL10n(context, '多图一次性拉取全部页', 'Fetch all pages'),
      if (_store.boolValue('download.writeTagsToImageExif', true))
        ptiloL10n(context, '写入 Pixiv 标签至 EXIF', 'Write tags to EXIF'),
      if (_store.boolValue('download.autoExportIllustCaption', true))
        ptiloL10n(context, '同步导出简介 .txt', 'Export caption .txt'),
      if (_store.boolValue('download.autoPostLikeWhenDownload', false))
        ptiloL10n(context, '自动向作品点赞', 'Auto post like'),
      ...describePtiloDownloadAutomationSteps(
        context,
        _store,
        catalog: catalog,
      ),
      if (_store.boolValue('download.silentDownload', false))
        ptiloL10n(context, '静默后台完成', 'Silent background'),
    ];
    setState(() => _pipelineLog = steps);
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final dateMode = _store.stringValue('download.dateGroupingMode', 'NONE');
    final dateSource = _store.stringValue(
      'download.dateGroupingSource',
      'DOWNLOADED',
    );
    final subfolder = _store.boolValue('download.createIllustSubfolder', false);
    final directAll = _store.boolValue('download.directDownloadAllImage', true);
    final writeExif = _store.boolValue('download.writeTagsToImageExif', true);
    final exportCaption = _store.boolValue(
      'download.autoExportIllustCaption',
      true,
    );
    final silentDl = _store.boolValue('download.silentDownload', false);
    final longPressDl = _store.boolValue(
      'download.illustLongPressDownload',
      false,
    );
    final autoLike = _store.boolValue(
      'download.autoPostLikeWhenDownload',
      false,
    );
    final snapshotBookmark = _store.boolValue(
      'download.autoSnapshotOnBookmark',
      false,
    );
    final snapshotMaxMb = _store.intValue('download.autoSnapshotMaxMb', 200);
    final imageCacheMb = _store.intValue('download.imageCacheMaxMb', 250);
    final origCacheMb = _store.intValue(
      'download.originalImageCacheMaxMb',
      1024,
    );
    final previewPath = resolvePtiloPreviewDownloadPath(_store);
    final totalBudgetMb = snapshotMaxMb + imageCacheMb + origCacheMb;

    final stage = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Container(
          width: double.infinity,
          padding: const EdgeInsets.all(10),
          decoration: BoxDecoration(
            color: scheme.surfaceBright,
            borderRadius: BorderRadius.circular(12),
          ),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                ptiloL10n(context, '实时推导落盘路径', 'Live Output Path'),
                style: tt.labelSmall?.copyWith(color: scheme.onSurfaceVariant),
              ),
              const SizedBox(height: 3),
              Text(
                previewPath,
                key: const ValueKey('download_stage_preview_path'),
                style: tt.labelMedium?.copyWith(
                  color: scheme.primary,
                  fontWeight: FontWeight.w800,
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 8),
        Wrap(
          spacing: 6,
          runSpacing: 6,
          children: [
            VenireStageStatusChip(
              label:
                  '${ptiloL10n(context, '总缓存预算', 'Total Budget')}: ${totalBudgetMb}MB',
              icon: Icons.storage_rounded,
              emphasized: true,
            ),
            if (writeExif)
              const VenireStageStatusChip(
                label: 'EXIF Tags',
                icon: Icons.sell_rounded,
              ),
            if (snapshotBookmark)
              VenireStageStatusChip(
                label: ptiloL10n(context, '收藏自动快照', 'Bookmark Snapshot'),
                icon: Icons.photo_camera_back_rounded,
              ),
            for (final step in describePtiloDownloadAutomationSteps(
              context,
              _store,
              catalog: PtiloReactionScope.maybeOf(context)?.catalog,
            ))
              VenireStageStatusChip(
                label: step,
                icon: Icons.auto_awesome_rounded,
              ),
          ],
        ),
        if (_pipelineLog.isNotEmpty) ...[
          const SizedBox(height: 8),
          Wrap(
            key: const ValueKey('download_stage_pipeline_log'),
            spacing: 5,
            runSpacing: 5,
            children: [
              for (final step in _pipelineLog)
                VenireStageStatusChip(label: step),
            ],
          ),
        ],
      ],
    );

    final controls = Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          ptiloL10n(context, '按日期自动分子目录', 'Date Subfolder Grouping'),
          style: tt.labelLarge?.copyWith(fontWeight: FontWeight.w800),
        ),
        const SizedBox(height: 6),
        PtiloConnectedPillGroup<String>(
          keyPrefix: 'dl_date_group',
          expand: false,
          selectedValue: dateMode,
          onSelected: (v) => _store.setValue('download.dateGroupingMode', v),
          options: [
            (
              value: 'NONE',
              label: ptiloL10n(context, '不分组', 'None'),
              icon: null,
            ),
            (
              value: 'YEAR',
              label: ptiloL10n(context, '按年', 'Year'),
              icon: null,
            ),
            (
              value: 'YEAR_MONTH',
              label: ptiloL10n(context, '按年月', 'Year/Mo'),
              icon: null,
            ),
            (
              value: 'YEAR_MONTH_DAY',
              label: ptiloL10n(context, '按年月日', 'Y/M/D'),
              icon: null,
            ),
          ],
        ),
        if (dateMode != 'NONE') ...[
          const SizedBox(height: 8),
          PtiloConnectedPillGroup<String>(
            keyPrefix: 'dl_date_source',
            selectedValue: dateSource,
            onSelected: (v) =>
                _store.setValue('download.dateGroupingSource', v),
            options: [
              (
                value: 'DOWNLOADED',
                label: ptiloL10n(context, '按下载日期', 'Download Date'),
                icon: null,
              ),
              (
                value: 'CREATED',
                label: ptiloL10n(context, '按投稿日期', 'Created Date'),
                icon: null,
              ),
            ],
          ),
        ],
        const SizedBox(height: 10),
        PtiloSegmentedSwitchTile(
          tileKey: const ValueKey('dl_create_subfolder'),
          index: 0,
          count: 7,
          icon: Icons.create_new_folder_outlined,
          title: ptiloL10n(
            context,
            '多图作品独立建子目录',
            'Create Per-Artwork Subfolder',
          ),
          value: subfolder,
          onChanged: (v) =>
              _store.setValue('download.createIllustSubfolder', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 1,
          count: 7,
          icon: Icons.collections_outlined,
          title: ptiloL10n(context, '一键直下全部多图', 'Direct Download All Pages'),
          value: directAll,
          onChanged: (v) =>
              _store.setValue('download.directDownloadAllImage', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 2,
          count: 7,
          icon: Icons.sell_outlined,
          title: ptiloL10n(
            context,
            '写入作品标签到图片 EXIF',
            'Write Tags to Image EXIF',
          ),
          value: writeExif,
          onChanged: (v) => _store.setValue('download.writeTagsToImageExif', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 3,
          count: 7,
          icon: Icons.description_outlined,
          title: ptiloL10n(
            context,
            '同步导出作品简介文本',
            'Auto-Export Artwork Caption',
          ),
          value: exportCaption,
          onChanged: (v) =>
              _store.setValue('download.autoExportIllustCaption', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 4,
          count: 7,
          icon: Icons.notifications_off_outlined,
          title: ptiloL10n(
            context,
            '静默下载 · 长按插画快捷下载',
            'Silent & Long-Press Download',
          ),
          value: silentDl || longPressDl,
          onChanged: (v) => _store.setValues({
            'download.silentDownload': v,
            'download.illustLongPressDownload': v,
          }),
        ),
        PtiloSegmentedSwitchTile(
          index: 5,
          count: 7,
          icon: Icons.thumb_up_alt_outlined,
          title: ptiloL10n(context, '下载时自动点赞作品', 'Auto-Like on Download'),
          value: autoLike,
          onChanged: (v) =>
              _store.setValue('download.autoPostLikeWhenDownload', v),
        ),
        PtiloSegmentedSwitchTile(
          index: 6,
          count: 7,
          icon: Icons.photo_camera_back_outlined,
          title: ptiloL10n(context, '收藏时自动本地快照留存', 'Auto Snapshot on Bookmark'),
          value: snapshotBookmark,
          onChanged: (v) =>
              _store.setValue('download.autoSnapshotOnBookmark', v),
        ),
        const SizedBox(height: 12),
        PtiloDownloadAutomationSettingsSection(settingsStore: _store),
        const SizedBox(height: 12),
        PtiloSaveWhileReadingSettingsSection(
          settingsStore: _store,
          siteIds: widget.siteIds,
          onToggle: widget.workspaceController == null
              ? null
              : (sourceId, enabled) =>
                    widget.workspaceController!.setSaveWhileReadingEnabled(
                      sourceId,
                      enabled,
                      settingsStore: _store,
                    ),
        ),
        const SizedBox(height: 8),
        PtiloLabeledSliderRow(
          label: ptiloL10n(context, '快照缓存上限', 'Snapshot Cache Cap'),
          valueText: '${snapshotMaxMb}MB',
          value: snapshotMaxMb.toDouble(),
          min: 50,
          max: 1000,
          divisions: 19,
          onChanged: (v) =>
              _store.setValue('download.autoSnapshotMaxMb', v.round()),
        ),
        PtiloLabeledSliderRow(
          label: ptiloL10n(context, '缩略图与原图缓存配额', 'Original Image Cache Cap'),
          valueText: '${imageCacheMb}MB / ${origCacheMb}MB',
          value: origCacheMb.toDouble(),
          min: 256,
          max: 4096,
          divisions: 15,
          onChanged: (v) =>
              _store.setValue('download.originalImageCacheMaxMb', v.round()),
        ),
      ],
    );

    return VenirePreviewStage(
      key: const ValueKey('download_pipeline_stage'),
      title: ptiloL10n(
        context,
        '下载管线、日期分组与缓存配额工坊',
        'Download Pipeline, Date Grouping & Cache Studio',
      ),
      subtitle: ptiloL10n(
        context,
        '完整接管 DownloadSettings · 实时推导路径并演练下载管线',
        'Full DownloadSettings UI · live path planner & pipeline simulator',
      ),
      icon: Icons.downloading_rounded,
      stage: stage,
      controls: controls,
      actions: [
        FilledButton.tonalIcon(
          key: const ValueKey('download_stage_simulate_btn'),
          onPressed: _simulateDownload,
          icon: const GlyphIcon(AppGlyphs.play, fill: 1.0, size: 16),
          label: Text(ptiloL10n(context, '模拟下载管线', 'Simulate Pipeline')),
        ),
      ],
    );
  }
}
