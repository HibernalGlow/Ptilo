import 'dart:io';

import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_notifications/venire_notifications.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

import 'package:ptilo_flutter/features/settings/ptilo_settings_store.dart';
import 'package:ptilo_flutter/workspace/ptilo_download_opener.dart';
import 'package:ptilo_flutter/workspace/ptilo_novel_body_loader.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 与 CMP `settings.ptiloExtensions.externalNovelProgram` 保持一致的设置键。
const String kPtiloExternalNovelProgramSettingKey =
    'ptiloExtensions.externalNovelProgram';

const _kNovelExternalOpenTopic = VenireNotifyTopic(
  id: 'ptilo.novel.externalOpen',
  policy: VenireNotifyPolicy.actionFeedback,
  throttle: Duration.zero,
);

/// 供单测注入的外部文件打开委托（默认走 [PtiloDownloadOpener]）。
typedef PtiloExternalFileLauncher = Future<PtiloOpenOutcome> Function({
  required String filePath,
  required String mimeType,
  String? programPath,
  required bool useChooser,
});

/// 供单测注入的外部网页打开委托（默认走 `controller.openArtworkInBrowser`）。
typedef PtiloExternalWebLauncher = Future<bool> Function({
  required PtiloArtworkItem novel,
  String? programPath,
});

/// 与 CMP `sanitizeExternalFileName` 对齐的安全文件名清洗。
String sanitizePtiloExternalFileName(String raw, String fallback) {
  final cleaned = raw
      .replaceAll(RegExp(r'[\\/:*?"<>|\x00-\x1F]+'), '_')
      .trim()
      .replaceAll(RegExp(r'^\.+|\.+$'), '');
  final effective = cleaned.isEmpty ? fallback : cleaned;
  return effective.length > 80 ? effective.substring(0, 80) : effective;
}

/// 与 CMP `PtiloNovelInspectorPane` 对齐的小说外发 TXT 正文拼装格式。
String formatPtiloNovelExternalText({
  required String title,
  required String authorName,
  String? seriesTitle,
  required String body,
}) {
  final buf = StringBuffer();
  buf.writeln(title);
  if (authorName.trim().isNotEmpty) {
    buf.writeln('作者：${authorName.trim()}');
  }
  final cleanSeries = (seriesTitle ?? '').trim();
  if (cleanSeries.isNotEmpty) {
    buf.writeln('系列：$cleanSeries');
  }
  buf.writeln();
  buf.write(body);
  return buf.toString();
}

/// 将小说正文写入临时 `.txt` 并调用系统默认程序 / 指定程序 / 移动端应用选择器打开。
Future<PtiloOpenOutcome> openPtiloNovelWithSystem({
  required PtiloWorkspaceController controller,
  required String novelId,
  required String title,
  required String authorName,
  String? seriesTitle,
  String? preloadedText,
  String? programPath,
  bool useChooser = false,
  BuildContext? context,
  PtiloExternalFileLauncher? fileLauncher,
}) async {
  final rawId = normalizePtiloNovelId(novelId.trim());
  String resolvedTitle = title.trim();
  String resolvedAuthor = authorName.trim();
  String? resolvedSeries = seriesTitle?.trim();
  String body = (preloadedText ?? '').trim();

  if (body.isEmpty) {
    final res = await ensurePtiloNovelBody(controller, rawId);
    final read = res.read;
    if (read == null || read.text.trim().isEmpty) {
      final reason = res.error != null ? '未能获取小说正文：${res.error}' : '未能获取小说正文';
      _notifyExternalOpen(
        context != null && context.mounted ? context : null,
        title: '无法调用系统打开',
        message: reason,
        tone: VenireTone.error,
      );
      return PtiloOpenOutcome.failed(reason);
    }
    body = read.text;
    if (read.title.trim().isNotEmpty) resolvedTitle = read.title.trim();
    if (read.authorName.trim().isNotEmpty) {
      resolvedAuthor = read.authorName.trim();
    }
    if ((read.seriesTitle ?? '').trim().isNotEmpty) {
      resolvedSeries = read.seriesTitle!.trim();
    }
  }

  final displayTitle = resolvedTitle.isNotEmpty ? resolvedTitle : '小说 #$rawId';
  final fullText = formatPtiloNovelExternalText(
    title: displayTitle,
    authorName: resolvedAuthor,
    seriesTitle: resolvedSeries,
    body: body,
  );
  final safeTitle = sanitizePtiloExternalFileName(
    '${rawId}_$displayTitle',
    'novel_$rawId',
  );
  final dir = Directory('${Directory.systemTemp.path}/ptilo_external_open');
  if (!dir.existsSync()) {
    dir.createSync(recursive: true);
  }
  final destFile = File('${dir.path}/$safeTitle.txt');
  destFile.writeAsStringSync(fullText, flush: true);

  final launcher = fileLauncher ?? _defaultFileLauncher;
  final outcome = await launcher(
    filePath: destFile.path,
    mimeType: 'text/plain',
    programPath: programPath,
    useChooser: useChooser,
  );
  if (!outcome.ok) {
    _notifyExternalOpen(
      context != null && context.mounted ? context : null,
      title: '外部程序打开失败',
      message: outcome.reason ?? '未能打开小说文件',
      tone: VenireTone.error,
    );
  }
  return outcome;
}

