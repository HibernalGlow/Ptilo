part of 'ptilo_settings_panes_system.dart';

extension _PtiloSystemDownloadAboutPanes on _PtiloSystemSettingsDetailPaneState {
  List<Widget> _buildDownloadPane(BuildContext context) {
    final store = widget.settingsStore;
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final concurrent = store.intValue('download.concurrent', 3);
    final r18Split = store.boolValue('download.r18DivideSave', false);
    final aiSplit = store.boolValue(
      'download.AIDivideSave',
      store.boolValue('download.aiDivideSave', false),
    );
    final ugoiraFmt = store.stringValue('download.ugoiraSaveFormat', 'GIF');
    final conflict = store.stringValue('download.conflictStrategy', 'OVERWRITE');
    final pageFrom1 = store.boolValue('download.pageIndexFrom1', true);
    final padZero = store.boolValue('download.padPageNumber', false);

    return [
      KeyedSubtree(
        key: _jumpKeys[0],
        child: PtiloSettingsSectionHeading(
          title: ptiloL10n(context, '下载基础配置', 'Download Basics'),
        ),
      ),
      Column(
        children: [
          PtiloSegmentedTile(
            index: 0,
            count: 2,
            child: PtiloLabeledSliderRow(
              label: ptiloL10n(context, '并发下载任务数', 'Concurrent Downloads'),
              valueText: ptiloL10n(
                context,
                '$concurrent 线程',
                '$concurrent threads',
              ),
              value: concurrent.toDouble(),
              min: 1,
              max: 8,
              divisions: 7,
              trailingIcon: Icons.bolt_rounded,
              onChanged: (v) => store.setValue('download.concurrent', v.round()),
            ),
          ),
          PtiloSegmentedTile(
            index: 1,
            count: 2,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                TextField(
                  controller: _dirCtrl,
                  onChanged: (v) => store.setValue('download.dir', v.trim()),
                  decoration: InputDecoration(
                    isDense: true,
                    filled: true,
                    fillColor: scheme.surfaceContainerHigh,
                    labelText: ptiloL10n(
                      context,
                      '保存基础目录（留空为默认）',
                      'Save Base Directory (blank = default)',
                    ),
                    border: OutlineInputBorder(
                      borderRadius: BorderRadius.circular(16),
                      borderSide: BorderSide.none,
                    ),
                  ),
                ),
                const SizedBox(height: 10),
                TextField(
                  controller: _templateCtrl,
                  onSubmitted: (v) {
                    widget.controller.updateDownloadPathTemplate(v);
                    store.setValue('download.pathTemplate', v);
                  },
                  onChanged: (v) => store.setValue('download.pathTemplate', v),
                  decoration: InputDecoration(
                    isDense: true,
                    filled: true,
                    fillColor: scheme.surfaceContainerHigh,
                    labelText: ptiloL10n(
                      context,
                      '文件命名模板 ({id} {title} {page})',
                      'Filename Template ({id} {title} {page})',
                    ),
                    border: OutlineInputBorder(
                      borderRadius: BorderRadius.circular(16),
                      borderSide: BorderSide.none,
                    ),
                  ),
                ),
                const SizedBox(height: 6),
                Text(
                  '${ptiloL10n(context, '预览', 'Preview')}: 123456_${ptiloL10n(context, '示例作品', 'Sample')}_p${pageFrom1 ? (padZero ? '01' : '1') : (padZero ? '00' : '0')}.jpg',
                  style: tt.bodySmall?.copyWith(color: scheme.primary),
                ),
                Text(
                  ptiloL10n(
                    context,
                    '变量: {id} {title} {page} {author} {ext} · 条件块 {?_p=1:_p{page}} · 补零 {page:000}',
                    'Vars: {id} {title} {page} {author} {ext}',
                  ),
                  style: tt.labelSmall?.copyWith(color: scheme.onSurfaceVariant),
                ),
              ],
            ),
          ),
        ],
      ),
      KeyedSubtree(
        key: _jumpKeys[1],
        child: PtiloSettingsSectionHeading(
          title: ptiloL10n(context, '插画文件同名时', 'On Filename Conflict'),
        ),
      ),
      PtiloConnectedPillGroup<String>(
        keyPrefix: 'dl_conflict',
        selectedValue: conflict,
        onSelected: (v) => store.setValue('download.conflictStrategy', v),
        options: [
          (value: 'SKIP', label: ptiloL10n(context, '跳过', 'Skip'), icon: null),
          (
            value: 'OVERWRITE',
            label: ptiloL10n(context, '覆盖', 'Overwrite'),
            icon: null,
          ),
          (
            value: 'RENAME',
            label: ptiloL10n(context, '另存', 'Rename'),
            icon: null,
          ),
        ],
      ),
      Column(
        children: [
          PtiloSegmentedSwitchTile(
            index: 0,
            count: 2,
            icon: Icons.grid_view_rounded,
            title: ptiloL10n(context, '页码从 1 开始', 'Page Index From 1'),
            subtitle: 'p0 -> p1',
            value: pageFrom1,
            onChanged: (v) => store.setValue('download.pageIndexFrom1', v),
          ),
          PtiloSegmentedSwitchTile(
            index: 1,
            count: 2,
            icon: Icons.grid_view_rounded,
            title: ptiloL10n(context, '页码补零', 'Zero-Pad Page Number'),
            subtitle: 'p1 -> p01',
            value: padZero,
            onChanged: (v) => store.setValue('download.padPageNumber', v),
          ),
        ],
      ),
      KeyedSubtree(
        key: _jumpKeys[2],
        child: PtiloSettingsGroupCard(
          title: t.ptilo.concurrent_threads_animated_format_category_routing,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              PtiloConnectedPillGroup<String>(
                keyPrefix: 'dl_ugoira_fmt',
                selectedValue: ugoiraFmt,
                onSelected: (fmt) =>
                    store.setValue('download.ugoiraSaveFormat', fmt),
                options: const [
                  (value: 'GIF', label: 'GIF', icon: null),
                  (value: 'WebP', label: 'WebP', icon: null),
                  (value: 'ZIP', label: 'ZIP', icon: null),
                ],
              ),
              const SizedBox(height: 10),
              PtiloSegmentedSwitchTile(
                index: 0,
                count: 2,
                title: t.ptilo.save_r_18_artworks_in_a_separate_directory,
                value: r18Split,
                onChanged: (v) => store.setValue('download.r18DivideSave', v),
              ),
              PtiloSegmentedSwitchTile(
                index: 1,
                count: 2,
                title: t.ptilo.save_ai_artworks_in_a_separate_directory,
                value: aiSplit,
                onChanged: (v) => store.setValue('download.AIDivideSave', v),
              ),
            ],
          ),
        ),
      ),
      if (widget.controller.previousPathTemplate != null)
        KeyedSubtree(
          key: _jumpKeys[3],
          child: OutlinedButton(
            onPressed: () {
              widget.controller.rollbackDownloadPathTemplate();
              _templateCtrl.text = widget.controller.downloadPathTemplate;
            },
            child: Text(t.ptilo.rollback),
          ),
        ),
      VenireSettingsWideSlot(child: PtiloDownloadPipelineStage(settingsStore: store)),
    ];
  }

  List<Widget> _buildAboutPane(BuildContext context) {
    final shell = VenireShellScope.maybeOf(context);
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;

    return [
      ?VenireHostSettings.maybeBuild(context),
      const PtiloSettingsWorkspaceCard(),
      // 1:1 复刻原版 AboutPtiloDetailPane Hero 徽章卡片
      M3ECard(
        variant: M3ECardVariant.filled,
        color: ptiloSettingsCardBackground(scheme),
        borderRadius: BorderRadius.circular(28),
        elevation: 0,
        padding: const EdgeInsets.all(20),
        child: Material(
          type: MaterialType.transparency,
          child: Row(
            children: [
              const PtiloBrandLogo(size: 76),
              const SizedBox(width: 18),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      'Ptilo',
                      style: tt.headlineSmall?.copyWith(
                        color: scheme.primary,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    const SizedBox(height: 4),
                    Container(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 10,
                        vertical: 3,
                      ),
                      decoration: BoxDecoration(
                        color: scheme.primaryContainer,
                        borderRadius: BorderRadius.circular(999),
                      ),
                      child: Text(
                        'v1.0.0-expressive (Desktop + CLI)',
                        style: tt.labelSmall?.copyWith(
                          color: scheme.onPrimaryContainer,
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                    ),
                    const SizedBox(height: 6),
                    Text(
                      ptiloL10n(
                        context,
                        '基于 Tomato Expressive UI 与 Pixiv-Shaft 核心网络架构打造的桌面与命令行一体化 Pixiv 客户端。',
                        'Material 3 Expressive & Agent-First Pixiv Client on Venire.',
                      ),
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
      ),
      Column(
        children: [
          PtiloSegmentedTile(
            index: 0,
            count: 4,
            child: Row(
              children: [
                const GlyphIcon(AppGlyphs.code, size: 20),
                const SizedBox(width: 14),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        ptiloL10n(
                          context,
                          'UI 与动效底座：nsh07/Tomato',
                          'UI & Motion Base: nsh07/Tomato',
                        ),
                        style: tt.titleSmall?.copyWith(
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                      Text(
                        ptiloL10n(
                          context,
                          '提供 Material 3 Expressive 动态配色、SegmentedListItem、悬浮 Dock 与弹性动效。',
                          'MD3E dynamic palette, SegmentedListItem, floating Dock & springs.',
                        ),
                        style: tt.bodySmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                    ],
                  ),
                ),
                Text(
                  ptiloL10n(context, '查看上游仓库', 'Open Repo'),
                  style: tt.labelMedium?.copyWith(
                    color: scheme.primary,
                    fontWeight: FontWeight.w700,
                  ),
                ),
              ],
            ),
          ),
          PtiloSegmentedTile(
            index: 1,
            count: 4,
            child: Row(
              children: [
                const GlyphIcon(AppGlyphs.connections, fill: 1.0, size: 20),
                const SizedBox(width: 14),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        ptiloL10n(
                          context,
                          '网络与业务子仓：CeuiLiSA/Pixiv-Shaft',
                          'Network & Domain: CeuiLiSA/Pixiv-Shaft',
                        ),
                        style: tt.titleSmall?.copyWith(
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                      Text(
                        ptiloL10n(
                          context,
                          '以 Git Submodule 方式直接复用 PixivHeaders、ImageHostManager 与网络策略。',
                          'Direct submodule reuse of PixivHeaders & ImageHostManager.',
                        ),
                        style: tt.bodySmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                    ],
                  ),
                ),
                Text(
                  ptiloL10n(context, '查看上游仓库', 'Open Repo'),
                  style: tt.labelMedium?.copyWith(
                    color: scheme.primary,
                    fontWeight: FontWeight.w700,
                  ),
                ),
              ],
            ),
          ),
          PtiloSegmentedTile(
            index: 2,
            count: 4,
            child: Row(
              children: [
                const GlyphIcon(AppGlyphs.info, size: 20),
                const SizedBox(width: 14),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        ptiloL10n(
                          context,
                          'Agent-First 命令行与共享存储',
                          'Agent-First CLI & Shared Storage',
                        ),
                        style: tt.titleSmall?.copyWith(
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                      Text(
                        '${widget.controller.capabilities?.backendEngine ?? 'ptilo-pure-kotlin-cmp'} · ${widget.controller.client.transport.transportName}',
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
          PtiloSegmentedTile(
            key: const ValueKey('about_open_license_sheet'),
            index: 3,
            count: 4,
            onTap: () => showPtiloLicenseBottomSheet(context),
            child: Row(
              children: [
                const GlyphIcon(AppGlyphs.gavel, size: 20),
                const SizedBox(width: 14),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        ptiloL10n(
                          context,
                          '开源许可证：GNU GPL v3.0',
                          'Open-Source License: GNU GPL v3.0',
                        ),
                        style: tt.titleSmall?.copyWith(
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                      Text(
                        ptiloL10n(
                          context,
                          '点击查看完整许可证条款',
                          'Tap to view full license terms',
                        ),
                        style: tt.bodySmall?.copyWith(
                          color: scheme.onSurfaceVariant,
                        ),
                      ),
                    ],
                  ),
                ),
                Text(
                  ptiloL10n(context, '查看协议', 'View License'),
                  style: tt.labelMedium?.copyWith(
                    color: scheme.primary,
                    fontWeight: FontWeight.w700,
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
      if (shell != null)
        PtiloSettingsGroupCard(
          title: t.ptilo.venire_workspace_switch,
          subtitle: t
              .ptilo
              .switch_rossi_ptilo_inside_the_unified_shell_1_2_on_macos_too,
          child: Column(
            children: [
              for (final module in shell.modules)
                Padding(
                  padding: const EdgeInsets.only(bottom: 8),
                  child: ListTile(
                    key: ValueKey(
                      'ptilo_settings_switch_${module.descriptor.id}',
                    ),
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(14),
                    ),
                    tileColor: module.descriptor.id == shell.activeModuleId
                        ? scheme.primaryContainer
                        : scheme.surfaceContainerHigh,
                    leading: VenireAutoGlyphIcon.fromIconData(module.icon),
                    title: Text(module.descriptor.displayName),
                    subtitle: Text(
                      module.descriptor.summary,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                    ),
                    trailing: module.descriptor.id == shell.activeModuleId
                        ? Chip(label: Text(t.ptilo.current))
                        : FilledButton.tonal(
                            onPressed: () =>
                                shell.switchToModule(module.descriptor.id),
                            child: Text(t.ptilo.s_switch),
                          ),
                  ),
                ),
            ],
          ),
        ),
    ];
  }
}
