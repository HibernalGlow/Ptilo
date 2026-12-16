import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/shell/ptilo_top_bar_config.dart';

void main() {
  test('top bar action shape preference survives serialization', () {
    const rule = PtiloHeaderItemRule(
      id: PtiloTopBarActionIds.search,
      placement: PtiloHeaderItemPlacement.visible,
      shaped: true,
    );
    expect(PtiloHeaderItemRule.fromJson(rule.toJson()), rule);
  });

  test('older action rule data defaults to unshaped', () {
    final rule = PtiloHeaderItemRule.fromJson(const {
      'id': PtiloTopBarActionIds.search,
      'placement': 'visible',
    });
    expect(rule.shaped, isFalse);
  });
}
