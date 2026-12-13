import 'package:venire_source_contracts/venire_source_contracts.dart';

import 'ptilo_qjs_aibooru.dart';
import 'ptilo_qjs_anime_pictures.dart';
import 'ptilo_qjs_arena.dart';
import 'ptilo_qjs_coomer.dart';
import 'ptilo_qjs_danbooru.dart';
import 'ptilo_qjs_e621.dart';
import 'ptilo_qjs_eshuushuu.dart';
import 'ptilo_qjs_fapello.dart';
import 'ptilo_qjs_gelbooru.dart';
import 'ptilo_qjs_hybooru.dart';
import 'ptilo_qjs_hydrus.dart';
import 'ptilo_qjs_kemono.dart';
import 'ptilo_qjs_konachan.dart';
import 'ptilo_qjs_nozomi.dart';
import 'ptilo_qjs_paheal.dart';
import 'ptilo_qjs_pawchive.dart';
import 'ptilo_qjs_philomena.dart';
import 'ptilo_qjs_realbooru.dart';
import 'ptilo_qjs_rule34.dart';
import 'ptilo_qjs_rule34us.dart';
import 'ptilo_qjs_safebooru.dart';
import 'ptilo_qjs_sankaku.dart';
import 'ptilo_qjs_shimmie2.dart';
import 'ptilo_qjs_szurubooru.dart';
import 'ptilo_qjs_wallhaven.dart';
import 'ptilo_qjs_yandere.dart';
import 'ptilo_qjs_zerochan.dart';

const ptiloSiteManifests = {
  kPtiloDanbooruQjsPlugin: danbooruQjsManifest,
  kPtiloPawchiveQjsPlugin: pawchiveQjsManifest,
  kPtiloGelbooruQjsPlugin: gelbooruQjsManifest,
  kPtiloYandereQjsPlugin: yandereQjsManifest,
  kPtiloKonachanQjsPlugin: konachanQjsManifest,
  kPtiloAibooruQjsPlugin: aibooruQjsManifest,
  kPtiloSafebooruQjsPlugin: safebooruQjsManifest,
  kPtiloRule34QjsPlugin: rule34QjsManifest,
  kPtiloRealbooruQjsPlugin: realbooruQjsManifest,
  kPtiloE621QjsPlugin: e621QjsManifest,
  kPtiloWallhavenQjsPlugin: wallhavenQjsManifest,
  kPtiloAnimePicturesQjsPlugin: animePicturesQjsManifest,
  kPtiloKemonoQjsPlugin: kemonoQjsManifest,
  kPtiloCoomerQjsPlugin: coomerQjsManifest,
  kPtiloZerochanQjsPlugin: zerochanQjsManifest,
  kPtiloSankakuQjsPlugin: sankakuQjsManifest,
  kPtiloPhilomenaQjsPlugin: philomenaQjsManifest,
  kPtiloSzurubooruQjsPlugin: szurubooruQjsManifest,
  kPtiloHydrusQjsPlugin: hydrusQjsManifest,
  kPtiloShimmie2QjsPlugin: shimmie2QjsManifest,
  kPtiloEshuushuuQjsPlugin: eshuushuuQjsManifest,
  kPtiloNozomiQjsPlugin: nozomiQjsManifest,
  kPtiloHybooruQjsPlugin: hybooruQjsManifest,
  kPtiloRule34UsQjsPlugin: rule34usQjsManifest,
  kPtiloPahealQjsPlugin: pahealQjsManifest,
  kPtiloArenaQjsPlugin: arenaQjsManifest,
  kPtiloFapelloQjsPlugin: fapelloQjsManifest,
};

