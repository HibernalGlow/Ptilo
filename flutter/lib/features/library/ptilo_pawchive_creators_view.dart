import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/shell/ptilo_active_site_scope.dart';
import 'package:ptilo_flutter/shell/ptilo_site_top_tabs.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_host.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';

/// 通用外站关注创作者列表（自动订阅 [PtiloActiveSiteScope]，支持 Pawchive / Kemono / Coomer 等）。
/// 点击条目复用现有画师气泡（`openArtistBubble`），统一使用 [VenireRecommendedCreatorCard] 展示代表作预览图，
/// 并在存在多个来源平台（如 Fanbox / Patreon / Fantia）时自动接入 [PtiloTopBarPageHost] 顶部平台筛选 Tab。
class PtiloPawchiveCreatorsView extends StatefulWidget {
  const PtiloPawchiveCreatorsView({
    super.key,
    required this.followedArtistIds,
    required this.onOpenArtist,
    required this.title,
    required this.emptyLabel,
    this.settingsStore,
    this.showBackButton = false,
    this.onBack,
    this.onRefresh,
    this.client,
    this.previewUrlsForArtist,
    this.topBarBubble,
    this.onSync,
    this.onOpenSettings,
    this.onOpenSearch,
    this.onSubmitSearch,
    this.onOpenQuickReview,
    this.desktopMoreMenu,
  });

  static const handlePrefix = 'booru:pawchive:';

  final Iterable<String> followedArtistIds;
  final void Function(String artistId, String artistName) onOpenArtist;
  final String title;
  final String emptyLabel;
  final PtiloSettingsStore? settingsStore;
  final bool showBackButton;
  final VoidCallback? onBack;
  final VoidCallback? onRefresh;
  final PtiloCoreClient? client;
  final List<String> Function(String artistHandle)? previewUrlsForArtist;
  final Widget? topBarBubble;
  final VoidCallback? onSync;
  final VoidCallback? onOpenSettings;
  final VoidCallback? onOpenSearch;
  final ValueChanged<String>? onSubmitSearch;
  final VoidCallback? onOpenQuickReview;
  final Widget? desktopMoreMenu;

  static ({String service, String id})? parse(String handle) {
    if (!handle.toLowerCase().startsWith('booru:')) return null;
    final parts = handle.split(':');
    if (parts.length >= 4) {
      return (service: parts[2], id: parts.sublist(3).join(':'));
    }
    if (parts.length == 3) {
      return (service: '', id: parts[2]);
    }
    return null;
  }

  @override
  State<PtiloPawchiveCreatorsView> createState() =>
      _PtiloPawchiveCreatorsViewState();
}

class _PtiloPawchiveCreatorsViewState extends State<PtiloPawchiveCreatorsView> {
  String _selectedService = 'all';

