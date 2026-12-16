import 'package:flutter/material.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:ptilo_flutter/features/settings/ptilo_pawchive_account_service.dart'
    show PawchiveAccountError;
import 'package:venire_design_system/venire_design_system.dart';

import '../../core/ptilo_async_image.dart';
import '../../i18n/strings.g.dart';
import '../../core/ptilo_workspace_models.dart';
import '../library/ptilo_bookmark_row.dart';
import '../settings/ptilo_pawchive_account_controller.dart';
import '../settings/ptilo_pawchive_account_dialog.dart';
import '../settings/ptilo_pawchive_strings.dart';

class PtiloPawchiveFavoriteWorksSliver extends StatefulWidget {
  const PtiloPawchiveFavoriteWorksSliver({
    super.key,
    required this.client,
    required this.account,
    required this.onOpenWork,
  });

  final PtiloCoreClient client;
  final PtiloPawchiveAccountController account;
  final void Function(BuildContext, PtiloArtworkItem) onOpenWork;

  @override
  State<PtiloPawchiveFavoriteWorksSliver> createState() =>
      _PtiloPawchiveFavoriteWorksSliverState();
}

class _PtiloPawchiveFavoriteWorksSliverState
    extends State<PtiloPawchiveFavoriteWorksSliver> {
  late Future<List<Map<String, Object?>>> _works;
  late int _revision;
  String? _importFeedback;
  bool _importing = false;
  bool _accountDialogOpen = false;

  @override
  void initState() {
    super.initState();
    _revision = widget.account.workImportRevision;
    _works = _load();
    widget.account.addListener(_onAccountChanged);
  }

  @override
  void dispose() {
    widget.account.removeListener(_onAccountChanged);
    super.dispose();
  }

  void _onAccountChanged() {
    final revision = widget.account.workImportRevision;
    if (revision == _revision) return;
    _revision = revision;
    _refresh();
  }

  void _refresh() {
    final next = _load();
    setState(() {
      _works = next;
    });
  }

  Future<List<Map<String, Object?>>> _load() async {
    const source = 'pawchive';
    final result = await widget.client.listLocalSourceBookmarks(
      sourceId: source,
    );
    final items = result['items'];
    if (items is! List) throw const FormatException('Missing bookmark list');
    return [
      for (final item in items.whereType<Map>())
        if (item['sourceId'] == source) Map<String, Object?>.from(item),
    ];
  }

  Future<void> _importWorks() async {
    final account = widget.account;
    if (_importing || account.busy) return;
    setState(() {
      _importing = true;
      _importFeedback = null;
    });
    try {
      final revision = account.workImportRevision;
      var imported = await account.importWorkFavorites();
      if (!mounted) return;
      if (!imported &&
          account.lastError == PawchiveAccountError.sessionExpired) {
        setState(() => _accountDialogOpen = true);
        await showPtiloPawchiveAccountDialog(
          context,
          settingsStore: account.settingsStore,
          controller: account,
        );
        if (!mounted) return;
        setState(() => _accountDialogOpen = false);
        imported = account.workImportRevision != revision;
        if (!imported && account.loggedIn) {
          imported = await account.importWorkFavorites();
          if (!mounted) return;
        }
      }
      final error = account.lastError;
      final result = account.lastWorkImport;
      _importFeedback = imported && result != null
          ? context.pawchiveWorkImportMessage(result)
          : error != null
          ? context.pawchiveAccountErrorMessage(error)
          : account.localFailure
          ? context.t.ptilo.failed
          : null;
    } finally {
      if (mounted) setState(() => _importing = false);
    }
  }

  Widget _importActions({required bool hasWorks}) => SliverToBoxAdapter(
    child: Padding(
      padding: const EdgeInsets.fromLTRB(12, 0, 12, 8),
      child: ListenableBuilder(
        listenable: widget.account,
        builder: (context, _) {
          final strings = context.pawchiveStrings;
          return Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              FilledButton.tonalIcon(
                key: const ValueKey('ptilo_favorite_works_import_sync'),
                icon: GlyphIcon(hasWorks ? AppGlyphs.sync : AppGlyphs.download),
                label: Text(hasWorks ? strings.syncWorks : strings.importWorks),
                onPressed: _importing || widget.account.busy
                    ? null
                    : _importWorks,
              ),
              if (_importing && !_accountDialogOpen) ...[
                const SizedBox(height: 8),
                const M3EProgressIndicator.linear(),
              ],
              if (_importFeedback case final feedback?)
                Semantics(liveRegion: true, child: Text(feedback)),
            ],
          );
        },
      ),
    ),
  );

  @override
  Widget build(BuildContext context) =>
      FutureBuilder<List<Map<String, Object?>>>(
        future: _works,
        builder: (context, snapshot) => SliverMainAxisGroup(
          slivers: [
            _importActions(hasWorks: snapshot.data?.isNotEmpty ?? false),
            _buildResults(context, snapshot),
          ],
        ),
      );

  Widget _buildResults(
    BuildContext context,
    AsyncSnapshot<List<Map<String, Object?>>> snapshot,
  ) {
    final strings = context.pawchiveStrings;
    if (snapshot.connectionState != ConnectionState.done) {
      return const SliverToBoxAdapter(
        child: Padding(
          padding: EdgeInsets.symmetric(horizontal: 12),
          child: M3EProgressIndicator.linear(),
        ),
      );
    }
    final works = snapshot.data;
    if (works == null || works.isEmpty) {
      return SliverToBoxAdapter(
        child: VenireEmptyState(
          compact: true,
          icon: Icons.bookmark_border,
          title: snapshot.hasError
              ? strings.favoriteWorksLoadFailed
              : strings.noSavedWorks,
          action: snapshot.hasError
              ? TextButton(
                  onPressed: _refresh,
                  child: Text(context.t.ptilo.retry),
                )
              : null,
        ),
      );
    }
    return SliverPadding(
      padding: const EdgeInsets.symmetric(horizontal: 12),
      sliver: SliverList.builder(
        itemCount: works.length,
        itemBuilder: (context, index) {
          final row = works[index];
          final work = ptiloBookmarkRowToArtwork(
            row,
            Theme.of(context).colorScheme,
          );
          return ListTile(
            key: ValueKey(
              row['canonicalKey'] as String? ?? '${work.sourceId}:${work.id}',
            ),
            leading: SizedBox.square(
              dimension: 48,
              child: PtiloAsyncImage(
                url: work.previewUrl,
                headers: work.mediaHeaders,
                client: widget.client,
                isThumbnail: true,
              ),
            ),
            title: Text(
              work.title,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
            ),
            subtitle: Text(
              work.artistName,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
            ),
            trailing: const GlyphIcon(AppGlyphs.chevronForward),
            onTap: () => widget.onOpenWork(context, work),
          );
        },
      ),
    );
  }
}
