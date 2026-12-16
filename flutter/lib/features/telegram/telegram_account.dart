part of 'ptilo_telegram_page.dart';

/// Material 3 Expressive "Me & Site Settings" pane for the Telegram site.
///
/// Houses account status, session refresh, sign-out (moved out of the chat
/// list header), and Telegram-specific preferences alongside a shortcut to
/// Ptilo's global settings.
class _TelegramAccountPane extends StatelessWidget {
  const _TelegramAccountPane({
    required this.chatCount,
    required this.defaultViewMode,
    required this.defaultFilter,
    required this.listPaneWidth,
    required this.onChangeDefaultViewMode,
    required this.onChangeDefaultFilter,
    required this.onResetListPaneWidth,
    required this.onRefreshChats,
    required this.onLogout,
    this.onOpenGlobalSettings,
  });

  final int chatCount;
  final TelegramConversationViewMode defaultViewMode;
  final TelegramChatFilter defaultFilter;
  final double? listPaneWidth;
  final ValueChanged<TelegramConversationViewMode> onChangeDefaultViewMode;
  final ValueChanged<TelegramChatFilter> onChangeDefaultFilter;
  final VoidCallback onResetListPaneWidth;
  final VoidCallback onRefreshChats;
  final VoidCallback onLogout;
  final VoidCallback? onOpenGlobalSettings;