Future<PtiloOpenOutcome> _defaultFileLauncher({
  required String filePath,
  required String mimeType,
  String? programPath,
  required bool useChooser,
}) {
  if (useChooser) {
    return PtiloDownloadOpener.openFileWithChooser(
      filePath,
      mimeType: mimeType,
    );
  }
  return PtiloDownloadOpener.openFile(
    filePath,
    mimeType: mimeType,
    programPath: programPath,
  );
}

void _notifyExternalOpen(
  BuildContext? context, {
  required String title,
  String? message,
  VenireTone tone = VenireTone.info,
}) {
  VenireNotifyGateway.instance.submit(
    VenireNotifyEvent(
      topic: _kNovelExternalOpenTopic,
      title: title,
      message: message,
      tone: tone,
      duration: const Duration(seconds: 4),
      userInitiated: true,
      context: context != null && context.mounted ? context : null,
    ),
  );
}

enum _NovelExternalAction {
  openDefault,
  openSavedProgram,
  pickProgram,
  clearProgram,
  openChooser,
  openWebDefault,
  openWebSavedProgram,
}

/// 1:1 复刻 CMP `DetailExternalOpenMenuButton`：
/// - 桌面端支持：系统默认程序打开小说、记住并调用指定程序打开、清除已记住程序、浏览器/指定程序打开原网页；
/// - 移动端支持：系统默认程序打开小说、系统应用选择器打开小说、系统默认浏览器打开原网页。
class PtiloNovelExternalOpenButton extends StatefulWidget {
  const PtiloNovelExternalOpenButton({
    super.key,
    required this.novel,
    required this.controller,
    this.settingsStore,
    this.supportsCustomProgramPath,
    this.fileLauncher,
    this.webLauncher,
    this.programPicker,
  });

  final PtiloArtworkItem novel;
  final PtiloWorkspaceController controller;
  final PtiloSettingsStore? settingsStore;
  final bool? supportsCustomProgramPath;
  final PtiloExternalFileLauncher? fileLauncher;
  final PtiloExternalWebLauncher? webLauncher;
  final Future<String?> Function()? programPicker;

  @override
  State<PtiloNovelExternalOpenButton> createState() =>
      _PtiloNovelExternalOpenButtonState();
}

