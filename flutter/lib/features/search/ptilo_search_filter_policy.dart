import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_unified_filter.dart';

const String kPtiloNoticePopularPreviewDisabledForDate =
    'popular_preview_disabled_for_date_filter';
const String kPtiloNoticeNonPremiumPopularFallbackForDate =
    'non_premium_popular_fallback_for_date_filter';

enum PtiloSearchDateValidationIssue {
  invalidFormat,
  startAfterEnd,
  exceedsOneYear,
}

final RegExp _strictIsoDatePattern = RegExp(r'^(\d{4})-(\d{2})-(\d{2})$');

/// 将服务端/控制器里的排序键值归一为搜索筛选弹窗按钮使用的键值。
String normalizeSearchFilterUiSort(String raw) {
  final trimmed = raw.trim();
  return switch (trimmed) {
    'popular_preview' => 'preview',
    'popular_male_desc' => 'popular_male',
    'popular_female_desc' => 'popular_female',
    '' => 'popular_desc',
    _ => trimmed,
  };
}

/// 将搜索筛选弹窗中的排序键值转换为后端 API 期望的排序键值。
String toSearchApiSort(String raw) {
  final trimmed = raw.trim();
  return switch (trimmed) {
    'preview' => 'popular_preview',
    'popular_male' => 'popular_male_desc',
    'popular_female' => 'popular_female_desc',
    '' => 'popular_desc',
    _ => trimmed,
  };
}

/// 判断搜索筛选中是否启用了任意投稿时间限制。
bool hasActiveSearchDateFilter({
  required String timeRange,
  String? startDate,
  String? endDate,
}) {
  final range = timeRange.trim();
  final hasStart = startDate != null && startDate.trim().isNotEmpty;
  final hasEnd = endDate != null && endDate.trim().isNotEmpty;
  return (range.isNotEmpty && range != 'all') || hasStart || hasEnd;
}

/// 将相对档位与自定义起止日期解析为传给后端的 `(startDate, endDate)`。
(String?, String?) resolveSearchDateRangeBounds({
  required String timeRange,
  String? startDate,
  String? endDate,
  DateTime? now,
}) {
  final normStart = startDate?.trim();
  final normEnd = endDate?.trim();
  final cleanStart = (normStart == null || normStart.isEmpty) ? null : normStart;
  final cleanEnd = (normEnd == null || normEnd.isEmpty) ? null : normEnd;
  if (timeRange == 'custom' || timeRange == 'all' || timeRange.isEmpty) {
    return (cleanStart, cleanEnd);
  }
  final anchor = now ?? DateTime.now();
  final start = switch (timeRange) {
    '24h' => anchor.subtract(const Duration(days: 1)),
    '7d' => anchor.subtract(const Duration(days: 7)),
    '1m' => anchor.subtract(const Duration(days: 30)),
    '6m' => anchor.subtract(const Duration(days: 180)),
    '1y' => anchor.subtract(const Duration(days: 365)),
    _ => null,
  };
  if (start == null) return (cleanStart, cleanEnd);
  String fmt(DateTime d) =>
      '${d.year.toString().padLeft(4, '0')}-${d.month.toString().padLeft(2, '0')}-${d.day.toString().padLeft(2, '0')}';
  return (fmt(start), fmt(anchor));
}

/// 生成供筛选摘要胶囊与空结果提示展示的时间范围文本。
String? formatSearchDateRangeLabel({
  required String timeRange,
  String? startDate,
  String? endDate,
}) {
  final start = startDate?.trim();
  final end = endDate?.trim();
  final hasCustomDates =
      (start != null && start.isNotEmpty) || (end != null && end.isNotEmpty);
  if (timeRange == 'custom' || (timeRange == 'all' && hasCustomDates)) {
    if (!hasCustomDates) return null;
    final sLabel = (start == null || start.isEmpty) ? '...' : start;
    final eLabel = (end == null || end.isEmpty) ? '...' : end;
    return '$sLabel ~ $eLabel';
  }
  if (timeRange != 'all' && timeRange.isNotEmpty) {
    return switch (timeRange) {
      '24h' => '24小时内',
      '7d' => '1周内',
      '1m' => '1月内',
      '6m' => '半年内',
      '1y' => '1年内',
      _ => timeRange,
    };
  }
  return null;
}

/// 返回在当前会员状态与日期筛选条件下需要禁用的弹窗排序键值集合。
Set<String> disabledSearchSortsForDateFilter({
  required bool isPremium,
  required bool hasDateFilter,
}) {
  if (!hasDateFilter) return const <String>{};
  if (isPremium) return const <String>{'preview'};
  return const <String>{
    'preview',
    'popular_desc',
    'popular_male',
    'popular_female',
  };
}

bool isSearchSortDisabledForDateFilter(
  String sortKey, {
  required bool isPremium,
  required bool hasDateFilter,
}) {
  final uiSort = normalizeSearchFilterUiSort(sortKey);
  return disabledSearchSortsForDateFilter(
    isPremium: isPremium,
    hasDateFilter: hasDateFilter,
  ).contains(uiSort);
}