/// 注册 Ptilo 内置的 QuickJS 站点插件（共享 Rossi 唯一 `rquickjs` 运行时）：
/// 覆盖全部 21 类外站引擎（共 27 个内置站点插件，涵盖 15 个预设外站与 13 个长尾引擎）。
///
/// 所有站点域名均由 `ContentSourceRegistry` / 用户自定义镜像通过 `args.baseUrl` 传入，
/// 脚本内不硬编码第三方镜像地址。
void registerPtiloBuiltInQjsSitePlugins([
  VenireQjsSitePluginRegistry? registry,
]) {
  final target = registry ?? VenireQjsSitePluginRegistry.instance;
  for (final plugin in ptiloSiteManifests.keys) {
    if (!target.hasPluginForSource(plugin.sourceId)) target.register(plugin);
  }
}

const kPtiloGelbooruQjsPlugin = VenireQjsSitePlugin(
  pluginId: 'ptilo.site.gelbooru',
  sourceId: 'gelbooru',
  runtimeName: 'ptilo_site_gelbooru',
  version: gelbooruQjsVersion,
  archetype: 'booru',
  aliases: ['gelbooru', 'booru.gelbooru'],
  supportsAutocomplete: true,
  supportsComments: true,
  descriptor: ContentSourceDescriptor(
    id: 'gelbooru',
    displayName: 'Gelbooru',
    category: ContentSourceCategory.booru,
    baseUrl: '',
    originProvider: 'ptilo_qjs',
    description: 'Gelbooru',
    capabilities: ProviderCapabilities(
      tagSearch: CapabilitySupport.native,
      tagAutocomplete: CapabilitySupport.native,
    ),
  ),
  bundleJs: gelbooruQjsBundle,
);

const VenireQjsSitePlugin kPtiloDanbooruQjsPlugin = VenireQjsSitePlugin(
  pluginId: 'ptilo.site.danbooru',
  sourceId: 'danbooru',
  runtimeName: 'ptilo_site_danbooru',
  version: danbooruQjsVersion,
  archetype: 'booru',
  aliases: ['danbooru', 'booru.danbooru'],
  supportsPopular: true,
  supportsAutocomplete: true,
  descriptor: ContentSourceDescriptor(
    id: 'danbooru',
    displayName: 'Danbooru',
    category: ContentSourceCategory.booru,
    baseUrl: '',
    originProvider: 'ptilo_qjs',
    description: 'Danbooru QuickJS 站点适配器（共享 Rossi rquickjs 引擎）',
    capabilities: ProviderCapabilities(
      tagSearch: CapabilitySupport.native,
      tagAutocomplete: CapabilitySupport.native,
      ranking: CapabilitySupport.native,
      md5Deduplication: CapabilitySupport.native,
    ),
  ),
  bundleJs: danbooruQjsBundle,
);

const kPtiloPawchiveQjsPlugin = VenireQjsSitePlugin(
  pluginId: 'ptilo.site.pawchive',
  sourceId: 'pawchive',
  runtimeName: 'ptilo_site_pawchive',
  version: pawchiveQjsVersion,
  archetype: 'creator_archive',
  aliases: ['pawchive', 'pawarchive'],
  supportsPopular: true,
  supportsRemoteFavorite: true,
  supportsRemoteFollow: true,
  supportsComments: true,
  supportsRelated: true,
  descriptor: ContentSourceDescriptor(
    id: 'pawchive',
    displayName: 'Pawchive',
    category: ContentSourceCategory.creatorArchive,
    baseUrl: '',
    originProvider: 'ptilo_qjs',
    description: 'Pawchive 创作者归档 QuickJS 站点适配器（共享 Rossi rquickjs 引擎）',
    capabilities: ProviderCapabilities(
      tagSearch: CapabilitySupport.native,
      tagAutocomplete: CapabilitySupport.unsupported,
      creatorArchives: CapabilitySupport.native,
      multiAttachments: CapabilitySupport.native,
      ranking: CapabilitySupport.native,
    ),
  ),
  bundleJs: pawchiveQjsBundle,
);

