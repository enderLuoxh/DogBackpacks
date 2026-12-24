> **Current source:** read [src](../src/README.md). The original paths below are retained as historical provenance, not build inputs.

# 源码来源

server/src/revisions 按来源存放，不能全部同时编译。版本指纹优先于文件修改时间。

| 活跃功能 | 来源 |
|---|---|
| 地面及随身投影优化 | server/src/revisions/projection-126 |
| 范围拾取原生、恢复 | range-125、range-circuit-126、range-final-128 |
| 读取重入修复 | range-reentry-r4 |
| 漏斗原生放置及后继修复 | hopper-126、hopper-cap-127 |
| 基岩 .128 资源指纹 | ground-entry-128 |
| 打印机 v2/v3 | printer-compat/server/src |
| 染色图标索引 | bedrock-bridge/dye-icon-128 |

initial-native-54 是历史基础，不是能单独编译成完整 .128 的工作树。range-final-128 记录了提前拾取写成默认值的对应改动。历史脚本用 .reference.txt 标记，只为追溯；它们有特定历史基线和本地目录，不能直接对现役服务器运行。

锁文件包含依赖的官方来源和校验值，不含游戏文件、账号凭据或第三方模组二进制。生产版源码重建和实际客户端握手是单独验证项。
