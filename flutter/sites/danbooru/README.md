# Danbooru QuickJS Site Plugin (`ptilo.site.danbooru`)

## 1. 站点概览
- **默认域名**：`danbooru.donmai.us`（支持镜像站自定义 `baseUrl`）
- **引擎类型**：Danbooru2 JSON API（`archetype: booru`）
- **入口文件**：`index.ts` → 产物 `vendor/ptilo/flutter/lib/workspace/ptilo_qjs_danbooru.dart`
- **支持能力**：`getNavigation`、`search`、`popular`、`getDetail`、`autocomplete`、`buildWebLinks`

## 2. 搜索语法（Danbooru2）

| 语法类型 | 写法示例 | 说明 |
| --- | --- | --- |
| 逻辑与（AND） | `1girl blue_eyes` | 空格分隔，默认全部满足；标签内空格用 `_` 连接 |
| 逻辑非（NOT） | `-comic -sketch` | 前缀 `-` 排除指定标签 |
| 逻辑或（OR） | `~red_hair ~blue_hair` 或 `red_hair or blue_hair` | 满足其一即可；可与 `( ... )` 分组组合 |
| 通配符 | `touhou*`、`*_dress` | `*` 匹配任意字符 |
| 排序（Metatag） | `order:score`、`order:favcount`、`order:id_asc`、`order:updated`、`order:random` | **注意**：`order:` 在 Danbooru 中计入匿名 2 标签限额 |
| 分级（Rating） | `rating:g` / `s` / `q` / `e` 或多选 `rating:g,s` | 缩写：`g`=general、`s`=sensitive、`q`=questionable、`e`=explicit；也支持 `-rating:e` |
| 分数与收藏 | `score:>=100`、`favcount:>=50` | 支持 `>`、`>=`、`<`、`<=`、`..` 区间 |
| 尺寸与比例 | `width:>=1920`、`height:>=1080`、`ratio:16:9` | 筛选壁纸或高分辨率原图 |
| 时间与状态 | `age:<7d`、`is:sfw`、`is:nsfw`、`is:animated` | 筛选近 7 天、动图等 |
| 作者/收藏/画册 | `user:name`、`fav:name`、`pool:1234` | 按上传者、某用户收藏夹或 Pool 检索 |

### 与 Gelbooru 的核心差异
1. **排序关键字**：Danbooru 使用 `order:score` / `order:favcount` / `order:random`；Gelbooru 使用 `sort:score:desc` / `sort:random`。
2. **分级写法**：Danbooru 使用单字母缩写且支持逗号多选（`rating:g,s`）；Gelbooru 使用完整英文词（`rating:general`）且不支持单标签逗号多选。
3. **OR 分组**：Danbooru 使用 `~a ~b` 或 `( a or b )`；Gelbooru 使用 `{ a ~ b }`（花括号两侧需空格）。

## 3. 标签限额与分页
- **匿名 / 普通 Member 账号**：每次查询最多 **2 个普通标签**（不含免费 metatag）。
- **免费 Metatag**（不计入限额）：`status`、`rating`、`limit`、`is`、`id`、`date`、`age`、`filesize`、`filetype`、`parent`、`child`、`md5`、`width`、`height`、`duration`、`mpixels`、`ratio`、`score`、`upvote`、`downvotes`、`favcount`、`embedded`、`tagcount`、`pixiv_id`、`pixiv`。
- **计入限额的 Metatag**：`order:`、`fav:`、`pool:` 等均计入 1 个标签位；若未登录且超限，插件返回 `{ errorCode: 'tag_limit' }`（不会静默截断）。
- **登录后**：Gold 账号最高 6 标签、Platinum 最高 12 标签；插件对已登录请求直接交由服务端校验。

## 4. 账号登录与认证
- **认证方式**：`login`（用户名）+ `apiKey`（API Key），可选 `cookie`。
- **官方登录路径**：`/session/new`（在站点个人页 `My Account → API Key` 生成）。
- **传递方式**：查询参数附加 `login` 与 `api_key`，可选请求头附加 `Cookie`。

## 5. 常用搜索示例
- 高分全年龄插画：`1girl rating:g order:score`
- 16:9 高清风景壁纸：`scenery width:>=1920 ratio:16:9`
- 近一周热门动图：`is:animated age:<7d order:favcount`
- 排除漫画与草图：`original -comic -sketch rating:g,s`

## 6. 开发与测试
```bash
cd vendor/ptilo/flutter/sites/danbooru
node ../build.cjs && node ../build.cjs --check && node --test site.test.cjs
```
