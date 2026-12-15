# Kemono QuickJS Site Plugin (`ptilo.site.kemono`)

## 1. 站点概览
- **默认域名**：`kemono.cr`（支持自定义镜像 `baseUrl`）
- **引擎类型**：Kemono `/api/v1` 创作者归档站（复用 `../packages/archive-core/index.ts`，`archetype: creator_archive`）
- **入口文件**：`index.ts` → 产物 `vendor/ptilo/flutter/lib/workspace/ptilo_qjs_kemono.dart`
- **支持能力**：`getNavigation`、`search`、`popular`、`getDetail`、`getComments`、`getRelated`、`getRevisions`、`getCreators`、`creatorPosts`、`creatorProfile`、`creatorTags`、`creatorLinks`、`creatorAnnouncements`、`creatorFancards`、`searchHash`、`getFavorites`、`toggleFavorite`、`toggleFollow`、`buildWebLinks`

## 2. 搜索语法（Kemono API v1）
Kemono 为创作者归档站，不是 Booru 标签引擎。搜索以关键词 `q` 为主，插件同时解析 `tag:` 与 `service:` 令牌以适配站内多平台与标签筛选：

| 语法类型 | 写法示例 | 插件转换行为 |
| --- | --- | --- |
| 关键词搜索 | `animation loop` | 作为 `q=animation loop` 传给 `/api/v1/posts` |
| 标签筛选 | `tag:psd`、`tag:highres tag:timelapse` | 提取为可重复的 `&tag=highres&tag=timelapse` 参数 |
| 平台筛选 | `service:patreon`、`service:fanbox`、`service:fantia` | 按来源平台过滤结果（支持 `patreon`、`fanbox`、`fantia`、`discord`、`afdian`、`boosty`、`dlsite`、`gumroad`、`subscribestar`） |
| 组合检索 | `sketch tag:psd service:patreon` | 同时发送 `q`、`tag` 并过滤 `service` |
| 文件哈希检索 | `searchHash({ hash: '<64位SHA-256>' })` | 调用 `/api/v1/search_hash/<sha256>` 反查原投稿 |

### 与 Booru 站点及 Pawchive 的差异
- **不支持 Booru 语法**：`order:`、`sort:`、`rating:`、`-tag` 均非 Kemono 搜索语法。
- **与 Pawchive 的接口差异**：
  - Kemono 收藏/关注写接口路径为 `/api/v1/account/favorites/post|creator/...`（Pawchive 为 `/api/v1/favorites/...`）。
  - Kemono 热门投稿直接走 JSON API `/api/v1/posts/popular`，无需解析 HTML。
  - Kemono 附件媒体优先使用后端返回的 `file.server` 节点，缩略图走 `img.<domain>/thumbnail/data/...`。

## 3. 账号登录与认证
- **认证方式**：**会话 Cookie**（如 `session=...`）。
- **官方登录路径**：`/authentication/login`（在内置浏览器或系统浏览器登录后复制 Cookie 填入 Ptilo）。
- **有效性校验**：验证登录态时通过鉴权接口 `getFavorites(type: 'artist')` 校验，避免公开 `/posts` 误报有效。
- **需登录能力**：`getFavorites`、`toggleFavorite`、`toggleFollow`。

## 4. 常用搜索示例
- 按关键词检索投稿：`sketch pack`
- 检索 Patreon 高清图包：`tag:highres service:patreon`
- 检索 Fanbox 含源文件投稿：`psd tag:fanbox service:fanbox`

## 5. 开发与测试
```bash
cd vendor/ptilo/flutter/sites/kemono
node ../build.cjs && node ../build.cjs --check && node --test site.test.cjs
```
