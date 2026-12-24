# DogBackpacks 1.0

精妙背包是面向 Paper 26.3 的背包插件，提供六档容量、合成和锻造、胸位穿戴、融合胸甲、地面背包和模块。基岩端通过 Geyser 与 CraftEngine 互通；打印机使用可选 Fabric 客户端伴侣，不是 Paper 插件。

## 源码目录

| 目录 | 内容 |
| --- | --- |
| [src/paper](src/paper) | Paper 服务端可维护源码、数据布局迁移和逐版恢复档案 |
| [src/bedrock](src/bedrock) 与 [src/bedrock-extensions](src/bedrock-extensions) | Geyser 适配、穿戴与配方预览；[新版 Release149](src/bedrock/release149/README.md) 基于上游 b1352/9cab184 |
| [src/printer](src/printer) | 打印机客户端、服务端入口和兼容构建 |
| [src/assets](src/assets) | Java 和基岩的可编辑资源、CraftEngine 注册定义及各自许可 |
| [src/test](src/test)、[tools](tools) | 回归用例、增量构建和校验工具 |

## 构建边界

- 这是**源码交付，不是一个可从空目录独立重建全部运行 JAR 的发行包**。Paper 1.0 的严格数据目录版本是对已验证 A725 二进制基线的增量构建；部分早期源码只在恢复目录，不能整体混编。A725 本体和非公开运行依赖不在 Git 里。
- Paper 增量需要 JDK 25、ASM 和精确的 A725 输入，见 [数据迁移及回滚](docs/PAPER-DATA-LAYOUT.md) 与 [Build-PaperDataLayout142.ps1](tools/Build-PaperDataLayout142.ps1)。b1352 源码按配套章节逐项说明前置依赖；不要用旧版 Geyser、CE 映射或扩展随意拼装。
- 基岩客户端不会手动选多个包：服务端采用一个 Common 包，加由 CE 按实际协议和物品映射生成的 Pocket UI 包。Java 资源仍单独发送；不要把任一测试服缓存当成正式发布物。
- 1.0 / b1352 已做离线及服务器侧启动校验，不能据此宣称所有设备或真实打印通过。桌面和 Android 的普通背包是重点公测范围；安卓融合、其他协议和旁观视角不算验收通过。详见 [公测说明](docs/PUBLIC-TEST.md)。

仓库不含运行 JAR、正式服配置、资源直链、玩家数据、世界、WAL、密钥、回滚备份或生产完整资源包。纸面/桥接的第三方许可按相应目录保留；历史背包美术授权见 [资源说明](src/assets/bedrock/craftengine/NOTICE.txt)。

维护者：enderLuoxh
