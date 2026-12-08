import 'package:flutter/material.dart';
import 'ptilo_license_text.g.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:venire_design_system/venire_design_system.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_l10n.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_sections.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

/// 1:1 对齐原版 `ResetDataDialog.kt`：确认重置本地统计/缓存数据弹窗。
Future<bool?> showPtiloResetDataDialog(
  BuildContext context, {
  String? title,
  String? message,
  Future<void> Function()? onConfirm,
}) {
  return showVenireOverlay<bool>(
    context: context,
    builder: (ctx) {
      final scheme = Theme.of(ctx).colorScheme;
      final tt = Theme.of(ctx).textTheme;
      return VenireExpressiveThemeBridge(
        child: Dialog(
          key: const ValueKey('ptilo_reset_data_dialog'),
          backgroundColor: scheme.surfaceContainerHigh,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(28),
          ),
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 380),
            child: Padding(
              padding: const EdgeInsets.all(24),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Icon(
                    Icons.restart_alt_rounded,
                    size: 26,
                    color: scheme.secondary,
                  ),
                  const SizedBox(height: 14),
                  Text(
                    title ?? ptiloL10n(ctx, '重置全部数据？', 'Reset all data?'),
                    textAlign: TextAlign.center,
                    style: tt.headlineSmall?.copyWith(
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                  const SizedBox(height: 12),
                  Text(
                    message ??
                        ptiloL10n(
                          ctx,
                          '此操作将重置本地缓存与统计记录，不会影响 Pixiv 云端收藏与账号。',
                          'Resets local cache & statistics without affecting Pixiv cloud bookmarks.',
                        ),
                    style: tt.bodyMedium?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                  const SizedBox(height: 22),
                  Row(
                    mainAxisAlignment: MainAxisAlignment.end,
                    children: [
                      TextButton(
                        onPressed: () => Navigator.of(ctx).pop(false),
                        child: Text(t.ptilo.cancel),
                      ),
                      const SizedBox(width: 8),
                      FilledButton(
                        key: const ValueKey('ptilo_reset_data_confirm'),
                        onPressed: () async {
                          await onConfirm?.call();
                          if (ctx.mounted) Navigator.of(ctx).pop(true);
                        },
                        child: Text(ptiloL10n(ctx, '确定', 'OK')),
                      ),
                    ],
                  ),
                ],
              ),
            ),
          ),
        ),
      );
    },
  );
}

/// 1:1 对齐原版 `LicenseBottomSheet.kt`：完整 GNU GPL v3.0 协议展示抽屉。
Future<void> showPtiloLicenseBottomSheet(BuildContext context) {
  return VenireAdaptiveSheet.show<void>(
    context: context,
    title: 'GNU GPL v3.0',
    fitsContent: false,
    detents: const [0.72, 0.92],
    builder: (ctx, scrollController) {
      final scheme = Theme.of(ctx).colorScheme;
      final tt = Theme.of(ctx).textTheme;
      TextSpan span(PtiloLicenseSpan s) => switch (s.kind) {
            PtiloLicenseSpanKind.heading => TextSpan(
                text: s.text,
                style: TextStyle(fontSize: tt.titleLarge?.fontSize),
              ),
            PtiloLicenseSpanKind.section => TextSpan(
                text: s.text,
                style: TextStyle(fontSize: tt.titleMedium?.fontSize),
              ),
            PtiloLicenseSpanKind.link => TextSpan(
                text: s.text,
                style: TextStyle(
                  color: scheme.primary,
                  decoration: TextDecoration.underline,
                ),
              ),
            PtiloLicenseSpanKind.text => TextSpan(text: s.text),
          };
      return VenireExpressiveThemeBridge(
        child: ListView.builder(
          key: const ValueKey('ptilo_license_bottom_sheet'),
          controller: scrollController,
          padding: const EdgeInsets.symmetric(horizontal: 16),
          itemCount: ptiloLicenseParagraphs.length + 1,
          itemBuilder: (ctx, i) {
            if (i == 0) {
              return Column(
                children: [
                  Padding(
                    padding: const EdgeInsets.only(top: 16, bottom: 4),
                    child: Text(
                      'GNU GENERAL PUBLIC LICENSE',
                      style: tt.headlineSmall,
                      textAlign: TextAlign.center,
                    ),
                  ),
                  Padding(
                    padding: const EdgeInsets.only(bottom: 16),
                    child: Text(
                      'Version 3, 29 June 2007',
                      style: tt.titleSmall?.copyWith(
                        color: scheme.onSurfaceVariant,
                      ),
                      textAlign: TextAlign.center,
                    ),
                  ),
                ],
              );
            }
            return Padding(
              key: ValueKey('ptilo_license_paragraph_${i - 1}'),
              padding: const EdgeInsets.symmetric(vertical: 12),
              child: Text.rich(
                TextSpan(
                  children: [
                    for (final s in ptiloLicenseParagraphs[i - 1]) span(s),
                  ],
                ),
                style: tt.bodyMedium,
              ),
            );
          },
        ),
      );
    },
  );
}

