part of 'ptilo_settings_panes_visual.dart';

extension _PtiloVisualSettingsReadingPanes on _PtiloVisualSettingsDetailPaneState {
  List<Widget> _buildPulseHubPane(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final inAppEnabled = settingsStore.boolValue(
      'navigation.inAppNotificationsEnabled',
      true,
    );
    final resumeNotify = settingsStore.boolValue(
      'navigation.inAppNotifyResumeProgress',
      true,
    );
    final notifPos = settingsStore.stringValue(
      'navigation.topNotificationPosition',
      'TOP_BAR_OVERLAY',
    );
    final notifDuration = settingsStore.intValue(
      'navigation.topNotificationDurationSeconds',
      0,
    );
    final sessionMuted = settingsStore.boolValue(
      'navigation.inAppNotificationSessionMuted',
      false,
    );

    final enabled = settingsStore.boolValue('navigation.pulseHubEnabled', true);
    final autoCarousel = settingsStore.boolValue(
      'navigation.pulseHubAutoCarousel',
      true,
    );
    final interval = settingsStore.intValue(
      'navigation.pulseHubCarouselIntervalSeconds',
      6,
    );

    return [
      KeyedSubtree(
        key: _jumpKeys[0],
        child: PtiloSettingsSectionHeading(
          title: ptiloL10n(context, '应用内通知', 'In-App Notifications'),
          trailing: _HeaderPill(
            label: ptiloL10n(context, '独立运行', 'Standalone'),
          ),
        ),
      ),
      Column(
        children: [
          PtiloSegmentedSwitchTile(
            index: 0,
            count: 2,
            icon: Icons.bolt_rounded,
            title: ptiloL10n(context, '启用应用内通知', 'Enable In-App Notifications'),
            subtitle: ptiloL10n(
              context,
              '独立负责所有应用内提醒；关闭下方脉搏中枢或底栏按钮时仍会正常弹出',
              'Handles all in-app alerts independently of Pulse Hub',
            ),
            value: inAppEnabled,
            onChanged: (v) => settingsStore.setValue(
              'navigation.inAppNotificationsEnabled',
              v,
            ),
          ),
          PtiloSegmentedSwitchTile(
            index: 1,
            count: 2,
            icon: Icons.bolt_rounded,
            title: ptiloL10n(
              context,
              '阅读进度恢复与跨设备接力',
              'Reading Progress Resume & Handoff',
            ),
            subtitle: ptiloL10n(
              context,
              '返回信息流或切换设备时提示一键恢复上次阅读位置',
              'Prompt one-tap resume when returning or switching devices',
            ),
            value: resumeNotify,
            onChanged: (v) => settingsStore.setValue(
              'navigation.inAppNotifyResumeProgress',
              v,
            ),
          ),
        ],
      ),
      PtiloSettingsGroupCard(
        title: ptiloL10n(context, '独立弹窗位置', 'Popup Position'),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            PtiloConnectedPillGroup<String>(
              keyPrefix: 'pulse_notif_pos',
              selectedValue: notifPos,
              onSelected: (v) =>
                  settingsStore.setValue('navigation.topNotificationPosition', v),
              options: [
                (
                  value: 'TOP_BAR_OVERLAY',
                  label: t.ptilo.stage_notif_pos_overlay,
                  icon: null,
                ),
                (
                  value: 'BELOW_TOP_BAR',
                  label: t.ptilo.stage_notif_pos_below,
                  icon: null,
                ),
                (
                  value: 'TOP_END',
                  label: t.ptilo.stage_notif_pos_top_end,
                  icon: null,
                ),
              ],
            ),
            const SizedBox(height: 12),
            Row(
              children: [
                Expanded(
                  child: Text(
                    ptiloL10n(context, '停留时长', 'Duration'),
                    style: Theme.of(context).textTheme.labelLarge?.copyWith(
                      color: scheme.primary,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ),
                Text(
                  notifDuration <= 0
                      ? t.ptilo.pulse_stage_sticky
                      : t.ptilo.pulse_stage_dismiss_in(ph1: notifDuration),
                  style: Theme.of(context).textTheme.labelSmall?.copyWith(
                    color: scheme.onSurfaceVariant,
                  ),
                ),
              ],
            ),
            const SizedBox(height: 8),
            PtiloConnectedPillGroup<int>(
              keyPrefix: 'pulse_notif_dur',
              selectedValue: notifDuration <= 0 ? 0 : notifDuration,
              onSelected: (v) => settingsStore.setValue(
                'navigation.topNotificationDurationSeconds',
                v,
              ),
              options: [
                (value: 0, label: ptiloL10n(context, '常驻', 'Sticky'), icon: null),
                (value: 5, label: '5s', icon: null),
                (value: 8, label: '8s', icon: null),
                (value: 12, label: '12s', icon: null),
                (value: 20, label: '20s', icon: null),
              ],
            ),
          ],
        ),
      ),
      // 试弹舞台：按当前方位与时长真实弹出一条通知。
      PtiloPulseNotificationStage(settingsStore: settingsStore),
      PtiloSegmentedTile(
        index: 0,
        count: 1,
        child: Row(
          children: [
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    ptiloL10n(context, '本次运行勿扰', 'Session Do Not Disturb'),
                    style: Theme.of(context).textTheme.titleSmall?.copyWith(
                      color: scheme.primary,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                  Text(
                    sessionMuted
                        ? ptiloL10n(
                            context,
                            '已静音，本次应用运行期间暂停弹出恢复通知',
                            'Muted for this session',
                          )
                        : ptiloL10n(
                            context,
                            '正常接收应用内通知',
                            'Receiving in-app notifications normally',
                          ),
                    style: Theme.of(context).textTheme.bodySmall?.copyWith(
                      color: scheme.onSurfaceVariant,
                    ),
                  ),
                ],
              ),
            ),
            TextButton(
              onPressed: () => settingsStore.setValue(
                'navigation.inAppNotificationSessionMuted',
                !sessionMuted,
              ),
              child: Text(
                sessionMuted
                    ? ptiloL10n(context, '恢复提醒', 'Resume')
                    : ptiloL10n(context, '暂时静音', 'Mute Now'),
              ),
            ),
          ],
        ),
      ),
      KeyedSubtree(
        key: _jumpKeys[1],
        child: PtiloSettingsSectionHeading(
          title: ptiloL10n(context, '脉搏信息中枢', 'Pulse Information Hub'),
          trailing: _HeaderPill(
            label: ptiloL10n(context, '可选容器', 'Optional'),
          ),
        ),
      ),
      PtiloSettingsGroupCard(
        title: t.ptilo.notifications_pulse_hub_config,
        subtitle: t
            .ptilo
            .desktop_sidebar_middle_notifications_mobile_top_bar_micro_capsules_and_auto_carousel_rhythm,
        child: Column(
          children: [
            PtiloSegmentedSwitchTile(
              index: 0,
              count: 2,
              icon: Icons.monitor_heart_rounded,
              title: t.ptilo.enable_pulse_hub,
              value: enabled,
              onChanged: (v) =>
                  settingsStore.setValue('navigation.pulseHubEnabled', v),
            ),
            PtiloSegmentedSwitchTile(
              index: 1,
              count: 2,
              icon: Icons.autorenew_rounded,
              title: t.ptilo.auto_carousel_notifications_quick_components,
              value: autoCarousel,
              onChanged: (v) =>
                  settingsStore.setValue('navigation.pulseHubAutoCarousel', v),
            ),
            const SizedBox(height: 10),
            PtiloLabeledSliderRow(
              label: t.ptilo.carousel_interval,
              valueText: '${interval}s',
              value: interval.toDouble(),
              min: 3,
              max: 20,
              divisions: 17,
              onChanged: (v) => settingsStore.setValue(
                'navigation.pulseHubCarouselIntervalSeconds',
                v.round(),
              ),
            ),
          ],
        ),
      ),
    ];
  }

  List<Widget> _buildReaderPane(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final defaultViewer = settingsStore.stringValue(
      'ptiloExtensions.defaultImageViewerMode',
      'COMIC_V3',
    );
    final viewerMode = settingsStore.stringValue('reader.mode', 'ADAPTIVE');
    final direction = settingsStore.stringValue('reader.direction', 'LTR');
    final novelFont = settingsStore.intValue('novelReader.fontSizeSp', 18);
    final novelLine = settingsStore.doubleValue('novelReader.lineHeightMultiplier', 1.6);
    final autoRestore = settingsStore.boolValue('novelReader.autoRestoreProgress', true);

    return [
      KeyedSubtree(
        key: _jumpKeys[0],
        child: PtiloSettingsSectionHeading(
          title: ptiloL10n(context, '多图阅读与翻页', 'Image & Comic Reading'),
        ),
      ),
      Column(
        children: [
          PtiloSegmentedTile(
            index: 0,
            count: 3,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(children: [
                  Icon(Icons.bookmark_rounded, size: 20, color: scheme.onSurfaceVariant),
                  const SizedBox(width: 14),
                  Expanded(child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                    Text(ptiloL10n(context, '点开图片默认阅读器', 'Default Image Reader'), style: tt.titleSmall?.copyWith(fontWeight: FontWeight.w700)),
                    Text(ptiloL10n(context, '控制点击大图时默认进入原生查看器还是 Shaft 漫画阅读器 V3（阅读器内随时可一键切换）', 'Choose Native or Comic V3 reader'), style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant)),
                  ])),
                ]),
                const SizedBox(height: 10),
                Padding(
                  padding: const EdgeInsets.only(left: 34),
                  child: PtiloConnectedPillGroup<String>(
                    keyPrefix: 'reader_default_viewer',
                    selectedValue: defaultViewer,
                    onSelected: (v) => settingsStore.setValue('ptiloExtensions.defaultImageViewerMode', v),
                    options: [
                      (value: 'NATIVE', label: t.ptilo.stage_viewer_native, icon: null),
                      (value: 'COMIC_V3', label: t.ptilo.stage_viewer_comic_v3, icon: null),
                      (value: 'AUTO_COMIC_FOR_MULTI_PAGE', label: t.ptilo.stage_viewer_auto_v3, icon: null),
                    ],
                  ),
                ),
              ],
            ),
          ),
          PtiloSegmentedTile(
            index: 1,
            count: 3,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(children: [
                  Icon(Icons.grid_view_rounded, size: 20, color: scheme.onSurfaceVariant),
                  const SizedBox(width: 14),
                  Expanded(child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                    Text(ptiloL10n(context, '多图查看方式', 'Multi-Image Viewer'), style: tt.titleSmall?.copyWith(fontWeight: FontWeight.w700)),
                    Text(ptiloL10n(context, '控制作品详情与画廊中的多图浏览引擎与排版方式', 'Controls multi-image browsing layout'), style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant)),
                  ])),
                ]),
                const SizedBox(height: 10),
                Padding(
                  padding: const EdgeInsets.only(left: 34),
                  child: PtiloConnectedPillGroup<String>(
                    keyPrefix: 'reader_mode',
                    selectedValue: viewerMode,
                    onSelected: (v) => settingsStore.setValue('reader.mode', v),
                    options: [
                      (value: 'PAGED', label: ptiloL10n(context, '分页浏览', 'Paged'), icon: null),
                      (value: 'ADAPTIVE', label: ptiloL10n(context, '自适应多图', 'Adaptive'), icon: null),
                    ],
                  ),
                ),
              ],
            ),
          ),
          PtiloSegmentedTile(
            index: 2,
            count: 3,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Row(children: [
                  Icon(Icons.view_day_outlined, size: 20, color: scheme.onSurfaceVariant),
                  const SizedBox(width: 14),
                  Expanded(child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
                    Text(ptiloL10n(context, '翻页阅读方向', 'Reading Direction'), style: tt.titleSmall?.copyWith(fontWeight: FontWeight.w700)),
                    Text(ptiloL10n(context, '左开适合常规图集，右开适合日漫阅读习惯', 'LTR for galleries, RTL for manga'), style: tt.bodySmall?.copyWith(color: scheme.onSurfaceVariant)),
                  ])),
                ]),
                const SizedBox(height: 10),
                Padding(
                  padding: const EdgeInsets.only(left: 34),
                  child: PtiloConnectedPillGroup<String>(
                    keyPrefix: 'reader_direction',
                    selectedValue: direction,
                    onSelected: (v) => settingsStore.setValue('reader.direction', v),
                    options: [
                      (value: 'LTR', label: ptiloL10n(context, '左开（LTR）', 'LTR'), icon: null),
                      (value: 'RTL', label: ptiloL10n(context, '右开（RTL）', 'RTL'), icon: null),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
      KeyedSubtree(
        key: _jumpKeys[1],
        child: PtiloSettingsSectionHeading(
          title: ptiloL10n(context, '小说阅读器', 'Novel Reader'),
        ),
      ),
      Column(
        children: [
          PtiloSegmentedTile(
            index: 0,
            count: 2,
            child: PtiloLabeledSliderRow(
              label: ptiloL10n(context, '小说正文字号', 'Novel Font Size'),
              valueText: '$novelFont sp',
              value: novelFont.toDouble(),
              min: 12,
              max: 28,
              divisions: 16,
              trailingIcon: Icons.article_rounded,
              onChanged: (v) => settingsStore.setValue('novelReader.fontSizeSp', v.round()),
            ),
          ),
          PtiloSegmentedTile(
            index: 1,
            count: 2,
            child: PtiloLabeledSliderRow(
              label: ptiloL10n(context, '小说行距倍数', 'Novel Line Height'),
              valueText: '${novelLine.toStringAsFixed(1)}x',
              value: novelLine,
              min: 1.2,
              max: 2.4,
              divisions: 12,
              onChanged: (v) => settingsStore.setValue('novelReader.lineHeightMultiplier', v),
            ),
          ),
        ],
      ),
      PtiloSegmentedSwitchTile(
        index: 0,
        count: 1,
        title: t.ptilo.silently_restore_the_last_reading_progress_each_time,
        value: autoRestore,
        onChanged: (v) => settingsStore.setValue('novelReader.autoRestoreProgress', v),
      ),
      PtiloReaderTestStage(settingsStore: settingsStore),
      PtiloNovelTypographyStage(settingsStore: settingsStore),
      PtiloNovelCardAndFilterStage(settingsStore: settingsStore),
      VenireImageReaderSettingsHost(fallback: (_) => const SizedBox.shrink()),
      VenireNovelReaderSettingsHost(fallback: (_) => const SizedBox.shrink()),
    ];
  }

  List<Widget> _buildBrowsePane(BuildContext context) {
    final recordHistory = settingsStore.boolValue(
      'browsing.recordHistory',
      true,
    );
    final insertRelated = settingsStore.boolValue(
      'browsing.insertRelatedOnBookmark',
      true,
    );
    final privateBookmark = settingsStore.boolValue(
      'bookmark.privateByDefault',
      false,
    );
    final allowUnbookmark = settingsStore.boolValue(
      'bookmark.allowUnbookmark',
      true,
    );
    final autoFollow = settingsStore.boolValue(
      'bookmark.followArtistOnBookmark',
      false,
    );
    final privateFollow = settingsStore.boolValue(
      'bookmark.privateFollowByDefault',
      false,
    );
    final filterRankBookmarked = settingsStore.boolValue(
      'browsing.filterRankBookmarked',
      false,
    );
    final filterRecmdBookmarked = settingsStore.boolValue(
      'browsing.filterRecmdBookmarked',
      false,
    );
    final searchFilterBookmarked = settingsStore.boolValue(
      'browsing.searchFilterBookmarked',
      false,
    );
    final resumeFeed = settingsStore.boolValue(
      'browsing.rememberFeedProgress',
      true,
    );
    final filterComment = settingsStore.boolValue(
      'bookmark.filterComment',
      settingsStore.boolValue('browsing.filterComment', false),
    );

    return [
      KeyedSubtree(
        key: _jumpKeys[0],
        child: PtiloSettingsSectionHeading(
          title: ptiloL10n(context, '足迹、收藏与关注', 'History, Bookmarks & Follow'),
        ),
      ),
      Column(
        children: [
          PtiloSegmentedSwitchTile(
            index: 0,
            count: 6,
            icon: Icons.history_rounded,
            title: t.ptilo.record_browse_footprint_history,
            subtitle: ptiloL10n(
              context,
              '查看作品时保存到历史足迹',
              'Save viewed artworks to browse history',
            ),
            value: recordHistory,
            onChanged: (v) =>
                settingsStore.setValue('browsing.recordHistory', v),
          ),
          PtiloSegmentedSwitchTile(
            index: 1,
            count: 6,
            icon: Icons.bolt_rounded,
            title: ptiloL10n(
              context,
              '收藏后自动插入相关推荐',
              'Insert Related Artworks on Bookmark',
            ),
            subtitle: ptiloL10n(
              context,
              '在推荐流中收藏作品后，自动将相关作品插入到当前卡片下方',
              'Automatically insert related artworks below bookmarked cards',
            ),
            value: insertRelated,
            onChanged: (v) => settingsStore.setValue(
              'browsing.insertRelatedOnBookmark',
              v,
            ),
          ),
          PtiloSegmentedSwitchTile(
            index: 2,
            count: 6,
            icon: Icons.favorite_rounded,
            title: t.ptilo.bookmark_artworks_privately_by_default,
            subtitle: ptiloL10n(
              context,
              '添加收藏时默认使用私密收藏模式',
              'Default to private bookmark visibility',
            ),
            value: privateBookmark,
            onChanged: (v) =>
                settingsStore.setValue('bookmark.privateByDefault', v),
          ),
          PtiloSegmentedSwitchTile(
            index: 3,
            count: 6,
            icon: Icons.close_rounded,
            title: ptiloL10n(context, '允许取消收藏', 'Allow Unbookmark'),
            subtitle: ptiloL10n(
              context,
              '再次点击已收藏按钮时取消收藏',
              'Tap bookmarked button again to remove bookmark',
            ),
            value: allowUnbookmark,
            onChanged: (v) =>
                settingsStore.setValue('bookmark.allowUnbookmark', v),
          ),
          PtiloSegmentedSwitchTile(
            index: 4,
            count: 6,
            icon: Icons.check_rounded,
            title: ptiloL10n(
              context,
              '收藏后自动关注',
              'Follow Artist on Bookmark',
            ),
            subtitle: ptiloL10n(
              context,
              '收藏画作后自动关注该作者',
              'Automatically follow artist after bookmarking',
            ),
            value: autoFollow,
            onChanged: (v) =>
                settingsStore.setValue('bookmark.followArtistOnBookmark', v),
          ),
          PtiloSegmentedSwitchTile(
            index: 5,
            count: 6,
            icon: Icons.contrast_rounded,
            title: ptiloL10n(
              context,
              '默认私密关注',
              'Private Follow by Default',
            ),
            subtitle: ptiloL10n(
              context,
              '关注画师时默认使用私密关注模式',
              'Default to private follow mode',
            ),
            value: privateFollow,
            onChanged: (v) =>
                settingsStore.setValue('bookmark.privateFollowByDefault', v),
          ),
        ],
      ),
      KeyedSubtree(
        key: _jumpKeys[1],
        child: PtiloSettingsSectionHeading(
          title: ptiloL10n(context, '已收藏作品过滤', 'Bookmarked Artwork Filter'),
        ),
      ),
      Column(
        children: [
          PtiloSegmentedSwitchTile(
            index: 0,
            count: 3,
            icon: Icons.grid_view_rounded,
            title: t.ptilo.hide_bookmarked_artworks_in_rankings,
            subtitle: ptiloL10n(
              context,
              '在日榜/周榜/月榜中自动过滤已收藏的作品',
              'Hide bookmarked artworks in daily/weekly/monthly rankings',
            ),
            value: filterRankBookmarked,
            onChanged: (v) =>
                settingsStore.setValue('browsing.filterRankBookmarked', v),
          ),
          PtiloSegmentedSwitchTile(
            index: 1,
            count: 3,
            icon: Icons.auto_awesome_rounded,
            title: t.ptilo.hide_bookmarked_artworks_in_the_recommendation_feed,
            value: filterRecmdBookmarked,
            onChanged: (v) =>
                settingsStore.setValue('browsing.filterRecmdBookmarked', v),
          ),
          PtiloSegmentedSwitchTile(
            index: 2,
            count: 3,
            icon: Icons.search_rounded,
            title: ptiloL10n(
              context,
              '搜索结果过滤已收藏',
              'Hide Bookmarked in Search Results',
            ),
            value: searchFilterBookmarked,
            onChanged: (v) =>
                settingsStore.setValue('browsing.searchFilterBookmarked', v),
          ),
        ],
      ),
      KeyedSubtree(
        key: _jumpKeys[2],
        child: PtiloSegmentedSwitchTile(
          index: 0,
          count: 1,
          icon: Icons.bookmark_added_rounded,
          title: t.ptilo.remember_waterfall_browse_progress_and_checkpoint_relay,
          value: resumeFeed,
          onChanged: (v) =>
              settingsStore.setValue('browsing.rememberFeedProgress', v),
        ),
      ),
      KeyedSubtree(
        key: _jumpKeys[3],
        child: Column(
          children: [
            PtiloSegmentedSwitchTile(
              index: 0,
              count: 3,
              icon: Icons.forum_rounded,
              title: ptiloL10n(context, '过滤无文字 / 垃圾评论', 'Filter Spam / Non-Text Comments'),
              value: filterComment,
              onChanged: (v) => settingsStore.setValue('bookmark.filterComment', v),
            ),
            PtiloSegmentedSwitchTile(
              index: 1,
              count: 3,
              icon: Icons.refresh,
              title: t.ptilo.recommend_artists_no_refresh,
              subtitle: t.ptilo.recommend_artists_no_refresh_hint,
              value: !settingsStore.boolValue('browsing.recommendedArtistsRefreshOnEnter', false),
              onChanged: (value) => settingsStore.setValue('browsing.recommendedArtistsRefreshOnEnter', !value),
            ),
            PtiloSegmentedSwitchTile(
              index: 2,
              count: 3,
              icon: Icons.expand_more,
              title: t.ptilo.recommend_auto_more,
              subtitle: t.ptilo.recommend_auto_more_hint,
              value: settingsStore.boolValue('browsing.autoLoadMoreRecommendations', false),
              onChanged: (value) => settingsStore.setValue('browsing.autoLoadMoreRecommendations', value),
            ),
          ],
        ),
      ),
      PtiloBrowseSandboxStage(settingsStore: settingsStore),
      PtiloSearchV3DefaultsStage(settingsStore: settingsStore),
      PtiloAiShieldAndMediaStage(settingsStore: settingsStore),
    ];
  }
}