const kPtiloYandereQjsPlugin = VenireQjsSitePlugin(
  pluginId: 'ptilo.site.yandere',
  sourceId: 'yandere',
  runtimeName: 'ptilo_site_yandere',
  version: yandereQjsVersion,
  archetype: 'booru',
  aliases: ['yandere', 'booru.yandere'],
  supportsPopular: true,
  supportsAutocomplete: true,
  descriptor: ContentSourceDescriptor(
    id: 'yandere',
    displayName: 'Yande.re',
    category: ContentSourceCategory.booru,
    baseUrl: '',
    originProvider: 'ptilo_qjs',
    description: 'Yande.re Moebooru QuickJS 站点适配器',
    capabilities: ProviderCapabilities(
      tagSearch: CapabilitySupport.native,
      tagAutocomplete: CapabilitySupport.native,
      ranking: CapabilitySupport.native,
      md5Deduplication: CapabilitySupport.native,
    ),
  ),
  bundleJs: yandereQjsBundle,
);

const kPtiloKonachanQjsPlugin = VenireQjsSitePlugin(
  pluginId: 'ptilo.site.konachan',
  sourceId: 'konachan',
  runtimeName: 'ptilo_site_konachan',
  version: konachanQjsVersion,
  archetype: 'booru',
  aliases: ['konachan', 'booru.konachan', 'konachan_com', 'booru.konachan_com'],
  supportsPopular: true,
  supportsAutocomplete: true,
  descriptor: ContentSourceDescriptor(
    id: 'konachan',
    displayName: 'Konachan',
    category: ContentSourceCategory.booru,
    baseUrl: '',
    originProvider: 'ptilo_qjs',
    description: 'Konachan Moebooru QuickJS 站点适配器',
    capabilities: ProviderCapabilities(
      tagSearch: CapabilitySupport.native,
      tagAutocomplete: CapabilitySupport.native,
      ranking: CapabilitySupport.native,
      md5Deduplication: CapabilitySupport.native,
    ),
  ),
  bundleJs: konachanQjsBundle,
);

const kPtiloAibooruQjsPlugin = VenireQjsSitePlugin(
  pluginId: 'ptilo.site.aibooru',
  sourceId: 'aibooru',
  runtimeName: 'ptilo_site_aibooru',
  version: aibooruQjsVersion,
  archetype: 'booru',
  aliases: ['aibooru', 'booru.aibooru'],
  supportsPopular: true,
  supportsAutocomplete: true,
  descriptor: ContentSourceDescriptor(
    id: 'aibooru',
    displayName: 'AIBooru',
    category: ContentSourceCategory.booru,
    baseUrl: '',
    originProvider: 'ptilo_qjs',
    description: 'AIBooru Danbooru v2 QuickJS 站点适配器',
    capabilities: ProviderCapabilities(
      tagSearch: CapabilitySupport.native,
      tagAutocomplete: CapabilitySupport.native,
      ranking: CapabilitySupport.native,
      md5Deduplication: CapabilitySupport.native,
    ),
  ),
  bundleJs: aibooruQjsBundle,
);

const kPtiloSafebooruQjsPlugin = VenireQjsSitePlugin(
  pluginId: 'ptilo.site.safebooru',
  sourceId: 'safebooru',
  runtimeName: 'ptilo_site_safebooru',
  version: safebooruQjsVersion,
  archetype: 'booru',
  aliases: ['safebooru', 'booru.safebooru', 'tbib', 'booru.tbib'],
  supportsAutocomplete: true,
  descriptor: ContentSourceDescriptor(
    id: 'safebooru',
    displayName: 'Safebooru',
    category: ContentSourceCategory.booru,
    baseUrl: '',
    originProvider: 'ptilo_qjs',
    description: 'Safebooru DAPI QuickJS 站点适配器',
    capabilities: ProviderCapabilities(
      tagSearch: CapabilitySupport.native,
      tagAutocomplete: CapabilitySupport.native,
      md5Deduplication: CapabilitySupport.native,
    ),
  ),
  bundleJs: safebooruQjsBundle,
);

