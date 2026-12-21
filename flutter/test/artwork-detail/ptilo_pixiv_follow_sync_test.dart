import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

class _RecordingFollowTransport implements PtiloCoreTransport {
  final LoopbackPtiloTransport _inner = LoopbackPtiloTransport();
  final List<(String method, Map<String, Object?> params)> calls = [];
  bool failFollow = false;

  @override
  String get transportName => _inner.transportName;

  @override
  bool get isConnected => _inner.isConnected;

  @override
  Future<void> connect() => _inner.connect();

  @override
  Future<void> disconnect() => _inner.disconnect();

  @override
  Future<PtiloBridgeResponse> invoke(
    String method, [
    Map<String, Object?> params = const {},
  ]) async {
    calls.add((method, Map<String, Object?>.from(params)));
    if (failFollow && (method == 'user.follow' || method == 'user.unfollow')) {
      return const PtiloBridgeResponse(
        id: 'test-follow-error',
        ok: false,
        error: PtiloBridgeError(
          code: 'AUTH_REQUIRED',
          message: 'Pixiv auth required',
        ),
      );
    }
    return _inner.invoke(method, params);
  }
}

void main() {
  test(
    'toggleFollowArtist rolls back optimistic state and invokes onFollowFailure when Pixiv RPC fails',
    () async {
      final transport = _RecordingFollowTransport()..failFollow = true;
      final controller = PtiloWorkspaceController(
        client: PtiloCoreClient(transport: transport),
      );
      addTearDown(controller.dispose);

      var failures = 0;
      controller.onFollowFailure = () => failures++;
      controller.artistProfileCache['artist:778899'] = const PtiloUserDetail(
        id: 778899,
        name: 'External Jump Artist',
        isFollowed: false,
      );

      await controller.toggleFollowArtist(
        'artist:778899',
        artistName: 'External Jump Artist',
      );

      expect(
        transport.calls.any(
          (c) => c.$1 == 'user.follow' && c.$2['userId'] == 778899,
        ),
        isTrue,
      );
      expect(controller.followedArtistIds, isNot(contains('artist:778899')));
      expect(
        controller.artistProfileCache['artist:778899']?.isFollowed,
        isFalse,
      );
      expect(failures, 1);
      expect(controller.lastBackendError, isNotNull);
    },
  );

  test(
    'toggleFollowArtist persists Pixiv follow and updates cached profile isFollowed on success',
    () async {
      final transport = _RecordingFollowTransport();
      final controller = PtiloWorkspaceController(
        client: PtiloCoreClient(transport: transport),
      );
      addTearDown(controller.dispose);

      var failures = 0;
      controller.onFollowFailure = () => failures++;
      controller.artistProfileCache['artist:778899'] = const PtiloUserDetail(
        id: 778899,
        name: 'External Jump Artist',
        isFollowed: false,
      );

      await controller.toggleFollowArtist(
        'artist:778899',
        artistName: 'External Jump Artist',
      );

      expect(
        transport.calls.any(
          (c) => c.$1 == 'user.follow' && c.$2['userId'] == 778899,
        ),
        isTrue,
      );
      expect(controller.followedArtistIds, contains('artist:778899'));
      expect(
        controller.artistProfileCache['artist:778899']?.isFollowed,
        isTrue,
      );
      expect(failures, 0);

      await controller.toggleFollowArtist(
        'artist:778899',
        artistName: 'External Jump Artist',
      );

      expect(
        transport.calls.any(
          (c) => c.$1 == 'user.unfollow' && c.$2['userId'] == 778899,
        ),
        isTrue,
      );
      expect(controller.followedArtistIds, isNot(contains('artist:778899')));
      expect(
        controller.artistProfileCache['artist:778899']?.isFollowed,
        isFalse,
      );
      expect(failures, 0);
    },
  );
}
