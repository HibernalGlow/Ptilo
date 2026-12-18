import 'dart:async';

import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_shell_ui/venire_shell_ui.dart';

/// 宿主页级模块切换目标前缀（例如 `module:rossi`），与 Ptilo 站内工作空间 ID 隔离。
const String kPtiloHostModuleTargetPrefix = 'module:';

/// 构造宿主模块在站点切换器中的目标 ID。
String ptiloHostModuleTargetId(String moduleId) =>
    '$kPtiloHostModuleTargetPrefix$moduleId';

/// 若 [targetId] 指向 Venire 宿主模块，返回其 `moduleId`；否则返回 `null`。
String? ptiloHostModuleIdFromTarget(String targetId) {
  if (!targetId.startsWith(kPtiloHostModuleTargetPrefix)) return null;
  final moduleId = targetId.substring(kPtiloHostModuleTargetPrefix.length).trim();
  return moduleId.isEmpty ? null : moduleId;
}

/// 判断 [targetId] 是否为宿主模块切换目标。
bool isPtiloHostModuleTarget(String targetId) =>
    ptiloHostModuleIdFromTarget(targetId) != null;

/// 处理宿主模块切换目标（直接切到对应模块；在桌面多窗口模式下聚焦或打开其窗口）。
Future<bool> handlePtiloHostModuleTarget(
  BuildContext context,
  String targetId,
) async {
  final moduleId = ptiloHostModuleIdFromTarget(targetId);
  if (moduleId == null) return false;
  final shell = VenireShellScope.maybeOf(context);
  if (shell == null) return false;
  await shell.switchToModule(moduleId);
  return true;
}

String _hostModuleInitials(String name, String id) {
  final cleaned = name.replaceAll(RegExp(r'[^A-Za-z0-9\u4e00-\u9fa5]'), '');
  if (cleaned.length >= 2) return cleaned.substring(0, 2).toUpperCase();
  if (cleaned.isNotEmpty) return cleaned.toUpperCase();
  final idClean = id.replaceAll(RegExp(r'[^A-Za-z0-9]'), '');
  if (idClean.length >= 2) return idClean.substring(0, 2).toUpperCase();
  return 'MD';
}

/// 将当前 Venire 宿主中除 Ptilo 之外的顶层模块（如 Rossi）构造为站点切换器条目，
/// 支持直接切换过去以及在支持独立窗口的平台上以新窗口打开。
List<VenireSidebarWorkspaceItem> buildPtiloHostModuleSwitcherItems(
  BuildContext context, {
  double logoSize = 24,
}) {
  final shell = VenireShellScope.maybeOf(context);
  if (shell == null) return const [];
  final windowService = shell.windowService;
  final canOpenWindow = windowService?.supportsIndependentWindows == true;
  return [
    for (final module in shell.modules)
      if (module.descriptor.id != 'ptilo')
        VenireSidebarWorkspaceItem(
          id: ptiloHostModuleTargetId(module.descriptor.id),
          name: module.descriptor.displayName,
          iconText: _hostModuleInitials(
            module.descriptor.displayName,
            module.descriptor.id,
          ),
          subtitle: module.descriptor.summary,
          badgeText: module.descriptor.id == 'rossi' ? '阅读器' : '工作区',
          accentColor: module.descriptor.id == 'rossi'
              ? VenirePalettePreset.rossiCrimson.seedColor
              : null,
          pinned: true,
          leading: VenireAutoGlyphIcon.fromIconData(
            module.icon,
            size: logoSize,
          ),
          onOpenInNewWindow: canOpenWindow
              ? () => unawaited(
                  windowService!.openModuleWindow(module.descriptor.id),
                )
              : null,
          openInNewWindowTooltip:
              '在新窗口打开 ${module.descriptor.displayName}',
        ),
  ];
}