const kPtiloRule34QjsPlugin = VenireQjsSitePlugin(
  pluginId: 'ptilo.site.rule34',
  sourceId: 'rule34',
  runtimeName: 'ptilo_site_rule34',
  version: rule34QjsVersion,
  archetype: 'booru',
  aliases: ['rule34', 'booru.rule34'],
  supportsAutocomplete: true,
  descriptor: ContentSourceDescriptor(
    id: 'rule34',
    displayName: 'Rule34',
    category: ContentSourceCategory.booru,
    baseUrl: '',
    originProvider: 'ptilo_qjs',
    description: 'Rule34 DAPI QuickJS 站点适配器',
    capabilities: ProviderCapabilities(
      tagSearch: CapabilitySupport.native,
      tagAutocomplete: CapabilitySupport.native,
      md5Deduplication: CapabilitySupport.native,
    ),
  ),
  bundleJs: rule34QjsBundle,
);

const kPtiloRealbooruQjsPlugin = VenireQjsSitePlugin(
  pluginId: 'ptilo.site.realbooru',
  sourceId: 'realbooru',
  runtimeName: 'ptilo_site_realbooru',
  version: realbooruQjsVersion,
  archetype: 'booru',
  aliases: ['realbooru', 'booru.realbooru'],
  descriptor: ContentSourceDescriptor(
    id: 'realbooru',
    displayName: 'Realbooru',
    category: ContentSourceCategory.booru,
    baseUrl: '',
    originProvider: 'ptilo_qjs',
    description: 'Realbooru DAPI QuickJS 站点适配器',
    capabilities: ProviderCapabilities(
      tagSearch: CapabilitySupport.native,
      tagAutocomplete: CapabilitySupport.unsupported,
      md5Deduplication: CapabilitySupport.native,
    ),
  ),
  bundleJs: realbooruQjsBundle,
);

const kPtiloE621QjsPlugin = VenireQjsSitePlugin(
  pluginId: 'ptilo.site.e621',
  sourceId: 'e621',
  runtimeName: 'ptilo_site_e621',
  version: e621QjsVersion,
  archetype: 'booru',
  aliases: ['e621', 'booru.e621', 'e926', 'booru.e926'],
  supportsPopular: true,
  supportsAutocomplete: true,
  descriptor: ContentSourceDescriptor(
    id: 'e621',
    displayName: 'e621 / e926',
    category: ContentSourceCategory.booru,
    baseUrl: '',
    originProvider: 'ptilo_qjs',
    description: 'e621 / e926 QuickJS 站点适配器',
    capabilities: ProviderCapabilities(
      tagSearch: CapabilitySupport.native,
      tagAutocomplete: CapabilitySupport.native,
      ranking: CapabilitySupport.native,
      md5Deduplication: CapabilitySupport.native,
    ),
  ),
  bundleJs: e621QjsBundle,
);

const kPtiloWallhavenQjsPlugin = VenireQjsSitePlugin(
  pluginId: 'ptilo.site.wallhaven',
  sourceId: 'wallhaven',
  runtimeName: 'ptilo_site_wallhaven',
  version: wallhavenQjsVersion,
  archetype: 'booru',
  aliases: ['wallhaven', 'booru.wallhaven'],
  supportsPopular: true,
  descriptor: ContentSourceDescriptor(
    id: 'wallhaven',
    displayName: 'Wallhaven',
    category: ContentSourceCategory.booru,
    baseUrl: '',
    originProvider: 'ptilo_qjs',
    description: 'Wallhaven API v1 QuickJS 站点适配器',
    capabilities: ProviderCapabilities(
      tagSearch: CapabilitySupport.native,
      tagAutocomplete: CapabilitySupport.unsupported,
      ranking: CapabilitySupport.native,
    ),
  ),
  bundleJs: wallhavenQjsBundle,
);

