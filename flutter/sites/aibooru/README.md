# AIBooru QuickJS Site Plugin (`ptilo.site.aibooru`)

## 1. 站点概览
- **默认域名**：`aibooru.online`（支持自定义 `baseUrl`）
- **引擎类型**：**Danbooru2 分支（AI 绘画专用图站）**（`archetype: booru`）
- **入口文件**：`index.ts` → 产物 `vendor/ptilo/flutter/lib/workspace/ptilo_qjs_aibooru.dart`
- **支持能力**：`getNavigation`、`search`、`popular`、`getDetail`、`autocomplete`、`buildWebLinks`

> **为什么单独说明 AIBooru？**
> AIBooru 底层基于 **Danbooru2**，因此其 **API 路径、搜索语法、排序 metatag、分级体系、账号 `login + api_key` 认证** 均与 Danbooru 保持一致，但站点内容聚焦 AI 生成作品，并拥有丰富的模型/生成器标签（如 `novelai`、`stable_diffusion`、`nai_diffusion_3`、`midjourney`、`flux`、`pony_diffusion` 等）。

## 2. 搜索语法（兼容 Danbooru2）

| 语法类型 | 写法示例 | 说明 |
| --- | --- | --- |
| 逻辑与（AND） | `1girl novelai` | 空格分隔，标签内空格用 `_` 连接 |
| 逻辑非（NOT） | `-monochrome -sketch` | 前缀 `-` 排除标签 |
| 逻辑或（OR） | `~novelai ~stable_diffusion` | 满足其一即可；支持 `( a or b )` |
| 通配符 | `nai_diffusion*`、`*_diffusion` | `*` 匹配模型或标签前缀/后缀 |
| 排序（Metatag） | `order:score`、`order:favcount`、`order:id_asc`、`order:updated`、`order:random` | 与 Danbooru 一致，使用 `order:` 而非 Gelbooru 的 `sort:` |
| 分级（Rating） | `rating:g` / `s` / `q` / `e` 或 `rating:g,s` | 支持单字母缩写与逗号多选；也支持 `-rating:e` |
| 常用 AI 标签 | `stable_diffusion`、`novelai`、`midjourney`、`flux`、`masterpiece` | 可配合自动补全快速检索具体底模或 LoRA 风格标签 |
| 分数与尺寸 | `score:>=20`、`width:>=1024`、`age:<7d` | 数值与时间区间筛选 |

## 3. 媒体 URL 与反盗链处理
- AIBooru 部分响应可能返回协议相对 URL（`//cdn...`）或嵌套 `media_asset.variants`，插件已自动规范化并回退至 `360x360` / `720x720` / `original` 变体，同时附加 `Referer` 与浏览器 `User-Agent` 媒体请求头。
- 当服务端返回 `422` 标签数量超限时，插件统一返回 `{ errorCode: 'tag_limit' }` 供 UI 提示登录或精简标签。

## 4. 账号登录与认证
- **认证方式**：与 Danbooru 相同，使用 **`login`（用户名）+ `apiKey`（API Key）**，可选 `cookie`。
- **官方登录路径**：`/session/new`（登录后在个人账户页生成 API Key）。
- **传递方式**：请求参数附带 `login` 与 `api_key`，可选请求头附带 `Cookie`。

## 5. 常用搜索示例
- NovelAI 高分全年龄作品：`novelai rating:g order:score`
- Stable Diffusion 风景图：`stable_diffusion scenery order:favcount`
- 排除 R18 的近一周热门：`age:<7d -rating:e order:score`
- 多模型 OR 检索：`~novelai ~flux 1girl`

## 6. 开发与测试
```bash
cd vendor/ptilo/flutter/sites/aibooru
node ../build.cjs && node ../build.cjs --check && node --test site.test.cjs
```