/// 1:1 对齐原版 `LocaleBottomSheet.kt`：界面语言选择底部抽屉，写入 `ui.language`。
Future<void> showPtiloLocaleBottomSheet(
  BuildContext context,
  PtiloSettingsStore store,
) {
  return VenireAdaptiveSheet.show<void>(
    context: context,
    title: t.ptilo.interface_language_language,
    fitsContent: true,
    detents: const [0.46, 0.72],
    builder: (ctx, _) {
      final tt = Theme.of(ctx).textTheme;
      return VenireExpressiveThemeBridge(
        child: Padding(
          key: const ValueKey('ptilo_locale_bottom_sheet'),
          padding: const EdgeInsets.fromLTRB(20, 4, 20, 24),
          child: ListenableBuilder(
            listenable: store,
            builder: (ctx, _) {
              final translations = ptiloSettingTranslations(ctx);
              final current = translations.$meta.locale;
              final locales = [
                (
                  AppLocale.zhCn,
                  translations.ptilo.simplified_chinese,
                  'zh_CN',
                ),
                (AppLocale.enUs, 'English', 'en_US'),
              ];
              return Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  for (var i = 0; i < locales.length; i++)
                    PtiloSegmentedTile(
                      key: ValueKey('ptilo_locale_choice_${locales[i].$3}'),
                      index: i,
                      count: locales.length,
                      onTap: () {
                        Navigator.of(ctx).pop();
                        ptiloApplySettingsLocale(store, locales[i].$1);
                      },
                      child: Row(
                        children: [
                          Expanded(
                            child: Column(
                              crossAxisAlignment: CrossAxisAlignment.start,
                              children: [
                                Text(
                                  locales[i].$2,
                                  style: tt.titleSmall?.copyWith(
                                    fontWeight: FontWeight.w700,
                                  ),
                                ),
                                Text(locales[i].$3, style: tt.bodySmall),
                              ],
                            ),
                          ),
                          if (current == locales[i].$1)
                            const Icon(Icons.check_circle_rounded, size: 20),
                        ],
                      ),
                    ),
                ],
              );
            },
          ),
        ),
      );
    },
  );
}

