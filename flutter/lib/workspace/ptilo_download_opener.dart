import 'dart:io';

import 'package:flutter/services.dart';
import 'package:open_filex/open_filex.dart';
import 'package:url_launcher/url_launcher.dart';

/// 打开结果：[ok] 为真表示已交给系统处理；否则 [reason] 可直接展示给用户。
class PtiloOpenOutcome {
  const PtiloOpenOutcome.ok() : ok = true, reason = null;
  const PtiloOpenOutcome.failed(this.reason) : ok = false;

  final bool ok;
  final String? reason;
}

/// 下载产物的“默认应用打开 / 打开所在目录”统一入口。
///
/// - 文件：全平台走 `open_filex`（Android 由其自带 FileProvider 授权 `ACTION_VIEW`）；
/// - 目录：桌面走系统文件管理器，Android 走宿主 `file_open` 通道（DocumentsUI → 文件管理器回退）。
abstract final class PtiloDownloadOpener {
  static const MethodChannel _android = MethodChannel(
    'com.hibernalglow.ptilo/file_open',
  );

  /// 用系统默认应用打开文件；路径是目录时转为打开目录。
  static Future<PtiloOpenOutcome> openFile(String path) async {
    final target = path.trim();
    if (target.isEmpty) return const PtiloOpenOutcome.failed('路径为空');
    if (await Directory(target).exists()) return openDirectory(target);
    if (!await File(target).exists()) {
      return const PtiloOpenOutcome.failed('文件不存在，可能已被移动或删除');
    }
    try {
      final result = await OpenFilex.open(target);
      return switch (result.type) {
        ResultType.done => const PtiloOpenOutcome.ok(),
        ResultType.noAppToOpen => const PtiloOpenOutcome.failed(
          '没有可以打开此类文件的应用',
        ),
        ResultType.fileNotFound => const PtiloOpenOutcome.failed('文件不存在'),
        ResultType.permissionDenied => const PtiloOpenOutcome.failed(
          '没有读取该文件的权限',
        ),
        ResultType.error => PtiloOpenOutcome.failed(result.message),
      };
    } catch (e) {
      return PtiloOpenOutcome.failed('$e');
    }
  }

  /// 打开目录；传入文件路径时打开其所在目录（桌面端会选中该文件）。
  static Future<PtiloOpenOutcome> openDirectory(String path) async {
    var target = path.trim();
    if (target.isEmpty) return const PtiloOpenOutcome.failed('路径为空');
    final isFile = await File(target).exists();
    final dir = isFile ? File(target).parent.path : target;
    if (!await Directory(dir).exists()) {
      return const PtiloOpenOutcome.failed('目录不存在');
    }
    try {
      if (Platform.isAndroid) {
        final ok = await _android.invokeMethod<bool>('openDirectory', {
          'path': dir,
        });
        return ok == true
            ? const PtiloOpenOutcome.ok()
            : const PtiloOpenOutcome.failed('没有可用的文件管理器');
      }
      if (Platform.isMacOS) {
        await Process.start(
          'open',
          isFile ? ['-R', target] : [dir],
          mode: ProcessStartMode.detached,
        );
        return const PtiloOpenOutcome.ok();
      }
      if (Platform.isWindows) {
        await Process.start(
          'explorer',
          isFile ? ['/select,$target'] : [dir],
          mode: ProcessStartMode.detached,
        );
        return const PtiloOpenOutcome.ok();
      }
      if (Platform.isLinux) {
        await Process.start('xdg-open', [dir], mode: ProcessStartMode.detached);
        return const PtiloOpenOutcome.ok();
      }
      final result = await OpenFilex.open(dir);
      return result.type == ResultType.done
          ? const PtiloOpenOutcome.ok()
          : PtiloOpenOutcome.failed(result.message);
    } on MissingPluginException {
      return const PtiloOpenOutcome.failed('当前宿主未注册打开目录通道');
    } catch (e) {
      return PtiloOpenOutcome.failed('$e');
    }
  }

  /// 在系统默认浏览器中打开 http/https 外部链接（跨平台：macOS / Linux / Windows）。
  static Future<PtiloOpenOutcome> openExternalUrl(String url) async {
    final trimmed = url.trim();
    final uri = Uri.tryParse(trimmed);
    if (uri == null || (uri.scheme != 'http' && uri.scheme != 'https')) {
      return const PtiloOpenOutcome.failed('无效的外部链接');
    }
    try {
      if (Platform.isMacOS) {
        await Process.start('open', [
          trimmed,
        ], mode: ProcessStartMode.detached);
        return const PtiloOpenOutcome.ok();
      }
      if (Platform.isLinux) {
        await Process.start('xdg-open', [
          trimmed,
        ], mode: ProcessStartMode.detached);
        return const PtiloOpenOutcome.ok();
      }
      if (Platform.isWindows) {
        await Process.start('explorer', [
          trimmed,
        ], mode: ProcessStartMode.detached);
        return const PtiloOpenOutcome.ok();
      }
      return await launchUrl(uri, mode: LaunchMode.externalApplication)
          ? const PtiloOpenOutcome.ok()
          : const PtiloOpenOutcome.failed('Browser unavailable');
    } catch (e) {
      return PtiloOpenOutcome.failed('$e');
    }
  }
}
