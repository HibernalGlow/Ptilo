import 'package:flutter/material.dart';
import 'package:venire_design_system/venire_design_system.dart';

/// Material 3 Expressive 日期/时间范围选择结果（1:1 对齐 CMP `ExpressiveDateTimeRangeResult`）。
final class PtiloDateRangeResult {
  const PtiloDateRangeResult({
    required this.unrestricted,
    this.start,
    this.end,
  });

  final bool unrestricted;
  final DateTime? start;
  final DateTime? end;

  String? get startIsoDate => start == null ? null : formatIsoDate(start!);
  String? get endIsoDate => end == null ? null : formatIsoDate(end!);

  static String formatIsoDate(DateTime d) =>
      '${d.year.toString().padLeft(4, '0')}-'
      '${d.month.toString().padLeft(2, '0')}-'
      '${d.day.toString().padLeft(2, '0')}';

  static String formatCompact(DateTime d, {required bool includeTime}) {
    final date = formatIsoDate(d);
    if (!includeTime) return date;
    return '$date ${d.hour.toString().padLeft(2, '0')}:${d.minute.toString().padLeft(2, '0')}';
  }
}

enum _Granularity { year, month, day, hour, minute }

/// 1:1 复刻并优化 CMP `PtiloExpressiveDateTimeRangeDialog`：
/// - 快捷区间胶囊（不限时间 / 24h / 近7天 / 近30天 / 近半年 / 近1年）
/// - 联体开始/结束端点切换器（`开始 · ...` | `结束 · ...`）
/// - 顶部常驻粒度切换条（`年 | 月 | 日` 或 `年 | 月 | 日 | 时 | 分`，选择不强制跳级）
/// - 支持键盘直输（YYYY-MM-DD / YYYY-MM-DD HH:mm）+ 可视化年/月/日历/时/分网格联动
Future<PtiloDateRangeResult?> showPtiloExpressiveDateTimeRangeDialog(
  BuildContext context, {
  required String title,
  String? subtitle,
  bool includeTime = false,
  bool allowUnrestricted = true,
  bool initialUnrestricted = false,
  DateTime? initialStart,
  DateTime? initialEnd,
  String confirmLabel = '应用',
}) {
  return showVenireOverlay<PtiloDateRangeResult>(
    context: context,
    builder: (ctx) => Dialog(
      key: const ValueKey('ptilo_expressive_datetime_range_dialog'),
      backgroundColor: Theme.of(ctx).colorScheme.surfaceContainerLow,
      shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(28)),
      insetPadding: const EdgeInsets.symmetric(horizontal: 16, vertical: 20),
      child: ConstrainedBox(
        constraints: const BoxConstraints(minWidth: 340, maxWidth: 520),
        child: _ExpressiveDateTimeRangeBody(
          title: title,
          subtitle: subtitle,
          includeTime: includeTime,
          allowUnrestricted: allowUnrestricted,
          initialUnrestricted: initialUnrestricted,
          initialStart: initialStart,
          initialEnd: initialEnd,
          confirmLabel: confirmLabel,
        ),
      ),
    ),
  );
}

class _ExpressiveDateTimeRangeBody extends StatefulWidget {
  const _ExpressiveDateTimeRangeBody({
    required this.title,
    required this.subtitle,
    required this.includeTime,
    required this.allowUnrestricted,
    required this.initialUnrestricted,
    required this.initialStart,
    required this.initialEnd,
    required this.confirmLabel,
  });

  final String title;
  final String? subtitle;
  final bool includeTime;
  final bool allowUnrestricted;
  final bool initialUnrestricted;
  final DateTime? initialStart;
  final DateTime? initialEnd;
  final String confirmLabel;

  @override
  State<_ExpressiveDateTimeRangeBody> createState() =>
      _ExpressiveDateTimeRangeBodyState();
}

