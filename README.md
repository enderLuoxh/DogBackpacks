# DogBackpacks 1.0 公测候选

大黑狗服的 Java／基岩互通背包。服务端验证基线为 Paper 26.3、JDK 25。普通 Java 玩家不需要模组；可选的 Java Fabric 打印机取料配套模组是 **0.2.2**。基岩版走 Geyser、CraftEngine 兼容层和服务端下发的资源包，不是 Fabric 模组。

**这是公测源码交接，不是已验收的一键生产包。** 1.0 候选继承已核对的本地 .128，只改插件元数据版本号。不包含已回退的 .129 穿戴染色试验；没有部署到生产服。

## 目录

| 路径 | 内容 |
|---|---|
| [server/src/](server/src/) | 服务端 Java 源码，按来源修订分段 |
| [server/tests/](server/tests/) | 主要离线回归用例 |
| [server/overlay-recipes/](server/overlay-recipes/) | 历史覆盖层、校验及改动说明 |
| [printer-compat/](printer-compat/) | 客户端 src、四个打印机分支、服务端桥源码、21 组目标依赖锁 |
| [bedrock-bridge/](bedrock-bridge/) | 自有 CraftEngine 配置、基岩资源、Geyser 兼容补丁源码与验证 |
| [resources/editable/](resources/editable/) | 可编辑原画与模型、许可、署名与来源记录 |
| [docs/](docs/) | 公测步骤、构建边界和版本说明 |

## 当前状态

- **本地真机确认**：普通漏斗持续从背包抽取，核对样品数量守恒；基岩染色后物品图标不再空白。Java 和基岩都能连本地服。
- **离线通过，不等于真机验收**：范围拾取与恢复、漏斗反向输入、锻造拆包，以及免打开背包的打印机三种取料状态。21 个 0.2.2 客户端构建已核对指纹，未全量实机验证。
- **未完成或暂停**：基岩包身／饰边独立显示、穿戴双端同等表现、生产负载压测、异常断电恢复及独立数据目录迁移。

## 构建

使用 PowerShell 7 和 JDK 25。服务端源按来源保留；当前发行物由锁定的历史基线和多层补丁构成。**还不能仅凭一次 checkout 从零重建整个 .128**，不能把 server/src 下各个历史修订一起编译。

如果已有精确 .128 基线，下面的脚本只生成一个新候选文件，不操作任何服务器：

    pwsh -File ./tools/Build-1.0-VersionOnly.ps1 -InputJar <已校验的.128基线.jar> -OutputJar <新的输出文件.jar>

脚本检查基线 SHA-256、逐包对比除 plugin.yml 以外的所有文件并验证版本为 1.0。已有基线、1.0 候选、客户端 21 个 JAR 与本地配套快照留在维护者本机，未推送到源代码库。

客户端：参考 [printer-compat/README.md](printer-compat/README.md)，按目标 Minecraft 版本和打印机分支调用矩阵脚本。每个实例仅装一个匹配的 0.2.2 配套包。核对过的首选实机组合为 Java 26.4、Fabric 0.20.1、Sakura 打印机 3.2.3；其他版本不可据此宣称已真机通过。

## 公测

[生产服公测、打印机白名单试用和回退](docs/PUBLIC-TEST.md)。[源码与现行包的对应关系](docs/SOURCES.md)。[素材许可与来源](resources/README.md)。

不收录服务器配置、玩家数据、世界、数据库、日志、密钥或完整的第三方运行包。维护者：enderLuoxh。
