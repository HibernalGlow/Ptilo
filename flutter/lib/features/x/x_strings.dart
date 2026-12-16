import 'package:flutter/widgets.dart';

final class PtiloXStrings {
  const PtiloXStrings({
    required this.title,
    required this.subtitle,
    required this.overviewTab,
    required this.homeTab,
    required this.followingTab,
    required this.searchTab,
    required this.searchPrompt,
    required this.searchPromptBody,
    required this.profileTitle,
    required this.profileTimelineTitle,
    required this.profileRefresh,
    required this.refreshCapabilities,
    required this.degradedTitle,
    required this.degradedBody,
    required this.degradedSearchHint,
    required this.sessionSectionTitle,
    required this.sessionAuthenticated,
    required this.sessionNotAuthenticated,
    required this.sessionNeedsVerification,
    required this.accountLabel,
    required this.transportLabel,
    required this.capabilitiesTitle,
    required this.capSearchPosts,
    required this.capSearchUsers,
    required this.capUserTimeline,
    required this.capLike,
    required this.capFollow,
    required this.capAvailable,
    required this.capUnavailable,
    required this.browserLoginTitle,
    required this.browserLoginNotice,
    required this.browserProfileAuto,
    required this.openBrowserButton,
    required this.importFromBrowserButton,
    required this.browserOpenedNotice,
    required this.browserImportedPrefix,
    required this.importTitle,
    required this.importNotice,
    required this.importLabel,
    required this.importHint,
    required this.importButton,
    required this.importSuccess,
    required this.syncSectionTitle,
    required this.syncNotice,
    required this.pushButton,
    required this.pullButton,
    required this.revokeButton,
    required this.pushSuccess,
    required this.pullSuccess,
    required this.revokeSuccess,
    required this.revokeConfirmTitle,
    required this.revokeConfirmBody,
    required this.revokeAlsoRemote,
    required this.searchPostsMode,
    required this.searchUsersMode,
    required this.userTimelineMode,
    required this.searchQueryLabel,
    required this.userIdLabel,
    required this.searchButton,
    required this.loadMoreButton,
    required this.noResults,
    required this.replyLabel,
    required this.signInRequiredFeedHint,
    required this.signInRequiredSearchHint,
    required this.likeAction,
    required this.unlikeAction,
    required this.followAction,
    required this.unfollowAction,
    required this.viewTimelineAction,
    required this.actionSucceeded,
    required this.errAuthRequired,
    required this.errUnavailable,
    required this.errInvalidArgument,
    required this.errSyncFailed,
    required this.errRateLimited,
    required this.errPermissionDenied,
    required this.errResultUnknown,
    required this.errCancelled,
    required this.errUnsupported,
    required this.errGeneric,
    required this.feedModeLabel,
    required this.waterfallModeLabel,
    required this.layoutDensityTooltip,
    required this.repostLabel,
    required this.expandTextLabel,
    required this.collapseTextLabel,
    required this.openDetailTooltip,
    required this.noMediaWaterfallHint,
    required this.likeMirrorFailedPrefix,
    required this.unlikeMirrorFailedPrefix,
    required this.retryMirrorAction,
  });

  final String title;
  final String subtitle;
  final String overviewTab;
  final String homeTab;
  final String followingTab;
  final String searchTab;
  final String searchPrompt;
  final String searchPromptBody;
  final String profileTitle;
  final String profileTimelineTitle;
  final String profileRefresh;
  final String refreshCapabilities;
  final String degradedTitle;
  final String degradedBody;
  final String degradedSearchHint;
  final String sessionSectionTitle;
  final String sessionAuthenticated;
  final String sessionNotAuthenticated;
  final String sessionNeedsVerification;
  final String accountLabel;
  final String transportLabel;
  final String capabilitiesTitle;
  final String capSearchPosts;
  final String capSearchUsers;
  final String capUserTimeline;
  final String capLike;
  final String capFollow;
  final String capAvailable;
  final String capUnavailable;
  final String browserLoginTitle;
  final String browserLoginNotice;
  final String browserProfileAuto;
  final String openBrowserButton;
  final String importFromBrowserButton;
  final String browserOpenedNotice;
  final String browserImportedPrefix;
  final String importTitle;
  final String importNotice;
  final String importLabel;
  final String importHint;
  final String importButton;
  final String importSuccess;
  final String syncSectionTitle;
  final String syncNotice;
  final String pushButton;
  final String pullButton;
  final String revokeButton;
  final String pushSuccess;
  final String pullSuccess;
  final String revokeSuccess;
  final String revokeConfirmTitle;
  final String revokeConfirmBody;
  final String revokeAlsoRemote;
  final String searchPostsMode;
  final String searchUsersMode;
  final String userTimelineMode;
  final String searchQueryLabel;
  final String userIdLabel;
  final String searchButton;
  final String loadMoreButton;
  final String noResults;
  final String replyLabel;
  final String signInRequiredFeedHint;
  final String signInRequiredSearchHint;
  final String likeAction;
  final String unlikeAction;
  final String followAction;
  final String unfollowAction;
  final String viewTimelineAction;
  final String actionSucceeded;
  final String errAuthRequired;
  final String errUnavailable;
  final String errInvalidArgument;
  final String errSyncFailed;
  final String errRateLimited;
  final String errPermissionDenied;
  final String errResultUnknown;
  final String errCancelled;
  final String errUnsupported;
  final String errGeneric;
  final String feedModeLabel;
  final String waterfallModeLabel;
  final String layoutDensityTooltip;
  final String repostLabel;
  final String expandTextLabel;
  final String collapseTextLabel;
  final String openDetailTooltip;
  final String noMediaWaterfallHint;
  final String likeMirrorFailedPrefix;
  final String unlikeMirrorFailedPrefix;
  final String retryMirrorAction;

