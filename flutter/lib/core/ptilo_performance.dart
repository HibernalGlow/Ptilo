import 'dart:async';
import 'dart:ui' show FlutterView;

import 'package:flutter/foundation.dart';
import 'package:flutter/scheduler.dart';
import 'package:flutter/services.dart';
import 'package:flutter/widgets.dart';

import 'package:ptilo_flutter/core/ptilo_frame_sampler.dart';
import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';

enum PtiloPerformanceProfile {
  smooth(120),
  efficient(60);

  const PtiloPerformanceProfile(this.targetHz);
  final int targetHz;

  static const settingKey = 'ptiloExtensions.venirePerformanceFps';

  static PtiloPerformanceProfile read(PtiloSettingsStore store) =>
      store.intValue(settingKey, 120) == 60 ? efficient : smooth;
}

/// Effective thumbnail policy plus a foreground-only window refresh request.
class PtiloPerformanceHost extends StatefulWidget {
  const PtiloPerformanceHost({
    super.key,
    required this.store,
    required this.ownsWindow,
    required this.child,
  });

  final PtiloSettingsStore store;
  final bool ownsWindow;
  final Widget child;

  static const channel = MethodChannel('dev.venire/ptilo_frame_rate');
  static const displayEvents = EventChannel('dev.venire/ptilo_display_state');
  static final _displayUpdates = displayEvents.receiveBroadcastStream();

  static bool efficientOf(BuildContext context) =>
      context
          .dependOnInheritedWidgetOfExactType<_ThumbnailPolicy>()
          ?.efficient ??
      false;

  @override
  State<PtiloPerformanceHost> createState() => _PtiloPerformanceHostState();
}

class _PtiloPerformanceHostState extends State<PtiloPerformanceHost>
    with WidgetsBindingObserver {
  late PtiloPerformanceProfile _profile;
  bool _visible = false;
  int _requestedHz = 0;
  FlutterView? _view;
  double? _viewRefreshRate;
  double? _androidRefreshRate;
  bool _androidPowerSaver = false;
  StreamSubscription<dynamic>? _displaySubscription;
  final _sampler = PtiloFrameSampler();

  bool get _isAndroid =>
      !kIsWeb && defaultTargetPlatform == TargetPlatform.android;

  @override
  void initState() {
    super.initState();
    _profile = PtiloPerformanceProfile.read(widget.store);
    widget.store.addListener(_syncProfile);
    WidgetsBinding.instance.addObserver(this);
    if (_isAndroid) unawaited(_observeAndroidDisplay());
  }

  @override
  void didChangeDependencies() {
    super.didChangeDependencies();
    _visible = TickerMode.valuesOf(context).enabled;
    _view = View.maybeOf(context);
    _viewRefreshRate = _validRate(_view?.display.refreshRate);
    _syncWindow();
  }

  @override
  void didUpdateWidget(PtiloPerformanceHost oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.store != widget.store) {
      oldWidget.store.removeListener(_syncProfile);
      widget.store.addListener(_syncProfile);
      _profile = PtiloPerformanceProfile.read(widget.store);
    }
    _syncWindow();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    _syncWindow();
    // Re-evaluate the budget as the app returns to the foreground.
    setState(() {});
  }

  @override
  void didChangeMetrics() {
    final rate = _validRate(_view?.display.refreshRate);
    if (rate == _viewRefreshRate) return;
    setState(() => _viewRefreshRate = rate);
  }

  void _syncProfile() {
    final next = PtiloPerformanceProfile.read(widget.store);
    if (_profile == next) return;
    setState(() => _profile = next);
    _syncWindow();
  }

  bool get _active {
    final lifecycle = SchedulerBinding.instance.lifecycleState;
    // Inactive still includes visible app windows, e.g. when a dialog opens.
    return widget.ownsWindow &&
        _visible &&
        (lifecycle == null ||
            lifecycle == AppLifecycleState.resumed ||
            lifecycle == AppLifecycleState.inactive);
  }

  void _syncWindow() {
    final active = _active;
    if (!active) _sampler.setTarget(0);
    // Don't feed the observed refresh rate back into the window request. A
    // temporary 60 Hz mode would otherwise prevent recovery to high refresh.
    _requestRefreshRate(active ? _profile.targetHz : 0);
  }

  Future<void> _observeAndroidDisplay() async {
    try {
      // Other hosts can embed module_ptilo without this native adapter. Probe
      // before listening, since EventChannel reports missing plugins as errors.
      final initial = await PtiloPerformanceHost.channel
          .invokeMapMethod<String, Object?>('getDisplayState');
      if (!mounted || initial == null) return;
      _updateAndroidDisplay(initial);
      _displaySubscription = PtiloPerformanceHost._displayUpdates.listen(
        _updateAndroidDisplay,
        onError: (Object error) {
          debugPrint('Ptilo display observation failed: $error');
        },
      );
    } on MissingPluginException {
      // Use FlutterView.display on hosts without a native adapter.
    } on PlatformException catch (error) {
      debugPrint('Ptilo display observation failed: ${error.code}');
    }
  }

  static double? _validRate(num? rate) =>
      rate != null && rate.isFinite && rate > 0 ? rate.toDouble() : null;

  void _updateAndroidDisplay(Object? state) {
    if (!mounted || state is! Map) return;
    final reportedRate = state['refreshRate'];
    final rate = _validRate(reportedRate is num ? reportedRate : null);
    final powerSaver = state['powerSaver'] == true;
    if (rate == _androidRefreshRate && powerSaver == _androidPowerSaver) return;
    setState(() {
      _androidRefreshRate = rate;
      _androidPowerSaver = powerSaver;
    });
  }

  void _requestRefreshRate(int hz) {
    if (!_isAndroid) return;
    if (_requestedHz == hz) return;
    _requestedHz = hz;
    unawaited(_sendRefreshRate(hz));
  }

  Future<void> _sendRefreshRate(int hz) async {
    try {
      await PtiloPerformanceHost.channel.invokeMethod<void>('requestHz', hz);
    } on MissingPluginException {
      // Other hosts can embed module_ptilo without a display adapter.
    } on PlatformException catch (error) {
      debugPrint('Ptilo refresh-rate request failed: ${error.code}');
    }
  }

  @override
  void dispose() {
    widget.store.removeListener(_syncProfile);
    WidgetsBinding.instance.removeObserver(this);
    unawaited(_displaySubscription?.cancel());
    _sampler.setTarget(0);
    _requestRefreshRate(0);
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final rate = _androidRefreshRate ?? _viewRefreshRate;
    // Include fractional 59.94 Hz modes; an unknown rate is not a 60 Hz cap.
    final efficient =
        _profile == PtiloPerformanceProfile.efficient ||
        _androidPowerSaver ||
        (rate != null && rate <= 60.1);
    _sampler.setTarget(
      _active
          ? (efficient ? PtiloPerformanceProfile.efficient : _profile).targetHz
          : 0,
    );
    return _ThumbnailPolicy(efficient: efficient, child: widget.child);
  }
}

class _ThumbnailPolicy extends InheritedWidget {
  const _ThumbnailPolicy({required this.efficient, required super.child});

  final bool efficient;

  @override
  bool updateShouldNotify(_ThumbnailPolicy oldWidget) =>
      efficient != oldWidget.efficient;
}
