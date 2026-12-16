import 'package:ptilo_bridge/ptilo_bridge.dart';

enum PawchiveAccountError {
  emptyInput,
  invalidCredentials,
  sessionExpired,
  server,
  network,
}

final class PawchiveAccountException implements Exception {
  const PawchiveAccountException(this.kind, [this.detail]);
  final PawchiveAccountError kind;
  final String? detail;
}

final class PawchiveSession {
  const PawchiveSession({
    required this.username,
    required this.cookie,
    required this.favorites,
  });
  final String username;
  final String cookie;
  final List<PawchiveFavoriteCreator> favorites;
}

final class PawchiveFavoriteCreator {
  const PawchiveFavoriteCreator({
    required this.service,
    required this.id,
    required this.name,
  });
  final String service;
  final String id;
  final String name;
  String get pairKey => '$service:$id'.toLowerCase();
}

/// Account wire operations remain in Ptilo Rust. This Dart facade only maps
/// the stable RPC response into the account UI's small presentation contract.
abstract interface class PawchiveAccountApi {
  Future<PawchiveSession> loginWithCredentials({
    required String username,
    required String password,
    String baseUrl = 'https://pawchive.pw',
  });
  Future<PawchiveSession> loginWithCookie({
    required String cookie,
    String username = '',
    String baseUrl = 'https://pawchive.pw',
  });
  Future<List<PawchiveFavoriteCreator>> fetchFavorites({
    required String cookie,
    String baseUrl = 'https://pawchive.pw',
  });
  Future<bool> setFavorite({
    required String cookie,
    required String service,
    required String creatorId,
    required bool favorite,
  });
  Future<int> pushMissing({
    required String cookie,
    required Iterable<({String service, String id})> local,
  });
}

final class PawchiveAccountService implements PawchiveAccountApi {
  PawchiveAccountService({required this.client});
  final PtiloCoreClient client;

  static const defaultBaseUrl = 'https://pawchive.pw';

  static String normalizeCookie(String raw) {
    var value = raw.trim();
    if (value.startsWith('session=')) value = value.substring(8);
    final separator = value.indexOf(';');
    if (separator >= 0) value = value.substring(0, separator);
    return value.trim();
  }

  @override
  Future<PawchiveSession> loginWithCredentials({
    required String username,
    required String password,
    String baseUrl = defaultBaseUrl,
  }) async => _session(
    await client.loginPawchiveAccountRust(
      username: username,
      password: password,
      baseUrl: baseUrl,
    ),
  );

  @override
  Future<PawchiveSession> loginWithCookie({
    required String cookie,
    String username = '',
    String baseUrl = defaultBaseUrl,
  }) async => _session(
    await client.validatePawchiveAccountCookieRust(
      cookie: cookie,
      username: username,
      baseUrl: baseUrl,
    ),
  );

  @override
  Future<List<PawchiveFavoriteCreator>> fetchFavorites({
    required String cookie,
    String baseUrl = defaultBaseUrl,
  }) async => _favorites(
    (await client.validatePawchiveAccountCookieRust(
      cookie: cookie,
      baseUrl: baseUrl,
    ))['favorites'],
  );

  @override
  Future<bool> setFavorite({
    required String cookie,
    required String service,
    required String creatorId,
    required bool favorite,
  }) async {
    final key = 'booru:pawchive:$service:$creatorId';
    final result = await client.toggleSourceFollowRemoteRust(
      canonicalKey: key,
      following: favorite,
      sourceId: 'pawchive',
      engine: 'pawchive',
      service: service,
      artistId: creatorId,
      cookie: 'session=${normalizeCookie(cookie)}',
    );
    return result['following'] == favorite;
  }

  @override
  Future<int> pushMissing({
    required String cookie,
    required Iterable<({String service, String id})> local,
  }) async {
    final existing = await fetchFavorites(cookie: cookie);
    final have = {for (final item in existing) item.pairKey};
    var pushed = 0;
    for (final item in local) {
      final pair = '${item.service}:${item.id}'.toLowerCase();
      if (item.service.isEmpty || item.id.isEmpty || !have.add(pair)) continue;
      if (await setFavorite(
        cookie: cookie,
        service: item.service,
        creatorId: item.id,
        favorite: true,
      ))
        pushed++;
    }
    return pushed;
  }

  PawchiveSession _session(Map<String, Object?> result) {
    final error = result['error'];
    if (result['ok'] != true) {
      throw PawchiveAccountException(_error(error), '$error');
    }
    return PawchiveSession(
      username: result['username'] as String? ?? 'Pawchive',
      cookie: result['cookie'] as String? ?? '',
      favorites: _favorites(result['favorites']),
    );
  }

  List<PawchiveFavoriteCreator> _favorites(Object? raw) {
    if (raw is! List)
      throw const PawchiveAccountException(PawchiveAccountError.server);
    return [
      for (final row in raw.whereType<Map>())
        if ('${row['id'] ?? ''}'.isNotEmpty &&
            '${row['service'] ?? ''}'.isNotEmpty)
          PawchiveFavoriteCreator(
            service: '${row['service']}',
            id: '${row['id']}',
            name: '${row['name'] ?? row['id']}',
          ),
    ];
  }

  PawchiveAccountError _error(Object? raw) => switch (raw) {
    'emptyInput' => PawchiveAccountError.emptyInput,
    'invalidCredentials' => PawchiveAccountError.invalidCredentials,
    'sessionExpired' => PawchiveAccountError.sessionExpired,
    'network' => PawchiveAccountError.network,
    _ => PawchiveAccountError.server,
  };
}
