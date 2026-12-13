import 'dart:async';

import 'package:flutter/material.dart';
import 'package:module_prisma/module_prisma.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

import '../../core/ptilo_workspace_models.dart';
import '../../i18n/strings.g.dart';
import '../library/ptilo_pawchive_creators_view.dart';
import '../settings/ptilo_pawchive_account_controller.dart';
import '../settings/ptilo_pawchive_account_dialog.dart';
import '../settings/ptilo_pawchive_strings.dart';
import '../settings/ptilo_settings_store.dart';
import 'ptilo_pawchive_favorite_works_sliver.dart';

const ptiloPawchiveCatalogWorkspaceId = 'pawchive:creator_catalog';
const ptiloPawchiveCatalogWorkspaceKind = 'pawchive_creator_catalog';

void openPtiloPawchiveCatalogBubble(
  BuildContext context,
  WorkspaceBubbleController bubbles,
) {
  if (bubbles.workspaces.any(
    (item) => item.workspaceId == ptiloPawchiveCatalogWorkspaceId,
  )) {
    bubbles.selectWorkspace(ptiloPawchiveCatalogWorkspaceId, collapseBar: true);
    return;
  }
  final strings = context.pawchiveStrings;
  bubbles.openCustomWorkspace(
    workspaceId: ptiloPawchiveCatalogWorkspaceId,
    customKind: ptiloPawchiveCatalogWorkspaceKind,
    displayTitle: strings.creators,
    metadata: {'subtitle': strings.creatorDirectory},
    pinnedAsBubble: true,
  );
}

class PtiloSearchPawchiveCatalog extends StatefulWidget {
  const PtiloSearchPawchiveCatalog({
    super.key,
    required this.client,
    required this.registry,
    required this.settingsStore,
    required this.onOpenCreator,
    required this.onOpenWork,
    this.onBack,
    this.accountController,
  });

  final PtiloCoreClient client;
  final ContentSourceRegistry registry;
  final PtiloSettingsStore? settingsStore;
  final CreatorProfileOpener onOpenCreator;
  final void Function(BuildContext context, PtiloArtworkItem work) onOpenWork;
  final VoidCallback? onBack;
  final PtiloPawchiveAccountController? accountController;

  @override
  State<PtiloSearchPawchiveCatalog> createState() =>
      _PtiloSearchPawchiveCatalogState();
}

class _PtiloSearchPawchiveCatalogState
    extends State<PtiloSearchPawchiveCatalog> {
  late final _ownedStore =
      widget.accountController == null && widget.settingsStore == null;
  late final _shared = PtiloPawchiveAccountController.forStore(_store);
  late final _ownedAccount = widget.accountController == null && _shared == null;
  late final _store =
      widget.accountController?.settingsStore ??
      widget.settingsStore ??
      PtiloSettingsStore(client: widget.client);
  late final _account =
      widget.accountController ??
      _shared ??
      PtiloPawchiveAccountController(settingsStore: _store);
  late final _favorites = _PtiloCreatorFavorites(_account, context);

  @override
  void initState() {
    super.initState();
    if (_ownedStore) unawaited(_store.hydrate());
  }

  @override
  void dispose() {
    if (_ownedAccount) _account.dispose();
    if (_ownedStore) _store.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) =>
      buildPrismaArtistsCatalog(
        registry: widget.registry,
        title: context.pawchiveStrings.creators,
        onBack: widget.onBack,
        backTooltip: context.t.ptilo.back_one_level,
        onOpenCreator: widget.onOpenCreator,
        openAccounts: (context) => showPtiloPawchiveAccountDialog(
          context,
          settingsStore: _store,
          controller: _account,
        ),
        hostWorkFavorites: CreatorListWorkFavorites(
          creatorsLabel: context.pawchiveStrings.favoriteCreators,
          worksLabel: context.pawchiveStrings.favoriteWorks,
          buildWorksSliver: (_) => PtiloPawchiveFavoriteWorksSliver(
            client: widget.client,
            account: _account,
            onOpenWork: widget.onOpenWork,
          ),
        ),
        hostFavorites: _favorites,
      ) ??
      const SizedBox.shrink();
}

class _PtiloCreatorFavorites implements CreatorListFavorites {
  const _PtiloCreatorFavorites(this.account, this.context);

  final PtiloPawchiveAccountController account;
  final BuildContext context;

  @override
  List<CreatorSummary> get creators => [
    for (final entry in account.creators)
      if (PtiloPawchiveCreatorsView.parse(entry.handle) case final creator?)
        CreatorSummary(
          ref: CreatorRef(
            providerId: 'pawchive',
            service: creator.service,
            creatorId: creator.id,
          ),
          name: entry.name.isEmpty ? creator.id : entry.name,
        ),
  ];

  @override
  void addListener(VoidCallback listener) =>
      account.settingsStore.addListener(listener);

  @override
  void removeListener(VoidCallback listener) =>
      account.settingsStore.removeListener(listener);

  @override
  Future<void> toggle(CreatorSummary creator) async {
    final saved = await account.toggleCreatorFavorite(
      service: creator.ref.service,
      id: creator.ref.creatorId,
      name: creator.effectiveName,
    );
    if (!saved && context.mounted) {
      ScaffoldMessenger.maybeOf(context)
          ?.showSnackBar(SnackBar(content: Text(context.t.ptilo.failed)));
    }
  }
}
