part of 'ptilo_gap_fixes_test.dart';

void registerRankingCatalogGapTest() {
  test(
    'GAP-SRCH-005: ranking catalog matches 19 CMP/Rust modes with R-18 filter',
    () {
      final nonLocal = PtiloRankingDimension.forCategory(
        includeR18: true,
        includeLocal: false,
      );
      expect(nonLocal.length, 19);
      expect(
        PtiloRankingDimension.forCategory(
          manga: false,
          includeR18: true,
          includeLocal: false,
        ).length,
        14,
      );
      expect(
        PtiloRankingDimension.forCategory(
          manga: true,
          includeR18: true,
          includeLocal: false,
        ).length,
        5,
      );
      final safeOnly = PtiloRankingDimension.forCategory(
        includeR18: false,
        includeLocal: false,
      );
      expect(safeOnly.every((d) => !d.isR18), isTrue);
      expect(safeOnly.length, 12);
    },
  );
}
