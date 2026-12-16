part of 'ptilo_telegram_page.dart';

/// Material 3 Expressive "Me & Site Settings" pane for the Telegram site.
///
/// Reuses [VenireProfileHeroBanner] (shared with Pixiv's artist workspace),
/// [PtiloTopBarPageHost], [ConnectedButtonGroup], and [GlyphIcon] so the
/// personal profile surface matches Pixiv's design language across Venire.
class _TelegramAccountPane extends StatelessWidget {
  const _TelegramAccountPane({
    required this.chats,
    required this.defaultViewMode,
    required this.defaultFilter,
    required this.listPaneWidth,
    required this.onChangeDefaultViewMode,
    required this.onChangeDefaultFilter,
    required this.onResetListPaneWidth,
    this.linkAppearance = const TelegramLinkAppearance(),
    this.onChangeLinkAppearance,
    required this.onRefreshChats,
    required this.onLogout,
    this.settingsStore,
    this.topBarBubble,
    this.onSync,
    this.onOpenGlobalSettings,
    this.desktopMoreMenu,
  });

  final List<TelegramChatItem> chats;
  final TelegramConversationViewMode defaultViewMode;
  final TelegramChatFilter defaultFilter;
  final double? listPaneWidth;
  final ValueChanged<TelegramConversationViewMode> onChangeDefaultViewMode;
  final ValueChanged<TelegramChatFilter> onChangeDefaultFilter;
  final VoidCallback onResetListPaneWidth;
  final TelegramLinkAppearance linkAppearance;
  final ValueChanged<TelegramLinkAppearance>? onChangeLinkAppearance;
  final VoidCallback onRefreshChats;
  final VoidCallback onLogout;
  final PtiloSettingsStore? settingsStore;
  final Widget? topBarBubble;
  final VoidCallback? onSync;
  final VoidCallback? onOpenGlobalSettings;
  final Widget? desktopMoreMenu;

