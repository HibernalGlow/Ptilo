import 'package:ptilo_flutter/workspace/ptilo_qjs_site_plugins.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

void main() {
  registerPtiloBuiltInQjsSitePlugins();
  final plugin = VenireQjsSitePluginRegistry.instance.bySourceId('pawarchive');
  if (plugin == null ||
      plugin.sourceId != 'pawchive' ||
      !plugin.bundleJs.contains('module.exports')) {
    throw StateError('Pawchive bundle missing from registry');
  }
  print('${plugin.pluginId}@${plugin.version} registered');
}
