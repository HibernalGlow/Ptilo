// Run with PTILO_RUST_LIB and PTILO_TELEGRAM_CHECK_DB set to an already signed-in account.
// This test reports byte counts only and does not print message identifiers or content.
import 'dart:io';

import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

typedef Data = Map<String, Object?>;

void main() {
  test(
    'live Telegram video streams keep returning range bytes concurrently',
    () async {
      final database = Platform.environment['PTILO_TELEGRAM_CHECK_DB']!;
      final library = Platform.environment['PTILO_RUST_LIB']!;
      expect(File(database).existsSync(), isTrue);
      final temp = await Directory.systemTemp.createTemp('ptilo-video-bytes-');
      final client = PtiloCoreClient(
        transport: PtiloBackendRouter(
          kotlinTransport: LoopbackPtiloTransport(),
          config: PtiloBackendRoutingConfig.singleRustFirst,
          rustTransport: PtiloRustFrbTransport(
            libraryPath: library,
            prepareHost: () async => (
              cacheDir: temp.path,
              storageSpec: database,
            ),
          ),
        ),
      );
      final http = HttpClient()..findProxy = (_) => 'DIRECT';
      final streamIds = <String>[];
      addTearDown(() async {
        http.close(force: true);
        for (final id in streamIds) {
          await client.telegramCloseVideo(id);
        }
        await client.disconnect();
        await temp.delete(recursive: true);
      });

      expect((await client.telegramStatus())['authenticated'], isTrue);
      final chats = ((await client.telegramChats())['items'] as List).cast<Data>();
      final saved = chats.firstWhere((chat) => chat['kind'] == 'saved');
      final chatId = saved['id'] as int;
      final history = await client.telegramHistory(chatId, limit: 100);
      final videos = ((history['items'] as List).cast<Data>())
          .where((item) => item['video'] is Data && item['image'] is Data)
          .take(2)
          .toList(growable: false);
      expect(videos.length, 2, reason: 'Need two video messages in Saved Messages');

      final streams = <({String url, String id})>[];
      for (final item in videos) {
        final stream = await client.telegramOpenVideo(
          chatId,
          item['id'] as int,
        );
        streamIds.add(stream.id);
        streams.add((url: stream.url, id: stream.id));
      }

      for (final stream in streams) {
        final request = await http.getUrl(Uri.parse(stream.url));
        request.headers.set(HttpHeaders.rangeHeader, 'bytes=-128');
        final response = await request.close();
        var byteCount = 0;
        await for (final chunk in response) {
          byteCount += chunk.length;
        }
        expect(response.statusCode, HttpStatus.partialContent);
        expect(response.headers.value(HttpHeaders.contentRangeHeader), isNotNull);
        expect(byteCount, 128);
      }
    },
    timeout: const Timeout(Duration(minutes: 5)),
  );
}
