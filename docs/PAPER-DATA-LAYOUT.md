# Paper 数据布局（R142-r2，离线候选）

现有服从旧版迁移时必须先正常停服并完整备份当前 DogBackpacks 插件目录及 JAR。不能用本地测试服的 key、WAL、迁移记录或 SQLite 代替生产服文件。R142-r2 只迁移路径，不改变背包数据格式、物品 ID、融合签名/验证、区块存档和配置。这是严格布局版；已有服要运行迁移，新装必须首次初始化。

- config.yml 留在 plugins/DogBackpacks 根目录
- data/armor-fusion.key 仍是原始 32 字节，不改内容；运行时只加载，不重新生成
- data/support-drop63/ 继续使用原有 WAL 文件和路径下结构
- data/migrations/directory-migration-105.json 保留旧目录迁移审计记录
- data/layout-v1 记录正在迁移、已就绪、回滚中与已回滚；不清除或篡改世界区块标记

从已备份且关停的服务器根目录执行（java 应为 JDK 25）：

    java -cp <R142-r2.jar> cn.bigblackdog.backpacks.integration.ReleaseDataLayout migrate plugins/DogBackpacks
    java -cp <R142-r2.jar> cn.bigblackdog.backpacks.integration.ReleaseDataLayout verify plugins/DogBackpacks

新服仅在已创建且尚未启动过的干净插件目录执行 init，不向已有服回填钥匙：

    java -cp <R142-r2.jar> cn.bigblackdog.backpacks.integration.ReleaseDataLayout init plugins/DogBackpacks

旧试验目录未被当前 A725 运行代码引用。可选归档必须在迁移核验通过之后，指定同文件系统、服务器插件根目录之外的空专用归档父目录。它只做原子移动，不覆盖既有归档。数据未迁移/归档前不会被删。

    java -cp <R142-r2.jar> cn.bigblackdog.backpacks.integration.ReleaseDataLayout archive-pilot plugins/DogBackpacks backups/dogbackpacks-pilot

若要退回旧 JAR，停服并先用 R142-r2 的同一个工具把 key/WAL/审计记录原子移回旧位置，再更换旧 JAR；不允许直接把旧 JAR 安装到仍为新数据布局的目录。当工具提示双份或缺失，不得覆盖或生成新 key；保持停服并核对备份。同时把基岩融合桥退回和旧 Paper 完全匹配的版本。已单独归档的 pilot 不会自动恢复。原子移动要求同文件系统且支持 ATOMIC_MOVE，不回退到复制后删除。

    java -cp <R142-r2.jar> cn.bigblackdog.backpacks.integration.ReleaseDataLayout rollback plugins/DogBackpacks

构建使用本仓库 tools/Build-PaperDataLayout142.ps1，输入当前精确 A725 基线 JAR、ASM 9.11.1 与 JDK 25，不依赖旧候选目录。正式候选 SHA-256：551C944E68471263CC1F96385E280BB84215882BF347270D51914CEE45C87310。完全重建依赖 JDK 和 ZIP 实现，先核对实物 SHA 与配套融合桥所钉住的 ArmorFusion 字节。
