import 'package:flutter/material.dart';
import 'package:module_prisma/module_prisma.dart';
import 'package:ptilo_bridge/ptilo_bridge.dart';
import 'package:venire_source_contracts/venire_source_contracts.dart';

import '../../core/ptilo_workspace_models.dart';
import '../../i18n/strings.g.dart';
import '../library/ptilo_pawchive_creators_view.dart';
import '../settings/ptilo_pawchive_account_controller.dart';
import '../settings/ptilo_pawchive_account_dialog.dart';
import '../settings/ptilo_pawchive_strings.dart';
import '../settings/ptilo_settings_store.dart';
import 'ptilo_pawchive_favorite_works_sliver.dart';

Future<void> openPtiloSearchPawchiveCatalog(
  BuildContext context, {
  required PtiloCoreClient client,
  required ContentSourceRegistry registry,
  required PtiloSettingsStore? settingsStore,
  required CreatorProfileOpener onOpenCreator,
  required void Function(BuildContext context, PtiloArtworkItem work)
  onOpenWork,
  PtiloPawchiveAccountController? accountController,
}) async {
  final store = settingsStore ?? PtiloSettingsStore(client: client);
  if (settingsStore == null) await store.hydrate();
  if (!context.mounted) {
    if (settingsStore == null) store.dispose();
    return;
  }
  final account =
      accountController ?? PtiloPawchiveAccountController(settingsStore: store);
  void dispose() {
    if (accountController == null) account.dispose();
    if (settingsStore == null) store.dispose();
  }

  final opened = openPrismaArtistsCatalog(
    context,
    registry: registry,
    onOpenCreator: onOpenCreator,
    openAccounts: (context) => showPtiloPawchiveAccountDialog(
      context,
      settingsStore: store,
      controller: account,
    ),
    hostWorkFavorites: CreatorListWorkFavorites(
      creatorsLabel: context.pawchiveStrings.favoriteCreators,
      worksLabel: context.pawchiveStrings.favoriteWorks,
      buildWorksSliver: (_) => PtiloPawchiveFavoriteWorksSliver(
        client: client,
        account: account,
        onOpenWork: onOpenWork,
      ),
    ),
    hostFavorites: _PtiloCreatorFavorites(account, context),
    onClosed: dispose,
  );
  if (!opened) dispose();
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
    if (account.busy) return;
    final saved = await account.toggleLocalCreator(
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
