import 'package:flutter/material.dart';
import 'package:ptilo_flutter/features/web_media/ptilo_web_media_models.dart';
import 'package:ptilo_flutter/features/web_media/ptilo_web_media_work_mapper.dart';

/// Reports rejected scan entries, then creates the transferable artwork used
/// by Ptilo's existing detail surface.
Future<PtiloWebMediaWork?> presentPtiloWebMediaSelection(
  BuildContext context,
  PtiloWebMediaScanResult result,
) async {
  if (result.rejectedItems.isNotEmpty) {
    await showPtiloWebMediaRejectionDialog(context, result.rejectedItems);
  }
  if (!context.mounted || result.transferableItems.isEmpty) {
    result.releaseSourceHeaders();
    return null;
  }
  return PtiloWebMediaWorkMapper.create(
    result,
    colorScheme: Theme.of(context).colorScheme,
  );
}
