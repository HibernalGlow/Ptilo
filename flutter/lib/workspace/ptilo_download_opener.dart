import 'dart:io';

import 'package:file_selector/file_selector.dart' as file_selector;
import 'package:flutter/foundation.dart' show kIsWeb;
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

/// 下载产物与外部打开的“默认应用 / 指定程序 / 系统选择器 / 打开所在目录”统一入口。
///
/// - 桌面端（macOS / Windows / Linux）：支持系统默认程序与用户指定程序；
/// - 移动端（Android / iOS）：文件走 `open_filex`（Android 支持 `FileProvider` + `ACTION_VIEW`
///   与宿主 `file_open` 通道的应用选择器），目录走宿主 `file_open` 通道，链接走 `url_launcher`。
abstract final class PtiloDownloadOpener {
  static const MethodChannel _android = MethodChannel(
    'com.hibernalglow.ptilo/file_open',
  );

  /// 桌面端支持选择并记住自定义打开程序路径；移动端走系统应用选择器。
  static bool get supportsCustomProgramPath =>
      !kIsWeb && (Platform.isMacOS || Platform.isWindows || Platform.isLinux);

  /// 从程序路径提取适合菜单展示的短名称。
  static String programDisplayName(String programPath) {
    final trimmed = programPath.trim().replaceAll(RegExp(r'[/\\]+$'), '');
    if (trimmed.isEmpty) return '';
    final segments = trimmed.split(RegExp(r'[/\\]'));
    final fileName = segments.isNotEmpty ? segments.last : trimmed;
    final lower = fileName.toLowerCase();
    if (lower.endsWith('.app') || lower.endsWith('.exe')) {
      final stripped = fileName.substring(0, fileName.length - 4);
      if (stripped.isNotEmpty) return stripped;
    }
    return fileName;
  }

  /// 桌面端选择外部应用程序路径（macOS 优先原生应用选择器，其余平台走文件选择器）。
  static Future<String?> pickExternalProgram({
    String title = '选择用于打开的程序',
  }) async {
    if (!supportsCustomProgramPath) return null;
    if (Platform.isMacOS) {
      final escapedTitle = title.replaceAll('"', r'\"');
      try {
        final res = await Process.run('osascript', [
          '-e',
          'POSIX path of (choose application with prompt "$escapedTitle")',
        ]);
        if (res.exitCode == 0) {
          final out = '${res.stdout}'.trim().replaceAll(RegExp(r'/+$'), '');
          if (out.isNotEmpty) return out;
        }
        // exitCode != 0 且包含 -128 表示用户主动取消，不再重复弹出文件选择器。
        if ('${res.stderr}'.contains('-128')) return null;
      } catch (_) {
        // 回落到 file_selector
      }
    }
    try {
      final picked = await file_selector.openFile(
        confirmButtonText: '选择',
        initialDirectory: Platform.isMacOS && Directory('/Applications').existsSync()
            ? '/Applications'
            : null,
      );
      final path = picked?.path.trim() ?? '';
      return path.isEmpty ? null : path;
    } catch (_) {
      return null;
    }
  }

  /// 用系统默认应用或指定程序打开文件；路径是目录时转为打开目录。
  static Future<PtiloOpenOutcome> openFile(
    String path, {
    String? mimeType,
    String? programPath,
  }) async {
    final target = path.trim();
    if (target.isEmpty) return const PtiloOpenOutcome.failed('路径为空');
    if (await Directory(target).exists()) return openDirectory(target);
    if (!await File(target).exists()) {
      return const PtiloOpenOutcome.failed('文件不存在，可能已被移动或删除');
    }
    final customProgram = programPath?.trim() ?? '';
    if (customProgram.isNotEmpty && supportsCustomProgramPath) {
      return _launchWithCustomProgram(customProgram, target);
    }
    try {
      final result = await OpenFilex.open(target, type: mimeType);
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

  /// 移动端弹出系统应用选择器打开文件（Android 走宿主 `Intent.createChooser`，不支持时回落 `openFile`）。
  static Future<PtiloOpenOutcome> openFileWithChooser(
    String path, {
    String? mimeType,
  }) async {
    final target = path.trim();
    if (target.isEmpty) return const PtiloOpenOutcome.failed('路径为空');
    if (!await File(target).exists()) {
      return const PtiloOpenOutcome.failed('文件不存在，可能已被移动或删除');
    }
    if (!kIsWeb && Platform.isAndroid) {
      try {
        final ok = await _android.invokeMethod<bool>('openFileWithChooser', {
          'path': target,
          'mimeType': mimeType ?? 'text/plain',
        });
        if (ok == true) return const PtiloOpenOutcome.ok();
      } on MissingPluginException {
        // 宿主未注册 chooser 通道时回落 open_filex。
      } catch (_) {
        // 回落 open_filex。
      }
    }
    return openFile(target, mimeType: mimeType);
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

  /// 在系统默认浏览器或指定程序中打开 http/https 外部链接（跨平台：Desktop & Mobile）。
  static Future<PtiloOpenOutcome> openExternalUrl(
    String url, {
    String? programPath,
  }) async {
    final trimmed = url.trim();
    final uri = Uri.tryParse(trimmed);
    if (uri == null || (uri.scheme != 'http' && uri.scheme != 'https')) {
      return const PtiloOpenOutcome.failed('无效的外部链接');
    }
    final customProgram = programPath?.trim() ?? '';
    if (customProgram.isNotEmpty && supportsCustomProgramPath) {
      return _launchWithCustomProgram(customProgram, trimmed);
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

  static Future<PtiloOpenOutcome> _launchWithCustomProgram(
    String programPath,
    String target,
  ) async {
    final isDir = await Directory(programPath).exists();
    final isFile = await File(programPath).exists();
    if (!isDir && !isFile) {
      return PtiloOpenOutcome.failed('指定的程序不存在：$programPath');
    }
    try {
      if (Platform.isMacOS &&
          (programPath.toLowerCase().endsWith('.app') || isDir)) {
        await Process.start(
          'open',
          ['-a', programPath, target],
          mode: ProcessStartMode.detached,
        );
      } else {
        await Process.start(
          programPath,
          [target],
          mode: ProcessStartMode.detached,
        );
      }
      return const PtiloOpenOutcome.ok();
    } catch (e) {
      return PtiloOpenOutcome.failed('$e');
    }
  }
}