  String likeMirrorFailed(String code) =>
      '$likeMirrorFailedPrefix${errorForCode(code)}';

  String unlikeMirrorFailed(String code) =>
      '$unlikeMirrorFailedPrefix${errorForCode(code)}';

  String errorForCode(String code) => switch (code) {
    'X_AUTHENTICATION_REQUIRED' => errAuthRequired,
    'X_UNAVAILABLE' => errUnavailable,
    'X_INVALID_ARGUMENT' => errInvalidArgument,
    'X_SYNC_FAILED' => errSyncFailed,
    'X_RATE_LIMITED' => errRateLimited,
    'X_PERMISSION_DENIED' => errPermissionDenied,
    'X_RESULT_UNKNOWN' => errResultUnknown,
    'X_CANCELLED' => errCancelled,
    'X_UNSUPPORTED' => errUnsupported,
    _ => errGeneric,
  };
}

const _zhStrings = PtiloXStrings(
  title: 'X',
  subtitle: '社交会话与受控查询',
  overviewTab: '我的主页',
  homeTab: '主页',
  followingTab: '正在关注',
  searchTab: '检索与动态',
  searchPrompt: '搜索 X',
  searchPromptBody: '输入关键词查找帖子或用户，也可以切换到用户动态并输入数字用户 ID。',
  profileTitle: '我的主页',
  profileTimelineTitle: '我的动态',
  profileRefresh: '刷新我的动态',
  refreshCapabilities: '刷新状态',
  degradedTitle: 'X 在线后端当前已暂停',
  degradedBody: '在线传输层暂不可用。你仍可在此导入 Cookie Editor JSON、通过 WebDAV 同步加密会话或撤销本地凭据。',
  degradedSearchHint: '当前在线后端未启用，待启用生产传输层后即可执行在线检索与互动。',
  sessionSectionTitle: '当前会话与能力',
  sessionAuthenticated: 'X 账号已验证',
  sessionNotAuthenticated: '尚未导入本地会话',
  sessionNeedsVerification: '会话已保存，等待 X 在线验证',
  accountLabel: '已验证账号',
  transportLabel: '当前传输层',
  capabilitiesTitle: '能力状态',
  capSearchPosts: '搜索帖子',
  capSearchUsers: '搜索用户',
  capUserTimeline: '用户动态',
  capLike: '点赞 / 取消点赞',
  capFollow: '关注 / 取消关注',
  capAvailable: '可用',
  capUnavailable: '不可用',
  browserLoginTitle: '系统浏览器登录与自动获取（桌面端）',
  browserLoginNotice: '参考 Pixiv 登录流：点击打开系统浏览器完成 X 登录，然后选择本机浏览器 Profile 一键提取会话（仅在 Rust 内存读取并立即加密密封，不输出明文 Cookie）。',
  browserProfileAuto: '自动检测已登录浏览器（Chrome / Arc / Dia / Firefox 等）',
  openBrowserButton: '在系统浏览器打开 X 登录',
  importFromBrowserButton: '从本机浏览器自动获取会话',
  browserOpenedNotice: '已在系统浏览器打开 X 登录页，登录完成后点击「从本机浏览器自动获取会话」。',
  browserImportedPrefix: '已自动获取 X 会话：',
  importTitle: '手动导入 Cookie Editor JSON',
  importNotice: '也支持粘贴桌面浏览器 Cookie Editor 导出的 JSON（需包含 auth_token 与 ct0）。提交后将立即封装进本机安全存储并清空输入，不写入普通设置或日志。',
  importLabel: 'Cookie Editor JSON',
  importHint: '粘贴浏览器导出的 JSON 数组...',
  importButton: '导入并保存会话',
  importSuccess: 'X 本地会话已安全导入。',
  syncSectionTitle: '跨设备加密同步与撤销',
  syncNotice: '若已配置 HTTPS WebDAV 同步，可推送或拉取加密信封以在移动端直接恢复同一会话。',
  pushButton: '推送到 WebDAV',
  pullButton: '从 WebDAV 拉取',
  revokeButton: '撤销会话',
  pushSuccess: '加密会话信封已推送到 WebDAV。',
  pullSuccess: '已从 WebDAV 恢复加密 X 会话。',
  revokeSuccess: '已清除 X 会话。',
  revokeConfirmTitle: '撤销 X 会话',
  revokeConfirmBody: '确认移除本机安全存储中的 X 会话？移除后需重新导入或从 WebDAV 拉取。',
  revokeAlsoRemote: '同时删除 WebDAV 远端加密信封',
  searchPostsMode: '帖子',
  searchUsersMode: '用户',
  userTimelineMode: '用户动态',
  searchQueryLabel: '输入关键词',
  userIdLabel: '输入数字用户 ID',
  searchButton: '查询',
  loadMoreButton: '加载更多',
  noResults: '暂无结果',
  replyLabel: '回复',
  signInRequiredFeedHint: '验证 X 账号后即可加载动态。',
  signInRequiredSearchHint: '请先在「会话与能力」页导入或拉取有效会话。',
  likeAction: '点赞',
  unlikeAction: '取消点赞',
  followAction: '关注',
  unfollowAction: '取消关注',
  viewTimelineAction: '查看动态',
  actionSucceeded: '操作已确认完成。',
  errAuthRequired: '当前没有有效 X 会话或未在所选浏览器找到已登录 X 会话，请先登录后重试。',
  errUnavailable: 'X 在线后端当前不可用，请检查网络或能力状态后重试。',
  errInvalidArgument: '输入格式无效：导入需包含 auth_token 与 ct0，用户动态需填写数字用户 ID。',
  errSyncFailed: '加密同步或安全存储操作失败，请确认已配置 HTTPS WebDAV 密码与本机安全存储权限后重试。',
  errRateLimited: '请求触发 X 频率限制，请稍后再试。',
  errPermissionDenied: '当前账号无权执行该操作，请检查账号权限或目标状态。',
  errResultUnknown: '写操作结果未能确认（连接中断或超时），已禁止自动重放，请先手动核对 X 状态后再决定是否重试。',
  errCancelled: '请求已取消。',
  errUnsupported: '当前平台或阶段不支持该 X 操作。',
  errGeneric: 'X 请求未能完成，请检查当前能力与会话状态后重试。',
  feedModeLabel: '信息流',
  waterfallModeLabel: '瀑布流',
  layoutDensityTooltip: '布局与密度',
  repostLabel: '转发',
  expandTextLabel: '展开全文',
  collapseTextLabel: '收起',
  openDetailTooltip: '查看详情',
  noMediaWaterfallHint: '当前动态暂无图片或视频，已展示全部帖子卡片。',
  likeMirrorFailedPrefix: '已本地保存点赞，但同步到 X 失败：',
  unlikeMirrorFailedPrefix: '已本地取消点赞，但同步到 X 失败：',
  retryMirrorAction: '重试同步',
);

