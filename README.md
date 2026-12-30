# DogBackpacks

面向 Paper 生存服务器的精妙背包插件，使用 Java 插件实现背包玩法，并通过 Geyser 和 CraftEngine 支持基岩版玩家。

## 功能

- 六个背包等级（皮革、铜、铁、金、钻石、下界合金），容量 27–81 格。
- 合成升级、染色、重命名、胸甲位穿戴、胸甲融合与拆分。
- 地面放置、挖掘回收、漏斗存取、范围拾取、物品整理及随身唱片。
- Java / 基岩交互与模型适配，可选 Fabric 打印机兼容客户端。
- 对接领地、战域和跨世界库存规则，保留库存事务与数据完整性检查。

## 技术架构

| 组件 | 实现 |
| --- | --- |
| Paper 服务端 | Java 25、Paper API、原生物品与库存交互；[服务端源码](src/paper) |
| 基岩适配 | [Geyser 扩展](src/bedrock)、[桥接代码](src/bedrock-extensions)、CraftEngine 物品与模型映射 |
| 打印机兼容 | [可选 Fabric 客户端及服务端接口](src/printer) |
| 资源与测试 | [可编辑资源](src/assets)、[回归测试](src/test)、[构建工具](tools) |

## 版本与构建

当前维护版本为 1.0 r22。已验证配套：Paper 26.3 build 273 / JDK 25、Geyser build 1358、CraftEngine 26.12.2。

最新兼容性修订通过实际插件 API 和提供者身份验证代替固定版本与类摘要绑定，保留真实权限、库存和资源签名验证。详见 [增量构建与校验](tools/r22-provider-compat/README.md)。

本仓库目前包含可维护源码、历史恢复档案和可复现增量补丁，并非可从空目录独立构建全部运行 JAR 的工程。安装时应使用成套发布文件，不能混用不同版本的 Geyser 扩展、CraftEngine 数据和资源包。第三方资产授权见[说明](src/assets/bedrock/craftengine/NOTICE.txt)。

维护者：enderLuoxh