const kPtiloAnimePicturesQjsPlugin = VenireQjsSitePlugin(
  pluginId: 'ptilo.site.anime_pictures',
  sourceId: 'anime_pictures',
  runtimeName: 'ptilo_site_anime_pictures',
  version: animePicturesQjsVersion,
  archetype: 'booru',
  aliases: ['anime_pictures', 'booru.anime_pictures'],
  descriptor: ContentSourceDescriptor(
    id: 'anime_pictures',
    displayName: 'Anime-Pictures',
    category: ContentSourceCategory.booru,
    baseUrl: '',
    originProvider: 'ptilo_qjs',
    description: 'Anime-Pictures API v3 QuickJS 站点适配器',
    capabilities: ProviderCapabilities(
      tagSearch: CapabilitySupport.native,
      tagAutocomplete: CapabilitySupport.unsupported,
      md5Deduplication: CapabilitySupport.native,
    ),
  ),
  bundleJs: animePicturesQjsBundle,
);

const kPtiloKemonoQjsPlugin = VenireQjsSitePlugin(
  pluginId: 'ptilo.site.kemono',
  sourceId: 'kemono',
  runtimeName: 'ptilo_site_kemono',
  version: kemonoQjsVersion,
  archetype: 'creator_archive',
  aliases: ['kemono', 'prisma.kemono'],
  supportsPopular: true,
  supportsRemoteFavorite: true,
  supportsRemoteFollow: true,
  supportsComments: true,
  supportsRelated: true,
  descriptor: ContentSourceDescriptor(
    id: 'kemono',
    displayName: 'Kemono',
    category: ContentSourceCategory.creatorArchive,
    baseUrl: '',
    originProvider: 'ptilo_qjs',
    description: 'Kemono 创作者归档 QuickJS 站点适配器',
    capabilities: ProviderCapabilities(
      tagSearch: CapabilitySupport.native,
      tagAutocomplete: CapabilitySupport.unsupported,
      creatorArchives: CapabilitySupport.native,
      multiAttachments: CapabilitySupport.native,
      ranking: CapabilitySupport.native,
    ),
  ),
  bundleJs: kemonoQjsBundle,
);

const kPtiloCoomerQjsPlugin = VenireQjsSitePlugin(
  pluginId: 'ptilo.site.coomer',
  sourceId: 'coomer',
  runtimeName: 'ptilo_site_coomer',
  version: coomerQjsVersion,
  archetype: 'creator_archive',
  aliases: ['coomer', 'prisma.coomer'],
  supportsPopular: true,
  supportsRemoteFavorite: true,
  supportsRemoteFollow: true,
  supportsComments: true,
  supportsRelated: true,
  descriptor: ContentSourceDescriptor(
    id: 'coomer',
    displayName: 'Coomer',
    category: ContentSourceCategory.creatorArchive,
    baseUrl: '',
    originProvider: 'ptilo_qjs',
    description: 'Coomer 创作者归档 QuickJS 站点适配器',
    capabilities: ProviderCapabilities(
      tagSearch: CapabilitySupport.native,
      tagAutocomplete: CapabilitySupport.unsupported,
      creatorArchives: CapabilitySupport.native,
      multiAttachments: CapabilitySupport.native,
      ranking: CapabilitySupport.native,
    ),
  ),
  bundleJs: coomerQjsBundle,
);

const kPtiloZerochanQjsPlugin = VenireQjsSitePlugin(
  pluginId: 'ptilo.site.zerochan',
  sourceId: 'zerochan',
  runtimeName: 'ptilo_site_zerochan',
  version: zerochanQjsVersion,
  archetype: 'booru',
  aliases: ['zerochan', 'booru.zerochan'],
  supportsPopular: true,
  descriptor: ContentSourceDescriptor(
    id: 'zerochan',
    displayName: 'Zerochan',
    category: ContentSourceCategory.booru,
    baseUrl: '',
    originProvider: 'ptilo_qjs',
    description: 'Zerochan JSON QuickJS 站点适配器',
    capabilities: ProviderCapabilities(
      tagSearch: CapabilitySupport.native,
      tagAutocomplete: CapabilitySupport.unsupported,
      ranking: CapabilitySupport.native,
    ),
  ),
  bundleJs: zerochanQjsBundle,
);