const _enStrings = PtiloXStrings(
  title: 'X',
  subtitle: 'Social session & controlled queries',
  overviewTab: 'Profile',
  homeTab: 'Home',
  followingTab: 'Following',
  searchTab: 'Search & timeline',
  searchPrompt: 'Search X',
  searchPromptBody: 'Enter a keyword to find posts or people, or switch to Timeline and enter a numeric user ID.',
  profileTitle: 'My profile',
  profileTimelineTitle: 'My posts',
  profileRefresh: 'Refresh my posts',
  refreshCapabilities: 'Refresh status',
  degradedTitle: 'X online backend is currently paused',
  degradedBody: 'Online transport is unavailable. You can still import Cookie Editor JSON, sync the encrypted session over WebDAV, or revoke local credentials.',
  degradedSearchHint: 'Online backend is disabled. Online queries and interactions will unlock once a production transport is enabled.',
  sessionSectionTitle: 'Session & capabilities',
  sessionAuthenticated: 'X account verified',
  sessionNotAuthenticated: 'No local session',
  sessionNeedsVerification: 'Session is stored and waiting for X verification',
  accountLabel: 'Verified account',
  transportLabel: 'Transport',
  capabilitiesTitle: 'Capabilities',
  capSearchPosts: 'Search posts',
  capSearchUsers: 'Search users',
  capUserTimeline: 'User timeline',
  capLike: 'Like / Unlike',
  capFollow: 'Follow / Unfollow',
  capAvailable: 'Available',
  capUnavailable: 'Unavailable',
  browserLoginTitle: 'System browser sign-in & auto-import (Desktop)',
  browserLoginNotice: 'Open X in your system browser to sign in, then pick a local browser profile to seal the session directly in Rust without exposing plaintext cookies.',
  browserProfileAuto:
      'Auto-detect signed-in browser (Chrome / Arc / Dia / Firefox)',
  openBrowserButton: 'Open X login in browser',
  importFromBrowserButton: 'Auto-import from browser',
  browserOpenedNotice: 'Opened X login in your system browser. After signing in, click "Auto-import from browser".',
  browserImportedPrefix: 'Imported X session from ',
  importTitle: 'Import Cookie Editor JSON',
  importNotice: 'Only browser Cookie Editor JSON exports (containing auth_token and ct0) are supported. Input is sealed into secure storage and cleared immediately after submission.',
  importLabel: 'Cookie Editor JSON',
  importHint: 'Paste exported JSON array...',
  importButton: 'Import session',
  importSuccess: 'X local session imported securely.',
  syncSectionTitle: 'Encrypted sync & revoke',
  syncNotice: 'With HTTPS WebDAV sync configured, push or pull the encrypted envelope to restore the same session on mobile.',
  pushButton: 'Push to WebDAV',
  pullButton: 'Pull from WebDAV',
  revokeButton: 'Revoke session',
  pushSuccess: 'Encrypted session pushed to WebDAV.',
  pullSuccess: 'Encrypted X session restored from WebDAV.',
  revokeSuccess: 'X session cleared.',
  revokeConfirmTitle: 'Revoke X session',
  revokeConfirmBody: 'Remove the stored X session from this device? You will need to import or pull it again later.',
  revokeAlsoRemote: 'Also delete encrypted envelope on WebDAV',
  searchPostsMode: 'Posts',
  searchUsersMode: 'Users',
  userTimelineMode: 'Timeline',
  searchQueryLabel: 'Enter keyword',
  userIdLabel: 'Enter numeric user ID',
  searchButton: 'Search',
  loadMoreButton: 'Load more',
  noResults: 'No results',
  replyLabel: 'replies',
  signInRequiredFeedHint: 'Verify your X account to load its timeline.',
  signInRequiredSearchHint:
      'Import or pull a valid session in Session & status first.',
  likeAction: 'Like',
  unlikeAction: 'Unlike',
  followAction: 'Follow',
  unfollowAction: 'Unfollow',
  viewTimelineAction: 'Timeline',
  actionSucceeded: 'Action confirmed.',
  errAuthRequired: 'No valid X session is active or found in the selected browser. Sign in and try again.',
  errUnavailable: 'The X online backend is currently unavailable. Check network or capability status before retrying.',
  errInvalidArgument: 'Invalid input: import requires auth_token and ct0, and timeline queries require a numeric user ID.',
  errSyncFailed: 'Encrypted sync or secure storage failed. Verify HTTPS WebDAV credentials and secure storage access, then try again.',
  errRateLimited: 'X rate limit reached. Wait a moment and try again.',
  errPermissionDenied: 'This account does not have permission for that action.',
  errResultUnknown: 'The write action outcome could not be confirmed. Automatic replay is blocked; check X before trying again.',
  errCancelled: 'Request cancelled.',
  errUnsupported: 'This X operation is not supported on this platform.',
  errGeneric:
      'The X request could not be completed. Check status and try again.',
  feedModeLabel: 'Feed',
  waterfallModeLabel: 'Waterfall',
  layoutDensityTooltip: 'Layout & density',
  repostLabel: 'reposts',
  expandTextLabel: 'Show full text',
  collapseTextLabel: 'Show less',
  openDetailTooltip: 'Open detail',
  noMediaWaterfallHint: 'Showing all posts in waterfall layout.',
  likeMirrorFailedPrefix: 'Saved locally, but syncing like to X failed: ',
  unlikeMirrorFailedPrefix: 'Removed locally, but syncing unlike to X failed: ',
  retryMirrorAction: 'Retry sync',
);

PtiloXStrings xStringsForLanguage(String languageCode) =>
    languageCode == 'zh' ? _zhStrings : _enStrings;

PtiloXStrings xStrings(BuildContext context) =>
    xStringsForLanguage(Localizations.localeOf(context).languageCode);
