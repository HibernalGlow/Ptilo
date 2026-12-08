# 多站混合画师工作区设计

> 状态：设计已定，M1 实施中 · 2026-12-08
> 关联：Venire ADR-0026、ADR-0018（Rust 单一真源）、`BOORU_MULTI_SOURCE_ARCHITECTURE.md`
> 交互原型：Venire `demo/artist_workspace_mixed.html`

## 1. 背景与现状

`vendor/Prisma` 的 Pawchive / Kemono / Coomer 适配已移植到 `ptilo-engine::external_sites::pawchive`，
RPC 已暴露 `pawchive.creators` / `pawchive.creator_posts` / `pawchive.creator_tags|links|announcements` / `pawchive.health`，
但 Flutter 侧没有任何调用方：

- `loadArtistWorkspace` 对 `booru:<engine>:<tag>` 一律走 `booru.search` 标签搜索兜底；
- 画师页外部来源时退化为单一「插画」Tab + 来源 Pill；
- 卡片把来源拼进 `artistName`（`name [Source]`），不是独立字段；
- Prisma 的多账号、登录、双向收藏同步（`pawchive_sync_service` / `pawchive_accounts_store`）Ptilo 完全缺失。

## 2. 目标

画师页从「某站的一个 ID」升级为「一个画师身份 + 多个来源」，支持多站混合浏览。

## 3. 领域模型（Rust core，`ptilo-engine::artist_identity`）

```text
ArtistIdentity { identity_id, display_name, avatar_url, primary: SourceHandle, handles: Vec<SourceHandle> }
SourceHandle   { engine, source_id, kind: User|Creator|Tag, native_id, service?, confidence: f32, link_origin: Auto(reason)|Manual|Primary }
```

| 站点 | kind | handle 键 |
|---|---|---|
| Pixiv | User | `pixiv:<uid>` |
| Pawchive / Kemono / Coomer | Creator | `<engine>:<service>:<creator_id>` |
| Danbooru / Gelbooru / e621 等 | Tag | `<engine>:tag:<artist_tag>` |

兼容旧工作区 ID：`artist:<uid>`、`<uid>`、`booru:<engine>:<tag>`、`booru:<engine>:<service>:<id>`（Pawchive 系）
均由 `artist.resolve` 解析为 identity，Dart 不做解析。

### 跨站关联来源（按置信度）

1. Pawchive `creator_links` 中的 `pixiv.net/users/<uid>`、`fanbox.cc/@x`：高（≥0.9），自动合并；
2. Danbooru 画师 wiki / URL 列表（复用 `commentary_and_wiki.rs`）：高；
3. booru 帖子 `source` 指回 pixiv 作品：中，累计多条后升高；
4. 仅同名：低（<0.5），只作为「建议」，需用户确认；
5. 用户手动合并 / 拆分：Manual，优先级最高且持久化。

## 4. RPC 契约

| 方法 | 说明 | 里程碑 |
|---|---|---|
| `artist.resolve` | 工作区 ID → `ArtistIdentity`（含 handles、各 handle 能力） | M1 |
| `artist.works` | 选定 handles 的混合作品流：复合游标、排序、去重、单站故障隔离 | M2 |
| `artist.facets` | 合并标签（带来源分组） | M2 |
| `artist.link` / `artist.unlink` | 手动合并 / 拆分，持久化 | M3 |
| `pawchive.accounts.*` / `pawchive.sync.*` | 多账号与双向收藏同步 | M5 |

### `artist.works` 请求 / 响应要点

- 请求：`identity` 或 `handles[]`、`sort`、`query`、`tag`、`favoritesOnly`、`cursor`（不透明字符串）。
- 游标：Rust 内部编码每个 handle 的 `{page, offset, exhausted}`；Dart 只回传。
- 排序：各站能服务端排序的先排，再按同一键归并（复用 `fanout::merge_and_interleave`）；不支持的排序在已加载集合上本地排，并在响应 `sources[].sortLocal=true` 标注。
- 去重：booru 帖子 `source` 命中 pixiv 作品 ID 时合并为一条，`alsoOn[]` 列出其他来源。
- 故障隔离：`sources[]` 逐站返回 `ok|timeout|rate_limited|error`，单站失败不影响 `items`。
- 作品条目携带独立字段 `sourceId` / `sourceDisplayName`，不再拼进 `artistName`。

## 5. 画师页交互（Flutter，`features/detail/ptilo_artist_*`）

- **顶栏身份区**：头像、名字、来源组（`ConnectedButtonGroup` 多选）。
  - 单击：多选切换；双击：聚焦该站（只看该站），再双击恢复聚焦前的选择；「全部」复位。
  - 失败来源在按钮上显示错误态，可单独重试。
- **Tab 按内容类型**，由所选 handle 能力并集决定（`capabilities_and_discovery`）：
  作品 · 漫画/小说（Pixiv）· 附件/云盘（Pawchive 系）· 标签 · 链接与身份 · 公告（Pawchive 系）· 信息。能力不在时隐藏，当前 Tab 消失则回到「作品」。
- **工具栏**：内联搜索（画师范围内标题/标签，防抖，`/` 聚焦、`Esc` 清空）、排序（所选来源支持项并集，对齐 Prisma `ArtistSortOrder.supportedFor`）、只看收藏。
- **分页**：
  - 聚焦单站：Prisma 式页码栏 + 跳页弹窗（`artists_page_bar` / `artists_page_picker_sheet`），精确页码；
  - 混合视图：只提供翻页 / 加载更多，不显示总页数（多站归并无法得到精确总数）。
- **关注**：按来源分别展示 Pixiv 关注、Pawchive 收藏、本地关注，支持一键全部。
- 所有控件复用 `venire_design_system` / Expressive 组件（ADR-0016），文案走 slang（`ptilo.*`）。

## 6. 发现入口

外部画师的浏览/发现（`pawchive.creators` + booru 画师标签搜索）放在搜索/发现页的画师列表视图，
点击打开上面的统一工作区；不在画师页内另开顶栏 Tab。

## 7. 里程碑

| 里程碑 | 内容 | 验收 |
|---|---|---|
| M1 | Pawchive 系画师直连：`booru:<engine>:<service>:<id>` 走 `pawchive.creator_posts`；画师页 Tab 扩为 作品/标签/链接/公告；`artist.resolve` 骨架 | Rust 单测 + 路由桥接测试 + Widget 测试 |
| M2 | `artist.works` 混合流、复合游标、去重、故障隔离；来源多选 / 双击聚焦；搜索、排序、只看收藏、分页 | 同上 + 截图对账 |
| M3 | 自动关联（creator_links / wiki / source 反推）+ 手动合并拆分持久化 | 同上 |
| M4 | 发现页外部画师列表 | 同上 |
| M5 | Pawchive 多账号、登录、双向收藏同步、设置分区 | 同上 |

每个里程碑按 ADR-0006 三层测试；在 `venire` 分支提交后回 Venire 更新 gitlink，并运行 `task verify:migration` 贴原始输出。
