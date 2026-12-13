import 'package:ptilo_flutter/workspace/ptilo_qjs_site_plugins.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

/// Ptilo 侧注册的纯 Rust 外部站点源（Boorusama 5 引擎 + Wave 4 的 4 个 HTML/JSON 源）。
///
/// 这些源只提供描述符，供设置页、源选择器与范围面板列出；真实搜索 / 详情 / 热门
/// 由 `PtiloExternalSourcesMixin` 经 `ptiloResolveRustEngineForSource` 直连
/// `ptilo-engine::external_sites`。非 live 后端时返回空结果。
final class PtiloRustExternalSource implements ContentSource {
  const PtiloRustExternalSource(this.descriptor);

  @override
  final ContentSourceDescriptor descriptor;

  @override
  TranslatedSiteQuery translateQuery(
    SourceSearchQuery query, {
    SourceSiteCredentials? credentials,
  }) {
    final custom = credentials?.customBaseUrl.trim() ?? '';
    final base = custom.isNotEmpty ? custom : descriptor.baseUrl;
    return TranslatedSiteQuery(
      sourceId: descriptor.id,
      effectiveBaseUrl: base,
      wireQuery: query.query.trim(),
      requestPreview: 'booru.search → ${descriptor.id} @ $base',
      notes: const ['由 ptilo-engine Rust 内核执行'],
    );
  }

  @override
  Future<SourceSearchResult> search(
    SourceSearchQuery query, {
    SourceSiteCredentials? credentials,
  }) async => SourceSearchResult(
    sourceId: descriptor.id,
    translated: translateQuery(query, credentials: credentials),
    works: const [],
  );

  @override
  Future<List<String>> autocompleteTags(
    String prefix, {
    int limit = 10,
  }) async => const [];

  @override
  Future<MediaWork?> fetchWorkDetail(String workId) async => null;
}

const String _origin = 'ptilo';

ContentSourceDescriptor _booru({
  required String id,
  required String name,
  required String baseUrl,
  required String description,
  required int accent,
  bool credentials = false,
  bool nsfw = false,
  bool autocomplete = true,
}) => ContentSourceDescriptor(
  id: id,
  displayName: name,
  category: ContentSourceCategory.booru,
  baseUrl: baseUrl,
  originProvider: _origin,
  description: description,
  capabilities: ProviderCapabilities(
    tagAutocomplete: autocomplete
        ? CapabilitySupport.native
        : CapabilitySupport.unsupported,
    md5Deduplication: CapabilitySupport.emulated,
    requiresCredentials: credentials,
  ),
  accentColorHex: accent,
  defaultNsfw: nsfw,
);

/// Sources available even when the host does not register Prisma.
final List<ContentSourceDescriptor> ptiloRustExternalDescriptors = [
  _booru(
    id: 'danbooru',
    name: 'Danbooru',
    baseUrl: 'https://danbooru.donmai.us',
    description: 'Danbooru JSON API',
    accent: 0xFF2D6A4F,
  ),
  _booru(
    id: 'gelbooru',
    name: 'Gelbooru',
    baseUrl: 'https://gelbooru.com',
    description: 'Gelbooru',
    accent: 0xFF3E79BD,
  ),
  _booru(
    id: 'safebooru',
    name: 'Safebooru',
    baseUrl: 'https://safebooru.org',
    description: 'Safebooru DAPI',
    accent: 0xFF4F9D69,
  ),
  _booru(
    id: 'yandere',
    name: 'Yande.re',
    baseUrl: 'https://yande.re',
    description: 'Yande.re Moebooru JSON API',
    accent: 0xFF7D69BE,
  ),
  _booru(
    id: 'zerochan',
    name: 'Zerochan',
    baseUrl: 'https://www.zerochan.net',
    description: 'Zerochan 高清动漫壁纸 / 角色图（Rust 引擎）',
    accent: 0xFF5B8DEF,
    autocomplete: false,
  ),
  _booru(
    id: 'sankaku',
    name: 'Sankaku',
    baseUrl: 'https://capi-v2.sankakucomplex.com',
    description: 'Sankaku REST v2（可选 Bearer 登录，Rust 引擎）',
    accent: 0xFFF59E0B,
    nsfw: true,
  ),
  _booru(
    id: 'philomena',
    name: 'Derpibooru',
    baseUrl: 'https://derpibooru.org',
    description: 'Philomena 系（Derpibooru / Furbooru，可改镜像，Rust 引擎）',
    accent: 0xFF6D9EEB,
  ),
  _booru(
    id: 'szurubooru',
    name: 'Szurubooru',
    baseUrl: 'http://localhost:8080',
    description: '自托管 Szurubooru（需在设置中填写地址与 Token）',
    accent: 0xFF8E7CC3,
    credentials: true,
  ),
  _booru(
    id: 'hydrus',
    name: 'Hydrus',
    baseUrl: 'http://127.0.0.1:45869',
    description: '本地 Hydrus Network Client API（需 Access Key）',
    accent: 0xFF4F9D69,
    credentials: true,
    autocomplete: false,
  ),
  _booru(
    id: 'rule34us',
    name: 'Rule34.us',
    baseUrl: 'https://rule34.us',
    description: 'Rule34.us 网页抓取（Rust 引擎）',
    accent: 0xFF7FB069,
    nsfw: true,
    autocomplete: false,
  ),
  _booru(
    id: 'paheal',
    name: 'Paheal',
    baseUrl: 'https://rule34.paheal.net',
    description: 'Rule34 Paheal（Shimmie）网页抓取（Rust 引擎）',
    accent: 0xFF2E7D32,
    nsfw: true,
    autocomplete: false,
  ),
  _booru(
    id: 'arena',
    name: 'Are.na',
    baseUrl: 'https://api.are.na/v2',
    description: 'Are.na 频道与块（关键词搜索频道，Rust 引擎）',
    accent: 0xFF555555,
    autocomplete: false,
  ),
  _booru(
    id: 'fapello',
    name: 'Fapello',
    baseUrl: 'https://fapello.com',
    description: 'Fapello 按模特浏览：搜索词填模特 slug（Rust 引擎）',
    accent: 0xFFD6336C,
    nsfw: true,
    autocomplete: false,
  ),
];

/// 幂等注册：优先保留已有源（如 Prisma / 内置描述符），并自动补全全部内置 QuickJS 站点插件。
List<ContentSource> registerPtiloRustSources(ContentSourceRegistry registry) {
  final added = <ContentSource>[
    for (final d in ptiloRustExternalDescriptors)
      if (registry.byId(d.id) == null) PtiloRustExternalSource(d),
  ];
  final addedIds = {for (final s in added) s.descriptor.id};
  for (final plugin in ptiloSiteManifests.keys) {
    final d = plugin.descriptor;
    if (registry.byId(d.id) == null && addedIds.add(d.id)) {
      added.add(PtiloRustExternalSource(d));
    }
  }
  if (added.isNotEmpty) registry.registerAll(added);
  return added;
}
