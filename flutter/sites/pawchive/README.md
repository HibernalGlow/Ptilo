# Pawchive QuickJS Site Plugin (`ptilo.site.pawchive`)

## 1. 站点概览
- **默认域名**：`pawchive.pw`（支持自定义镜像 `baseUrl`）
- **引擎类型**：创作者归档站（Kemono 风格 `/api/v1` API，`archetype: creator_archive`）
- **入口文件**：`index.ts` → 产物 `vendor/ptilo/flutter/lib/workspace/ptilo_qjs_pawchive.dart`
- **支持能力**：`getNavigation`、`search`、`popular`、`getDetail`、`getComments`、`getRelated`、`getRevisions`、`getCreators`、`creatorPosts`、`creatorProfile`、`creatorTags`、`creatorLinks`、`creatorAnnouncements`、`creatorFancards`、`searchHash`、`getFavorites`、`toggleFavorite`、`toggleFollow`、`buildWebLinks`

## 2. 搜索语法（Creator Archive）
与 Danbooru / Gelbooru 的标签图站不同，Pawchive 是**创作者投稿归档站**，默认按标题与正文关键词进行全文检索，同时支持插件扩展的 `tag:` 与 `service:` 过滤语法：

| 语法类型 | 写法示例 | 插件转换行为 |
| --- | --- | --- |
| 关键词搜索 | `sketch pack` | 作为 `q=sketch pack` 传给 `/api/v1/posts`（匹配标题/内容） |
| 标签筛选 | `tag:psd`、`tag:wip tag:highres` | 提取为可重复的 `&tag=psd&tag=wip` 查询参数 |
| 平台筛选 | `service:fanbox`、`service:patreon` | 仅保留指定来源平台结果（支持 `patreon`、`fanbox`、`fantia`、`gumroad`、`subscribestar`、`dlsite`、`boosty`、`afdian`、`discord`） |
| 组合检索 | `commission tag:psd service:fanbox` | 关键词走 `q`，标签走 `tag`，平台走客户端过滤 |
| 文件哈希检索 | `searchHash({ hash: '<64位SHA-256>' })` | 调用 `/api/v1/search_hash/<sha256>` 反查原投稿 |

### 注意事项
- Pawchive **不支持** Booru 的 `order:`、`sort:`、`rating:`、`-tag`、`{ a ~ b }` 等布尔标签语法。
- 列表分页按每页 50 条偏移（`o = (page - 1) * 50`）。
- 仅含预览图的投稿（`preview_only: true`）会保留缩略图，但不会伪造原图下载链接。

## 3. 账号登录与认证
- **认证方式**：**站点会话 Cookie**（在 Ptilo 内由专用 `Pawchive 账号` 面板管理，支持账号密码登录、注册或直接粘贴会话 Cookie）。
- **需登录能力**：`getFavorites`（关注创作者 / 收藏投稿）、`toggleFavorite`、`toggleFollow`。未登录调用写接口会在发请求前直接报错 `Pawchive login required`。
- **复合 ID 格式**：投稿 ID 为 `service:userId:postId`，创作者 ID 为 `service:userId`。

## 4. 常用搜索示例
- 按标题关键词搜索：`sketch pack`
- 筛选 Fanbox 平台含 PSD 的投稿：`tag:psd service:fanbox`
- 组合关键词与标签：`wallpaper tag:highres service:patreon`

## 5. 开发与测试
```bash
cd vendor/ptilo/flutter/sites/pawchive
node ../build.cjs && node ../build.cjs --check && node --test site.test.cjs
```
