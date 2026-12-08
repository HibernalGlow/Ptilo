import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/workspace/ptilo_workspace_controller.dart';

/// 取小说真实正文的结果：[read] 非空即可移交阅读器，否则 [error] 说明失败原因。
typedef PtiloNovelBodyResult = ({PtiloNovelRead? read, Object? error});

/// 入口可能传 `29780277` 或 `novel:29780277`，统一去掉 `novel:` 前缀。
String normalizePtiloNovelId(String novelId) => novelId.startsWith('novel:')
    ? novelId.substring('novel:'.length)
    : novelId;

/// 优先读 `novelReadCache`，缺失时经 `novel.read` 拉取并回填缓存。
/// 不吞错误、不拿标题/简介兜底：调用方据 [PtiloNovelBodyResult.error] 提示用户。
Future<PtiloNovelBodyResult> ensurePtiloNovelBody(
  PtiloWorkspaceController controller,
  String novelId,
) async {
  final raw = normalizePtiloNovelId(novelId.trim());
  final key = 'novel:$raw';
  final cached = controller.novelReadCache[key];
  if (cached != null && cached.text.trim().isNotEmpty) {
    return (read: cached, error: null);
  }
  final nid = int.tryParse(raw);
  if (nid == null || nid <= 0) {
    return (read: null, error: '无效的小说 ID：$novelId');
  }
  try {
    final read = await controller.client.readNovel(nid);
    if (read.text.trim().isEmpty) {
      return (read: null, error: '正文为空');
    }
    controller.novelReadCache[key] = read;
    return (read: read, error: null);
  } catch (e) {
    return (read: null, error: e);
  }
}
