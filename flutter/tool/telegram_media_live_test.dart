// Run explicitly with flutter test --no-pub tool/telegram_media_live_test.dart.
// Requires PTILO_RUST_LIB and PTILO_TELEGRAM_CHECK_DB (an already signed-in Ptilo DB).
// Do not include private sample data, playback URLs or identifiers in test diagnostics.
import 'dart:io';
import 'dart:ui' as ui;

import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_media_player/src/controller/media_kit_runtime.dart';
import 'package:venire_media_player/venire_media_player.dart';

typedef Data = Map<String, Object?>;

void main() {
  test('live Telegram FRB works, Flutter photo decode and muted shared player', () async {
    final path = Platform.environment['PTILO_TELEGRAM_CHECK_DB']!;
    final library = Platform.environment['PTILO_RUST_LIB']!;
    expect(File(path).existsSync(), isTrue);
    final temp = await Directory.systemTemp.createTemp('ptilo-media-');
    final client = PtiloCoreClient(
      transport: PtiloBackendRouter(
        kotlinTransport: LoopbackPtiloTransport(),
        config: PtiloBackendRoutingConfig.singleRustFirst,
        rustTransport: PtiloRustFrbTransport(
          libraryPath: library,
          prepareHost: () async => (cacheDir: temp.path, storageSpec: path),
        ),
      ),
    );
    addTearDown(() async {
      await client.disconnect();
      await temp.delete(recursive: true);
    });
    expect((await client.telegramStatus())['authenticated'] == true, isTrue);
    final chats = ((await client.telegramChats())['items'] as List)
        .cast<Data>();
    final saved = chats.firstWhere((c) => c['kind'] == 'saved');
    final channel = chats.firstWhere((c) => c['kind'] == 'channel');
    initializeVenireMediaKit();
    for (final chat in [saved, channel]) {
      final chatId = chat['id'] as int;
      final page = await client.telegramHistory(chatId, limit: 100);
      final items = (page['items'] as List).cast<Data>();
      final keys = <String>{};
      var tags = 0;
      for (final m in items) {
        final work = m['work'] as Data;
        final detail = PtiloIllustDetail.fromJson(work);
        expect(keys.add(work['key'] as String), isTrue);
        expect(
          detail.summary.id == m['id'] &&
              m['chatId'] == chatId &&
              detail.caption == m['text'],
          isTrue,
        );
        if (detail.summary.tags.isNotEmpty) tags++;
      }
      var images = 0;
      var played = 0;
      for (final video in [false, true]) {
        final sample = items.where(
          (m) =>
              (m['video'] is Data) == video &&
              m['image'] is Data &&
              (m['image'] as Data)['spoiler'] == false,
        );
        if (sample.isEmpty) continue;
        final id = sample.first['id'] as int;
        for (final full in video ? [false] : [false, true]) {
          final bytes = await client.telegramMessageImage(
            chatId,
            id,
            full: full,
          );
          final codec = await ui.instantiateImageCodec(bytes);
          final image = (await codec.getNextFrame()).image;
          expect(image.width > 0 && image.height > 0, isTrue);
          image.dispose();
          codec.dispose();
          images++;
        }
        if (video) {
          final media = await client.telegramOpenVideo(chatId, id);
          try {
            final player = MpvVideoTransport(hardwareDecode: false);
            try {
              await player.open(
                media.url,
                options: const VideoOpenOptions(
                  hardwareDecode: false,
                  autoplay: false,
                  muted: true,
                  volume: 0,
                ),
              );
              await player.play();
              for (
                var attempt = 0;
                attempt < 300 && player.position.inMilliseconds < 500;
                attempt++
              ) {
                await Future<void>.delayed(const Duration(milliseconds: 100));
              }
              expect(
                player.position.inMilliseconds >= 500,
                isTrue,
                reason: 'No playback progress',
              );
              played++;
            } finally {
              await player.close();
            }
          } finally {
            await client.telegramCloseVideo(media.id);
          }
        }
      }
      // ignore: avoid_print
      print(
        'saved=${chat == saved} works=${keys.length} tagged=$tags decoded=$images played=$played',
      );
      if (chat == saved) {
        expect(images, 3);
        expect(played, 1);
      }
    }
  }, timeout: const Timeout(Duration(minutes: 5)));
}
