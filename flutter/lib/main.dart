import 'dart:async';
import 'dart:io';

// ignore: deprecated_member_use
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:module_fushi/module_fushi.dart';
import 'package:module_novel/module_novel.dart';
import 'package:module_prisma/module_prisma.dart';
import 'package:module_rossi/module_rossi.dart';
import 'package:ptilo_flutter/features/settings/ptilo_diagnostics_center_pane.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/ptilo_app.dart';
import 'package:ptilo_flutter/ptilo_locale_host.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_diagnostics/venire_diagnostics.dart';
import 'package:venire_notifications/venire_notifications.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';
import 'package:venire_window_chrome/venire_window_chrome.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

const MethodChannel _freyaStoreChannel = MethodChannel(
  'com.hibernalglow.freya/store',
);
final GlobalKey<NavigatorState> _standaloneNavigatorKey =
    GlobalKey<NavigatorState>();

Future<void> main(List<String> args) async {
  initializeVenireBinding();
  try {
    // 优先安装 Freya 共享偏好后端，与独立版 Rossi 及 Venire 聚合壳互通配置与存储。
    try {
      await installFreyaPreferencesBackendAsync(registerVenire: true)
          .timeout(const Duration(seconds: 5), onTimeout: () {});
    } catch (error, stackTrace) {
      debugPrint('Freya preferences init skipped: $error\n$stackTrace');
    }

    // 注册全部 13 个 Prisma 站点适配器至共享协议中心，供 Ptilo 多源浏览直接使用。
    PrismaSourceRegistrar.registerAll();

    try {
      await PtiloLocaleHost.initialize().timeout(
        const Duration(seconds: 2),
        onTimeout: () {},
      );
    } catch (error, stackTrace) {
      debugPrint('Ptilo locale init fallback: $error\n$stackTrace');
    }

    try {
      await ensureVenireBubblesRustInitialized().timeout(
        const Duration(seconds: 2),
        onTimeout: () => false,
      );
    } catch (error, stackTrace) {
      debugPrint('Venire bubbles FRB init fallback: $error\n$stackTrace');
    }

    final ptiloModule = PtiloModule();
    installPtiloDiagnosticsHooks(client: ptiloModule.client, appName: 'Ptilo');
    PtiloSavedAppearance savedAppearance = defaultPtiloAppearance;
    try {
      savedAppearance =
          await loadSavedPtiloAppearance(
            client: ptiloModule.client,
            settingsStore: ptiloModule.settingsStore,
          ).timeout(
            const Duration(seconds: 4),
            onTimeout: () => defaultPtiloAppearance,
          );
    } catch (error, stackTrace) {
      debugPrint('Ptilo appearance load fallback: $error\n$stackTrace');
    }

    // 桌面标题栏档位：与外观一起在首帧前读好，避免窗口先画原生栏再跳成透明。
    var titleBarStyle = defaultPtiloTitleBarStyle;
    try {
      titleBarStyle = await loadPtiloTitleBarStyle(
        client: ptiloModule.client,
        settingsStore: ptiloModule.settingsStore,
      ).timeout(
        const Duration(seconds: 2),
        onTimeout: () => defaultPtiloTitleBarStyle,
      );
    } catch (error, stackTrace) {
      debugPrint('Ptilo title bar load fallback: $error\n$stackTrace');
    }

    runApp(
      buildStandalonePtiloApp(
        ptiloModule: ptiloModule,
        savedAppearance: savedAppearance,
        titleBarStyle: titleBarStyle,
      ),
    );
  } catch (error, stackTrace) {
    runApp(_PtiloBootFailureApp(error: error, stackTrace: stackTrace));
  }
}

