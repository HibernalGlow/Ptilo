import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/detail/translation/ptilo_detail_translation_scope.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/features/quick_review/ptilo_quick_review_presentation.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_bento_interaction_tiles.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_bento_visual_tiles.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/core/ptilo_glyph_icons.dart';
import 'package:ptilo_flutter/core/ptilo_vector_icons.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// MD3E 非对称 Bento 设置首页（零单调长横条堆叠）：
/// - Row 1-2：非对称 Hero 拼图（左 1.06 画框画廊大卡 + 右 0.94 主题雕塑卡 & 阅读器九宫格卡，高 254dp）；
/// - Row 3：导航与气泡线框预览 + 外观与详情线框预览（高 136dp）；
/// - Row 4：非对称回顾组合（左 1.12 快速回顾双卡 + 右 0.88 卡片栈回顾空间层叠，高 132dp）；
/// - Row 5：非对称交互组合（左 0.94 通知与脉搏微胶囊 + 右 1.06 手势命令轨迹画布，高 118dp）；
/// - Row 6：3 列 Expressive 异形徽章方卡（浏览过滤 / 翻译与 AI / 收藏与屏蔽，高 106dp）；
/// - 分组标题「连接、存储与系统」：
///   - Row 7：网络与直连 + 下载配置（高 110dp）；
///   - Row 8：3 列系统异形方卡（多图源与 Booru / 权限中心 / 调试与性能，高 108dp）；
///   - Row 9：同步与备份 + 关于 Ptilo（高 78dp）。
class PtiloSettingsBentoHome extends StatelessWidget {
  const PtiloSettingsBentoHome({
    super.key,
    required this.controller,
    required this.settingsStore,
    required this.selectedSection,
    required this.showSelectionHighlight,
    required this.onSelectSection,
  });

  final PtiloWorkspaceController controller;
  final PtiloSettingsStore settingsStore;
  final PtiloSettingSection selectedSection;
  final bool showSelectionHighlight;
  final ValueChanged<PtiloSettingSection> onSelectSection;

  bool _isSelected(PtiloSettingSection sec) =>
      showSelectionHighlight && selectedSection == sec;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final shell = VenireShellScope.maybeOf(context);
    final presetName =
        shell?.preset.label(VenireUiStringsScope.of(context)) ??
        t.ptilo.ptilopsis;
    final isDark = shell?.isDarkMode ?? false;
    final blackTheme = settingsStore.boolValue('appearance.blackTheme', false);
    final pulseEnabled = settingsStore.boolValue(
      'navigation.pulseHubEnabled',
      true,
    );
    final pulseAuto = settingsStore.boolValue(
      'navigation.pulseHubAutoCarousel',
      true,
    );
    final pulseInterval = settingsStore.intValue(
      'navigation.pulseHubCarouselIntervalSeconds',
      6,
    );
    final stackEnabled =
        ptiloQuickReviewPresentation(settingsStore, controller.quickReview) ==
        'stack';
    final autoAdvance = settingsStore.boolValue(
      'ptiloExtensions.completeBatchAdvances',
      true,
    );
    final bubblesOn = settingsStore.boolValue(
      'navigation.quickReviewInBubble',
      true,
    );
    final directConnect = settingsStore.boolValue(
      'network.directConnect',
      settingsStore.boolValue('network.direct_connect', true),
    );
    final secureDns = settingsStore.boolValue(
      'network.useSecureDns',
      settingsStore.boolValue('network.secure_dns', true),
    );
    final concurrent = settingsStore.intValue('download.concurrent', 3);
    final ugoiraFmt = settingsStore.stringValue(
      'download.ugoiraSaveFormat',
      'GIF',
    );
    final r18Split = settingsStore.boolValue('download.r18DivideSave', false);
    final aiSplit = settingsStore.boolValue(
      'download.AIDivideSave',
      settingsStore.boolValue('download.aiDivideSave', false),
    );
    final enabledExternalCount = controller.inheritedExternalSources
        .where(
          (s) =>
              controller.sourceRegistry.credentialsFor(s.descriptor.id).enabled,
        )
        .length;
    final activeFilterCount = [
      settingsStore.boolValue('browsing.filterRankBookmarked', false),
      settingsStore.boolValue('browsing.filterRecmdBookmarked', false),
      settingsStore.boolValue('browsing.searchFilterBookmarked', false),
      settingsStore.boolValue(
        'bookmark.filterComment',
        settingsStore.boolValue('browsing.filterComment', false),
      ),
    ].where((v) => v).length;

