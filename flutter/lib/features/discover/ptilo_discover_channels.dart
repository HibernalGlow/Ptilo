part of 'ptilo_discover_view.dart';

/// 发现页子频道枚举（1:1 对齐原版 `DiscoverChannel`：`04_discover_channel.png`）。
enum PtiloDiscoverChannel {
  recommend('为你推荐'),
  ranking('排行榜'),
  following('关注动态'),
  latest('最新作品');

  const PtiloDiscoverChannel(this.label);
  final String label;
}

/// 发现页榜单子维度（1:1 对齐原版 `04_discover_channel.png`）。
enum PtiloDiscoverRankingPeriod {
  day('今日榜', PtiloRankingDimension.day),
  week('本周榜', PtiloRankingDimension.week),
  month('本月榜', PtiloRankingDimension.month),
  original('原创榜', PtiloRankingDimension.weekOriginal),
  rookie('新人榜', PtiloRankingDimension.weekRookie);

  const PtiloDiscoverRankingPeriod(this.label, this.dimension);
  final String label;
  final PtiloRankingDimension dimension;
}
