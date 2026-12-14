part of 'ptilo_telegram_page.dart';

String _author(BuildContext context, _Data item) {
  final s = context.t.ptilo;
  final name = item['senderName'];
  if (name is String && name.isNotEmpty) return name;
  final id = item['senderId'];
  return id is int ? s.sender(id: id) : s.senderUnknown;
}

String _timestamp(BuildContext context, _Data item) {
  final time = DateTime.fromMillisecondsSinceEpoch(item['sentAtMs'] as int);
  final locale = MaterialLocalizations.of(context);
  return '${locale.formatShortDate(time)} · ${locale.formatTimeOfDay(TimeOfDay.fromDateTime(time))}';
}

// The owner is the thread/search page, never a recycled list item.
mixin _WorkOpener<T extends StatefulWidget> on State<T> {
  DialogRoute<String>? _route;

  Future<void> openWork(
    _Data item,
    PtiloCoreClient client,
    VoidCallback expired,
    ValueChanged<String> searchTag,
  ) async {
    if (_route != null) return;
    final route = DialogRoute<String>(
      context: context,
      builder: (context) => _WorkDetail(
        item: item,
        client: client,
        expired: () {
          if (mounted) expired();
        },
      ),
    );
    _route = route;
    final tag = await Navigator.of(context).push(route);
    _route = null;
    if (mounted && tag != null) searchTag(tag);
  }

  @override
  void dispose() {
    final route = _route;
    if (route != null) {
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (route.isActive) route.navigator?.removeRoute(route);
      });
    }
    super.dispose();
  }
}

class _WorkDetail extends StatefulWidget {
  const _WorkDetail({
    required this.item,
    required this.client,
    required this.expired,
  });
  final _Data item;
  final PtiloCoreClient client;
  final VoidCallback expired;
  @override
  State<_WorkDetail> createState() => _WorkDetailState();
}

class _WorkDetailState extends State<_WorkDetail> {
  _Data get item => widget.item;
  // Older hosts can still display the original photo payload during upgrades.
  late final detail = item['work'] is _Data
      ? PtiloIllustDetail.fromJson(item['work'] as _Data)
      : null;
  final _mediaKey = GlobalKey();
  bool _fullscreen = false;