class _PtiloNovelExternalOpenButtonState
    extends State<PtiloNovelExternalOpenButton> {
  bool _busy = false;
  String? _localSavedProgram;

  bool get _supportsCustomProgram =>
      widget.supportsCustomProgramPath ??
      PtiloDownloadOpener.supportsCustomProgramPath;

  String get _savedProgramPath =>
      (_localSavedProgram ??
              widget.settingsStore?.stringValue(
                kPtiloExternalNovelProgramSettingKey,
                '',
              ) ??
              '')
          .trim();

  Future<void> _saveProgramPath(String nextPath) async {
    final trimmed = nextPath.trim();
    if (mounted) {
      setState(() => _localSavedProgram = trimmed);
    }
    await widget.settingsStore?.setValue(
      kPtiloExternalNovelProgramSettingKey,
      trimmed,
    );
  }

  Future<void> _runBusy(Future<void> Function() task) async {
    if (_busy) return;
    setState(() => _busy = true);
    try {
      await task();
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  Future<void> _openNovelFile({
    String? programPath,
    bool useChooser = false,
  }) => _runBusy(() async {
    await openPtiloNovelWithSystem(
      controller: widget.controller,
      novelId: widget.novel.id,
      title: widget.novel.title,
      authorName: widget.novel.artistName,
      seriesTitle: widget.novel.seriesTitle,
      programPath: programPath,
      useChooser: useChooser,
      context: context,
      fileLauncher: widget.fileLauncher,
    );
  });

  Future<void> _openNovelUrl({String? programPath}) => _runBusy(() async {
    if (widget.webLauncher != null) {
      await widget.webLauncher!(novel: widget.novel, programPath: programPath);
      return;
    }
    await widget.controller.openArtworkInBrowser(
      widget.novel,
      programPath: programPath,
    );
  });

  Future<void> _handleAction(_NovelExternalAction action) async {
    switch (action) {
      case _NovelExternalAction.openDefault:
        await _openNovelFile();
      case _NovelExternalAction.openSavedProgram:
        final path = _savedProgramPath;
        if (path.isNotEmpty) {
          await _openNovelFile(programPath: path);
        }
      case _NovelExternalAction.pickProgram:
        final picker =
            widget.programPicker ??
            () => PtiloDownloadOpener.pickExternalProgram(
              title: '选择用于打开小说的程序',
            );
        final picked = await picker();
        if (picked != null && picked.trim().isNotEmpty) {
          await _saveProgramPath(picked);
          await _openNovelFile(programPath: picked.trim());
        }
      case _NovelExternalAction.clearProgram:
        await _saveProgramPath('');
        if (mounted) {
          _notifyExternalOpen(context, title: '已清除指定的外部程序');
        }
      case _NovelExternalAction.openChooser:
        await _openNovelFile(useChooser: true);
      case _NovelExternalAction.openWebDefault:
        await _openNovelUrl();
      case _NovelExternalAction.openWebSavedProgram:
        final path = _savedProgramPath;
        if (path.isNotEmpty) {
          await _openNovelUrl(programPath: path);
        }
    }
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final saved = _savedProgramPath;
    final savedName = saved.isNotEmpty
        ? PtiloDownloadOpener.programDisplayName(saved)
        : '';

    return PopupMenuButton<_NovelExternalAction>(
      key: const ValueKey('ptilo_novel_external_open_btn'),
      enabled: !_busy,
      tooltip: '使用系统默认或指定程序打开',
      shape: VenireShapeTokens.all(18),
      onSelected: _handleAction,
      itemBuilder: (ctx) => <PopupMenuEntry<_NovelExternalAction>>[
        const PopupMenuItem<_NovelExternalAction>(
          key: ValueKey('ptilo_novel_external_open_default'),
          value: _NovelExternalAction.openDefault,
          child: Row(
            children: [
              GlyphIcon(AppGlyphs.openExternal, size: 18),
              SizedBox(width: 10),
              Text('用系统默认程序打开小说'),
            ],
          ),
        ),
        if (_supportsCustomProgram) ...[
          if (saved.isNotEmpty)
            PopupMenuItem<_NovelExternalAction>(
              key: const ValueKey('ptilo_novel_external_open_saved'),
              value: _NovelExternalAction.openSavedProgram,
              child: Row(
                children: [
                  const GlyphIcon(AppGlyphs.settings, size: 18),
                  const SizedBox(width: 10),
                  Flexible(
                    child: Text(
                      '用指定程序打开 ($savedName)',
                      overflow: TextOverflow.ellipsis,
                    ),
                  ),
                ],
              ),
            ),
          PopupMenuItem<_NovelExternalAction>(
            key: const ValueKey('ptilo_novel_external_pick_program'),
            value: _NovelExternalAction.pickProgram,
            child: Row(
              children: [
                const GlyphIcon(AppGlyphs.folder, size: 18),
                const SizedBox(width: 10),
                Text(saved.isNotEmpty ? '更换指定程序并打开…' : '选择指定程序打开…'),
              ],
            ),
          ),
          if (saved.isNotEmpty)
            PopupMenuItem<_NovelExternalAction>(
              key: const ValueKey('ptilo_novel_external_clear_program'),
              value: _NovelExternalAction.clearProgram,
              child: Row(
                children: [
                  GlyphIcon(AppGlyphs.close, size: 18, color: scheme.error),
                  const SizedBox(width: 10),
                  Text('清除已记住的指定程序', style: TextStyle(color: scheme.error)),
                ],
              ),
            ),
        ] else
          const PopupMenuItem<_NovelExternalAction>(
            key: ValueKey('ptilo_novel_external_open_chooser'),
            value: _NovelExternalAction.openChooser,
            child: Row(
              children: [
                GlyphIcon(AppGlyphs.folder, size: 18),
                SizedBox(width: 10),
                Text('选择其他程序打开小说…'),
              ],
            ),
          ),
        const PopupMenuDivider(),
        const PopupMenuItem<_NovelExternalAction>(
          key: ValueKey('ptilo_novel_external_open_web'),
          value: _NovelExternalAction.openWebDefault,
          child: Row(
            children: [
              GlyphIcon(AppGlyphs.globe, size: 18),
              SizedBox(width: 10),
              Text('在系统默认浏览器中打开原网页'),
            ],
          ),
        ),
        if (_supportsCustomProgram && saved.isNotEmpty)
          PopupMenuItem<_NovelExternalAction>(
            key: const ValueKey('ptilo_novel_external_open_web_saved'),
            value: _NovelExternalAction.openWebSavedProgram,
            child: Row(
              children: [
                const GlyphIcon(AppGlyphs.globe, size: 18),
                const SizedBox(width: 10),
                Flexible(
                  child: Text(
                    '用指定程序打开原网页 ($savedName)',
                    overflow: TextOverflow.ellipsis,
                  ),
                ),
              ],
            ),
          ),
      ],
      child: IgnorePointer(
        child: VenireShapedButton(
          surface: VenireShapeSurface.mediaAccent,
          salt: 2,
          size: 40,
          tooltip: '使用系统默认或指定程序打开',
          backgroundColor: scheme.surfaceContainerHigh,
          foregroundColor: scheme.onSurfaceVariant,
          onPressed: _busy ? null : () {},
          icon: _busy
              ? const SizedBox(
                  width: 18,
                  height: 18,
                  child: CircularProgressIndicator(strokeWidth: 2),
                )
              : const GlyphIcon(AppGlyphs.openExternal, size: 18),
        ),
      ),
    );
  }
}