/// 当启用了投稿时间筛选且当前排序处于禁用集合时，自动回落到 `date_desc`（最新）。
({PtiloUnifiedFilter filter, String? noticeCode})
sanitizeSearchFilterForDateConflict(
  PtiloUnifiedFilter filter, {
  required bool isPremium,
}) {
  final normalizedSort = normalizeSearchFilterUiSort(filter.sort);
  final hasDate = hasActiveSearchDateFilter(
    timeRange: filter.timeRange,
    startDate: filter.startDate,
    endDate: filter.endDate,
  );
  if (!hasDate ||
      !isSearchSortDisabledForDateFilter(
        normalizedSort,
        isPremium: isPremium,
        hasDateFilter: true,
      )) {
    return (
      filter: normalizedSort == filter.sort
          ? filter
          : filter.copyWith(sort: normalizedSort),
      noticeCode: null,
    );
  }
  final noticeCode = normalizedSort == 'preview'
      ? kPtiloNoticePopularPreviewDisabledForDate
      : kPtiloNoticeNonPremiumPopularFallbackForDate;
  return (filter: filter.copyWith(sort: 'date_desc'), noticeCode: noticeCode);
}

/// 严格校验 `YYYY-MM-DD` 格式与真实日历日期（拒绝 `2026-02-31` 等无效日期）。
DateTime? tryParseStrictIsoDate(String? raw) {
  if (raw == null) return null;
  final trimmed = raw.trim();
  if (trimmed.isEmpty) return null;
  final match = _strictIsoDatePattern.firstMatch(trimmed);
  if (match == null) return null;
  final year = int.tryParse(match.group(1)!);
  final month = int.tryParse(match.group(2)!);
  final day = int.tryParse(match.group(3)!);
  if (year == null || month == null || day == null) return null;
  if (month < 1 || month > 12 || day < 1 || day > 31) return null;
  final parsed = DateTime.utc(year, month, day);
  if (parsed.year != year || parsed.month != month || parsed.day != day) {
    return null;
  }
  return parsed;
}

/// 校验自定义起止日期格式、先后顺序及不超过 1 年的跨度限制。
PtiloSearchDateValidationIssue? validateSearchDateRange(
  String? startDate,
  String? endDate,
) {
  final startTrim = startDate?.trim() ?? '';
  final endTrim = endDate?.trim() ?? '';
  DateTime? startDt;
  if (startTrim.isNotEmpty) {
    startDt = tryParseStrictIsoDate(startTrim);
    if (startDt == null) return PtiloSearchDateValidationIssue.invalidFormat;
  }
  DateTime? endDt;
  if (endTrim.isNotEmpty) {
    endDt = tryParseStrictIsoDate(endTrim);
    if (endDt == null) return PtiloSearchDateValidationIssue.invalidFormat;
  }
  if (startDt != null && endDt != null) {
    if (startDt.isAfter(endDt)) {
      return PtiloSearchDateValidationIssue.startAfterEnd;
    }
    if (endDt.difference(startDt).inDays > 366) {
      return PtiloSearchDateValidationIssue.exceedsOneYear;
    }
  }
  return null;
}

String searchDateValidationMessage(
  Translations tr,
  PtiloSearchDateValidationIssue issue,
) {
  final msg = tr.searchDatePreview;
  return switch (issue) {
    PtiloSearchDateValidationIssue.invalidFormat => msg.invalidDateFormat,
    PtiloSearchDateValidationIssue.startAfterEnd => msg.startDateAfterEndDate,
    PtiloSearchDateValidationIssue.exceedsOneYear => msg.dateRangeExceedsOneYear,
  };
}

({String title, String subtitle}) searchSortDialogHint(
  Translations tr, {
  required bool isPremium,
  required String? autoSwitchedNoticeCode,
}) {
  final msg = tr.searchDatePreview;
  final title = autoSwitchedNoticeCode != null
      ? (isPremium
            ? msg.dialogAutoSwitchedPreviewTitle
            : msg.dialogAutoSwitchedNonPremiumTitle)
      : (isPremium
            ? msg.dialogDisabledPreviewTitle
            : msg.dialogDisabledNonPremiumTitle);
  final subtitle = isPremium
      ? msg.dialogDisabledPreviewSubtitle
      : msg.dialogDisabledNonPremiumSubtitle;
  return (title: title, subtitle: subtitle);
}

String searchDisabledSortToastMessage(Translations tr, String sortKey) {
  final msg = tr.searchDatePreview;
  return normalizeSearchFilterUiSort(sortKey) == 'preview'
      ? msg.disabledPreviewToast
      : msg.disabledNonPremiumPopularToast;
}

({String title, String subtitle})? searchResultsNoticeCopy(
  Translations tr,
  String? noticeCode,
) {
  final msg = tr.searchDatePreview;
  return switch (noticeCode) {
    kPtiloNoticePopularPreviewDisabledForDate => (
      title: msg.resultsPreviewDisabledTitle,
      subtitle: msg.resultsPreviewDisabledSubtitle,
    ),
    kPtiloNoticeNonPremiumPopularFallbackForDate => (
      title: msg.resultsNonPremiumFallbackTitle,
      subtitle: msg.resultsNonPremiumFallbackSubtitle,
    ),
    _ => null,
  };
}
