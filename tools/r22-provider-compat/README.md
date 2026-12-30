# r22 插件兼容性修订

以已经运行并校验的 r22 Paper JAR 为输入，替换活动集成路径中写死的插件版本与类摘要判断。保留 Java/Bukkit API 形状校验、实际提供者身份、领地和战域权限、库存规则以及管理员签名的资源分发。没有修改第三方插件、基岩扩展或资源内容。

| 项目 | SHA-256 |
| --- | --- |
| 正式基线 Paper JAR | `6AFEE673213B8D178FBE47FB840929A5DFDB1F48EB31F7B327544B4E8ACC7778` |
| 修订输出 Paper JAR | `20338131B82C296C2F46F5FF6D09666C98D8487FC394A57FA165799EE6675486` |

## 构建

需要 JDK 25、Paper 26.3 build 273 的启动 JAR 和已下载的依赖，以及上表精确输入 JAR（不随本补丁分发）。下列命令从本目录运行，路径替换为本地实际位置。

```powershell
./Rebuild.ps1 -InputJar <baseline.jar> -OutputJar <candidate.jar> -WorkDir <work> -PaperHome <paper-server> -JavaHome <jdk25>
```

验证工具需要现有测试服的 Residence、DogWarzone JAR 及一套管理员签名的资源测试夹具（公开验证密钥、发布清单与对应的 CE / Java 资源；不需要签名私钥）。建议只在独立临时工作目录执行。

```powershell
./Verify.ps1 -CandidateJar <candidate.jar> -ResidenceJar <residence.jar> -WarzoneJar <warzone.jar> -FixtureDir <fixtures> -JavaPack <pack.zip> -WorkDir <verify-work> -PaperHome <paper-server> -JavaHome <jdk25>
```

## 验证结果

- 使用原正式基线重建产生完全相同的输出 SHA-256。
- 485 个 JAR 条目未改，12 个条目变化；变化的类中 157 个方法保持原样。
- 24 项插件提供者/权限接口检查、19 项签名资源完整性检查通过。
- 基于原 JAR 的增量修订，不是完整源码重写；旧版未启用路径及 Paper 原生接口仍具有各自的兼容边界。
- 不包含第三方 JAR、生产资源包、签名私钥、服务器配置或玩家数据。
