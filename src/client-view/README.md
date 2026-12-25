# DogBackpacks Java 第一人称视图

独立、可选的 Fabric 客户端模组，不要求打印机、Fabric API 或任何服务器插件消息。只在本地玩家是镜头主体、使用第一人称、且正渲染附着到自己身上的实际 DogBackpacks 投影时不绘制这个投影。第三人称（前、后）、旁观他人、手持、背包物品栏、盔甲架和基岩版行为不变。

纯服务器或普通资源包无法区分原版 Java 客户端的 F5 视角：镜头模式保存在客户端 Options，本投影传给 item model 的是非 LivingEntity 的 ItemDisplay，而非穿戴者。服务端原有的 hide-own-model 会把自己三种视角的模型一起隐藏，并非本修复。

目标只声明 Java 26.3、26.4 与 Fabric Loader 0.20.1+，Java 25。此处不包含 Minecraft、Fabric 或其他第三方二进制文件。
