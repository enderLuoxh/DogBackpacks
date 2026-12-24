# 单一源码树

日常维护从此目录开始。根目录的旧模块 README 仅作导航，不再维护第二份源码。

- paper/：数据布局迁移和 Paper 服务端可维护源码。paper/recovery/revisions/ 是各阶段恢复档案，不可直接覆盖当前插件。
- bedrock/ 与 bedrock-extensions/：Geyser 互通、普通背包与融合渲染、配方预览。[新版 b1352 / Release149](bedrock/release149/README.md) 与早期本地基线分开标注。
- printer/：Fabric 客户端桥、服务端接口和构建输入说明；客户端和服务端不可互换。
- assets/：Java 与基岩的可编辑源资源。可编辑 ZIP 是历史美术/模型源，不是运行资源包。
- build-support/、test/：增量构建支撑、离线用例。

精确运行制品可能需要未随仓库分发的、已锁定指纹的外部二进制。不要拿恢复档案假充完整构建源码。
