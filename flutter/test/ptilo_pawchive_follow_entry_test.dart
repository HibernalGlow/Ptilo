import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/me/ptilo_me_dialogs.dart';

void main() {
  test('pawchive handle becomes a dialog row with avatar', () {
    final e = ptiloPawchiveFollowEntry('booru:pawchive:patreon:11')!;
    expect(e.id, 'booru:pawchive:patreon:11');
    expect(e.name, '11');
    expect(e.worksCount, 0);
    expect(e.cover, 'https://pawchive.pw/icons/patreon/11');
  });

  test('malformed handles are skipped', () {
    expect(ptiloPawchiveFollowEntry('booru:pawchive:patreon'), isNull);
    expect(ptiloPawchiveFollowEntry('booru:pawchive::11'), isNull);
  });
}
