/// 对齐 `org.ptilo.core.contracts` 的轻量 Dart DTO 模型。
class PtiloError {
  const PtiloError({required this.code, required this.message, this.retryable = false});

  final String code;
  final String message;
  final bool retryable;

  factory PtiloError.fromJson(Map<String, dynamic> json) => PtiloError(
        code: (json['code'] ?? 'INTERNAL_ERROR').toString(),
        message: (json['message'] ?? '未知错误').toString(),
        retryable: json['retryable'] == true,
      );
}

class PtiloResponse<T> {
  const PtiloResponse({required this.ok, this.data, this.error});

  final bool ok;
  final T? data;
  final PtiloError? error;

  factory PtiloResponse.fromJson(
    Map<String, dynamic> json,
    T Function(dynamic raw) parseData,
  ) {
    final ok = json['ok'] == true;
    final rawData = json['data'];
    final rawError = json['error'];
    return PtiloResponse<T>(
      ok: ok,
      data: ok && rawData != null ? parseData(rawData) : null,
      error: rawError is Map<String, dynamic> ? PtiloError.fromJson(rawError) : null,
    );
  }
}

class AccountSummary {
  const AccountSummary({
    required this.userId,
    required this.userName,
    required this.userAccount,
    required this.isPremium,
    required this.isActive,
    this.avatarUrl = '',
  });

  final int userId;
  final String userName;
  final String userAccount;
  final bool isPremium;
  final bool isActive;
  final String avatarUrl;

  factory AccountSummary.fromJson(Map<String, dynamic> json) => AccountSummary(
        userId: (json['userId'] as num?)?.toInt() ?? 0,
        userName: (json['userName'] ?? '').toString(),
        userAccount: (json['userAccount'] ?? '').toString(),
        isPremium: json['isPremium'] == true,
        isActive: json['isActive'] == true,
        avatarUrl: (json['avatarUrl'] ?? '').toString(),
      );
}

class AuthStatus {
  const AuthStatus({
    required this.authenticated,
    this.activeAccount,
    this.totalAccounts = 0,
  });

  final bool authenticated;
  final AccountSummary? activeAccount;
  final int totalAccounts;

  factory AuthStatus.fromJson(Map<String, dynamic> json) => AuthStatus(
        authenticated: json['authenticated'] == true,
        activeAccount: json['activeAccount'] is Map<String, dynamic>
            ? AccountSummary.fromJson(json['activeAccount'] as Map<String, dynamic>)
            : null,
        totalAccounts: (json['totalAccounts'] as num?)?.toInt() ?? 0,
      );
}

class IllustSummary {
  const IllustSummary({
    required this.id,
    required this.title,
    required this.authorId,
    required this.authorName,
    required this.width,
    required this.height,
    required this.pageCount,
    required this.totalBookmarks,
    required this.isBookmarked,
    required this.tags,
    required this.previewUrl,
    this.isAi = false,
    this.isR18 = false,
  });

  final int id;
  final String title;
  final int authorId;
  final String authorName;
  final int width;
  final int height;
  final int pageCount;
  final int totalBookmarks;
  final bool isBookmarked;
  final List<String> tags;
  final String previewUrl;
  final bool isAi;
  final bool isR18;

  double get aspectRatio => height > 0 ? (width / height).clamp(0.55, 1.8) : 0.78;

  IllustSummary copyWith({bool? isBookmarked}) => IllustSummary(
        id: id,
        title: title,
        authorId: authorId,
        authorName: authorName,
        width: width,
        height: height,
        pageCount: pageCount,
        totalBookmarks: totalBookmarks,
        isBookmarked: isBookmarked ?? this.isBookmarked,
        tags: tags,
        previewUrl: previewUrl,
        isAi: isAi,
        isR18: isR18,
      );

  factory IllustSummary.fromJson(Map<String, dynamic> json) => IllustSummary(
        id: (json['id'] as num?)?.toInt() ?? 0,
        title: (json['title'] ?? '').toString(),
        authorId: (json['authorId'] as num?)?.toInt() ?? 0,
        authorName: (json['authorName'] ?? '').toString(),
        width: (json['width'] as num?)?.toInt() ?? 800,
        height: (json['height'] as num?)?.toInt() ?? 1000,
        pageCount: (json['pageCount'] as num?)?.toInt() ?? 1,
        totalBookmarks: (json['totalBookmarks'] as num?)?.toInt() ?? 0,
        isBookmarked: json['isBookmarked'] == true,
        tags: (json['tags'] as List<dynamic>? ?? const []).map((e) => e.toString()).toList(),
        previewUrl: (json['previewUrl'] ?? '').toString(),
        isAi: json['isAi'] == true,
        isR18: json['isR18'] == true,
      );
}

class PagedIllusts {
  const PagedIllusts({required this.items, this.nextCursor});

  final List<IllustSummary> items;
  final String? nextCursor;

  factory PagedIllusts.fromJson(Map<String, dynamic> json) => PagedIllusts(
        items: (json['items'] as List<dynamic>? ?? const [])
            .whereType<Map<String, dynamic>>()
            .map(IllustSummary.fromJson)
            .toList(),
        nextCursor: json['nextCursor']?.toString(),
      );
}

class TrendingTag {
  const TrendingTag({required this.tag, this.translatedName});

  final String tag;
  final String? translatedName;

  String get displayLabel =>
      (translatedName != null && translatedName!.isNotEmpty) ? '$tag · $translatedName' : tag;

  factory TrendingTag.fromJson(Map<String, dynamic> json) => TrendingTag(
        tag: (json['tag'] ?? '').toString(),
        translatedName: json['translatedName']?.toString(),
      );
}

class KeepEntry {
  const KeepEntry({required this.artworkId, required this.createdAt});

  final int artworkId;
  final int createdAt;

  factory KeepEntry.fromJson(Map<String, dynamic> json) => KeepEntry(
        artworkId: (json['artworkId'] as num?)?.toInt() ?? 0,
        createdAt: (json['createdAt'] as num?)?.toInt() ?? 0,
      );
}

class KeepStatus {
  const KeepStatus({required this.artworkId, required this.kept});

  final int artworkId;
  final bool kept;

  factory KeepStatus.fromJson(Map<String, dynamic> json) => KeepStatus(
        artworkId: (json['artworkId'] as num?)?.toInt() ?? 0,
        kept: json['kept'] == true,
      );
}

class PtiloRpcEvent {
  const PtiloRpcEvent({required this.event, required this.payload});

  final String event;
  final Map<String, dynamic> payload;
}
