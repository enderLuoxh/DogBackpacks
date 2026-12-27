# 背包客户端：视角修正 + 打印机兼容 0.3.0

只装本目录的 `[背包客户端]DogBackpacks-View-Printer-Fabric-0.3.0.jar`。SHA-256：`2BB995C9B2E36A2198730B3B28875E15A5E9CC4994E2690F9958059A1490721E`。

- 放进 **Java 客户端**对应实例的 mods，不放服务端。先把旧自研 `DogBackpacks-SelfView` 和 `DogBackpacks-Printer-Companion` 移到 mods 外；不要同新版并存。保留原版 Fabric、Litematica、MaLiLib 和你本来使用的打印机。
- Fabric Loader 至少 0.20.1。Minecraft 1.21.x 用 Java 21，26.x 用 Java 25，按对应游戏推荐版本配。只用视角不需要 Fabric API；打印机还要本版本 Fabric API 中的联网模块、原版打印机及依赖，以及服务器已经允许的背包打印机桥。
- 第一人称只隐藏**自己的穿戴背包模型**；F5 两个视角、看别人、手持和地上的包不主动改。判断同时要求摄像机属于本机玩家、第一人称、该 ItemDisplay 真挂在玩家身上、模型键正好是六级背包之一。没有用显示名称、普通物品 ID、颜色或近似位置猜测。经 Via 连接老端时还取决于服务器发出的 ItemDisplay 与模型键是否被完整转发。

## 涵盖版本

版本范围按 2026-12-26 [Mojang 正式发布列表](https://piston-meta.mojang.com/mc/game/version_manifest_v2.json) 与 [Fabric Meta](https://meta.fabricmc.net/v2/versions/game) 交叉，不包含快照、未来版本或不同加载器。1.21.x 按 Fabric Intermediary，26.x 按 Mojang 原版命名，符合 [Fabric 映射迁移说明](https://docs.fabricmc.net/develop/porting/mappings/)。

| Minecraft | 启动 ABI | 第一人称视角 | 自研打印机兼容 |
|---|---|---|---|
| 1.21、1.21.1 | Java 21 / Intermediary | JAR 能冷载；不改画面（见下） | 不启用 |
| 1.21.2、1.21.3 | Java 21 / Intermediary，实体渲染判定 `class_897.method_3933(Entity,Frustum,DDD)Z` | 支持路径已验实际签名和 Mixin 冷加载 | 不启用 |
| 1.21.4、1.21.5、1.21.6、1.21.7、1.21.8、1.21.9、1.21.10、1.21.11 | Java 21 / Intermediary，显示渲染状态 `class_8138$class_8140.method_62408(...,class_10038,F)V` | 支持路径已验实际签名和 Mixin 冷加载 | 不启用 |
| 26.1、26.1.1、26.1.2、26.2、26.3、26.4、26.4.1 | Java 25 / Mojang 原名，`DisplayRenderer$ItemDisplayRenderer.extractRenderState(ItemDisplay,ItemDisplayEntityRenderState,float)` | 支持路径已验实际签名和 Mixin 冷加载 | 仅继续启用原先匹配的四类打印机与签名，见下 |

1.21、1.21.1 没有 [1.21.2 新增的 item_model 组件](https://www.minecraft.net/en-us/article/minecraft-java-edition-1-21-2)。从当前实际背包服务端投影视觉物品生成流程复查：它创建全新的底物再添加精确模型键，染色只维护颜色，不设置可作身份判据的独占整数 CMD 或背包库存识别标签。[ViaBackwards 官方说明](https://viaversion.atlassian.net/wiki/spaces/VIAVERSION/pages/1418133529/ViaBackwards%2BConfiguration)只会转换已存在的首个 CMD float，不会补出这个背包独有的标记。这两版不以颜色或错误的旧物品 ID 代替。

打印机仍是现有封闭表中的 21 个游戏×打印机系列配对、共 23 条精确 upstream 签名：
- Sakura、4th：26.1、26.1.1、26.1.2、26.2、26.3、26.4、26.4.1。
- K1nse：26.1、26.1.1、26.1.2、26.2、26.3。
- JohnMuyuan：26.1.2、26.3。

上表不是“支持该系列的所有 JAR”。细分版本标签、目标类指纹、发行 ID 见 `ROUTES-PROVENANCE.json`。遇到不匹配、无 API 或没有唯一的打印机，兼容层不注册渠道/不改第三方。视角仍按独立路线运行。现有物品栏、独立穿戴、融合胸甲路由字节完全继承原 universal；新包不改变打印机放置、扣料或背包权限流程。四个自研 Mixin 只是用相同源码编为 Java 21 classfile，使共享 Mixin 文件可安全被早期客户端解析；原始 3P JAR 不打包、不更改。

## 已验与待验

- 官方客户端 SHA 与类文件 ABI：19 个稳定版核对，17 个有安全视角签名；另 2 个无判据，故意不启用。
- 独立 Fabric Knot 冷验：19 版用真实 Fabric Loader 0.20.1 和应有 JVM 加载。其中 17 版观察到目标类实际加入本模组 Mixin，1.21/1.21.1 正常加载且不挂视角/打印机。没有调用 Minecraft.main、没有开窗口。
- 26.4 独立冷验：安装精确匹配 Sakura 3.2.3、Litematica 0.30.0、MaLiLib 0.31.0、对应 Fabric API 的原件，确认运行时同时对真实渲染类、打印机 Guide 两个目标应用 Mixin。
- 512 项视角/分支逻辑；217 项打印机配对、指纹和失败关闭逻辑通过。没进入真实 Minecraft 或连接服务器，没让打印机实际取料；其他配对的动态 Mixin 和真实取料没有因这一次打包就算验收。

真实验收：26.4 Fabric 优先。在测试服穿包后用第一人称转向、低头，应看不见自己穿戴模型；F5 正面/背面均显示。另一客户端应该能看见你的包，手持、地上模型不变。再用已获准的打印机任务分别将材料放在物品栏、独立穿戴包、融合胸甲包，核对是否正常取料、数量正确，无其他改动。关闭打印机或移除/不匹配依赖，仅打印机兼容应停止，不影响视角及进游戏。

复现：`Build-Client.ps1` 以上一版自研 universal SHA 固定输入，`verify_abi.py` 校验现存 Mojang 客户端和映射签名，`generate_mixins.py` 按 ABI 生成三个按版本隔离的自研 Mixin 分支；编译根入口、Mixin 和选择器使用 --release 21。`ColdKnot.java` 和 `Run-Cold.ps1` 是本地验收入口。第三方游戏或依赖不是交付物。没有改现有游戏实例、服务端或 Git。

## 源码复现入口

本目录同步自研源码、精确路线表和验收入口，不包含游戏或任何依赖 JAR。构建需要 JDK 25、Python 3.11+ 和本机合法取得的依赖。
`Build-Client.ps1` 的 `UniversalJar` 为 SHA-256 固定的旧自研 universal 成品，`MinecraftJar` 和 `PrinterFixtureJar` 是原件，`CompileDependencies` 传 Fabric Loader、Mixin、ASM/ASM Tree、MixinExtras 和 Brigadier 的 JAR 路径。默认使用已核对的 ABI 快照重新生成路线；传 `-RecheckAbi` 前先准备 `abi-input`，如通过 `Fetch-Abi.ps1` 加载 Mojang 官方发布清单保存到未入库的 `metadata/mojang.json` 后拉取版本原件。
`Run-Cold.ps1` 需指定库目录、JDK 25 和目标游戏 JDK；打印机冷验把四个未修改的本地实例依赖放进未入库的 `printer-fixtures`，不在 GitHub 分发。