  @override
  Widget build(BuildContext context) {
    final site = PtiloActiveSiteScope.of(context);
    final isCompact = VenireViewportScope.isCompactOf(context);
    final allCreators = [
      for (final h in widget.followedArtistIds)
        if (site.matchesArtistId(h))
          if (PtiloPawchiveCreatorsView.parse(h) case final c?)
            (handle: h, service: c.service, id: c.id),
    ];
    final serviceTabs = resolvePtiloCreatorServiceTabs(
      allCreators.map((c) => c.service),
    );
    final activeService = serviceTabs.contains(_selectedService)
        ? _selectedService
        : 'all';
    final creators = activeService == 'all'
        ? allCreators
        : [
            for (final c in allCreators)
              if (c.service.trim().toLowerCase() == activeService) c,
          ];
    final serviceTabOptions = buildPtiloCreatorServiceTabOptions(
      context,
      serviceTabs,
    );
    final heading = site.isExternal
        ? '${site.displayName} · ${widget.title}'
        : widget.title;
    final baseUrl = site.baseUrl.trim().replaceAll(RegExp(r'/+$'), '');
    final titleRow = PtiloSiteTopBarTitle(
      pageId: PtiloTopBarPageIds.archiveFollowing,
      title: heading,
      badgeLabel: '${creators.length}',
    );
    final pageActionSpecs = <PtiloHeaderActionSpec>[
      if (widget.onOpenSearch != null)
        PtiloHeaderActionSpec(
          id: 'search',
          key: const ValueKey('ptilo_creators_search_btn'),
          label: '搜索',
          tooltip: '搜索',
          icon: const GlyphIcon(AppGlyphs.search, size: 17),
          onPressed: widget.onOpenSearch,
        ),
      if (widget.onRefresh != null)
        PtiloHeaderActionSpec(
          id: 'syncFollows',
          key: const ValueKey('ptilo_creators_sync_btn'),
          label: '同步关注',
          tooltip: '同步关注',
          icon: const GlyphIcon(AppGlyphs.refresh, size: 17),
          buttonLabel: isCompact ? null : const Text('同步关注'),
          onPressed: widget.onRefresh,
        ),
    ];

    return CustomScrollView(
      key: const ValueKey('ptilo_pawchive_creators_page'),
      slivers: [
        SliverPadding(
          padding: EdgeInsets.fromLTRB(
            isCompact ? 12 : 16,
            isCompact ? 10 : kPtiloDesktopHeaderInset,
            isCompact ? 12 : 16,
            10,
          ),
          sliver: SliverToBoxAdapter(
            child: PtiloTopBarPageHost<String>(
              pageId: PtiloTopBarPageIds.archiveFollowing,
              settingsStore: widget.settingsStore,
              brandTitle: heading,
              showBrandBar: isCompact,
              showBackButton: widget.showBackButton,
              onBack: widget.onBack,
              brandLeading: titleRow,
              desktopLeading: isCompact
                  ? null
                  : Padding(
                      padding: const EdgeInsets.only(right: 12),
                      child: PtiloWorkspaceTitleAnchor(child: titleRow),
                    ),
              desktopTrailing: isCompact ? null : widget.desktopMoreMenu,
              topBarBubble: widget.topBarBubble,
              onSync: widget.onSync,
              onOpenSettings: widget.onOpenSettings,
              onOpenSearch: widget.onOpenSearch,
              onSubmitSearch: widget.onSubmitSearch,
              onOpenQuickReview: widget.onOpenQuickReview,
              onRefresh: widget.onRefresh,
              tabs: serviceTabOptions,
              selectedTab: serviceTabOptions == null ? null : activeService,
              onTabChanged: serviceTabOptions == null
                  ? null
                  : (service) => setState(() => _selectedService = service),
              pageActionSpecs: pageActionSpecs,
            ),
          ),
        ),
        if (creators.isEmpty)
          SliverFillRemaining(
            hasScrollBody: false,
            child: VenireEmptyState(
              icon: Icons.people_outline_rounded,
              title: widget.emptyLabel,
              subtitle: site.isExternal
                  ? '在 ${site.displayName} 画师页点击关注，或配置凭据后点击右上角同步'
                  : null,
            ),
          )
        else
          SliverPadding(
            padding: const EdgeInsets.fromLTRB(16, 4, 16, 108),
            sliver: SliverLayoutBuilder(
              builder: (context, constraints) {
                final width = constraints.crossAxisExtent;
                final columns = width >= 1040 ? 3 : (width >= 600 ? 2 : 1);
                if (columns == 1) {
                  return SliverList.separated(
                    itemCount: creators.length,
                    separatorBuilder: (_, _) => const SizedBox(height: 12),
                    itemBuilder: (context, i) => SizedBox(
                      height: 210,
                      child: _buildCreatorCard(
                        context,
                        creator: creators[i],
                        baseUrl: baseUrl,
                      ),
                    ),
                  );
                }
                return SliverGrid(
                  gridDelegate: SliverGridDelegateWithFixedCrossAxisCount(
                    crossAxisCount: columns,
                    mainAxisSpacing: 12,
                    crossAxisSpacing: 12,
                    mainAxisExtent: 214,
                  ),
                  delegate: SliverChildBuilderDelegate(
                    (context, i) => _buildCreatorCard(
                      context,
                      creator: creators[i],
                      baseUrl: baseUrl,
                    ),
                    childCount: creators.length,
                  ),
                );
              },
            ),
          ),
      ],
    );
  }

  Widget _buildCreatorCard(
    BuildContext context, {
    required ({String handle, String service, String id}) creator,
    required String baseUrl,
  }) {
    final scheme = Theme.of(context).colorScheme;
    final name = creator.service.isNotEmpty
        ? '${creator.service} · ${creator.id}'
        : creator.id;
    final avatarUrl = (creator.service.isNotEmpty && baseUrl.isNotEmpty)
        ? '$baseUrl/icons/${creator.service}/${creator.id}'
        : '';
    final previewUrls =
        (widget.previewUrlsForArtist?.call(creator.handle) ?? const [])
            .where((u) => u.trim().isNotEmpty)
            .take(6)
            .toList(growable: false);

    return VenireRecommendedCreatorCard(
      key: ValueKey('ptilo_pawchive_creator_${creator.handle}'),
      name: creator.id,
      width: double.infinity,
      serviceLabel: previewUrls.isNotEmpty
          ? '${creator.service} · ${previewUrls.length} 件预览作品'
          : creator.service,
      avatar: VenireCreatorAvatar(
        name: creator.service.isEmpty ? creator.id : creator.service,
        imageUrl: avatarUrl,
        size: 34,
      ),
      trailing: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          if (creator.service.isNotEmpty) ...[
            VenireBadge(
              label: creator.service,
              tone: VenireTone.neutral,
              compact: true,
            ),
            const SizedBox(width: 4),
          ],
          GlyphIcon(
            AppGlyphs.chevronForward,
            size: 16,
            color: scheme.onSurfaceVariant,
          ),
        ],
      ),
      onTapArtist: () => widget.onOpenArtist(creator.handle, name),
      onTapPreview: (_) => widget.onOpenArtist(creator.handle, name),
      emptyPreviewLabel: '点击进入创作者主页浏览作品',
      previewChildren: [
        for (final url in previewUrls)
          if (widget.client != null)
            PtiloAsyncImage(
              url: url,
              client: widget.client!,
              fit: BoxFit.cover,
              isThumbnail: true,
              decodeLogicalWidth: 220,
              fallbackTopColor: scheme.surfaceContainerHighest,
              fallbackBottomColor: scheme.surfaceContainer,
            )
          else
            Image.network(
              url,
              fit: BoxFit.cover,
              errorBuilder: (_, _, _) =>
                  ColoredBox(color: scheme.surfaceContainerHighest),
            ),
      ],
    );
  }
}
