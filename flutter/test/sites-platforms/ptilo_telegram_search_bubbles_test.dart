import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/detail/ptilo_detail_and_workspace_views.dart';
import 'package:ptilo_flutter/features/telegram/ptilo_telegram_page.dart';
import 'package:ptilo_flutter/features/telegram/i18n/strings.g.dart' as l;
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

import '../telegram_fixture.dart';

void main() {
  final strings = l.AppLocale.enUs.buildSync().ptilo;
  late TelegramFixture rpc;

  setUp(() {
    rpc = TelegramFixture();
    rpc.handlers.addAll({
      'auth.status': (_) => {'authenticated': true, 'step': null},
      'chats.list': (_) => {
        'items': [
          {'id': -10042, 'title': 'Release channel', 'kind': 'channel'},
          {'id': -10071, 'title': 'Cosplay forum', 'kind': 'forum'},
          {'id': -17, 'title': 'Orchid group', 'kind': 'group'},
        ],
      },
      'messages.history': (_) => {'items': <Map<String, Object?>>[]},
      'messages.search': (_) => {'items': <Map<String, Object?>>[]},
    });
  });

  Future<void> open(
    WidgetTester tester,
    PtiloWorkspaceController controller, {
    String? globalQuery,
    int? channelId,
    String? channelTitle,
    String? channelQuery,
    bool autoOpenSearchResultsInBubble = false,
  }) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(960, 800);
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    await tester.pumpWidget(
      MaterialApp(
        supportedLocales: const [Locale('en', 'US'), Locale('zh', 'CN')],
        localizationsDelegates: GlobalMaterialLocalizations.delegates,
        home: PtiloTelegramPage(
          client: rpc.client,
          workspaceController: controller,
          initialGlobalSearchQuery: globalQuery,
          initialChannelSearchId: channelId,
          initialChannelSearchTitle: channelTitle,
          initialChannelSearchQuery: channelQuery,
          autoOpenSearchResultsInBubble: autoOpenSearchResultsInBubble,
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  Future<void> openBubbleHost(
    WidgetTester tester,
    PtiloWorkspaceController controller,
  ) async {
    tester.view.devicePixelRatio = 1;
    tester.view.physicalSize = const Size(960, 800);
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    await tester.pumpWidget(
      MaterialApp(
        supportedLocales: const [Locale('en', 'US'), Locale('zh', 'CN')],
        localizationsDelegates: GlobalMaterialLocalizations.delegates,
        home: PtiloBubbleWorkspaceHost(
          controller: controller,
          onOpenDetail: (_) {},
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  Future<void> tap(WidgetTester tester, Finder target) async {
    await tester.tap(target);
    await tester.pumpAndSettle();
  }

  test('bubble metadata round-trips and identical scopes focus one bubble', () {
    final controller = PtiloWorkspaceController(client: rpc.client);
    addTearDown(controller.dispose);

    controller.openTelegramSearchBubble(' build notes ');
    final global = controller.bubbles.workspaces.singleWhere(
      (item) =>
          item.customKind == 'telegram_search' &&
          item.metadata['scope'] == 'global',
    );
    controller.openTelegramSearchBubble(
      'build notes',
      channelId: -10042,
      channelTitle: 'Release channel',
    );
    final channel = controller.bubbles.workspaces.singleWhere(
      (item) =>
          item.customKind == 'telegram_search' &&
          item.metadata['scope'] == 'channel',
    );
    controller.bubbles.selectWorkspace(channel.workspaceId);
    controller.openTelegramSearchBubble('build notes');

    expect(
      controller.bubbles.workspaces.where(
        (item) => item.customKind == 'telegram_search',
      ),
      hasLength(2),
    );
    expect(controller.bubbles.selectedWorkspaceId, global.workspaceId);
    expect(global.customKind, 'telegram_search');
    expect(global.metadata, containsPair('scope', 'global'));
    expect(global.metadata, containsPair('query', 'build notes'));
    final restored = WorkspaceBubbleItem.fromJson(global.toJson());
    expect(restored?.metadata, global.metadata);
    expect(channel.metadata, containsPair('chatId', '-10042'));
    expect(channel.metadata, containsPair('chatTitle', 'Release channel'));
  });

  test('selecting a saved Telegram search bubble keeps it fullscreen', () {
    final controller = PtiloWorkspaceController(client: rpc.client);
    addTearDown(controller.dispose);

    controller.openTelegramSearchBubble('release note');
    final bubble = controller.bubbles.workspaces.singleWhere(
      (item) => item.customKind == 'telegram_search',
    );
    expect(controller.bubbles.windowMode, WorkspaceWindowMode.fullscreen);

    controller.selectTelegramSearchBubble(bubble.workspaceId);

    expect(controller.bubbles.selectedWorkspaceId, bubble.workspaceId);
    expect(controller.bubbles.windowMode, WorkspaceWindowMode.fullscreen);
    expect(
      controller.bubbles.activeWorkspace?.preferredWindowMode,
      WorkspaceWindowMode.fullscreen,
    );
  });

  testWidgets('global message search saves a query with global scope', (
    tester,
  ) async {
    final controller = PtiloWorkspaceController(client: rpc.client);
    addTearDown(controller.dispose);
    await open(tester, controller);

    await tap(tester, find.byKey(const ValueKey('telegram-open-search')));
    final search = find.byKey(const ValueKey('telegram-search-input'));
    await tester.enterText(search, 'release note');
    await tester.testTextInput.receiveAction(TextInputAction.search);
    await tester.pumpAndSettle();
    await tap(tester, find.text(strings.messages));
    await tap(
      tester,
      find.byKey(const ValueKey('telegram-save-search-bubble')),
    );

    final bubble = controller.bubbles.workspaces.singleWhere(
      (item) => item.customKind == 'telegram_search',
    );
    expect(bubble.metadata['scope'], 'global');
    expect(bubble.metadata['query'], 'release note');
    expect(bubble.metadata.containsKey('chatId'), isFalse);
  });

  testWidgets('global search results automatically open a query bubble', (
    tester,
  ) async {
    rpc.handlers['messages.search'] = (params) => {
      'items': [message(81, 'release note result')],
    };
    final controller = PtiloWorkspaceController(client: rpc.client);
    addTearDown(controller.dispose);
    await open(tester, controller, autoOpenSearchResultsInBubble: true);

    await tap(tester, find.byKey(const ValueKey('telegram-open-search')));
    final search = find.byKey(const ValueKey('telegram-search-input'));
    await tester.enterText(search, 'release note');
    await tester.testTextInput.receiveAction(TextInputAction.search);
    await tester.pumpAndSettle();
    await tap(tester, find.text(strings.messages));

    final bubble = controller.bubbles.workspaces.singleWhere(
      (item) => item.customKind == 'telegram_search',
    );
    expect(bubble.metadata['scope'], 'global');
    expect(bubble.metadata['query'], 'release note');
    expect(bubble.preferredWindowMode, WorkspaceWindowMode.fullscreen);
    expect(controller.bubbles.windowMode, WorkspaceWindowMode.fullscreen);
    expect(
      rpc.calls.where((call) => call.$1 == 'messages.search').last.$2['query'],
      'release note',
    );
  });

  testWidgets('channel search results automatically open a scoped bubble', (
    tester,
  ) async {
    rpc.handlers['messages.search'] = (params) => {
      'items': [message(82, 'weekly channel result', chat: -10042)],
    };
    final controller = PtiloWorkspaceController(client: rpc.client);
    addTearDown(controller.dispose);
    await open(tester, controller, autoOpenSearchResultsInBubble: true);

    await tap(tester, find.text('Release channel'));
    await tap(tester, find.byTooltip(strings.findHere));
    final search = find.byType(TextField);
    await tester.enterText(search, 'weekly build');
    await tester.testTextInput.receiveAction(TextInputAction.search);
    await tester.pumpAndSettle();

    final bubble = controller.bubbles.workspaces.singleWhere(
      (item) => item.customKind == 'telegram_search',
    );
    expect(bubble.metadata['scope'], 'channel');
    expect(bubble.metadata['chatId'], '-10042');
    expect(bubble.metadata['query'], 'weekly build');
    expect(bubble.preferredWindowMode, WorkspaceWindowMode.fullscreen);
    expect(controller.bubbles.windowMode, WorkspaceWindowMode.fullscreen);
    await openBubbleHost(tester, controller);
    expect(find.text('weekly channel result'), findsOneWidget);
  });

  testWidgets('empty global search does not open a query bubble', (
    tester,
  ) async {
    rpc.handlers['messages.search'] = (_) => {
      'items': <Map<String, Object?>>[],
    };
    final controller = PtiloWorkspaceController(client: rpc.client);
    addTearDown(controller.dispose);
    await open(tester, controller, autoOpenSearchResultsInBubble: true);

    await tap(tester, find.byKey(const ValueKey('telegram-open-search')));
    final search = find.byKey(const ValueKey('telegram-search-input'));
    await tester.enterText(search, 'no matches');
    await tester.testTextInput.receiveAction(TextInputAction.search);
    await tester.pumpAndSettle();
    await tap(tester, find.text(strings.messages));

    expect(
      controller.bubbles.workspaces.where(
        (item) => item.customKind == 'telegram_search',
      ),
      isEmpty,
    );
  });

  testWidgets('channel search saves the signed channel identity', (
    tester,
  ) async {
    final controller = PtiloWorkspaceController(client: rpc.client);
    addTearDown(controller.dispose);
    await open(tester, controller);

    await tap(tester, find.text('Release channel'));
    await tap(tester, find.byTooltip(strings.findHere));
    await tester.enterText(find.byType(TextField), 'weekly build');
    await tester.pumpAndSettle();
    await tap(
      tester,
      find.byKey(const ValueKey('telegram-save-search-bubble')),
    );

    final bubble = controller.bubbles.workspaces.singleWhere(
      (item) => item.customKind == 'telegram_search',
    );
    expect(bubble.metadata['scope'], 'channel');
    expect(bubble.metadata['query'], 'weekly build');
    expect(bubble.metadata['chatId'], '-10042');
    expect(bubble.metadata['chatTitle'], 'Release channel');
  });

  testWidgets('forum search saves the signed forum identity', (tester) async {
    final controller = PtiloWorkspaceController(client: rpc.client);
    addTearDown(controller.dispose);
    await open(tester, controller);

    await tap(tester, find.text('Cosplay forum'));
    await tap(tester, find.byTooltip(strings.findHere));
    await tester.enterText(find.byType(TextField), 'cosplay photos');
    await tester.pumpAndSettle();
    await tap(
      tester,
      find.byKey(const ValueKey('telegram-save-search-bubble')),
    );

    final bubble = controller.bubbles.workspaces.singleWhere(
      (item) => item.customKind == 'telegram_search',
    );
    expect(bubble.metadata['scope'], 'channel');
    expect(bubble.metadata['query'], 'cosplay photos');
    expect(bubble.metadata['chatId'], '-10071');
    expect(bubble.metadata['chatTitle'], 'Cosplay forum');
  });

  testWidgets('global search bubble restores its query through Telegram', (
    tester,
  ) async {
    final controller = PtiloWorkspaceController(client: rpc.client);
    addTearDown(controller.dispose);
    controller.bubbles.openCustomWorkspace(
      workspaceId: 'telegram_search:global:release',
      displayTitle: 'release',
      customKind: 'telegram_search',
      metadata: {'scope': 'global', 'query': 'release'},
    );

    await openBubbleHost(tester, controller);

    final call = rpc.calls.singleWhere(
      (entry) => entry.$1 == 'messages.search',
    );
    expect(call.$2, {'query': 'release'});
    expect(
      controller.bubbles.workspaces.where(
        (item) => item.customKind == 'telegram_search',
      ),
      hasLength(1),
    );
  });

  testWidgets('channel search bubble restores its channel and query', (
    tester,
  ) async {
    final controller = PtiloWorkspaceController(client: rpc.client);
    addTearDown(controller.dispose);
    controller.bubbles.openCustomWorkspace(
      workspaceId: 'telegram_search:channel:-10042:weekly',
      displayTitle: 'weekly',
      customKind: 'telegram_search',
      metadata: {
        'scope': 'channel',
        'query': 'weekly',
        'chatId': '-10042',
        'chatTitle': 'Release channel',
      },
    );

    await openBubbleHost(tester, controller);

    final call = rpc.calls.singleWhere(
      (entry) => entry.$1 == 'messages.search',
    );
    expect(call.$2, {'chatId': -10042, 'query': 'weekly'});
    expect(find.text('Release channel'), findsWidgets);
  });
}
