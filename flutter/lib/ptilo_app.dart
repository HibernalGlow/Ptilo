// ignore: deprecated_member_use
import 'package:flutter/material.dart';

import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/core/ptilo_android_channel_transport.dart';
import 'package:ptilo_flutter/core/ptilo_network_auto_tuner_hook.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/workspace/ptilo_interactive_workspace.dart';
import 'package:venire_contracts/venire_contracts.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_window_chrome/venire_window_chrome.dart';

export 'package:ptilo_bridge/ptilo_bridge.dart'
    show
        LoopbackPtiloTransport,
        PtiloCoreClient,
        PtiloCoreTransport,
        PtiloDaemonLocator,
        PtiloNdjsonDaemonTransport;

export 'package:ptilo_flutter/core/ptilo_android_channel_transport.dart';
export 'package:ptilo_flutter/core/ptilo_network_auto_tuner_hook.dart';
export 'package:ptilo_flutter/core/ptilo_theme_sync.dart';
export 'package:ptilo_flutter/core/ptilo_window_chrome.dart';
export 'package:ptilo_flutter/features/detail/ptilo_external_detail_widgets.dart';
export 'package:ptilo_flutter/features/dialogs/ptilo_web_challenge_dialog.dart';
export 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
export 'package:ptilo_flutter/shell/ptilo_site_archetype.dart';
export 'package:ptilo_flutter/shell/ptilo_ui_layout_mode.dart';
export 'package:ptilo_flutter/shell/ptilo_workspace_switcher.dart';
export 'package:ptilo_flutter/shell/ptilo_workspace_switcher_state.dart';
export 'package:ptilo_flutter/workspace/ptilo_bulk_download_manager.dart';
export 'package:ptilo_flutter/workspace/ptilo_interactive_workspace.dart';
export 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// Ptilo Flutter 模块核心入口：
/// - 独立版由 `vendor/ptilo/flutter/lib/main.dart` 直接装配运行；
/// - Venire 聚合壳由 `flutter/modules/module_ptilo` 薄适配层转接挂载。
final class PtiloModule
    implements VenireWindowedUiModule, VenireEmbeddedPanelModule {
  PtiloModule({PtiloCoreTransport? transport})
    : _client = PtiloCoreClient(
        transport:
            transport ??
            PtiloAndroidChannelTransport.resolvePlatformTransport(),
      );

  final PtiloCoreClient _client;
  late final settingsStore = PtiloSettingsStore(client: _client);
  late final _networkAutoTunerHook = PtiloNetworkAutoTunerHook(client: _client);

  PtiloCoreClient get client => _client;

  @override
  ModuleDescriptor get descriptor => ModuleDescriptor(
    id: 'ptilo',
    displayName: 'Ptilo',
    summary: t
        .ptilo
        .pixiv_booru_discovery_pure_kotlin_backend_tri_form_sidebar_bubble_workspace_bento_detail_quick_review,
    capabilities: {
      ModuleCapability.illustDiscovery,
      ModuleCapability.localTagPool,
    },
  );

  @override
  IconData get icon => Icons.auto_awesome_mosaic_rounded;

  @override
  Future<void> initialize(CapabilityDispatcher dispatcher) async {
    await _client.connect();
    _networkAutoTunerHook.start();
  }

  @override
  Future<void> dispose() async {
    await _networkAutoTunerHook.dispose();
    settingsStore.dispose();
    await settingsStore.flushSettingsWrites();
    await _client.disconnect();
  }

  @override
  Future<CapabilityResult> handleCapability(CapabilityRequest request) async {
    if (request is SearchQueryRequest) {
      return CapabilityResult.ok(
        handledByModuleId: descriptor.id,
        payload: {
          'query': request.query,
          'transport': _client.transport.transportName,
        },
      );
    }
    return CapabilityResult.unhandled(
      t.ptilo.ptilo_does_not_handle_request_runtimetype_yet(
        ph1: request.runtimeType,
      ),
    );
  }

  @override
  Widget buildWorkspace(BuildContext context, CapabilityDispatcher dispatcher) {
    return PtiloInteractiveWorkspace(
      dispatcher: dispatcher,
      client: _client,
      settingsStore: settingsStore,
    );
  }

  @override
  Widget buildWindowWorkspace(
    BuildContext context,
    CapabilityDispatcher dispatcher,
    VenireWindowTarget target,
  ) {
    return PtiloInteractiveWorkspace(
      dispatcher: dispatcher,
      client: _client,
      settingsStore: settingsStore,
      siteWindowKey: target.instanceId,
    );
  }

  @override
  Widget buildEmbeddedPanel(
    BuildContext context,
    CapabilityDispatcher dispatcher,
  ) {
    return VenireWindowChromeScope(
      style: VenireTitleBarStyle.native,
      topInset: 0,
      trafficLightsArea: Size.zero,
      child: PtiloInteractiveWorkspace(
        dispatcher: dispatcher,
        client: _client,
        settingsStore: settingsStore,
        embedded: true,
      ),
    );
  }
}
