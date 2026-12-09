///
/// Generated file. Do not edit.
///
// coverage:ignore-file
// ignore_for_file: type=lint, unused_import
// dart format off

import 'package:flutter/widgets.dart';
import 'package:intl/intl.dart';
import 'package:slang/generated.dart';
import 'strings.g.dart';

// Path: <root>
class TranslationsEnUs extends Translations with BaseTranslations<AppLocale, Translations> {
	/// You can call this constructor and build your own translation instance of this locale.
	/// Constructing via the enum [AppLocale.build] is preferred.
	TranslationsEnUs({Map<String, Node>? overrides, PluralResolver? cardinalResolver, PluralResolver? ordinalResolver, TranslationMetadata<AppLocale, Translations>? meta})
		: assert(overrides == null, 'Set "translation_overrides: true" in order to enable this feature.'),
		  _meta = meta ?? TranslationMetadata(
		    locale: AppLocale.enUs,
		    overrides: overrides ?? {},
		    cardinalResolver: cardinalResolver,
		    ordinalResolver: ordinalResolver,
		  ),
		  super(cardinalResolver: cardinalResolver, ordinalResolver: ordinalResolver) {
		_meta.setFlatMapFunction(_flatMapFunction);
	}

	/// Metadata for the translations of <en-US>.
	final TranslationMetadata<AppLocale, Translations> _meta;
	@override TranslationMetadata<AppLocale, Translations> get $meta => _meta;

	/// Access flat map
	@override dynamic operator[](String key) => _meta.getTranslation(key) ?? super[key];

	late final TranslationsEnUs _root = this; // ignore: unused_field

	@override 
	TranslationsEnUs $copyWith({TranslationMetadata<AppLocale, Translations>? meta}) => TranslationsEnUs(meta: meta ?? this.$meta);

	// Translations
	@override late final _Translations$ptilo$en_US ptilo = _Translations$ptilo$en_US._(_root);
}

// Path: ptilo
class _Translations$ptilo$en_US extends Translations$ptilo$zh_CN {
	_Translations$ptilo$en_US._(TranslationsEnUs root) : this._root = root, super.internal(root);

	final TranslationsEnUs _root; // ignore: unused_field

