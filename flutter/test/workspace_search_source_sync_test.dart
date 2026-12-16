import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/shell/ptilo_site_archetype.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher_state.dart';
import 'package:ptilo_flutter/workspace/ptilo_interactive_workspace.dart';
import 'package:ptilo_flutter/workspace/ptilo_rust_external_sources.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

void main() {
  late ContentSourceRegistry registry;

  setUp(() {
    registry = ContentSourceRegistry.instance;
    registerPtiloRustSources(registry);
  });

  PtiloWorkspaceDef templateWorkspace(String id) {
    final tpl = kPtiloQuickSiteTemplates.firstWhere((e) => e.id == id);
    return PtiloWorkspaceDef.fromSiteTemplate(tpl);
  }

  group('resolvePtiloWorkspaceSearchSourceId', () {
    test('single-site external workspaces ignore polluted pixiv session', () {
      const polluted = <String, Object?>{'activeSearchSourceId': 'pixiv'};

      expect(
        resolvePtiloWorkspaceSearchSourceId(
          workspace: templateWorkspace('danbooru'),
          sourceRegistry: registry,
          session: polluted,
        ),
        'danbooru',
      );
      expect(
        resolvePtiloWorkspaceSearchSourceId(
          workspace: templateWorkspace('gelbooru'),
          sourceRegistry: registry,
          session: polluted,
        ),
        'gelbooru',
      );
      expect(
        resolvePtiloWorkspaceSearchSourceId(
          workspace: templateWorkspace('aibooru'),
          sourceRegistry: registry,
          session: polluted,
        ),
        'aibooru',
      );
      expect(
        resolvePtiloWorkspaceSearchSourceId(
          workspace: templateWorkspace('pawchive'),
          sourceRegistry: registry,
          session: polluted,
        ),
        'pawchive',
      );
      expect(
        resolvePtiloWorkspaceSearchSourceId(
          workspace: templateWorkspace('kemono'),
          sourceRegistry: registry,
          session: polluted,
        ),
        'kemono',
      );
    });

    test('normalizes booru.* prefix even when workspace has no plugin home', () {
      expect(
        resolvePtiloWorkspaceSearchSourceId(
          workspace: templateWorkspace('yandere'),
          sourceRegistry: registry,
        ),
        'yandere',
      );
    });

    test('pixiv workspace resolves to pixiv and standalone sites return null', () {
      expect(
        resolvePtiloWorkspaceSearchSourceId(
          workspace: templateWorkspace('ptilo'),
          sourceRegistry: registry,
        ),
        'pixiv',
      );
      expect(
        resolvePtiloWorkspaceSearchSourceId(
          workspace: templateWorkspace('telegram'),
          sourceRegistry: registry,
        ),
        isNull,
      );
      expect(
        resolvePtiloWorkspaceSearchSourceId(
          workspace: templateWorkspace('x'),
          sourceRegistry: registry,
        ),
        isNull,
      );
    });

    test('multi-source workspace restores valid saved source and rejects pixiv if unbound', () {
      const multiBooru = PtiloWorkspaceDef(
        id: 'booruflow',
        name: 'BooruFlow',
        providers: [
          {'providerId': 'danbooru_v2', 'instanceId': 'booru.danbooru', 'enabled': true},
          {'providerId': 'gelbooru_dapi', 'instanceId': 'booru.gelbooru', 'enabled': true},
        ],
        defaultGalleryScope: PtiloWorkspaceGalleryScopes.allEnabled,
        defaultSearchInstanceId: 'booru.danbooru',
      );

      expect(
        resolvePtiloWorkspaceSearchSourceId(
          workspace: multiBooru,
          sourceRegistry: registry,
          session: const {'activeSearchSourceId': 'pixiv'},
        ),
        'all_prisma',
      );
      expect(
        resolvePtiloWorkspaceSearchSourceId(
          workspace: multiBooru,
          sourceRegistry: registry,
          session: const {'activeSearchSourceId': 'gelbooru'},
        ),
        'gelbooru',
      );
    });
  });
}
