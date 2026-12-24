# DogBackpacks Bedrock bridge: Release149 / Geyser b1352

这是 Java/Paper 插件的基岩兼容桥源码，不是可直接安装的服务端、模组依赖包或正式服备份。仓库不分发任何 JAR、已合并资源包、CraftEngine CEDATA/缓存、专有 CE 扩展或私人服务器配置。

## 目录
- `src/core`：Release149 实际使用的会话资格、合包握手、背包穿戴、地面拾取显示以及染色预览辅助源码。
- `src/extension-reference`：R8、R10、R15 及融合扩展的保留源码。发布二进制还应用 `SealMobile148`、`SealRelease149` 或严格 Paper 指纹与 ACK 接缝，不能把这个参考目录直接当成成品扩展。
- `src/inherited-reference`：b1344 链继承的旧视觉桥参考。仅供追溯，不代表 b1352 已直接重编译替换这些类；部分更早的继承接缝没有可独立还原的完整源码。
- `tools/java`：可审计的精确字节码接缝、成品合并和拒绝逻辑。`tools/render_sources.py` 仅渲染本地提供的资源身份。
- `tests/source`：核心断言源码选集，附带部分继承夹具接口；完整验收需要独立提供已授权的目标依赖和历史夹具。
- `artifact-inputs.json`：外部前置制品指纹以及已验证成品指纹，不代表这里包含那些文件。

## 外部前置与复建边界

正式候选取用户提供的原版 **Geyser-Spigot 2.12.2-b1352 / 9cab184**，不覆盖新 Geyser 的整类修改。合并时只授权 31 个条目：五个原类逐字节确认旧预像，两处上游重叠只变更相应方法，及新增 24 个内部桥类。仍需要独立获取：
1. [Geyser 官方](https://geysermc.org/download)提供的确切 b1344、b1352 原版运行时，或从完整校验的 b1344 提取指定旧类的稀疏包。需要 JDK 25、Python 3.11+、ASM core/tree 9.11.1 和对应 Geyser 依赖。
2. 受许可访问的旧 1.0.1 基线、Release149 b1344 已校验的 donor、旧桥/扩展配套及真实运行时依赖；旧完整基线目前不由这个源码树独立复建。不能只换 stock b1352 Jar 来推断桥能用。
3. 此项目对应的资源、目标 CE Paper/Bedrock 集成、严格布局 Paper 和配套融合扩展。外部资源、授权下载、现场映射及本机配置必须自行提供；不要使用不明替代文件。Paper `551C…` 只能配本清单中 Fusion `632C…`，不能混入本地历史融合扩展。
4. `*.java.in` 拒绝内置真实部署标识。先根据有权限使用的外部资源生成完整私有 JSON 映射，参考 `artifact-ids.example.json` 及 `artifact-id-usage.json`。给定的值属于自己的构建目录，不应提交。渲染后会得到普通 Java 文件。

示例（输出使用新的本地目录）：

    python tools/render_sources.py --ids ../private-inputs/artifact-ids.json --out ../rendered-release149
    python tools/rebase_b1352.py --old ../private-inputs/original-b1344.jar --new ../private-inputs/original-b1352.jar --donor ../private-inputs/release149-b1344.jar --asm ../private-inputs/asm.jar --asm-tree ../private-inputs/asm-tree.jar --out ../built-release149

第二条命令核验精确外部输入，使用 `javac` 与 `java`（可设置 `JAVA_HOME`），先构建本项目的外科修补器，再比较上游变化并合并。该步骤能否重现已验证 JAR，取决于提供完全相同的外部 donor/JDK；它不会运行游戏或自动下载专有内容。**仅克隆公开仓库不能独立复建 A947 二进制或复刻生产配置**。不要公开私有原始资源、打包结果或玩家数据以解除这一限制。

## 已验证范围

本地隔离参考成品 SHA-256 为 `A947A6D503D51FA4744BEB2F746E5CB0211D8676107769FB24C8ABEB5DBD1319`。两个独立原始预像来源复建字节一致。1,766 项离线断言覆盖原生 Geyser/CE 资源握手、普通六档的队列顺序、错误绑定和错误制品拒绝、CE 菜单和染色预览；不代表新 b1352 已正式上线或所有系统均实机验收。

本阶段资格范围为已认证且未绑定 Java 账号的 Floodgate Win32 / Android 2259，会话需确认同一份合包与 Pocket。安卓仅自己的普通背包；安卓融合、旁观者、其他设备/旧协议和绑定 Java 的特殊身份仍回退既有路径。没有改写背包数据或镜像玩家身份。桌面融合保留单独的严格验证，不默认隐藏未证实的新旧双模型。

归属与许可见 `THIRD-PARTY-NOTICES.md`。
