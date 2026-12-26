# 留存评分接入边界

对应 Venire OpenSpec `add-ptilo-keep-rating`，稳定 ID 为 `feature.ptilo.keep_rating_system`。复用 reactions RPC、SQLite 连接和 emojiReactions 同步域。现有留存事务、身份合并和恢复流程没有外部插件回调，因此在 Ptilo 维护以下接入点。无外部补丁文件。

## Rust

以 `rust/crates/` 为根。

- `ptilo-storage/src/lib.rs` 导出 `reaction_rating_repo.rs`。同目录 `reaction_repo.rs` 初始化 `REACTION_RATINGS_TABLE_SQL`。新仓储扩展 `SqliteReactionRepository` 的 get、upsert、tombstone 和 `merge_rating_subject_keys`，以整数十分位存储。零分有效，清分写删除时间。
- `ptilo-engine/src/local_store.rs` 登记 `reactions.rating.set`。`reactions/mod.rs` 的 `try_dispatch_reactions` 接入 `reactions/rating.rs` 的 `handle_set_rating` 并扩展单项和批量读取。
- `reactions/keep_unification.rs` 的 `apply_artwork_set_internal`、`apply_artist_set_internal`、`handle_undo`、`handle_keep_vault_summary`、`sync_keep_remove`、`sync_keep_toggle`、`enrich_keep_items` 和 `consolidate_artist_reactions_for_identity` 维护联动。清分仅在没有手动留存和活跃表情时移出作品。
- `collection_filter_reactions.rs` 的 `ReactionFilterLookup` 读取分数。`collection_filter.rs` 的 `normalize_sort_field`、`compare_single_rule` 处理升降序，未评均排末尾。原有测试移到 `collection_filter/tests.rs`。
- `sync_backup_domains/emoji_reactions.rs` 的 `load_emoji_reactions_value`、`restore_emoji_reactions`、`merge_emoji_reactions_three_way` 读写和合并 ratings。回归覆盖见 `reactions/tests.rs`、`sync_backup_domains/tests.rs` 与存储仓储单测。

## Flutter

以 `flutter/lib/features/reactions/` 为根，文件名前缀均为 `ptilo_`。

- `reaction_store.dart` 缓存评分并生成视图名，`reaction_scope.dart` 承接作用域生命周期。`reaction_store_rating.dart` 的 `setRating` 调用客户端，`reaction_undo.dart` 的 `_showRatingUndoSnackBar` 复用撤销通知。
- `reaction_rating_widgets.dart` 的 `buildPtiloWheelRatingSpec` 与 `PtiloScoreCookiePopoverButton` 接入共享控件。`card_reaction_controls.dart` 的 `PtiloCardReactionOverlaySlot`、`reaction_inline_row.dart` 的 `ptiloBuildInlineReactionChipWidgets` 和 `reaction_picker_sheet.dart` 的 `_PtiloReactionPickerBodyState` 提供编辑入口。
- `reaction_filter_section.dart` 的 `PtiloReactionFilterSection`、`keep_vault_header_controls.dart` 的 `PtiloKeepVaultQuickFilterBar` 与 `PtiloSavedViewsStrip`、`../library/ptilo_keep_view.dart` 的 `_filterAndSort`、`../../workspace/ptilo_unified_filter.dart` 的 `PtiloReactionFilter` 与 `PtiloSortRule` 负责筛选、保存及排序。文案在 `../../i18n/{zh_CN,en_US}.i18n.json`，由 slang 生成对应 Dart 文件。
- `flutter/test/library-reactions/ptilo_keep_rating_test.dart` 覆盖卡片、详情浮层、撤销、完整选择器及留存仓。卡片和详情页的撤销测试在五秒窗口内操作。
