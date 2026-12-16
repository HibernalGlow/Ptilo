import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/features/search/ptilo_booru_search_input.dart';

void main() {
  group('Booru space/underscore dual-mode search input', () {
    test('detects Booru tag sources accurately', () {
      expect(isBooruTagSearchSource('danbooru'), isTrue);
      expect(isBooruTagSearchSource('gelbooru'), isTrue);
      expect(isBooruTagSearchSource('aibooru'), isTrue);
      expect(isBooruTagSearchSource('pixiv'), isFalse);
      expect(isBooruTagSearchSource('kemono'), isFalse);
      expect(isBooruTagSearchSource('pawchive'), isFalse);
    });

    test('formats regular tags with spaces while preserving metatags', () {
      expect(formatBooruTagForDisplay('blue_eyes'), 'blue eyes');
      expect(
        formatBooruTagForDisplay('-looking_at_viewer'),
        '-looking at viewer',
      );
      expect(formatBooruTagForDisplay('~silver_hair'), '~silver hair');
      expect(formatBooruTagForDisplay('order:score'), 'order:score');
      expect(formatBooruTagForDisplay('rating:g,s'), 'rating:g,s');
      expect(formatBooruTagForDisplay('sort:score:desc'), 'sort:score:desc');
    });

    test(
      'chip mode normalizes single multi-word tags and preserves pasted raw syntax',
      () {
        expect(parseBooruSingleTagInput('blue eyes'), ['blue_eyes']);
        expect(parseBooruSingleTagInput('-long hair'), ['-long_hair']);
        expect(parseBooruSingleTagInput('~silver hair'), ['~silver_hair']);
        expect(
          parseBooruSingleTagInput('1girl rating:g order:score'),
          ['1girl', 'rating:g', 'order:score'],
        );
        expect(
          parseBooruSingleTagInput('blue_eyes blonde_hair'),
          ['blue_eyes', 'blonde_hair'],
        );
      },
    );

    test('extracts space-tolerant autocomplete candidates in both modes', () {
      final chipCands = extractBooruAutocompleteCandidates(
        'looking at viewer',
        chipMode: true,
      );
      expect(chipCands.map((c) => c.query).toList(), ['looking_at_viewer']);

      final chipTrailing = extractBooruAutocompleteCandidates(
        'stirrup ',
        chipMode: true,
      );
      expect(chipTrailing.map((c) => c.query).toList(), ['stirrup_']);

      final rawCompound = extractBooruAutocompleteCandidates(
        '1girl blue ey',
        chipMode: false,
      );
      expect(rawCompound.map((c) => c.query).toList(), ['blue_ey', 'ey']);

      final rawTrailing = extractBooruAutocompleteCandidates(
        '1girl stirrup ',
        chipMode: false,
      );
      expect(rawTrailing.map((c) => c.query).toList(), ['stirrup_']);
    });

    test(
      'replaces multi-word space tokens cleanly in raw mode and preserves operators in chip mode',
      () {
        expect(
          replaceBooruAutocompleteInRawQuery('1girl blue ey', 'blue_eyes'),
          '1girl blue_eyes',
        );
        expect(
          replaceBooruAutocompleteInRawQuery('1girl -blue ey', 'blue_eyes'),
          '1girl -blue_eyes',
        );
        expect(
          replaceBooruAutocompleteInRawQuery(
            '1girl stirrup ',
            'stirrup_legwear',
          ),
          '1girl stirrup_legwear',
        );
        expect(
          commitBooruAutocompleteToChips(
            committedChips: const ['1girl'],
            currentDraft: '-blue ey',
            selectedTag: 'blue_eyes',
          ),
          ['1girl', '-blue_eyes'],
        );
      },
    );
  });
}