/// 构建独立版 Ptilo 应用树：
/// - 顶级工作区仅暴露 `PtiloModule`，保持纯正独立 Ptilo 入口；
/// - 将 `RossiModule` 与 `FushiModule` 作为 `embeddedModules` 注册到 `VenireApp`，
///   让 Ptilo 原地内嵌使用 Rossi 图片/漫画阅读器、阅读器设置、WebDAV 账户共享、
///   Fushi 小说阅读器与全部 Venire 公共组件。
Widget buildStandalonePtiloApp({
  required PtiloModule ptiloModule,
  required PtiloSavedAppearance savedAppearance,
  RossiModule? rossiModule,
  FushiModule? fushiModule,
  GlobalKey<NavigatorState>? navigatorKey,
  VenireTitleBarStyle titleBarStyle = defaultPtiloTitleBarStyle,
}) {
  final effectiveNavigatorKey = navigatorKey ?? _standaloneNavigatorKey;
  // 后台通知（如云端覆盖本地设置）没有调用点上下文，回落到根导航。
  VenireNotifyGateway.instance
    ..rootContext = (() => effectiveNavigatorKey.currentState?.overlay?.context)
    ..mergedSuffix = ((count) => t.ptilo.notify_merged_suffix(ph1: count));
  return ListenableBuilder(
    listenable: ptiloModule.settingsStore,
    builder: (_, _) => VenireWindowChromeHost(
      style: titleBarStyle,
      sidebarMaterialEnabled: ptiloModule.settingsStore.boolValue(
        'appearance.sidebarMaterial',
        false,
      ),
      child: VenireScreenshotHost(
        child: PtiloLocaleHost(
          builder: (_, locale) => _FreyaAndroidPermissionPrompt(
            navigatorKey: effectiveNavigatorKey,
            child: ListenableBuilder(
              listenable: ptiloModule.settingsStore,
              builder: (_, _) => VenireShapeScope(
                config: VenireShapeConfig.fromKeyValues(
                  readBool: ptiloModule.settingsStore.boolValue,
                  readString: ptiloModule.settingsStore.stringValue,
                  readInt: ptiloModule.settingsStore.intValue,
                ),
                child: VenireApp(
                  navigatorKey: effectiveNavigatorKey,
                  title: 'Ptilo',
                  preferredEntryModuleId: 'ptilo',
                  modules: [ptiloModule],
                  embeddedModules: [
                    rossiModule ?? RossiModule(),
                    NovelModule(),
                    fushiModule ?? FushiModule(),
                  ],
                  initialPreset: savedAppearance.preset,
                  initialThemePackId: savedAppearance.themePackId,
                  initialThemeMode: savedAppearance.themeMode,
                  amoledBlack: savedAppearance.amoledBlack,
                  initialUseDynamicColor: savedAppearance.useDynamicColor,
                  initialMotionTier: savedAppearance.motionTier,
                  initialRefreshStyle: savedAppearance.refreshStyle,
                  onPresetChanged: ptiloModule.settingsStore.persistShellPreset,
                  onThemePackIdChanged:
                      ptiloModule.settingsStore.persistShellThemePackId,
                  onThemeModeChanged:
                      ptiloModule.settingsStore.persistShellThemeMode,
                  onAmoledBlackChanged:
                      ptiloModule.settingsStore.persistShellAmoledBlack,
                  onUseDynamicColorChanged:
                      ptiloModule.settingsStore.persistShellUseDynamicColor,
                  onMotionTierChanged:
                      ptiloModule.settingsStore.persistShellMotionTier,
                  onRefreshStyleChanged:
                      ptiloModule.settingsStore.persistShellRefreshStyle,
                  locale: locale,
                  supportedLocales: PtiloLocaleHost.supportedLocales,
                  // ignore: deprecated_member_use
                  localizationsDelegates: GlobalMaterialLocalizations.delegates,
                ),
              ),
            ),
          ),
        ),
      ),
    ),
  );
}

class _PtiloBootFailureApp extends StatelessWidget {
  const _PtiloBootFailureApp({required this.error, required this.stackTrace});

  final Object error;
  final StackTrace stackTrace;

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      debugShowCheckedModeBanner: false,
      theme: ThemeData.dark(useMaterial3: true),
      home: Scaffold(
        body: SafeArea(
          child: Center(
            child: SingleChildScrollView(
              padding: const EdgeInsets.all(24),
              child: SelectableText(
                'Ptilo 启动失败\n\n$error\n\n$stackTrace',
                style: const TextStyle(fontFamily: 'monospace', fontSize: 12),
              ),
            ),
          ),
        ),
      ),
    );
  }
}

