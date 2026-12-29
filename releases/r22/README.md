# DogBackpacks 1.0 r22

正式服更新用版本，来自通过本地 Java / 基岩验收后回滚确认的 r22。不是 r23；保留 r22 的原生挖掘回退。此发布未改动在线服务器。

- 配套测试环境：Paper 26.3 build 273 / Java 25、官方 Geyser build 1358、CraftEngine 26.12.2 及其同版 Geyser 扩展。不要把旧版 Geyser 或旧版 CraftEngine 扩展与本包混搭。
- 安装时备份现有插件、日志数据库和资源配置，保留正式服自己的库存 journal 路径、世界名、证书、光环包及网络配置；不要用测试服目录覆盖正式服。
- 同步替换 Paper 的 DogBackpacks JAR、自有 Geyser 扩展及匹配的 CraftEngine 数据，再完整重启。Java 合并资源包仍为精妙背包＋农夫乐事，光环不在其中。如更换 Java 下载链接，SHA-1 为 dc2618417e5091f9e9a661b00ab671ca7a17e5e1。
- GitHub 包含自有插件、背包资源/配置和可确认的 r22 代码补丁。source 为补丁与回归样例，不是独立构建的全量仓库。第三方插件、未核实可公开再分发的合并资源包与 CraftEngine 数据不提交；后两项在本地正式服部署包，须与 JAR 配对。
- 部署后以 Java 与基岩实际登录为准；检查存取、染色、放置、掉落、背负、客户端裂纹及挖掘。
