# DogWarzone 2.2.9 × DogBackpacks 跨世界传送离线候选

## 根因与修改边界

Paper 26.3 b273 的 CraftPlayer.teleport0 在跨世界且玩家有乘客时直接返回 false，比 PlayerTeleportEvent 更早。DogBackpacks 的背包外观在玩家身上挂 ItemDisplay，原有 TeleportEvent 清理因此来不及。这个关系不是玩家真实背包或胸甲的数据。

只覆盖 DogWarzone 2.2.9 精确输入 4F9E8D1AADEE7834570AEA0B6CD1405D4BCCF8CC854F0CAA2ACE780F3D0C746C 的三个原生调用：战域大厅（异步）、返回家园（异步）、RaidManager 共享传送（同步）。大厅跌落恢复、落地微调和其他插件传送不改。同世界操作不访问适配器、不移除展示。Java 和基岩使用同一 Paper 实体处理，不需要修改 Geyser 或贴图。

适配器从 DogBackpacks 的真实注册监听器上识别 exact MountedBackProjection 和 View 类。只在该玩家唯一乘客为该实例跟踪、且双向实体关系有效的 ItemDisplay 时调用原有 remove；不会碰真实玩家、其他乘客、坐骑、其他展示或物品栏。若有真实乘客，仍交给 Paper 原有处理；若缺失、无法验证或插件版本改变，保留原传送行为。异步未结束时只取消同一玩家被同一投影新挂载的外观实体；原 future、结果、异常和同步 cause 都保留。重叠传送最后结束才恢复。玩家离线、插件关闭会清理内存作用域。

## 离线验证与重建

- 使用 JDK 25、ASM core/tree 9.11.1、已解包的 Paper b273 运行类库和精确 DogWarzone 输入。Paper 服务端版本 JAR 在类路径首位。
- Run-Offline.ps1 只写新建输出目录。示例参数：`-Jdk <jdk25根目录> -DogWarzone <旧版jar> -PaperRuntimeClasspath '<Paper和依赖>' -AsmClasspath '<ASM core;ASM tree>' -DogBackpacks <现有包>,<候选包> -OutputDir <未存在目录>`。
- 构建器验证三个调用点、两个原类改动和其余所有原始 jar 条目字节一致。测试读真实 Paper b273 API、真实旧/新 DogBackpacks 的两份投影类、真实改后的 RaidManager 局部入口；没有启动服务器，不接入生产数据。
- 不触碰生产和本地服目录。服务器实际连接、地图世界跨传和玩家画面仍需要实机；离线通过并不等于已部署。


## 本次 Windows 复验产物

- 只用 `verified/[战域系统]DogWarzone-travel-offline.jar`，SHA-256：`3ADFD257229E4534807BD62386F873412339A3F3DBC4044D42DBEDEE8D488469`。上层临时迭代文件不用于交付。
- 改动的原始条目只有 `cn/dogserver/warzone/platform/WarzonePlatformImpl.class`、`cn/dogserver/warzone/extract/RaidManager.class`；其余 113 项原始条目保持字节一致，另增 8 个 `BackpackTravel` 桥接类文件（包括内部类）。插件描述、已有资源和数据格式不变。
- 真实 `MountedBackProjection.class` SHA-256：`055ABE315F2CDD9A90EB7954AC48FA441FFBA197A82845EC7AE2516FF436AF61`；`MountedBackProjection$View.class` SHA-256：`CDDF5F1D4CE50B44508FED1B78C3BEB16712909955071F1AAD2363EB476818C0`。旧包和最新候选的这两项均吻合。
- 两个 DogBackpacks 输入各通过 33 项断言。覆盖真实 RaidManager 方法的原生原因、返回与票据清理，异步取消/异常/重入，外部乘客、同世界和非主线程的原行为，以及插件监听所有者的一致、不同类加载器和歧义绑定。测试构造空白 RaidManager 不运行它的服务构造器；不启动本地或生产服。大厅和返回家园的旧方法是精确调用点校验，实际地图/玩家联机未验证。