  Widget _metadata(BuildContext context) {
    final gap = context.gap;
    final s = context.t.ptilo;
    final theme = Theme.of(context);
    final summary = detail?.summary;
    final name = summary?.authorName ?? '';
    final caption = detail?.caption ?? item['text'] as String? ?? '';
    final source = item['forwardedFromName'] ?? item['forwardedFromId'];
    final tags = summary?.tags ?? const <String>[];
    final dimensions =
        summary != null && summary.width > 0 && summary.height > 0
        ? '${summary.width} × ${summary.height}'
        : null;
    return Padding(
      padding: EdgeInsets.all(gap),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        spacing: gap,
        children: [
          DetailBentoSurface(
            variant: DetailBentoVariant.hero,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              spacing: gap,
              children: [
                Row(
                  children: [
                    Icon(
                      Icons.account_circle_outlined,
                      color: theme.colorScheme.primary,
                    ),
                    SizedBox(width: gap),
                    Expanded(
                      child: SelectableText(
                        name.isEmpty ? _author(context, item) : name,
                        style: theme.textTheme.titleMedium,
                      ),
                    ),
                  ],
                ),
                Text(
                  _timestamp(context, item),
                  style: theme.textTheme.bodySmall,
                ),
                if (source != null)
                  SelectableText(
                    s.forwarded(source: source),
                    style: theme.textTheme.bodyMedium,
                  ),
                Wrap(
                  spacing: gap,
                  runSpacing: gap / 2,
                  children: [
                    DetailMiniPill(label: s.messageNumber(id: item['id']!)),
                    if (dimensions != null) DetailMiniPill(label: dimensions),
                    if (item['views'] case final int count)
                      DetailMiniPill(
                        label: '$count',
                        leadingIcon: Icons.visibility_outlined,
                      ),
                    if (item['replyToId'] case final int reply)
                      DetailMiniPill(label: s.reply(id: reply)),
                  ],
                ),
              ],
            ),
          ),
          if (caption.isNotEmpty)
            DetailBentoSurface(
              child: SelectableText(caption, style: theme.textTheme.bodyLarge),
            ),
          if (tags.isNotEmpty)
            DetailBentoSurface(
              variant: DetailBentoVariant.tags,
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                spacing: gap,
                children: [
                  DetailBentoSectionHeader(
                    title: s.tags,
                    countText: '${tags.length}',
                  ),
                  Wrap(
                    spacing: gap / 2,
                    runSpacing: gap / 2,
                    children: [
                      for (final tag in tags)
                        ActionChip(
                          label: Text('#$tag', overflow: TextOverflow.ellipsis),
                          onPressed: () => Navigator.of(context).pop(tag),
                        ),
                    ],
                  ),
                ],
              ),
            ),
        ],
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final s = context.t.ptilo;
    final video = item['video'];
    final image = item['image'];
    final media = video ?? image;
    final title = detail?.summary.title ?? '';
    final main = media is _Data
        ? KeyedSubtree(
            key: _mediaKey,
            child: video is _Data
                ? _MessageVideo(
                    item: item,
                    client: widget.client,
                    expired: widget.expired,
                    fullscreen: _fullscreen,
                    toggle: () => setState(() => _fullscreen = !_fullscreen),
                  )
                : _MessageImage(
                    client: widget.client,
                    chatId: item['chatId'] as int,
                    messageId: item['id'] as int,
                    image: media,
                    expired: widget.expired,
                    full: true,
                  ),
          )
        : null;
    return Dialog.fullscreen(
      child: Scaffold(
        appBar: AppBar(
          leading: const CloseButton(),
          title: Text(
            title.isEmpty
                ? (video is _Data
                      ? s.video
                      : image is _Data
                      ? s.photo
                      : s.details)
                : title,
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
          ),
          actions: [
            if (main != null)
              IconButton(
                onPressed: () => setState(() => _fullscreen = !_fullscreen),
                tooltip: _fullscreen ? s.exitFullscreen : s.fullscreen,
                icon: Icon(
                  _fullscreen ? Icons.fullscreen_exit : Icons.fullscreen,
                ),
              ),
          ],
        ),
        body: SafeArea(
          child: LayoutBuilder(
            builder: (context, box) {
              if (main == null || media is! _Data) {
                return Align(
                  alignment: Alignment.topCenter,
                  child: SingleChildScrollView(
                    child: ConstrainedBox(
                      constraints: const BoxConstraints(maxWidth: 680),
                      child: _metadata(context),
                    ),
                  ),
                );
              }
              if (_fullscreen) return SizedBox.expand(child: main);
              final w = media['width'] as int? ?? 0;
              final h = media['height'] as int? ?? 0;
              final ratio = w > 0 && h > 0 ? w / h : 16 / 9;
              final plan = computeDetailResponsivePlan(
                availableWidthDp: box.maxWidth,
                availableHeightDp: box.maxHeight,
                imageAspectRatio: ratio,
                isPhone: box.maxWidth < 640,
                isMultiPage: false,
              );
              if (box.maxWidth >= 820 ||
                  plan.mode == DetailResponsiveMode.splitHorizontal) {
                return PtiloDockedDetailRow(
                  placement: PtiloDetailPlacement.dockedRight,
                  sidebarWidth: plan.sideMetaWidthDp,
                  background: main,
                  detail: SingleChildScrollView(child: _metadata(context)),
                );
              }
              return SingleChildScrollView(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    SizedBox(
                      height: (box.maxWidth / ratio).clamp(
                        180.0,
                        plan.stackedMediaMaxHeightDp,
                      ),
                      child: main,
                    ),
                    _metadata(context),
                  ],
                ),
              );
            },
          ),
        ),
      ),
    );
  }
}
