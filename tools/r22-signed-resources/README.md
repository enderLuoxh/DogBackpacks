# r22 管理员签名资源兼容（Geyser）

已运行的正式 Geyser 扩展 C1D534B4AD0033FF893D51AD686C15E8F83B516E4365D62F2E0DA0E9C2744B89 包含以下兼容逻辑：

- 独立管理员控制的 Ed25519 公钥验证发布清单、CraftEngine 数据和实际客户端资源包。
- 在受信任资源包内替换六种自有背包穿戴模型，要求原始客户端 manifest 的 header 和 module 均为 1.0.1，提高至 1.0.3；不改变其它内容。

这些文件从本地自有 r22 签名资源源码与已运行 JAR 对照整理。其中 UnifiedAttachables 从现有源文件对照已运行类打印的 JVM 指令恢复；采用同版 JDK 25 实测重建得到与正式版完全一致的 SHA-256（C1D534B4AD0033FF893D51AD686C15E8F83B516E4365D62F2E0DA0E9C2744B89），17 个 JAR 文件条目内容均一致。合成资源测试对正式版和恢复源码均通过。

本目录只提交自有源文件与合成测试，不包含正式服资源包、信任公钥、签名清单、私钥、JAR、玩家数据或服务器配置。

## 构建

以 release/r22 中的原扩展（SHA-256 87CFED998AB9AF4015FE3A2871099D76ACB890A76380DD61E48DE710F3CD7F3C）为输入，使用现有 Paper/Geyser 环境中的 JDK 25、Geyser API 和 ASM 9.11.1，执行：

```powershell
./Build-Geyser.ps1 -InputJar <原r22扩展> -GeyserJar <官方Geyser b1358> -AsmJar <asm-9.11.1.jar> -AsmTreeJar <asm-tree-9.11.1.jar> -JavaHome <JDK25> -OutputJar <新扩展>
```

脚本只生成新文件、运行合成 manifest 检查，不替换服务器正在运行的 JAR。

Paper 配对包的最新提供者适配见 [r22-provider-compat](../r22-provider-compat/README.md)，两者的编译输入不可混用。