	// Translations
	@override String get reader_handoff_previous => 'Previous work';
	@override String get reader_handoff_next => 'Next work';
	@override String get reader_handoff_failed => 'Could not load this work. Try again.';
	@override String get reader_handoff_search => 'Open search results in Rossi';
	@override String get reader_handoff_artist => 'Open artist works in Rossi';
	@override String get reader_handoff_review => 'Open review batch in Rossi';
	@override String get reader_handoff_related => 'Open related works in Rossi';
	@override String get performance_title => 'Performance';
	@override String get performance_description => 'Saver turns on automatically when the display is at 60 Hz or below, or Android Battery Saver is on. It decodes smaller feed thumbnails.';
	@override String get performance_smooth => '120 Hz';
	@override String get performance_efficient => '60 Hz Saver';
	@override String get performance_auto_saver => '60 Hz Saver is active automatically. Your 120 Hz preference is unchanged.';
	@override String get performance_save_failed => 'Could not save the performance mode. Try again.';
	@override String get detail_reader_release => 'Release to open the reader';
	@override String get detail_reader_swipe => 'Keep swiping left to open the reader';
	@override String get detail_comment_next => 'Next comment';
	@override String get recommend_history_sync => 'Sync recommendation history (WebDAV)';
	@override String get recommend_history => 'Recommendation history';
	@override String get recommend_history_artist_type => 'Artist recommendations';
	@override String get recommend_history_novel_type => 'Novel recommendations';
	@override String get recommend_history_manga_type => 'Manga recommendations';
	@override String get recommend_history_illust_type => 'Illustration recommendations';
	@override String recommend_history_pages({required Object count}) => 'Partially loaded · ${count} pages';
	@override String recommend_history_artist_count({required Object count}) => '${count} artists';
	@override String recommend_history_novel_count({required Object count}) => '${count} novels';
	@override String recommend_history_batches({required Object count}) => '${count} batches';
	@override String recommend_history_short_id({required Object id}) => 'Batch #${id}';
	@override String recommend_history_other_novels({required Object count}) => '+${count} more novels';
	@override String get recommend_history_load_artists => 'Read more saved artists';
	@override String get recommend_history_load_novels => 'Read more saved novels';
	@override String get recommend_history_more_batches => 'Load more batches';
	@override String get recommend_history_reload => 'Reload saved history';
	@override String get recommend_history_batch_detail => 'Batch details';
	@override String get recommend_history_copy_id => 'Copy batch ID';
	@override String get recommend_history_copy_time => 'Copy timestamp in milliseconds';
	@override String recommend_history_filter({required Object query}) => 'Filter: ${query}';
	@override String get recommend_history_view_all => 'Show all';
	@override String get recommend_history_no_batches => 'No recommendation history yet';
	@override String get recommend_history_local_hint => 'Successfully loaded recommendations are saved locally in batches for each account.';
	@override String get recommend_history_cloud_item => 'Only the ID was synced. Connect to load its content.';
	@override String get recommend_history_locate_scope => 'Search all local history for the current account. A single match opens directly; multiple matches are listed.';
	@override String get recommend_history_locate_examples => 'Enter at least four ID characters. Prefix numeric IDs with #. Unix seconds, milliseconds and UTC dates or times such as 2026-11-20 12:30 are supported.';
	@override String get recommend_history_locate_submit => 'Find and open';
	@override String get recommend_history_retention_hint => 'Each account keeps its newest batches. Older batches are removed when the count or age limit is reached.';
	@override String recommend_history_retention_count({required Object count}) => 'Keep up to ${count} batches';
	@override String recommend_history_retention_age({required Object days}) => 'Keep for ${days} days';
	@override String get recommend_history_unlimited => 'No age limit';
	@override String recommend_history_days({required Object days}) => '${days} days';
	@override String get recommend_history_save_prune => 'Save and prune';
	@override String get recommend_history_shaft_snapshot => 'Shaft first-page snapshot';
	@override String get recommend_history_shaft_imported => 'Imported the Shaft first-page snapshot, not the full recommendation history.';
	@override String get recommend_history_delete_scope => 'Delete only this batch for the current account. Works and bookmarks are unaffected.';
	@override String get recommend_history_clear_scope => 'Clear only this account’s recommendation history. Bookmarks, Watch Later and browsing history are unaffected.';
	@override String get recommend_history_clear_picture_scope => 'Clear only this account’s illustration, manga and artist recommendation history. Novels are unaffected.';
	@override String get recommend_history_clear_novel_scope => 'Clear only this account’s novel recommendation history. Other types and bookmarks are unaffected.';
	@override String get recommend_history_clear_artist_scope => 'Clear only this account’s artist recommendation history. Work recommendations and bookmarks are unaffected.';
	@override String get recommend_history_layout => 'Batch work layout';
	@override String get recommend_history_layout_masonry => 'Masonry';
	@override String get recommend_history_layout_grid => 'Grid';
	@override String get recommend_history_layout_stream => 'Single column';
	@override String get recommend_history_locate => 'Find batch';
	@override String get recommend_history_locate_hint => 'Batch ID or time';
	@override String get recommend_history_retention => 'Retention';
	@override String get recommend_history_max_batches => 'Maximum batches (1–5000)';
	@override String get recommend_history_max_age => 'Maximum age in days (0 for unlimited)';
	@override String get recommend_history_shaft => 'Import Shaft snapshot';
	@override String get recommend_history_clear => 'Clear recommendation history';
	@override String get recommend_history_delete => 'Delete batch';
	@override String get recommend_history_illust => 'Illustration · Manga · Artists';
	@override String get recommend_history_artist => 'Artists';
	@override String get recommend_history_novel => 'Novels';
	@override String recommend_history_count({required Object count}) => '${count} works';
	@override String get recommend_history_complete => 'Fully loaded';
	@override String get recommend_history_partial => 'Partial';
	@override String get recommend_history_empty => 'No matching recommendation batches';
	@override String get recommend_history_load_saved => 'Read more saved works';
	@override String get recommend_history_continue => 'Continue this batch online';
	@override String get recommend_history_sign_in => 'Sign in to view recommendation history';
	@override String recommend_history_failed({required Object error}) => 'Recommendation history request failed: ${error}';
	@override String get recommend_history_copy => 'Copy batch ID and timestamp';
	@override String get recommend_history_shaft_duplicate => 'This snapshot has already been imported';
	@override String get recommend_history_shaft_ignored => 'Not imported: expired, unsupported, or for a different account';
	@override String recommend_related_source({required Object title}) => 'Recommended from “${title}”';
	@override String recommend_related_inserted({required Object count}) => 'Inserted ${count} related works';
	@override String get recommend_artists => 'Recommended artists';
	@override String get recommend_artists_no_refresh => 'Do not refresh recommended artists on entry';
	@override String get recommend_artists_no_refresh_hint => 'Restore the previous list; fetch only when empty or manually refreshed';
	@override String get recommend_auto_more => 'Automatically load more recommendations';
	@override String get recommend_auto_more_hint => 'Load the next page when scrolling near the bottom';
	@override String get recommend_novels => 'Recommended novels';
	@override String get detail_title => 'Artwork details';
	@override String get detail_untitled => 'Untitled';
	@override String get detail_artist_related => 'Artist & related';
	@override String get detail_related => 'Related artwork';
	@override String get detail_read => 'Read';
	@override String get detail_follow => '+ Follow';
	@override String get detail_restore_image => 'Restore artwork';
	@override String get detail_restore_panels => 'Restore details';
	@override String get detail_toggle_panels => 'Expand or collapse details';
	@override String get detail_comments => 'Comments';
	@override String get detail_comments_empty => 'No comments yet · Write the first comment';
	@override String detail_bookmark_count({required Object count}) => '${count} bookmarks';
	@override String detail_view_count({required Object count}) => '${count} views';
	@override String get detail_danmaku => 'Comment overlay sources and filters';
	@override String get detail_ai_compare => 'Compare AI enhancement';
	@override String get detail_reverse_search => 'Reverse image search (SauceNAO / IQDB)';
	@override String get detail_close => 'Close artwork details';
	@override String get current_appearance_saved => 'Current appearance saved';
	@override String get current_appearance_save_failed => 'Could not save appearance. Please try again.';
	@override String get save_current_appearance => 'Save current appearance';
	@override String get a_plaintext_http_address_was_detected_credentials_could_leak_https_is_strongly_recommended => 'A plaintext HTTP address was detected; credentials could leak. HTTPS is strongly recommended.';
	@override String get about_ptilo => 'About Ptilo';
	@override String get account_saved_direct_kotlin_accountrepository => 'Account saved (direct Kotlin AccountRepository)';
	@override String activefiltercount_filters_on({required Object ph1}) => '${ph1} filters on';
	@override String get adaptive => 'Adaptive';
	@override String get adaptive_long_strip => 'Adaptive long strip';
	@override String get add => 'Add';
	@override String get add_mute => 'Add mute';
	@override String get add_new_account_refresh_token_pkce_oauth => 'Add new account (Refresh Token / PKCE OAuth)';
	@override String get add_to_bookmarks => 'Add to bookmarks';
	@override String get add_to_local_keep => 'Add to local Keep';
	@override String get add_to_watch_later => 'Add to Watch Later';
	@override String get added_to_watch_later => 'Added to Watch Later';
	@override String get adding_or_removing_muted_tags_syncs_to_the_kotlin_backend_and_all_feeds_in_real_time => 'Adding or removing muted tags syncs to the Kotlin backend and all feeds in real time';
	@override String get ai_artwork_filter => 'AI artwork filter';
	@override String get ai_only => 'AI only';
	@override String get aligned_with_original_ptilocardssettingspane_overlay_bottom_bar_pure_image => 'Aligned with original PtiloCardsSettingsPane (overlay / bottom bar / pure image)';
	@override String get aligned_with_the_original_ptilobrowsesettingspane_core_switches => 'Aligned with the original PtiloBrowseSettingsPane core switches';
	@override String get all => 'All';
	@override String get all_ages_only => 'All-ages only';
	@override String all_allcount({required Object ph1}) => 'All ${ph1}';
	@override String get all_comments => 'All comments';
	@override String all_comments_total({required Object ph1}) => 'All comments (${ph1})';
	@override String get allow_the_search_panel_to_open_as_a_bubble_workspace => 'Allow the search panel to open as a bubble workspace';
	@override String get amoled_pure_black => 'AMOLED Pure Black';
	@override String get amoled_pure_black_background => 'AMOLED pure black background';
	@override String get android_kotlin_bridge_call_failed => 'Android Kotlin bridge call failed';
	@override String android_kotlin_bridge_request_timed_out_method({required Object ph1}) => 'Android Kotlin bridge request timed out: ${ph1}';
	@override String get android_kotlin_bridge_returned_an_empty_response => 'Android Kotlin bridge returned an empty response';
	@override String get app_api_custom_proxy_pxveapi_appapiproxy => 'App API custom proxy (PxveAPI / appApiProxy)';
	@override String get appearance_details => 'Appearance & Details';
	@override String get appearance_theme => 'Appearance & Theme';
	@override String get apply => 'Apply';
	@override String get apply_filters => 'Apply filters';
	@override String get apply_template => 'Apply template';
	@override String get arknights => 'Arknights';
	@override String get art => 'Art';
	@override String art_artistname_artworks({required Object ph1}) => '${ph1} artworks';
	@override String art_artistname_swipe_down_to_switch_pull_deep_to_expand_phase_name({required Object ph1, required Object ph2}) => '${ph1} · swipe down to switch / pull deep to expand (${ph2})';
	@override String get artist_homepage => 'Artist homepage';
	@override String get artist_homepage_portfolio => 'Artist homepage & portfolio';
	@override String get artist_workspace => 'Artist Workspace';
	@override String get artist_workspace_bookmarks => 'Public bookmarks';
	@override String get artist_workspace_info => 'Profile';
	@override String artist_workspace_count({required Object label, required Object count}) => '${label} ${count}';
	@override String get artist_workspace_layout => 'Switch artwork layout';
	@override String get artist_workspace_masonry => 'Masonry';
	@override String get artist_workspace_select => 'Select artworks';
	@override String get artist_workspace_finish_selection => 'Exit selection';
	@override String get artist_workspace_download => 'Download';
	@override String get artist_workspace_search => 'Search this artist’s works';
	@override String get artist_workspace_follow => 'Follow artist';
	@override String get artist_workspace_unfollow => 'Unfollow artist';
	@override String get artist_workspace_float => 'Toggle floating window';
	@override String get artist_workspace_empty => 'No public content in this section';
	@override String get artist_workspace_error => 'Could not load all artist content';
	@override String get artist_workspace_following => 'Following';
	@override String get artist_workspace_bio => 'Artist bio';
	@override String get artist_workspace_bio_expand => 'Read full bio';
	@override String get artist_workspace_bio_collapse => 'Collapse bio';
	@override String get artist_workspace_basics => 'Basic information';
	@override String get artist_workspace_posts => 'Posts';
	@override String get artist_workspace_links => 'Links';
	@override String get artist_workspace_announcements => 'Announcements';
	@override String get artist_workspace_account => 'Account';
	@override String get artist_workspace_region => 'Region';
	@override String get artist_workspace_website => 'Website';
	@override String get artist_workspace_mute => 'Mute works by this artist';
	@override String get artist_workspace_mute_description => 'Hide their works from feeds and search results';
	@override String get artwork_api_probe => 'Artwork API probe';
	@override String artwork_api_probe_illustid({required Object ph1}) => 'Artwork API probe · #${ph1}';
	@override String get artwork_comment_danmaku_sources_spam_filter => 'Artwork comment danmaku sources & spam filter';
	@override String get artwork_detail_expansion_expressive_motion => 'Artwork detail expansion & Expressive motion';
	@override String get artwork_detail_response_fetched_successfully => 'Artwork detail response fetched successfully';
	@override String get artwork_id_optional_sign_in_required => 'Artwork ID (optional; sign-in required)';
	@override String get artworks_loaded => 'Artworks loaded';
	@override String get artworks_per_batch => 'Artworks per batch';
	@override String get assets_behavior_distribution => 'Assets & behavior distribution';
	@override String authorization_code_exchange_failed_err({required Object ph1}) => 'Authorization code exchange failed: ${ph1}';
	@override String authorname_chapters_length_chapters({required Object ph1, required Object ph2}) => '${ph1} · ${ph2} chapters';
	@override String get auto_advance_to_the_next_batch_after_the_current_one_completes => 'Auto-advance to the next batch after the current one completes';
	@override String get auto_carousel_notifications_quick_components => 'Auto-carousel notifications & quick components';
	@override String get auto_follow_workspace => 'Auto-follow workspace';
	@override String get auto_next_batch_after_completion => 'Auto next batch after completion';
	@override String get auto_retry_when_image_loading_stalls => 'Auto-retry when image loading stalls';
	@override String autotext_following_feed_unread_backlog_cleanup({required Object ph1}) => '${ph1} · following feed & unread backlog cleanup';
	@override String get back => 'Back';
	@override String get back_one_level => 'Back one level';
	@override String get back_one_level_2 => 'Back one level';
	@override String get back_to_category => 'Back to category';
	@override String get back_to_network_settings => 'Back to network settings';
	@override String get back_to_previous_batch => 'Back to previous batch';
	@override String get back_to_top => 'Back to top';
	@override String get backend_responded_successfully => 'Backend responded successfully';
	@override String batch_controller_batchindex_controller_batchhistorycount({required Object ph1, required Object ph2}) => 'Batch ${ph1}/${ph2}';
	@override String get batch_novel_merge_studio => 'Batch Novel Merge Studio';
	@override String batch_novel_merge_studio_ordered_length_works({required Object ph1}) => 'Batch novel merge studio (${ph1} works)';
	@override String batchsize_images({required Object ph1}) => '${ph1} images';
	@override String get bento_detail_center_carousel_danmaku_zero_outer_scroll_solving => 'Bento detail (center carousel + danmaku + zero outer-scroll solving)';
	@override String get body_font_size => 'Body font size';
	@override String get bookmark => 'Bookmark';
	@override String get bookmark_artworks_privately_by_default => 'Bookmark artworks privately by default';
	@override String get bookmark_back_to_top_v_watch_later_back_test_record => '○ Bookmark · > Back to top · V Watch Later · ← Back · test & record';
	@override String get bookmark_this_artwork => 'Bookmark this artwork';
	@override String get bookmarked => 'Bookmarked';
	@override String bookmarked_art_bookmarkcount_art_pagecount_images({required Object ph1, required Object ph2}) => 'Bookmarked ${ph1} · ${ph2} images';
	@override String bookmarked_controller_bookmarkedids_length_watch_later_controller_watchlateritems_length({required Object ph1, required Object ph2}) => 'Bookmarked ${ph1} · Watch Later ${ph2}';
	@override String bookmarks_bookmarks_length({required Object ph1}) => 'Bookmarks ${ph1}';
	@override String bookmarks_controller_activebookmarklist_length({required Object ph1}) => 'Bookmarks ${ph1}';
	@override String get bookmarks_footprints => 'Bookmarks & Footprints';
	@override String get bookmarks_local_keep_watch_later_muted => 'Bookmarks · Local Keep · Watch Later · Muted';
	@override String get bookmarks_mutes => 'Bookmarks & Mutes';
	@override String get bookmarks_watch_later_browse_history => 'Bookmarks · Watch Later · Browse History';
	@override String bound_controller_gesturebindings_length({required Object ph1}) => 'Bound: ${ph1}';
	@override String get branch => 'Branch';
	@override String get bridge_rpc_diagnostic_output => 'Bridge RPC diagnostic output';
	@override String get browse_behavior_tag_preferences_and_engine_status => 'Browse behavior, tag preferences and engine status';
	@override String get browse_filter => 'Browse filter';
	@override String get browse_history => 'Browse History';
	@override String browse_history_c_browsehistory_length({required Object ph1}) => 'Browse history (${ph1})';
	@override String browse_history_c_browsehistory_length_2({required Object ph1}) => 'Browse history: ${ph1}';
	@override String get browsing_the_public_tour_feed => 'Browsing the public tour feed';
	@override String bubble_workspace_current_displaytitle_keep_alive_running_back_stack_depth_c_bubbles_focusstack_length({required Object ph1, required Object ph2}) => 'Bubble workspace "${ph1}" keep-alive running · back stack depth: ${ph2}';
	@override String bubble_workspace_current_displaytitle_keep_alive_running_tapping_a_novel_entry_fetches_the_full_text_via_the_pure_kotlin_backend({required Object ph1}) => 'Bubble workspace "${ph1}" keep-alive running · tapping a novel entry fetches the full text via the pure Kotlin backend.';
	@override String get bypass_app_and_system_proxies => 'Bypass app and system proxies';
	@override String get bypass_direct_via_custom_doh_sni_reusing_the_pixez_flutter_scheme => 'Bypass direct via custom DoH + SNI, reusing the PixEz-Flutter scheme.';
	@override String get call_failed => 'Call failed';
	@override String get cancel => 'Cancel';
	@override String get cancel_keep => 'Cancel Keep';
	@override String get candidate_direct_ip_pool => 'Candidate direct IP pool';
	@override String get card_info_overlay_multi_image_carousel => 'Card info overlay & multi-image carousel';
	@override String get card_ratio => 'Card ratio';
	@override String get card_stack => 'Card Stack';
	@override String get card_stack_feel_live_test_area => 'Card-stack feel live test area';
	@override String get card_stack_review => 'Card Stack Review';
	@override String get card_stack_spatial_review_engine_stackreviewengine => 'Card-stack spatial review engine (StackReviewEngine)';
	@override String get card_switch_threshold => 'Card switch threshold';
	@override String get carousel_interval => 'Carousel interval';
	@override String carousel_pulseinterval_s({required Object ph1}) => 'Carousel · ${ph1}s';
	@override String get catch_up_on_followed_artist_updates_and_historical_bookmarks => 'Catch up on followed-artist updates and historical bookmarks';
	@override String get category_routing_save_enabled => 'Category routing save enabled';
	@override String chapter_i_1_item_title_item_authorname({required Object ph1, required Object ph2, required Object ph3}) => '=== Chapter ${ph1}: ${ph2} (${ph3}) ===';
	@override String get chinese => 'Chinese';
	@override String get choose_webdav_or_your_own_github_repo_data_never_passes_through_a_third_party => 'Choose WebDAV or your own GitHub repo; data never passes through a third party';
	@override String get clear_search_text => 'Clear search text';
	@override String get clear_settings_search => 'Clear settings search';
	@override String get click_any_card_to_focus_and_return_to_the_stack => 'Click any card to focus and return to the stack';
	@override String get click_export_json_to_view_or_paste_a_config_json_and_click_import_restore => 'Click "Export JSON" to view, or paste a config JSON and click "Import & Restore"';
	@override String get clipboard_json => 'Clipboard JSON';
	@override String get close => 'Close';
	@override String get close_this_bubble => 'Close this bubble';
	@override String get closed => 'Closed';
	@override String get cloud_bookmark => 'Cloud Bookmark';
	@override String cloud_bookmarks_bookmarked_length({required Object ph1}) => 'Cloud bookmarks (${ph1})';
	@override String get cloud_sync => 'Cloud Sync';
	@override String get cloud_sync_overwrote_local_title => 'Cloud sync overwrote local settings';
	@override String cloud_sync_overwrote_local_detail({required Object ph1, required Object ph2}) => '${ph1} and ${ph2} item(s) were replaced by cloud values (conflict policy: prefer cloud)';
	@override String notify_merged_suffix({required Object ph1}) => ' (+${ph1} similar)';
	@override String cloud_sync_failed_e({required Object ph1}) => 'Cloud sync failed: ${ph1}';
	@override String get cloud_sync_is_not_enabled_choose_webdav_jianguoyun_nextcloud_alist_compatible_or_a_github_private_repo_above => 'Cloud sync is not enabled. Choose WebDAV (Jianguoyun / Nextcloud / Alist compatible) or a GitHub private repo above.';
	@override String collapse_all_widget_fields_length_fields({required Object ph1}) => 'Collapse all ${ph1} fields';
	@override String get collapse_raw_logs => 'Collapse raw logs';
	@override String get collapse_stack => 'Collapse stack';
	@override String get column_density => 'Column density:';
	@override String get comfortable => 'Comfortable';
	@override String comments_comments_length_localcomments_length({required Object ph1}) => 'Comments (${ph1})';
	@override String get compact => 'Compact';
	@override String get compact_icon_mode => 'Compact icon mode';
	@override String get compact_icons => 'Compact icons';
	@override String completed_reports_length_direct_backend_probes({required Object ph1}) => 'Completed ${ph1} direct & backend probes';
	@override String concurrent_threads({required Object ph1}) => '${ph1} threads';
	@override String get concurrent_threads_animated_format_category_routing => 'Concurrent threads, animated format & category routing';
	@override String concurrent_threads_ugoirafmt({required Object ph1, required Object ph2}) => '${ph1} threads · ${ph2}';
	@override String get config_json_copied_to_clipboard => 'Config JSON copied to clipboard';
	@override String get conflict_merge_strategy => 'Conflict merge strategy';
	@override String get connection_direct => 'Connection & Direct';
	@override String get connection_method => 'Connection method';
	@override String get connection_storage_system => 'Connection, storage & system';
	@override String connection_test_failed_e({required Object ph1}) => 'Connection test failed: ${ph1}';
	@override String get connectivity_dns_tls_diagnostics => 'Connectivity, DNS & TLS diagnostics';
	@override String get control_detail_page_scrolling_danmaku_sources_and_shaft_spam_interception => 'Control detail-page scrolling danmaku sources and Shaft spam interception';
	@override String get control_search_quick_review_and_other_special_panels_opening_as_single_instance_floating_bubbles => 'Control search, quick review and other special panels opening as single-instance floating bubbles';
	@override String controller_mutedtags_length_mutes({required Object ph1}) => '${ph1} mutes';
	@override String controller_spotlightarticles_length_featured_illustration_specials({required Object ph1}) => '${ph1} featured illustration specials';
	@override String copied_e_1_search_link({required Object ph1}) => 'Copied ${ph1} search link';
	@override String get copy => 'Copy';
	@override String get copy_logs => 'Copy logs';
	@override String get copy_search_link => 'Copy search link';
	@override String get copy_sign_in_link => 'Copy sign-in link';
	@override String corner_radius_cornerdp_dp_controller_cardaspectmode_label({required Object ph1, required Object ph2}) => 'Corner radius ${ph1}dp · ${ph2}';
	@override String get create_default_private_repo => 'Create default private repo';
	@override String get create_tag_pool => 'Create tag pool';
	@override String get creating_default_private_repo => 'Creating default private repo...';
	@override String get credentials_are_stored_only_in_local_restricted_storage_and_never_exported_with_config_jianguoyun_enables_manifest_fingerprint_protection_automatically => 'Credentials are stored only in local restricted storage and never exported with config; Jianguoyun enables manifest fingerprint protection automatically.';
	@override String get credits_open_source_license => 'Credits & open-source license';
	@override String get critically_damped_spring_dampingratio_1_0_and_dual_threshold_expand_tuning => 'Critically damped spring (dampingRatio ≥ 1.0) and dual-threshold expand tuning';
	@override String cross_site_sources_pixiv_prisma_c_enabledexternalsources_length_sites_inherited({required Object ph1}) => 'Cross-site sources (Pixiv + Prisma, ${ph1} sites inherited)';
	@override String curator_picks_monthly_high_quality_selection_monthlyworks_length({required Object ph1}) => 'Curator picks · monthly high-quality selection · ${ph1}';
	@override String get current => 'Current';
	@override String get current_dark => 'Current: dark';
	@override String get current_light => 'Current: light';
	@override String current_widget_currentbinding({required Object ph1}) => 'Current: ${ph1}';
	@override String get currently_active => 'Currently active';
	@override String get currently_in_protocol_loopback_mode_offline_test_no_daemon => 'Currently in protocol loopback mode (offline test / no daemon)';
	@override String get custom_image_reverse_proxy_prefix_customimagehost => 'Custom image reverse-proxy prefix (customImageHost)';
	@override String get custom_path_templates_with_one_click_rollback_to_the_previous_template => 'Custom path templates with one-click rollback to the previous template';
	@override String get custom_reverse_proxy => 'Custom reverse proxy';
	@override String get danbooru_gelbooru_moebooru_e621_independent_proxies_blacklists => 'Danbooru / Gelbooru / Moebooru / e621 · independent proxies & blacklists';
	@override String get danmaku_sources_filter_controls => 'Danmaku sources & filter controls';
	@override String danmaku_src_label({required Object ph1}) => 'Danmaku · ${ph1}';
	@override String get danmaku_switch => 'Danmaku switch';
	@override String get dark => 'Dark';
	@override String get dark_mode => 'Dark mode';
	@override String get data_center => 'Data Center';
	@override String get data_statistics_performance_monitoring_center => 'Data statistics & performance monitoring center';
	@override String get decrease_font_size => 'Decrease font size';
	@override String get decrease_font_size_2 => 'Decrease font size';
	@override String get derived_from_the_kotlin_domain_model_every_change_is_written_back_to_the_kotlin_backend_in_real_time => 'Derived from the Kotlin domain model; every change is written back to the Kotlin backend in real time';
	@override String get desktop_sidebar_middle_notifications_mobile_top_bar_micro_capsules_and_auto_carousel_rhythm => 'Desktop sidebar middle notifications, mobile top-bar micro-capsules and auto-carousel rhythm';
	@override String get desktop_sidebar_middle_notifications_mobile_top_bar_micro_capsules_and_button_stacks => 'Desktop sidebar middle notifications · mobile top-bar micro-capsules and button stacks';
	@override String get desktop_tablet_three_form_sidebar_adr_0009 => 'Desktop/tablet three-form sidebar (ADR-0009)';
	@override String detaillabel_shape_motion({required Object ph1}) => '${ph1} · shape motion';
	@override String detected_a_webdav_account_configured_for_sharedwebdav_sourcedisplayname({required Object ph1}) => 'Detected a WebDAV account configured for ${ph1}';
	@override String diagnostic_call_failed_e({required Object ph1}) => 'Diagnostic call failed: ${ph1}';
	@override String dialect_translation_c_activetranslatedquery_requestpreview({required Object ph1}) => 'Dialect translation: ${ph1}';
	@override String get direct => 'Direct';
	@override String get direct_doh_timeout => 'Direct, DoH & timeout';
	@override String direct_effectivedirect_on_off({required Object ph1}) => 'Direct ${ph1}';
	@override String get direct_fallback_only_for_official_pixiv_domains_custom_proxies_unaffected => 'Direct fallback only for official Pixiv domains; custom proxies unaffected';
	@override String get direct_is_off_using_standard_https => 'Direct is off; using standard HTTPS.';
	@override String get direct_is_on_available_transport_is_chosen_per_request => 'Direct is on; available transport is chosen per request.';
	@override String get direct_mode_autofuckchina => 'Direct mode (autoFuckChina)';
	@override String get direct_no_proxy => 'Direct (no proxy)';
	@override String get direct_off => 'Direct off';
	@override String get direct_route_solving => 'Direct route solving';
	@override String get directory_naming_templates_ugoira => 'Directory, naming templates & ugoira';
	@override String get dns_pollution_quic_tls_cdn_nodes_image_download_artwork_api => 'DNS pollution, QUIC/TLS, CDN nodes, image download & artwork API';
	@override String get dock_left => 'Dock Left';
	@override String get dock_navigation => 'Dock & Navigation';
	@override String get dock_navigation_bar_customization => 'Dock & navigation bar customization';
	@override String get dock_right => 'Dock Right';
	@override String get dome_expand => 'Dome Expand';
	@override String get done => 'Done';
	@override String done_completed({required Object ph1}) => 'Done ${ph1}';
	@override String done_completed_active_active_failed_failed({required Object ph1, required Object ph2, required Object ph3}) => 'Done ${ph1} · active ${ph2} · failed ${ph3}';
	@override String get download_center_reversible_template_migration => 'Download center · reversible template migration';
	@override String get download_config => 'Download Config';
	@override String get download_original => 'Download Original';
	@override String get download_queue => 'Download queue';
	@override String downloading_active({required Object ph1}) => 'Downloading ${ph1}';
	@override String get downloadpathplanner_naming_templates_reversible_migration => 'DownloadPathPlanner naming templates & reversible migration';
	@override String get downloadpathplanner_path_template => 'DownloadPathPlanner path template';
	@override String downloads_controller_downloadtasks_length({required Object ph1}) => 'Downloads ${ph1}';
	@override String drag_up_down_to_test_stack_physics_last_target_lasttarget_name({required Object ph1}) => 'Drag up/down to test stack physics (last target: ${ph1})';
	@override String get dragging => 'Dragging';
	@override String get draw_a_trajectory_or_press_a_shortcut_key => 'Draw a trajectory or press a shortcut key...';
	@override String get e_g_i_pixiv_re => 'e.g. i.pixiv.re';
	@override String edit_source_site_sitename({required Object ph1}) => 'Edit source site · ${ph1}';
	@override String get edit_widgets => 'Edit Widgets';
	@override String get enable_automatic_background_sync => 'Enable automatic background sync';
	@override String get enable_card_stack_spatial_review_mode => 'Enable card-stack spatial review mode';
	@override String get enable_doh_secure_dns_resolution_usesecuredns => 'Enable DoH secure DNS resolution (useSecureDns)';
	@override String get bypass_system_proxy_bypasssystemproxy => 'Bypass system proxy for direct connections (bypassSystemProxy)';
	@override String get bypass_system_proxy_desc => 'When on, ECH / No-SNI direct connections skip system and environment proxies to avoid TUN fake IPs; when off, traffic tunnels through the system proxy, which resolves hostnames';
	@override String get enable_global_single_stroke_gesture_command => 'Enable global single-stroke gesture command';
	@override String get enable_lightweight_on_device_translation => 'Enable lightweight on-device translation';
	@override String get enable_predictive_back_gesture_predictive_back => 'Enable predictive back gesture (Predictive Back)';
	@override String get enable_pulse_hub => 'Enable Pulse Hub';
	@override String get enable_pure_black_base_surfaces_in_dark_mode => 'Enable pure black base surfaces in dark mode';
	@override String get enable_shaft_spam_comment_filter => 'Enable Shaft spam comment filter';
	@override String get enable_shaft_spam_non_text_comment_filter => 'Enable Shaft spam & non-text comment filter';
	@override String get enabled => 'Enabled';
	@override String get enabled_2 => 'Enabled';
	@override String enabledboorucount_sites_enabled_independent_proxy_direct({required Object ph1}) => '${ph1} sites enabled · independent proxy/direct';
	@override String enabledexternalcount_sites_enabled({required Object ph1}) => '${ph1} sites enabled';
	@override String get end_batch => 'End batch';
	@override String get end_the_current_batch => 'End the current batch?';
	@override String get engine => 'Engine';
	@override String get enter_a_positive_integer_id => 'Enter a positive integer ID';
	@override String get enter_a_seed_tag_e_g_ptilopsis_arknights => 'Enter a seed tag (e.g. ptilopsis_(arknights))';
	@override String get enter_tags_to_mute_auto_synced_to_the_kotlin_backend => 'Enter tags to mute (auto-synced to the Kotlin backend)';
	@override String get enter_the_tag_name_to_mute => 'Enter the tag name to mute';
	@override String entry_mode_label({required Object ph1}) => 'Entry: ${ph1}';
	@override String expand_all_widget_fields_length_fields({required Object ph1}) => 'Expand all ${ph1} fields';
	@override String get expand_desktop_sidebar_text_labels => 'Expand desktop sidebar text labels';
	@override String get expand_full_page => 'Expand full page';
	@override String get expand_raw_logs => 'Expand raw logs';
	@override String get expand_space => 'Expand space';
	@override String get export_data_zip => 'Export data (ZIP)';
	@override String export_failed_e({required Object ph1}) => 'Export failed: ${ph1}';
	@override String get export_followed_artist_list => 'Export followed-artist list';
	@override String get export_json => 'Export JSON';
	@override String get export_only_the_me_discover_data_center_recommended_artists_arrangement_json => 'Export only the Me / Discover / Data Center / Recommended Artists arrangement (JSON)';
	@override String get export_widget_layout_only => 'Export widget layout only';
	@override String get exporting_widget_layout_json => 'Exporting widget layout JSON...';
	@override String get extract_and_restore_the_arrangement_from_a_standalone_widget_json_or_a_full_ptilo_settings_json => 'Extract and restore the arrangement from a standalone widget JSON or a full Ptilo settings JSON';
	@override String get extracting_and_restoring_widget_layout_from_json => 'Extracting and restoring widget layout from JSON...';
	@override String get failed => 'Failed';
	@override String failed_failed({required Object ph1}) => 'Failed ${ph1}';
	@override String failed_to_reuse_the_creds_sourcedisplayname_webdav_account_e({required Object ph1, required Object ph2}) => 'Failed to reuse the ${ph1} WebDAV account: ${ph2}';
	@override String favorite_tags_controller_favoritetags_length({required Object ph1}) => 'Favorite tags (${ph1})';
	@override String featured_comments_widget_comments_length({required Object ph1}) => 'Featured comments (${ph1})';
	@override String get feed => 'Feed';
	@override String get file_does_not_exist => 'File does not exist';
	@override String get filter_ai_generated_artworks_in_place => 'Filter AI-generated artworks in place';
	@override String get filter_field_name_or_type => 'Filter field name or type...';
	@override String get finish_layout => 'Finish layout';
	@override String get finish_recording => 'Finish recording';
	@override String get finish_sign_in => 'Finish sign-in';
	@override String get floating_center => 'Floating Center';
	@override String get floating_center_by_default_on_mobile_desktop_supports_docked_sidebar_and_bento_wingspan => 'Floating center by default on mobile; desktop supports docked sidebar and Bento wingspan';
	@override String get flow_layout_card_ratio => 'Flow layout & card ratio';
	@override String get follow_more_creators_to_receive_their_latest_illustration_and_novel_updates_here => 'Follow more creators to receive their latest illustration and novel updates here';
	@override String get follow_system => 'Follow system';
	@override String get follow_system_colors_in_theme_settings => 'Follow system colors in theme settings';
	@override String get follow_system_proxy => 'Follow system proxy';
	@override String get followed_artist_list_copied_to_clipboard => 'Followed-artist list copied to clipboard';
	@override String followed_artist_management_filtered_length({required Object ph1}) => 'Followed artist management (${ph1})';
	@override String get followed_artists => 'Followed Artists';
	@override String get following => 'Following';
	@override String get following_feed => 'Following Feed';
	@override String following_feed_loaded_controller_activefollowinglist_length({required Object ph1}) => 'Following feed loaded: ${ph1}';
	@override String get follows_the_pixez_flutter_adr_0010_routing_policy => 'Follows the PixEz-Flutter / ADR-0010 routing policy';
	@override String fontsize_sp_grid_wheel({required Object ph1}) => '${ph1}sp · grid & wheel';
	@override String get footprint_history_bookmarks_bookmarked_filter => 'Footprint history, bookmarks & bookmarked filter';
	@override String get footprints_bookmarks => 'Footprints & Bookmarks';
	@override String get for_artwork_titles_artist_names_tags_and_comments_supports_direct_replacement_or_bilingual_comparison => 'For artwork titles, artist names, tags and comments; supports direct replacement or bilingual comparison';
	@override String get force_hide => 'Force hide';
	@override String get force_show => 'Force show';
	@override String get frame_cards => 'Frame & Cards';
	@override String full_config_exported_from_the_kotlin_backend_raw_length_chars({required Object ph1}) => 'Full config exported from the Kotlin backend (${ph1} chars)';
	@override String get full_path_of_the_zip_backup_file => 'Full path of the ZIP backup file';
	@override String get fushi_grouped_sidebar_dual_floating_islands_classic_left_rail_switchable_live => 'Fushi grouped sidebar / dual floating islands / classic left rail, switchable live';
	@override String get fuyun_jian_artbook => 'Fuyun-jian artbook';
	@override String get generate_pkce_oauth_sign_in_link => 'Generate PKCE OAuth sign-in link';
	@override String get gesture_commands => 'Gesture Commands';
	@override String get girls => 'Girls';
	@override String get girls_2 => '#Girls';
	@override String get github_asset_accelerator_prefix_githubproxy => 'GitHub asset accelerator prefix (githubProxy)';
	@override String get github_personal_access_token_repo_scope_required => 'GitHub Personal Access Token (repo scope required)';
	@override String get github_personal_access_token_saved_leave_blank_to_keep => 'GitHub Personal Access Token (saved; leave blank to keep)';
	@override String get github_repository => 'GitHub repository';
	@override String get grid => 'Grid';
	@override String get guest => 'Guest';
	@override String get hand_off_to_fushi_novel_reader => 'Hand off to Fushi novel reader';
	@override String get hand_off_to_the_rossi_reader_for_lossless_full_screen_viewing => 'Hand off to the Rossi reader for lossless full-screen viewing';
	@override String handed_off_to_res_handledbymoduleid_novel_reader_opened_title({required Object ph1, required Object ph2}) => 'Handed off to ${ph1} novel reader; opened "${ph2}"';
	@override String handed_off_to_res_handledbymoduleid_reader_opened_art_title_page_page_1_losslessly({required Object ph1, required Object ph2, required Object ph3}) => 'Handed off to ${ph1} reader; opened "${ph2}" page ${ph3} losslessly';
	@override String get hide_ai => 'Hide AI';
	@override String get hide_bookmarked => 'Hide bookmarked';
	@override String get hide_bookmarked_artworks => 'Hide bookmarked artworks';
	@override String get hide_bookmarked_artworks_in_rankings => 'Hide bookmarked artworks in rankings';
	@override String get hide_bookmarked_artworks_in_the_recommendation_feed => 'Hide bookmarked artworks in the recommendation feed';
	@override String get hide_channel => 'Hide channel';
	@override String get high_contrast => 'High contrast';
	@override String get history => 'History';
	@override String history_history_length({required Object ph1}) => 'History ${ph1}';
	@override String get homepage => 'Homepage';
	@override String get horizontal_carousel_inside_multi_artwork_cards_espresso_carousel => 'Horizontal carousel inside multi-artwork cards (Espresso Carousel)';
	@override String get hot_tags => 'Hot tags';
	@override String get hottest_now => 'Hottest now';
	@override String get http_proxy => 'HTTP proxy';
	@override String get illustration_card => 'Illustration card';
	@override String get illustration_cards_frame_customization => 'Illustration cards & frame customization';
	@override String get illustrations => 'Illustrations';
	@override String get illustrations_manga => 'Illustrations & Manga';
	@override String illustrations_manga_illustcount({required Object ph1}) => 'Illustrations & Manga ${ph1}';
	@override String illustrations_profile_totalillusts_manga_profile_totalmanga_novels_profile_totalnovels_follows_profile_totalfollowusers({required Object ph1, required Object ph2, required Object ph3, required Object ph4}) => 'Illustrations ${ph1} · Manga ${ph2} · Novels ${ph3} · Follows ${ph4}';
	@override String get image_host_mirror => 'Image Host Mirror';
	@override String get image_host_system => 'Image Host & System';
	@override String get image_read_timeout => 'Image read timeout';
	@override String get image_recognition_rules => 'Image recognition & rules';
	@override String get image_requests_do_not_support_quic => 'Image requests do not support QUIC.';
	@override String image_source_imagehostdisplayname_effectiveimagehost({required Object ph1}) => 'Image source · ${ph1}';
	@override String get impasto => 'Impasto';
	@override String get import_data_zip => 'Import data (ZIP)';
	@override String get import_from_local_json_file => 'Import from local JSON file';
	@override String get import_restore => 'Import & Restore';
	@override String imported_from_sourcelabel_and_written_back_to_the_kotlin_backend_accountnote({required Object ph1, required Object ph2}) => 'Imported from ${ph1} and written back to the Kotlin backend${ph2}';
	@override String importing_sourcelabel({required Object ph1}) => 'Importing ${ph1}…';
	@override String importing_the_webdav_account_for_creds_sourcedisplayname({required Object ph1}) => 'Importing the WebDAV account for ${ph1}…';
	@override String get include_downloaded_artwork_files => 'Include downloaded artwork files';
	@override String get include_the_current_pixiv_account => 'Include the current Pixiv account';
	@override String get include_the_me_discover_data_center_recommended_artists_widget_arrangement_on_sync_and_export => 'Include the Me / Discover / Data Center / Recommended Artists widget arrangement on sync and export';
	@override String get include_widget_layout => 'Include widget layout';
	@override String get increase_font_size => 'Increase font size';
	@override String get increase_font_size_2 => 'Increase font size';
	@override String get info_presentation => 'Info presentation';
	@override String get interface_language_language => 'Interface language (Language)';
	@override String intervalminutes_min({required Object ph1}) => '${ph1} min';
	@override String get isolation_compatibility_image_channel_allows_no_sni_tls_risky => 'Isolation compatibility: image channel allows No-SNI TLS (risky)';
	@override String items_length_matches({required Object ph1}) => '${ph1} matches';
	@override String get japanese => 'Japanese';
	@override String get json_clipboard_interop_ptilo_shaft_compatible => 'JSON clipboard interop (Ptilo / Shaft compatible)';
	@override String json_file_import_failed_e({required Object ph1}) => 'JSON file import failed: ${ph1}';
	@override String get json_interop => 'JSON interop';
	@override String get just_now => 'Just now';
	@override String get keep => 'Keep';
	@override String keep_controller_keptids_length_history_controller_browsehistory_length({required Object ph1, required Object ph2}) => 'Keep ${ph1} · history ${ph2}';
	@override String get kept => 'Kept';
	@override String get kotlin_backend_link_diagnostics_system_diagnostics => 'Kotlin backend link diagnostics (system.diagnostics)';
	@override String get kotlin_daemon => 'Kotlin daemon';
	@override String get kotlin_realtime_engine => 'Kotlin realtime engine';
	@override String get landscape => 'Landscape';
	@override String get landscape_2 => '#Landscape';
	@override String get last_card_release_to_rebound => 'Last card · release to rebound';
	@override String last_sync_formattimestamp_lasttimestamp_lastsummary({required Object ph1, required Object ph2}) => 'Last sync: ${ph1} · ${ph2}';
	@override String later_watchlater_length({required Object ph1}) => 'Later ${ph1}';
	@override String get latest_artworks => 'Latest artworks';
	@override String get left => 'Left';
	@override String get light => 'Light';
	@override String get light_dark_mode_theme_palette_presets => 'Light/dark mode & theme palette presets';
	@override String livetags_isnotempty_livetags_length_fallbackhottags_length_featured_hot_tags({required Object ph1}) => '${ph1} featured hot tags';
	@override String get load_more_illustrations => 'Load more illustrations';
	@override String get load_more_ranking_artworks => 'Load more ranking artworks';
	@override String get load_more_recommended_artworks => 'Load more recommended artworks';
	@override String get loading => 'Loading...';
	@override String get loading_more => 'Loading more...';
	@override String local_accounts_c_accounts_length_backend_c_client_transport_transportname({required Object ph1, required Object ph2}) => 'Local accounts: ${ph1} · backend: ${ph2}';
	@override String get local_json_file => 'Local JSON file';
	@override String get local_keep => 'Local Keep';
	@override String get local_keep_2 => 'Local Keep';
	@override String local_keep_c_keptids_length({required Object ph1}) => 'Local Keep (${ph1})';
	@override String get local_keep_is_fully_independent_of_pixiv_bookmarks_and_watch_later_has_no_rating_field_and_is_persisted_by_pure_kotlin => 'Local Keep is fully independent of Pixiv bookmarks and Watch Later, has no rating field, and is persisted by pure Kotlin';
	@override String get logs_copied => 'Logs copied';
	@override String get loose => 'Loose';
	@override String get lossless_secondary_filter_only_filters_current_results_collection_presets_unchanged => 'Lossless secondary filter (only filters current results; collection presets unchanged)';
	@override String get m3e_morph => 'M3E Morph';
	@override String get manga => 'Manga';
	@override String get manual_batch_switch => 'Manual batch switch';
	@override String get max_concurrent_downloads => 'Max concurrent downloads';
	@override String get mcp_gesture_templates => 'MCP / gesture templates';
	@override String get md3e_shape_morphing_motion => 'MD3E shape morphing motion';
	@override String get md5_dedupe => 'MD5 dedupe';
	@override String get me_multi_account_cloud_sync => 'Me · multi-account & cloud sync';
	@override String get medium_contrast => 'Medium contrast';
	@override String get merge_and_copy => 'Merge and copy';
	@override String get most_bookmarked_this_month => 'Most bookmarked this month';
	@override String get move_back => 'Move back';
	@override String get move_forward => 'Move forward';
	@override String multi_card_expand_view_remaining_length_left({required Object ph1}) => 'Multi-card expand view · ${ph1} left';
	@override String get multi_image_manga_reader_engine_independent_fallback => 'Multi-image & manga reader engine (independent fallback)';
	@override String get multi_image_thumbnail_bar_customization => 'Multi-image thumbnail bar customization';
	@override String get multi_source_booru => 'Multi-source & Booru';
	@override String get multi_source_site_accounts_independent_network_config => 'Multi-source site accounts & independent network config';
	@override String mute_management_c_mutedtags_length({required Object ph1}) => 'Mute management (${ph1})';
	@override String muted_tag({required Object ph1}) => 'Muted #${ph1}';
	@override String muted_tags_controller_mutedtags_length({required Object ph1}) => 'Muted tags (${ph1})';
	@override String get navigation_bubbles => 'Navigation & Bubbles';
	@override String get network_direct => 'Network & Direct';
	@override String get network_healthy => 'Network healthy';
	@override String get network_test => 'Network test';
	@override String get next => 'Next';
	@override String get no_artworks_in_this_category_yet_bubble_workspace_keep_alive_running => 'No artworks in this category yet (bubble workspace keep-alive running)';
	@override String get no_artworks_to_review_refresh_the_recommendation_feed_first => 'No artworks to review; refresh the recommendation feed first';
	@override String get no_bookmarked_artworks_yet_cloud_bookmarks_sync_after_signing_in_to_pixiv => 'No bookmarked artworks yet (cloud bookmarks sync after signing in to Pixiv)';
	@override String get no_browse_history_yet => 'No browse history yet';
	@override String get no_comments_yet => 'No comments yet';
	@override String get no_download_tasks_yet_tap_download_original_on_an_artwork_card_or_detail_page => 'No download tasks yet; tap Download Original on an artwork card or detail page';
	@override String get no_external_extension_sources_loaded_launch_venire_unified_to_load_all_13_prisma_sites => 'No external extension sources loaded; launch Venire Unified to load all 13 Prisma sites.';
	@override String get no_followed_artists_yet => 'No followed artists yet';
	@override String get no_following_feed_yet => 'No following feed yet';
	@override String get no_kept_artworks_yet_click_keep_on_any_artwork_detail => 'No kept artworks yet; click "Keep" on any artwork detail';
	@override String get no_local_cache_preview_for_bookmarks_yet => 'No local cache preview for bookmarks yet';
	@override String get no_local_tag_pools_yet_enter_a_seed_tag_on_the_search_page_to_create_one => 'No local tag pools yet; enter a seed tag on the search page to create one';
	@override String get no_matching_artworks_in_this_ranking => 'No matching artworks in this ranking';
	@override String get no_muted_tags_yet => 'No muted tags yet';
	@override String get no_novel_recommendations_yet_switch_to_the_novel_lens_in_the_recommendation_feed => 'No novel recommendations yet; switch to the "Novel" lens in the recommendation feed';
	@override String get no_series_chapters_yet => 'No series chapters yet';
	@override String no_settings_item_matching_searchquery_found({required Object ph1}) => 'No settings item matching "${ph1}" found';
	@override String get no_special_direct_policy_enabled => 'No special direct policy enabled.';
	@override String get normal => 'Normal';
	@override String get not_enabled => 'Not enabled';
	@override String not_recognized_rec_rejectionreason({required Object ph1}) => 'Not recognized: ${ph1}';
	@override String get not_signed_in => 'Not signed in';
	@override String get not_signed_in_guest => 'Not signed in (guest)';
	@override String get not_signed_in_to_pixiv => 'Not signed in to Pixiv';
	@override String get not_signed_in_to_pixiv_browsing_the_public_tour_feed => 'Not signed in to Pixiv (browsing the public tour feed)';
	@override String get note => 'Note';
	@override String get notifications_pulse_hub => 'Notifications & Pulse Hub';
	@override String get notifications_pulse_hub_config => 'Notifications & Pulse Hub config';
	@override String get novel => 'Novel';
	@override String novel_reader_module_not_loaded_res_errormessage({required Object ph1}) => 'Novel reader module not loaded: ${ph1}';
	@override String get novel_reader_typography_independent_fallback => 'Novel reader typography (independent fallback)';
	@override String novel_recommendation_feed_novels_length({required Object ph1}) => 'Novel recommendation feed (${ph1})';
	@override String get novels => 'Novels';
	@override String novels_novelcount({required Object ph1}) => 'Novels ${ph1}';
	@override String get oauth_sign_in_succeeded_account_activated => 'OAuth sign-in succeeded; account activated';
	@override String get off_by_default_fallback_only_when_direct_official_image_hosts_are_unreachable => 'Off by default. Fallback only when direct + official image hosts are unreachable';
	@override String get official_favorite_tags_followed_artists => 'Official favorite tags & followed artists';
	@override String get official_image_host_i_pximg_net => 'Official image host (i.pximg.net)';
	@override String get official_native_i_pximg_net => 'Official native (i.pximg.net)';
	@override String get on_demand_tag_pool => 'On-demand tag pool';
	@override String on_demand_tag_pool_library_controller_localpools_length({required Object ph1}) => 'On-demand tag pool library (${ph1})';
	@override String get on_demand_tag_pool_library_pure_kotlin_5_table_inverted_index_bypasses_danbooru_moebooru_tag_limits => 'On-demand tag pool library (pure Kotlin 5-table inverted index · bypasses Danbooru/Moebooru tag limits)';
	@override String on_demand_tag_pool_subscriptions_controller_localpools_length({required Object ph1}) => 'On-demand tag pool subscriptions: ${ph1}';
	@override String get on_device_on => 'On-device on';
	@override String get on_device_translation_bilingual_style => 'On-device translation & bilingual style';
	@override String get one_click_save_as_a_pure_kotlin_local_tag_pool => 'One-click save as a pure Kotlin local tag pool';
	@override String get only_check_dns_api_and_handshake_connectivity => 'Only check DNS, API and handshake connectivity';
	@override String get open_artist_workspace => 'Open artist workspace';
	@override String get open_in_bubble => 'Open in bubble';
	@override String get open_bookmark_library => 'Open bookmark library';
	@override String get open_context_menu => 'Open context menu';
	@override String get open_homepage => 'Open homepage';
	@override String get open_review_in_bubble => 'Open review in bubble';
	@override String get open_review_in_place => 'Open review in place';
	@override String get original => 'Original';
	@override String get package_downloaded_illustration_and_manga_files_on_export => 'Package downloaded illustration and manga files on export';
	@override String get package_settings_widget_layout_presets_history_and_data_into_a_zip => 'Package settings, widget layout, presets, history and data into a zip';
	@override String get packaging_export_zip => 'Packaging export ZIP...';
	@override String get page_number_button_position => 'Page number button position';
	@override String get paged => 'Paged';
	@override String get paged_browsing => 'Paged browsing';
	@override String get pass => 'Pass';
	@override String get pop_out_to_bubble => 'Pop out to bubble';
	@override String get password_app_password => 'Password / app password';
	@override String get password_app_password_saved_leave_blank_to_keep => 'Password / app password (saved; leave blank to keep)';
	@override String get paste_a_pixiv_refresh_token_for_quick_sign_in => 'Paste a Pixiv Refresh Token for quick sign-in';
	@override String get paste_from_clipboard => 'Paste from clipboard';
	@override String get paste_the_browser_callback_url_or_authorization_code => 'Paste the browser callback URL or authorization code';
	@override String get paste_the_cookie_after_passing_cloudflare_verification_in_the_browser => 'Paste the Cookie after passing Cloudflare verification in the browser';
	@override String get periodic_sync_interval => 'Periodic sync interval';
	@override String get pick_a_request_type_to_switch_between_pipixiv_ech_and_shaft_quic => 'Pick a request type to switch between PiPixiv ECH and Shaft QUIC.';
	@override String get pipixiv_rhttp_route_requires_the_server_to_accept_an_encrypted_handshake => 'PiPixiv / rhttp route · requires the server to accept an encrypted handshake.';
	@override String get pixiv_booru_discovery_pure_kotlin_backend_tri_form_sidebar_bubble_workspace_bento_detail_quick_review => 'Pixiv / Booru discovery · pure Kotlin backend · tri-form sidebar & bubble workspace · bento detail · quick review';
	@override String get pixiv_cat_mirror => 'pixiv.cat mirror';
	@override String get pixiv_multi_account_sign_in_management => 'Pixiv multi-account & sign-in management';
	@override String get pixiv_native => 'Pixiv native';
	@override String get pixiv_nl_mirror => 'pixiv.nl mirror';
	@override String get pixiv_oauth_link_generated_complete_sign_in_in_the_browser_and_paste_the_callback_url_or_code => 'Pixiv OAuth link generated; complete sign-in in the browser and paste the callback URL or code';
	@override String get pixiv_oauth_link_generated_sign_in_in_the_browser_and_paste_the_callback_code => 'Pixiv OAuth link generated; sign in in the browser and paste the callback code';
	@override String get pixiv_re_mirror => 'pixiv.re mirror';
	@override String get pixiv_transfer_policy_proxy_diagnostics => 'Pixiv transfer policy, proxy & diagnostics';
	@override String get pixiv_user => 'Pixiv user';
	@override String get port_port => 'Port (Port)';
	@override String get positions_active => 'positions active';
	@override String get post_a_comment => 'Post a comment…';
	@override String get post_a_comment_and_sync_danmaku => 'Post a comment and sync danmaku...';
	@override String get prefer_cloud => 'Prefer cloud';
	@override String get prefer_local => 'Prefer local';
	@override String get primary_secondary_tertiary_semantic_swatches_update_live => 'Primary / Secondary / Tertiary semantic swatches update live';
	@override String get prisma_cross_site_aggregation => 'Prisma cross-site aggregation';
	@override String prisma_extension_sites_multi_source_adapters_sources_length_sites_inherited({required Object ph1}) => 'Prisma extension sites & multi-source adapters (${ph1} sites inherited)';
	@override String prisma_inherited_site_results_c_activeexternalworks_length({required Object ph1}) => 'Prisma inherited site results (${ph1})';
	@override String get private_follow => 'Private follow';
	@override String private_repo_creation_failed_e({required Object ph1}) => 'Private repo creation failed: ${ph1}';
	@override String get probe_app_api_web_api_image_host_handshake_and_real_sample_download_throughput_in_order => 'Probe App API, Web API, image-host handshake and real-sample download throughput in order';
	@override String get probe_failed => 'Probe failed';
	@override String get probing_the_link_via_the_venire_direct_engine_and_kotlin_backend => 'Probing the link via the Venire direct engine and Kotlin backend';
	@override String get protocol_loopback => 'Protocol loopback';
	@override String get proxy_host_host => 'Proxy host (Host)';
	@override String get proxy_network_diagnostics => 'Proxy & Network Diagnostics';
	@override String proxy_proxydisplayname_effectiveproxytype({required Object ph1}) => 'Proxy · ${ph1}';
	@override String ptilo_does_not_handle_request_runtimetype_yet({required Object ph1}) => 'Ptilo does not handle ${ph1} yet';
	@override String get ptilo_shaft_settings_json_file_path => 'Ptilo / Shaft settings JSON file path';
	@override String get ptilopsis => 'Ptilopsis';
	@override String get ptilopsis_artist => 'Ptilopsis artist';
	@override String get public_bookmark => 'Public bookmark';
	@override String get public_follow => 'Public follow';
	@override String get public_private_followed_artist_management => 'Public & private followed-artist management';
	@override String get public_private_management => 'Public · Private management';
	@override String get public_tour_feed_tap_me_to_sign_in => 'Public tour feed (tap "Me" to sign in)';
	@override String pull_down_to_switch_card_pct({required Object ph1}) => 'Pull down to switch card (${ph1}%)';
	@override String get pure_kotlin_5_table_inverted_index => 'Pure Kotlin 5-table inverted index';
	@override String get pure_kotlin_backend_direct_connection_ready_adr_0011 => 'Pure Kotlin backend direct connection ready (ADR-0011)';
	@override String get pure_kotlin_cmp_core_engine_flutter_md3e_cross_platform_frontend => 'Pure Kotlin/CMP core engine + Flutter MD3E cross-platform frontend';
	@override String pxveapi_effectiveappproxy_isempty_off_on({required Object ph1}) => 'PxveAPI ${ph1}';
	@override String get queue => 'Queue';
	@override String queue_tasks_activetasks({required Object ph1}) => 'Queue tasks: ${ph1}';
	@override String get quick_download => 'Quick download';
	@override String get quick_download_button_at_the_card_s_top_right => 'Quick download button at the card\'s top-right';
	@override String get quick_review => 'Quick Review';
	@override String get quick_review_batch_read_flow_control => 'Quick review batch & read flow control';
	@override String get quick_review_opens_in_a_floating_bubble_by_default => 'Quick review opens in a floating bubble by default';
	@override String quick_review_safeidx_1_widget_artworks_length({required Object ph1, required Object ph2}) => 'Quick review · ${ph1}/${ph2}';
	@override String r_18_featured_channel_items_length({required Object ph1}) => 'R-18 featured channel (${ph1})';
	@override String get r_18_only => 'R-18 only';
	@override String get r18_channel => 'R-18 channel';
	@override String get r18_today => 'Today’s R-18';
	@override String get r18_week => 'This week’s R-18';
	@override String get r18_male => 'R-18 for men';
	@override String get r18_female => 'R-18 for women';
	@override String get r18_load_failed => 'Could not load the R-18 channel';
	@override String get r18_empty => 'No artworks in this section yet';
	@override String get confirm_exit_title => 'Exit app';
	@override String get confirm_exit_message => 'Are you sure you want to exit the app?';
	@override String get confirm_exit_action => 'Exit';
	@override String get confirm_exit_setting => 'Confirm before exiting';
	@override String get confirm_exit_setting_description => 'Ask before exiting when pressing Back on a main page.';
	@override String get rainy_night => 'Rainy Night';
	@override String get ranking => 'Ranking';
	@override String get rating_filter => 'Rating filter';
	@override String get re_fetch_ranking => 'Re-fetch ranking';
	@override String get re_record => 'Re-record';
	@override String get re_test => 'Re-test';
	@override String get read_a_local_ptilo_shaft_settings_json_file_directly_and_write_it_to_the_kotlin_backend => 'Read a local Ptilo / Shaft settings JSON file directly and write it to the Kotlin backend';
	@override String reader_module_not_loaded_res_errormessage({required Object ph1}) => 'Reader module not loaded: ${ph1}';
	@override String get ready => 'Ready';
	@override String get real_time_theme_scale_preview => 'Real-time theme scale preview';
	@override String get rebounding => 'Rebounding';
	@override String recognized_rec_symbol_rec_displayname_confidence_rec_score_100_tostringasfixed_0({required Object ph1, required Object ph2, required Object ph3}) => 'Recognized: ${ph1} (${ph2}) · confidence ${ph3}%';
	@override String recommendation_batch_history_items_length({required Object ph1}) => 'Recommendation batch history (${ph1})';
	@override String get recommendation_pool => 'Recommendation pool';
	@override String get recommended => 'Recommended';
	@override String get recommended_2 => 'Recommended';
	@override String recommended_controller_recommenditems_length_ranking_controller_rankingitems_length({required Object ph1, required Object ph2}) => 'Recommended ${ph1} · Ranking ${ph2}';
	@override String get record_browse_footprint_history => 'Record browse footprint history';
	@override String get reduce_motion_reduced_motion => 'Reduce motion (Reduced Motion)';
	@override String get refresh => 'Refresh';
	@override String get refresh_artist_artworks => 'Refresh artist artworks';
	@override String get refresh_following_feed => 'Refresh following feed';
	@override String get refresh_mirror => 'Refresh mirror';
	@override String get refresh_token_sign_in_succeeded_all_realtime_data_streams_refreshed => 'Refresh Token sign-in succeeded; all realtime data streams refreshed';
	@override String related_related_length({required Object ph1}) => 'Related (${ph1})';
	@override String release_to_expand_multi_card_pct({required Object ph1}) => 'Release to expand multi-card (${ph1}%)';
	@override String get release_to_switch_to_the_next_keep_pulling_to_expand => 'Release to switch to the next · keep pulling to expand';
	@override String get remember_waterfall_browse_progress_and_checkpoint_relay => 'Remember waterfall browse progress and checkpoint relay';
	@override String get remote_file_path => 'Remote file path';
	@override String get remove_bookmark => 'Remove Bookmark';
	@override String get remove_from_local_keep => 'Remove from local Keep';
	@override String get remove_from_watch_later => 'Remove from Watch Later';
	@override String get repository_owner_repo => 'Repository (owner/repo)';
	@override String res_message_widget_panels_res_widgetboardcount({required Object ph1, required Object ph2}) => '${ph1} · widget panels ${ph2}';
	@override String get reset => 'Reset';
	@override String get resolve_official_domains_via_cloudflare_dns_sb_alidns_against_pollution => 'Resolve official domains via Cloudflare / DNS.SB / AliDNS against pollution';
	@override String get restore_all_settings_and_data_from_a_zip_backup_exported_by_original_ptilo_or_venire => 'Restore all settings and data from a zip backup exported by original Ptilo or Venire';
	@override String get restore_data_from_zip => 'Restore data from ZIP';
	@override String get restore_defaults => 'Restore defaults';
	@override String get restore_widget_layout_json => 'Restore widget layout JSON';
	@override String get restore_widget_layout_only => 'Restore widget layout only';
	@override String get restore_widgets_only => 'Restore widgets only';
	@override String get restoring_settings_and_metadata_from_zip => 'Restoring settings and metadata from ZIP...';
	@override String get restoring_widget_layout => 'Restoring widget layout...';
	@override String get retry => 'Retry';
	@override String get retry_loading_images => 'Retry loading images';
	@override String reuse_the_sharedwebdav_sourcedisplayname_account({required Object ph1}) => 'Reuse the ${ph1} account';
	@override String reused_the_webdav_account_for_creds_sourcedisplayname_remote_path_webdavpathctrl_text_trim_tap_save_test_or_sync_now({required Object ph1, required Object ph2}) => 'Reused the WebDAV account for ${ph1} (remote path ${ph2}); tap "Save & test" or "Sync now"';
	@override String get review_settings => 'Review Settings';
	@override String get review_the_current_following_feed => 'Review the current following feed';
	@override String reviewed_historyindices_length({required Object ph1}) => 'Reviewed ${ph1}';
	@override String get right => 'Right';
	@override String get right_open_manga_reading_direction_rtl => 'Right-open manga reading direction (RTL)';
	@override String get rollback => 'Rollback';
	@override String get run_four_dimensional_connectivity_speed_diagnostics => 'Run four-dimensional connectivity & speed diagnostics';
	@override String get running_cloud_two_way_sync => 'Running cloud two-way sync…';
	@override String get running_four_dimensional_network_diagnostics => 'Running four-dimensional network diagnostics...';
	@override String get running_two_way_sync => 'Running two-way sync...';
	@override String get runtime_engine => 'Runtime engine';
	@override String get s_12_dimension_rankings_local_popularity_ranking => '12-dimension rankings & local popularity ranking';
	@override String get s_export => 'Export';
	@override String get s_import => 'Import';
	@override String get s_switch => 'Switch';
	@override String get save_ai_artworks_in_a_separate_directory => 'Save AI artworks in a separate directory';
	@override String get save_cookie => 'Save Cookie';
	@override String get save_r_18_artworks_in_a_separate_directory => 'Save R-18 artworks in a separate directory';
	@override String get save_test => 'Save & test';
	@override String get save_to_the_kotlin_backend => 'Save to the Kotlin backend';
	@override String get saving_and_testing_connection => 'Saving and testing connection...';
	@override String get search => 'Search';
	@override String get search_artist_name_or_uid => 'Search artist name or UID';
	@override String get search_go_to => 'Go';
	@override String get search_media_illust => 'Illustrations';
	@override String get search_media_ugoira => 'Animations';
	@override String search_by_image_artworktitle({required Object ph1}) => 'Search by image · ${ph1}';
	@override String search_results_results_length({required Object ph1}) => 'Search results (${ph1})';
	@override String get search_settings_theme_frame_webdav_gestures => 'Search settings (theme, frame, WebDAV, gestures...)';
	@override String get search_tags_titles_artists_or_boolean_expressions_ugoira_native_filter_supported => 'Search tags, titles, artists or boolean expressions (ugoira native filter supported)';
	@override String get search_v3_local_mirror_advanced_filters => 'Search V3 & local mirror advanced filters';
	@override String section_title_full_advanced_fields({required Object ph1}) => '${ph1} full advanced fields';
	@override String secure_dns_effectivesecuredns_on_off({required Object ph1}) => 'Secure DNS ${ph1}';
	@override String seed_pool_seedquery_status_pool_status_collected_pool_artworkcount({required Object ph1, required Object ph2, required Object ph3}) => 'Seed: ${ph1} · status: ${ph2} · collected ${ph3}';
	@override String get send => 'Send';
	@override String get series => 'Series';
	@override String series_item_seriestitle({required Object ph1}) => 'Series: ${ph1}';
	@override String get settings => 'Settings';
	@override String settings_imported_but_account_restore_failed_loginerr({required Object ph1}) => ' · settings imported, but account restore failed (${ph1})';
	@override String get shaft_full_direct_test => 'Shaft full direct test';
	@override String get shaft_route_prefers_http_3_and_falls_back_when_unavailable => 'Shaft route · prefers HTTP/3 and falls back when unavailable.';
	@override String sharedwebdav_host_shared_credentials_with_isolated_remote_path_ptilo_ptilo_sync_json({required Object ph1}) => '${ph1} · shared credentials with isolated remote path (/Ptilo/ptilo-sync.json)';
	@override String shares_multi_account_sign_in_with_desktop_cli_controller_client_transport_transportname({required Object ph1}) => 'Shares multi-account sign-in with desktop / CLI (${ph1})';
	@override String shield_passing_cookie_sync_sitename({required Object ph1}) => 'Shield-passing Cookie sync · ${ph1}';
	@override String get show_artist_name => 'Show artist name';
	@override String get show_artwork_title => 'Show artwork title';
	@override String get show_group_labels_and_text_titles => 'Show group labels and text titles';
	@override String get show_the_r_18_channel_on_the_discover_page => 'Show the R-18 channel on the Discover page';
	@override String sign_in_failed_err({required Object ph1}) => 'Sign-in failed: ${ph1}';
	@override String get sign_in_now => 'Sign in now';
	@override String get sign_in_to_a_new_pixiv_account_pure_kotlin_authusecases => 'Sign in to a new Pixiv account (pure Kotlin AuthUseCases)';
	@override String get sign_in_to_pixiv_to_see_followed_artists_illustration_and_novel_updates_in_one_timeline => 'Sign in to Pixiv to see followed artists\' illustration and novel updates in one timeline.';
	@override String get sign_in_to_view_the_following_feed => 'Sign in to view the following feed';
	@override String get signed_in => 'Signed in';
	@override String get silently_restore_the_last_reading_progress_each_time => 'Silently restore the last reading progress each time';
	@override String get simplified_chinese => 'Simplified Chinese';
	@override String get single_stroke_gesture_command_pure_kotlin_gesture_engine_core => 'Single-stroke gesture command (pure Kotlin `:gesture-engine:core`)';
	@override String get site_base_url => 'Site Base URL';
	@override String site_wide_realtime_submission_feed_newworks_length({required Object ph1}) => 'Site-wide realtime submission feed · ${ph1}';
	@override String get skip_image_download => 'Skip image download';
	@override String get smart_sort => 'Smart sort';
	@override String get smart_three_way_merge => 'Smart three-way merge';
	@override String get socks5_proxy => 'SOCKS5 proxy';
	@override String get some_links_abnormal => 'Some links abnormal';
	@override String get some_probe_items_returned_abnormal_results_expand_the_cards_below_for_details => 'Some probe items returned abnormal results; expand the cards below for details';
	@override String get source_search_entry_history_visibility => 'Source search entry & history visibility';
	@override String sourcelabel_import_failed_e({required Object ph1, required Object ph2}) => '${ph1} import failed: ${ph2}';
	@override String get spatial_stacked_browsing_dual_threshold_expand_and_physics_parameters => 'Spatial stacked browsing, dual-threshold expand and physics parameters';
	@override String get special_pixivision => 'Special Pixivision';
	@override String get stack_expand_threshold => 'Stack expand threshold';
	@override String get stack_state => 'Stack state';
	@override String get standard_contrast => 'Standard contrast';
	@override String get standard_feed => 'Standard feed';
	@override String get start => 'Start';
	@override String get start_a_quick_review_batch => 'Start a quick review batch';
	@override String get start_import => 'Start import';
	@override String get start_restore => 'Start restore';
	@override String get start_review => 'Start review';
	@override String get start_test => 'Start test';
	@override String get step_back_to_the_previous_bubble => 'Step back to the previous bubble';
	@override String get subscription_center_followed_artist_export => 'Subscription center & followed-artist export';
	@override String supported_methods_cap_supportedmethods_length_0({required Object ph1}) => 'Supported methods: ${ph1}';
	@override String get supports_full_two_way_interop_with_original_ptilo_ptilo_settings_v2_and_shaft_json => 'Supports full two-way interop with original Ptilo `ptilo_settings_v2` and Shaft JSON.';
	@override String get supports_scheduled_two_way_sync_debounced_auto_push_on_change => 'Supports scheduled two-way sync (debounced auto-push on change)';
	@override String get switch_account => 'Switch account';
	@override String get switch_rossi_ptilo_inside_the_unified_shell_1_2_on_macos_too => 'Switch Rossi / Ptilo inside the unified shell (⌘1 / ⌘2 on macOS too)';
	@override String switch_to_label({required Object ph1}) => 'Switch to ${ph1}';
	@override String get switching => 'Switching';
	@override String get sync_backup => 'Sync & Backup';
	@override String get sync_config => 'Sync config';
	@override String get sync_controls_for_quick_review_batch_size_and_auto_advance_policy => 'Sync controls for quick review batch size and auto-advance policy';
	@override String sync_failed_e({required Object ph1}) => 'Sync failed: ${ph1}';
	@override String get sync_file_path => 'Sync file path';
	@override String get sync_now => 'Sync now';
	@override String get sync_service => 'Sync service';
	@override String get syncing => 'Syncing...';
	@override String get system_colors_apply_across_venire_moss_green_is_used_when_color_extraction_is_unsupported => 'System colors apply across Venire; moss green is used when color extraction is unsupported';
	@override String get system_vpn_or_tun_may_still_forward_traffic_judge_together_with_device_routing => 'System VPN or TUN may still forward traffic; judge together with device routing.';
	@override String get tag_mute_rules_direct_kotlin_mute_tag_add_remove => 'Tag mute rules (direct Kotlin `mute.tag.add / remove`)';
	@override String tag_pool_seed({required Object ph1}) => 'Tag pool · ${ph1}';
	@override String tag_pool_srcid_seed({required Object ph1, required Object ph2}) => 'Tag pool · ${ph1} · ${ph2}';
	@override String get tag_workbench_favorite_tags_mute_rules => 'Tag workbench (favorite tags / mute rules)';
	@override String get tags => 'Tags';
	@override String get tags_artists_artworks => 'Tags, artists & artworks';
	@override String get takes_effect_immediately_and_persists_to_kotlin_ptilosettings_in_sync => 'Takes effect immediately and persists to Kotlin PtiloSettings in sync';
	@override String get tap_review_settings_to_adjust_content_type_source_and_artworks_per_batch => 'Tap "Review Settings" to adjust content type, source and artworks per batch.';
	@override String target_displayname_connection_method({required Object ph1}) => '${ph1} · connection method';
	@override String get test_artwork_api => 'Test artwork API';
	@override String test_failed_e({required Object ph1}) => 'Test failed · ${ph1}';
	@override String get test_gesture_recognition => 'Test ○ gesture recognition';
	@override String get test_with_official_addresses_direct_connection_and_secure_dns => 'Test with official addresses, direct connection and secure DNS';
	@override String get testing => 'Testing…';
	@override String get the_current_android_host_has_not_registered_the_org_venire_ptilo_bridge_channel => 'The current Android host has not registered the org.venire.ptilo/bridge channel';
	@override String get the_json_root_node_must_be_an_object_map => 'The JSON root node must be an object (Map)';
	@override String get the_lighting_is_stunning => 'The lighting is stunning!';
	@override String get the_r_18_channel_is_currently_hidden => 'The R-18 channel is currently hidden';
	@override String get the_watch_later_list_is_empty => 'The Watch Later list is empty';
	@override String get theme_colors => 'Theme colors';
	@override String get third_bubble_special_surface_back_gesture => 'Third bubble (special surface) & back gesture';
	@override String get this_artwork_has_no_original_image_url_yet_the_reader_cannot_be_opened => 'This artwork has no original image URL yet; the reader cannot be opened';
	@override String get this_exits_the_current_batch_view_read_records_and_history_batches_are_kept => 'This exits the current batch view; read records and history batches are kept.';
	@override String get this_novel_has_not_loaded_its_body_text_the_novel_reader_cannot_be_handed_off_yet => 'This novel has not loaded its body text; the novel reader cannot be handed off yet';
	@override String get this_request_does_not_support_ech_yet => 'This request does not support ECH yet.';
	@override String get this_review_follows_the_current_browse_source_adjust_batch_size_and_read_filter_in_review_settings => 'This review follows the current browse source; adjust batch size and read filter in "Review Settings".';
	@override String thumbnails_shown_visiblecount({required Object ph1}) => 'Thumbnails shown: ${ph1}';
	@override String timeoutsec_s({required Object ph1}) => '${ph1} s';
	@override String get today_s_ranking => 'Today\'s Ranking';
	@override String get token_sign_in => 'Token sign-in';
	@override String get translation_ai => 'Translation & AI';
	@override String trending_artworks_bookmarked_in_real_time_hotworks_length({required Object ph1}) => 'Trending artworks bookmarked in real time · ${ph1}';
	@override String get trending_tags => 'Trending tags';
	@override String get triggered_by_right_drag_on_desktop_short_press_passes_through_the_context_menu_single_double_finger_configurable_on_mobile => 'Triggered by right-drag on desktop; short press passes through the context menu; single/double finger configurable on mobile';
	@override String uid_entry_key_loaded_entry_value_2_artworks({required Object ph1, required Object ph2}) => 'UID ${ph1} · loaded ${ph2} artworks';
	@override String get ultra_dense => 'Ultra dense';
	@override String get unable_to_generate_the_pkce_sign_in_link => 'Unable to generate the PKCE sign-in link';
	@override String get undo_last_card_switch => 'Undo last card switch';
	@override String get unified_search_v3_on_demand_tag_pool_library => 'Unified Search V3 · On-demand tag pool library';
	@override String get unknown_author => 'Unknown author';
	@override String get unlimited => 'Unlimited';
	@override String up_to_controller_preferences_batchsize({required Object ph1}) => 'Up to ${ph1}';
	@override String get username => 'Username';
	@override String get username_login => 'Username / Login';
	@override String get uses_the_ptilo_local_fallback_config_when_the_fushi_module_is_not_loaded => 'Uses the Ptilo local fallback config when the Fushi module is not loaded';
	@override String get uses_the_ptilo_local_fallback_config_when_the_rossi_module_is_not_loaded => 'Uses the Ptilo local fallback config when the Rossi module is not loaded';
	@override String get v3_reader => 'V3 reader';
	@override String get venire_workspace_switch => 'Venire workspace switch';
	@override String get via_system_dns_proxy_routing => 'Via system DNS / proxy routing';
	@override String get view_details => 'View details';
	@override String get view_more => 'View more >';
	@override String get watch_later => 'Watch Later';
	@override String watch_later_c_watchlateritems_length({required Object ph1}) => 'Watch Later (${ph1})';
	@override String watch_later_c_watchlateritems_length_2({required Object ph1}) => 'Watch Later: ${ph1}';
	@override String get waterfall => 'Waterfall';
	@override String get waterfall_column_density_offset => 'Waterfall column density offset';
	@override String get waterfall_layout_card_appearance_1_1_replica_of_the_original_long_press_density_panel => 'Waterfall layout & card appearance (1:1 replica of the original long-press density panel)';
	@override String get waterfall_multi_image_carousel_espresso_carousel => 'Waterfall multi-image carousel (Espresso Carousel)';
	@override String get webdav_server_address_e_g_https_dav_jianguoyun_com_dav => 'WebDAV server address (e.g. https://dav.jianguoyun.com/dav/)';
	@override String widget_authorname_progress_progress_100_round({required Object ph1, required Object ph2}) => '${ph1} · progress ${ph2}%';
	@override String widget_controller_directnetworkconfig_mode_label_kotlin_image_host({required Object ph1}) => '${ph1} + Kotlin image host';
	@override String get widget_layout_or_full_settings_json_file_path => 'Widget layout or full settings JSON file path';
	@override String widget_layout_restore_failed_e({required Object ph1}) => 'Widget layout restore failed: ${ph1}';
	@override String widget_section_title_full_advanced_fields({required Object ph1}) => '${ph1} full advanced fields';
	@override String widget_title_widget_fields_length_full_fields({required Object ph1, required Object ph2}) => '${ph1} (${ph2} full fields)';
	@override String work_chapters_length_chapters({required Object ph1}) => ' · ${ph1} chapters';
	@override String get write_the_current_account_token_into_the_backup_so_it_can_be_restored_on_another_device_without_sign_in => 'Write the current account token into the backup so it can be restored on another device without sign-in';
	@override String get writes_to_kotlin_download_concurrent_and_routing_rules_in_sync => 'Writes to Kotlin `download.concurrent` and routing rules in sync';
	@override String get writes_to_kotlin_ui_language_in_sync => 'Writes to Kotlin `ui.language` in sync';
	@override String get zero_coupling_inheritance_via_venire_source_contracts_all_requests_go_through_the_proxy_free_direct_channel => 'Zero-coupling inheritance via venire_source_contracts; all requests go through the proxy-free direct channel';
	@override String zip_backup_exported_with_res_widgetboardcount_widget_panels_res_path({required Object ph1, required Object ph2}) => 'ZIP backup exported (with ${ph1} widget panels): ${ph2}';
	@override String zip_restore_failed_e({required Object ph1}) => 'ZIP restore failed: ${ph1}';
	@override String get tab_recommend => 'Recommended';
	@override String get tab_discover => 'Discover';
	@override String get tab_ranking => 'Ranking';
	@override String get tab_following => 'Feed';
	@override String get tab_search => 'Search';
	@override String get tab_library => 'Bookmark';
	@override String get tab_review => 'Review';
	@override String get tab_data => 'Data';
	@override String get tab_me => 'Me';
	@override String get tab_downloads => 'Downloads';
	@override String get tab_settings => 'Settings';
	@override String get network_direct_2 => 'Network & Direct';
	@override String get proxy_free_direct_ech_quic_doh_image_host_mirrors_and_network_diagnostics => 'Proxy-free direct, ECH/QUIC, DoH, image-host mirrors and network diagnostics';
	@override String get multi_source_booru_2 => 'Multi-source & Booru';
	@override String get danbooru_gelbooru_moebooru_e621_prisma_site_adapters_and_blacklists => 'Danbooru / Gelbooru / Moebooru / e621 / Prisma site adapters and blacklists';
	@override String get theme_colors_2 => 'Theme & colors';
	@override String get real_time_theme_preview_6_palette_presets_amoled_pure_black_and_contrast => 'Real-time theme preview, 6 palette presets, AMOLED pure black and contrast';
	@override String get appearance_details_2 => 'Appearance & Details';
	@override String get interface_language_artwork_detail_expansion_multi_image_thumbnail_bar_and_danmaku_style => 'Interface language, artwork detail expansion, multi-image thumbnail bar and danmaku style';
	@override String get navigation_bubbles_2 => 'Navigation & Bubbles';
	@override String get three_form_sidebar_dock_layout_top_bar_policy_third_bubble_and_back_gesture => 'Three-form sidebar, Dock layout, top-bar policy, third bubble and back gesture';
	@override String get notifications_pulse_hub_2 => 'Notifications & Pulse Hub';
	@override String get desktop_sidebar_middle_notifications_mobile_top_bar_micro_capsules_carousel_interval_and_enabled_components => 'Desktop sidebar middle notifications, mobile top-bar micro-capsules, carousel interval and enabled components';
	@override String get frame_cards_2 => 'Frame & Cards';
	@override String get frame_ratio_info_overlay_density_multi_image_carousel_and_recommended_artist_config => 'Frame ratio, info overlay, density, multi-image carousel and recommended-artist config';
	@override String get reader_controls => 'Reader & Controls';
	@override String get multi_image_viewer_engine_reading_direction_action_bindings_and_novel_reader_typography => 'Multi-image viewer engine, reading direction, action bindings and novel reader typography';
	@override String get browse_filter_2 => 'Browse & Filter';
	@override String get footprint_history_private_bookmarks_bookmarked_filter_waterfall_checkpoint_memory_and_novel_comment_filter => 'Footprint history, private bookmarks, bookmarked filter, waterfall checkpoint memory and novel comment filter';
	@override String get quick_review_2 => 'Quick Review';
	@override String get browse_layout_artwork_source_unread_filter_batch_size_and_read_record_reset => 'Browse layout, artwork source, unread filter, batch size and read-record reset';
	@override String get card_stack_review_2 => 'Card Stack Review';
	@override String get card_stack_spatial_review_switch_dual_threshold_expand_and_spring_damping_parameters => 'Card-stack spatial review switch, dual-threshold expand and spring damping parameters';
	@override String get gesture_commands_2 => 'Gesture Commands';
	@override String get pure_kotlin_single_stroke_trajectory_gestures_conflict_free_right_click_trigger_real_time_test_and_binding => 'Pure Kotlin single-stroke trajectory gestures, conflict-free right-click trigger, real-time test and binding';
	@override String get translation_ai_2 => 'Translation & AI';
	@override String get on_device_cloud_translation_engine_replace_compare_style_and_ai_tag_recognition_rules => 'On-device/cloud translation engine, replace/compare style and AI tag recognition rules';
	@override String get bookmarks_mutes_2 => 'Bookmarks & Mutes';
	@override String get favorite_tags_followed_artists_muted_tag_artist_artwork_rule_management => 'Favorite tags, followed artists, muted tag/artist/artwork rule management';
	@override String get sync_backup_2 => 'Sync & Backup';
	@override String get webdav_github_repo_cloud_sync_json_export_and_import_restore => 'WebDAV / GitHub repo cloud sync, JSON export and import restore';
	@override String get download_config_2 => 'Download Config';
	@override String get download_directory_naming_template_reversible_migration_concurrent_threads_animated_format_and_category_routing => 'Download directory, naming template reversible migration, concurrent threads, animated format and category routing';
	@override String get about_ptilo_2 => 'About Ptilo';
	@override String get version_venire_workspace_switch_credits_and_gpl_3_0_license => 'Version, Venire workspace switch, credits and GPL-3.0 license';
	@override String get net_target_app_api => 'App API';
	@override String get net_target_oauth => 'OAuth';
	@override String get net_target_web => 'Web API';
	@override String get net_target_image => 'Image';
	@override String get net_purpose_app_api => 'Pixiv app requests such as artwork details, recommendations and bookmarks';
	@override String get net_purpose_oauth => 'Token exchange and refresh after sign-in';
	@override String get net_purpose_web => 'Requests using the Pixiv web API';
	@override String get net_purpose_image => 'Thumbnail and original download requests';
	@override String get net_mode_auto => 'Auto';
	@override String get net_mode_enhanced => 'ECH encrypted connection';
	@override String get net_mode_quic => 'HTTP/3 / QUIC';
	@override String get net_mode_compatible => 'Compatible direct';
	@override String get net_mode_standard => 'Standard HTTPS';
	@override String get net_summary_enhanced => 'PiPixiv route · requires the server to accept an encrypted handshake.';
	@override String get net_summary_quic => 'Shaft route · prefers HTTP/3 and falls back when unavailable.';
	@override String get net_summary_compatible => 'Direct via custom DNS, still verifying HTTPS certificates.';
	@override String get net_summary_standard => 'No special direct policy enabled.';
	@override String get explore => 'Explore';
	@override String get personal_assets => 'Personal Assets';
	@override String get tools => 'Tools';
	@override String get collapse => 'Collapse';
	@override String get collapse_sidebar_long_press_right_click_to_switch_forms => 'Collapse sidebar (long-press/right-click to switch forms)';
	@override String get expand_sidebar_long_press_right_click_to_switch_forms => 'Expand sidebar (long-press/right-click to switch forms)';
	@override String get no_readable_image_pages_yet => 'No readable image pages yet';
	@override String get right_open_rtl => 'Right-open RTL';
	@override String get left_open_ltr => 'Left-open LTR';
	@override String get rossi_viewer => 'Rossi viewer';
	@override String get more_actions => 'More actions';
	@override String switch_sidebar_style_current({required Object ph1}) => 'Switch sidebar style (${ph1})';
	@override String get sidebar_style_fushi_expressive => 'Fushi rail';
	@override String get sidebar_style_floating_islands => 'Floating islands';
	@override String get sidebar_style_classic_rail => 'Classic rail';
	@override String get stage_live_badge => 'Live';
	@override String get stage_test_badge => 'Testable';
	@override String get stage_tap_to_test => 'Tap the stage to test the current settings';
	@override String get stage_reset => 'Reset';
	@override String get stage_sample_artwork => 'Sample artwork';
	@override String get reader_stage_title => 'Comic Reader Test Stage';
	@override String get reader_stage_subtitle => 'Tap left or right half to flip; mode and direction apply instantly';
	@override String reader_stage_page_of({required Object ph1, required Object ph2}) => 'Page ${ph1} / ${ph2}';
	@override String get reader_stage_paged => 'Paged';
	@override String get reader_stage_adaptive => 'Long strip';
	@override String get reader_stage_tap_left => 'Tap left';
	@override String get reader_stage_tap_right => 'Tap right';
	@override String get reader_stage_next_page => 'Next page';
	@override String get reader_stage_prev_page => 'Previous page';
	@override String get reader_stage_viewer => 'Default viewer';
	@override String get novel_stage_title => 'Novel Typography Live Preview';
	@override String get novel_stage_subtitle => 'Font size and line height apply to the text below';
	@override String get novel_stage_sample => 'The harbor wind was soft that summer night, the far lighthouse blinking on and off. She leaned her sketchboard on the rail and waited before the first stroke.';
	@override String novel_stage_chars_per_line({required Object ph1}) => 'About ${ph1} chars per line';
	@override String get browse_stage_title => 'Browse Behavior Sandbox';
	@override String get browse_stage_subtitle => 'Tap a card to leave a footprint, tap the heart to test bookmark, privacy, follow and related insertion';
	@override String get browse_stage_context => 'Current scene';
	@override String get browse_stage_ctx_rank => 'Rankings';
	@override String get browse_stage_ctx_recommend => 'Feed';
	@override String get browse_stage_ctx_search => 'Search';
	@override String get browse_stage_footprint => 'Recorded in history';
	@override String get browse_stage_footprint_off => 'History off';
	@override String get browse_stage_private => 'Private';
	@override String get browse_stage_public => 'Public';
	@override String get browse_stage_followed => 'Artist followed';
	@override String get browse_stage_related_inserted => 'Related artworks inserted';
	@override String get browse_stage_unbookmark_blocked => 'Unbookmark is disabled by current settings';
	@override String browse_stage_filtered_out({required Object ph1}) => 'Hid ${ph1} bookmarked artworks per settings';
	@override String get browse_stage_empty => 'No artworks to show in this scene';
	@override String get browse_stage_bookmark_action => 'Bookmark';
	@override String get browse_stage_unbookmark_action => 'Remove bookmark';
	@override String get pulse_stage_title => 'Notification Test Stage';
	@override String get pulse_stage_subtitle => 'Tap fire to pop a real notification at the current position and duration';
	@override String get pulse_stage_fire => 'Fire test';
	@override String get pulse_stage_message => 'Reading progress saved, resume with one tap';
	@override String get pulse_stage_muted => 'Muted for this session, test will not pop';
	@override String get pulse_stage_disabled => 'In-app notifications are off';
	@override String get pulse_stage_sticky => 'Sticky until dismissed';
	@override String pulse_stage_dismiss_in({required Object ph1}) => 'Auto dismiss in ${ph1}s';
	@override String get qr_stage_title => 'Quick Review Batch Preview';
	@override String get qr_stage_subtitle => 'Layout, batch size and read filter reflect in the batch below';
	@override String qr_stage_batch_of({required Object ph1, required Object ph2}) => '${ph1} in batch · ${ph2} unread';
	@override String get qr_stage_read => 'Read';
	@override String get qr_stage_unread => 'Unread';
	@override String get stage_viewer_native => 'Native viewer';
	@override String get stage_viewer_comic_v3 => 'Comic V3';
	@override String get stage_viewer_auto_v3 => 'Auto V3 multi';
	@override String get stage_multi_image_mode => 'Multi-image mode';
	@override String get stage_reading_direction => 'Reading direction';
	@override String get stage_novel_font_size => 'Novel font size';
	@override String get stage_novel_line_height => 'Line height multiplier';
	@override String get stage_auto_restore => 'Auto restore';
	@override String get stage_manual_restore => 'Manual restore';
	@override String get stage_notif_pos_overlay => 'Overlay top bar';
	@override String get stage_notif_pos_below => 'Below top bar';
	@override String get stage_notif_pos_top_end => 'Top right';
	@override String get expand => 'Expand';
	@override String get nav_customize_title => 'Customize Dock & Navigation';
	@override String get nav_customize_hint => 'Drag to reorder, or hide and move quick actions.';
	@override String get nav_customize_desktop_tab => 'Desktop Sidebar';
	@override String get nav_customize_mobile_tab => 'Mobile Dock';
	@override String get nav_customize_main_section => 'Main Navigation';
	@override String get nav_customize_actions_section => 'Quick Actions';
	@override String get nav_customize_actions_hint => 'Quick actions only; all items can be hidden.';
	@override String get nav_customize_available => 'Available to Add';
	@override String get nav_customize_action_tag => 'Action';
	@override String get nav_customize_move_to_actions => 'Move to quick actions';
	@override String get nav_customize_move_to_main => 'Move to main navigation';
	@override String get nav_customize_hide => 'Hide';
	@override String get nav_customize_reset => 'Reset Defaults';
	@override String get nav_customize_save => 'Save';
	@override String get nav_customize_save_failed => 'Could not save navigation settings. Please try again.';
	@override String get nav_action_quick_hub => 'Quick Hub';
	@override String get nav_action_customize => 'Customize Navigation';
	@override String get nav_action_switch_style => 'Switch Sidebar Style';
	@override String get confirm => 'Confirm';
	@override String get select_all => 'Select all';
	@override String get deselect_all => 'Deselect all';
	@override String get load_failed => 'Failed to load';
	@override String get no_more => 'No more items';
	@override String get quick_actions => 'Quick actions';
	@override String get selected_count => '{count} selected';
	@override String get selected_ratio => '{selected} / {total} selected';
	@override String get refresh_retry => 'Refresh and retry';
	@override String get test_hint => 'Tap the stage to test';
	@override String get live_badge => 'Live';
	@override String get motion_tier_title => 'Motion Tier (Performance & Feel)';
	@override String get motion_tier_subtitle => 'Lower tiers skip mounting heavy springs, elastic press, and shaders to save CPU & RAM';
	@override String get motion_tier_off => 'Off';
	@override String get motion_tier_reduced => 'Reduced';
	@override String get motion_tier_standard => 'Standard';
	@override String get motion_tier_rich => 'Rich';
	@override String get motion_tier_desc_off => 'Zero motion controllers or shaders for lowest CPU & RAM';
	@override String get motion_tier_desc_reduced => 'Essential transitions only; no elastic press or shaders';
	@override String get motion_tier_desc_standard => 'Spring physics & draggable controls without GPU shaders or frame snapshots';
	@override String get motion_tier_desc_rich => 'Full FlClash physics: draggable switches, elastic press, sparkle shader & theme cross-fade';
	@override String get artist_filter_all => 'All';
	@override String get artist_related_title => 'Related Artists';
	@override String get artist_related_loading => 'Loading related artists...';
	@override String get artist_related_empty => 'No related artists yet';
	@override String get image_host_auto_race => 'Auto Race (Parfait)';
	@override String get image_host_race_action => 'Race Image Hosts';
	@override String get image_host_race_subtitle => 'Probe official host and public mirrors concurrently to pick the fastest route';
	@override String get image_host_race_running => 'Racing image host routes...';
	@override String get image_host_apply_auto => 'Use Auto (Fastest)';
	@override String get layered_probe_action => '5-Layer Connectivity Probe';
	@override String get layered_probe_subtitle => 'Diagnose System DNS, DoH/ECH, TCP 443, TLS handshake, and image routes with recommendations';
	@override String get layered_probe_running => 'Probing DNS / DoH / TCP / TLS layers...';
	@override String get ws_switch_title => 'Switch Workspace';
	@override String get ws_manage_entry => 'Manage / Create Workspace...';
	@override String get ws_manage_title => 'Workspaces';
	@override String get ws_manage_desc => 'Combine any registered Pixiv and Booru providers per workspace while keeping navigation and search state isolated.';
	@override String get ws_current_badge => 'Active';
	@override String get ws_pin => 'Pin';
	@override String get ws_unpin => 'Unpin';
	@override String get ws_create_new => 'New Workspace';
	@override String get ws_edit_title => 'Edit Workspace';
	@override String get ws_name_label => 'Workspace name';
	@override String get ws_icon_label => 'Icon';
	@override String get ws_subtitle_label => 'Subtitle';
	@override String get ws_bind_providers => 'Bound Provider Instances';
	@override String ws_provider_count({required Object ph1}) => '${ph1} provider instances bound';
	@override String get ws_edit => 'Edit';
	@override String get ws_delete => 'Delete';
	@override String get ws_save => 'Save';
	@override String get artist_mix_sort_date_desc => 'Newest';
	@override String get artist_mix_sort_date_asc => 'Oldest';
	@override String get artist_mix_sort_popular => 'Popular';
	@override String get artist_mix_sort_score => 'Score';
	@override String get artist_mix_sort_title => 'Title';
	@override String get artist_mix_search_hint => 'Search works';
	@override String get artist_mix_favorites_only => 'Bookmarked only';
	@override String get artist_mix_load_more => 'Load more works';
	@override String artist_mix_page({required Object page, required Object total}) => 'Page ${page} / ${total}';
	@override String artist_mix_also_on({required Object sites}) => 'Also on ${sites}';
	@override String get pawchive_account_title => 'Pawchive account';
	@override String get pawchive_logged_out => 'Not signed in. Sign in to import or push favorite creators.';
	@override String pawchive_logged_in({required Object user, required Object count}) => 'Signed in as ${user} · ${count} local creators';
	@override String get pawchive_mode_cookie => 'Paste cookie';
	@override String get pawchive_mode_password => 'Password';
	@override String get pawchive_username => 'Username';
	@override String get pawchive_cookie => 'Session cookie';
	@override String get pawchive_password => 'Password';
	@override String get pawchive_login => 'Sign in';
	@override String get pawchive_logout => 'Sign out';
	@override String get pawchive_import => 'Import favorites from Pawchive';
	@override String get pawchive_push => 'Push local favorites';
	@override String pawchive_imported({required Object count}) => 'Imported ${count} new creators';
	@override String pawchive_pushed({required Object count}) => 'Pushed ${count} creators';
	@override String get pawchive_err_empty => 'Fill in all fields';
	@override String get pawchive_err_credentials => 'Wrong username or password';
	@override String get pawchive_err_expired => 'Session expired, sign in again';
	@override String get pawchive_err_server => 'Pawchive server error';
	@override String get pawchive_err_network => 'Network error';
	@override String get preset_gallery_layout_list => 'List';
	@override String get preset_gallery_layout_masonry => 'Masonry';
	@override String get preset_gallery_layout_feed => 'Feed';
	@override String get preset_gallery_carousel_title => 'Hottest collected';
	@override String get preset_gallery_carousel_empty => 'No collected works yet';
	@override String preset_gallery_carousel_count({required Object ph1}) => '${ph1} slides';
	@override String get preset_gallery_carousel_decrease => 'Fewer slides';
	@override String get preset_gallery_carousel_increase => 'More slides';
	@override String preset_gallery_collected({required Object ph1}) => '${ph1} collected';
	@override String get preset_gallery_layout_switch => 'Switch layout';
	@override String get preset_gallery_layout_switch_tooltip => 'Switch layout (long-press for density)';
}

