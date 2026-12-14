import 'package:venire_quick_review/venire_quick_review.dart';

import '../settings/ptilo_settings_store.dart';
import 'ptilo_quick_review_control_dial.dart';

const _presentationKey = 'quickReview.presentation';

String ptiloQuickReviewPresentation(
  PtiloSettingsStore? store,
  QuickReviewController review,
) {
  final presentation = store?.stringValue(_presentationKey, '') ?? '';
  if (presentation case 'stack' || 'masonry' || 'grid' || 'social') {
    return presentation;
  }
  // Read old aliases only when no canonical choice has been saved. Older
  // clients stored the stack toggle separately from the feed layout.
  final legacy = store?.stringValue('quickReview.layout', '').toLowerCase();
  if (legacy == 'stack' || review.useStackMode) return 'stack';
  return switch (legacy) {
    'feed' || 'social' => 'social',
    // 旧版把 grid 当成瀑布流开关写入；新契约下它必须回落瀑布流，
    // 显式等高网格只能通过 `quickReview.presentation` 选择。
    'grid' => 'masonry',
    'masonry' => 'masonry',
    _
        when store?.boolValue(
              'ptiloExtensions.quickReviewUseStackMode',
              false,
            ) ==
            true =>
      'stack',
    _ =>
      PtiloQuickReviewControlConfigStore.instance.savedFeedLayout ?? 'masonry',
  };
}

Future<bool> savePtiloQuickReviewPresentation(
  PtiloSettingsStore? store,
  QuickReviewController review,
  String presentation,
) async {
  if (store != null) {
    return store.setValues({_presentationKey: presentation}, optimistic: false);
  }
  review.setUseStackMode(presentation == 'stack');
  if (presentation != 'stack') {
    PtiloQuickReviewControlConfigStore.instance.saveFeedLayout(presentation);
  }
  return true;
}
