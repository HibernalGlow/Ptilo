import 'package:flutter_test/flutter_test.dart';
import 'package:venire_secure_store/venire_secure_store.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

import 'package:ptilo_flutter/features/settings/ptilo_site_credential_vault.dart';

void main() {
  late MemoryVenireSecureStore store;
  late ContentSourceRegistry registry;
  late PtiloSiteCredentialVault vault;

  setUp(() {
    store = MemoryVenireSecureStore();
    registry = ContentSourceRegistry();
    vault = PtiloSiteCredentialVault(secureStore: store, registry: registry);
  });

  test('save persists to keychain and applies to registry', () async {
    await vault.save('e621', username: 'alice', apiKey: 'k1', cookie: 'cf=1');
    final read = await vault.read('e621');
    expect(read['username'], 'alice');
    expect(read['apiKey'], 'k1');
    final creds = registry.credentialsFor('e621');
    expect(creds.username, 'alice');
    expect(creds.apiKey, 'k1');
    expect(creds.cookie, 'cf=1');
    expect(creds.hasCredentials, isTrue);
  });

  test('blank values are dropped, not stored', () async {
    await vault.save('gelbooru', apiKey: 'k', userId: '  ');
    final read = await vault.read('gelbooru');
    expect(read.containsKey('userId'), isFalse);
  });

  test('clear removes keychain entry and registry credentials', () async {
    await vault.save('danbooru', username: 'bob', apiKey: 'k2');
    await vault.clear('danbooru');
    expect(store.values.containsKey('ptilo.site.danbooru'), isFalse);
    expect(registry.credentialsFor('danbooru').hasCredentials, isFalse);
  });
}
