import 'package:flutter/foundation.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_window_chrome/venire_window_chrome.dart';

/// Ptilo 桌面标题栏设置的两个持久化键。
///
/// 口径照 Rossi（`transparentDesktopTitleBar` + `transparentTitleBarFused`）：
/// 两档布尔值组合成三档标题栏，见 [resolveVenireTitleBarStyle]。
const String ptiloTransparentTitleBarKey = 'appearance.transparentTitleBar';
const String ptiloTransparentTitleBarFusedKey =
    'appearance.transparentTitleBarFused';

/// 默认档位：原生标题栏。
///
/// 与 Rossi 一致——没进过设置页的用户零感知，不会突然发现窗口变了样。
const VenireTitleBarStyle defaultPtiloTitleBarStyle = VenireTitleBarStyle.native;

/// 启动时读取已保存的标题栏档位。
///
/// 读不到或读取失败时回落到 [defaultPtiloTitleBarStyle]，不阻塞启动。
/// 这里不按平台短路：读一个设置值本身无副作用，平台判断只属于
/// [VenireWindowChrome.apply]（真正改窗口的那一步）。
Future<VenireTitleBarStyle> loadPtiloTitleBarStyle({
  required PtiloCoreClient client,
}) async {
  try {
    await client.connect();
    Future<bool> read(String key) async {
      try {
        final raw = await client.getSetting(key);
        return raw?.trim().toLowerCase() == 'true';
      } catch (error) {
        debugPrint('Ptilo title bar read failed ($key): $error');
        return false;
      }
    }

    return resolveVenireTitleBarStyle(
      transparent: await read(ptiloTransparentTitleBarKey),
      fused: await read(ptiloTransparentTitleBarFusedKey),
    );
  } catch (error) {
    debugPrint('Ptilo title bar load fallback: $error');
    return defaultPtiloTitleBarStyle;
  }
}

/// 把档位写回设置表。
///
/// [setValue] 由调用方注入（通常是 `PtiloSettingsStore.setValue`），
/// 这样本文件不依赖设置存储的实现细节。
Future<void> persistPtiloTitleBarStyle(
  VenireTitleBarStyle style, {
  required Future<void> Function(String key, bool value) setValue,
}) async {
  final split = splitVenireTitleBarStyle(style);
  await setValue(ptiloTransparentTitleBarKey, split.transparent);
  await setValue(ptiloTransparentTitleBarFusedKey, split.fused);
}