/// 1:1 对齐原版 `CreateTopicBottomSheet.kt`：新建主题标签/话题抽屉。
Future<({String name, Color color, M3EShapeKind shape})?>
showPtiloCreateTopicBottomSheet(BuildContext context) {
  final ctrl = TextEditingController();
  Color selectedColor = const Color(0xFF5D7A44);
  M3EShapeKind selectedShape = M3EShapeKind.clover4Leaf;

  return VenireAdaptiveSheet.show<
    ({String name, Color color, M3EShapeKind shape})
  >(
    context: context,
    title: ptiloL10n(context, '新建主题标签', 'Create New Topic'),
    fitsContent: true,
    detents: const [0.58, 0.85],
    builder: (ctx, _) => StatefulBuilder(
      builder: (ctx, setState) {
        return VenireExpressiveThemeBridge(
          child: SingleChildScrollView(
            key: const ValueKey('ptilo_create_topic_bottom_sheet'),
            padding: const EdgeInsets.fromLTRB(20, 4, 20, 24),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                TextField(
                  key: const ValueKey('create_topic_name_input'),
                  controller: ctrl,
                  decoration: InputDecoration(
                    labelText: ptiloL10n(ctx, '主题名称', 'Topic Name'),
                    border: OutlineInputBorder(
                      borderRadius: BorderRadius.circular(16),
                    ),
                  ),
                ),
                const SizedBox(height: 14),
                _TopicShapeColorSection(
                  selectedColor: selectedColor,
                  selectedShape: selectedShape,
                  onColorChanged: (c) => setState(() => selectedColor = c),
                  onShapeChanged: (s) => setState(() => selectedShape = s),
                ),
                const SizedBox(height: 16),
                Row(
                  mainAxisAlignment: MainAxisAlignment.end,
                  children: [
                    TextButton(
                      onPressed: () => Navigator.of(ctx).pop(),
                      child: Text(t.ptilo.cancel),
                    ),
                    const SizedBox(width: 8),
                    FilledButton(
                      onPressed: () {
                        final name = ctrl.text.trim();
                        if (name.isEmpty) return;
                        Navigator.of(ctx).pop((
                          name: name,
                          color: selectedColor,
                          shape: selectedShape,
                        ));
                      },
                      child: Text(ptiloL10n(ctx, '创建', 'Create')),
                    ),
                  ],
                ),
              ],
            ),
          ),
        );
      },
    ),
  );
}

/// 1:1 对齐原版 `TopicShapeColorBottomSheet.kt`：编辑主题形状与色彩抽屉。
Future<({Color color, M3EShapeKind shape})?>
showPtiloTopicShapeColorBottomSheet(
  BuildContext context, {
  Color initialColor = const Color(0xFF5D7A44),
  M3EShapeKind initialShape = M3EShapeKind.clover4Leaf,
}) {
  Color selectedColor = initialColor;
  M3EShapeKind selectedShape = initialShape;
  return VenireAdaptiveSheet.show<({Color color, M3EShapeKind shape})>(
    context: context,
    title: ptiloL10n(context, '主题形状与色彩', 'Topic Shape & Color'),
    fitsContent: true,
    detents: const [0.52, 0.8],
    builder: (ctx, _) => StatefulBuilder(
      builder: (ctx, setState) {
        return VenireExpressiveThemeBridge(
          child: SingleChildScrollView(
            key: const ValueKey('ptilo_topic_shape_color_bottom_sheet'),
            padding: const EdgeInsets.fromLTRB(20, 4, 20, 24),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                _TopicShapeColorSection(
                  selectedColor: selectedColor,
                  selectedShape: selectedShape,
                  onColorChanged: (c) => setState(() => selectedColor = c),
                  onShapeChanged: (s) => setState(() => selectedShape = s),
                ),
                const SizedBox(height: 16),
                Align(
                  alignment: Alignment.centerRight,
                  child: FilledButton(
                    onPressed: () => Navigator.of(
                      ctx,
                    ).pop((color: selectedColor, shape: selectedShape)),
                    child: Text(t.ptilo.done),
                  ),
                ),
              ],
            ),
          ),
        );
      },
    ),
  );
}

