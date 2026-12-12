import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:ptilo_flutter/i18n/strings.g.dart';
import 'package:ptilo_flutter/shell/ptilo_navigation_shell.dart';
import 'package:ptilo_flutter/shell/ptilo_workspace_entry_placement.dart';
import 'package:venire_design_system/venire_design_system.dart';
import 'package:venire_workspace_bubbles/venire_workspace_bubbles.dart';

VenireSidebarWorkspaceConfig _twoWorkspaceConfig() =>
    VenireSidebarWorkspaceConfig(
      workspaces: const [
        VenireSidebarWorkspaceItem(id: 'ptilo', name: 'Ptilo', iconText: 'P'),
        VenireSidebarWorkspaceItem(id: 'other', name: 'Other', iconText: 'O'),
      ],
      activeWorkspaceId: 'ptilo',
      onSelectWorkspace: (_) {},
    );

Future<void> _mountPhoneShell(
  WidgetTester tester, {
  required bool showWorkspaceDockEntry,
  VenireSidebarWorkspaceConfig? workspaceConfig,
}) async {
  final bubbles = WorkspaceBubbleController();
  addTearDown(bubbles.dispose);
  tester.view.physicalSize = const Size(390, 780);
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.resetPhysicalSize);
  addTearDown(tester.view.resetDevicePixelRatio);
  await tester.pumpWidget(
    MaterialApp(
      theme: VenireTheme.build(
        brightness: Brightness.dark,
        preset: VenirePalettePreset.system,
      ),
      home: PtiloNavigationShell(
        activeTab: PtiloTab.me,
        onTabSelect: (_) {},
        sidebarExpanded: false,
        bubbleController: bubbles,
        onToggleSidebarExpand: () {},
        onCustomizeNavigation: () {},
        onSelectBubble: (_) {},
        onDismissBubble: (_) {},
        workspaceConfig: workspaceConfig,
        showWorkspaceDockEntry: showWorkspaceDockEntry,
        body: const SizedBox.expand(),
      ),
    ),
  );
  await tester.pumpAndSettle();
}

void main() {
  setUpAll(() => LocaleSettings.setLocale(AppLocale.zhCn));

  group('PtiloWorkspaceEntryPlacement', () {
    test('defaults to header when unset or unknown', () {
      expect(
        PtiloWorkspaceEntryPlacement.fromStorage(null),
        PtiloWorkspaceEntryPlacement.header,
      );
      expect(
        PtiloWorkspaceEntryPlacement.fromStorage('nonsense'),
        PtiloWorkspaceEntryPlacement.header,
      );
      expect(
        resolvePtiloWorkspaceEntryPlacement(null, mobile: true),
        PtiloWorkspaceEntryPlacement.header,
      );
    });

    test('parses storage values', () {
      expect(
        PtiloWorkspaceEntryPlacement.fromStorage('DOCK'),
        PtiloWorkspaceEntryPlacement.dock,
      );
      expect(
        PtiloWorkspaceEntryPlacement.fromStorage('both'),
        PtiloWorkspaceEntryPlacement.both,
      );
      expect(
        PtiloWorkspaceEntryPlacement.fromStorage('HIDDEN'),
        PtiloWorkspaceEntryPlacement.hidden,
      );
    });

    test('header and dock visibility are derived from the placement', () {
      expect(PtiloWorkspaceEntryPlacement.header.showsHeader, isTrue);
      expect(PtiloWorkspaceEntryPlacement.header.showsDock, isFalse);
      expect(PtiloWorkspaceEntryPlacement.dock.showsHeader, isFalse);
      expect(PtiloWorkspaceEntryPlacement.dock.showsDock, isTrue);
      expect(PtiloWorkspaceEntryPlacement.both.showsHeader, isTrue);
      expect(PtiloWorkspaceEntryPlacement.both.showsDock, isTrue);
      expect(PtiloWorkspaceEntryPlacement.hidden.showsHeader, isFalse);
      expect(PtiloWorkspaceEntryPlacement.hidden.showsDock, isFalse);
    });
  });

  testWidgets('workspace dock entry is hidden by default', (tester) async {
    await _mountPhoneShell(
      tester,
      showWorkspaceDockEntry: false,
      workspaceConfig: _twoWorkspaceConfig(),
    );
    expect(find.byType(VenireMobileWorkspaceDockButton), findsNothing);
  });

  testWidgets('workspace dock entry appears when enabled', (tester) async {
    await _mountPhoneShell(
      tester,
      showWorkspaceDockEntry: true,
      workspaceConfig: _twoWorkspaceConfig(),
    );
    expect(find.byType(VenireMobileWorkspaceDockButton), findsOneWidget);
  });

  testWidgets('dock entry stays hidden when only one workspace exists', (
    tester,
  ) async {
    await _mountPhoneShell(
      tester,
      showWorkspaceDockEntry: true,
      workspaceConfig: VenireSidebarWorkspaceConfig(
        workspaces: const [
          VenireSidebarWorkspaceItem(id: 'ptilo', name: 'Ptilo', iconText: 'P'),
        ],
        activeWorkspaceId: 'ptilo',
        onSelectWorkspace: (_) {},
      ),
    );
    expect(find.byType(VenireMobileWorkspaceDockButton), findsNothing);
  });
}