/// The flat map containing all translations for locale <en-US>.
/// Only for edge cases! For simple maps, use the map function of this library.
///
/// The Dart AOT compiler has issues with very large switch statements,
/// so the map is split into smaller functions (512 entries each).
extension on TranslationsEnUs {
	dynamic _flatMapFunction(String path) {
		return switch (path) {
			'ptilo.reader_handoff_previous' => 'Previous work',
			'ptilo.reader_handoff_next' => 'Next work',
			'ptilo.reader_handoff_failed' => 'Could not load this work. Try again.',
			'ptilo.reader_handoff_search' => 'Open search results in Rossi',
			'ptilo.reader_handoff_artist' => 'Open artist works in Rossi',
			'ptilo.reader_handoff_review' => 'Open review batch in Rossi',
			'ptilo.reader_handoff_related' => 'Open related works in Rossi',
			'ptilo.performance_title' => 'Performance',
			'ptilo.performance_description' => 'Saver turns on automatically when the display is at 60 Hz or below, or Android Battery Saver is on. It decodes smaller feed thumbnails.',
			'ptilo.performance_smooth' => '120 Hz',
			'ptilo.performance_efficient' => '60 Hz Saver',
			'ptilo.performance_auto_saver' => '60 Hz Saver is active automatically. Your 120 Hz preference is unchanged.',
			'ptilo.performance_save_failed' => 'Could not save the performance mode. Try again.',
			'ptilo.detail_reader_release' => 'Release to open the reader',
			'ptilo.detail_reader_swipe' => 'Keep swiping left to open the reader',
			'ptilo.detail_comment_next' => 'Next comment',
			'ptilo.recommend_history_sync' => 'Sync recommendation history (WebDAV)',
			'ptilo.recommend_history' => 'Recommendation history',
			'ptilo.recommend_history_artist_type' => 'Artist recommendations',
			'ptilo.recommend_history_novel_type' => 'Novel recommendations',
			'ptilo.recommend_history_manga_type' => 'Manga recommendations',
			'ptilo.recommend_history_illust_type' => 'Illustration recommendations',
			'ptilo.recommend_history_pages' => ({required Object count}) => 'Partially loaded · ${count} pages',
			'ptilo.recommend_history_artist_count' => ({required Object count}) => '${count} artists',
			'ptilo.recommend_history_novel_count' => ({required Object count}) => '${count} novels',
			'ptilo.recommend_history_batches' => ({required Object count}) => '${count} batches',
			'ptilo.recommend_history_short_id' => ({required Object id}) => 'Batch #${id}',
			'ptilo.recommend_history_other_novels' => ({required Object count}) => '+${count} more novels',
			'ptilo.recommend_history_load_artists' => 'Read more saved artists',
			'ptilo.recommend_history_load_novels' => 'Read more saved novels',
			'ptilo.recommend_history_more_batches' => 'Load more batches',
			'ptilo.recommend_history_reload' => 'Reload saved history',
			'ptilo.recommend_history_batch_detail' => 'Batch details',
			'ptilo.recommend_history_copy_id' => 'Copy batch ID',
			'ptilo.recommend_history_copy_time' => 'Copy timestamp in milliseconds',
			'ptilo.recommend_history_filter' => ({required Object query}) => 'Filter: ${query}',
			'ptilo.recommend_history_view_all' => 'Show all',
			'ptilo.recommend_history_no_batches' => 'No recommendation history yet',
			'ptilo.recommend_history_local_hint' => 'Successfully loaded recommendations are saved locally in batches for each account.',
			'ptilo.recommend_history_cloud_item' => 'Only the ID was synced. Connect to load its content.',
			'ptilo.recommend_history_locate_scope' => 'Search all local history for the current account. A single match opens directly; multiple matches are listed.',
			'ptilo.recommend_history_locate_examples' => 'Enter at least four ID characters. Prefix numeric IDs with #. Unix seconds, milliseconds and UTC dates or times such as 2026-11-20 12:30 are supported.',
			'ptilo.recommend_history_locate_submit' => 'Find and open',
			'ptilo.recommend_history_retention_hint' => 'Each account keeps its newest batches. Older batches are removed when the count or age limit is reached.',
			'ptilo.recommend_history_retention_count' => ({required Object count}) => 'Keep up to ${count} batches',
			'ptilo.recommend_history_retention_age' => ({required Object days}) => 'Keep for ${days} days',
			'ptilo.recommend_history_unlimited' => 'No age limit',
			'ptilo.recommend_history_days' => ({required Object days}) => '${days} days',
			'ptilo.recommend_history_save_prune' => 'Save and prune',
			'ptilo.recommend_history_shaft_snapshot' => 'Shaft first-page snapshot',
			'ptilo.recommend_history_shaft_imported' => 'Imported the Shaft first-page snapshot, not the full recommendation history.',
			'ptilo.recommend_history_delete_scope' => 'Delete only this batch for the current account. Works and bookmarks are unaffected.',
			'ptilo.recommend_history_clear_scope' => 'Clear only this account’s recommendation history. Bookmarks, Watch Later and browsing history are unaffected.',
			'ptilo.recommend_history_clear_picture_scope' => 'Clear only this account’s illustration, manga and artist recommendation history. Novels are unaffected.',
			'ptilo.recommend_history_clear_novel_scope' => 'Clear only this account’s novel recommendation history. Other types and bookmarks are unaffected.',
			'ptilo.recommend_history_clear_artist_scope' => 'Clear only this account’s artist recommendation history. Work recommendations and bookmarks are unaffected.',
			'ptilo.recommend_history_layout' => 'Batch work layout',
			'ptilo.recommend_history_layout_masonry' => 'Masonry',
			'ptilo.recommend_history_layout_grid' => 'Grid',
			'ptilo.recommend_history_layout_stream' => 'Single column',
			'ptilo.recommend_history_locate' => 'Find batch',
			'ptilo.recommend_history_locate_hint' => 'Batch ID or time',
			'ptilo.recommend_history_retention' => 'Retention',
			'ptilo.recommend_history_max_batches' => 'Maximum batches (1–5000)',
			'ptilo.recommend_history_max_age' => 'Maximum age in days (0 for unlimited)',
			'ptilo.recommend_history_shaft' => 'Import Shaft snapshot',
			'ptilo.recommend_history_clear' => 'Clear recommendation history',
			'ptilo.recommend_history_delete' => 'Delete batch',
			'ptilo.recommend_history_illust' => 'Illustration · Manga · Artists',
			'ptilo.recommend_history_artist' => 'Artists',
			'ptilo.recommend_history_novel' => 'Novels',
			'ptilo.recommend_history_count' => ({required Object count}) => '${count} works',
			'ptilo.recommend_history_complete' => 'Fully loaded',
			'ptilo.recommend_history_partial' => 'Partial',
			'ptilo.recommend_history_empty' => 'No matching recommendation batches',
			'ptilo.recommend_history_load_saved' => 'Read more saved works',
			'ptilo.recommend_history_continue' => 'Continue this batch online',
			'ptilo.recommend_history_sign_in' => 'Sign in to view recommendation history',
			'ptilo.recommend_history_failed' => ({required Object error}) => 'Recommendation history request failed: ${error}',
			'ptilo.recommend_history_copy' => 'Copy batch ID and timestamp',
			'ptilo.recommend_history_shaft_duplicate' => 'This snapshot has already been imported',
			'ptilo.recommend_history_shaft_ignored' => 'Not imported: expired, unsupported, or for a different account',
			'ptilo.recommend_related_source' => ({required Object title}) => 'Recommended from “${title}”',
			'ptilo.recommend_related_inserted' => ({required Object count}) => 'Inserted ${count} related works',
			'ptilo.recommend_artists' => 'Recommended artists',
			'ptilo.recommend_artists_no_refresh' => 'Do not refresh recommended artists on entry',
			'ptilo.recommend_artists_no_refresh_hint' => 'Restore the previous list; fetch only when empty or manually refreshed',
			'ptilo.recommend_auto_more' => 'Automatically load more recommendations',
			'ptilo.recommend_auto_more_hint' => 'Load the next page when scrolling near the bottom',
			'ptilo.recommend_novels' => 'Recommended novels',
			'ptilo.detail_title' => 'Artwork details',
			'ptilo.detail_untitled' => 'Untitled',
			'ptilo.detail_artist_related' => 'Artist & related',
			'ptilo.detail_related' => 'Related artwork',
			'ptilo.detail_read' => 'Read',
			'ptilo.detail_follow' => '+ Follow',
			'ptilo.detail_restore_image' => 'Restore artwork',
			'ptilo.detail_restore_panels' => 'Restore details',
			'ptilo.detail_toggle_panels' => 'Expand or collapse details',
			'ptilo.detail_comments' => 'Comments',
			'ptilo.detail_comments_empty' => 'No comments yet · Write the first comment',
			'ptilo.detail_bookmark_count' => ({required Object count}) => '${count} bookmarks',
			'ptilo.detail_view_count' => ({required Object count}) => '${count} views',
			'ptilo.detail_danmaku' => 'Comment overlay sources and filters',
			'ptilo.detail_ai_compare' => 'Compare AI enhancement',
			'ptilo.detail_reverse_search' => 'Reverse image search (SauceNAO / IQDB)',
			'ptilo.detail_close' => 'Close artwork details',
			'ptilo.current_appearance_saved' => 'Current appearance saved',
			'ptilo.current_appearance_save_failed' => 'Could not save appearance. Please try again.',
			'ptilo.save_current_appearance' => 'Save current appearance',
			'ptilo.a_plaintext_http_address_was_detected_credentials_could_leak_https_is_strongly_recommended' => 'A plaintext HTTP address was detected; credentials could leak. HTTPS is strongly recommended.',
			'ptilo.about_ptilo' => 'About Ptilo',
			'ptilo.account_saved_direct_kotlin_accountrepository' => 'Account saved (direct Kotlin AccountRepository)',
			'ptilo.activefiltercount_filters_on' => ({required Object ph1}) => '${ph1} filters on',
			'ptilo.adaptive' => 'Adaptive',
			'ptilo.adaptive_long_strip' => 'Adaptive long strip',
			'ptilo.add' => 'Add',
			'ptilo.add_mute' => 'Add mute',
			'ptilo.add_new_account_refresh_token_pkce_oauth' => 'Add new account (Refresh Token / PKCE OAuth)',
			'ptilo.add_to_bookmarks' => 'Add to bookmarks',
			'ptilo.add_to_local_keep' => 'Add to local Keep',
			'ptilo.add_to_watch_later' => 'Add to Watch Later',
			'ptilo.added_to_watch_later' => 'Added to Watch Later',
			'ptilo.adding_or_removing_muted_tags_syncs_to_the_kotlin_backend_and_all_feeds_in_real_time' => 'Adding or removing muted tags syncs to the Kotlin backend and all feeds in real time',
			'ptilo.ai_artwork_filter' => 'AI artwork filter',
			'ptilo.ai_only' => 'AI only',
			'ptilo.aligned_with_original_ptilocardssettingspane_overlay_bottom_bar_pure_image' => 'Aligned with original PtiloCardsSettingsPane (overlay / bottom bar / pure image)',
			'ptilo.aligned_with_the_original_ptilobrowsesettingspane_core_switches' => 'Aligned with the original PtiloBrowseSettingsPane core switches',
			'ptilo.all' => 'All',
			'ptilo.all_ages_only' => 'All-ages only',
			'ptilo.all_allcount' => ({required Object ph1}) => 'All ${ph1}',
			'ptilo.all_comments' => 'All comments',
			'ptilo.all_comments_total' => ({required Object ph1}) => 'All comments (${ph1})',
			'ptilo.allow_the_search_panel_to_open_as_a_bubble_workspace' => 'Allow the search panel to open as a bubble workspace',
			'ptilo.amoled_pure_black' => 'AMOLED Pure Black',
			'ptilo.amoled_pure_black_background' => 'AMOLED pure black background',
			'ptilo.android_kotlin_bridge_call_failed' => 'Android Kotlin bridge call failed',
			'ptilo.android_kotlin_bridge_request_timed_out_method' => ({required Object ph1}) => 'Android Kotlin bridge request timed out: ${ph1}',
			'ptilo.android_kotlin_bridge_returned_an_empty_response' => 'Android Kotlin bridge returned an empty response',
			'ptilo.app_api_custom_proxy_pxveapi_appapiproxy' => 'App API custom proxy (PxveAPI / appApiProxy)',
			'ptilo.appearance_details' => 'Appearance & Details',
			'ptilo.appearance_theme' => 'Appearance & Theme',
			'ptilo.apply' => 'Apply',
			'ptilo.apply_filters' => 'Apply filters',
			'ptilo.apply_template' => 'Apply template',
			'ptilo.arknights' => 'Arknights',
			'ptilo.art' => 'Art',
			'ptilo.art_artistname_artworks' => ({required Object ph1}) => '${ph1} artworks',
			'ptilo.art_artistname_swipe_down_to_switch_pull_deep_to_expand_phase_name' => ({required Object ph1, required Object ph2}) => '${ph1} · swipe down to switch / pull deep to expand (${ph2})',
			'ptilo.artist_homepage' => 'Artist homepage',
			'ptilo.artist_homepage_portfolio' => 'Artist homepage & portfolio',
			'ptilo.artist_workspace' => 'Artist Workspace',
			'ptilo.artist_workspace_bookmarks' => 'Public bookmarks',
			'ptilo.artist_workspace_info' => 'Profile',
			'ptilo.artist_workspace_count' => ({required Object label, required Object count}) => '${label} ${count}',
			'ptilo.artist_workspace_layout' => 'Switch artwork layout',
			'ptilo.artist_workspace_masonry' => 'Masonry',
			'ptilo.artist_workspace_select' => 'Select artworks',
			'ptilo.artist_workspace_finish_selection' => 'Exit selection',
			'ptilo.artist_workspace_download' => 'Download',
			'ptilo.artist_workspace_search' => 'Search this artist’s works',
			'ptilo.artist_workspace_follow' => 'Follow artist',
			'ptilo.artist_workspace_unfollow' => 'Unfollow artist',
			'ptilo.artist_workspace_float' => 'Toggle floating window',
			'ptilo.artist_workspace_empty' => 'No public content in this section',
			'ptilo.artist_workspace_error' => 'Could not load all artist content',
			'ptilo.artist_workspace_following' => 'Following',
			'ptilo.artist_workspace_bio' => 'Artist bio',
			'ptilo.artist_workspace_bio_expand' => 'Read full bio',
			'ptilo.artist_workspace_bio_collapse' => 'Collapse bio',
			'ptilo.artist_workspace_basics' => 'Basic information',
			'ptilo.artist_workspace_posts' => 'Posts',
			'ptilo.artist_workspace_links' => 'Links',
			'ptilo.artist_workspace_announcements' => 'Announcements',
			'ptilo.artist_workspace_account' => 'Account',
			'ptilo.artist_workspace_region' => 'Region',
			'ptilo.artist_workspace_website' => 'Website',
			'ptilo.artist_workspace_mute' => 'Mute works by this artist',
			'ptilo.artist_workspace_mute_description' => 'Hide their works from feeds and search results',
			'ptilo.artwork_api_probe' => 'Artwork API probe',
			'ptilo.artwork_api_probe_illustid' => ({required Object ph1}) => 'Artwork API probe · #${ph1}',
			'ptilo.artwork_comment_danmaku_sources_spam_filter' => 'Artwork comment danmaku sources & spam filter',
			'ptilo.artwork_detail_expansion_expressive_motion' => 'Artwork detail expansion & Expressive motion',
			'ptilo.artwork_detail_response_fetched_successfully' => 'Artwork detail response fetched successfully',
			'ptilo.artwork_id_optional_sign_in_required' => 'Artwork ID (optional; sign-in required)',
			'ptilo.artworks_loaded' => 'Artworks loaded',
			'ptilo.artworks_per_batch' => 'Artworks per batch',
			'ptilo.assets_behavior_distribution' => 'Assets & behavior distribution',
			'ptilo.authorization_code_exchange_failed_err' => ({required Object ph1}) => 'Authorization code exchange failed: ${ph1}',
			'ptilo.authorname_chapters_length_chapters' => ({required Object ph1, required Object ph2}) => '${ph1} · ${ph2} chapters',
			'ptilo.auto_advance_to_the_next_batch_after_the_current_one_completes' => 'Auto-advance to the next batch after the current one completes',
			'ptilo.auto_carousel_notifications_quick_components' => 'Auto-carousel notifications & quick components',
			'ptilo.auto_follow_workspace' => 'Auto-follow workspace',
			'ptilo.auto_next_batch_after_completion' => 'Auto next batch after completion',
			'ptilo.auto_retry_when_image_loading_stalls' => 'Auto-retry when image loading stalls',
			'ptilo.autotext_following_feed_unread_backlog_cleanup' => ({required Object ph1}) => '${ph1} · following feed & unread backlog cleanup',
			'ptilo.back' => 'Back',
			'ptilo.back_one_level' => 'Back one level',
			'ptilo.back_one_level_2' => 'Back one level',
			'ptilo.back_to_category' => 'Back to category',
			'ptilo.back_to_network_settings' => 'Back to network settings',
			'ptilo.back_to_previous_batch' => 'Back to previous batch',
			'ptilo.back_to_top' => 'Back to top',
			'ptilo.backend_responded_successfully' => 'Backend responded successfully',
			'ptilo.batch_controller_batchindex_controller_batchhistorycount' => ({required Object ph1, required Object ph2}) => 'Batch ${ph1}/${ph2}',
			'ptilo.batch_novel_merge_studio' => 'Batch Novel Merge Studio',
			'ptilo.batch_novel_merge_studio_ordered_length_works' => ({required Object ph1}) => 'Batch novel merge studio (${ph1} works)',
			'ptilo.batchsize_images' => ({required Object ph1}) => '${ph1} images',
			'ptilo.bento_detail_center_carousel_danmaku_zero_outer_scroll_solving' => 'Bento detail (center carousel + danmaku + zero outer-scroll solving)',
			'ptilo.body_font_size' => 'Body font size',
			'ptilo.bookmark' => 'Bookmark',
			'ptilo.bookmark_artworks_privately_by_default' => 'Bookmark artworks privately by default',
			'ptilo.bookmark_back_to_top_v_watch_later_back_test_record' => '○ Bookmark · > Back to top · V Watch Later · ← Back · test & record',
			'ptilo.bookmark_this_artwork' => 'Bookmark this artwork',
			'ptilo.bookmarked' => 'Bookmarked',
			'ptilo.bookmarked_art_bookmarkcount_art_pagecount_images' => ({required Object ph1, required Object ph2}) => 'Bookmarked ${ph1} · ${ph2} images',
			'ptilo.bookmarked_controller_bookmarkedids_length_watch_later_controller_watchlateritems_length' => ({required Object ph1, required Object ph2}) => 'Bookmarked ${ph1} · Watch Later ${ph2}',
			'ptilo.bookmarks_bookmarks_length' => ({required Object ph1}) => 'Bookmarks ${ph1}',
			'ptilo.bookmarks_controller_activebookmarklist_length' => ({required Object ph1}) => 'Bookmarks ${ph1}',
			'ptilo.bookmarks_footprints' => 'Bookmarks & Footprints',
			'ptilo.bookmarks_local_keep_watch_later_muted' => 'Bookmarks · Local Keep · Watch Later · Muted',
			'ptilo.bookmarks_mutes' => 'Bookmarks & Mutes',
			'ptilo.bookmarks_watch_later_browse_history' => 'Bookmarks · Watch Later · Browse History',
			'ptilo.bound_controller_gesturebindings_length' => ({required Object ph1}) => 'Bound: ${ph1}',
			'ptilo.branch' => 'Branch',
			'ptilo.bridge_rpc_diagnostic_output' => 'Bridge RPC diagnostic output',
			'ptilo.browse_behavior_tag_preferences_and_engine_status' => 'Browse behavior, tag preferences and engine status',
			'ptilo.browse_filter' => 'Browse filter',
			'ptilo.browse_history' => 'Browse History',
			'ptilo.browse_history_c_browsehistory_length' => ({required Object ph1}) => 'Browse history (${ph1})',
			'ptilo.browse_history_c_browsehistory_length_2' => ({required Object ph1}) => 'Browse history: ${ph1}',
			'ptilo.browsing_the_public_tour_feed' => 'Browsing the public tour feed',
			'ptilo.bubble_workspace_current_displaytitle_keep_alive_running_back_stack_depth_c_bubbles_focusstack_length' => ({required Object ph1, required Object ph2}) => 'Bubble workspace "${ph1}" keep-alive running · back stack depth: ${ph2}',
			'ptilo.bubble_workspace_current_displaytitle_keep_alive_running_tapping_a_novel_entry_fetches_the_full_text_via_the_pure_kotlin_backend' => ({required Object ph1}) => 'Bubble workspace "${ph1}" keep-alive running · tapping a novel entry fetches the full text via the pure Kotlin backend.',
			'ptilo.bypass_app_and_system_proxies' => 'Bypass app and system proxies',
			'ptilo.bypass_direct_via_custom_doh_sni_reusing_the_pixez_flutter_scheme' => 'Bypass direct via custom DoH + SNI, reusing the PixEz-Flutter scheme.',
			'ptilo.call_failed' => 'Call failed',
			'ptilo.cancel' => 'Cancel',
			'ptilo.cancel_keep' => 'Cancel Keep',
			'ptilo.candidate_direct_ip_pool' => 'Candidate direct IP pool',
			'ptilo.card_info_overlay_multi_image_carousel' => 'Card info overlay & multi-image carousel',
			'ptilo.card_ratio' => 'Card ratio',
			'ptilo.card_stack' => 'Card Stack',
			'ptilo.card_stack_feel_live_test_area' => 'Card-stack feel live test area',
			'ptilo.card_stack_review' => 'Card Stack Review',
			'ptilo.card_stack_spatial_review_engine_stackreviewengine' => 'Card-stack spatial review engine (StackReviewEngine)',
			'ptilo.card_switch_threshold' => 'Card switch threshold',
			'ptilo.carousel_interval' => 'Carousel interval',
			'ptilo.carousel_pulseinterval_s' => ({required Object ph1}) => 'Carousel · ${ph1}s',
			'ptilo.catch_up_on_followed_artist_updates_and_historical_bookmarks' => 'Catch up on followed-artist updates and historical bookmarks',
			'ptilo.category_routing_save_enabled' => 'Category routing save enabled',
			'ptilo.chapter_i_1_item_title_item_authorname' => ({required Object ph1, required Object ph2, required Object ph3}) => '=== Chapter ${ph1}: ${ph2} (${ph3}) ===',
			'ptilo.chinese' => 'Chinese',
			'ptilo.choose_webdav_or_your_own_github_repo_data_never_passes_through_a_third_party' => 'Choose WebDAV or your own GitHub repo; data never passes through a third party',
			'ptilo.clear_search_text' => 'Clear search text',
			'ptilo.clear_settings_search' => 'Clear settings search',
			'ptilo.click_any_card_to_focus_and_return_to_the_stack' => 'Click any card to focus and return to the stack',
			'ptilo.click_export_json_to_view_or_paste_a_config_json_and_click_import_restore' => 'Click "Export JSON" to view, or paste a config JSON and click "Import & Restore"',
			'ptilo.clipboard_json' => 'Clipboard JSON',
			'ptilo.close' => 'Close',
			'ptilo.close_this_bubble' => 'Close this bubble',
			'ptilo.closed' => 'Closed',
			'ptilo.cloud_bookmark' => 'Cloud Bookmark',
			'ptilo.cloud_bookmarks_bookmarked_length' => ({required Object ph1}) => 'Cloud bookmarks (${ph1})',
			'ptilo.cloud_sync' => 'Cloud Sync',
			'ptilo.cloud_sync_overwrote_local_title' => 'Cloud sync overwrote local settings',
			'ptilo.cloud_sync_overwrote_local_detail' => ({required Object ph1, required Object ph2}) => '${ph1} and ${ph2} item(s) were replaced by cloud values (conflict policy: prefer cloud)',
			'ptilo.notify_merged_suffix' => ({required Object ph1}) => ' (+${ph1} similar)',
			'ptilo.cloud_sync_failed_e' => ({required Object ph1}) => 'Cloud sync failed: ${ph1}',
			'ptilo.cloud_sync_is_not_enabled_choose_webdav_jianguoyun_nextcloud_alist_compatible_or_a_github_private_repo_above' => 'Cloud sync is not enabled. Choose WebDAV (Jianguoyun / Nextcloud / Alist compatible) or a GitHub private repo above.',
			'ptilo.collapse_all_widget_fields_length_fields' => ({required Object ph1}) => 'Collapse all ${ph1} fields',
			'ptilo.collapse_raw_logs' => 'Collapse raw logs',
			'ptilo.collapse_stack' => 'Collapse stack',
			'ptilo.column_density' => 'Column density:',
			'ptilo.comfortable' => 'Comfortable',
			'ptilo.comments_comments_length_localcomments_length' => ({required Object ph1}) => 'Comments (${ph1})',
			'ptilo.compact' => 'Compact',
			'ptilo.compact_icon_mode' => 'Compact icon mode',
			'ptilo.compact_icons' => 'Compact icons',
			'ptilo.completed_reports_length_direct_backend_probes' => ({required Object ph1}) => 'Completed ${ph1} direct & backend probes',
			'ptilo.concurrent_threads' => ({required Object ph1}) => '${ph1} threads',
			'ptilo.concurrent_threads_animated_format_category_routing' => 'Concurrent threads, animated format & category routing',
			'ptilo.concurrent_threads_ugoirafmt' => ({required Object ph1, required Object ph2}) => '${ph1} threads · ${ph2}',
			'ptilo.config_json_copied_to_clipboard' => 'Config JSON copied to clipboard',
			'ptilo.conflict_merge_strategy' => 'Conflict merge strategy',
			'ptilo.connection_direct' => 'Connection & Direct',
			'ptilo.connection_method' => 'Connection method',
			'ptilo.connection_storage_system' => 'Connection, storage & system',
			'ptilo.connection_test_failed_e' => ({required Object ph1}) => 'Connection test failed: ${ph1}',
			'ptilo.connectivity_dns_tls_diagnostics' => 'Connectivity, DNS & TLS diagnostics',
			'ptilo.control_detail_page_scrolling_danmaku_sources_and_shaft_spam_interception' => 'Control detail-page scrolling danmaku sources and Shaft spam interception',
			'ptilo.control_search_quick_review_and_other_special_panels_opening_as_single_instance_floating_bubbles' => 'Control search, quick review and other special panels opening as single-instance floating bubbles',
			'ptilo.controller_mutedtags_length_mutes' => ({required Object ph1}) => '${ph1} mutes',
			'ptilo.controller_spotlightarticles_length_featured_illustration_specials' => ({required Object ph1}) => '${ph1} featured illustration specials',
			'ptilo.copied_e_1_search_link' => ({required Object ph1}) => 'Copied ${ph1} search link',
			'ptilo.copy' => 'Copy',
			'ptilo.copy_logs' => 'Copy logs',
			'ptilo.copy_search_link' => 'Copy search link',
			'ptilo.copy_sign_in_link' => 'Copy sign-in link',
			'ptilo.corner_radius_cornerdp_dp_controller_cardaspectmode_label' => ({required Object ph1, required Object ph2}) => 'Corner radius ${ph1}dp · ${ph2}',
			'ptilo.create_default_private_repo' => 'Create default private repo',
			'ptilo.create_tag_pool' => 'Create tag pool',
			'ptilo.creating_default_private_repo' => 'Creating default private repo...',
			'ptilo.credentials_are_stored_only_in_local_restricted_storage_and_never_exported_with_config_jianguoyun_enables_manifest_fingerprint_protection_automatically' => 'Credentials are stored only in local restricted storage and never exported with config; Jianguoyun enables manifest fingerprint protection automatically.',
			'ptilo.credits_open_source_license' => 'Credits & open-source license',
			'ptilo.critically_damped_spring_dampingratio_1_0_and_dual_threshold_expand_tuning' => 'Critically damped spring (dampingRatio ≥ 1.0) and dual-threshold expand tuning',
			'ptilo.cross_site_sources_pixiv_prisma_c_enabledexternalsources_length_sites_inherited' => ({required Object ph1}) => 'Cross-site sources (Pixiv + Prisma, ${ph1} sites inherited)',
			'ptilo.curator_picks_monthly_high_quality_selection_monthlyworks_length' => ({required Object ph1}) => 'Curator picks · monthly high-quality selection · ${ph1}',
			'ptilo.current' => 'Current',
			'ptilo.current_dark' => 'Current: dark',
			'ptilo.current_light' => 'Current: light',
			'ptilo.current_widget_currentbinding' => ({required Object ph1}) => 'Current: ${ph1}',
			'ptilo.currently_active' => 'Currently active',
			'ptilo.currently_in_protocol_loopback_mode_offline_test_no_daemon' => 'Currently in protocol loopback mode (offline test / no daemon)',
			'ptilo.custom_image_reverse_proxy_prefix_customimagehost' => 'Custom image reverse-proxy prefix (customImageHost)',
			'ptilo.custom_path_templates_with_one_click_rollback_to_the_previous_template' => 'Custom path templates with one-click rollback to the previous template',
			'ptilo.custom_reverse_proxy' => 'Custom reverse proxy',
			'ptilo.danbooru_gelbooru_moebooru_e621_independent_proxies_blacklists' => 'Danbooru / Gelbooru / Moebooru / e621 · independent proxies & blacklists',
			'ptilo.danmaku_sources_filter_controls' => 'Danmaku sources & filter controls',
			'ptilo.danmaku_src_label' => ({required Object ph1}) => 'Danmaku · ${ph1}',
			'ptilo.danmaku_switch' => 'Danmaku switch',
			'ptilo.dark' => 'Dark',
			'ptilo.dark_mode' => 'Dark mode',
			'ptilo.data_center' => 'Data Center',
			'ptilo.data_statistics_performance_monitoring_center' => 'Data statistics & performance monitoring center',
			'ptilo.decrease_font_size' => 'Decrease font size',
			'ptilo.decrease_font_size_2' => 'Decrease font size',
			'ptilo.derived_from_the_kotlin_domain_model_every_change_is_written_back_to_the_kotlin_backend_in_real_time' => 'Derived from the Kotlin domain model; every change is written back to the Kotlin backend in real time',
			'ptilo.desktop_sidebar_middle_notifications_mobile_top_bar_micro_capsules_and_auto_carousel_rhythm' => 'Desktop sidebar middle notifications, mobile top-bar micro-capsules and auto-carousel rhythm',
			'ptilo.desktop_sidebar_middle_notifications_mobile_top_bar_micro_capsules_and_button_stacks' => 'Desktop sidebar middle notifications · mobile top-bar micro-capsules and button stacks',
			'ptilo.desktop_tablet_three_form_sidebar_adr_0009' => 'Desktop/tablet three-form sidebar (ADR-0009)',
			'ptilo.detaillabel_shape_motion' => ({required Object ph1}) => '${ph1} · shape motion',
			'ptilo.detected_a_webdav_account_configured_for_sharedwebdav_sourcedisplayname' => ({required Object ph1}) => 'Detected a WebDAV account configured for ${ph1}',
			'ptilo.diagnostic_call_failed_e' => ({required Object ph1}) => 'Diagnostic call failed: ${ph1}',
			'ptilo.dialect_translation_c_activetranslatedquery_requestpreview' => ({required Object ph1}) => 'Dialect translation: ${ph1}',
			'ptilo.direct' => 'Direct',
			'ptilo.direct_doh_timeout' => 'Direct, DoH & timeout',
			'ptilo.direct_effectivedirect_on_off' => ({required Object ph1}) => 'Direct ${ph1}',
			'ptilo.direct_fallback_only_for_official_pixiv_domains_custom_proxies_unaffected' => 'Direct fallback only for official Pixiv domains; custom proxies unaffected',
			'ptilo.direct_is_off_using_standard_https' => 'Direct is off; using standard HTTPS.',
			'ptilo.direct_is_on_available_transport_is_chosen_per_request' => 'Direct is on; available transport is chosen per request.',
			'ptilo.direct_mode_autofuckchina' => 'Direct mode (autoFuckChina)',
			'ptilo.direct_no_proxy' => 'Direct (no proxy)',
			'ptilo.direct_off' => 'Direct off',
			'ptilo.direct_route_solving' => 'Direct route solving',
			'ptilo.directory_naming_templates_ugoira' => 'Directory, naming templates & ugoira',
			'ptilo.dns_pollution_quic_tls_cdn_nodes_image_download_artwork_api' => 'DNS pollution, QUIC/TLS, CDN nodes, image download & artwork API',
			'ptilo.dock_left' => 'Dock Left',
			'ptilo.dock_navigation' => 'Dock & Navigation',
			'ptilo.dock_navigation_bar_customization' => 'Dock & navigation bar customization',
			'ptilo.dock_right' => 'Dock Right',
			'ptilo.dome_expand' => 'Dome Expand',
			'ptilo.done' => 'Done',
			'ptilo.done_completed' => ({required Object ph1}) => 'Done ${ph1}',
			'ptilo.done_completed_active_active_failed_failed' => ({required Object ph1, required Object ph2, required Object ph3}) => 'Done ${ph1} · active ${ph2} · failed ${ph3}',
			'ptilo.download_center_reversible_template_migration' => 'Download center · reversible template migration',
			'ptilo.download_config' => 'Download Config',
			'ptilo.download_original' => 'Download Original',
			'ptilo.download_queue' => 'Download queue',
			'ptilo.downloading_active' => ({required Object ph1}) => 'Downloading ${ph1}',
			'ptilo.downloadpathplanner_naming_templates_reversible_migration' => 'DownloadPathPlanner naming templates & reversible migration',
			'ptilo.downloadpathplanner_path_template' => 'DownloadPathPlanner path template',
			'ptilo.downloads_controller_downloadtasks_length' => ({required Object ph1}) => 'Downloads ${ph1}',
			'ptilo.drag_up_down_to_test_stack_physics_last_target_lasttarget_name' => ({required Object ph1}) => 'Drag up/down to test stack physics (last target: ${ph1})',
			'ptilo.dragging' => 'Dragging',
			'ptilo.draw_a_trajectory_or_press_a_shortcut_key' => 'Draw a trajectory or press a shortcut key...',
			'ptilo.e_g_i_pixiv_re' => 'e.g. i.pixiv.re',
			'ptilo.edit_source_site_sitename' => ({required Object ph1}) => 'Edit source site · ${ph1}',
			'ptilo.edit_widgets' => 'Edit Widgets',
			'ptilo.enable_automatic_background_sync' => 'Enable automatic background sync',
			'ptilo.enable_card_stack_spatial_review_mode' => 'Enable card-stack spatial review mode',
			'ptilo.enable_doh_secure_dns_resolution_usesecuredns' => 'Enable DoH secure DNS resolution (useSecureDns)',
			'ptilo.bypass_system_proxy_bypasssystemproxy' => 'Bypass system proxy for direct connections (bypassSystemProxy)',
			'ptilo.bypass_system_proxy_desc' => 'When on, ECH / No-SNI direct connections skip system and environment proxies to avoid TUN fake IPs; when off, traffic tunnels through the system proxy, which resolves hostnames',
			'ptilo.enable_global_single_stroke_gesture_command' => 'Enable global single-stroke gesture command',
			'ptilo.enable_lightweight_on_device_translation' => 'Enable lightweight on-device translation',
			'ptilo.enable_predictive_back_gesture_predictive_back' => 'Enable predictive back gesture (Predictive Back)',
			'ptilo.enable_pulse_hub' => 'Enable Pulse Hub',
			'ptilo.enable_pure_black_base_surfaces_in_dark_mode' => 'Enable pure black base surfaces in dark mode',
			'ptilo.enable_shaft_spam_comment_filter' => 'Enable Shaft spam comment filter',
			'ptilo.enable_shaft_spam_non_text_comment_filter' => 'Enable Shaft spam & non-text comment filter',
			'ptilo.enabled' => 'Enabled',
			'ptilo.enabled_2' => 'Enabled',
			'ptilo.enabledboorucount_sites_enabled_independent_proxy_direct' => ({required Object ph1}) => '${ph1} sites enabled · independent proxy/direct',
			'ptilo.enabledexternalcount_sites_enabled' => ({required Object ph1}) => '${ph1} sites enabled',
			'ptilo.end_batch' => 'End batch',
			'ptilo.end_the_current_batch' => 'End the current batch?',
			'ptilo.engine' => 'Engine',
			'ptilo.enter_a_positive_integer_id' => 'Enter a positive integer ID',
			'ptilo.enter_a_seed_tag_e_g_ptilopsis_arknights' => 'Enter a seed tag (e.g. ptilopsis_(arknights))',
			'ptilo.enter_tags_to_mute_auto_synced_to_the_kotlin_backend' => 'Enter tags to mute (auto-synced to the Kotlin backend)',
			'ptilo.enter_the_tag_name_to_mute' => 'Enter the tag name to mute',
			'ptilo.entry_mode_label' => ({required Object ph1}) => 'Entry: ${ph1}',
			'ptilo.expand_all_widget_fields_length_fields' => ({required Object ph1}) => 'Expand all ${ph1} fields',
			'ptilo.expand_desktop_sidebar_text_labels' => 'Expand desktop sidebar text labels',
			'ptilo.expand_full_page' => 'Expand full page',
			'ptilo.expand_raw_logs' => 'Expand raw logs',
			'ptilo.expand_space' => 'Expand space',
			'ptilo.export_data_zip' => 'Export data (ZIP)',
			'ptilo.export_failed_e' => ({required Object ph1}) => 'Export failed: ${ph1}',
			'ptilo.export_followed_artist_list' => 'Export followed-artist list',
			'ptilo.export_json' => 'Export JSON',
			'ptilo.export_only_the_me_discover_data_center_recommended_artists_arrangement_json' => 'Export only the Me / Discover / Data Center / Recommended Artists arrangement (JSON)',
			'ptilo.export_widget_layout_only' => 'Export widget layout only',
			'ptilo.exporting_widget_layout_json' => 'Exporting widget layout JSON...',
			'ptilo.extract_and_restore_the_arrangement_from_a_standalone_widget_json_or_a_full_ptilo_settings_json' => 'Extract and restore the arrangement from a standalone widget JSON or a full Ptilo settings JSON',
			'ptilo.extracting_and_restoring_widget_layout_from_json' => 'Extracting and restoring widget layout from JSON...',
			'ptilo.failed' => 'Failed',
			'ptilo.failed_failed' => ({required Object ph1}) => 'Failed ${ph1}',
			'ptilo.failed_to_reuse_the_creds_sourcedisplayname_webdav_account_e' => ({required Object ph1, required Object ph2}) => 'Failed to reuse the ${ph1} WebDAV account: ${ph2}',
			'ptilo.favorite_tags_controller_favoritetags_length' => ({required Object ph1}) => 'Favorite tags (${ph1})',
			'ptilo.featured_comments_widget_comments_length' => ({required Object ph1}) => 'Featured comments (${ph1})',
			'ptilo.feed' => 'Feed',
			'ptilo.file_does_not_exist' => 'File does not exist',
			'ptilo.filter_ai_generated_artworks_in_place' => 'Filter AI-generated artworks in place',
			'ptilo.filter_field_name_or_type' => 'Filter field name or type...',
			'ptilo.finish_layout' => 'Finish layout',
			'ptilo.finish_recording' => 'Finish recording',
			'ptilo.finish_sign_in' => 'Finish sign-in',
			'ptilo.floating_center' => 'Floating Center',
			'ptilo.floating_center_by_default_on_mobile_desktop_supports_docked_sidebar_and_bento_wingspan' => 'Floating center by default on mobile; desktop supports docked sidebar and Bento wingspan',
			'ptilo.flow_layout_card_ratio' => 'Flow layout & card ratio',
			'ptilo.follow_more_creators_to_receive_their_latest_illustration_and_novel_updates_here' => 'Follow more creators to receive their latest illustration and novel updates here',
			'ptilo.follow_system' => 'Follow system',
			'ptilo.follow_system_colors_in_theme_settings' => 'Follow system colors in theme settings',
			'ptilo.follow_system_proxy' => 'Follow system proxy',
			'ptilo.followed_artist_list_copied_to_clipboard' => 'Followed-artist list copied to clipboard',
			'ptilo.followed_artist_management_filtered_length' => ({required Object ph1}) => 'Followed artist management (${ph1})',
			'ptilo.followed_artists' => 'Followed Artists',
			'ptilo.following' => 'Following',
			'ptilo.following_feed' => 'Following Feed',
			'ptilo.following_feed_loaded_controller_activefollowinglist_length' => ({required Object ph1}) => 'Following feed loaded: ${ph1}',
			'ptilo.follows_the_pixez_flutter_adr_0010_routing_policy' => 'Follows the PixEz-Flutter / ADR-0010 routing policy',
			'ptilo.fontsize_sp_grid_wheel' => ({required Object ph1}) => '${ph1}sp · grid & wheel',
			'ptilo.footprint_history_bookmarks_bookmarked_filter' => 'Footprint history, bookmarks & bookmarked filter',
			'ptilo.footprints_bookmarks' => 'Footprints & Bookmarks',
			'ptilo.for_artwork_titles_artist_names_tags_and_comments_supports_direct_replacement_or_bilingual_comparison' => 'For artwork titles, artist names, tags and comments; supports direct replacement or bilingual comparison',
			'ptilo.force_hide' => 'Force hide',
			'ptilo.force_show' => 'Force show',
			'ptilo.frame_cards' => 'Frame & Cards',
			'ptilo.full_config_exported_from_the_kotlin_backend_raw_length_chars' => ({required Object ph1}) => 'Full config exported from the Kotlin backend (${ph1} chars)',
			'ptilo.full_path_of_the_zip_backup_file' => 'Full path of the ZIP backup file',
			'ptilo.fushi_grouped_sidebar_dual_floating_islands_classic_left_rail_switchable_live' => 'Fushi grouped sidebar / dual floating islands / classic left rail, switchable live',
			'ptilo.fuyun_jian_artbook' => 'Fuyun-jian artbook',
			'ptilo.generate_pkce_oauth_sign_in_link' => 'Generate PKCE OAuth sign-in link',
			'ptilo.gesture_commands' => 'Gesture Commands',
			'ptilo.girls' => 'Girls',
			'ptilo.girls_2' => '#Girls',
			'ptilo.github_asset_accelerator_prefix_githubproxy' => 'GitHub asset accelerator prefix (githubProxy)',
			'ptilo.github_personal_access_token_repo_scope_required' => 'GitHub Personal Access Token (repo scope required)',
			'ptilo.github_personal_access_token_saved_leave_blank_to_keep' => 'GitHub Personal Access Token (saved; leave blank to keep)',
			'ptilo.github_repository' => 'GitHub repository',
			'ptilo.grid' => 'Grid',
			'ptilo.guest' => 'Guest',
			'ptilo.hand_off_to_fushi_novel_reader' => 'Hand off to Fushi novel reader',
			'ptilo.hand_off_to_the_rossi_reader_for_lossless_full_screen_viewing' => 'Hand off to the Rossi reader for lossless full-screen viewing',
			'ptilo.handed_off_to_res_handledbymoduleid_novel_reader_opened_title' => ({required Object ph1, required Object ph2}) => 'Handed off to ${ph1} novel reader; opened "${ph2}"',
			'ptilo.handed_off_to_res_handledbymoduleid_reader_opened_art_title_page_page_1_losslessly' => ({required Object ph1, required Object ph2, required Object ph3}) => 'Handed off to ${ph1} reader; opened "${ph2}" page ${ph3} losslessly',
			'ptilo.hide_ai' => 'Hide AI',
			'ptilo.hide_bookmarked' => 'Hide bookmarked',
			'ptilo.hide_bookmarked_artworks' => 'Hide bookmarked artworks',
			'ptilo.hide_bookmarked_artworks_in_rankings' => 'Hide bookmarked artworks in rankings',
			'ptilo.hide_bookmarked_artworks_in_the_recommendation_feed' => 'Hide bookmarked artworks in the recommendation feed',
			'ptilo.hide_channel' => 'Hide channel',
			'ptilo.high_contrast' => 'High contrast',
			'ptilo.history' => 'History',
			'ptilo.history_history_length' => ({required Object ph1}) => 'History ${ph1}',
			'ptilo.homepage' => 'Homepage',
			'ptilo.horizontal_carousel_inside_multi_artwork_cards_espresso_carousel' => 'Horizontal carousel inside multi-artwork cards (Espresso Carousel)',
			'ptilo.hot_tags' => 'Hot tags',
			'ptilo.hottest_now' => 'Hottest now',
			'ptilo.http_proxy' => 'HTTP proxy',
			'ptilo.illustration_card' => 'Illustration card',
			'ptilo.illustration_cards_frame_customization' => 'Illustration cards & frame customization',
			'ptilo.illustrations' => 'Illustrations',
			'ptilo.illustrations_manga' => 'Illustrations & Manga',
			'ptilo.illustrations_manga_illustcount' => ({required Object ph1}) => 'Illustrations & Manga ${ph1}',
			'ptilo.illustrations_profile_totalillusts_manga_profile_totalmanga_novels_profile_totalnovels_follows_profile_totalfollowusers' => ({required Object ph1, required Object ph2, required Object ph3, required Object ph4}) => 'Illustrations ${ph1} · Manga ${ph2} · Novels ${ph3} · Follows ${ph4}',
			'ptilo.image_host_mirror' => 'Image Host Mirror',
			'ptilo.image_host_system' => 'Image Host & System',
			'ptilo.image_read_timeout' => 'Image read timeout',
			'ptilo.image_recognition_rules' => 'Image recognition & rules',
			'ptilo.image_requests_do_not_support_quic' => 'Image requests do not support QUIC.',
			'ptilo.image_source_imagehostdisplayname_effectiveimagehost' => ({required Object ph1}) => 'Image source · ${ph1}',
			'ptilo.impasto' => 'Impasto',
			'ptilo.import_data_zip' => 'Import data (ZIP)',
			'ptilo.import_from_local_json_file' => 'Import from local JSON file',
			'ptilo.import_restore' => 'Import & Restore',
			'ptilo.imported_from_sourcelabel_and_written_back_to_the_kotlin_backend_accountnote' => ({required Object ph1, required Object ph2}) => 'Imported from ${ph1} and written back to the Kotlin backend${ph2}',
			'ptilo.importing_sourcelabel' => ({required Object ph1}) => 'Importing ${ph1}…',
			'ptilo.importing_the_webdav_account_for_creds_sourcedisplayname' => ({required Object ph1}) => 'Importing the WebDAV account for ${ph1}…',
			'ptilo.include_downloaded_artwork_files' => 'Include downloaded artwork files',
			'ptilo.include_the_current_pixiv_account' => 'Include the current Pixiv account',
			'ptilo.include_the_me_discover_data_center_recommended_artists_widget_arrangement_on_sync_and_export' => 'Include the Me / Discover / Data Center / Recommended Artists widget arrangement on sync and export',
			'ptilo.include_widget_layout' => 'Include widget layout',
			'ptilo.increase_font_size' => 'Increase font size',
			'ptilo.increase_font_size_2' => 'Increase font size',
			'ptilo.info_presentation' => 'Info presentation',
			'ptilo.interface_language_language' => 'Interface language (Language)',
			'ptilo.intervalminutes_min' => ({required Object ph1}) => '${ph1} min',
			'ptilo.isolation_compatibility_image_channel_allows_no_sni_tls_risky' => 'Isolation compatibility: image channel allows No-SNI TLS (risky)',
			'ptilo.items_length_matches' => ({required Object ph1}) => '${ph1} matches',
			'ptilo.japanese' => 'Japanese',
			'ptilo.json_clipboard_interop_ptilo_shaft_compatible' => 'JSON clipboard interop (Ptilo / Shaft compatible)',
			'ptilo.json_file_import_failed_e' => ({required Object ph1}) => 'JSON file import failed: ${ph1}',
			'ptilo.json_interop' => 'JSON interop',
			'ptilo.just_now' => 'Just now',
			'ptilo.keep' => 'Keep',
			'ptilo.keep_controller_keptids_length_history_controller_browsehistory_length' => ({required Object ph1, required Object ph2}) => 'Keep ${ph1} · history ${ph2}',
			'ptilo.kept' => 'Kept',
			'ptilo.kotlin_backend_link_diagnostics_system_diagnostics' => 'Kotlin backend link diagnostics (system.diagnostics)',
			'ptilo.kotlin_daemon' => 'Kotlin daemon',
			_ => null,
		} ?? switch (path) {
			'ptilo.kotlin_realtime_engine' => 'Kotlin realtime engine',
			'ptilo.landscape' => 'Landscape',
			'ptilo.landscape_2' => '#Landscape',
			'ptilo.last_card_release_to_rebound' => 'Last card · release to rebound',
			'ptilo.last_sync_formattimestamp_lasttimestamp_lastsummary' => ({required Object ph1, required Object ph2}) => 'Last sync: ${ph1} · ${ph2}',
			'ptilo.later_watchlater_length' => ({required Object ph1}) => 'Later ${ph1}',
			'ptilo.latest_artworks' => 'Latest artworks',
			'ptilo.left' => 'Left',
			'ptilo.light' => 'Light',
			'ptilo.light_dark_mode_theme_palette_presets' => 'Light/dark mode & theme palette presets',
			'ptilo.livetags_isnotempty_livetags_length_fallbackhottags_length_featured_hot_tags' => ({required Object ph1}) => '${ph1} featured hot tags',
			'ptilo.load_more_illustrations' => 'Load more illustrations',
			'ptilo.load_more_ranking_artworks' => 'Load more ranking artworks',
			'ptilo.load_more_recommended_artworks' => 'Load more recommended artworks',
			'ptilo.loading' => 'Loading...',
			'ptilo.loading_more' => 'Loading more...',
			'ptilo.local_accounts_c_accounts_length_backend_c_client_transport_transportname' => ({required Object ph1, required Object ph2}) => 'Local accounts: ${ph1} · backend: ${ph2}',
			'ptilo.local_json_file' => 'Local JSON file',
			'ptilo.local_keep' => 'Local Keep',
			'ptilo.local_keep_2' => 'Local Keep',
			'ptilo.local_keep_c_keptids_length' => ({required Object ph1}) => 'Local Keep (${ph1})',
			'ptilo.local_keep_is_fully_independent_of_pixiv_bookmarks_and_watch_later_has_no_rating_field_and_is_persisted_by_pure_kotlin' => 'Local Keep is fully independent of Pixiv bookmarks and Watch Later, has no rating field, and is persisted by pure Kotlin',
			'ptilo.logs_copied' => 'Logs copied',
			'ptilo.loose' => 'Loose',
			'ptilo.lossless_secondary_filter_only_filters_current_results_collection_presets_unchanged' => 'Lossless secondary filter (only filters current results; collection presets unchanged)',
			'ptilo.m3e_morph' => 'M3E Morph',
			'ptilo.manga' => 'Manga',
			'ptilo.manual_batch_switch' => 'Manual batch switch',
			'ptilo.max_concurrent_downloads' => 'Max concurrent downloads',
			'ptilo.mcp_gesture_templates' => 'MCP / gesture templates',
			'ptilo.md3e_shape_morphing_motion' => 'MD3E shape morphing motion',
			'ptilo.md5_dedupe' => 'MD5 dedupe',
			'ptilo.me_multi_account_cloud_sync' => 'Me · multi-account & cloud sync',
			'ptilo.medium_contrast' => 'Medium contrast',
			'ptilo.merge_and_copy' => 'Merge and copy',
			'ptilo.most_bookmarked_this_month' => 'Most bookmarked this month',
			'ptilo.move_back' => 'Move back',
			'ptilo.move_forward' => 'Move forward',
			'ptilo.multi_card_expand_view_remaining_length_left' => ({required Object ph1}) => 'Multi-card expand view · ${ph1} left',
			'ptilo.multi_image_manga_reader_engine_independent_fallback' => 'Multi-image & manga reader engine (independent fallback)',
			'ptilo.multi_image_thumbnail_bar_customization' => 'Multi-image thumbnail bar customization',
			'ptilo.multi_source_booru' => 'Multi-source & Booru',
			'ptilo.multi_source_site_accounts_independent_network_config' => 'Multi-source site accounts & independent network config',
			'ptilo.mute_management_c_mutedtags_length' => ({required Object ph1}) => 'Mute management (${ph1})',
			'ptilo.muted_tag' => ({required Object ph1}) => 'Muted #${ph1}',
			'ptilo.muted_tags_controller_mutedtags_length' => ({required Object ph1}) => 'Muted tags (${ph1})',
			'ptilo.navigation_bubbles' => 'Navigation & Bubbles',
			'ptilo.network_direct' => 'Network & Direct',
			'ptilo.network_healthy' => 'Network healthy',
			'ptilo.network_test' => 'Network test',
			'ptilo.next' => 'Next',
			'ptilo.no_artworks_in_this_category_yet_bubble_workspace_keep_alive_running' => 'No artworks in this category yet (bubble workspace keep-alive running)',
			'ptilo.no_artworks_to_review_refresh_the_recommendation_feed_first' => 'No artworks to review; refresh the recommendation feed first',
			'ptilo.no_bookmarked_artworks_yet_cloud_bookmarks_sync_after_signing_in_to_pixiv' => 'No bookmarked artworks yet (cloud bookmarks sync after signing in to Pixiv)',
			'ptilo.no_browse_history_yet' => 'No browse history yet',
			'ptilo.no_comments_yet' => 'No comments yet',
			'ptilo.no_download_tasks_yet_tap_download_original_on_an_artwork_card_or_detail_page' => 'No download tasks yet; tap Download Original on an artwork card or detail page',
			'ptilo.no_external_extension_sources_loaded_launch_venire_unified_to_load_all_13_prisma_sites' => 'No external extension sources loaded; launch Venire Unified to load all 13 Prisma sites.',
			'ptilo.no_followed_artists_yet' => 'No followed artists yet',
			'ptilo.no_following_feed_yet' => 'No following feed yet',
			'ptilo.no_kept_artworks_yet_click_keep_on_any_artwork_detail' => 'No kept artworks yet; click "Keep" on any artwork detail',
			'ptilo.no_local_cache_preview_for_bookmarks_yet' => 'No local cache preview for bookmarks yet',
			'ptilo.no_local_tag_pools_yet_enter_a_seed_tag_on_the_search_page_to_create_one' => 'No local tag pools yet; enter a seed tag on the search page to create one',
			'ptilo.no_matching_artworks_in_this_ranking' => 'No matching artworks in this ranking',
			'ptilo.no_muted_tags_yet' => 'No muted tags yet',
			'ptilo.no_novel_recommendations_yet_switch_to_the_novel_lens_in_the_recommendation_feed' => 'No novel recommendations yet; switch to the "Novel" lens in the recommendation feed',
			'ptilo.no_series_chapters_yet' => 'No series chapters yet',
			'ptilo.no_settings_item_matching_searchquery_found' => ({required Object ph1}) => 'No settings item matching "${ph1}" found',
			'ptilo.no_special_direct_policy_enabled' => 'No special direct policy enabled.',
			'ptilo.normal' => 'Normal',
			'ptilo.not_enabled' => 'Not enabled',
			'ptilo.not_recognized_rec_rejectionreason' => ({required Object ph1}) => 'Not recognized: ${ph1}',
			'ptilo.not_signed_in' => 'Not signed in',
			'ptilo.not_signed_in_guest' => 'Not signed in (guest)',
			'ptilo.not_signed_in_to_pixiv' => 'Not signed in to Pixiv',
			'ptilo.not_signed_in_to_pixiv_browsing_the_public_tour_feed' => 'Not signed in to Pixiv (browsing the public tour feed)',
			'ptilo.note' => 'Note',
			'ptilo.notifications_pulse_hub' => 'Notifications & Pulse Hub',
			'ptilo.notifications_pulse_hub_config' => 'Notifications & Pulse Hub config',
			'ptilo.novel' => 'Novel',
			'ptilo.novel_reader_module_not_loaded_res_errormessage' => ({required Object ph1}) => 'Novel reader module not loaded: ${ph1}',
			'ptilo.novel_reader_typography_independent_fallback' => 'Novel reader typography (independent fallback)',
			'ptilo.novel_recommendation_feed_novels_length' => ({required Object ph1}) => 'Novel recommendation feed (${ph1})',
			'ptilo.novels' => 'Novels',
			'ptilo.novels_novelcount' => ({required Object ph1}) => 'Novels ${ph1}',
			'ptilo.oauth_sign_in_succeeded_account_activated' => 'OAuth sign-in succeeded; account activated',
			'ptilo.off_by_default_fallback_only_when_direct_official_image_hosts_are_unreachable' => 'Off by default. Fallback only when direct + official image hosts are unreachable',
			'ptilo.official_favorite_tags_followed_artists' => 'Official favorite tags & followed artists',
			'ptilo.official_image_host_i_pximg_net' => 'Official image host (i.pximg.net)',
			'ptilo.official_native_i_pximg_net' => 'Official native (i.pximg.net)',
			'ptilo.on_demand_tag_pool' => 'On-demand tag pool',
			'ptilo.on_demand_tag_pool_library_controller_localpools_length' => ({required Object ph1}) => 'On-demand tag pool library (${ph1})',
			'ptilo.on_demand_tag_pool_library_pure_kotlin_5_table_inverted_index_bypasses_danbooru_moebooru_tag_limits' => 'On-demand tag pool library (pure Kotlin 5-table inverted index · bypasses Danbooru/Moebooru tag limits)',
			'ptilo.on_demand_tag_pool_subscriptions_controller_localpools_length' => ({required Object ph1}) => 'On-demand tag pool subscriptions: ${ph1}',
			'ptilo.on_device_on' => 'On-device on',
			'ptilo.on_device_translation_bilingual_style' => 'On-device translation & bilingual style',
			'ptilo.one_click_save_as_a_pure_kotlin_local_tag_pool' => 'One-click save as a pure Kotlin local tag pool',
			'ptilo.only_check_dns_api_and_handshake_connectivity' => 'Only check DNS, API and handshake connectivity',
			'ptilo.open_artist_workspace' => 'Open artist workspace',
			'ptilo.open_in_bubble' => 'Open in bubble',
			'ptilo.open_bookmark_library' => 'Open bookmark library',
			'ptilo.open_context_menu' => 'Open context menu',
			'ptilo.open_homepage' => 'Open homepage',
			'ptilo.open_review_in_bubble' => 'Open review in bubble',
			'ptilo.open_review_in_place' => 'Open review in place',
			'ptilo.original' => 'Original',
			'ptilo.package_downloaded_illustration_and_manga_files_on_export' => 'Package downloaded illustration and manga files on export',
			'ptilo.package_settings_widget_layout_presets_history_and_data_into_a_zip' => 'Package settings, widget layout, presets, history and data into a zip',
			'ptilo.packaging_export_zip' => 'Packaging export ZIP...',
			'ptilo.page_number_button_position' => 'Page number button position',
			'ptilo.paged' => 'Paged',
			'ptilo.paged_browsing' => 'Paged browsing',
			'ptilo.pass' => 'Pass',
			'ptilo.pop_out_to_bubble' => 'Pop out to bubble',
			'ptilo.password_app_password' => 'Password / app password',
			'ptilo.password_app_password_saved_leave_blank_to_keep' => 'Password / app password (saved; leave blank to keep)',
			'ptilo.paste_a_pixiv_refresh_token_for_quick_sign_in' => 'Paste a Pixiv Refresh Token for quick sign-in',
			'ptilo.paste_from_clipboard' => 'Paste from clipboard',
			'ptilo.paste_the_browser_callback_url_or_authorization_code' => 'Paste the browser callback URL or authorization code',
			'ptilo.paste_the_cookie_after_passing_cloudflare_verification_in_the_browser' => 'Paste the Cookie after passing Cloudflare verification in the browser',
			'ptilo.periodic_sync_interval' => 'Periodic sync interval',
			'ptilo.pick_a_request_type_to_switch_between_pipixiv_ech_and_shaft_quic' => 'Pick a request type to switch between PiPixiv ECH and Shaft QUIC.',
			'ptilo.pipixiv_rhttp_route_requires_the_server_to_accept_an_encrypted_handshake' => 'PiPixiv / rhttp route · requires the server to accept an encrypted handshake.',
			'ptilo.pixiv_booru_discovery_pure_kotlin_backend_tri_form_sidebar_bubble_workspace_bento_detail_quick_review' => 'Pixiv / Booru discovery · pure Kotlin backend · tri-form sidebar & bubble workspace · bento detail · quick review',
			'ptilo.pixiv_cat_mirror' => 'pixiv.cat mirror',
			'ptilo.pixiv_multi_account_sign_in_management' => 'Pixiv multi-account & sign-in management',
			'ptilo.pixiv_native' => 'Pixiv native',
			'ptilo.pixiv_nl_mirror' => 'pixiv.nl mirror',
			'ptilo.pixiv_oauth_link_generated_complete_sign_in_in_the_browser_and_paste_the_callback_url_or_code' => 'Pixiv OAuth link generated; complete sign-in in the browser and paste the callback URL or code',
			'ptilo.pixiv_oauth_link_generated_sign_in_in_the_browser_and_paste_the_callback_code' => 'Pixiv OAuth link generated; sign in in the browser and paste the callback code',
			'ptilo.pixiv_re_mirror' => 'pixiv.re mirror',
			'ptilo.pixiv_transfer_policy_proxy_diagnostics' => 'Pixiv transfer policy, proxy & diagnostics',
			'ptilo.pixiv_user' => 'Pixiv user',
			'ptilo.port_port' => 'Port (Port)',
			'ptilo.positions_active' => 'positions active',
			'ptilo.post_a_comment' => 'Post a comment…',
			'ptilo.post_a_comment_and_sync_danmaku' => 'Post a comment and sync danmaku...',
			'ptilo.prefer_cloud' => 'Prefer cloud',
			'ptilo.prefer_local' => 'Prefer local',
			'ptilo.primary_secondary_tertiary_semantic_swatches_update_live' => 'Primary / Secondary / Tertiary semantic swatches update live',
			'ptilo.prisma_cross_site_aggregation' => 'Prisma cross-site aggregation',
			'ptilo.prisma_extension_sites_multi_source_adapters_sources_length_sites_inherited' => ({required Object ph1}) => 'Prisma extension sites & multi-source adapters (${ph1} sites inherited)',
			'ptilo.prisma_inherited_site_results_c_activeexternalworks_length' => ({required Object ph1}) => 'Prisma inherited site results (${ph1})',
			'ptilo.private_follow' => 'Private follow',
			'ptilo.private_repo_creation_failed_e' => ({required Object ph1}) => 'Private repo creation failed: ${ph1}',
			'ptilo.probe_app_api_web_api_image_host_handshake_and_real_sample_download_throughput_in_order' => 'Probe App API, Web API, image-host handshake and real-sample download throughput in order',
			'ptilo.probe_failed' => 'Probe failed',
			'ptilo.probing_the_link_via_the_venire_direct_engine_and_kotlin_backend' => 'Probing the link via the Venire direct engine and Kotlin backend',
			'ptilo.protocol_loopback' => 'Protocol loopback',
			'ptilo.proxy_host_host' => 'Proxy host (Host)',
			'ptilo.proxy_network_diagnostics' => 'Proxy & Network Diagnostics',
			'ptilo.proxy_proxydisplayname_effectiveproxytype' => ({required Object ph1}) => 'Proxy · ${ph1}',
			'ptilo.ptilo_does_not_handle_request_runtimetype_yet' => ({required Object ph1}) => 'Ptilo does not handle ${ph1} yet',
			'ptilo.ptilo_shaft_settings_json_file_path' => 'Ptilo / Shaft settings JSON file path',
			'ptilo.ptilopsis' => 'Ptilopsis',
			'ptilo.ptilopsis_artist' => 'Ptilopsis artist',
			'ptilo.public_bookmark' => 'Public bookmark',
			'ptilo.public_follow' => 'Public follow',
			'ptilo.public_private_followed_artist_management' => 'Public & private followed-artist management',
			'ptilo.public_private_management' => 'Public · Private management',
			'ptilo.public_tour_feed_tap_me_to_sign_in' => 'Public tour feed (tap "Me" to sign in)',
			'ptilo.pull_down_to_switch_card_pct' => ({required Object ph1}) => 'Pull down to switch card (${ph1}%)',
			'ptilo.pure_kotlin_5_table_inverted_index' => 'Pure Kotlin 5-table inverted index',
			'ptilo.pure_kotlin_backend_direct_connection_ready_adr_0011' => 'Pure Kotlin backend direct connection ready (ADR-0011)',
			'ptilo.pure_kotlin_cmp_core_engine_flutter_md3e_cross_platform_frontend' => 'Pure Kotlin/CMP core engine + Flutter MD3E cross-platform frontend',
			'ptilo.pxveapi_effectiveappproxy_isempty_off_on' => ({required Object ph1}) => 'PxveAPI ${ph1}',
			'ptilo.queue' => 'Queue',
			'ptilo.queue_tasks_activetasks' => ({required Object ph1}) => 'Queue tasks: ${ph1}',
			'ptilo.quick_download' => 'Quick download',
			'ptilo.quick_download_button_at_the_card_s_top_right' => 'Quick download button at the card\'s top-right',
			'ptilo.quick_review' => 'Quick Review',
			'ptilo.quick_review_batch_read_flow_control' => 'Quick review batch & read flow control',
			'ptilo.quick_review_opens_in_a_floating_bubble_by_default' => 'Quick review opens in a floating bubble by default',
			'ptilo.quick_review_safeidx_1_widget_artworks_length' => ({required Object ph1, required Object ph2}) => 'Quick review · ${ph1}/${ph2}',
			'ptilo.r_18_featured_channel_items_length' => ({required Object ph1}) => 'R-18 featured channel (${ph1})',
			'ptilo.r_18_only' => 'R-18 only',
			'ptilo.r18_channel' => 'R-18 channel',
			'ptilo.r18_today' => 'Today’s R-18',
			'ptilo.r18_week' => 'This week’s R-18',
			'ptilo.r18_male' => 'R-18 for men',
			'ptilo.r18_female' => 'R-18 for women',
			'ptilo.r18_load_failed' => 'Could not load the R-18 channel',
			'ptilo.r18_empty' => 'No artworks in this section yet',
			'ptilo.confirm_exit_title' => 'Exit app',
			'ptilo.confirm_exit_message' => 'Are you sure you want to exit the app?',
			'ptilo.confirm_exit_action' => 'Exit',
			'ptilo.confirm_exit_setting' => 'Confirm before exiting',
			'ptilo.confirm_exit_setting_description' => 'Ask before exiting when pressing Back on a main page.',
			'ptilo.rainy_night' => 'Rainy Night',
			'ptilo.ranking' => 'Ranking',
			'ptilo.rating_filter' => 'Rating filter',
			'ptilo.re_fetch_ranking' => 'Re-fetch ranking',
			'ptilo.re_record' => 'Re-record',
			'ptilo.re_test' => 'Re-test',
			'ptilo.read_a_local_ptilo_shaft_settings_json_file_directly_and_write_it_to_the_kotlin_backend' => 'Read a local Ptilo / Shaft settings JSON file directly and write it to the Kotlin backend',
			'ptilo.reader_module_not_loaded_res_errormessage' => ({required Object ph1}) => 'Reader module not loaded: ${ph1}',
			'ptilo.ready' => 'Ready',
			'ptilo.real_time_theme_scale_preview' => 'Real-time theme scale preview',
			'ptilo.rebounding' => 'Rebounding',
			'ptilo.recognized_rec_symbol_rec_displayname_confidence_rec_score_100_tostringasfixed_0' => ({required Object ph1, required Object ph2, required Object ph3}) => 'Recognized: ${ph1} (${ph2}) · confidence ${ph3}%',
			'ptilo.recommendation_batch_history_items_length' => ({required Object ph1}) => 'Recommendation batch history (${ph1})',
			'ptilo.recommendation_pool' => 'Recommendation pool',
			'ptilo.recommended' => 'Recommended',
			'ptilo.recommended_2' => 'Recommended',
			'ptilo.recommended_controller_recommenditems_length_ranking_controller_rankingitems_length' => ({required Object ph1, required Object ph2}) => 'Recommended ${ph1} · Ranking ${ph2}',
			'ptilo.record_browse_footprint_history' => 'Record browse footprint history',
			'ptilo.reduce_motion_reduced_motion' => 'Reduce motion (Reduced Motion)',
			'ptilo.refresh' => 'Refresh',
			'ptilo.refresh_artist_artworks' => 'Refresh artist artworks',
			'ptilo.refresh_following_feed' => 'Refresh following feed',
			'ptilo.refresh_mirror' => 'Refresh mirror',
			'ptilo.refresh_token_sign_in_succeeded_all_realtime_data_streams_refreshed' => 'Refresh Token sign-in succeeded; all realtime data streams refreshed',
			'ptilo.related_related_length' => ({required Object ph1}) => 'Related (${ph1})',
			'ptilo.release_to_expand_multi_card_pct' => ({required Object ph1}) => 'Release to expand multi-card (${ph1}%)',
			'ptilo.release_to_switch_to_the_next_keep_pulling_to_expand' => 'Release to switch to the next · keep pulling to expand',
			'ptilo.remember_waterfall_browse_progress_and_checkpoint_relay' => 'Remember waterfall browse progress and checkpoint relay',
			'ptilo.remote_file_path' => 'Remote file path',
			'ptilo.remove_bookmark' => 'Remove Bookmark',
			'ptilo.remove_from_local_keep' => 'Remove from local Keep',
			'ptilo.remove_from_watch_later' => 'Remove from Watch Later',
			'ptilo.repository_owner_repo' => 'Repository (owner/repo)',
			'ptilo.res_message_widget_panels_res_widgetboardcount' => ({required Object ph1, required Object ph2}) => '${ph1} · widget panels ${ph2}',
			'ptilo.reset' => 'Reset',
			'ptilo.resolve_official_domains_via_cloudflare_dns_sb_alidns_against_pollution' => 'Resolve official domains via Cloudflare / DNS.SB / AliDNS against pollution',
			'ptilo.restore_all_settings_and_data_from_a_zip_backup_exported_by_original_ptilo_or_venire' => 'Restore all settings and data from a zip backup exported by original Ptilo or Venire',
			'ptilo.restore_data_from_zip' => 'Restore data from ZIP',
			'ptilo.restore_defaults' => 'Restore defaults',
			'ptilo.restore_widget_layout_json' => 'Restore widget layout JSON',
			'ptilo.restore_widget_layout_only' => 'Restore widget layout only',
			'ptilo.restore_widgets_only' => 'Restore widgets only',
			'ptilo.restoring_settings_and_metadata_from_zip' => 'Restoring settings and metadata from ZIP...',
			'ptilo.restoring_widget_layout' => 'Restoring widget layout...',
			'ptilo.retry' => 'Retry',
			'ptilo.retry_loading_images' => 'Retry loading images',
			'ptilo.reuse_the_sharedwebdav_sourcedisplayname_account' => ({required Object ph1}) => 'Reuse the ${ph1} account',
			'ptilo.reused_the_webdav_account_for_creds_sourcedisplayname_remote_path_webdavpathctrl_text_trim_tap_save_test_or_sync_now' => ({required Object ph1, required Object ph2}) => 'Reused the WebDAV account for ${ph1} (remote path ${ph2}); tap "Save & test" or "Sync now"',
			'ptilo.review_settings' => 'Review Settings',
			'ptilo.review_the_current_following_feed' => 'Review the current following feed',
			'ptilo.reviewed_historyindices_length' => ({required Object ph1}) => 'Reviewed ${ph1}',
			'ptilo.right' => 'Right',
			'ptilo.right_open_manga_reading_direction_rtl' => 'Right-open manga reading direction (RTL)',
			'ptilo.rollback' => 'Rollback',
			'ptilo.run_four_dimensional_connectivity_speed_diagnostics' => 'Run four-dimensional connectivity & speed diagnostics',
			'ptilo.running_cloud_two_way_sync' => 'Running cloud two-way sync…',
			'ptilo.running_four_dimensional_network_diagnostics' => 'Running four-dimensional network diagnostics...',
			'ptilo.running_two_way_sync' => 'Running two-way sync...',
			'ptilo.runtime_engine' => 'Runtime engine',
			'ptilo.s_12_dimension_rankings_local_popularity_ranking' => '12-dimension rankings & local popularity ranking',
			'ptilo.s_export' => 'Export',
			'ptilo.s_import' => 'Import',
			'ptilo.s_switch' => 'Switch',
			'ptilo.save_ai_artworks_in_a_separate_directory' => 'Save AI artworks in a separate directory',
			'ptilo.save_cookie' => 'Save Cookie',
			'ptilo.save_r_18_artworks_in_a_separate_directory' => 'Save R-18 artworks in a separate directory',
			'ptilo.save_test' => 'Save & test',
			'ptilo.save_to_the_kotlin_backend' => 'Save to the Kotlin backend',
			'ptilo.saving_and_testing_connection' => 'Saving and testing connection...',
			'ptilo.search' => 'Search',
			'ptilo.search_artist_name_or_uid' => 'Search artist name or UID',
			'ptilo.search_go_to' => 'Go',
			'ptilo.search_media_illust' => 'Illustrations',
			'ptilo.search_media_ugoira' => 'Animations',
			'ptilo.search_by_image_artworktitle' => ({required Object ph1}) => 'Search by image · ${ph1}',
			'ptilo.search_results_results_length' => ({required Object ph1}) => 'Search results (${ph1})',
			'ptilo.search_settings_theme_frame_webdav_gestures' => 'Search settings (theme, frame, WebDAV, gestures...)',
			'ptilo.search_tags_titles_artists_or_boolean_expressions_ugoira_native_filter_supported' => 'Search tags, titles, artists or boolean expressions (ugoira native filter supported)',
			'ptilo.search_v3_local_mirror_advanced_filters' => 'Search V3 & local mirror advanced filters',
			'ptilo.section_title_full_advanced_fields' => ({required Object ph1}) => '${ph1} full advanced fields',
			'ptilo.secure_dns_effectivesecuredns_on_off' => ({required Object ph1}) => 'Secure DNS ${ph1}',
			'ptilo.seed_pool_seedquery_status_pool_status_collected_pool_artworkcount' => ({required Object ph1, required Object ph2, required Object ph3}) => 'Seed: ${ph1} · status: ${ph2} · collected ${ph3}',
			'ptilo.send' => 'Send',
			'ptilo.series' => 'Series',
			'ptilo.series_item_seriestitle' => ({required Object ph1}) => 'Series: ${ph1}',
			'ptilo.settings' => 'Settings',
			'ptilo.settings_imported_but_account_restore_failed_loginerr' => ({required Object ph1}) => ' · settings imported, but account restore failed (${ph1})',
			'ptilo.shaft_full_direct_test' => 'Shaft full direct test',
			'ptilo.shaft_route_prefers_http_3_and_falls_back_when_unavailable' => 'Shaft route · prefers HTTP/3 and falls back when unavailable.',
			'ptilo.sharedwebdav_host_shared_credentials_with_isolated_remote_path_ptilo_ptilo_sync_json' => ({required Object ph1}) => '${ph1} · shared credentials with isolated remote path (/Ptilo/ptilo-sync.json)',
			'ptilo.shares_multi_account_sign_in_with_desktop_cli_controller_client_transport_transportname' => ({required Object ph1}) => 'Shares multi-account sign-in with desktop / CLI (${ph1})',
			'ptilo.shield_passing_cookie_sync_sitename' => ({required Object ph1}) => 'Shield-passing Cookie sync · ${ph1}',
			'ptilo.show_artist_name' => 'Show artist name',
			'ptilo.show_artwork_title' => 'Show artwork title',
			'ptilo.show_group_labels_and_text_titles' => 'Show group labels and text titles',
			'ptilo.show_the_r_18_channel_on_the_discover_page' => 'Show the R-18 channel on the Discover page',
			'ptilo.sign_in_failed_err' => ({required Object ph1}) => 'Sign-in failed: ${ph1}',
			'ptilo.sign_in_now' => 'Sign in now',
			'ptilo.sign_in_to_a_new_pixiv_account_pure_kotlin_authusecases' => 'Sign in to a new Pixiv account (pure Kotlin AuthUseCases)',
			'ptilo.sign_in_to_pixiv_to_see_followed_artists_illustration_and_novel_updates_in_one_timeline' => 'Sign in to Pixiv to see followed artists\' illustration and novel updates in one timeline.',
			'ptilo.sign_in_to_view_the_following_feed' => 'Sign in to view the following feed',
			'ptilo.signed_in' => 'Signed in',
			'ptilo.silently_restore_the_last_reading_progress_each_time' => 'Silently restore the last reading progress each time',
			'ptilo.simplified_chinese' => 'Simplified Chinese',
			'ptilo.single_stroke_gesture_command_pure_kotlin_gesture_engine_core' => 'Single-stroke gesture command (pure Kotlin `:gesture-engine:core`)',
			'ptilo.site_base_url' => 'Site Base URL',
			'ptilo.site_wide_realtime_submission_feed_newworks_length' => ({required Object ph1}) => 'Site-wide realtime submission feed · ${ph1}',
			'ptilo.skip_image_download' => 'Skip image download',
			'ptilo.smart_sort' => 'Smart sort',
			'ptilo.smart_three_way_merge' => 'Smart three-way merge',
			'ptilo.socks5_proxy' => 'SOCKS5 proxy',
			'ptilo.some_links_abnormal' => 'Some links abnormal',
			'ptilo.some_probe_items_returned_abnormal_results_expand_the_cards_below_for_details' => 'Some probe items returned abnormal results; expand the cards below for details',
			'ptilo.source_search_entry_history_visibility' => 'Source search entry & history visibility',
			'ptilo.sourcelabel_import_failed_e' => ({required Object ph1, required Object ph2}) => '${ph1} import failed: ${ph2}',
			'ptilo.spatial_stacked_browsing_dual_threshold_expand_and_physics_parameters' => 'Spatial stacked browsing, dual-threshold expand and physics parameters',
			'ptilo.special_pixivision' => 'Special Pixivision',
			'ptilo.stack_expand_threshold' => 'Stack expand threshold',
			'ptilo.stack_state' => 'Stack state',
			'ptilo.standard_contrast' => 'Standard contrast',
			'ptilo.standard_feed' => 'Standard feed',
			'ptilo.start' => 'Start',
			'ptilo.start_a_quick_review_batch' => 'Start a quick review batch',
			'ptilo.start_import' => 'Start import',
			'ptilo.start_restore' => 'Start restore',
			'ptilo.start_review' => 'Start review',
			'ptilo.start_test' => 'Start test',
			'ptilo.step_back_to_the_previous_bubble' => 'Step back to the previous bubble',
			'ptilo.subscription_center_followed_artist_export' => 'Subscription center & followed-artist export',
			'ptilo.supported_methods_cap_supportedmethods_length_0' => ({required Object ph1}) => 'Supported methods: ${ph1}',
			'ptilo.supports_full_two_way_interop_with_original_ptilo_ptilo_settings_v2_and_shaft_json' => 'Supports full two-way interop with original Ptilo `ptilo_settings_v2` and Shaft JSON.',
			'ptilo.supports_scheduled_two_way_sync_debounced_auto_push_on_change' => 'Supports scheduled two-way sync (debounced auto-push on change)',
			'ptilo.switch_account' => 'Switch account',
			'ptilo.switch_rossi_ptilo_inside_the_unified_shell_1_2_on_macos_too' => 'Switch Rossi / Ptilo inside the unified shell (⌘1 / ⌘2 on macOS too)',
			'ptilo.switch_to_label' => ({required Object ph1}) => 'Switch to ${ph1}',
			'ptilo.switching' => 'Switching',
			'ptilo.sync_backup' => 'Sync & Backup',
			'ptilo.sync_config' => 'Sync config',
			'ptilo.sync_controls_for_quick_review_batch_size_and_auto_advance_policy' => 'Sync controls for quick review batch size and auto-advance policy',
			'ptilo.sync_failed_e' => ({required Object ph1}) => 'Sync failed: ${ph1}',
			'ptilo.sync_file_path' => 'Sync file path',
			'ptilo.sync_now' => 'Sync now',
			'ptilo.sync_service' => 'Sync service',
			'ptilo.syncing' => 'Syncing...',
			'ptilo.system_colors_apply_across_venire_moss_green_is_used_when_color_extraction_is_unsupported' => 'System colors apply across Venire; moss green is used when color extraction is unsupported',
			'ptilo.system_vpn_or_tun_may_still_forward_traffic_judge_together_with_device_routing' => 'System VPN or TUN may still forward traffic; judge together with device routing.',
			'ptilo.tag_mute_rules_direct_kotlin_mute_tag_add_remove' => 'Tag mute rules (direct Kotlin `mute.tag.add / remove`)',
			'ptilo.tag_pool_seed' => ({required Object ph1}) => 'Tag pool · ${ph1}',
			'ptilo.tag_pool_srcid_seed' => ({required Object ph1, required Object ph2}) => 'Tag pool · ${ph1} · ${ph2}',
			'ptilo.tag_workbench_favorite_tags_mute_rules' => 'Tag workbench (favorite tags / mute rules)',
			'ptilo.tags' => 'Tags',
			'ptilo.tags_artists_artworks' => 'Tags, artists & artworks',
			'ptilo.takes_effect_immediately_and_persists_to_kotlin_ptilosettings_in_sync' => 'Takes effect immediately and persists to Kotlin PtiloSettings in sync',
			'ptilo.tap_review_settings_to_adjust_content_type_source_and_artworks_per_batch' => 'Tap "Review Settings" to adjust content type, source and artworks per batch.',
			'ptilo.target_displayname_connection_method' => ({required Object ph1}) => '${ph1} · connection method',
			'ptilo.test_artwork_api' => 'Test artwork API',
			'ptilo.test_failed_e' => ({required Object ph1}) => 'Test failed · ${ph1}',
			'ptilo.test_gesture_recognition' => 'Test ○ gesture recognition',
			'ptilo.test_with_official_addresses_direct_connection_and_secure_dns' => 'Test with official addresses, direct connection and secure DNS',
			'ptilo.testing' => 'Testing…',
			'ptilo.the_current_android_host_has_not_registered_the_org_venire_ptilo_bridge_channel' => 'The current Android host has not registered the org.venire.ptilo/bridge channel',
			'ptilo.the_json_root_node_must_be_an_object_map' => 'The JSON root node must be an object (Map)',
			'ptilo.the_lighting_is_stunning' => 'The lighting is stunning!',
			'ptilo.the_r_18_channel_is_currently_hidden' => 'The R-18 channel is currently hidden',
			'ptilo.the_watch_later_list_is_empty' => 'The Watch Later list is empty',
			'ptilo.theme_colors' => 'Theme colors',
			'ptilo.third_bubble_special_surface_back_gesture' => 'Third bubble (special surface) & back gesture',
			'ptilo.this_artwork_has_no_original_image_url_yet_the_reader_cannot_be_opened' => 'This artwork has no original image URL yet; the reader cannot be opened',
			'ptilo.this_exits_the_current_batch_view_read_records_and_history_batches_are_kept' => 'This exits the current batch view; read records and history batches are kept.',
			'ptilo.this_novel_has_not_loaded_its_body_text_the_novel_reader_cannot_be_handed_off_yet' => 'This novel has not loaded its body text; the novel reader cannot be handed off yet',
			'ptilo.this_request_does_not_support_ech_yet' => 'This request does not support ECH yet.',
			'ptilo.this_review_follows_the_current_browse_source_adjust_batch_size_and_read_filter_in_review_settings' => 'This review follows the current browse source; adjust batch size and read filter in "Review Settings".',
			'ptilo.thumbnails_shown_visiblecount' => ({required Object ph1}) => 'Thumbnails shown: ${ph1}',
			'ptilo.timeoutsec_s' => ({required Object ph1}) => '${ph1} s',
			'ptilo.today_s_ranking' => 'Today\'s Ranking',
			'ptilo.token_sign_in' => 'Token sign-in',
			'ptilo.translation_ai' => 'Translation & AI',
			'ptilo.trending_artworks_bookmarked_in_real_time_hotworks_length' => ({required Object ph1}) => 'Trending artworks bookmarked in real time · ${ph1}',
			'ptilo.trending_tags' => 'Trending tags',
			'ptilo.triggered_by_right_drag_on_desktop_short_press_passes_through_the_context_menu_single_double_finger_configurable_on_mobile' => 'Triggered by right-drag on desktop; short press passes through the context menu; single/double finger configurable on mobile',
			'ptilo.uid_entry_key_loaded_entry_value_2_artworks' => ({required Object ph1, required Object ph2}) => 'UID ${ph1} · loaded ${ph2} artworks',
			'ptilo.ultra_dense' => 'Ultra dense',
			'ptilo.unable_to_generate_the_pkce_sign_in_link' => 'Unable to generate the PKCE sign-in link',
			'ptilo.undo_last_card_switch' => 'Undo last card switch',
			'ptilo.unified_search_v3_on_demand_tag_pool_library' => 'Unified Search V3 · On-demand tag pool library',
			'ptilo.unknown_author' => 'Unknown author',
			'ptilo.unlimited' => 'Unlimited',
			'ptilo.up_to_controller_preferences_batchsize' => ({required Object ph1}) => 'Up to ${ph1}',
			'ptilo.username' => 'Username',
			'ptilo.username_login' => 'Username / Login',
			'ptilo.uses_the_ptilo_local_fallback_config_when_the_fushi_module_is_not_loaded' => 'Uses the Ptilo local fallback config when the Fushi module is not loaded',
			'ptilo.uses_the_ptilo_local_fallback_config_when_the_rossi_module_is_not_loaded' => 'Uses the Ptilo local fallback config when the Rossi module is not loaded',
			'ptilo.v3_reader' => 'V3 reader',
			'ptilo.venire_workspace_switch' => 'Venire workspace switch',
			'ptilo.via_system_dns_proxy_routing' => 'Via system DNS / proxy routing',
			'ptilo.view_details' => 'View details',
			'ptilo.view_more' => 'View more >',
			'ptilo.watch_later' => 'Watch Later',
			'ptilo.watch_later_c_watchlateritems_length' => ({required Object ph1}) => 'Watch Later (${ph1})',
			'ptilo.watch_later_c_watchlateritems_length_2' => ({required Object ph1}) => 'Watch Later: ${ph1}',
			'ptilo.waterfall' => 'Waterfall',
			'ptilo.waterfall_column_density_offset' => 'Waterfall column density offset',
			'ptilo.waterfall_layout_card_appearance_1_1_replica_of_the_original_long_press_density_panel' => 'Waterfall layout & card appearance (1:1 replica of the original long-press density panel)',
			'ptilo.waterfall_multi_image_carousel_espresso_carousel' => 'Waterfall multi-image carousel (Espresso Carousel)',
			'ptilo.webdav_server_address_e_g_https_dav_jianguoyun_com_dav' => 'WebDAV server address (e.g. https://dav.jianguoyun.com/dav/)',
			'ptilo.widget_authorname_progress_progress_100_round' => ({required Object ph1, required Object ph2}) => '${ph1} · progress ${ph2}%',
			'ptilo.widget_controller_directnetworkconfig_mode_label_kotlin_image_host' => ({required Object ph1}) => '${ph1} + Kotlin image host',
			'ptilo.widget_layout_or_full_settings_json_file_path' => 'Widget layout or full settings JSON file path',
			'ptilo.widget_layout_restore_failed_e' => ({required Object ph1}) => 'Widget layout restore failed: ${ph1}',
			'ptilo.widget_section_title_full_advanced_fields' => ({required Object ph1}) => '${ph1} full advanced fields',
			'ptilo.widget_title_widget_fields_length_full_fields' => ({required Object ph1, required Object ph2}) => '${ph1} (${ph2} full fields)',
			'ptilo.work_chapters_length_chapters' => ({required Object ph1}) => ' · ${ph1} chapters',
			'ptilo.write_the_current_account_token_into_the_backup_so_it_can_be_restored_on_another_device_without_sign_in' => 'Write the current account token into the backup so it can be restored on another device without sign-in',
			'ptilo.writes_to_kotlin_download_concurrent_and_routing_rules_in_sync' => 'Writes to Kotlin `download.concurrent` and routing rules in sync',
			'ptilo.writes_to_kotlin_ui_language_in_sync' => 'Writes to Kotlin `ui.language` in sync',
			'ptilo.zero_coupling_inheritance_via_venire_source_contracts_all_requests_go_through_the_proxy_free_direct_channel' => 'Zero-coupling inheritance via venire_source_contracts; all requests go through the proxy-free direct channel',
			'ptilo.zip_backup_exported_with_res_widgetboardcount_widget_panels_res_path' => ({required Object ph1, required Object ph2}) => 'ZIP backup exported (with ${ph1} widget panels): ${ph2}',
			'ptilo.zip_restore_failed_e' => ({required Object ph1}) => 'ZIP restore failed: ${ph1}',
			'ptilo.tab_recommend' => 'Recommended',
			'ptilo.tab_discover' => 'Discover',
			'ptilo.tab_ranking' => 'Ranking',
			'ptilo.tab_following' => 'Feed',
			'ptilo.tab_search' => 'Search',
			'ptilo.tab_library' => 'Bookmark',
			'ptilo.tab_review' => 'Review',
			'ptilo.tab_data' => 'Data',
			'ptilo.tab_me' => 'Me',
			'ptilo.tab_downloads' => 'Downloads',
			'ptilo.tab_settings' => 'Settings',
			'ptilo.network_direct_2' => 'Network & Direct',
			'ptilo.proxy_free_direct_ech_quic_doh_image_host_mirrors_and_network_diagnostics' => 'Proxy-free direct, ECH/QUIC, DoH, image-host mirrors and network diagnostics',
			'ptilo.multi_source_booru_2' => 'Multi-source & Booru',
			'ptilo.danbooru_gelbooru_moebooru_e621_prisma_site_adapters_and_blacklists' => 'Danbooru / Gelbooru / Moebooru / e621 / Prisma site adapters and blacklists',
			'ptilo.theme_colors_2' => 'Theme & colors',
			'ptilo.real_time_theme_preview_6_palette_presets_amoled_pure_black_and_contrast' => 'Real-time theme preview, 6 palette presets, AMOLED pure black and contrast',
			'ptilo.appearance_details_2' => 'Appearance & Details',
			'ptilo.interface_language_artwork_detail_expansion_multi_image_thumbnail_bar_and_danmaku_style' => 'Interface language, artwork detail expansion, multi-image thumbnail bar and danmaku style',
			'ptilo.navigation_bubbles_2' => 'Navigation & Bubbles',
			'ptilo.three_form_sidebar_dock_layout_top_bar_policy_third_bubble_and_back_gesture' => 'Three-form sidebar, Dock layout, top-bar policy, third bubble and back gesture',
			'ptilo.notifications_pulse_hub_2' => 'Notifications & Pulse Hub',
			'ptilo.desktop_sidebar_middle_notifications_mobile_top_bar_micro_capsules_carousel_interval_and_enabled_components' => 'Desktop sidebar middle notifications, mobile top-bar micro-capsules, carousel interval and enabled components',
			'ptilo.frame_cards_2' => 'Frame & Cards',
			'ptilo.frame_ratio_info_overlay_density_multi_image_carousel_and_recommended_artist_config' => 'Frame ratio, info overlay, density, multi-image carousel and recommended-artist config',
			'ptilo.reader_controls' => 'Reader & Controls',
			'ptilo.multi_image_viewer_engine_reading_direction_action_bindings_and_novel_reader_typography' => 'Multi-image viewer engine, reading direction, action bindings and novel reader typography',
			'ptilo.browse_filter_2' => 'Browse & Filter',
			'ptilo.footprint_history_private_bookmarks_bookmarked_filter_waterfall_checkpoint_memory_and_novel_comment_filter' => 'Footprint history, private bookmarks, bookmarked filter, waterfall checkpoint memory and novel comment filter',
			'ptilo.quick_review_2' => 'Quick Review',
			'ptilo.browse_layout_artwork_source_unread_filter_batch_size_and_read_record_reset' => 'Browse layout, artwork source, unread filter, batch size and read-record reset',
			'ptilo.card_stack_review_2' => 'Card Stack Review',
			'ptilo.card_stack_spatial_review_switch_dual_threshold_expand_and_spring_damping_parameters' => 'Card-stack spatial review switch, dual-threshold expand and spring damping parameters',
			'ptilo.gesture_commands_2' => 'Gesture Commands',
			'ptilo.pure_kotlin_single_stroke_trajectory_gestures_conflict_free_right_click_trigger_real_time_test_and_binding' => 'Pure Kotlin single-stroke trajectory gestures, conflict-free right-click trigger, real-time test and binding',
			'ptilo.translation_ai_2' => 'Translation & AI',
			'ptilo.on_device_cloud_translation_engine_replace_compare_style_and_ai_tag_recognition_rules' => 'On-device/cloud translation engine, replace/compare style and AI tag recognition rules',
			'ptilo.bookmarks_mutes_2' => 'Bookmarks & Mutes',
			'ptilo.favorite_tags_followed_artists_muted_tag_artist_artwork_rule_management' => 'Favorite tags, followed artists, muted tag/artist/artwork rule management',
			'ptilo.sync_backup_2' => 'Sync & Backup',
			'ptilo.webdav_github_repo_cloud_sync_json_export_and_import_restore' => 'WebDAV / GitHub repo cloud sync, JSON export and import restore',
			'ptilo.download_config_2' => 'Download Config',
			'ptilo.download_directory_naming_template_reversible_migration_concurrent_threads_animated_format_and_category_routing' => 'Download directory, naming template reversible migration, concurrent threads, animated format and category routing',
			'ptilo.about_ptilo_2' => 'About Ptilo',
			'ptilo.version_venire_workspace_switch_credits_and_gpl_3_0_license' => 'Version, Venire workspace switch, credits and GPL-3.0 license',
			'ptilo.net_target_app_api' => 'App API',
			'ptilo.net_target_oauth' => 'OAuth',
			'ptilo.net_target_web' => 'Web API',
			'ptilo.net_target_image' => 'Image',
			'ptilo.net_purpose_app_api' => 'Pixiv app requests such as artwork details, recommendations and bookmarks',
			'ptilo.net_purpose_oauth' => 'Token exchange and refresh after sign-in',
			'ptilo.net_purpose_web' => 'Requests using the Pixiv web API',
			'ptilo.net_purpose_image' => 'Thumbnail and original download requests',
			'ptilo.net_mode_auto' => 'Auto',
			'ptilo.net_mode_enhanced' => 'ECH encrypted connection',
			'ptilo.net_mode_quic' => 'HTTP/3 / QUIC',
			'ptilo.net_mode_compatible' => 'Compatible direct',
			'ptilo.net_mode_standard' => 'Standard HTTPS',
			'ptilo.net_summary_enhanced' => 'PiPixiv route · requires the server to accept an encrypted handshake.',
			'ptilo.net_summary_quic' => 'Shaft route · prefers HTTP/3 and falls back when unavailable.',
			'ptilo.net_summary_compatible' => 'Direct via custom DNS, still verifying HTTPS certificates.',
			'ptilo.net_summary_standard' => 'No special direct policy enabled.',
			'ptilo.explore' => 'Explore',
			'ptilo.personal_assets' => 'Personal Assets',
			'ptilo.tools' => 'Tools',
			'ptilo.collapse' => 'Collapse',
			'ptilo.collapse_sidebar_long_press_right_click_to_switch_forms' => 'Collapse sidebar (long-press/right-click to switch forms)',
			'ptilo.expand_sidebar_long_press_right_click_to_switch_forms' => 'Expand sidebar (long-press/right-click to switch forms)',
			'ptilo.no_readable_image_pages_yet' => 'No readable image pages yet',
			'ptilo.right_open_rtl' => 'Right-open RTL',
			'ptilo.left_open_ltr' => 'Left-open LTR',
			'ptilo.rossi_viewer' => 'Rossi viewer',
			'ptilo.more_actions' => 'More actions',
			'ptilo.switch_sidebar_style_current' => ({required Object ph1}) => 'Switch sidebar style (${ph1})',
			'ptilo.sidebar_style_fushi_expressive' => 'Fushi rail',
			'ptilo.sidebar_style_floating_islands' => 'Floating islands',
			'ptilo.sidebar_style_classic_rail' => 'Classic rail',
			'ptilo.stage_live_badge' => 'Live',
			'ptilo.stage_test_badge' => 'Testable',
			'ptilo.stage_tap_to_test' => 'Tap the stage to test the current settings',
			'ptilo.stage_reset' => 'Reset',
			'ptilo.stage_sample_artwork' => 'Sample artwork',
			'ptilo.reader_stage_title' => 'Comic Reader Test Stage',
			'ptilo.reader_stage_subtitle' => 'Tap left or right half to flip; mode and direction apply instantly',
			'ptilo.reader_stage_page_of' => ({required Object ph1, required Object ph2}) => 'Page ${ph1} / ${ph2}',
			'ptilo.reader_stage_paged' => 'Paged',
			'ptilo.reader_stage_adaptive' => 'Long strip',
			'ptilo.reader_stage_tap_left' => 'Tap left',
			'ptilo.reader_stage_tap_right' => 'Tap right',
			'ptilo.reader_stage_next_page' => 'Next page',
			'ptilo.reader_stage_prev_page' => 'Previous page',
			'ptilo.reader_stage_viewer' => 'Default viewer',
			'ptilo.novel_stage_title' => 'Novel Typography Live Preview',
			'ptilo.novel_stage_subtitle' => 'Font size and line height apply to the text below',
			'ptilo.novel_stage_sample' => 'The harbor wind was soft that summer night, the far lighthouse blinking on and off. She leaned her sketchboard on the rail and waited before the first stroke.',
			'ptilo.novel_stage_chars_per_line' => ({required Object ph1}) => 'About ${ph1} chars per line',
			'ptilo.browse_stage_title' => 'Browse Behavior Sandbox',
			'ptilo.browse_stage_subtitle' => 'Tap a card to leave a footprint, tap the heart to test bookmark, privacy, follow and related insertion',
			'ptilo.browse_stage_context' => 'Current scene',
			'ptilo.browse_stage_ctx_rank' => 'Rankings',
			'ptilo.browse_stage_ctx_recommend' => 'Feed',
			'ptilo.browse_stage_ctx_search' => 'Search',
			'ptilo.browse_stage_footprint' => 'Recorded in history',
			'ptilo.browse_stage_footprint_off' => 'History off',
			'ptilo.browse_stage_private' => 'Private',
			'ptilo.browse_stage_public' => 'Public',
			_ => null,
		} ?? switch (path) {
			'ptilo.browse_stage_followed' => 'Artist followed',
			'ptilo.browse_stage_related_inserted' => 'Related artworks inserted',
			'ptilo.browse_stage_unbookmark_blocked' => 'Unbookmark is disabled by current settings',
			'ptilo.browse_stage_filtered_out' => ({required Object ph1}) => 'Hid ${ph1} bookmarked artworks per settings',
			'ptilo.browse_stage_empty' => 'No artworks to show in this scene',
			'ptilo.browse_stage_bookmark_action' => 'Bookmark',
			'ptilo.browse_stage_unbookmark_action' => 'Remove bookmark',
			'ptilo.pulse_stage_title' => 'Notification Test Stage',
			'ptilo.pulse_stage_subtitle' => 'Tap fire to pop a real notification at the current position and duration',
			'ptilo.pulse_stage_fire' => 'Fire test',
			'ptilo.pulse_stage_message' => 'Reading progress saved, resume with one tap',
			'ptilo.pulse_stage_muted' => 'Muted for this session, test will not pop',
			'ptilo.pulse_stage_disabled' => 'In-app notifications are off',
			'ptilo.pulse_stage_sticky' => 'Sticky until dismissed',
			'ptilo.pulse_stage_dismiss_in' => ({required Object ph1}) => 'Auto dismiss in ${ph1}s',
			'ptilo.qr_stage_title' => 'Quick Review Batch Preview',
			'ptilo.qr_stage_subtitle' => 'Layout, batch size and read filter reflect in the batch below',
			'ptilo.qr_stage_batch_of' => ({required Object ph1, required Object ph2}) => '${ph1} in batch · ${ph2} unread',
			'ptilo.qr_stage_read' => 'Read',
			'ptilo.qr_stage_unread' => 'Unread',
			'ptilo.stage_viewer_native' => 'Native viewer',
			'ptilo.stage_viewer_comic_v3' => 'Comic V3',
			'ptilo.stage_viewer_auto_v3' => 'Auto V3 multi',
			'ptilo.stage_multi_image_mode' => 'Multi-image mode',
			'ptilo.stage_reading_direction' => 'Reading direction',
			'ptilo.stage_novel_font_size' => 'Novel font size',
			'ptilo.stage_novel_line_height' => 'Line height multiplier',
			'ptilo.stage_auto_restore' => 'Auto restore',
			'ptilo.stage_manual_restore' => 'Manual restore',
			'ptilo.stage_notif_pos_overlay' => 'Overlay top bar',
			'ptilo.stage_notif_pos_below' => 'Below top bar',
			'ptilo.stage_notif_pos_top_end' => 'Top right',
			'ptilo.expand' => 'Expand',
			'ptilo.nav_customize_title' => 'Customize Dock & Navigation',
			'ptilo.nav_customize_hint' => 'Drag to reorder, or hide and move quick actions.',
			'ptilo.nav_customize_desktop_tab' => 'Desktop Sidebar',
			'ptilo.nav_customize_mobile_tab' => 'Mobile Dock',
			'ptilo.nav_customize_main_section' => 'Main Navigation',
			'ptilo.nav_customize_actions_section' => 'Quick Actions',
			'ptilo.nav_customize_actions_hint' => 'Quick actions only; all items can be hidden.',
			'ptilo.nav_customize_available' => 'Available to Add',
			'ptilo.nav_customize_action_tag' => 'Action',
			'ptilo.nav_customize_move_to_actions' => 'Move to quick actions',
			'ptilo.nav_customize_move_to_main' => 'Move to main navigation',
			'ptilo.nav_customize_hide' => 'Hide',
			'ptilo.nav_customize_reset' => 'Reset Defaults',
			'ptilo.nav_customize_save' => 'Save',
			'ptilo.nav_customize_save_failed' => 'Could not save navigation settings. Please try again.',
			'ptilo.nav_action_quick_hub' => 'Quick Hub',
			'ptilo.nav_action_customize' => 'Customize Navigation',
			'ptilo.nav_action_switch_style' => 'Switch Sidebar Style',
			'ptilo.confirm' => 'Confirm',
			'ptilo.select_all' => 'Select all',
			'ptilo.deselect_all' => 'Deselect all',
			'ptilo.load_failed' => 'Failed to load',
			'ptilo.no_more' => 'No more items',
			'ptilo.quick_actions' => 'Quick actions',
			'ptilo.selected_count' => '{count} selected',
			'ptilo.selected_ratio' => '{selected} / {total} selected',
			'ptilo.refresh_retry' => 'Refresh and retry',
			'ptilo.test_hint' => 'Tap the stage to test',
			'ptilo.live_badge' => 'Live',
			'ptilo.motion_tier_title' => 'Motion Tier (Performance & Feel)',
			'ptilo.motion_tier_subtitle' => 'Lower tiers skip mounting heavy springs, elastic press, and shaders to save CPU & RAM',
			'ptilo.motion_tier_off' => 'Off',
			'ptilo.motion_tier_reduced' => 'Reduced',
			'ptilo.motion_tier_standard' => 'Standard',
			'ptilo.motion_tier_rich' => 'Rich',
			'ptilo.motion_tier_desc_off' => 'Zero motion controllers or shaders for lowest CPU & RAM',
			'ptilo.motion_tier_desc_reduced' => 'Essential transitions only; no elastic press or shaders',
			'ptilo.motion_tier_desc_standard' => 'Spring physics & draggable controls without GPU shaders or frame snapshots',
			'ptilo.motion_tier_desc_rich' => 'Full FlClash physics: draggable switches, elastic press, sparkle shader & theme cross-fade',
			'ptilo.artist_filter_all' => 'All',
			'ptilo.artist_related_title' => 'Related Artists',
			'ptilo.artist_related_loading' => 'Loading related artists...',
			'ptilo.artist_related_empty' => 'No related artists yet',
			'ptilo.image_host_auto_race' => 'Auto Race (Parfait)',
			'ptilo.image_host_race_action' => 'Race Image Hosts',
			'ptilo.image_host_race_subtitle' => 'Probe official host and public mirrors concurrently to pick the fastest route',
			'ptilo.image_host_race_running' => 'Racing image host routes...',
			'ptilo.image_host_apply_auto' => 'Use Auto (Fastest)',
			'ptilo.layered_probe_action' => '5-Layer Connectivity Probe',
			'ptilo.layered_probe_subtitle' => 'Diagnose System DNS, DoH/ECH, TCP 443, TLS handshake, and image routes with recommendations',
			'ptilo.layered_probe_running' => 'Probing DNS / DoH / TCP / TLS layers...',
			'ptilo.ws_switch_title' => 'Switch Workspace',
			'ptilo.ws_manage_entry' => 'Manage / Create Workspace...',
			'ptilo.ws_manage_title' => 'Workspaces',
			'ptilo.ws_manage_desc' => 'Combine any registered Pixiv and Booru providers per workspace while keeping navigation and search state isolated.',
			'ptilo.ws_current_badge' => 'Active',
			'ptilo.ws_pin' => 'Pin',
			'ptilo.ws_unpin' => 'Unpin',
			'ptilo.ws_create_new' => 'New Workspace',
			'ptilo.ws_edit_title' => 'Edit Workspace',
			'ptilo.ws_name_label' => 'Workspace name',
			'ptilo.ws_icon_label' => 'Icon',
			'ptilo.ws_subtitle_label' => 'Subtitle',
			'ptilo.ws_bind_providers' => 'Bound Provider Instances',
			'ptilo.ws_provider_count' => ({required Object ph1}) => '${ph1} provider instances bound',
			'ptilo.ws_edit' => 'Edit',
			'ptilo.ws_delete' => 'Delete',
			'ptilo.ws_save' => 'Save',
			'ptilo.artist_mix_sort_date_desc' => 'Newest',
			'ptilo.artist_mix_sort_date_asc' => 'Oldest',
			'ptilo.artist_mix_sort_popular' => 'Popular',
			'ptilo.artist_mix_sort_score' => 'Score',
			'ptilo.artist_mix_sort_title' => 'Title',
			'ptilo.artist_mix_search_hint' => 'Search works',
			'ptilo.artist_mix_favorites_only' => 'Bookmarked only',
			'ptilo.artist_mix_load_more' => 'Load more works',
			'ptilo.artist_mix_page' => ({required Object page, required Object total}) => 'Page ${page} / ${total}',
			'ptilo.artist_mix_also_on' => ({required Object sites}) => 'Also on ${sites}',
			'ptilo.pawchive_account_title' => 'Pawchive account',
			'ptilo.pawchive_logged_out' => 'Not signed in. Sign in to import or push favorite creators.',
			'ptilo.pawchive_logged_in' => ({required Object user, required Object count}) => 'Signed in as ${user} · ${count} local creators',
			'ptilo.pawchive_mode_cookie' => 'Paste cookie',
			'ptilo.pawchive_mode_password' => 'Password',
			'ptilo.pawchive_username' => 'Username',
			'ptilo.pawchive_cookie' => 'Session cookie',
			'ptilo.pawchive_password' => 'Password',
			'ptilo.pawchive_login' => 'Sign in',
			'ptilo.pawchive_logout' => 'Sign out',
			'ptilo.pawchive_import' => 'Import favorites from Pawchive',
			'ptilo.pawchive_push' => 'Push local favorites',
			'ptilo.pawchive_imported' => ({required Object count}) => 'Imported ${count} new creators',
			'ptilo.pawchive_pushed' => ({required Object count}) => 'Pushed ${count} creators',
			'ptilo.pawchive_err_empty' => 'Fill in all fields',
			'ptilo.pawchive_err_credentials' => 'Wrong username or password',
			'ptilo.pawchive_err_expired' => 'Session expired, sign in again',
			'ptilo.pawchive_err_server' => 'Pawchive server error',
			'ptilo.pawchive_err_network' => 'Network error',
			'ptilo.preset_gallery_layout_list' => 'List',
			'ptilo.preset_gallery_layout_masonry' => 'Masonry',
			'ptilo.preset_gallery_layout_feed' => 'Feed',
			'ptilo.preset_gallery_carousel_title' => 'Hottest collected',
			'ptilo.preset_gallery_carousel_empty' => 'No collected works yet',
			'ptilo.preset_gallery_carousel_count' => ({required Object ph1}) => '${ph1} slides',
			'ptilo.preset_gallery_carousel_decrease' => 'Fewer slides',
			'ptilo.preset_gallery_carousel_increase' => 'More slides',
			'ptilo.preset_gallery_collected' => ({required Object ph1}) => '${ph1} collected',
			'ptilo.preset_gallery_layout_switch' => 'Switch layout',
			'ptilo.preset_gallery_layout_switch_tooltip' => 'Switch layout (long-press for density)',
			_ => null,
		};
	}
}
