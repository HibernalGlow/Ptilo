# Gelbooru QuickJS Site Plugin (`ptilo.site.gelbooru`)

## 1. 站点概览
- **默认域名**：`gelbooru.com`（支持自定义 `baseUrl`）
- **引擎类型**：Gelbooru DAPI JSON + 公开 HTML 列表回退（`archetype: booru`）
- **入口文件**：`index.ts` → 产物 `vendor/ptilo/flutter/lib/workspace/ptilo_qjs_gelbooru.dart`
- **支持能力**：`getNavigation`、`search`、`getDetail`、`getComments`、`autocomplete`、`buildWebLinks`

## 2. 搜索语法（Gelbooru）

| 语法类型 | 写法示例 | 说明 |
| --- | --- | --- |
| 逻辑与（AND） | `1girl blue_sky` | 空格分隔，标签内空格用 `_` 连接 |
| 逻辑非（NOT） | `-comic -monochrome` | 前缀 `-` 排除标签 |
| 逻辑或（OR） | `{ red_hair ~ blue_hair }` | **必须使用花括号 + `~` 且两侧留空格** |
| 通配符 | `touhou*`、`*dress*` | `*` 匹配任意字符 |
| 排序（Sort） | `sort:score:desc`、`sort:id:asc`、`sort:updated:desc`、`sort:random`、`sort:random:123` | **注意**：使用 `sort:<字段>:<方向>`，不是 Danbooru 的 `order:` |
| 分级（Rating） | `rating:general`、`rating:sensitive`、`rating:questionable`、`rating:explicit` | 使用完整英文词；`rating:safe` 会自动规范为 `rating:general`；支持 `-rating:explicit` |
| 分数与尺寸 | `score:>=50`、`width:>=1920`、`height:>=1080` | 数值比较 |
| 用户与收藏 | `user:name`、`fav:12345`（需数字 UID） | 按上传者或用户收藏筛选 |
| 父子与哈希 | `parent:12345`、`md5:<32位hex>` | 按关联父帖或 MD5 精确查找 |

### 与 Danbooru / AIBooru 的核心差异
1. **排序语法不同**：Gelbooru 必须写 `sort:score:desc` / `sort:id:asc` / `sort:random`，写 `order:score` 无效。
2. **分级不可逗号合并**：Gelbooru 不支持 `rating:g,s`；需要多选分级时需用排除法（如 `-rating:questionable -rating:explicit`，插件会在 UI 多选时自动转换）。若用户已在搜索框手写 `rating:` 或 `-rating:`，插件优先保留用户输入。
3. **OR 语法不同**：使用 `{ tag1 ~ tag2 }` 而非 `~tag1 ~tag2`。
4. **标签限额**：Gelbooru 不存在 Danbooru 匿名 2 标签硬限制，可自由组合多个标签。

## 3. 账号登录与认证
- **双模式架构**：
  - **已填写 `userId` + `apiKey`**：走官方 JSON DAPI（`/index.php?page=dapi&s=post&q=index&json=1`），返回完整原图 URL、MD5、文件大小、精确总数。
  - **未填写 API 凭据**：自动回退为公开 HTML 列表抓取（`/index.php?page=post&s=list`），列表仅含缩略图，点开详情页时再解析原图与分组标签。
- **官方登录路径**：`/index.php?page=account&s=login`（登录后在 `My Account → Options` 页面底部查看 API Key 与 User ID）。
- **Cookie**：可选，用于访问登录态可见内容或镜像站验证。

## 4. 常用搜索示例
- 高分全年龄插画：`1girl rating:general sort:score:desc`
- 随机探索风景图：`scenery -rating:explicit sort:random`
- OR 组合搜索：`{ blue_hair ~ silver_hair } highres sort:score:desc`
- 高清大尺寸筛选：`landscape width:>=1920 score:>=20`

## 5. 开发与测试
```bash
cd vendor/ptilo/flutter/sites/gelbooru
node ../build.cjs && node ../build.cjs --check && node --test site.test.cjs
```
