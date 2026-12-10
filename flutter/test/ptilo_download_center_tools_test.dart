import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';

import 'package:ptilo_flutter/features/downloads/ptilo_download_batch_actions.dart';
import 'package:ptilo_flutter/features/downloads/ptilo_download_center_tools.dart';

PtiloDownloadTaskSummary _task(
  String id,
  String status, {
  int bytes = 0,
  String title = '',
  String source = 'pixiv',
}) => PtiloDownloadTaskSummary(
  taskId: id,
  title: title,
  workId: 1,
  status: status,
  outputPath: '',
  downloadedBytes: bytes,
  sourceId: source,
);

void main() {
  group('PtiloDownloadSpeedMeter', () {
    test('按两次快照的字节差 / 时间差推导速度', () {
      final m = PtiloDownloadSpeedMeter();
      final t0 = DateTime(2026, 12, 10, 12);
      m.sample([_task('a', 'downloading', bytes: 0)], now: t0);
      expect(m.bytesPerSec, 0);
      m.sample(
        [_task('a', 'downloading', bytes: 2048)],
        now: t0.add(const Duration(seconds: 2)),
      );
      expect(m.bytesPerSec, 1024);
    });

    test('没有活动任务时速度归零', () {
      final m = PtiloDownloadSpeedMeter();
      final t0 = DateTime(2026, 12, 10, 12);
      m.sample([_task('a', 'downloading', bytes: 0)], now: t0);
      m.sample(
        [_task('a', 'downloading', bytes: 1000)],
        now: t0.add(const Duration(seconds: 1)),
      );
      m.sample(
        [_task('a', 'completed', bytes: 1000)],
        now: t0.add(const Duration(seconds: 2)),
      );
      expect(m.bytesPerSec, 0);
    });
  });

  test('五档筛选与状态分组对应', () {
    final tasks = [
      _task('1', 'downloading'),
      _task('2', 'queued'),
      _task('3', 'paused'),
      _task('4', 'failed'),
      _task('5', 'cancelled'),
      _task('6', 'completed'),
    ];
    int n(PtiloDownloadStatusGroup g) => ptiloFilterDownloads(tasks, g).length;
    expect(n(PtiloDownloadStatusGroup.all), 6);
    expect(n(PtiloDownloadStatusGroup.downloading), 1);
    expect(n(PtiloDownloadStatusGroup.waiting), 1);
    expect(n(PtiloDownloadStatusGroup.paused), 1);
    expect(n(PtiloDownloadStatusGroup.failed), 2);
  });

  test('按来源分组后同组任务相邻', () {
    final tasks = [
      _task('1', 'queued', source: 'pixiv'),
      _task('2', 'queued', source: 'danbooru'),
      _task('3', 'queued', source: 'pixiv'),
    ];
    final ids = [
      for (final t in ptiloSortByGroup(tasks, PtiloDownloadGrouping.source))
        t.taskId,
    ];
    expect(ids, ['1', '3', '2']);
  });

  test('字节格式化', () {
    expect(ptiloFormatBytes(0), '0 B');
    expect(ptiloFormatBytes(1536), '1.5 KB');
    expect(ptiloFormatBytes(3 * 1024 * 1024), '3.0 MB');
  });
}
