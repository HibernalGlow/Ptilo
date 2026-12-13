# Ptilo 站点插件

- 站点源码、SDK 与构建脚本归 Ptilo 维护。只用 pnpm，所有包共享本目录 pnpm-lock.yaml。运行 `pnpm install --frozen-lockfile` 和 `pnpm -r test`。
- 站点输出 CommonJS。保留 Breeze 原版协议，扩展信息放在可选的 getInfo().ptilo 中。未声明扩展的插件继续走既有入口。
- 导航由站点声明，宿主校验并用现有公共组件渲染。新增分区时同时验证 TS 导出、Dart 元数据、实际请求与空态。不得执行脚本提供的 UI 代码。
- 提交源码和预编译产物，执行 `pnpm -r run check` 检查漂移。普通应用构建不运行 Node。禁止改动 Rossi 上游运行时来适配站点特例。