  @override
  Widget build(BuildContext context) {
    final s = context.t.ptilo;
    final ui = _ptiloTelegramStrings(context);
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final isZh = Localizations.localeOf(context).languageCode == 'zh';
    final isEmbedded =
        VenireViewportScope.inSwimlaneOf(context) ||
        WorkspaceStageScope.maybeOf(context) != null;
    final chromeTopInset = isEmbedded
        ? 0.0
        : VenireWindowChromeScope.topInsetOf(context);
    final resolvedSettingsStore =
        settingsStore ?? PtiloCardSettingsScope.storeOf(context);

    final directCount = chats
        .where(
          (c) =>
              c.kind == TelegramChatKind.user ||
              c.kind == TelegramChatKind.saved,
        )
        .length;
    final groupCount = chats
        .where(
          (c) =>
              c.kind == TelegramChatKind.group ||
              c.kind == TelegramChatKind.forum,
        )
        .length;
    final channelCount = chats
        .where((c) => c.kind == TelegramChatKind.channel)
        .length;
    final unreadCount = chats.fold<int>(0, (sum, c) => sum + c.unreadCount);

    final titleText = isZh ? '我的与站点设置' : 'Account & Site Settings';
    final topBar = Padding(
      padding: const EdgeInsets.fromLTRB(12, 8, 12, 4),
      child: PtiloTopBarPageHost<void>(
        pageId: PtiloTopBarPageIds.telegram,
        settingsStore: resolvedSettingsStore,
        brandTitle: titleText,
        showBrandBar:
            topBarBubble != null && VenireViewportScope.isCompactOf(context),
        desktopLeading: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            const GlyphIcon(AppGlyphs.account, fill: 1.0, size: 20),
            const SizedBox(width: 8),
            Flexible(
              child: Text(
                titleText,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: textTheme.titleMedium?.copyWith(
                  fontWeight: FontWeight.w800,
                ),
              ),
            ),
          ],
        ),
        desktopTrailing: desktopMoreMenu,
        topBarBubble: topBarBubble,
        onSync: onSync,
        onOpenSettings: onOpenGlobalSettings,
        onRefresh: onRefreshChats,
        pageActionSpecs: [
          PtiloHeaderActionSpec(
            id: 'refresh',
            label: s.refresh,
            tooltip: s.refresh,
            icon: const GlyphIcon(AppGlyphs.refresh, size: 18),
            onPressed: onRefreshChats,
          ),
          if (onOpenGlobalSettings != null)
            PtiloHeaderActionSpec(
              id: 'settings',
              label: isZh ? '设置' : 'Settings',
              tooltip: isZh ? '设置' : 'Settings',
              icon: const GlyphIcon(AppGlyphs.settings, size: 18),
              onPressed: onOpenGlobalSettings,
            ),
        ],
      ),
    );

    return ColoredBox(
      color: scheme.surfaceContainer,
      child: SafeArea(
        top: !isEmbedded && chromeTopInset <= 0,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            topBar,
            Expanded(
              child: VenireContentSheet(
                child: Align(
                  alignment: Alignment.topCenter,
                  child: ConstrainedBox(
                    constraints: const BoxConstraints(maxWidth: 820),
                    child: ListView(
                      padding: const EdgeInsets.fromLTRB(12, 10, 12, 32),
                      children: [
                        VenireProfileHeroBanner(
                          name: s.title,
                          subtitle: isZh
                              ? '已连接 · Telegram 账号与站点偏好'
                              : 'Connected · Telegram session & preferences',
                          bio: isZh ? '管理当前 Telegram 会话、默认浏览模式、默认会话筛选与分栏宽度。' : 'Manage your Telegram session, default reading mode, chat filters, and split-pane layout.',
                          avatar: VenireExpressiveAvatar(
                            label: s.title,
                            kind: VenireAvatarKind.person,
                            size: 56,
                            seed: 101,
                            online: true,
                            icon: Icons.telegram,
                          ),
                          badge: Container(
                            padding: const EdgeInsets.symmetric(
                              horizontal: 7,
                              vertical: 2,
                            ),
                            decoration: BoxDecoration(
                              color: scheme.primaryContainer,
                              borderRadius: BorderRadius.circular(999),
                            ),
                            child: Text(
                              isZh ? '在线' : 'ONLINE',
                              style: textTheme.labelSmall?.copyWith(
                                fontSize: 10,
                                fontWeight: FontWeight.w800,
                                color: scheme.onPrimaryContainer,
                              ),
                            ),
                          ),
                          actions: [
                            ConnectedButtonGroup(
                              size: ConnectedButtonSize.s,
                              style: ConnectedButtonStyle.tonal,
                              items: [
                                ConnectedButtonItem(
                                  key: const ValueKey(
                                    'telegram-account-refresh',
                                  ),
                                  icon: const GlyphIcon(
                                    AppGlyphs.refresh,
                                    size: 16,
                                  ),
                                  label: Text(s.refresh),
                                  tooltip: s.refresh,
                                  onPressed: onRefreshChats,
                                ),
                                ConnectedButtonItem(
                                  key: const ValueKey('telegram-logout-button'),
                                  icon: const GlyphIcon(
                                    AppGlyphs.power,
                                    size: 16,
                                  ),
                                  label: Text(s.logout),
                                  tooltip: s.logout,
                                  onPressed: onLogout,
                                ),
                              ],
                            ),
                          ],
                          metrics: [
                            VenireProfileMetric(
                              label: isZh
                                  ? '会话 ${chats.length}'
                                  : '${chats.length} chats',
                              highlighted: true,
                            ),
                            if (directCount > 0)
                              VenireProfileMetric(
                                label: '${ui.directChats} $directCount',
                              ),
                            if (groupCount > 0)
                              VenireProfileMetric(
                                label: '${ui.groupChats} $groupCount',
                              ),
                            if (channelCount > 0)
                              VenireProfileMetric(
                                label: '${ui.channels} $channelCount',
                              ),
                            if (unreadCount > 0)
                              VenireProfileMetric(
                                label: isZh
                                    ? '未读 $unreadCount'
                                    : '$unreadCount unread',
                                highlighted: true,
                              ),
                          ],
                        ),
                        const SizedBox(height: 16),
                        Padding(
                          padding: const EdgeInsets.symmetric(horizontal: 12),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.stretch,
                            children: [
                              _SectionHeader(
                                title: isZh
                                    ? 'Telegram 站点设置'
                                    : 'Telegram Site Settings',
                              ),
                              const SizedBox(height: 8),
                              Material(
                                color: scheme.surfaceContainerLow,
                                shape: VenireShapeTokens.all(
                                  VenireShapeTokens.large,
                                ),
                                clipBehavior: Clip.antiAlias,
                                child: Column(
                                  crossAxisAlignment:
                                      CrossAxisAlignment.stretch,
                                  children: [
                                    Padding(
                                      padding: const EdgeInsets.fromLTRB(
                                        16,
                                        14,
                                        16,
                                        14,
                                      ),
                                      child: Column(
                                        crossAxisAlignment:
                                            CrossAxisAlignment.start,
                                        children: [
                                          Text(
                                            isZh
                                                ? '默认浏览模式'
                                                : 'Default reading mode',
                                            style: textTheme.titleSmall
                                                ?.copyWith(
                                                  fontWeight: FontWeight.w600,
                                                ),
                                          ),
                                          const SizedBox(height: 4),
                                          Text(
                                            isZh ? '打开对话或频道时优先使用的视图模式' : 'Preferred view mode when opening a chat or channel',
                                            style: textTheme.bodySmall
                                                ?.copyWith(
                                                  color:
                                                      scheme.onSurfaceVariant,
                                                ),
                                          ),
                                          const SizedBox(height: 10),
                                          ConnectedButtonGroup.singleSelect<
                                            TelegramConversationViewMode
                                          >(
                                            size: ConnectedButtonSize.s,
                                            selected: defaultViewMode,
                                            onChanged: onChangeDefaultViewMode,
                                            options: [
                                              ConnectedButtonOption(
                                                value:
                                                    TelegramConversationViewMode
                                                        .chat,
                                                icon: const GlyphIcon(
                                                  AppGlyphs.comment,
                                                  size: 16,
                                                ),
                                                label: Text(ui.chatMode),
                                              ),
                                              ConnectedButtonOption(
                                                value:
                                                    TelegramConversationViewMode
                                                        .waterfall,
                                                icon: const GlyphIcon(
                                                  AppGlyphs.dashboard,
                                                  size: 16,
                                                ),
                                                label: Text(ui.waterfallMode),
                                              ),
                                              ConnectedButtonOption(
                                                value:
                                                    TelegramConversationViewMode
                                                        .feed,
                                                icon: const GlyphIcon(
                                                  AppGlyphs.viewAgenda,
                                                  size: 16,
                                                ),
                                                label: Text(ui.feedMode),
                                              ),
                                            ],
                                          ),
                                        ],
                                      ),
                                    ),
                                    Divider(
                                      height: 1,
                                      color: scheme.outlineVariant.withValues(
                                        alpha: 0.4,
                                      ),
                                    ),
                                    Padding(
                                      padding: const EdgeInsets.fromLTRB(
                                        16,
                                        14,
                                        16,
                                        14,
                                      ),
                                      child: Column(
                                        crossAxisAlignment:
                                            CrossAxisAlignment.start,
                                        children: [
                                          Text(
                                            isZh
                                                ? '默认会话筛选'
                                                : 'Default chat filter',
                                            style: textTheme.titleSmall
                                                ?.copyWith(
                                                  fontWeight: FontWeight.w600,
                                                ),
                                          ),
                                          const SizedBox(height: 10),
                                          ConnectedButtonGroup.singleSelect<
                                            TelegramChatFilter
                                          >(
                                            size: ConnectedButtonSize.s,
                                            selected: defaultFilter,
                                            onChanged: onChangeDefaultFilter,
                                            options: [
                                              ConnectedButtonOption(
                                                value: TelegramChatFilter.all,
                                                label: Text(ui.allChats),
                                              ),
                                              ConnectedButtonOption(
                                                value:
                                                    TelegramChatFilter.direct,
                                                label: Text(ui.directChats),
                                              ),
                                              ConnectedButtonOption(
                                                value:
                                                    TelegramChatFilter.groups,
                                                label: Text(ui.groupChats),
                                              ),
                                              ConnectedButtonOption(
                                                value:
                                                    TelegramChatFilter.channels,
                                                label: Text(ui.channels),
                                              ),
                                            ],
                                          ),
                                        ],
                                      ),
                                    ),
                                    Divider(
                                      height: 1,
                                      color: scheme.outlineVariant.withValues(
                                        alpha: 0.4,
                                      ),
                                    ),
                                    ListTile(
                                      contentPadding:
                                          const EdgeInsets.symmetric(
                                            horizontal: 16,
                                            vertical: 4,
                                          ),
                                      leading: const GlyphIcon(
                                        AppGlyphs.split,
                                        size: 20,
                                      ),
                                      title: Text(
                                        isZh
                                            ? '宽屏会话列表宽度'
                                            : 'Split-pane chat list width',
                                      ),
                                      subtitle: Text(
                                        listPaneWidth == null
                                            ? (isZh
                                                  ? '自适应默认宽度（可在分栏中线直接拖拽调整）'
                                                  : 'Adaptive default (drag the center handle to resize)')
                                            : '${listPaneWidth!.round()} dp',
                                      ),
                                      trailing: TextButton(
                                        onPressed: listPaneWidth == null
                                            ? null
                                            : onResetListPaneWidth,
                                        child: Text(isZh ? '重置' : 'Reset'),
                                      ),
                                    ),
                                    if (onChangeLinkAppearance != null) ...[
                                      Divider(
                                        height: 1,
                                        color: scheme.outlineVariant.withValues(
                                          alpha: 0.4,
                                        ),
                                      ),
                                      Padding(
                                        padding: const EdgeInsets.fromLTRB(
                                          16,
                                          14,
                                          16,
                                          14,
                                        ),
                                        child: Column(
                                          crossAxisAlignment:
                                              CrossAxisAlignment.start,
                                          children: [
                                            Text(
                                              isZh
                                                  ? '消息链接样式'
                                                  : 'Message link style',
                                              style: textTheme.titleSmall
                                                  ?.copyWith(
                                                    fontWeight: FontWeight.w600,
                                                  ),
                                            ),
                                            const SizedBox(height: 4),
                                            Text(
                                              isZh ? '自定义消息内超链接的显示样式与网页预览卡片形态' : 'Customize inline link styling and link preview cards',
                                              style: textTheme.bodySmall
                                                  ?.copyWith(
                                                    color:
                                                        scheme.onSurfaceVariant,
                                                  ),
                                            ),
                                            const SizedBox(height: 10),
                                            ConnectedButtonGroup.singleSelect<
                                              TelegramLinkDisplayStyle
                                            >(
                                              size: ConnectedButtonSize.s,
                                              selected:
                                                  linkAppearance.linkStyle,
                                              onChanged: (style) =>
                                                  onChangeLinkAppearance!(
                                                    linkAppearance.copyWith(
                                                      linkStyle: style,
                                                    ),
                                                  ),
                                              options: [
                                                ConnectedButtonOption(
                                                  value:
                                                      TelegramLinkDisplayStyle
                                                          .underline,
                                                  label: Text(
                                                    isZh ? '下划线' : 'Underline',
                                                  ),
                                                ),
                                                ConnectedButtonOption(
                                                  value:
                                                      TelegramLinkDisplayStyle
                                                          .pill,
                                                  label: Text(
                                                    isZh ? '胶囊' : 'Pill',
                                                  ),
                                                ),
                                                ConnectedButtonOption(
                                                  value:
                                                      TelegramLinkDisplayStyle
                                                          .bold,
                                                  label: Text(
                                                    isZh ? '加粗' : 'Bold',
                                                  ),
                                                ),
                                                ConnectedButtonOption(
                                                  value:
                                                      TelegramLinkDisplayStyle
                                                          .subtle,
                                                  label: Text(
                                                    isZh ? '虚线' : 'Subtle',
                                                  ),
                                                ),
                                              ],
                                            ),
                                            const SizedBox(height: 12),
                                            Text(
                                              isZh
                                                  ? '链接预览卡片'
                                                  : 'Link preview card',
                                              style: textTheme.labelLarge
                                                  ?.copyWith(
                                                    fontWeight: FontWeight.w600,
                                                  ),
                                            ),
                                            const SizedBox(height: 8),
                                            ConnectedButtonGroup.singleSelect<
                                              TelegramLinkPreviewStyle
                                            >(
                                              size: ConnectedButtonSize.s,
                                              selected:
                                                  linkAppearance.previewStyle,
                                              onChanged: (preview) =>
                                                  onChangeLinkAppearance!(
                                                    linkAppearance.copyWith(
                                                      previewStyle: preview,
                                                    ),
                                                  ),
                                              options: [
                                                ConnectedButtonOption(
                                                  value:
                                                      TelegramLinkPreviewStyle
                                                          .card,
                                                  label: Text(
                                                    isZh ? '卡片' : 'Card',
                                                  ),
                                                ),
                                                ConnectedButtonOption(
                                                  value:
                                                      TelegramLinkPreviewStyle
                                                          .compact,
                                                  label: Text(
                                                    isZh ? '紧凑' : 'Compact',
                                                  ),
                                                ),
                                                ConnectedButtonOption(
                                                  value:
                                                      TelegramLinkPreviewStyle
                                                          .hidden,
                                                  label: Text(
                                                    isZh ? '隐藏' : 'Hidden',
                                                  ),
                                                ),
                                              ],
                                            ),
                                          ],
                                        ),
                                      ),
                                      SwitchListTile(
                                        contentPadding:
                                            const EdgeInsets.symmetric(
                                              horizontal: 16,
                                            ),
                                        title: Text(
                                          isZh
                                              ? '打开外部链接前二次确认'
                                              : 'Confirm external links',
                                        ),
                                        subtitle: Text(
                                          isZh
                                              ? '参考 Pingogram，跳转外部网页前显示完整 URL 确认弹窗'
                                              : 'Show full URL dialog before leaving the app',
                                        ),
                                        value:
                                            linkAppearance.confirmExternalLinks,
                                        onChanged: (val) =>
                                            onChangeLinkAppearance!(
                                              linkAppearance.copyWith(
                                                confirmExternalLinks: val,
                                              ),
                                            ),
                                      ),
                                    ],
                                    if (onOpenGlobalSettings != null) ...[
                                      Divider(
                                        height: 1,
                                        color: scheme.outlineVariant.withValues(
                                          alpha: 0.4,
                                        ),
                                      ),
                                      ListTile(
                                        contentPadding:
                                            const EdgeInsets.symmetric(
                                              horizontal: 16,
                                              vertical: 4,
                                            ),
                                        leading: const GlyphIcon(
                                          AppGlyphs.settings,
                                          size: 20,
                                        ),
                                        title: Text(
                                          isZh
                                              ? '打开 Ptilo 全局设置'
                                              : 'Open Ptilo global settings',
                                        ),
                                        subtitle: Text(
                                          isZh ? '外观主题、代理网络、侧边栏与存储配置' : 'Theme, network proxy, sidebar, and storage',
                                        ),
                                        trailing: const GlyphIcon(
                                          AppGlyphs.chevronForward,
                                          size: 18,
                                        ),
                                        onTap: onOpenGlobalSettings,
                                      ),
                                    ],
                                  ],
                                ),
                              ),
                            ],
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

/// Shared Telegram user / group / channel profile workspace page.
///
/// Reuses [VenireProfileHeroBanner] (the exact same Venire component powering
/// Pixiv's artist workspace) + [PtiloTopBarPageHost] + [ConnectedButtonGroup],
/// and can be hosted either inside a Ptilo workspace bubble (`telegram_profile`)
/// or inline from a chat header.
class PtiloTelegramProfilePage extends StatefulWidget {
  const PtiloTelegramProfilePage({
    super.key,
    required this.client,
    required this.chatId,
    required this.title,
    this.username,
    this.subtitle,
    this.kind = TelegramChatKind.user,
    this.verified = false,
    this.online = false,
    this.memberCount,
    this.onlineCount,
    this.workspaceController,
    this.onHandoffWorks,
    this.settingsStore,
    this.onBack,
    this.onMinimizeBubble,
    this.onCloseBubble,
    this.onToggleFloating,
    this.isFloatingWindow = false,
    this.initialMessageId,
  });

  final PtiloCoreClient client;
  final int chatId;
  final String title;
  final String? username;
  final String? subtitle;
  final TelegramChatKind kind;
  final bool verified;
  final bool online;
  final int? memberCount;
  final int? onlineCount;
  final PtiloWorkspaceController? workspaceController;
  final ValueChanged<PtiloReaderWorks>? onHandoffWorks;
  final PtiloSettingsStore? settingsStore;
  final VoidCallback? onBack;
  final VoidCallback? onMinimizeBubble;
  final VoidCallback? onCloseBubble;
  final VoidCallback? onToggleFloating;
  final bool isFloatingWindow;
  final int? initialMessageId;

  @override
  State<PtiloTelegramProfilePage> createState() =>
      _PtiloTelegramProfilePageState();
}

enum _TelegramProfileTab { media, messages }

class _PtiloTelegramProfilePageState extends State<PtiloTelegramProfilePage> {
  final _messagesScrollController = ScrollController();
  final _targetMessageKey = GlobalKey();
  Uint8List? _avatarBytes;
  List<TelegramMessageItem> _items = const [];
  int? _nextBeforeMessageId;
  bool _loading = true;
  late _TelegramProfileTab _tab = widget.initialMessageId == null
      ? _TelegramProfileTab.media
      : _TelegramProfileTab.messages;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    setState(() => _loading = true);
    try {
      final photoFuture = widget.kind == TelegramChatKind.saved
          ? Future<Uint8List?>.value(null)
          : widget.client
                .telegramChatPhoto(widget.chatId)
                .catchError((_) => null);
      final historyFuture = widget.client
          .telegramHistory(
            widget.chatId,
            aroundMessageId: widget.initialMessageId,
          )
          .catchError((_) => <String, Object?>{'items': const []});
      final results = await Future.wait<Object?>([photoFuture, historyFuture]);
      if (!mounted) return;
      final avatar = results[0] as Uint8List?;
      final history = results[1] as Map<String, Object?>;
      final rawItems = (history['items'] as List? ?? const []).cast<_Data>();
      setState(() {
        _avatarBytes = avatar;
        _items = groupTelegramMediaMessages(
          rawItems.map(_toTelegramMessage).toList(),
        );
        _nextBeforeMessageId = history['nextBeforeMessageId'] as int?;
      });
      if (widget.initialMessageId != null) {
        WidgetsBinding.instance.addPostFrameCallback((_) {
          final targetContext = _targetMessageKey.currentContext;
          if (!mounted || targetContext == null) return;
          Scrollable.ensureVisible(
            targetContext,
            alignment: 0.32,
            duration: const Duration(milliseconds: 280),
            curve: Curves.easeOutCubic,
          );
        });
      }
    } finally {
      if (mounted) setState(() => _loading = false);
    }
  }

  @override
  void dispose() {
    _messagesScrollController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final ui = _ptiloTelegramStrings(context);
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final isZh = Localizations.localeOf(context).languageCode == 'zh';
    final mediaItems = _items.where((m) => m.isMediaWork).toList();

    final kindLabel = switch (widget.kind) {
      TelegramChatKind.saved => ui.savedMessages,
      TelegramChatKind.user => ui.userKind,
      TelegramChatKind.group => ui.groupKind,
      TelegramChatKind.channel => ui.channelKind,
      TelegramChatKind.forum => ui.forumKind,
    };
    final subtitleParts = <String>[
      if (widget.username != null && widget.username!.trim().isNotEmpty)
        '@${widget.username!.trim()}',
      'ID ${widget.chatId}',
      kindLabel,
    ];

    final tabs = <PtiloHeaderTabOption<_TelegramProfileTab>>[
      PtiloHeaderTabOption<_TelegramProfileTab>(
        value: _TelegramProfileTab.media,
        label: isZh
            ? '媒体 (${mediaItems.length})'
            : 'Media (${mediaItems.length})',
        iconBuilder: (selected) =>
            GlyphIcon(AppGlyphs.photos, fill: selected ? 1.0 : 0.0, size: 16),
      ),
      PtiloHeaderTabOption<_TelegramProfileTab>(
        value: _TelegramProfileTab.messages,
        label: isZh ? '最近消息 (${_items.length})' : 'Recent (${_items.length})',
        iconBuilder: (selected) =>
            GlyphIcon(AppGlyphs.comment, fill: selected ? 1.0 : 0.0, size: 16),
      ),
    ];

    final isEmbedded =
        widget.isFloatingWindow ||
        VenireViewportScope.inSwimlaneOf(context) ||
        WorkspaceStageScope.maybeOf(context) != null;
    final topInset = isEmbedded
        ? 0.0
        : VenireWindowChromeScope.topInsetOf(context);
    final resolvedSettingsStore =
        widget.settingsStore ?? PtiloCardSettingsScope.storeOf(context);
    final viewportWidth = VenireViewportScope.widthOf(context);

    Future<void> handoffMedia({Iterable<_Data>? items}) async {
      final callback = widget.onHandoffWorks;
      if (callback == null) return;
      final initial = items ?? mediaItems.map((message) => message.raw);
      final singleItem = items != null;
      callback(
        await _buildTelegramReaderWorks(
          context,
          title: widget.title,
          initialItems: initial,
          client: widget.client,
          workspaceController: widget.workspaceController,
          includeDiscussionMedia:
              resolvedSettingsStore?.boolValue(
                'telegram.reader.includeDiscussionMedia',
                false,
              ) ??
              false,
          cursor: singleItem ? null : _nextBeforeMessageId?.toString(),
          loadPage: singleItem || _nextBeforeMessageId == null
              ? null
              : (cursor) async {
                  final page = await widget.client.telegramHistory(
                    widget.chatId,
                    beforeMessageId: int.tryParse(cursor),
                  );
                  final rows =
                      groupTelegramMediaMessages([
                            for (final item
                                in page['items'] as List? ?? const [])
                              if (item is Map)
                                _toTelegramMessage(
                                  Map<String, Object?>.from(item),
                                ),
                          ])
                          .where((m) => m.isMediaWork)
                          .map((m) => m.raw)
                          .toList(growable: false);
                  return (
                    items: rows,
                    nextCursor: (page['nextBeforeMessageId'] as int?)
                        ?.toString(),
                  );
                },
        ),
      );
    }

    final pageActions = <PtiloHeaderActionSpec>[
      if (widget.workspaceController != null)
        PtiloHeaderActionSpec(
          id: 'search',
          label: ui.findInChat,
          tooltip: ui.findInChat,
          icon: const GlyphIcon(AppGlyphs.search, size: 17),
          onPressed: () {
            widget.workspaceController!.openTelegramSearchBubble(
              widget.username?.isNotEmpty == true
                  ? '@${widget.username}'
                  : widget.title,
              channelId: widget.chatId,
              channelTitle: widget.title,
            );
          },
        ),
      PtiloHeaderActionSpec(
        id: 'refresh',
        label: ui.refresh,
        tooltip: ui.refresh,
        icon: const GlyphIcon(AppGlyphs.refresh, size: 17),
        onPressed: _load,
      ),
      if (widget.onMinimizeBubble != null)
        PtiloHeaderActionSpec(
          id: 'minimize',
          label: isZh ? '最小化气泡' : 'Minimize',
          tooltip: isZh ? '最小化气泡' : 'Minimize',
          icon: const GlyphIcon(AppGlyphs.windowMinimize, size: 17),
          onPressed: widget.onMinimizeBubble,
        ),
      if (widget.onCloseBubble != null)
        PtiloHeaderActionSpec(
          id: 'close',
          label: isZh ? '关闭气泡' : 'Close',
          tooltip: isZh ? '关闭气泡' : 'Close',
          icon: const GlyphIcon(AppGlyphs.close, size: 17),
          onPressed: widget.onCloseBubble,
        ),
    ];

    final hasUsername =
        widget.username != null && widget.username!.trim().isNotEmpty;
    final heroActions = <Widget>[
      if (widget.onHandoffWorks != null && mediaItems.isNotEmpty)
        IconButton.filledTonal(
          key: const ValueKey('telegram_profile_handoff_media'),
          tooltip: ui.readerHandoffArtist,
          onPressed: handoffMedia,
          icon: const GlyphIcon(AppGlyphs.book, size: 17),
        ),
      if (hasUsername)
        FilledButton.tonalIcon(
          style: FilledButton.styleFrom(
            shape: const StadiumBorder(),
            visualDensity: VisualDensity.compact,
          ),
          onPressed: () {
            final handle = '@${widget.username!.trim()}';
            Clipboard.setData(ClipboardData(text: handle));
            CalmToast.show(
              context,
              title: isZh ? '已复制 $handle' : 'Copied $handle',
              tone: CalmTone.success,
              duration: const Duration(seconds: 2),
            );
          },
          icon: const GlyphIcon(AppGlyphs.copy, size: 15),
          label: Text('@${widget.username!.trim()}'),
        ),
    ];

    return VenireCreatorProfileWorkspace(
      wrapInScaffold: false,
      topInset: topInset,
      safeArea: !isEmbedded,
      loading: _loading,
      topBar: Padding(
        padding: const EdgeInsets.fromLTRB(12, 6, 12, 4),
        child: PtiloTopBarPageHost<_TelegramProfileTab>(
          pageId: PtiloTopBarPageIds.artist,
          settingsStore: resolvedSettingsStore,
          pageTitle: widget.title,
          brandTitle: widget.title,
          showBackButton: widget.onBack != null,
          onBack: widget.onBack,
          desktopLeading: Row(
            mainAxisSize: MainAxisSize.min,
            children: [
              const GlyphIcon(AppGlyphs.account, fill: 1.0, size: 18),
              const SizedBox(width: 8),
              Flexible(
                child: Text(
                  widget.title,
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                  style: textTheme.titleMedium?.copyWith(
                    fontWeight: FontWeight.w800,
                  ),
                ),
              ),
            ],
          ),
          tabs: tabs,
          selectedTab: _tab,
          onTabChanged: (next) => setState(() => _tab = next),
          pageActionSpecs: pageActions,
          tabHeight: kPtiloCompactConnectedTabHeight,
          actionHeight: kPtiloCompactConnectedTabHeight,
          actionSize: ConnectedButtonSize.xs,
        ),
      ),
      tabs: const SizedBox.shrink(),
      content: CustomScrollView(
        controller: _messagesScrollController,
        slivers: [
          SliverToBoxAdapter(
            child: VenireProfileHeroBanner(
              name: widget.title,
              subtitle: subtitleParts.join(' · '),
              bio: widget.subtitle,
              avatar: VenireExpressiveAvatar(
                label: widget.title,
                kind: widget.kind.toAvatarKind(),
                size: 56,
                seed: widget.chatId,
                online: widget.online,
                image: _avatarBytes == null
                    ? null
                    : Image.memory(_avatarBytes!, fit: BoxFit.cover),
                icon: widget.kind == TelegramChatKind.saved
                    ? Icons.bookmark_rounded
                    : null,
              ),
              badge: widget.verified
                  ? Container(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 6,
                        vertical: 2,
                      ),
                      decoration: BoxDecoration(
                        color: scheme.primaryContainer,
                        borderRadius: BorderRadius.circular(999),
                      ),
                      child: Row(
                        mainAxisSize: MainAxisSize.min,
                        spacing: 3,
                        children: [
                          GlyphIcon(
                            AppGlyphs.checkCircle,
                            fill: 1.0,
                            size: 11,
                            color: scheme.onPrimaryContainer,
                          ),
                          Text(
                            isZh ? '已认证' : 'VERIFIED',
                            style: textTheme.labelSmall?.copyWith(
                              fontSize: 10,
                              fontWeight: FontWeight.w800,
                              color: scheme.onPrimaryContainer,
                            ),
                          ),
                        ],
                      ),
                    )
                  : null,
              actions: heroActions,
              metrics: [
                VenireProfileMetric(label: kindLabel, highlighted: true),
                if (widget.memberCount != null && widget.memberCount! > 0)
                  VenireProfileMetric(
                    label: isZh
                        ? '成员 ${widget.memberCount}'
                        : '${widget.memberCount} members',
                  ),
                if (widget.onlineCount != null && widget.onlineCount! > 0)
                  VenireProfileMetric(
                    label: isZh
                        ? '在线 ${widget.onlineCount}'
                        : '${widget.onlineCount} online',
                  ),
                VenireProfileMetric(
                  label: isZh
                      ? '媒体 ${mediaItems.length}'
                      : '${mediaItems.length} media',
                ),
              ],
            ),
          ),
          if (_loading)
            const SliverFillRemaining(
              hasScrollBody: false,
              child: Center(child: CircularProgressIndicator()),
            )
          else if (_tab == _TelegramProfileTab.media)
            mediaItems.isEmpty
                ? SliverFillRemaining(
                    hasScrollBody: false,
                    child: Center(
                      child: Text(
                        ui.noMediaWorks,
                        style: textTheme.bodyMedium?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                    ),
                  )
                : SliverPadding(
                    padding: const EdgeInsets.fromLTRB(12, 8, 12, 24),
                    sliver: PtiloSliverMasonryGrid<TelegramMessageItem>(
                      items: mediaItems,
                      columnCount: viewportWidth >= 900
                          ? 4
                          : (viewportWidth >= 600 ? 3 : 2),
                      mainAxisSpacing: 10,
                      crossAxisSpacing: 10,
                      itemBuilder: (context, item, _) {
                        final raw = item.raw;
                        final image = raw['image'];
                        final video = raw['video'];
                        final openMedia = widget.onHandoffWorks == null
                            ? () {}
                            : () => handoffMedia(items: [raw]);
                        Widget? media;
                        if (video is _Data) {
                          media = _VideoPreview(
                            key: ObjectKey(raw),
                            client: widget.client,
                            item: raw,
                            video: video,
                            open: openMedia,
                            expired: () {},
                          );
                        } else if (image is _Data) {
                          media = _MessageImage(
                            key: ObjectKey(raw),
                            client: widget.client,
                            chatId: widget.chatId,
                            messageId: item.id,
                            image: image,
                            expired: () {},
                            open: openMedia,
                          );
                        }
                        return Material(
                          color: scheme.surfaceContainerHigh,
                          shape: VenireShapeTokens.all(VenireShapeTokens.large),
                          clipBehavior: Clip.antiAlias,
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.stretch,
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              if (media != null)
                                item.isMediaGroup
                                    ? Stack(
                                        children: [
                                          media,
                                          Positioned(
                                            top: 8,
                                            right: 8,
                                            child: Container(
                                              padding:
                                                  const EdgeInsets.symmetric(
                                                    horizontal: 7,
                                                    vertical: 3,
                                                  ),
                                              decoration: BoxDecoration(
                                                color: Colors.black.withValues(
                                                  alpha: 0.68,
                                                ),
                                                borderRadius:
                                                    BorderRadius.circular(999),
                                              ),
                                              child: Text(
                                                '${item.mediaCount}P',
                                                style: const TextStyle(
                                                  color: Colors.white,
                                                  fontSize: 11,
                                                  fontWeight: FontWeight.w700,
                                                ),
                                              ),
                                            ),
                                          ),
                                        ],
                                      )
                                    : media,
                              if (item.text.trim().isNotEmpty)
                                Padding(
                                  padding: const EdgeInsets.all(10),
                                  child: Text(
                                    item.text.trim(),
                                    maxLines: 2,
                                    overflow: TextOverflow.ellipsis,
                                    style: textTheme.labelMedium,
                                  ),
                                ),
                            ],
                          ),
                        );
                      },
                    ),
                  )
          else
            _items.isEmpty
                ? SliverFillRemaining(
                    hasScrollBody: false,
                    child: Center(
                      child: Text(
                        ui.noMessages,
                        style: textTheme.bodyMedium?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                    ),
                  )
                : SliverPadding(
                    padding: const EdgeInsets.fromLTRB(12, 8, 12, 24),
                    sliver: SliverList.separated(
                      itemCount: _items.length,
                      separatorBuilder: (_, _) => const SizedBox(height: 6),
                      itemBuilder: (context, index) {
                        final msg = _items[index];
                        final isTarget = msg.id == widget.initialMessageId;
                        return Material(
                          key: isTarget ? _targetMessageKey : null,
                          color: isTarget
                              ? scheme.secondaryContainer
                              : scheme.surfaceContainerLow,
                          shape: VenireShapeTokens.all(
                            VenireShapeTokens.medium,
                          ),
                          clipBehavior: Clip.antiAlias,
                          child: ListTile(
                            selected: isTarget,
                            selectedColor: scheme.onSecondaryContainer,
                            title: Text(
                              msg.text.trim().isNotEmpty
                                  ? msg.text.trim()
                                  : ui.media,
                              maxLines: 3,
                              overflow: TextOverflow.ellipsis,
                            ),
                            subtitle: Text(
                              msg.senderName?.isNotEmpty == true
                                  ? msg.senderName!
                                  : widget.title,
                              maxLines: 1,
                              overflow: TextOverflow.ellipsis,
                            ),
                          ),
                        );
                      },
                    ),
                  ),
        ],
      ),
    );
  }
}

class _SectionHeader extends StatelessWidget {
  const _SectionHeader({required this.title});

  final String title;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 4),
      child: Text(
        title,
        style: textTheme.titleSmall?.copyWith(
          color: scheme.primary,
          fontWeight: FontWeight.w700,
        ),
      ),
    );
  }
}