  @override
  Widget build(BuildContext context) {
    final s = context.t.ptilo;
    final ui = _ptiloTelegramStrings(context);
    final scheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;
    final isZh = Localizations.localeOf(context).languageCode == 'zh';

    return ColoredBox(
      color: scheme.surfaceContainer,
      child: SafeArea(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Padding(
              padding: const EdgeInsets.fromLTRB(20, 14, 20, 12),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                mainAxisSize: MainAxisSize.min,
                children: [
                  Text(
                    isZh ? '我的与站点设置' : 'Account & Site Settings',
                    style: textTheme.headlineMedium?.copyWith(
                      fontWeight: FontWeight.w600,
                      letterSpacing: -0.4,
                    ),
                  ),
                  const SizedBox(height: 2),
                  Text(
                    isZh
                        ? '管理 Telegram 账号会话与当前站点偏好'
                        : 'Manage your Telegram session and site preferences',
                    style: textTheme.bodyMedium?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                ],
              ),
            ),
            Expanded(
              child: VenireContentSheet(
                child: Align(
                  alignment: Alignment.topCenter,
                  child: ConstrainedBox(
                    constraints: const BoxConstraints(maxWidth: 760),
                    child: ListView(
                      padding: const EdgeInsets.fromLTRB(20, 20, 20, 32),
                      children: [
                        _SectionHeader(
                          title: isZh ? 'Telegram 账号' : 'Telegram Account',
                        ),
                        const SizedBox(height: 8),
                        Material(
                          color: scheme.surfaceContainerLow,
                          shape: VenireShapeTokens.all(VenireShapeTokens.large),
                          clipBehavior: Clip.antiAlias,
                          child: Padding(
                            padding: const EdgeInsets.all(16),
                            child: Row(
                              children: [
                                VenireExpressiveAvatar(
                                  label: s.title,
                                  kind: VenireAvatarKind.person,
                                  size: 48,
                                  seed: 101,
                                  online: true,
                                  icon: Icons.telegram,
                                ),
                                const SizedBox(width: 14),
                                Expanded(
                                  child: Column(
                                    crossAxisAlignment:
                                        CrossAxisAlignment.start,
                                    children: [
                                      Text(
                                        s.title,
                                        style: textTheme.titleMedium?.copyWith(
                                          fontWeight: FontWeight.w700,
                                        ),
                                      ),
                                      const SizedBox(height: 2),
                                      Text(
                                        isZh
                                            ? '已连接 · 已加载 $chatCount 个会话'
                                            : 'Connected · $chatCount chats loaded',
                                        style: textTheme.bodySmall?.copyWith(
                                          color: scheme.onSurfaceVariant,
                                        ),
                                      ),
                                    ],
                                  ),
                                ),
                                const SizedBox(width: 8),
                                FilledButton.tonalIcon(
                                  onPressed: onRefreshChats,
                                  icon: const Icon(
                                    Icons.refresh_rounded,
                                    size: 18,
                                  ),
                                  label: Text(s.refresh),
                                ),
                                const SizedBox(width: 8),
                                FilledButton.tonalIcon(
                                  key: const ValueKey('telegram-logout-button'),
                                  onPressed: onLogout,
                                  style: FilledButton.styleFrom(
                                    backgroundColor: scheme.errorContainer,
                                    foregroundColor: scheme.onErrorContainer,
                                  ),
                                  icon: const Icon(
                                    Icons.logout_rounded,
                                    size: 18,
                                  ),
                                  label: Text(s.logout),
                                ),
                              ],
                            ),
                          ),
                        ),
                        const SizedBox(height: 24),
                        _SectionHeader(
                          title: isZh ? 'Telegram 站点设置' : 'Telegram Site Settings',
                        ),
                        const SizedBox(height: 8),
                        Material(
                          color: scheme.surfaceContainerLow,
                          shape: VenireShapeTokens.all(VenireShapeTokens.large),
                          clipBehavior: Clip.antiAlias,
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.stretch,
                            children: [
                              Padding(
                                padding: const EdgeInsets.fromLTRB(
                                  16,
                                  14,
                                  16,
                                  14,
                                ),
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    Text(
                                      isZh ? '默认浏览模式' : 'Default reading mode',
                                      style: textTheme.titleSmall?.copyWith(
                                        fontWeight: FontWeight.w600,
                                      ),
                                    ),
                                    const SizedBox(height: 4),
                                    Text(
                                      isZh
                                          ? '打开对话或频道时优先使用的视图模式'
                                          : 'Preferred view mode when opening a chat or channel',
                                      style: textTheme.bodySmall?.copyWith(
                                        color: scheme.onSurfaceVariant,
                                      ),
                                    ),
                                    const SizedBox(height: 10),
                                    SegmentedButton<TelegramConversationViewMode>(
                                      segments: [
                                        ButtonSegment(
                                          value:
                                              TelegramConversationViewMode.chat,
                                          icon: const Icon(
                                            Icons.chat_bubble_outline_rounded,
                                            size: 16,
                                          ),
                                          label: Text(ui.chatMode),
                                        ),
                                        ButtonSegment(
                                          value: TelegramConversationViewMode
                                              .waterfall,
                                          icon: const Icon(
                                            Icons.dashboard_rounded,
                                            size: 16,
                                          ),
                                          label: Text(ui.waterfallMode),
                                        ),
                                        ButtonSegment(
                                          value:
                                              TelegramConversationViewMode.feed,
                                          icon: const Icon(
                                            Icons.view_agenda_rounded,
                                            size: 16,
                                          ),
                                          label: Text(ui.feedMode),
                                        ),
                                      ],
                                      selected: {defaultViewMode},
                                      onSelectionChanged: (set) {
                                        if (set.isNotEmpty) {
                                          onChangeDefaultViewMode(set.first);
                                        }
                                      },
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
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    Text(
                                      isZh ? '默认会话筛选' : 'Default chat filter',
                                      style: textTheme.titleSmall?.copyWith(
                                        fontWeight: FontWeight.w600,
                                      ),
                                    ),
                                    const SizedBox(height: 10),
                                    SegmentedButton<TelegramChatFilter>(
                                      segments: [
                                        ButtonSegment(
                                          value: TelegramChatFilter.all,
                                          label: Text(ui.allChats),
                                        ),
                                        ButtonSegment(
                                          value: TelegramChatFilter.direct,
                                          label: Text(ui.directChats),
                                        ),
                                        ButtonSegment(
                                          value: TelegramChatFilter.groups,
                                          label: Text(ui.groupChats),
                                        ),
                                        ButtonSegment(
                                          value: TelegramChatFilter.channels,
                                          label: Text(ui.channels),
                                        ),
                                      ],
                                      selected: {defaultFilter},
                                      onSelectionChanged: (set) {
                                        if (set.isNotEmpty) {
                                          onChangeDefaultFilter(set.first);
                                        }
                                      },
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
                                contentPadding: const EdgeInsets.symmetric(
                                  horizontal: 16,
                                  vertical: 4,
                                ),
                                leading: const Icon(
                                  Icons.view_sidebar_outlined,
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
                              if (onOpenGlobalSettings != null) ...[
                                Divider(
                                  height: 1,
                                  color: scheme.outlineVariant.withValues(
                                    alpha: 0.4,
                                  ),
                                ),
                                ListTile(
                                  contentPadding: const EdgeInsets.symmetric(
                                    horizontal: 16,
                                    vertical: 4,
                                  ),
                                  leading: const Icon(Icons.settings_outlined),
                                  title: Text(
                                    isZh
                                        ? '打开 Ptilo 全局设置'
                                        : 'Open Ptilo global settings',
                                  ),
                                  subtitle: Text(
                                    isZh
                                        ? '外观主题、代理网络、侧边栏与存储配置'
                                        : 'Theme, network proxy, sidebar, and storage',
                                  ),
                                  trailing: const Icon(
                                    Icons.chevron_right_rounded,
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
                ),
              ),
            ),
          ],
        ),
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