const kPtiloSankakuQjsPlugin = VenireQjsSitePlugin(
  pluginId: 'ptilo.site.sankaku',
  sourceId: 'sankaku',
  runtimeName: 'ptilo_site_sankaku',
  version: sankakuQjsVersion,
  archetype: 'booru',
  aliases: ['sankaku', 'booru.sankaku'],
  supportsPopular: true,
  supportsAutocomplete: true,
  descriptor: ContentSourceDescriptor(
    id: 'sankaku',
    displayName: 'Sankaku',
    category: ContentSourceCategory.booru,
    baseUrl: '',
    originProvider: 'ptilo_qjs',
    description: 'Sankaku REST v2 QuickJS 站点适配器',
    capabilities: ProviderCapabilities(
      tagSearch: CapabilitySupport.native,
      tagAutocomplete: CapabilitySupport.native,
      ranking: CapabilitySupport.native,
      md5Deduplication: CapabilitySupport.native,
    ),
  ),
  bundleJs: sankakuQjsBundle,
);

const kPtiloPhilomenaQjsPlugin = VenireQjsSitePlugin(
  pluginId: 'ptilo.site.philomena',
  sourceId: 'philomena',
  runtimeName: 'ptilo_site_philomena',
  version: philomenaQjsVersion,
  archetype: 'booru',
  aliases: ['philomena', 'derpibooru', 'furbooru', 'booru.philomena', 'booru.derpibooru'],
  supportsPopular: true,
  supportsAutocomplete: true,
  supportsComments: true,
  descriptor: ContentSourceDescriptor(
    id: 'philomena',
    displayName: 'Philomena',
    category: ContentSourceCategory.booru,
    baseUrl: '',
    originProvider: 'ptilo_qjs',
    description: 'Philomena REST v1 QuickJS 站点适配器',
    capabilities: ProviderCapabilities(
      tagSearch: CapabilitySupport.native,
      tagAutocomplete: CapabilitySupport.native,
      ranking: CapabilitySupport.native,
    ),
  ),
  bundleJs: philomenaQjsBundle,
);

const kPtiloSzurubooruQjsPlugin = VenireQjsSitePlugin(
  pluginId: 'ptilo.site.szurubooru',
  sourceId: 'szurubooru',
  runtimeName: 'ptilo_site_szurubooru',
  version: szurubooruQjsVersion,
  archetype: 'booru',
  aliases: ['szurubooru', 'booru.szurubooru'],
  supportsAutocomplete: true,
  descriptor: ContentSourceDescriptor(
    id: 'szurubooru',
    displayName: 'Szurubooru',
    category: ContentSourceCategory.booru,
    baseUrl: '',
    originProvider: 'ptilo_qjs',
    description: 'Szurubooru 自建 REST QuickJS 站点适配器',
    capabilities: ProviderCapabilities(
      tagSearch: CapabilitySupport.native,
      tagAutocomplete: CapabilitySupport.native,
      md5Deduplication: CapabilitySupport.native,
    ),
  ),
  bundleJs: szurubooruQjsBundle,
);

const kPtiloHydrusQjsPlugin = VenireQjsSitePlugin(
  pluginId: 'ptilo.site.hydrus',
  sourceId: 'hydrus',
  runtimeName: 'ptilo_site_hydrus',
  version: hydrusQjsVersion,
  archetype: 'booru',
  aliases: ['hydrus', 'booru.hydrus'],
  descriptor: ContentSourceDescriptor(
    id: 'hydrus',
    displayName: 'Hydrus',
    category: ContentSourceCategory.booru,
    baseUrl: '',
    originProvider: 'ptilo_qjs',
    description: 'Hydrus Network 本地 API QuickJS 站点适配器',
    capabilities: ProviderCapabilities(
      tagSearch: CapabilitySupport.native,
      tagAutocomplete: CapabilitySupport.unsupported,
    ),
  ),
  bundleJs: hydrusQjsBundle,
);