class _ExpressiveDateTimeRangeBodyState
    extends State<_ExpressiveDateTimeRangeBody> {
  static const _minYear = 2007;
  late final int _maxYear = DateTime.now().year + 1;
  late final DateTime _today = _dateOnly(DateTime.now());

  late bool _unrestricted =
      widget.allowUnrestricted && widget.initialUnrestricted;
  late DateTime? _start = widget.initialStart;
  late DateTime? _end = widget.initialEnd;
  bool _editingEnd = false;
  _Granularity _granularity = _Granularity.day;
  int _minuteStep = 5;
  late int _yearPageStart;
  late DateTime _calendarMonth;

  late final TextEditingController _textCtrl = TextEditingController();
  bool _textInvalid = false;

  DateTime? get _activeValue => _editingEnd ? _end : _start;

  DateTime get _displayValue =>
      _activeValue ??
      (_editingEnd
          ? DateTime(_today.year, _today.month, _today.day, 23, 59)
          : DateTime(_today.year, _today.month, _today.day, 0, 0));

  bool get _rangeValid =>
      _unrestricted || _start == null || _end == null || !_start!.isAfter(_end!);

  @override
  void initState() {
    super.initState();
    final d = _displayValue;
    _calendarMonth = DateTime(d.year, d.month, 1);
    _yearPageStart = _alignedYearPage(d.year);
    _syncTextFromActive();
  }

  @override
  void dispose() {
    _textCtrl.dispose();
    super.dispose();
  }

  static DateTime _dateOnly(DateTime d) => DateTime(d.year, d.month, d.day);

  int _alignedYearPage(int year) {
    final aligned = ((year - _minYear) ~/ 12) * 12 + _minYear;
    return aligned.clamp(_minYear, (_maxYear - 11).clamp(_minYear, _maxYear));
  }

  void _syncTextFromActive() {
    final v = _activeValue;
    _textCtrl.text = v == null
        ? ''
        : PtiloDateRangeResult.formatCompact(v, includeTime: widget.includeTime);
    _textInvalid = false;
  }

  void _updateActive(DateTime? next) {
    setState(() {
      _unrestricted = false;
      if (_editingEnd) {
        _end = next;
      } else {
        _start = next;
      }
      if (next != null) {
        _calendarMonth = DateTime(next.year, next.month, 1);
        _yearPageStart = _alignedYearPage(next.year);
      }
      _syncTextFromActive();
    });
  }

  DateTime? _parseFlexible(String raw) {
    final trimmed = raw.trim();
    if (trimmed.isEmpty) return null;
    final parts = trimmed.split(RegExp(r'[\sT]+'));
    final dateMatch = RegExp(r'^(\d{4})-(\d{1,2})-(\d{1,2})$').firstMatch(
      parts.first,
    );
    if (dateMatch == null) return null;
    final y = int.tryParse(dateMatch.group(1)!);
    final m = int.tryParse(dateMatch.group(2)!);
    final d = int.tryParse(dateMatch.group(3)!);
    if (y == null || m == null || d == null) return null;
    if (y < _minYear || y > _maxYear || m < 1 || m > 12) return null;
    final maxD = DateUtils.getDaysInMonth(y, m);
    if (d < 1 || d > maxD) return null;
    var hh = _editingEnd ? 23 : 0;
    var mm = _editingEnd ? 59 : 0;
    if (parts.length > 1) {
      final tm = RegExp(r'^(\d{1,2}):(\d{1,2})$').firstMatch(parts[1]);
      if (tm == null) return null;
      final h = int.tryParse(tm.group(1)!);
      final min = int.tryParse(tm.group(2)!);
      if (h == null || min == null || h < 0 || h > 23 || min < 0 || min > 59) {
        return null;
      }
      hh = h;
      mm = min;
    }
    return DateTime(y, m, d, hh, mm);
  }

  DateTime _withDate(DateTime base, int y, int m, int d) {
    final clampedDay = d.clamp(1, DateUtils.getDaysInMonth(y, m));
    return DateTime(y, m, clampedDay, base.hour, base.minute);
  }

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final display = _displayValue;
    final tabs = widget.includeTime
        ? _Granularity.values
        : const [_Granularity.year, _Granularity.month, _Granularity.day];

    return VenireExpressiveThemeBridge(
      child: SingleChildScrollView(
        padding: const EdgeInsets.fromLTRB(18, 16, 18, 16),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            // Header
            Row(
              children: [
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        widget.title,
                        style: tt.titleLarge?.copyWith(
                          fontWeight: FontWeight.w800,
                        ),
                      ),
                      if (widget.subtitle != null &&
                          widget.subtitle!.isNotEmpty) ...[
                        const SizedBox(height: 2),
                        Text(
                          widget.subtitle!,
                          style: tt.bodySmall?.copyWith(
                            color: scheme.onSurfaceVariant,
                          ),
                        ),
                      ],
                    ],
                  ),
                ),
                IconButton.filledTonal(
                  visualDensity: VisualDensity.compact,
                  onPressed: () => Navigator.of(context).pop(),
                  icon: const GlyphIcon(AppGlyphs.close, size: 18),
                ),
              ],
            ),
            const SizedBox(height: 12),
            // Quick presets + 不限时间
            SingleChildScrollView(
              scrollDirection: Axis.horizontal,
              child: Row(
                children: [
                  if (widget.allowUnrestricted) ...[
                    _QuickPill(
                      label: '不限时间',
                      selected: _unrestricted,
                      emphasized: true,
                      onTap: () => setState(() {
                        _unrestricted = true;
                        _start = null;
                        _end = null;
                        _syncTextFromActive();
                      }),
                    ),
                    const SizedBox(width: 6),
                  ],
                  for (final (label, days) in const [
                    ('24h', 1),
                    ('近 7 天', 7),
                    ('近 30 天', 30),
                    ('近半年', 180),
                    ('近 1 年', 365),
                  ]) ...[
                    _QuickPill(
                      label: label,
                      selected:
                          !_unrestricted &&
                          _start != null &&
                          _end != null &&
                          _dateOnly(_start!) ==
                              _today.subtract(Duration(days: days - 1)) &&
                          _dateOnly(_end!) == _today,
                      onTap: () {
                        final s = _today.subtract(Duration(days: days - 1));
                        setState(() {
                          _unrestricted = false;
                          _start = DateTime(s.year, s.month, s.day, 0, 0);
                          _end = DateTime(
                            _today.year,
                            _today.month,
                            _today.day,
                            23,
                            59,
                          );
                          _calendarMonth = DateTime(
                            _displayValue.year,
                            _displayValue.month,
                            1,
                          );
                          _syncTextFromActive();
                        });
                      },
                    ),
                    const SizedBox(width: 6),
                  ],
                ],
              ),
            ),
            const SizedBox(height: 10),
            // Start / End connected selector
            ConnectedButtonGroup.singleSelect<bool>(
              size: ConnectedButtonSize.s,
              selected: _editingEnd,
              onChanged: (isEnd) => setState(() {
                _unrestricted = false;
                _editingEnd = isEnd;
                _calendarMonth = DateTime(
                  _displayValue.year,
                  _displayValue.month,
                  1,
                );
                _yearPageStart = _alignedYearPage(_displayValue.year);
                _syncTextFromActive();
              }),
              options: [
                ConnectedButtonOption<bool>(
                  value: false,
                  label: Text(
                    '开始 · ${_unrestricted ? '不限' : (_start == null ? '不限开始' : PtiloDateRangeResult.formatCompact(_start!, includeTime: widget.includeTime))}',
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                  ),
                ),
                ConnectedButtonOption<bool>(
                  value: true,
                  label: Text(
                    '结束 · ${_unrestricted ? '不限' : (_end == null ? '至今' : PtiloDateRangeResult.formatCompact(_end!, includeTime: widget.includeTime))}',
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                  ),
                ),
              ],
            ),
            const SizedBox(height: 12),
            if (_unrestricted)
              Container(
                padding: const EdgeInsets.all(14),
                decoration: BoxDecoration(
                  color: scheme.secondaryContainer.withValues(alpha: 0.55),
                  borderRadius: BorderRadius.circular(18),
                ),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      '已选择「不限时间」',
                      style: tt.titleSmall?.copyWith(
                        color: scheme.onSecondaryContainer,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    const SizedBox(height: 4),
                    Text(
                      '将不受投稿日期窗口限制，直接按最新顺序处理；点击上方任意快捷区间或「开始 / 结束」即可随时切换为自定义时间范围。',
                      style: tt.bodySmall?.copyWith(
                        color: scheme.onSecondaryContainer.withValues(
                          alpha: 0.85,
                        ),
                      ),
                    ),
                  ],
                ),
              )
            else ...[
              // Persistent top granularity switcher
              ConnectedButtonGroup.singleSelect<_Granularity>(
                size: ConnectedButtonSize.xs,
                selected: _granularity,
                onChanged: (g) => setState(() => _granularity = g),
                options: [
                  for (final g in tabs)
                    ConnectedButtonOption<_Granularity>(
                      value: g,
                      label: Text(switch (g) {
                        _Granularity.year => '${display.year}年',
                        _Granularity.month => '${display.month}月',
                        _Granularity.day => '${display.day}日',
                        _Granularity.hour =>
                          '${display.hour.toString().padLeft(2, '0')}时',
                        _Granularity.minute =>
                          '${display.minute.toString().padLeft(2, '0')}分',
                      }),
                    ),
                ],
              ),
              const SizedBox(height: 10),
              // Direct keyboard input
              TextField(
                controller: _textCtrl,
                onChanged: (raw) {
                  if (raw.trim().isEmpty) {
                    setState(() {
                      _textInvalid = false;
                      if (_editingEnd) {
                        _end = null;
                      } else {
                        _start = null;
                      }
                    });
                    return;
                  }
                  final parsed = _parseFlexible(raw);
                  setState(() {
                    if (parsed != null) {
                      _textInvalid = false;
                      if (_editingEnd) {
                        _end = parsed;
                      } else {
                        _start = parsed;
                      }
                      _calendarMonth = DateTime(parsed.year, parsed.month, 1);
                      _yearPageStart = _alignedYearPage(parsed.year);
                    } else {
                      _textInvalid = true;
                    }
                  });
                },
                decoration: InputDecoration(
                  isDense: true,
                  labelText: widget.includeTime
                      ? '直接输入（YYYY-MM-DD HH:mm 或留空不限）'
                      : '直接输入（YYYY-MM-DD 或留空不限）',
                  errorText: _textInvalid ? '日期格式无效' : null,
                  suffixIcon: _textCtrl.text.isEmpty
                      ? null
                      : IconButton(
                          icon: const GlyphIcon(AppGlyphs.close, size: 16),
                          onPressed: () => _updateActive(null),
                        ),
                  border: OutlineInputBorder(
                    borderRadius: BorderRadius.circular(999),
                  ),
                ),
              ),
              const SizedBox(height: 10),
              // Active visual grid
              Container(
                padding: const EdgeInsets.all(12),
                decoration: BoxDecoration(
                  color: scheme.surfaceContainer,
                  borderRadius: BorderRadius.circular(18),
                ),
                child: AnimatedSwitcher(
                  duration: const Duration(milliseconds: 160),
                  child: switch (_granularity) {
                    _Granularity.year => _buildYearGrid(context, display),
                    _Granularity.month => _buildMonthGrid(context, display),
                    _Granularity.day => _buildDayCalendar(context, display),
                    _Granularity.hour => _buildHourGrid(context, display),
                    _Granularity.minute => _buildMinuteGrid(context, display),
                  },
                ),
              ),
              if (!_rangeValid) ...[
                const SizedBox(height: 6),
                Text(
                  '开始时间不能晚于结束时间',
                  style: tt.labelSmall?.copyWith(color: scheme.error),
                ),
              ],
            ],
            const SizedBox(height: 14),
            Row(
              children: [
                if (!_unrestricted && (_start != null || _end != null))
                  TextButton(
                    onPressed: () => setState(() {
                      _start = null;
                      _end = null;
                      _syncTextFromActive();
                    }),
                    child: const Text('清空区间'),
                  ),
                const Spacer(),
                OutlinedButton(
                  onPressed: () => Navigator.of(context).pop(),
                  child: const Text('取消'),
                ),
                const SizedBox(width: 8),
                FilledButton(
                  key: const ValueKey('ptilo_datetime_range_confirm_btn'),
                  onPressed: _rangeValid && !_textInvalid
                      ? () => Navigator.of(context).pop(
                          PtiloDateRangeResult(
                            unrestricted:
                                _unrestricted ||
                                (_start == null && _end == null),
                            start: _unrestricted ? null : _start,
                            end: _unrestricted ? null : _end,
                          ),
                        )
                      : null,
                  child: Text(widget.confirmLabel),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildYearGrid(BuildContext context, DateTime display) {
    final years = [
      for (
        var y = _yearPageStart;
        y < _yearPageStart + 12 && y <= _maxYear;
        y++
      )
        y,
    ];
    return Column(
      key: const ValueKey('dt_year_grid'),
      children: [
        Row(
          children: [
            FilledButton.tonal(
              onPressed: _yearPageStart > _minYear
                  ? () => setState(
                      () => _yearPageStart = (_yearPageStart - 12).clamp(
                        _minYear,
                        _maxYear,
                      ),
                    )
                  : null,
              style: FilledButton.styleFrom(
                visualDensity: VisualDensity.compact,
                padding: const EdgeInsets.symmetric(horizontal: 10),
              ),
              child: const Text('« -12年'),
            ),
            const Spacer(),
            Text(
              '${years.first} – ${years.last}',
              style: Theme.of(context).textTheme.labelLarge,
            ),
            const Spacer(),
            TextButton(
              onPressed: () => _updateActive(
                _withDate(display, _today.year, display.month, display.day),
              ),
              child: const Text('今年'),
            ),
            FilledButton.tonal(
              onPressed: _yearPageStart + 12 <= _maxYear
                  ? () => setState(() => _yearPageStart += 12)
                  : null,
              style: FilledButton.styleFrom(
                visualDensity: VisualDensity.compact,
                padding: const EdgeInsets.symmetric(horizontal: 10),
              ),
              child: const Text('+12年 »'),
            ),
          ],
        ),
        const SizedBox(height: 8),
        GridView.count(
          shrinkWrap: true,
          physics: const NeverScrollableScrollPhysics(),
          crossAxisCount: 4,
          mainAxisSpacing: 6,
          crossAxisSpacing: 6,
          childAspectRatio: 2.3,
          children: [
            for (final y in years)
              _GridCellPill(
                label: '$y',
                selected: y == display.year && _activeValue != null,
                isToday: y == _today.year,
                onTap: () => _updateActive(
                  _withDate(display, y, display.month, display.day),
                ),
              ),
          ],
        ),
      ],
    );
  }

  Widget _buildMonthGrid(BuildContext context, DateTime display) {
    return Column(
      key: const ValueKey('dt_month_grid'),
      children: [
        Row(
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            FilledButton.tonal(
              onPressed: display.year > _minYear
                  ? () => _updateActive(
                      _withDate(
                        display,
                        display.year - 1,
                        display.month,
                        display.day,
                      ),
                    )
                  : null,
              style: FilledButton.styleFrom(
                visualDensity: VisualDensity.compact,
                padding: const EdgeInsets.symmetric(horizontal: 10),
              ),
              child: Text('‹ ${display.year - 1}'),
            ),
            Text(
              '${display.year}年',
              style: Theme.of(
                context,
              ).textTheme.titleSmall?.copyWith(fontWeight: FontWeight.w700),
            ),
            FilledButton.tonal(
              onPressed: display.year < _maxYear
                  ? () => _updateActive(
                      _withDate(
                        display,
                        display.year + 1,
                        display.month,
                        display.day,
                      ),
                    )
                  : null,
              style: FilledButton.styleFrom(
                visualDensity: VisualDensity.compact,
                padding: const EdgeInsets.symmetric(horizontal: 10),
              ),
              child: Text('${display.year + 1} ›'),
            ),
          ],
        ),
        const SizedBox(height: 8),
        GridView.count(
          shrinkWrap: true,
          physics: const NeverScrollableScrollPhysics(),
          crossAxisCount: 4,
          mainAxisSpacing: 6,
          crossAxisSpacing: 6,
          childAspectRatio: 2.3,
          children: [
            for (var m = 1; m <= 12; m++)
              _GridCellPill(
                label: '$m月',
                selected: m == display.month && _activeValue != null,
                isToday: display.year == _today.year && m == _today.month,
                onTap: () => _updateActive(
                  _withDate(display, display.year, m, display.day),
                ),
              ),
          ],
        ),
      ],
    );
  }

  Widget _buildDayCalendar(BuildContext context, DateTime display) {
    final scheme = Theme.of(context).colorScheme;
    final tt = Theme.of(context).textTheme;
    final y = _calendarMonth.year;
    final m = _calendarMonth.month;
    final daysInMonth = DateUtils.getDaysInMonth(y, m);
    final leadingBlanks = DateTime(y, m, 1).weekday - 1; // Monday = 1
    final totalCells = ((leadingBlanks + daysInMonth + 6) ~/ 7) * 7;
    final rangeStart = _start == null ? null : _dateOnly(_start!);
    final rangeEnd = _end == null ? null : _dateOnly(_end!);
    final selectedDate = _activeValue == null ? null : _dateOnly(_activeValue!);

    return Column(
      key: const ValueKey('dt_day_grid'),
      children: [
        Row(
          children: [
            FilledButton.tonal(
              onPressed: (y > _minYear || m > 1)
                  ? () => setState(() => _calendarMonth = DateTime(y, m - 1, 1))
                  : null,
              style: FilledButton.styleFrom(
                visualDensity: VisualDensity.compact,
                padding: const EdgeInsets.symmetric(horizontal: 10),
              ),
              child: const Text('‹ 上月'),
            ),
            const Spacer(),
            Text(
              '$y年 $m月',
              style: tt.titleSmall?.copyWith(fontWeight: FontWeight.w700),
            ),
            const Spacer(),
            TextButton(
              onPressed: () {
                _updateActive(
                  _withDate(display, _today.year, _today.month, _today.day),
                );
              },
              child: const Text('今天'),
            ),
            FilledButton.tonal(
              onPressed: (y < _maxYear || m < 12)
                  ? () => setState(() => _calendarMonth = DateTime(y, m + 1, 1))
                  : null,
              style: FilledButton.styleFrom(
                visualDensity: VisualDensity.compact,
                padding: const EdgeInsets.symmetric(horizontal: 10),
              ),
              child: const Text('下月 ›'),
            ),
          ],
        ),
        const SizedBox(height: 6),
        Row(
          children: [
            for (final dow in const ['一', '二', '三', '四', '五', '六', '日'])
              Expanded(
                child: Text(
                  dow,
                  textAlign: TextAlign.center,
                  style: tt.labelSmall?.copyWith(
                    color: scheme.onSurfaceVariant,
                  ),
                ),
              ),
          ],
        ),
        const SizedBox(height: 4),
        GridView.builder(
          shrinkWrap: true,
          physics: const NeverScrollableScrollPhysics(),
          gridDelegate: const SliverGridDelegateWithFixedCrossAxisCount(
            crossAxisCount: 7,
            childAspectRatio: 1.15,
            mainAxisSpacing: 2,
            crossAxisSpacing: 2,
          ),
          itemCount: totalCells,
          itemBuilder: (context, idx) {
            final dayNum = idx - leadingBlanks + 1;
            if (dayNum < 1 || dayNum > daysInMonth) {
              return const SizedBox.shrink();
            }
            final cellDate = DateTime(y, m, dayNum);
            final isSelected = selectedDate == cellDate;
            final isToday = _today == cellDate;
            final isEndpoint = cellDate == rangeStart || cellDate == rangeEnd;
            final isInRange =
                rangeStart != null &&
                rangeEnd != null &&
                cellDate.isAfter(rangeStart) &&
                cellDate.isBefore(rangeEnd);
            final bg = isSelected
                ? scheme.primary
                : isEndpoint
                ? scheme.secondaryContainer
                : isInRange
                ? scheme.primaryContainer.withValues(alpha: 0.55)
                : Colors.transparent;
            final fg = isSelected
                ? scheme.onPrimary
                : isEndpoint
                ? scheme.onSecondaryContainer
                : isInRange
                ? scheme.onPrimaryContainer
                : scheme.onSurface;
            final radius = isInRange ? 8.0 : 999.0;
            return Material(
              color: bg,
              borderRadius: BorderRadius.circular(radius),
              clipBehavior: Clip.antiAlias,
              child: InkWell(
                onTap: () => _updateActive(
                  DateTime(y, m, dayNum, display.hour, display.minute),
                ),
                child: Container(
                  decoration: isToday && !isSelected
                      ? BoxDecoration(
                          borderRadius: BorderRadius.circular(radius),
                          border: Border.all(
                            color: scheme.primary,
                            width: 1.2,
                          ),
                        )
                      : null,
                  alignment: Alignment.center,
                  child: Text(
                    '$dayNum',
                    style: tt.labelMedium?.copyWith(
                      color: fg,
                      fontWeight: isSelected || isToday
                          ? FontWeight.w700
                          : FontWeight.w500,
                    ),
                  ),
                ),
              ),
            );
          },
        ),
      ],
    );
  }

  Widget _buildHourGrid(BuildContext context, DateTime display) {
    return Column(
      key: const ValueKey('dt_hour_grid'),
      children: [
        Row(
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            Text(
              '选择小时（24 小时制）',
              style: Theme.of(context).textTheme.labelMedium?.copyWith(
                color: Theme.of(context).colorScheme.onSurfaceVariant,
              ),
            ),
            Row(
              children: [
                for (final (label, h, m) in const [
                  ('00:00', 0, 0),
                  ('12:00', 12, 0),
                  ('23:59', 23, 59),
                ]) ...[
                  _QuickPill(
                    label: label,
                    selected: false,
                    onTap: () => _updateActive(
                      DateTime(display.year, display.month, display.day, h, m),
                    ),
                  ),
                  const SizedBox(width: 4),
                ],
              ],
            ),
          ],
        ),
        const SizedBox(height: 8),
        GridView.count(
          shrinkWrap: true,
          physics: const NeverScrollableScrollPhysics(),
          crossAxisCount: 6,
          mainAxisSpacing: 6,
          crossAxisSpacing: 6,
          childAspectRatio: 1.8,
          children: [
            for (var h = 0; h < 24; h++)
              _GridCellPill(
                label: h.toString().padLeft(2, '0'),
                selected: h == display.hour,
                isToday: false,
                onTap: () => _updateActive(
                  DateTime(
                    display.year,
                    display.month,
                    display.day,
                    h,
                    display.minute,
                  ),
                ),
              ),
          ],
        ),
      ],
    );
  }

  Widget _buildMinuteGrid(BuildContext context, DateTime display) {
    final minutes = [for (var m = 0; m < 60; m += _minuteStep) m];
    final cols = _minuteStep == 1
        ? 6
        : _minuteStep == 10
        ? 3
        : 4;
    return Column(
      key: const ValueKey('dt_minute_grid'),
      children: [
        Row(
          mainAxisAlignment: MainAxisAlignment.spaceBetween,
          children: [
            Text(
              '分钟步长',
              style: Theme.of(context).textTheme.labelMedium?.copyWith(
                color: Theme.of(context).colorScheme.onSurfaceVariant,
              ),
            ),
            Row(
              children: [
                for (final step in const [1, 5, 10, 15]) ...[
                  _QuickPill(
                    label: '$step分',
                    selected: _minuteStep == step,
                    onTap: () => setState(() => _minuteStep = step),
                  ),
                  const SizedBox(width: 4),
                ],
              ],
            ),
          ],
        ),
        const SizedBox(height: 8),
        ConstrainedBox(
          constraints: const BoxConstraints(maxHeight: 180),
          child: GridView.count(
            shrinkWrap: true,
            crossAxisCount: cols,
            mainAxisSpacing: 6,
            crossAxisSpacing: 6,
            childAspectRatio: 2.2,
            children: [
              for (final m in minutes)
                _GridCellPill(
                  label: m.toString().padLeft(2, '0'),
                  selected: m == display.minute,
                  isToday: false,
                  onTap: () => _updateActive(
                    DateTime(
                      display.year,
                      display.month,
                      display.day,
                      display.hour,
                      m,
                    ),
                  ),
                ),
            ],
          ),
        ),
      ],
    );
  }
}

