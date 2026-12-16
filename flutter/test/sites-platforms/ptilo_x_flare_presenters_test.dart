import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/core/ptilo_x_client.dart';
import 'package:ptilo_flutter/features/x/presenter/x_accounts_presenter.dart';
import 'package:ptilo_flutter/features/x/presenter/x_compose_presenter.dart';
import 'package:ptilo_flutter/features/x/presenter/x_dm_presenter.dart';
import 'package:ptilo_flutter/features/x/presenter/x_home_timeline_tabs_presenter.dart';
import 'package:ptilo_flutter/features/x/presenter/x_list_presenter.dart';
import 'package:ptilo_flutter/features/x/presenter/x_notification_presenter.dart';
import 'package:ptilo_flutter/features/x/presenter/x_recommend_history_store.dart';
import 'package:ptilo_flutter/features/x/presenter/x_search_discover_presenter.dart';
import 'package:ptilo_flutter/features/x/ptilo_x_page.dart';
import 'package:ptilo_flutter/features/x/ui/x_compose_sheet.dart';
import 'package:ptilo_flutter/features/x/ui/x_notifications_view.dart';
import 'package:ptilo_flutter/features/x/ui/x_post_card.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';

import '../x_fixture.dart';

void main() {
  group('Flare-aligned X Presenters', () {
    test('XHomeTimelineTabsPresenter manages built-in and pinnable tabs', () async {
      final fixture = XFixture(authenticated: true, available: true, transport: 'xqt');
      fixture.handlers['pinnableTabs'] = (_) => {
        'items': [
          {'kind': 'list', 'id': 'list-42', 'title': 'Rust 核心圈', 'listId': 'list-42'},
          {'kind': 'tag', 'id': 'flutter', 'title': '#flutter', 'tag': 'flutter'},
        ],
      };
      fixture.handlers['listTimeline'] = (p) => {
        'items': [
          {'id': 'p-list-1', 'text': 'Hello from list ${p['listId']}'},
        ],
        'nextCursor': null,
      };

      final xClient = PtiloXClient(fixture.client, store: InMemoryXSecureStore());
      final presenter = XHomeTimelineTabsPresenter(client: xClient);
      addTearDown(presenter.dispose);

      expect(presenter.tabs.length, 6);
      expect(presenter.activeTab.kind, XHomeTabKind.forYou);

      await presenter.loadPinnableTabs();
      expect(presenter.availablePinnable.length, 2);

      final listTab = presenter.availablePinnable.first;
      presenter.togglePinTab(listTab);
      expect(presenter.tabs.any((t) => t.id == listTab.id), isTrue);

      presenter.selectTab(listTab.id);
      await Future<void>.delayed(Duration.zero);
      expect(presenter.activeTab.id, listTab.id);
      expect(presenter.activePresenter.items.single['id'], 'p-list-1');

      presenter.togglePinTab(listTab);
      expect(presenter.tabs.any((t) => t.id == listTab.id), isFalse);
      expect(presenter.activeTab.id, 'forYou');
    });

    test('XComposePresenter enforces CJK weighted length, polls, and createPost RPC', () async {
      final fixture = XFixture(authenticated: true, available: true, transport: 'xqt');
      fixture.handlers['createPost'] = (p) => {
        'id': 'post-new-1',
        'text': p['text'],
      };
      final xClient = PtiloXClient(fixture.client, store: InMemoryXSecureStore());
      final presenter = XComposePresenter(client: xClient);
      addTearDown(presenter.dispose);

      expect(presenter.canSubmit, isFalse);
      presenter.setText('你好呀');
      expect(presenter.weightedLength, 6);
      expect(presenter.canSubmit, isTrue);

      presenter.togglePoll(true);
      expect(presenter.pollEnabled, isTrue);
      expect(presenter.canSubmit, isFalse);

      presenter.setPollChoice(0, '方案 A');
      presenter.setPollChoice(1, '方案 B');
      expect(presenter.canSubmit, isTrue);

      final created = await presenter.submit();
      expect(created?['id'], 'post-new-1');
      final lastCall = fixture.calls.last;
      expect(lastCall.$1, 'createPost');
      expect(lastCall.$2['text'], '你好呀');
      expect(lastCall.$2['poll'], isA<Map>());
    });

    test('XNotificationPresenter loads notifications and refreshes unread badges', () async {
      final fixture = XFixture(authenticated: true, available: true, transport: 'xqt');
      fixture.handlers['notifications'] = (p) => {
        'items': [
          {
            'id': 'n1',
            'kind': 'like',
            'message': '有人喜欢了你的帖子',
            'createdAt': '2026-12-15T10:00:00Z',
          },
        ],
        'nextCursor': null,
      };
      fixture.handlers['badgeCount'] = (_) => {
        'notificationsUnread': 3,
        'dmUnread': 2,
      };

      final xClient = PtiloXClient(fixture.client, store: InMemoryXSecureStore());
      final presenter = XNotificationPresenter(client: xClient);
      addTearDown(presenter.dispose);

      await presenter.ensureLoaded();
      expect(presenter.items.length, 1);
      expect(presenter.items.first['id'], 'n1');

      await presenter.refreshBadges();
      expect(presenter.notificationsUnread, 3);
      expect(presenter.dmUnread, 2);
    });

    test('XListPresenter and XDmPresenter invoke Flare RPC routes', () async {
      final fixture = XFixture(authenticated: true, available: true, transport: 'xqt');
      fixture.handlers['lists'] = (_) => {
        'items': [
          {'id': 'L1', 'name': 'AI Research', 'memberCount': 12},
        ],
        'nextCursor': null,
      };
      fixture.handlers['lists.create'] = (p) => {'id': 'L2', 'name': p['name']};
      fixture.handlers['dm.inbox'] = (_) => {
        'items': [
          {'id': 'room-1', 'title': 'Alice', 'lastMessageText': 'Hi'},
        ],
        'nextCursor': null,
      };
      fixture.handlers['dm.messages'] = (_) => {
        'items': [
          {'id': 'm1', 'senderId': '2002', 'text': 'Hello!'},
        ],
        'nextCursor': null,
      };
      fixture.handlers['dm.send'] = (p) => {
        'id': 'm2',
        'senderId': '1001',
        'text': p['text'],
      };

      final xClient = PtiloXClient(fixture.client, store: InMemoryXSecureStore());
      final listPresenter = XListPresenter(client: xClient);
      final dmPresenter = XDmPresenter(client: xClient);
      addTearDown(() {
        listPresenter.dispose();
        dmPresenter.dispose();
      });

      await listPresenter.ensureLoaded();
      expect(listPresenter.lists.single['id'], 'L1');
      await listPresenter.createList(name: 'Design');
      expect(fixture.calls.any((c) => c.$1 == 'lists.create'), isTrue);

      await dmPresenter.ensureRoomsLoaded();
      expect(dmPresenter.rooms.single['id'], 'room-1');
      await dmPresenter.openRoom(dmPresenter.rooms.single);
      expect(dmPresenter.messages.single['id'], 'm1');
      await dmPresenter.sendMessage('收到');
      expect(fixture.calls.any((c) => c.$1 == 'dm.send'), isTrue);
    });

    test('XSearchDiscoverPresenter history and XAccountsPresenter slots work', () {
      final fixture = XFixture(authenticated: true, available: true, transport: 'xqt');
      final xClient = PtiloXClient(fixture.client, store: InMemoryXSecureStore());
      final discover = XSearchDiscoverPresenter(client: xClient);
      final accounts = XAccountsPresenter();
      addTearDown(() {
        discover.dispose();
        accounts.dispose();
      });

      discover.recordHistory('flutter');
      discover.recordHistory('rust');
      discover.recordHistory('Flutter');
      expect(discover.history, ['Flutter', 'rust']);
      discover.removeHistory('rust');
      expect(discover.history, ['Flutter']);
      discover.clearHistory();
      expect(discover.history, isEmpty);

      accounts.recordActiveAccount({'id': '1', 'handle': 'alpha', 'name': 'Alpha'});
      accounts.recordActiveAccount({'id': '2', 'handle': 'beta', 'name': 'Beta'});
      expect(accounts.slots.map((s) => s.handle).toList(), ['beta', 'alpha']);
      accounts.removeSlot('1');
      expect(accounts.slots.map((s) => s.handle).toList(), ['beta']);
    });

    test('XRecommendHistoryStore records, merges, deletes, and clears batches', () {
      final store = XRecommendHistoryStore();
      addTearDown(store.dispose);

      store.recordBatch(
        accountId: 'acc-1',
        tabId: 'for_you',
        tabTitle: '推荐',
        items: [
          {'id': 'p1', 'text': 'first'},
        ],
        nextCursor: 'c1',
        nowMs: 1000,
      );
      expect(store.batchesFor('acc-1', tabId: 'for_you'), hasLength(1));
      expect(store.latestBatch('acc-1', tabId: 'for_you')?.nextCursor, 'c1');

      store.recordBatch(
        accountId: 'acc-1',
        tabId: 'for_you',
        tabTitle: '推荐',
        items: [
          {'id': 'p1', 'text': 'first'},
          {'id': 'p2', 'text': 'second'},
        ],
        nextCursor: 'c2',
        mergeIntoLatest: true,
        nowMs: 2000,
      );
      expect(store.batchesFor('acc-1', tabId: 'for_you'), hasLength(1));
      expect(store.latestBatch('acc-1', tabId: 'for_you')?.items, hasLength(2));

      final batchId = store.latestBatch('acc-1', tabId: 'for_you')!.id;
      store.deleteBatch(batchId);
      expect(store.batchesFor('acc-1'), isEmpty);
    });
  });

  group('Flare-aligned X Widgets', () {
    testWidgets('XComposeSheet renders and submits post', (tester) async {
      final fixture = XFixture(authenticated: true, available: true, transport: 'xqt');
      fixture.handlers['createPost'] = (p) => {'id': 'new-99', 'text': p['text']};
      final xClient = PtiloXClient(fixture.client, store: InMemoryXSecureStore());

      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            home: Scaffold(body: XComposeSheet(client: xClient)),
          ),
        ),
      );
      await tester.enterText(find.byKey(const ValueKey('x_compose_text_field')), '测试发帖');
      await tester.pump();
      await tester.tap(find.byKey(const ValueKey('x_compose_submit_btn')));
      await tester.pumpAndSettle();

      expect(fixture.calls.any((c) => c.$1 == 'createPost'), isTrue);
    });

    testWidgets('XPostCard renders repost, poll, quote, birdwatch, and article', (tester) async {
      int? votedChoice;
      var openedArticle = false;
      final post = <String, Object?>{
        'id': 'p-rich-1',
        'authorId': 'u-1',
        'authorName': 'Alice',
        'authorHandle': 'alice',
        'authorVerified': true,
        'retweetedBy': 'Bob',
        'text': 'Rich Flare post',
        'isArticle': true,
        'articleTitle': 'Deep Dive into Venire',
        'articlePreview': 'Architecture overview',
        'poll': {
          'id': 'poll-1',
          'votingEnded': false,
          'totalVotes': 10,
          'choices': [
            {'label': 'Rust', 'count': 7},
            {'label': 'Kotlin', 'count': 3},
          ],
        },
        'quotedPost': {
          'id': 'p-q-1',
          'authorName': 'Carol',
          'authorHandle': 'carol',
          'text': 'Original quoted thought',
        },
        'birdwatchNote': {
          'title': '社区背景注释',
          'subtitle': '已核实相关来源',
        },
      };

      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: SingleChildScrollView(
              child: XPostCard(
                post: post,
                liked: false,
                retweeted: false,
                bookmarked: false,
                onVotePoll: (c) => votedChoice = c,
                onOpenArticle: () => openedArticle = true,
              ),
            ),
          ),
        ),
      );

      expect(find.text('Bob 转推了'), findsOneWidget);
      expect(find.text('Deep Dive into Venire'), findsOneWidget);
      expect(find.text('Original quoted thought'), findsOneWidget);
      expect(find.text('社区背景注释'), findsOneWidget);

      await tester.tap(find.text('Rust'));
      await tester.pump();
      expect(votedChoice, 1);

      await tester.tap(find.text('Deep Dive into Venire'));
      await tester.pump();
      expect(openedArticle, isTrue);
    });

    testWidgets('XPostCard renders built-in XPostMediaGallery when mediaSlot is omitted', (tester) async {
      int? tappedIndex;
      final post = <String, Object?>{
        'id': 'p-media-1',
        'authorId': 'u-2',
        'authorName': 'Hiyoko',
        'authorHandle': 'hykhr_numn',
        'text': 'Media post',
        'media': [
          {'kind': 'photo', 'previewUrl': 'media-preview-0.jpg', 'width': 1200, 'height': 900},
          {'kind': 'animated_gif', 'previewUrl': 'media-preview-1.jpg', 'width': 800, 'height': 800},
        ],
      };

      await tester.pumpWidget(
        MaterialApp(
          home: Scaffold(
            body: SingleChildScrollView(
              child: XPostCard(
                post: post,
                liked: false,
                retweeted: false,
                bookmarked: false,
                onTapMedia: (i) => tappedIndex = i,
              ),
            ),
          ),
        ),
      );

      expect(find.byType(XPostMediaGallery), findsOneWidget);
      expect(find.byKey(const ValueKey('x_post_media_p-media-1_0')), findsOneWidget);
      expect(find.byKey(const ValueKey('x_post_media_p-media-1_1')), findsOneWidget);
      expect(find.text('GIF'), findsOneWidget);

      await tester.tap(find.byKey(const ValueKey('x_post_media_p-media-1_1')));
      await tester.pump();
      expect(tappedIndex, 1);
    });

    testWidgets('PtiloXPage renders Flare sections & compose button when authenticated', (tester) async {
      final fixture = XFixture(authenticated: true, available: true, transport: 'xqt');
      fixture.handlers['notifications'] = (_) => {'items': <XData>[], 'nextCursor': null};
      fixture.handlers['badgeCount'] = (_) => {'notificationsUnread': 0, 'dmUnread': 0};
      final xClient = PtiloXClient(fixture.client, store: InMemoryXSecureStore());

      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            home: PtiloXPage(client: fixture.client, xClient: xClient),
          ),
        ),
      );
      await tester.pumpAndSettle();

      // 默认打开时不自动拉取 homeTimeline
      expect(fixture.calls.where((c) => c.$1 == 'homeTimeline'), isEmpty);
      expect(find.byKey(const ValueKey('x_recommend_history_btn')), findsOneWidget);
      expect(find.byKey(const ValueKey('x_compose_btn')), findsOneWidget);
      expect(find.byKey(const ValueKey('x_discover_btn')), findsOneWidget);

      await tester.tap(find.text('通知'));
      await tester.pumpAndSettle();
      expect(find.byType(XNotificationsView), findsOneWidget);
    });
  });
}
