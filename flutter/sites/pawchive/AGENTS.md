# Pawchive 内置站点插件

- 只使用 pnpm，版本按 package.json 的 packageManager。依赖变更提交工作区的 `../pnpm-lock.yaml`，不在站点内单独生成锁文件。
- 在本目录运行 `pnpm install --frozen-lockfile`。编辑 `index.ts` 后运行 `pnpm run build`、`pnpm test`。单独运行 `pnpm run check` 会做严格类型检查并校验已提交的 bundle 与源码一致。
- TS 是唯一手写站点实现。将内含 CommonJS bundle 的 `../../lib/workspace/ptilo_qjs_pawchive.dart` 与源码一起纳入 Git，禁止手改产物或提交 node_modules。普通 Flutter 构建直接使用生成文件。
- 修改运行时行为时同步插件版本、getInfo 与 Dart 注册项，核对 pawarchive 别名。脚本遵守 Rossi CommonJS 协议，网络请求使用宿主 fetch 和配置的 baseUrl。不要引入 Node 运行时依赖。
- 测试覆盖真实返回结构、分页、空结果、失败、媒体分类和复合 ID。写操作只用测试替身。日志与测试样本不含个人数据或认证信息。分别验证 Flutter 桥接、windcore 实际调用和 Rust 回退。
