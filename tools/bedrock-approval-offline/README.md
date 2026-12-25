# 基岩互通互证 155：独立批准，按用途验兼容

本工具只改公测 Geyser 原有 BedrockRelease149 的 executable role 检查方式，Paper/Fusion/CE/资源包均不重新打包。适用于同一台 Paper 主机内的指定 Geyser-Spigot 组合。不是签名方案，不是通用 Geyser 更新器。

## 不再硬绑定整包版本，但仍逐份确认整包

- 原先 Geyser 内嵌两份可执行文件的整包摘要；Paper 或 Fusion 的无关改动也必须重封 Geyser。155 改为由服主分别批准每份 Geyser、Paper、Fusion 下载/构建件的完整 SHA-256。即使只改了说明或未使用的类，没有更新该份文件的**受信批准**也不会生效。不会从输入文件读取“自我批准”，也没有旧硬编码摘要兜底放行。
- 生产正式启动命令中分别设置 `-Ddogbackpacks.release149.approved.geyser=<审核后的完整摘要>`、`-Ddogbackpacks.release149.approved.paper=<审核后>`、`-Ddogbackpacks.release149.approved.fusion=<审核后>`。保留原来的 `-Ddogbackpacks.release149.paper=<实际绝对路径>`、`-Ddogbackpacks.release149.fusion=<实际绝对路径>`。这些值只从 JVM 的启动参数读取；插件运行时的 System.setProperty、产物自带文本和外部下载页不能提供批准。缺少、格式错误、重复、路径不符合实际加载文件，一律关闭。
- 启动之前必须用独立可信的 CheckApproved155 核对六个完整文件，详见末尾操作步骤。
- 155 在互通许可入口还通过实际 CodeSource 核对 Geyser 自身、Paper 的 DogBackpacks 主类和 Fusion 扩展的实际来源。声明路径指向一个合规文件、实际却从另一处加载，仍拒绝。必须停服替换/更新批准值后重新启动，不支持热替换；运行目录和写权限仍应由可信操作员控制。

## 保留的兼容、身份和资源关卡

- 33 个用途见证：Geyser 协议会话、资源包 ACK、载体标记、原生穿戴及创造模式请求的关键实现；Paper 原有六个见证和直接涉及穿戴投影、融合组件、背包头/配色的类；Fusion 扩展入口、加载声明、原生观察器和载体/签收类。原有 PaperFused 实际类加载器检查仍生效。若改了其中一个有用途的类，不能仅给整 JAR 新批条；需要独立审核兼容并重封见证。这一版仍保守地把 DogBackpacks 主启动类算进现有观察器的见证。
- CE 扩展、CE 数据、合并 Common 仍用原有完整摘要。Common/Pocket、装扮包等原有 UUID、版本、优先级、真实发包和 ACK 校验不变。2259 Windows/Android、Floodgate、XUID 与 Java UUID 对照、会话状态及事件线程、外观载体标记、Fusion 签名/身份/颜色/权限都不变。失败保持原生兜底。
- 构建工具只接受三个精确基线：Geyser `882E66FF09FC9BC5287C56C09FF6311B0DBC5330616FF1DC7AE4E06823813E1C`，Paper `F04A0C556B17B7BE84889870590EDD700D1B8DE1432EE4BB665F226BCE8438DD`，Fusion `F7BA139C1A0977D27070A377CD498DA08D1CE3221D68F5C425256A88759CFDE9`。此前的精准输入构建工具不变。新候选仅改一个类里的一个方法，增加三个适配类和一个内置见证清单。

## 离线重建与限制

使用 JDK 25、ASM 9.11.1 core/tree、Paper b273 已解包运行类路径（服务端 JAR 在前）。`Run-Offline155.ps1` 要求上述三件、不同旧 Paper、现用 CE 扩展/数据/Common 以及一个不存在的输出目录；代码审计/测试所用自动计算的 SHA 只在隔离夹具中使用，不会生成生产批准配置、不装包、不启动服务器。

离线覆盖：仅修改未被引用的类/注释并更新该单件受信批准后，另一件保持不变也通过；旧批准仍挡未授权的相同改动；即使批准整包，旧 Paper 的必需类和缺失 Fusion/Geyser 关键见证仍被拒绝；动态属性不能提供批准，真实 Java CodeSource 需匹配；不改变 CE/Common 检查。完整启服后的 Geyser 资源握手和 Windows/Android 实机仍未验证。


## 启动前核对（仅离线演练）

用独立可信工具的 classpath（不要把候选 Geyser/Paper/Fusion JAR 放入其中）运行：

```
java -cp <trusted-tools> CheckApproved155 --plan <absolute-trusted-approved.tsv> <absolute-new-java.args>
```

TSV 无表头，共六行，每行是 `角色<TAB>文件绝对路径<TAB>审核后固定的 SHA-256`。角色是 `geyser`、`paper`、`fusion`、`ceExtension`、`ceData`、`common`，每个恰好出现一次且不得指向同一个文件。CE 扩展、数据及 Common 同时必须匹配原版本的固定值，不能只改清单就换掉。使用该工具的独立工作目录；清单不能从现有待加载文件自动生成，且只有可信操作员能修改。核对通过且输出文件原先不存在时工具才创建一份含九个参数的 Java argfile（六条规范路径、三条可执行 JAR 批准摘要）。失败必须终止，不得使用上次生成的文件绕过当次核对。

若未来明确授权上线，可信启动器须先通过当次校验，再把 `@<absolute-new-java.args>` 作为 JVM 参数（放在 `-jar` 之前）交给 Java，不要 shell eval 或重读不可信启动配置。在预检到冷启动、运行期间，清单、输出目录与部署文件应均由可信操作员独占写入，运行账户仅可读；不支持热替换。当下没有修改任何正式启动配置，也没有验证实服注册表或手机进服资源包回执。


### 离线验证结果

Windows + JDK 25 离线验证通过：25 项兼容/完整性检查、6 项真实 JVM 参数及实际 CodeSource 检查、5 项预检拒绝检查。干运行仅生成参数文件；参数文件采用 Java 启动器本机编码（同一 JDK 和环境执行校验与启动），已验证兼容包含中文的 Windows CE 扩展文件名；可信清单始终为 UTF-8。完整重建保留 21,023 个既有 Geyser 条目，只改一个入口类，新增三个辅助类和一份包含 33 个见证条目的清单。离线候选 SHA-256：`2C48BF6F99CF0991289C84DE1B23E4A879E7D1DC1328E514327A603C6281E4A9`。最终启动器绑定、真实 Geyser 注册表以及 Windows/Android 实机均未运行。
