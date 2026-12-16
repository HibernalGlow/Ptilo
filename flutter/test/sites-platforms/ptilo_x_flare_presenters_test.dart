import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/core/ptilo_x_client.dart';
import 'package:ptilo_flutter/features/x/presenter/x_compose_presenter.dart';
import 'package:ptilo_flutter/features/x/presenter/x_dm_presenter.dart';
import 'package:ptilo_flutter/features/x/presenter/x_home_timeline_tabs_presenter.dart';
import 'package:ptilo_flutter/features/x/presenter/x_list_presenter.dart';
import 'package:ptilo_flutter/features/x/presenter/x_notification_presenter.dart';
import 'package:ptilo_flutter/features/x/ptilo_x_page.dart';
import 'package:ptilo_flutter/features/x/ui/x_compose_sheet.dart';
import 'package:ptilo_flutter/features/x/ui/x_notifications_view.dart';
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
      // 3 CJK chars = weighted length 6
      presenter.setText('你好呀');
      expect(presenter.weightedLength, 6);
      expect(presenter.canSubmit, isTrue);

      // Enable poll: empty choices invalidate submit until >= 2 non-empty choices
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

    testWidgets('PtiloXPage renders Flare sections & compose button when authenticated', (tester) async {
      final fixture = XFixture(authenticated: true, available: true, transport: 'xqt');
      fixture.handlers['notifications'] = (_) => {'items': <XData>[], 'nextCursor': null};
      final xClient = PtiloXClient(fixture.client, store: InMemoryXSecureStore());

      await tester.pumpWidget(
        TranslationProvider(
          child: MaterialApp(
            home: PtiloXPage(client: fixture.client, xClient: xClient),
          ),
        ),
      );
      await tester.pumpAndSettle();

      expect(find.byKey(const ValueKey('x_compose_btn')), findsOneWidget);
      expect(find.byKey(const ValueKey('x_discover_btn')), findsOneWidget);
      expect(find.byKey(const ValueKey('x_manage_tabs_btn')), findsOneWidget);

      // Tap notifications segment
      await tester.tap(find.text('通知'));
      await tester.pumpAndSettle();
      expect(find.byType(XNotificationsView), findsOneWidget);
    });
  });
}
