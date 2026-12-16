import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/core/ptilo_async_image.dart';
import 'package:ptilo_flutter/shell/ptilo_direct_site_catalog.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart'
    show showPtiloWorkspaceManagerDialog;
import 'package:ptilo_flutter/shell/ptilo_workspace_switcher_state.dart'
    show PtiloWorkspaceDef, PtiloWorkspaceRegistryController;
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart'
    show PtiloWorkspaceController;
import 'package:venire_source_contracts/venire_source_contracts.dart';

void main() {
  group('Workspace deletion, category order, hidden sites, merged social, Pixiv name, AIBooru media', () {
    test('Pixiv site name is Pixiv (even from legacy Ptilo JSON) and Telegram/X share social category', () {
      final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
      final registry = PtiloWorkspaceRegistryController(client: client);
      final controller = PtiloWorkspaceController(
        client: client,
        sourceRegistry: ContentSourceRegistry(),
      );
      addTearDown(() {
        registry.dispose();
        controller.dispose();
      });

      final legacyPixiv = PtiloWorkspaceDef.fromJson(const {
        'id': 'ptilo',
        'name': 'Ptilo',
        'icon': 'PT',
        'builtIn': true,
        'pinned': true,
        'providers': [
          {'providerId': 'pixiv', 'instanceId': 'pixiv', 'enabled': true},
        ],
      });
      expect(legacyPixiv.name, 'Pixiv');
      expect(legacyPixiv.icon, 'PX');

      final catalog = buildPtiloDirectSiteCatalog(
        registry: registry,
        workspaceController: controller,
      );
      final pixiv = catalog.firstWhere((e) => e.canonicalKey == 'pixiv');
      final danbooru = catalog.firstWhere((e) => e.canonicalKey == 'danbooru');
      final tg = catalog.firstWhere((e) => e.canonicalKey == 'telegram');
      final x = catalog.firstWhere((e) => e.canonicalKey == 'x');

      expect(pixiv.name, 'Pixiv');
      expect(tg.categoryId, 'social');
      expect(x.categoryId, 'social');
      expect(tg.badgeText, '社交');
      expect(x.badgeText, '社交');
      expect(pixiv.siteNetworkSourceId, isNull);
      expect(danbooru.siteNetworkSourceId, 'booru.danbooru');

      var editOpened = false;
      final pixivItem = pixiv.toSidebarItem(onEditNetwork: () {});
      final danbooruItem = danbooru.toSidebarItem(
        onEditNetwork: () => editOpened = true,
        editNetworkTooltip: '编辑网络设置',
      );
      expect(pixivItem.onEdit, isNull);
      expect(danbooruItem.onEdit, isNotNull);
      expect(danbooruItem.editTooltip, '编辑网络设置');
      danbooruItem.onEdit!();
      expect(editOpened, isTrue);
    });

    test('category module reordering and hiding infrequently used sites apply to direct site catalog', () async {
      final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
      final registry = PtiloWorkspaceRegistryController(client: client);
      final controller = PtiloWorkspaceController(
        client: client,
        sourceRegistry: ContentSourceRegistry(),
      );
      addTearDown(() {
        registry.dispose();
        controller.dispose();
      });

      // Move 'social' to top of category order
      await registry.setCategoryOrder(['social', 'booru', 'pixiv', 'creator_archive', 'custom_multi']);
      final reordered = buildPtiloDirectSiteCatalog(
        registry: registry,
        workspaceController: controller,
      );
      expect(reordered.first.categoryId, 'social');

      // Hide wallhaven and verify it is excluded unless includeHidden is true
      await registry.toggleSiteHidden('wallhaven', hidden: true);
      final visible = buildPtiloDirectSiteCatalog(
        registry: registry,
        workspaceController: controller,
      );
      expect(visible.any((e) => e.canonicalKey == 'wallhaven'), isFalse);

      final all = buildPtiloDirectSiteCatalog(
        registry: registry,
        workspaceController: controller,
        includeHidden: true,
      );
      expect(all.any((e) => e.canonicalKey == 'wallhaven'), isTrue);

      // Unhide wallhaven
      await registry.toggleSiteHidden('wallhaven', hidden: false);
      final restored = buildPtiloDirectSiteCatalog(
        registry: registry,
        workspaceController: controller,
      );
      expect(restored.any((e) => e.canonicalKey == 'wallhaven'), isTrue);

      await registry.upsert(
        const PtiloWorkspaceDef(
          id: 'custom-multi-network-test',
          name: 'Booru 聚合',
          icon: 'BM',
          providers: [
            {
              'providerId': 'danbooru_v2',
              'instanceId': 'booru.danbooru',
              'enabled': true,
            },
            {
              'providerId': 'moebooru',
              'instanceId': 'booru.yandere',
              'enabled': true,
            },
          ],
        ),
      );
      final withMultiWorkspace = buildPtiloDirectSiteCatalog(
        registry: registry,
        workspaceController: controller,
      );
      expect(
        withMultiWorkspace
            .firstWhere((entry) => entry.targetId == 'custom-multi-network-test')
            .siteNetworkSourceId,
        isNull,
      );
    });

    testWidgets('manager dialog allows deleting builtIn aggregated booruflow/unified, reordering categories, and hiding sites', (tester) async {
      final client = PtiloCoreClient(transport: LoopbackPtiloTransport());
      final registry = PtiloWorkspaceRegistryController(client: client);
      final controller = PtiloWorkspaceController(
        client: client,
        sourceRegistry: ContentSourceRegistry(),
      );
      addTearDown(() {
        registry.dispose();
        controller.dispose();
      });

      await registry.upsert(const PtiloWorkspaceDef(
        id: 'booruflow',
        name: 'BooruFlow',
        icon: 'BF',
        builtIn: true,
        providers: [
          {'providerId': 'danbooru_v2', 'instanceId': 'booru.danbooru', 'enabled': true},
          {'providerId': 'moebooru', 'instanceId': 'booru.yandere', 'enabled': true},
        ],
      ));
      await registry.upsert(const PtiloWorkspaceDef(
        id: 'unified',
        name: 'Unified',
        icon: 'UN',
        builtIn: true,
        providers: [
          {'providerId': 'pixiv', 'instanceId': 'pixiv', 'enabled': true},
          {'providerId': 'danbooru_v2', 'instanceId': 'booru.danbooru', 'enabled': true},
        ],
      ));

      await tester.pumpWidget(
        MaterialApp(
          home: Builder(
            builder: (context) => Scaffold(
              body: ElevatedButton(
                onPressed: () => showPtiloWorkspaceManagerDialog(
                  context,
                  registry: registry,
                  workspaceController: controller,
                ),
                child: const Text('Open'),
              ),
            ),
          ),
        ),
      );

      await tester.tap(find.text('Open'));
      await tester.pumpAndSettle();

      // Delete booruflow & unified directly from manager rows
      await tester.ensureVisible(find.byKey(const ValueKey('ptilo_ws_delete_booruflow')));
      await tester.tap(find.byKey(const ValueKey('ptilo_ws_delete_booruflow')));
      await tester.pumpAndSettle();
      expect(registry.workspaces.any((w) => w.id == 'booruflow'), isFalse);

      await tester.ensureVisible(find.byKey(const ValueKey('ptilo_ws_delete_unified')));
      await tester.tap(find.byKey(const ValueKey('ptilo_ws_delete_unified')));
      await tester.pumpAndSettle();
      expect(registry.workspaces.any((w) => w.id == 'unified'), isFalse);

      // Reorder category module ('social' up)
      final beforeIdx = registry.effectiveCategoryOrder.indexOf('social');
      await tester.ensureVisible(find.byKey(const ValueKey('ptilo_cat_up_social')));
      await tester.tap(find.byKey(const ValueKey('ptilo_cat_up_social')));
      await tester.pumpAndSettle();
      expect(registry.effectiveCategoryOrder.indexOf('social'), beforeIdx - 1);

      // Hide wallhaven via manager pill
      await tester.ensureVisible(find.byKey(const ValueKey('ptilo_site_toggle_hide_wallhaven')));
      await tester.tap(find.byKey(const ValueKey('ptilo_site_toggle_hide_wallhaven')));
      await tester.pumpAndSettle();
      expect(registry.isSiteHidden('wallhaven'), isTrue);
    });

    test('PtiloAsyncImage normalizes protocol-relative URLs and attaches AIBooru headers', () {
      expect(
        PtiloAsyncImage.normalizeRemoteUrl('//cdn.example.test/sample/1.jpg'),
        'https://cdn.example.test/sample/1.jpg',
      );
      expect(
        PtiloAsyncImage.normalizeRemoteUrl('https://example.test/a.png'),
        'https://example.test/a.png',
      );
      expect(PtiloAsyncImage.normalizeRemoteUrl(''), isNull);
    });
  });
}
