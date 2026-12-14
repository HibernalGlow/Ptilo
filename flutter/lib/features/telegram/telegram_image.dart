part of 'ptilo_telegram_page.dart';

class _MessageImage extends StatefulWidget {
  const _MessageImage({
    super.key,
    required this.client,
    required this.chatId,
    required this.messageId,
    required this.image,
    required this.expired,
    this.full = false,
  });

  final PtiloCoreClient client;
  final int chatId;
  final int messageId;
  final _Data image;
  final VoidCallback expired;
  final bool full;

  @override
  State<_MessageImage> createState() => _MessageImageState();
}

class _MessageImageState extends State<_MessageImage> {
  ImageProvider? _provider;
  DialogRoute<void>? _dialog;
  bool _failed = false;
  bool get _hidden => !widget.full && widget.image['spoiler'] == true;

  @override
  void initState() {
    super.initState();
    if (!_hidden) _load();
  }

  @override
  void dispose() {
    _provider?.evict();
    // A parallel request can expire the account while the modal is visible.
    final dialog = _dialog;
    if (dialog != null) {
      WidgetsBinding.instance.addPostFrameCallback((_) {
        if (dialog.isActive) dialog.navigator?.removeRoute(dialog);
      });
    }
    super.dispose();
  }

  Future<void> _load() async {
    try {
      final bytes = await widget.client.telegramMessageImage(
        widget.chatId,
        widget.messageId,
        full: widget.full,
      );
      if (!mounted) return;
      final edge = widget.full ? 3072 : 1024;
      setState(() {
        _provider = ResizeImage(
          MemoryImage(bytes),
          width: edge,
          height: edge,
          policy: ResizeImagePolicy.fit,
        );
      });
    } catch (error) {
      if (!mounted) return;
      if (_code(error) == 'AUTHENTICATION_REQUIRED') {
        widget.expired();
        return;
      }
      setState(() => _failed = true);
    }
  }

  Future<void> _open() async {
    if (_dialog != null) return;
    final image = _MessageImage(
      client: widget.client,
      chatId: widget.chatId,
      messageId: widget.messageId,
      image: widget.image,
      expired: () {
        if (mounted) widget.expired();
      },
      full: true,
    );
    final dialog = DialogRoute<void>(
      context: context,
      builder: (context) => Dialog.fullscreen(
        child: SafeArea(
          child: Stack(
            fit: StackFit.expand,
            children: [
              image,
              const Align(
                alignment: AlignmentDirectional.topEnd,
                child: CloseButton(),
              ),
            ],
          ),
        ),
      ),
    );
    _dialog = dialog;
    await Navigator.of(context).push(dialog);
    _dialog = null;
  }

  Widget _retry() {
    final s = context.t.ptilo;
    return Center(
      child: TextButton.icon(
        onPressed: () {
          _provider?.evict();
          setState(() {
            _provider = null;
            _failed = false;
          });
          _load();
        },
        icon: const Icon(Icons.refresh),
        label: Text('${s.imageError} · ${s.retry}'),
      ),
    );
  }

  Widget _content() {
    final s = context.t.ptilo;
    if (_hidden) {
      return Center(
        child: FilledButton.tonalIcon(
          onPressed: _open,
          icon: const Icon(Icons.visibility_off_outlined),
          label: Text(s.spoiler),
        ),
      );
    }
    if (_failed) return _retry();
    final provider = _provider;
    if (provider == null) {
      return widget.full
          ? const Center(child: CircularProgressIndicator())
          : VenireImageLoadFrame(
              animate: !MediaQuery.disableAnimationsOf(context),
              showCenterIndicator: true,
            );
    }
    return Image(
      image: provider,
      fit: BoxFit.contain,
      semanticLabel: s.photo,
      errorBuilder: (_, _, _) => _retry(),
      frameBuilder: (context, child, frame, _) {
        if (frame == null) {
          return const Center(child: CircularProgressIndicator());
        }
        if (widget.full) return InteractiveViewer(maxScale: 6, child: child);
        return Semantics(
          button: true,
          label: s.openPhoto,
          child: VenireInteractiveSurface(onTap: _open, child: child),
        );
      },
    );
  }

  @override
  Widget build(BuildContext context) {
    if (widget.full) return _content();
    final width = widget.image['width'] as int;
    final height = widget.image['height'] as int;
    return ConstrainedBox(
      constraints: const BoxConstraints(maxWidth: 480, maxHeight: 380),
      child: AspectRatio(
        aspectRatio: (width / height).clamp(0.55, 2.5),
        child: _content(),
      ),
    );
  }
}
