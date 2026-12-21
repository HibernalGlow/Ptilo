part of 'ptilo_site_tag_panel.dart';

class _TagSyncDialog extends StatefulWidget {
  const _TagSyncDialog(this.c, this.source, this.muted, this.tags);
  final PtiloWorkspaceController c;
  final String source;
  final bool muted;
  final List<String> tags;
  @override
  State<_TagSyncDialog> createState() => _SyncState();
}

class _SyncState extends State<_TagSyncDialog> {
  late final sites = widget.c.tagSites..remove(widget.source);
  late String target = widget.source == 'pixiv' && sites.containsKey('danbooru')
      ? 'danbooru'
      : sites.keys.first;
  final choices = <String, List<String>>{};
  final mapped = <String, String>{};
  final selected = <String>{};
  final saved = <String>{};
  bool busy = false;
  String? status;
  bool get canTranslate {
    final other = target == 'pixiv' ? widget.source : target;
    if (target != 'pixiv' && widget.source != 'pixiv') return false;
    if (other == kPtiloBooruSharedTagSource) return true;
    return const {
      'danbooru',
      'gelbooru',
      'moebooru',
      'e621',
      'sankaku',
      'szurubooru',
    }.contains(ptiloResolveRustEngineForSource(other));
  }
  Map<String, String> get plan => {
    for (final key in selected)
      if (mapped[key] != null) key: mapped[key]!,
  };

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) load();
    });
  }

  Future<void> run(Future<void> Function() job, {bool remote = false}) async {
    if (busy) return;
    setState(() {
      busy = true;
      status = null;
    });
    try {
      await job();
    } catch (_) {
      if (mounted) {
        status = remote
            ? siteStrings(context).tagError
            : siteStrings(context).tagFailed;
      }
    } finally {
      if (mounted) setState(() => busy = false);
    }
  }

  Future<void> load({String? lookup}) => run(() async {
    if (lookup == null) {
      choices.clear();
      mapped.clear();
      selected.clear();
      saved.clear();
    }
    final tags = lookup == null ? widget.tags : [lookup];
    final results = canTranslate
        ? await widget.c.tagCandidates(
            widget.source,
            target,
            tags,
            wiki: lookup != null,
          )
        : {
            for (final tag in tags) tag: [tag],
          };
    for (final tag in tags) {
      final options = results[tag] ?? [];
      choices[tag] = options;
      if (options.length == 1) {
        mapped[tag] = options.single;
        selected.add(tag);
      } else {
        mapped.remove(tag);
        selected.remove(tag);
      }
    }
    if (lookup != null && mounted) await edit(lookup);
  });

  Future<void> edit(String tag) async {
    final s = siteStrings(context);
    String value = mapped[tag] ?? '';
    final result = await showDialog<String>(
      context: context,
      builder: (ctx) => AlertDialog(
        title: Text(tag),
        scrollable: true,
        content: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            for (final option in choices[tag] ?? const <String>[])
              ListTile(
                title: Text(option),
                onTap: () => Navigator.pop(ctx, option),
              ),
            TextFormField(
              initialValue: value,
              onChanged: (v) => value = v,
              decoration: InputDecoration(labelText: s.tagMatch),
            ),
          ],
        ),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(ctx, value.trim()),
            child: Text(MaterialLocalizations.of(ctx).okButtonLabel),
          ),
        ],
      ),
    );
    if (!mounted || result == null || result.isEmpty) return;
    setState(() {
      mapped[tag] = result;
      selected.add(tag);
      status = null;
    });
  }

  Future<void> confirmAccount(String login) async {
    final s = siteStrings(context);
    final pending = plan.values.toSet().difference(saved);
    final ok = await showDialog<bool>(
      context: context,
      builder: (ctx) => AlertDialog(
        scrollable: true,
        title: Text(s.tagRemote),
        content: Text('@$login\n\n${pending.join('\n')}'),
        actions: [
          TextButton(
            onPressed: () => Navigator.pop(ctx, false),
            child: Text(MaterialLocalizations.of(ctx).cancelButtonLabel),
          ),
          FilledButton(
            onPressed: () => Navigator.pop(ctx, true),
            child: Text(MaterialLocalizations.of(ctx).okButtonLabel),
          ),
        ],
      ),
    );
    if (!mounted || ok != true) return;
    await run(() async {
      for (final tag in pending) {
        if (!mounted) return;
        await widget.c.saveDanbooruTag(tag, login);
        saved.add(tag);
        if (mounted) setState(() {});
      }
      status = s.tagSaved;
    }, remote: true);
  }

  @override
  Widget build(BuildContext context) {
    final s = siteStrings(context);
    final existing = widget.c.tagsForSite(target, muted: widget.muted);
    final account = widget.c.sourceRegistry.credentialsFor('danbooru');
    final ready =
        account.username.isNotEmpty &&
        account.apiKey.isNotEmpty &&
        account.customBaseUrl.trim().isEmpty;
    return PopScope(
      canPop: !busy,
      child: AlertDialog(
        insetPadding: const EdgeInsets.symmetric(horizontal: 12, vertical: 24),
        title: Text(s.tagSync),
        content: SizedBox(
          width: 490,
          height: MediaQuery.sizeOf(context).height * .60,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Row(
                children: [
                  Flexible(
                    child: Text(
                      widget.c.tagSites[widget.source] ?? widget.source,
                      overflow: TextOverflow.ellipsis,
                    ),
                  ),
                  const Icon(Icons.arrow_forward_rounded),
                  Expanded(
                    flex: 2,
                    child: _siteMenu(
                      context,
                      sites,
                      target,
                      busy
                          ? null
                          : (id) {
                              target = id;
                              load();
                            },
                    ),
                  ),
                ],
              ),
              if (busy) const LinearProgressIndicator(),
              Expanded(
                child: ListView.builder(
                  itemCount: widget.tags.length,
                  itemBuilder: (context, i) {
                    final tag = widget.tags[i];
                    final value = mapped[tag];
                    return Row(
                      children: [
                        Checkbox(
                          value: selected.contains(tag),
                          onChanged: busy || value == null
                              ? null
                              : (on) => setState(() {
                                  if (on == true) {
                                    selected.add(tag);
                                  } else {
                                    selected.remove(tag);
                                  }
                                }),
                        ),
                        Expanded(
                          child: ListTile(
                            contentPadding: EdgeInsets.zero,
                            title: Text(tag),
                            subtitle: Text(
                              [
                                value ?? s.tagNoMatch,
                                if (existing.contains(value)) s.tagSame,
                                if (saved.contains(value)) s.tagSaved,
                              ].join(' · '),
                            ),
                            onTap: busy ? null : () => edit(tag),
                          ),
                        ),
                        if (canTranslate)
                          IconButton(
                            tooltip: s.tagWiki,
                            onPressed: busy ? null : () => load(lookup: tag),
                            icon: const Icon(Icons.translate_rounded),
                          ),
                      ],
                    );
                  },
                ),
              ),
              if (status != null) Text(status!),
              if (!widget.muted) ...[
                if (target == 'danbooru' && ready)
                  TextButton(
                    onPressed:
                        busy || plan.values.toSet().difference(saved).isEmpty
                        ? null
                        : () => confirmAccount(account.username),
                    child: Text('${s.tagRemote} · @${account.username}'),
                  )
                else
                  Row(
                    children: [
                      Expanded(
                        child: Text(
                          target == 'danbooru' ? s.tagLogin : s.tagManual,
                          style: Theme.of(context).textTheme.bodySmall,
                        ),
                      ),
                      IconButton(
                        tooltip: s.tagCopy,
                        onPressed: busy || plan.isEmpty
                            ? null
                            : () => Clipboard.setData(
                                ClipboardData(
                                  text: plan.values.toSet().join('\n'),
                                ),
                              ),
                        icon: const Icon(Icons.copy_rounded),
                      ),
                    ],
                  ),
              ],
            ],
          ),
        ),
        actions: [
          TextButton(
            onPressed: busy ? null : () => Navigator.pop(context),
            child: Text(MaterialLocalizations.of(context).closeButtonLabel),
          ),
          FilledButton(
            key: const ValueKey('tag_merge_local'),
            onPressed: busy || plan.isEmpty
                ? null
                : () => run(() async {
                    await widget.c.mergeSiteTags(
                      widget.source,
                      target,
                      plan,
                      muted: widget.muted,
                    );
                    status = s.tagDone;
                  }),
            child: Text('${s.tagLocal} (${plan.values.toSet().length})'),
          ),
        ],
      ),
    );
  }
}