const kPtiloShimmie2QjsPlugin = VenireQjsSitePlugin(
  pluginId: 'ptilo.site.shimmie2',
  sourceId: 'shimmie2',
  runtimeName: 'ptilo_site_shimmie2',
  version: shimmie2QjsVersion,
  archetype: 'booru',
  aliases: ['shimmie2', 'shimmie', 'booru.shimmie2'],
  descriptor: ContentSourceDescriptor(
    id: 'shimmie2',
    displayName: 'Shimmie2',
    category: ContentSourceCategory.booru,
    baseUrl: '',
    originProvider: 'ptilo_qjs',
    description: 'Shimmie2 XML QuickJS 站点适配器',
    capabilities: ProviderCapabilities(
      tagSearch: CapabilitySupport.native,
      tagAutocomplete: CapabilitySupport.unsupported,
      md5Deduplication: CapabilitySupport.native,
    ),
  ),
  bundleJs: shimmie2QjsBundle,
);

const kPtiloEshuushuuQjsPlugin = VenireQjsSitePlugin(
  pluginId: 'ptilo.site.eshuushuu',
  sourceId: 'eshuushuu',
  runtimeName: 'ptilo_site_eshuushuu',
  version: eshuushuuQjsVersion,
  archetype: 'booru',
  aliases: ['eshuushuu', 'e-shuushuu', 'e_shuushuu', 'booru.eshuushuu'],
  supportsAutocomplete: true,
  descriptor: ContentSourceDescriptor(
    id: 'eshuushuu',
    displayName: 'E-Shuushuu',
    category: ContentSourceCategory.booru,
    baseUrl: '',
    originProvider: 'ptilo_qjs',
    description: 'E-Shuushuu JSON v1 QuickJS 站点适配器',
    capabilities: ProviderCapabilities(
      tagSearch: CapabilitySupport.native,
      tagAutocomplete: CapabilitySupport.native,
      md5Deduplication: CapabilitySupport.native,
    ),
  ),
  bundleJs: eshuushuuQjsBundle,
);

const kPtiloNozomiQjsPlugin = VenireQjsSitePlugin(
  pluginId: 'ptilo.site.nozomi',
  sourceId: 'nozomi',
  runtimeName: 'ptilo_site_nozomi',
  version: nozomiQjsVersion,
  archetype: 'booru',
  aliases: ['nozomi', 'booru.nozomi'],
  supportsPopular: true,
  descriptor: ContentSourceDescriptor(
    id: 'nozomi',
    displayName: 'Nozomi',
    category: ContentSourceCategory.booru,
    baseUrl: '',
    originProvider: 'ptilo_qjs',
    description: 'Nozomi 二进制索引 QuickJS 站点适配器',
    capabilities: ProviderCapabilities(
      tagSearch: CapabilitySupport.native,
      tagAutocomplete: CapabilitySupport.unsupported,
      ranking: CapabilitySupport.native,
    ),
  ),
  bundleJs: nozomiQjsBundle,
);

const kPtiloHybooruQjsPlugin = VenireQjsSitePlugin(
  pluginId: 'ptilo.site.hybooru',
  sourceId: 'hybooru',
  runtimeName: 'ptilo_site_hybooru',
  version: hybooruQjsVersion,
  archetype: 'booru',
  aliases: ['hybooru', 'booru.hybooru'],
  descriptor: ContentSourceDescriptor(
    id: 'hybooru',
    displayName: 'Hybooru',
    category: ContentSourceCategory.booru,
    baseUrl: '',
    originProvider: 'ptilo_qjs',
    description: 'Hybooru 自建 JSON QuickJS 站点适配器',
    capabilities: ProviderCapabilities(
      tagSearch: CapabilitySupport.native,
      tagAutocomplete: CapabilitySupport.unsupported,
      md5Deduplication: CapabilitySupport.native,
    ),
  ),
  bundleJs: hybooruQjsBundle,
);

