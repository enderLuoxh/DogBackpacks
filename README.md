# DogBackpacks

大黑狗服务器的 Paper 精妙背包插件，支持 Java 与基岩版互通。

**当前版本：1.0-r22-Java25-Paper26.3-build273-Geyserb1358-CraftEngine26.12.2**

## 主要功能

| 分类 | 功能 |
| --- | --- |
| 背包 | 六个等级，容量 27–81 格，合成升级、染色、重命名 |
| 穿戴 | 胸甲位穿戴，胸甲融合与拆分 |
| 存取 | 地面放置、挖掘回收、漏斗存取、范围拾取、物品整理、随身唱片 |
| 跨端 | Java 与基岩版交互、模型适配、可选 Fabric 打印机兼容 |
| 集成 | 领地、战域、跨世界库存规则与库存事务 |

## 技术架构

- **服务端**：Paper API、原生物品与库存交互。
- **基岩适配**：Geyser 扩展、CraftEngine 物品与模型映射。
- **客户端**：可选 Fabric 打印机兼容接口。

## 使用

本插件为大黑狗服务器客制化开发，不建议直接用于其他服务器。服务端、Geyser 扩展、CraftEngine 数据与资源包须成套使用。

## 开发与构建

[增量构建与校验](tools/r22-provider-compat/README.md)。当前仓库包含自有源码、历史恢复档案和可复现增量补丁，不能从空目录独立构建完整运行包。

| 目录 | 内容 |
| --- | --- |
| [src/paper](src/paper) | Paper 服务端 |
| [src/bedrock](src/bedrock) / [src/bedrock-extensions](src/bedrock-extensions) | 基岩映射及扩展 |
| [src/printer](src/printer) | 打印机兼容 |
| [src/assets](src/assets) / [src/test](src/test) / [tools](tools) | 资源、测试、构建工具 |

第三方资源署名见 [NOTICE](src/assets/bedrock/craftengine/NOTICE.txt)。

## 开源协议

开发者：enderLuoxh。自有原创代码使用 [MIT](LICENSE)，第三方素材与代码保留原授权，见 [NOTICE](NOTICE.md)。