class _GridCellPill extends StatelessWidget {
  const _GridCellPill({
    required this.label,
    required this.selected,
    required this.isToday,
    required this.onTap,
  });

  final String label;
  final bool selected;
  final bool isToday;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final radius = selected ? 999.0 : 12.0;
    return Material(
      color: selected ? scheme.primary : scheme.surfaceContainerHigh,
      borderRadius: BorderRadius.circular(radius),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Container(
          decoration: isToday && !selected
              ? BoxDecoration(
                  borderRadius: BorderRadius.circular(radius),
                  border: Border.all(
                    color: scheme.primary.withValues(alpha: 0.7),
                  ),
                )
              : null,
          alignment: Alignment.center,
          child: Text(
            label,
            style: Theme.of(context).textTheme.labelMedium?.copyWith(
              color: selected ? scheme.onPrimary : scheme.onSurface,
              fontWeight: selected ? FontWeight.w700 : FontWeight.w500,
            ),
          ),
        ),
      ),
    );
  }
}

class _QuickPill extends StatelessWidget {
  const _QuickPill({
    required this.label,
    required this.selected,
    this.emphasized = false,
    required this.onTap,
  });

  final String label;
  final bool selected;
  final bool emphasized;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final scheme = Theme.of(context).colorScheme;
    final bg = selected && emphasized
        ? scheme.primary
        : selected
        ? scheme.primaryContainer
        : scheme.surfaceContainerHigh;
    final fg = selected && emphasized
        ? scheme.onPrimary
        : selected
        ? scheme.onPrimaryContainer
        : scheme.onSurfaceVariant;
    return Material(
      color: bg,
      borderRadius: BorderRadius.circular(999),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onTap,
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
          child: Text(
            label,
            style: Theme.of(context).textTheme.labelSmall?.copyWith(
              color: fg,
              fontWeight: selected ? FontWeight.w700 : FontWeight.w500,
            ),
          ),
        ),
      ),
    );
  }
}
