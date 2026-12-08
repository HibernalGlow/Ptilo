import 'dart:convert';

/// Display names of imported Pawchive creators, keyed by handle.
/// Filled whenever `pawchive.favoriteCreators` is parsed.
final Map<String, String> ptiloPawchiveCreatorNames = {};

/// Parses `pawchive.favoriteCreators`: entries are `{h, n}` objects or legacy
/// plain handle strings. Returns ordered (handle, name) pairs.
List<({String handle, String name})> ptiloParsePawchiveCreators(String raw) {
  final out = <({String handle, String name})>[];
  try {
    final v = jsonDecode(raw.isEmpty ? '[]' : raw);
    if (v is! List) return out;
    for (final e in v) {
      if (e is Map && '${e['h'] ?? ''}'.isNotEmpty) {
        out.add((handle: '${e['h']}', name: '${e['n'] ?? ''}'));
      } else if (e is String && e.isNotEmpty) {
        out.add((handle: e, name: ''));
      }
    }
  } catch (_) {}
  for (final c in out) {
    if (c.name.isNotEmpty) ptiloPawchiveCreatorNames[c.handle] = c.name;
  }
  return out;
}

String ptiloEncodePawchiveCreators(List<({String handle, String name})> list) =>
    jsonEncode([
      for (final c in list) {'h': c.handle, 'n': c.name},
    ]);