const kPtiloRule34UsQjsPlugin = VenireQjsSitePlugin(
  pluginId: 'ptilo.site.rule34us',
  sourceId: 'rule34us',
  runtimeName: 'ptilo_site_rule34us',
  version: rule34usQjsVersion,
  archetype: 'booru',
  aliases: ['rule34us', 'rule34_us', 'booru.rule34us', 'booru.rule34_us'],
  supportsPopular: true,
  descriptor: ContentSourceDescriptor(
    id: 'rule34us',
    displayName: 'Rule34.us',
    category: ContentSourceCategory.booru,
    baseUrl: '',
    originProvider: 'ptilo_qjs',
    description: 'Rule34.us HTML QuickJS 站点适配器',
    capabilities: ProviderCapabilities(
      tagSearch: CapabilitySupport.native,
      tagAutocomplete: CapabilitySupport.unsupported,
      ranking: CapabilitySupport.native,
    ),
  ),
  bundleJs: rule34usQjsBundle,
);

const kPtiloPahealQjsPlugin = VenireQjsSitePlugin(
  pluginId: 'ptilo.site.paheal',
  sourceId: 'paheal',
  runtimeName: 'ptilo_site_paheal',
  version: pahealQjsVersion,
  archetype: 'booru',
  aliases: ['paheal', 'rule34_paheal', 'booru.paheal', 'booru.rule34_paheal'],
  descriptor: ContentSourceDescriptor(
    id: 'paheal',
    displayName: 'Rule34 Paheal',
    category: ContentSourceCategory.booru,
    baseUrl: '',
    originProvider: 'ptilo_qjs',
    description: 'Rule34 Paheal HTML QuickJS 站点适配器',
    capabilities: ProviderCapabilities(
      tagSearch: CapabilitySupport.native,
      tagAutocomplete: CapabilitySupport.unsupported,
    ),
  ),
  bundleJs: pahealQjsBundle,
);

const kPtiloArenaQjsPlugin = VenireQjsSitePlugin(
  pluginId: 'ptilo.site.arena',
  sourceId: 'arena',
  runtimeName: 'ptilo_site_arena',
  version: arenaQjsVersion,
  archetype: 'booru',
  aliases: ['arena', 'are.na', 'are_na', 'booru.arena', 'prisma.arena'],
  descriptor: ContentSourceDescriptor(
    id: 'arena',
    displayName: 'Are.na',
    category: ContentSourceCategory.booru,
    baseUrl: '',
    originProvider: 'ptilo_qjs',
    description: 'Are.na REST v2 QuickJS 站点适配器',
    capabilities: ProviderCapabilities(
      tagSearch: CapabilitySupport.native,
      tagAutocomplete: CapabilitySupport.unsupported,
    ),
  ),
  bundleJs: arenaQjsBundle,
);

const kPtiloFapelloQjsPlugin = VenireQjsSitePlugin(
  pluginId: 'ptilo.site.fapello',
  sourceId: 'fapello',
  runtimeName: 'ptilo_site_fapello',
  version: fapelloQjsVersion,
  archetype: 'creator_archive',
  aliases: ['fapello', 'booru.fapello', 'prisma.fapello'],
  descriptor: ContentSourceDescriptor(
    id: 'fapello',
    displayName: 'Fapello',
    category: ContentSourceCategory.creatorArchive,
    baseUrl: '',
    originProvider: 'ptilo_qjs',
    description: 'Fapello QuickJS 站点适配器',
    capabilities: ProviderCapabilities(
      tagSearch: CapabilitySupport.native,
      tagAutocomplete: CapabilitySupport.unsupported,
      creatorArchives: CapabilitySupport.native,
    ),
  ),
  bundleJs: fapelloQjsBundle,
);
