import 'dart:io';
import 'package:flutter/material.dart';
import 'design_system/expressive_shell.dart';
import 'design_system/ptilo_theme.dart';
import 'features/feed_page.dart';
import 'features/keep_page.dart';
import 'features/search_page.dart';
import 'features/status_page.dart';
import 'rpc/ptilo_rpc_transport.dart';

void main() {
  WidgetsFlutterBinding.ensureInitialized();
  final client = PtiloRpcClient(_createDefaultTransport());
  runApp(PtiloFlutterApp(client: client));
}

PtiloRpcTransport _createDefaultTransport() {
  if (Platform.isAndroid) {
    return MethodChannelPtiloTransport();
  }
  const daemonBin = String.fromEnvironment('PTILO_DAEMON_BIN', defaultValue: './gradlew');
  const daemonArgsRaw = String.fromEnvironment(
    'PTILO_DAEMON_ARGS',
    defaultValue: ':rpc-bridge:runDaemon -q --console=plain',
  );
  const explicitRepoDir = String.fromEnvironment('PTILO_REPO_DIR', defaultValue: '');
  final workDir = _resolveRepoDir(explicitRepoDir);
  final env = <String, String>{};
  const brewJdk21 = '/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home';
  if (!Platform.environment.containsKey('JAVA_HOME') && Directory(brewJdk21).existsSync()) {
    env['JAVA_HOME'] = brewJdk21;
  }
  return StdioProcessPtiloTransport(
    executable: daemonBin,
    arguments: daemonArgsRaw.split(' ').where((e) => e.isNotEmpty).toList(),
    workingDirectory: workDir,
    environment: env.isEmpty ? null : env,
  );
}

String _resolveRepoDir(String explicit) {
  if (explicit.isNotEmpty && Directory(explicit).existsSync()) return explicit;
  final candidates = [
    Directory.current.path,
    Directory.current.parent.path,
    '/Users/glow/Base/Code/Freya/Ptilo',
  ];
  for (final dir in candidates) {
    if (File('$dir/gradlew').existsSync()) return dir;
  }
  return '..';
}

class PtiloFlutterApp extends StatefulWidget {
  const PtiloFlutterApp({super.key, required this.client});

  final PtiloRpcClient client;

  @override
  State<PtiloFlutterApp> createState() => _PtiloFlutterAppState();
}

class _PtiloFlutterAppState extends State<PtiloFlutterApp> {
  int _selectedIndex = 0;
  ThemeMode _themeMode = ThemeMode.system;

  static const _navItems = [
    ExpressiveNavItem(label: '发现', icon: Icons.explore_outlined, selectedIcon: Icons.explore),
    ExpressiveNavItem(label: '搜索', icon: Icons.search_outlined, selectedIcon: Icons.search),
    ExpressiveNavItem(label: '留存', icon: Icons.bookmark_border, selectedIcon: Icons.bookmark),
    ExpressiveNavItem(label: '状态', icon: Icons.tune_outlined, selectedIcon: Icons.tune),
  ];

  @override
  void dispose() {
    widget.client.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'Ptilo',
      debugShowCheckedModeBanner: false,
      theme: PtiloTheme.light(),
      darkTheme: PtiloTheme.dark(),
      themeMode: _themeMode,
      home: ExpressiveShell(
        items: _navItems,
        selectedIndex: _selectedIndex,
        onSelect: (index) => setState(() => _selectedIndex = index),
        body: IndexedStack(
          index: _selectedIndex,
          children: [
            FeedPage(client: widget.client),
            SearchPage(client: widget.client),
            KeepPage(client: widget.client),
            StatusPage(
              client: widget.client,
              themeMode: _themeMode,
              onThemeModeChanged: (mode) => setState(() => _themeMode = mode),
            ),
          ],
        ),
      ),
    );
  }
}
