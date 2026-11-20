# Ptilo Homebrew Tap

Ptilo 的 macOS Homebrew Cask。权威源在本仓库 `homebrew/Casks/ptilo.rb`，发布用 tap 仓库名为 `homebrew-ptilo`。

## 安装

```bash
brew tap HibernalGlow/ptilo
brew install --cask ptilo
```

升级 / 卸载：

```bash
brew upgrade --cask ptilo
brew uninstall --cask ptilo
```

也可以直接用本地 checkout 临时 tap（无需推送到 GitHub）：

```bash
brew tap HibernalGlow/ptilo /path/to/homebrew-ptilo
brew install --cask ptilo
```

或从本仓库的权威源直接安装（需仓库可访问）：

```bash
brew install --cask https://raw.githubusercontent.com/HibernalGlow/Ptilo/feat/tomato-base/homebrew/Casks/ptilo.rb
```

## 说明

- 提供分架构 DMG：`arm64`（Apple Silicon）与 `x86_64`（Intel），Cask 会按当前架构自动选择，无需 Rosetta。
- 桌面 GUI、CLI 与 MCP 共享同一份数据 `~/.ptilo/ptilo.db`。
- 当前版本取自 `gradle/libs.versions.toml` 的 `app-versionName`，与 release tag `v<version>` 对齐。

## 前置条件 / 当前限制

- `HibernalGlow/Ptilo` 目前是私有仓库且尚无已发布 Release，因此 Cask 中的下载地址与 `sha256` 暂为占位值，安装会失败。
- 待首个 Release 发布且资产可下载后，维护者按下方步骤更新并推送 tap；若仓库保持私有，外部用户仍无法下载资产，需先公开仓库或将资产托管到可公开访问的位置。

## 维护者：发版后更新 Cask

CI 会把 DMG 产物命名为 `ptilo-v<tag>-<arch>.dmg`。发布 Release 后运行：

```bash
# 从 GitHub Release 下载两个架构的 DMG 计算校验和
./homebrew/update-cask.sh v2.0.1

# 或：资产已在本地目录时
./homebrew/update-cask.sh v2.0.1 --asset-dir /path/to/dmg
```

脚本会改写 `homebrew/Casks/ptilo.rb` 中的 `version` 和两条 `sha256`。随后把该文件同步到 `homebrew-ptilo/Casks/ptilo.rb`，提交并推送到 tap 仓库即可。
