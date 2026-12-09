part of 'ptilo_settings_store.dart';

const _roomDockLists = {
  'dockTabOrder',
  'dockHiddenTabs',
  'desktopActionIds',
  'mobileDockTabOrder',
  'mobileDockHiddenTabs',
  'mobileActionIds',
};
const _roomTopBarValues = {'topBarCustomization', 'mobileBubblePlacement'};
const _roomNavigationPrefix = 'venire_navigation_';
const _roomNavigationVersion = 'v1';

bool _isRoomSnapshot(Object? extensions) =>
    extensions is Map && extensions.containsKey('appTheme');

void _cacheRoomAliases(
  Map<String, Object?> snapshot,
  Map<String, String> kvCache,
) {
  final extensions = snapshot['ptiloExtensions'];
  if (!_isRoomSnapshot(extensions)) return;
  final room = extensions as Map;
  for (final field in const [
    'activeThemePresetId',
    'themePackId',
    'appTheme',
    'blackTheme',
  ]) {
    final value = room[field];
    if (value != null) {
      kvCache.putIfAbsent(
        'appearance.$field',
        () => PtiloSettingsStore._encodeKvValue(value),
      );
    }
  }
  if (room['sidebarExpanded'] case final bool expanded) {
    kvCache.putIfAbsent('navigation.sidebarExpanded', () => '$expanded');
  }
  if (room['tabOrders'] case final Map orders) {
    for (final field in _roomDockLists) {
      final value = orders['$_roomNavigationPrefix$field'];
      if (value case [_roomNavigationVersion, ...final List<Object?> ids]) {
        kvCache.putIfAbsent('navigation.$field', () => jsonEncode(ids));
      }
    }
    for (final field in _roomTopBarValues) {
      final value = orders['$_roomNavigationPrefix$field'];
      if (value case [_roomNavigationVersion, final String encoded]) {
        kvCache.putIfAbsent('navigation.$field', () => encoded);
      }
    }
  }
}

void _writeRoomSetting(
  Map<String, Object?> snapshot,
  String key,
  Object value,
) {
  if (key.startsWith('appearance.')) {
    key = key.replaceFirst('appearance.', 'ptiloExtensions.');
  } else if (key == 'navigation.sidebarExpanded') {
    key = 'ptiloExtensions.sidebarExpanded';
  } else if (key.startsWith('navigation.')) {
    final field = key.substring('navigation.'.length);
    final roomKey = 'ptiloExtensions.tabOrders.$_roomNavigationPrefix$field';
    // Room discards unknown navigation fields on import. Its existing tabOrders
    // carries namespaced Flutter entries without changing CMP layouts or schema.
    if (_roomDockLists.contains(field)) {
      final ids = value is String ? jsonDecode(value) : value;
      key = roomKey;
      // Room drops empty entries; the version marker preserves [] vs absent.
      value = [_roomNavigationVersion, ...(ids as List).cast<String>()];
    } else if (_roomTopBarValues.contains(field)) {
      key = roomKey;
      value = [
        _roomNavigationVersion,
        PtiloSettingsStore._encodeKvValue(value),
      ];
    }
  }
  PtiloSettingsStore._writeNested(snapshot, key, value);
}
