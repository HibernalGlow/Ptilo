import 'package:flutter/material.dart';

import 'translation/ptilo_detail_translation_scope.dart';

import 'package:ptilo_flutter/i18n/strings.g.dart';

import 'package:flutter/services.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/shell/ptilo_structural_back_policy.dart';

/// 1:1 对齐 Ptilo 评论子页（`PtiloInspectorCommentNavigation.kt` / `960db226e` + `11c19bc99`）：
/// - 顶栏刻意只保留标题、不放「返回详情」按钮，避免挤占标题空间；
/// - 返回操作收拢至底部输入栏左侧圆角胶囊，贴合浏览与打字时的视线和拇指落点；
/// - 绑定 `PopScope` 与 `Esc` 快捷键，仅退出评论子页而不退掉外层作品详情页。
class PtiloDetailFullCommentsPane extends StatelessWidget {
  const PtiloDetailFullCommentsPane({
    super.key,
    required this.comments,
    required this.localComments,
    required this.commentController,
    required this.onBack,
    required this.onSendComment,
    this.onOpenUser,
    this.client,
  });

  final List<PtiloIllustComment> comments;
  final List<String> localComments;
  final TextEditingController commentController;
  final VoidCallback onBack;
  final VoidCallback onSendComment;
  final void Function(int userId, String userName)? onOpenUser;
  final PtiloCoreClient? client;

  @override
  Widget build(BuildContext context) {
    final total = comments.length + localComments.length;
    final scheme = Theme.of(context).colorScheme;
    return VenirePredictiveBackContainer(
      enabled: TickerMode.valuesOf(context).enabled,
      interceptPopScope: true,
      onBack: () {
        PtiloNestedBackScope.consume(context);
        onBack();
      },
      child: CallbackShortcuts(
        bindings: {const SingleActivator(LogicalKeyboardKey.escape): onBack},
        child: VenireSurfaceCard(
          padding: EdgeInsets.zero,
          key: const ValueKey('ptilo_full_comments_pane'),
          margin: EdgeInsets.zero,
          child: Padding(
            padding: const EdgeInsets.all(12),
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                // 顶栏仅保留标题，刻意不放返回按钮（返回已统一收拢至底栏输入区左侧）。
                Padding(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 4,
                    vertical: 6,
                  ),
                  child: Semantics(
                    header: true,
                    child: Text(
                      t.ptilo.all_comments_total(ph1: total),
                      style: Theme.of(context).textTheme.titleMedium
                          ?.copyWith(fontWeight: FontWeight.w700),
                    ),
                  ),
                ),
                const VenireDivider(height: 1),
                Expanded(
                  child: (comments.isEmpty && localComments.isEmpty)
                      ? Center(child: Text(t.ptilo.no_comments_yet))
                      : ListView(
                          padding: const EdgeInsets.symmetric(vertical: 8),
                          children: [
                            for (final txt in localComments)
                              ListTile(
                                dense: true,
                                contentPadding: EdgeInsets.zero,
                                title: Text(txt),
                                subtitle: Text(t.ptilo.just_now),
                              ),
                            for (final cm in comments)
                              Builder(
                                builder: (context) {
                                  final canOpenUser =
                                      onOpenUser != null && cm.userId > 0;
                                  final resolvedName =
                                      cm.userName.trim().isEmpty
                                      ? '用户 #${cm.userId}'
                                      : cm.userName.trim();
                                  return ListTile(
                                    key: ValueKey(
                                      'ptilo_full_comment_item_${cm.id}',
                                    ),
                                    dense: true,
                                    contentPadding: EdgeInsets.zero,
                                    onTap: canOpenUser
                                        ? () => onOpenUser!(
                                            cm.userId,
                                            resolvedName,
                                          )
                                        : null,
                                    leading: PtiloAvatarImage(
                                      url: cm.userAvatarUrl,
                                      name: resolvedName,
                                      client: client,
                                      size: 28,
                                    ),
                                    title: Text(
                                      PtiloDetailTranslationScope.display(
                                        context,
                                        resolvedName, kind: PtiloTranslationContext.author,
                                        separator: ' / ',
                                      ),
                                    ),
                                    subtitle: Text(
                                      PtiloDetailTranslationScope.display(
                                        context,
                                        cm.comment,
                                      ),
                                    ),
                                    trailing: canOpenUser
                                        ? GlyphIcon(AppGlyphs.chevronForward, size: 18, color: scheme.onSurfaceVariant)
                                        : null,
                                  );
                                },
                              ),
                          ],
                        ),
                ),
                const SizedBox(height: 8),
                Row(
                  children: [
                    FilledButton.tonalIcon(
                      key: const ValueKey('ptilo_comments_bottom_back'),
                      onPressed: onBack,
                      icon: const GlyphIcon(AppGlyphs.arrowBack, size: 18),
                      label: Text(t.ptilo.back),
                    ),
                    const SizedBox(width: 8),
                    Expanded(
                      child: TextField(
                        controller: commentController,
                        decoration: InputDecoration(
                          isDense: true,
                          filled: true,
                          fillColor: Theme.of(context)
                              .colorScheme
                              .surfaceContainerHighest
                              .withValues(alpha: 0.6),
                          contentPadding: const EdgeInsets.symmetric(
                            horizontal: 14,
                            vertical: 10,
                          ),
                          hintText: t.ptilo.post_a_comment,
                        ),
                      ),
                    ),
                    const SizedBox(width: 8),
                    FilledButton.tonal(
                      onPressed: onSendComment,
                      child: Text(t.ptilo.send),
                    ),
                  ],
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
