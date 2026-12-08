import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_dialogs.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_creator_index.dart';

void main() {
  setUp(ptiloPawchiveCreatorNames.clear);

  test('legacy string list still parses with empty names', () {
    final r = ptiloParsePawchiveCreators('["booru:pawchive:patreon:11"]');
    expect(r.single.handle, 'booru:pawchive:patreon:11');
    expect(r.single.name, '');
  });

  test('encode/parse round-trips names and fills the name cache', () {
    final raw = ptiloEncodePawchiveCreators([
      (handle: 'booru:pawchive:patreon:11', name: 'River'),
    ]);
    final r = ptiloParsePawchiveCreators(raw);
    expect(r.single.name, 'River');
    expect(ptiloPawchiveCreatorNames['booru:pawchive:patreon:11'], 'River');
    expect(ptiloPawchiveFollowEntry('booru:pawchive:patreon:11')!.name, 'River');
  });

  test('malformed json yields empty list', () {
    expect(ptiloParsePawchiveCreators('{oops'), isEmpty);
    expect(ptiloParsePawchiveCreators(''), isEmpty);
  });
}
