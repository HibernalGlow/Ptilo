import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/telegram/ptilo_telegram_page.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart' as app_l10n;
import 'package:venire_telegram_ui/venire_telegram_ui.dart';

import '../telegram_fixture.dart';

void main() {
  testWidgets('message bubble requests and highlights the target message', (
    tester,
  ) async {
    final fixture = TelegramFixture();
    fixture.handlers.addAll({
      'chats.photo': (_) => {'bytes': null},
      'messages.history': (_) => {
        'items': [
          message(41, 'Nearby message'),
          message(42, 'Target Telegram message'),
          message(43, 'Following message'),
        ],
      },
    });

    await tester.pumpWidget(
      app_l10n.TranslationProvider(
        child: MaterialApp(
          home: PtiloTelegramProfilePage(
            client: fixture.client,
            chatId: -17,
            title: 'Orchid',
            kind: TelegramChatKind.group,
            initialMessageId: 42,
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    final historyCall = fixture.calls.firstWhere(
      (call) => call.$1 == 'messages.history',
    );
    expect(historyCall.$2['aroundMessageId'], 42);
    expect(find.text('Target Telegram message'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('missing target and failed history keep the bubble stable', (
    tester,
  ) async {
    final fixture = TelegramFixture();
    fixture.handlers.addAll({
      'chats.photo': (_) => {'bytes': null},
      'messages.history': (_) => throw StateError('history unavailable'),
    });

    await tester.pumpWidget(
      app_l10n.TranslationProvider(
        child: MaterialApp(
          home: PtiloTelegramProfilePage(
            client: fixture.client,
            chatId: -17,
            title: 'Orchid',
            kind: TelegramChatKind.group,
            initialMessageId: 404,
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();

    expect(
      fixture.calls
          .firstWhere((call) => call.$1 == 'messages.history')
          .$2['aroundMessageId'],
      404,
    );
    expect(find.text('Target Telegram message'), findsNothing);
    expect(tester.takeException(), isNull);
  });
}
