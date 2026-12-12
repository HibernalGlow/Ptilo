part of 'ptilo_settings_panes_visual.dart';

/// 「外观与详情」设置页（自主题页拆出，行为不变）。
extension _PtiloVisualSettingsAppearancePane
    on _PtiloVisualSettingsDetailPaneState {
  List<Widget> _buildAppearancePane(BuildContext context) {
    final translations = ptiloSettingTranslations(context);
    final shell = VenireShellScope.maybeOf(context);
    final savedLang = settingsStore.stringValue('ui.language', '');
    final langCode = savedLang == 'ja'
        ? 'ja'
        : (translations.$meta.locale == AppLocale.enUs ? 'en' : 'zh');
    final detailCustomization = loadPtiloDetailCustomization(settingsStore);
    final detailDefault = detailCustomization.defaultConfig;
    final overrideCount = detailCustomization.contextOverrides.length;
    void updateDetailDefault(
      PtiloDetailZoneConfig Function(PtiloDetailZoneConfig) transform,
    ) => savePtiloDetailCustomization(
      settingsStore,
      detailCustomization.withDefault(transform(detailDefault)),
    );
    final detailMode = switch (detailDefault.presentationStyle) {
      PtiloDetailPresentationStyle.sidePanel => 'docked_right',
      PtiloDetailPresentationStyle.floatingCenter => 'floating_center',
      PtiloDetailPresentationStyle.domeSheet => 'dome_expand',
    };
    final sidebarSide =
        detailDefault.sidebarSide == PtiloDetailSidebarSide.left
        ? 'left'
        : 'right';
    final sidebarWidth = detailDefault.sidebarWidth.round().clamp(280, 640);
    final hideSingleTab = settingsStore.boolValue(
      'appearance.hideSingleArtworkTab',
      true,
    );
    final pinSidebar = detailDefault.sidebarPinned;
    final showPlaceholder = settingsStore.boolValue(
      'appearance.showDetailPlaceholder',
      true,
    );
    final shapeMorph = settingsStore.boolValue(
      'appearance.shapeMorphEnabled',
      true,
    );
    final reducedMotion = settingsStore.boolValue(
      'appearance.reducedMotion',
      false,
    );
    final motionTier = VenireMotionTier.resolveFromSettings(
      rawTier: settingsStore.stringValue('appearance.motionTier', ''),
      legacyReducedMotion: reducedMotion,
      fallback: shell?.motionTier ?? VenireMotionTier.rich,
    );

    return [
      VenireSettingsWideSlot(
        child: PtiloAppearanceLiveStage(
          controller: controller,
          settingsStore: settingsStore,
        ),
      ),
      KeyedSubtree(
        key: _jumpKeys[0],
        child: PtiloSettingsGroupCard(
          title: t.ptilo.interface_language_language,
          subtitle: ptiloL10n(
            context,
            '切换后立即生效，完整支持简中 / English / 日本語',
            'Applies immediately across Simplified Chinese, English, and Japanese',
          ),
          child: PtiloConnectedPillGroup<String>(
            keyPrefix: 'appearance_lang',
            selectedValue: langCode,
            onSelected: (code) {
              if (code == 'ja') {
                settingsStore.setValue('ui.language', 'ja');
              } else {
                ptiloApplySettingsLocale(
                  settingsStore,
                  code == 'en' ? AppLocale.enUs : AppLocale.zhCn,
                );
              }
            },
            options: [
              (
                value: 'zh',
                label: translations.ptilo.simplified_chinese,
                icon: null,
              ),
              (value: 'en', label: 'English', icon: null),
              (value: 'ja', label: '日本語', icon: null),
            ],
          ),
        ),
      ),
      KeyedSubtree(
        key: _jumpKeys[1],
        child: PtiloSettingsGroupCard(
          title: t.ptilo.artwork_detail_expansion_expressive_motion,
          subtitle: t
              .ptilo
              .floating_center_by_default_on_mobile_desktop_supports_docked_sidebar_and_bento_wingspan,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              PtiloConnectedPillGroup<String>(
                keyPrefix: 'appearance_detail_mode',
                selectedValue: detailMode,
                onSelected: (v) => updateDetailDefault(
                  (c) => c.copyWith(
                    presentationStyle: switch (v) {
                      'floating_center' =>
                        PtiloDetailPresentationStyle.floatingCenter,
                      'dome_expand' => PtiloDetailPresentationStyle.domeSheet,
                      _ => PtiloDetailPresentationStyle.sidePanel,
                    },
                  ),
                ),
                options: [
                  (
                    value: 'docked_right',
                    label: t.ptilo.dock_right,
                    icon: null,
                  ),
                  (
                    value: 'floating_center',
                    label: t.ptilo.floating_center,
                    icon: null,
                  ),
                  (
                    value: 'dome_expand',
                    label: t.ptilo.dome_expand,
                    icon: null,
                  ),
                ],
              ),
              const SizedBox(height: 10),
              PtiloConnectedPillGroup<String>(
                keyPrefix: 'appearance_sidebar_side',
                selectedValue: sidebarSide,
                onSelected: (v) => updateDetailDefault(
                  (c) => c.copyWith(
                    sidebarSide: v == 'left'
                        ? PtiloDetailSidebarSide.left
                        : PtiloDetailSidebarSide.right,
                  ),
                ),
                options: [
                  (value: 'right', label: t.ptilo.dock_right, icon: null),
                  (value: 'left', label: t.ptilo.dock_left, icon: null),
                ],
              ),
              const SizedBox(height: 10),
              PtiloSegmentedSwitchTile(
                index: 0,
                count: 3,
                title: ptiloL10n(context, '固定侧栏 (Pin)', 'Pin Sidebar'),
                subtitle: ptiloL10n(
                  context,
                  '开启时详情栏停靠在主内容旁；关闭后以悬浮侧栏覆盖显示',
                  'Dock beside content when pinned; float over otherwise',
                ),
                value: pinSidebar,
                onChanged: (v) =>
                    updateDetailDefault((c) => c.copyWith(sidebarPinned: v)),
              ),
              PtiloSegmentedSwitchTile(
                index: 1,
                count: 3,
                title: ptiloL10n(
                  context,
                  '只有一个作品标签页时自动隐藏',
                  'Auto-hide Tab Bar for Single Artwork',
                ),
                subtitle: ptiloL10n(
                  context,
                  '打开多个作品时，可在详情标题栏切换标签页',
                  'Switch tabs in detail header when multiple artworks open',
                ),
                value: hideSingleTab,
                onChanged: (v) => settingsStore.setValue(
                  'appearance.hideSingleArtworkTab',
                  v,
                ),
              ),
              PtiloSegmentedSwitchTile(
                index: 2,
                count: 3,
                title: ptiloL10n(
                  context,
                  '未选中作品时显示占位面板',
                  'Show Placeholder When Empty',
                ),
                subtitle: ptiloL10n(
                  context,
                  '点击作品前也保留侧栏区域，避免内容宽度跳动',
                  'Keep sidebar region to prevent layout shift',
                ),
                value: showPlaceholder,
                onChanged: (v) => settingsStore.setValue(
                  'appearance.showDetailPlaceholder',
                  v,
                ),
              ),
              const SizedBox(height: 8),
              PtiloLabeledSliderRow(
                label: ptiloL10n(context, '侧栏宽度', 'Sidebar Width'),
                valueText: '${sidebarWidth}dp',
                value: sidebarWidth.toDouble(),
                min: 280,
                max: 640,
                divisions: 18,
                onChanged: (v) => updateDetailDefault(
                  (c) => c.copyWith(sidebarWidth: v.roundToDouble()),
                ),
              ),
              const SizedBox(height: 10),
              FilledButton.tonalIcon(
                key: const ValueKey('settings_open_detail_toolbar_customizer'),
                onPressed: () => showPtiloDetailLiveSettingsSheet(
                  context,
                  controller: controller,
                  settingsStore: settingsStore,
                ),
                icon: const GlyphIcon(AppGlyphs.sliders, size: 17),
                label: Text(
                  overrideCount > 0
                      ? ptiloL10n(
                          context,
                          '自定义详情工具区与场景覆盖（已独立配置 $overrideCount 个场景）',
                          'Customize Detail Toolbar & Contexts ($overrideCount overrides)',
                        )
                      : ptiloL10n(
                          context,
                          '自定义详情工具区与按场景覆盖（全局 / 回顾 / 画师 / 推荐 / 动态）',
                          'Customize Detail Toolbar & Per-Context Overrides',
                        ),
                ),
              ),
            ],
          ),
        ),
      ),
      PtiloImageLoadFrameSettingsCard(store: settingsStore),
      KeyedSubtree(
        key: _jumpKeys[2],
        child: PtiloSegmentedTile(
          key: const ValueKey('settings_open_thumbnail_customize'),
          index: 0,
          count: 2,
          onTap: () =>
              showPtiloThumbnailBarCustomizeDialog(context, settingsStore),
          child: Row(
            children: [
              const GlyphIcon(AppGlyphs.columnsTwo, size: 20),
              const SizedBox(width: 14),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      ptiloL10n(
                        context,
                        '多图缩略图底栏外观与细节',
                        'Thumbnail Strip Appearance & Details',
                      ),
                      style: Theme.of(context).textTheme.titleSmall
                          ?.copyWith(fontWeight: FontWeight.w700),
                    ),
                    Text(
                      ptiloL10n(
                        context,
                        '自定义数字角标位置、缩略图尺寸与数量、容器与形状风格',
                        'Customize indicator position, size, container and shape',
                      ),
                      style: Theme.of(context).textTheme.bodySmall,
                    ),
                  ],
                ),
              ),
              const GlyphIcon(AppGlyphs.chevronForward),
            ],
          ),
        ),
      ),
      PtiloSegmentedTile(
        key: const ValueKey('settings_open_danmaku_sheet'),
        index: 1,
        count: 2,
        onTap: () => showPtiloDanmakuControlSheet(context, controller),
        child: Row(
          children: [
            const GlyphIcon(AppGlyphs.subtitles, fill: 1.0, size: 20),
            const SizedBox(width: 14),
            Expanded(
              child: Text(
                ptiloL10n(context, '打开弹幕控制抽屉', 'Open Danmaku Control Sheet'),
                style: Theme.of(context).textTheme.titleSmall
                    ?.copyWith(fontWeight: FontWeight.w700),
              ),
            ),
            const GlyphIcon(AppGlyphs.chevronForward),
          ],
        ),
      ),
      KeyedSubtree(
        key: _jumpKeys[3],
        child: PtiloSettingsGroupCard(
          title: t.ptilo.artwork_comment_danmaku_sources_spam_filter,
          subtitle: t
              .ptilo
              .control_detail_page_scrolling_danmaku_sources_and_shaft_spam_interception,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              PtiloSegmentedSwitchTile(
                index: 0,
                count: 1,
                title: t.ptilo.enable_shaft_spam_non_text_comment_filter,
                value: controller.danmakuSpamFilterEnabled,
                onChanged: (v) {
                  controller.toggleDanmakuSpamFilter(v);
                  settingsStore.setValue('danmaku.spamFilterEnabled', v);
                },
              ),
              const SizedBox(height: 8),
              Wrap(
                spacing: 6,
                runSpacing: 6,
                children: [
                  for (final src in DanmakuSource.values)
                    VenireAnimatedPill(
                      label: src.label,
                      selected: controller.danmakuSources.contains(src),
                      onTap: () {
                        final next = !controller.danmakuSources.contains(src);
                        controller.toggleDanmakuSource(src, next);
                        settingsStore.setValue(
                          'danmaku.source.${src.name}',
                          next,
                        );
                      },
                    ),
                ],
              ),
            ],
          ),
        ),
      ),
      KeyedSubtree(
        key: _jumpKeys[4],
        child: Column(
          children: [
            PtiloSettingsGroupCard(
              title: translations.ptilo.motion_tier_title,
              subtitle: translations.ptilo.motion_tier_subtitle,
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  PtiloConnectedPillGroup<VenireMotionTier>(
                    keyPrefix: 'appearance_motion_tier',
                    selectedValue: motionTier,
                    onSelected: (tier) => settingsStore.updateAppearance(
                      shell: shell,
                      motionTier: tier,
                    ),
                    options: [
                      (
                        value: VenireMotionTier.off,
                        label: translations.ptilo.motion_tier_off,
                        icon: Icons.motion_photos_off_rounded,
                      ),
                      (
                        value: VenireMotionTier.reduced,
                        label: translations.ptilo.motion_tier_reduced,
                        icon: Icons.speed_rounded,
                      ),
                      (
                        value: VenireMotionTier.standard,
                        label: translations.ptilo.motion_tier_standard,
                        icon: Icons.auto_fix_normal_rounded,
                      ),
                      (
                        value: VenireMotionTier.rich,
                        label: translations.ptilo.motion_tier_rich,
                        icon: Icons.auto_awesome_rounded,
                      ),
                    ],
                  ),
                  const SizedBox(height: 8),
                  Text(
                    switch (motionTier) {
                      VenireMotionTier.off =>
                        translations.ptilo.motion_tier_desc_off,
                      VenireMotionTier.reduced =>
                        translations.ptilo.motion_tier_desc_reduced,
                      VenireMotionTier.standard =>
                        translations.ptilo.motion_tier_desc_standard,
                      VenireMotionTier.rich =>
                        translations.ptilo.motion_tier_desc_rich,
                    },
                    style: Theme.of(context).textTheme.bodySmall?.copyWith(
                      color: Theme.of(context).colorScheme.onSurfaceVariant,
                    ),
                  ),
                ],
              ),
            ),
            const SizedBox(height: 10),
            PtiloSegmentedSwitchTile(
              index: 0,
              count: 2,
              title: t.ptilo.md3e_shape_morphing_motion,
              value: shapeMorph,
              onChanged: (v) =>
                  settingsStore.setValue('appearance.shapeMorphEnabled', v),
            ),
            PtiloSegmentedSwitchTile(
              index: 1,
              count: 2,
              title: t.ptilo.reduce_motion_reduced_motion,
              value: reducedMotion,
              onChanged: (v) => settingsStore.updateAppearance(
                shell: shell,
                motionTier: v
                    ? VenireMotionTier.reduced
                    : VenireMotionTier.rich,
              ),
            ),
            const SizedBox(height: 12),
            PtiloDanmakuStudioStage(
              controller: controller,
              settingsStore: settingsStore,
            ),
            const SizedBox(height: 12),
            PtiloExpressiveShapeStage(settingsStore: settingsStore),
            const SizedBox(height: 12),
            PtiloRefreshStyleStage(settingsStore: settingsStore),
          ],
        ),
      ),
    ];
  }
}