class _FreyaAndroidPermissionPrompt extends StatefulWidget {
  const _FreyaAndroidPermissionPrompt({
    required this.navigatorKey,
    required this.child,
  });

  final GlobalKey<NavigatorState> navigatorKey;
  final Widget child;

  @override
  State<_FreyaAndroidPermissionPrompt> createState() =>
      _FreyaAndroidPermissionPromptState();
}

class _FreyaAndroidPermissionPromptState
    extends State<_FreyaAndroidPermissionPrompt>
    with WidgetsBindingObserver {
  bool _promptShown = false;
  bool _awaitingPermission = false;
  int _overlayRetries = 0;
  OverlayEntry? _entry;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    if (Platform.isAndroid) {
      WidgetsBinding.instance.addPostFrameCallback((_) => _checkPermission());
    }
  }

  @override
  void dispose() {
    _entry?.remove();
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed &&
        _awaitingPermission &&
        Platform.isAndroid) {
      _awaitingPermission = false;
      _onPermissionReturned();
    }
  }

  Future<void> _onPermissionReturned() async {
    try {
      final ctx = await _freyaStoreChannel.invokeMapMethod<String, dynamic>(
        'getPlatformFreyaContext',
      );
      if (ctx?['hasStoragePermission'] == true) {
        await installFreyaPreferencesBackendAsync(registerVenire: true)
            .timeout(const Duration(seconds: 5), onTimeout: () {});
      }
    } catch (error, stackTrace) {
      debugPrint('Freya permission resume check failed: $error\n$stackTrace');
    }
  }

  Future<void> _checkPermission() async {
    if (!mounted || _promptShown || !Platform.isAndroid) return;
    try {
      final ctx = await _freyaStoreChannel.invokeMapMethod<String, dynamic>(
        'getPlatformFreyaContext',
      );
      if (!mounted || ctx == null || ctx['hasStoragePermission'] == true) {
        return;
      }
      final overlay = widget.navigatorKey.currentState?.overlay;
      if (overlay == null) {
        if (_overlayRetries < 30) {
          _overlayRetries++;
          WidgetsBinding.instance.addPostFrameCallback(
            (_) => _checkPermission(),
          );
        }
        return;
      }
      _promptShown = true;
      final freyaRoot =
          (ctx['freyaRoot'] as String?) ?? '/storage/emulated/0/.freya';
      _entry?.remove();
      final completer = Completer<bool?>();
      late final OverlayEntry entry;
      void close(bool? value) {
        if (entry.mounted) entry.remove();
        if (identical(_entry, entry)) _entry = null;
        if (!completer.isCompleted) completer.complete(value);
      }

      entry = OverlayEntry(
        builder: (_) => Material(
          color: const Color(0x80000000),
          child: Center(
            child: VenireDialogShell(
              icon: Icons.folder_shared_outlined,
              title: '需要「所有文件访问权限」',
              actions: [
                TextButton(
                  onPressed: () => close(false),
                  child: const Text('暂不授予'),
                ),
                FilledButton(
                  onPressed: () => close(true),
                  child: const Text('授予权限'),
                ),
              ],
              child: Text(
                'Ptilo 需要所有文件访问权限以读写 $freyaRoot 共享目录，'
                '从而与 Rossi / Venire 互通书架、配置与数据库。',
              ),
            ),
          ),
        ),
      );
      _entry = entry;
      overlay.insert(entry);
      final shouldGrant = await completer.future;
      if (mounted && shouldGrant == true) {
        _awaitingPermission = true;
        await _freyaStoreChannel.invokeMethod<bool>(
          'requestManageExternalStorage',
        );
      }
    } catch (error, stackTrace) {
      debugPrint('Freya permission prompt failed: $error\n$stackTrace');
    }
  }

  @override
  Widget build(BuildContext context) => widget.child;
}
