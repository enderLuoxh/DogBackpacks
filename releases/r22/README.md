# DogBackpacks 1.0 r22

配套基线：Paper 26.3 build 273 / Java 25、Geyser build 1358、CraftEngine 26.12.2 及同版扩展。r22 保留原生挖掘回退。

2026-12-30 插件兼容性修订的源码、构建与回归检查位于 [tools/r22-provider-compat](../../tools/r22-provider-compat/README.md)。本分支原有 `artifacts/` 文件是早一版 r22 归档，**不是**该修订的最新二进制；此次仅同步已核验的补丁源码。新 Paper JAR SHA-256 为 `20338131B82C296C2F46F5FF6D09666C98D8487FC394A57FA165799EE6675486`，其配套基岩扩展与签名资源保持原正式版不变。

安装前备份现有插件及数据，保留服务端自己的库存 journal、世界和网络配置。不要用测试服目录覆盖正式服。以成套发布文件为准，并实际检查双端存取、染色、放置、拾取、背负与挖掘。