/// 1:1 对齐原版 `DeleteTopicDialog.kt`：双错误层级删除确认弹窗。
Future<String?> showPtiloDeleteTopicDialog(
  BuildContext context, {
  required String topicName,
}) {
  return showVenireOverlay<String>(
    context: context,
    builder: (ctx) {
      final scheme = Theme.of(ctx).colorScheme;
      final tt = Theme.of(ctx).textTheme;
      return VenireExpressiveThemeBridge(
        child: Dialog(
          key: const ValueKey('ptilo_delete_topic_dialog'),
          backgroundColor: scheme.surfaceContainerHigh,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(28),
          ),
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 380),
            child: Padding(
              padding: const EdgeInsets.all(24),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  Icon(
                    Icons.delete_outline_rounded,
                    size: 26,
                    color: scheme.secondary,
                  ),
                  const SizedBox(height: 12),
                  Text(
                    ptiloL10n(ctx, '删除主题？', 'Delete Topic?'),
                    style: tt.headlineSmall?.copyWith(
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                  const SizedBox(height: 10),
                  Text(
                    ptiloL10n(
                      ctx,
                      '选择仅移除「$topicName」，或同时清理关联统计。',
                      'Delete "$topicName" alone or with its statistics.',
                    ),
                    style: tt.bodyMedium?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                  const SizedBox(height: 18),
                  SizedBox(
                    width: double.infinity,
                    child: FilledButton.tonal(
                      style: FilledButton.styleFrom(
                        backgroundColor: scheme.errorContainer,
                        foregroundColor: scheme.onErrorContainer,
                      ),
                      onPressed: () => Navigator.of(ctx).pop('topic_only'),
                      child: Text(ptiloL10n(ctx, '仅删除主题', 'Delete Topic')),
                    ),
                  ),
                  const SizedBox(height: 6),
                  SizedBox(
                    width: double.infinity,
                    child: FilledButton(
                      style: FilledButton.styleFrom(
                        backgroundColor: scheme.error,
                        foregroundColor: scheme.onError,
                      ),
                      onPressed: () => Navigator.of(ctx).pop('topic_and_stats'),
                      child: Text(
                        ptiloL10n(ctx, '删除主题与统计', 'Delete Topic & Stats'),
                      ),
                    ),
                  ),
                  const SizedBox(height: 6),
                  TextButton(
                    onPressed: () => Navigator.of(ctx).pop(),
                    child: Text(t.ptilo.cancel),
                  ),
                ],
              ),
            ),
          ),
        ),
      );
    },
  );
}

class _TopicShapeColorSection extends StatelessWidget {
  const _TopicShapeColorSection({
    required this.selectedColor,
    required this.selectedShape,
    required this.onColorChanged,
    required this.onShapeChanged,
  });

  final Color selectedColor;
  final M3EShapeKind selectedShape;
  final ValueChanged<Color> onColorChanged;
  final ValueChanged<M3EShapeKind> onShapeChanged;

  static const _colors = [
    Color(0xFF5D7A44),
    Color(0xFF4F6D7A),
    Color(0xFF9C4146),
    Color(0xFF6B5B95),
    Color(0xFF2E6F5E),
    Color(0xFFBF6D18),
  ];

  static const _shapes = [
    M3EShapeKind.clover4Leaf,
    M3EShapeKind.cookie7Sided,
    M3EShapeKind.sunny,
    M3EShapeKind.flower,
    M3EShapeKind.softBurst,
    M3EShapeKind.arch,
  ];

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Wrap(
          spacing: 10,
          runSpacing: 10,
          children: [
            for (final c in _colors)
              GestureDetector(
                onTap: () => onColorChanged(c),
                child: Container(
                  width: 34,
                  height: 34,
                  decoration: BoxDecoration(
                    color: c,
                    shape: BoxShape.circle,
                    border: c == selectedColor
                        ? Border.all(color: scheme.onSurface, width: 2.5)
                        : null,
                  ),
                  child: c == selectedColor
                      ? const Icon(
                          Icons.check_rounded,
                          size: 16,
                          color: Colors.white,
                        )
                      : null,
                ),
              ),
          ],
        ),
        const SizedBox(height: 12),
        Wrap(
          spacing: 10,
          runSpacing: 10,
          children: [
            for (final sh in _shapes)
              GestureDetector(
                onTap: () => onShapeChanged(sh),
                child: M3EShapeContainer(
                  kind: sh,
                  width: 40,
                  height: 40,
                  color: sh == selectedShape
                      ? scheme.primaryContainer
                      : scheme.surfaceContainerHigh,
                  child: Center(
                    child: sh == selectedShape
                        ? Icon(
                            Icons.check_rounded,
                            size: 16,
                            color: scheme.primary,
                          )
                        : null,
                  ),
                ),
              ),
          ],
        ),
      ],
    );
  }
}
