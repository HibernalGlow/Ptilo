# Flutter 测试

测试按功能边界放在 `test/` 下的单层目录中。共享 fixture 和截图资源留在 `test/` 根目录。

从 Ptilo 仓库根运行全部测试：

```sh
task fluttertest
```

按分类运行：

```sh
task fluttertest CATEGORY=artwork-detail
task fluttertest CATEGORY=discovery-search
task fluttertest CATEGORY=golden
task fluttertest CATEGORY=feed-experience
task fluttertest CATEGORY=settings
task fluttertest CATEGORY=state-bridges
```

支持的分类为 `artwork-detail`、`core-behavior`、`discovery-search`、`feed-experience`、`golden`、`library-reactions`、`media-reader`、`settings`、`sites-platforms`、`state-bridges`、`ui-platform-quality` 和 `workspace-navigation`。

可以在 Task 参数分隔符后追加标准 Flutter 测试参数，例如：

```sh
task fluttertest CATEGORY=settings -- --plain-name "appearance"
```

也可以直接使用 Flutter 的目录发现：

```sh
cd flutter
flutter test --no-pub test/settings
```