    return ListView(
      key: const ValueKey('ptilo_settings_bento_home'),
      restorationId: 'settings_home_scroll',
      padding: const EdgeInsets.fromLTRB(16, 8, 16, 110),
      children: [
        // Row 1-2: 非对称 MD3E Hero 拼图（254dp）
        SizedBox(
          height: 254,
          child: Row(
            children: [
              Expanded(
                flex: 106,
                child: PtiloCardsHeroBentoTile(
                  key: const ValueKey('bento_tile_cards'),
                  controller: controller,
                  settingsStore: settingsStore,
                  selected: _isSelected(PtiloSettingSection.cards),
                  onTap: () => onSelectSection(PtiloSettingSection.cards),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                flex: 94,
                child: Column(
                  children: [
                    Expanded(
                      child: PtiloThemeBentoTile(
                        key: const ValueKey('bento_tile_theme'),
                        presetName: presetName,
                        isDark: isDark,
                        blackTheme: blackTheme,
                        selected: _isSelected(PtiloSettingSection.theme),
                        onTap: () => onSelectSection(PtiloSettingSection.theme),
                      ),
                    ),
                    const SizedBox(height: 12),
                    Expanded(
                      child: PtiloReaderBentoTile(
                        key: const ValueKey('bento_tile_reader'),
                        settingsStore: settingsStore,
                        selected: _isSelected(PtiloSettingSection.reader),
                        onTap: () =>
                            onSelectSection(PtiloSettingSection.reader),
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 12),
        // Row 3: 导航与气泡 + 外观与详情（136dp）
        SizedBox(
          height: 136,
          child: Row(
            children: [
              Expanded(
                child: PtiloNavigationBentoTile(
                  key: const ValueKey('bento_tile_navigation'),
                  bubblesOn: bubblesOn,
                  selected: _isSelected(PtiloSettingSection.navigation),
                  onTap: () => onSelectSection(PtiloSettingSection.navigation),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: PtiloAppearanceBentoTile(
                  key: const ValueKey('bento_tile_appearance'),
                  settingsStore: settingsStore,
                  selected: _isSelected(PtiloSettingSection.appearance),
                  onTap: () => onSelectSection(PtiloSettingSection.appearance),
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 12),
        // Row 4: 非对称回顾组合 — 快速回顾 (112) + 卡片栈回顾 (88)（132dp）
        SizedBox(
          height: 132,
          child: Row(
            children: [
              Expanded(
                flex: 112,
                child: PtiloQuickReviewBentoTile(
                  key: const ValueKey('bento_tile_quick_review'),
                  autoAdvance: autoAdvance,
                  selected: _isSelected(PtiloSettingSection.quickReview),
                  onTap: () => onSelectSection(PtiloSettingSection.quickReview),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                flex: 88,
                child: PtiloStackReviewBentoTile(
                  key: const ValueKey('bento_tile_stack_review'),
                  stackEnabled: stackEnabled,
                  selected: _isSelected(PtiloSettingSection.stackReview),
                  onTap: () => onSelectSection(PtiloSettingSection.stackReview),
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 12),
        // Row 5: 非对称交互组合 — 通知与脉搏中枢 (94) + 手势命令 (106)（118dp）
        SizedBox(
          height: 118,
          child: Row(
            children: [
              Expanded(
                flex: 94,
                child: PtiloPulseHubBentoTile(
                  key: const ValueKey('bento_tile_pulse_hub'),
                  pulseEnabled: pulseEnabled,
                  pulseAuto: pulseAuto,
                  pulseInterval: pulseInterval,
                  selected: _isSelected(PtiloSettingSection.pulseHub),
                  onTap: () => onSelectSection(PtiloSettingSection.pulseHub),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                flex: 106,
                child: PtiloGestureCommandsBentoTile(
                  key: const ValueKey('bento_tile_gesture_commands'),
                  bindingCount: controller.gestureBindings.length,
                  selected: _isSelected(PtiloSettingSection.gestureCommands),
                  onTap: () =>
                      onSelectSection(PtiloSettingSection.gestureCommands),
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 12),
        // Row 6: 3 列 Expressive 异形徽章方卡（106dp）
        SizedBox(
          height: 106,
          child: Row(
            children: [
              Expanded(
                child: _CompactTrioTile(
                  key: const ValueKey('bento_tile_browse'),
                  icon: Icons.bookmark_rounded,
                  shape: M3EShapeKind.clover4Leaf,
                  title: t.ptilo.browse_filter,
                  caption: activeFilterCount > 0
                      ? t.ptilo.activefiltercount_filters_on(
                          ph1: activeFilterCount,
                        )
                      : t.ptilo.footprints_bookmarks,
                  bg: scheme.secondaryContainer,
                  fg: scheme.onSecondaryContainer,
                  selected: _isSelected(PtiloSettingSection.browse),
                  onTap: () => onSelectSection(PtiloSettingSection.browse),
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: _CompactTrioTile(
                  key: const ValueKey('bento_tile_ai_translate'),
                  icon: Icons.bolt_rounded,
                  shape: M3EShapeKind.softBurst,
                  title: t.ptilo.translation_ai,
                  caption: PtiloContentTranslationSettings(settingsStore).label(context),
                  bg: scheme.tertiaryContainer,
                  fg: scheme.onTertiaryContainer,
                  selected: _isSelected(PtiloSettingSection.aiTranslate),
                  onTap: () => onSelectSection(PtiloSettingSection.aiTranslate),
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: _CompactTrioTile(
                  key: const ValueKey('bento_tile_mute'),
                  icon: Icons.gavel_rounded,
                  shape: M3EShapeKind.cookie7Sided,
                  title: t.ptilo.bookmarks_mutes,
                  caption: controller.mutedTags.isNotEmpty
                      ? t.ptilo.controller_mutedtags_length_mutes(
                          ph1: controller.mutedTags.length,
                        )
                      : t.ptilo.tags_artists_artworks,
                  bg: scheme.errorContainer,
                  fg: scheme.onErrorContainer,
                  selected: _isSelected(PtiloSettingSection.mute),
                  onTap: () => onSelectSection(PtiloSettingSection.mute),
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 18),
        Padding(
          padding: const EdgeInsets.only(left: 8, bottom: 10),
          child: Text(
            t.ptilo.connection_storage_system,
            style: Theme.of(context).textTheme.titleSmall
                ?.copyWith(color: scheme.primary, fontWeight: FontWeight.w800),
          ),
        ),
        // Row 7: 网络与直连 + 下载配置（110dp）
        SizedBox(
          height: 110,
          child: Row(
            children: [
              Expanded(
                child: BentoTileSurface(
                  key: const ValueKey('bento_tile_network'),
                  selected: _isSelected(PtiloSettingSection.network),
                  onTap: () => onSelectSection(PtiloSettingSection.network),
                  child: Padding(
                    padding: const EdgeInsets.all(14),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      mainAxisAlignment: MainAxisAlignment.spaceBetween,
                      children: [
                        Row(
                          children: [
                            _BadgeIcon(
                              icon: Icons.public_rounded,
                              shape: M3EShapeKind.cookie9Sided,
                              bg: scheme.primaryContainer,
                              fg: scheme.onPrimaryContainer,
                              size: 36,
                              selected: _isSelected(
                                PtiloSettingSection.network,
                              ),
                            ),
                            const SizedBox(width: 6),
                            Expanded(
                              child: Align(
                                alignment: Alignment.centerRight,
                                child: FittedBox(
                                  fit: BoxFit.scaleDown,
                                  alignment: Alignment.centerRight,
                                  child: _MiniPill(
                                    '${directConnect ? '直连开' : t.ptilo.direct_off}${secureDns ? ' · DoH' : ''}',
                                    directConnect
                                        ? scheme.primary
                                        : scheme.surfaceContainerHighest,
                                    directConnect
                                        ? scheme.onPrimary
                                        : scheme.onSurfaceVariant,
                                  ),
                                ),
                              ),
                            ),
                          ],
                        ),
                        Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              '网络与直连',
                              maxLines: 1,
                              style: Theme.of(context).textTheme.titleMedium
                                  ?.copyWith(fontWeight: FontWeight.w800),
                            ),
                            Text(
                              controller.directNetworkConfig.mode.label,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: Theme.of(context).textTheme.labelSmall
                                  ?.copyWith(color: scheme.onSurfaceVariant),
                            ),
                          ],
                        ),
                      ],
                    ),
                  ),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: BentoTileSurface(
                  key: const ValueKey('bento_tile_download'),
                  selected: _isSelected(PtiloSettingSection.download),
                  onTap: () => onSelectSection(PtiloSettingSection.download),
                  child: Padding(
                    padding: const EdgeInsets.all(14),
                    child: Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      mainAxisAlignment: MainAxisAlignment.spaceBetween,
                      children: [
                        Row(
                          children: [
                            _BadgeIcon(
                              icon: Icons.folder_rounded,
                              shape: M3EShapeKind.arch,
                              bg: scheme.secondaryContainer,
                              fg: scheme.onSecondaryContainer,
                              size: 36,
                              selected: _isSelected(
                                PtiloSettingSection.download,
                              ),
                            ),
                            const SizedBox(width: 6),
                            Expanded(
                              child: Align(
                                alignment: Alignment.centerRight,
                                child: FittedBox(
                                  fit: BoxFit.scaleDown,
                                  alignment: Alignment.centerRight,
                                  child: _MiniPill(
                                    t.ptilo.concurrent_threads_ugoirafmt(
                                      ph1: concurrent,
                                      ph2: ugoiraFmt,
                                    ),
                                    scheme.secondaryContainer,
                                    scheme.onSecondaryContainer,
                                  ),
                                ),
                              ),
                            ),
                          ],
                        ),
                        Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Text(
                              t.ptilo.download_config,
                              maxLines: 1,
                              style: Theme.of(context).textTheme.titleMedium
                                  ?.copyWith(fontWeight: FontWeight.w800),
                            ),
                            Text(
                              (r18Split || aiSplit)
                                  ? t.ptilo.category_routing_save_enabled
                                  : t.ptilo.directory_naming_templates_ugoira,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                              style: Theme.of(context).textTheme.labelSmall
                                  ?.copyWith(color: scheme.onSurfaceVariant),
                            ),
                          ],
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 12),
        // Row 8: 3 列系统异形方卡 — 多图源与 Booru / 权限中心 / 调试与性能（108dp）
        SizedBox(
          height: 108,
          child: Row(
            children: [
              Expanded(
                child: _CompactTrioTile(
                  key: const ValueKey('bento_tile_booru_sources'),
                  icon: Icons.hub_rounded,
                  shape: M3EShapeKind.clover4Leaf,
                  title: t.ptilo.multi_source_booru,
                  caption: enabledExternalCount > 0
                      ? t.ptilo.enabledexternalcount_sites_enabled(
                          ph1: enabledExternalCount,
                        )
                      : t.ptilo.not_enabled,
                  bg: scheme.primaryContainer,
                  fg: scheme.onPrimaryContainer,
                  selected: _isSelected(PtiloSettingSection.booruSources),
                  onTap: () =>
                      onSelectSection(PtiloSettingSection.booruSources),
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: _CompactTrioTile(
                  key: const ValueKey('bento_tile_permissions'),
                  icon: Icons.verified_user_rounded,
                  shape: M3EShapeKind.sunny,
                  title: PtiloSettingSection.permissions.titleT,
                  caption: LocaleSettings.currentLocale == AppLocale.enUs
                      ? 'All Files'
                      : '存储 · 通知',
                  bg: scheme.secondaryContainer,
                  fg: scheme.onSecondaryContainer,
                  selected: _isSelected(PtiloSettingSection.permissions),
                  onTap: () => onSelectSection(PtiloSettingSection.permissions),
                ),
              ),
              const SizedBox(width: 10),
              Expanded(
                child: _CompactTrioTile(
                  key: const ValueKey('bento_tile_diagnostics'),
                  icon: Icons.bug_report_rounded,
                  shape: M3EShapeKind.softBurst,
                  title: PtiloSettingSection.diagnostics.titleT,
                  caption: LocaleSettings.currentLocale == AppLocale.enUs
                      ? 'Logs · Perf'
                      : '日志 · 性能',
                  bg: scheme.tertiaryContainer,
                  fg: scheme.onTertiaryContainer,
                  selected: _isSelected(PtiloSettingSection.diagnostics),
                  onTap: () => onSelectSection(PtiloSettingSection.diagnostics),
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: 12),
        // Row 8.5: Fushi 播放器独立测试台宽幅卡（86dp）
        SizedBox(
          height: 86,
          child: BentoTileSurface(
            key: const ValueKey('bento_tile_fushi_media'),
            cornerRadius: 24,
            selected: _isSelected(PtiloSettingSection.fushiMedia),
            onTap: () => onSelectSection(PtiloSettingSection.fushiMedia),
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 10),
              child: Row(
                children: [
                  _BadgeIcon(
                    icon: Icons.smart_display_rounded,
                    shape: M3EShapeKind.cookie7Sided,
                    bg: scheme.primaryContainer,
                    fg: scheme.onPrimaryContainer,
                    size: 40,
                    selected: _isSelected(PtiloSettingSection.fushiMedia),
                  ),
                  const SizedBox(width: 12),
                  Expanded(
                    child: Column(
                      mainAxisAlignment: MainAxisAlignment.center,
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Text(
                          PtiloSettingSection.fushiMedia.titleT,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: Theme.of(context).textTheme.titleSmall
                              ?.copyWith(fontWeight: FontWeight.w800),
                        ),
                        Text(
                          LocaleSettings.currentLocale == AppLocale.enUs
                              ? 'Stream URL · Local Video · libmpv'
                              : '流媒体直链 · 本地视频 · 独立内核测试',
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: Theme.of(context).textTheme.labelSmall
                              ?.copyWith(color: scheme.onSurfaceVariant),
                        ),
                      ],
                    ),
                  ),
                  const SizedBox(width: 8),
                  _MiniPill(
                    settingsStore.stringValue(
                              'media.playerBackend',
                              'fushi',
                            ) ==
                            'rossi'
                        ? 'Rossi · MPV'
                        : 'Fushi · MPV',
                    scheme.secondaryContainer,
                    scheme.onSecondaryContainer,
                  ),
                ],
              ),
            ),
          ),
        ),
        const SizedBox(height: 12),
        // Row 9: 同步与备份 + 关于 Ptilo（78dp）
        SizedBox(
          height: 78,
          child: Row(
            children: [
              Expanded(
                child: BentoTileSurface(
                  key: const ValueKey('bento_tile_backup'),
                  cornerRadius: 24,
                  selected: _isSelected(PtiloSettingSection.backup),
                  onTap: () => onSelectSection(PtiloSettingSection.backup),
                  child: Padding(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 12,
                      vertical: 10,
                    ),
                    child: Row(
                      children: [
                        _BadgeIcon(
                          icon: Icons.backup_rounded,
                          shape: M3EShapeKind.flower,
                          bg: scheme.tertiaryContainer,
                          fg: scheme.onTertiaryContainer,
                          selected: _isSelected(PtiloSettingSection.backup),
                        ),
                        const SizedBox(width: 10),
                        Expanded(
                          child: Column(
                            mainAxisAlignment: MainAxisAlignment.center,
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                t.ptilo.sync_backup,
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: Theme.of(context).textTheme.titleSmall
                                    ?.copyWith(fontWeight: FontWeight.w800),
                              ),
                              Text(
                                'WebDAV · GitHub',
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: Theme.of(context).textTheme.labelSmall
                                    ?.copyWith(color: scheme.onSurfaceVariant),
                              ),
                            ],
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
              const SizedBox(width: 12),
              Expanded(
                child: BentoTileSurface(
                  key: const ValueKey('bento_tile_about'),
                  cornerRadius: 24,
                  selected: _isSelected(PtiloSettingSection.about),
                  onTap: () => onSelectSection(PtiloSettingSection.about),
                  child: Padding(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 12,
                      vertical: 10,
                    ),
                    child: Row(
                      children: [
                        const PtiloBrandLogo(size: 36),
                        const SizedBox(width: 10),
                        Expanded(
                          child: Column(
                            mainAxisAlignment: MainAxisAlignment.center,
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              Text(
                                t.ptilo.about_ptilo,
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: Theme.of(context).textTheme.titleSmall
                                    ?.copyWith(fontWeight: FontWeight.w800),
                              ),
                              Text(
                                t.ptilo.credits_open_source_license,
                                maxLines: 1,
                                overflow: TextOverflow.ellipsis,
                                style: Theme.of(context).textTheme.labelSmall
                                    ?.copyWith(color: scheme.onSurfaceVariant),
                              ),
                            ],
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            ],
          ),
        ),
      ],
    );
  }
}

class _CompactTrioTile extends StatelessWidget {
  const _CompactTrioTile({
    super.key,
    required this.icon,
    required this.shape,
    required this.title,
    required this.caption,
    required this.bg,
    required this.fg,
    required this.selected,
    required this.onTap,
  });

  final IconData icon;
  final M3EShapeKind shape;
  final String title;
  final String caption;
  final Color bg;
  final Color fg;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return BentoTileSurface(
      cornerRadius: 24,
      pressedCornerRadius: 14,
      selected: selected,
      onTap: onTap,
      child: Padding(
        padding: const EdgeInsets.symmetric(horizontal: 6, vertical: 10),
        // 固定 106dp 行高：字号放大时整体等比缩小，避免底部溢出
        child: FittedBox(
          fit: BoxFit.scaleDown,
          child: Column(
            mainAxisSize: MainAxisSize.min,
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              _BadgeIcon(
                icon: icon,
                shape: shape,
                bg: bg,
                fg: fg,
                size: 38,
                selected: selected,
              ),
              const SizedBox(height: 5),
              Text(
                title,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                textAlign: TextAlign.center,
                style: Theme.of(context).textTheme.labelLarge
                    ?.copyWith(fontWeight: FontWeight.w800),
              ),
              Text(
                caption,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                textAlign: TextAlign.center,
                style: Theme.of(context).textTheme.labelSmall
                    ?.copyWith(color: scheme.onSurfaceVariant, fontSize: 10),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _BadgeIcon extends StatelessWidget {
  const _BadgeIcon({
    required this.icon,
    required this.shape,
    required this.bg,
    required this.fg,
    this.size = 38,
    this.selected = false,
  });

  final IconData icon;
  final M3EShapeKind shape;
  final Color bg;
  final Color fg;
  final double size;
  final bool selected;

  @override
  Widget build(BuildContext context) {
    return M3EShapeContainer(
      kind: shape,
      width: size,
      height: size,
      color: bg,
      child: Center(
        child: PtiloGlyphIcon.fromIconData(
          icon,
          filled: selected,
          animated: true,
          size: size * 0.48,
          color: fg,
        ),
      ),
    );
  }
}

class _MiniPill extends StatelessWidget {
  const _MiniPill(this.text, this.bg, this.fg);

  final String text;
  final Color bg;
  final Color fg;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 3),
      decoration: BoxDecoration(
        color: bg,
        borderRadius: BorderRadius.circular(999),
      ),
      child: Text(
        text,
        maxLines: 1,
        softWrap: false,
        overflow: TextOverflow.ellipsis,
        style: Theme.of(context).textTheme.labelSmall
            ?.copyWith(color: fg, fontWeight: FontWeight.w700, fontSize: 10),
      ),
    );
  }
}
