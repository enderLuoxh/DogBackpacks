# 多处显示背包：装备槽与渲染排查

公测截图：左边头盔、胸甲与右边副手格都是背包图标，角色预览的双手也像各持一包。截图没有权威槽快照，也没有能确认客户端与控制布局的版本信息，不能凭外观判定复制、错槽或资源包残像。

## 精确制品核对

| 位置 | Paper/Bukkit 实体物品栏 | Java 玩家菜单 raw slot / Geyser 玩家物品栏 | 基岩容器与索引 |
|---|---:|---:|---|
| 头盔 | 39 | 5 | ARMOR:0 |
| 胸甲 | 38 | 6 | ARMOR:1 |
| 副手 | 40 | 45 | OFFHAND:1 |
| 主手 | 当前快捷栏 0–8 | 36 + 当前选中快捷栏 | HOTBAR:0–8 |

- 精确 Paper 551C 和 Paper 150 的 Bukkit 个人背包 raw slot 转换一致。三个独立包可以分别在主手、胸甲、副手，两只手的普通包可共用同一贴图，实例仍不同；手持开包不写头盔、副手或胸位。将真正相同实例放到主手、副手时，开包拒绝。普通包的穿戴部件只指定胸槽。
- 官方 Geyser b1352 的 `JavaSetPlayerInventoryTranslator.toMenuSlot` 与 `PlayerInventoryTranslator` 双向映射符合上表。`PlayerInventory.getEquipment()` 独立读取头、胸、副手、腿和靴格；主手取选中快捷栏而不是副手。`JavaSetEquipmentTranslator` 按装备槽枚举更新各位置；普通背包不是 `LivingEntity.updateArmor` 里头胸互换的旗帜特例。
- 仓库中旧投影 `MountedBackProjection` 的模型与基岩 `NativeOrdinary140` / 融合外观是不同显示层。普通基岩观察器从菜单胸槽 6 读取真实装备，再发送外观属性；`WearNative138` 遮罩匹配已确认的独立载体，不写玩家物品栏。较早的 `WearBody118` 过滤的是确认静默的载体运行 ID，也不是按头胸格改写图标。
- 各槽渲染独立不代表同款外形就是同一个包。胸位显示会使用已批准基岩资源包的 attachable；仓库生成脚本可审查，未经实际客户端使用的精确 Common/Pocket 和已改版 CE 映射，不从源模板推断本截图就是 attachable、界面索引或缓存问题。本轮没有凭截图改资源包、强制隐藏图标或删玩家物品。

## 最小实机复现

在隔离验收环境使用空白角色、允许的正式候选资源，不使用真实玩家存档。各步分别测关闭物品栏的第三人称与打开物品栏的角色预览：

1. 普通铁头盔 + 主手单只蓝背包，胸槽、副手留空。Paper 记录四槽中的物品种类和实例是否相同，不必导出或分享完整 NBT。两种视图不能把蓝包送到头、胸或副手。
2. 用潜行对空把蓝包穿到胸槽；主手、副手留空。胸背外观可以存在，两个手持模型都应消失，头盔不变。
3. 加入独立橙包到主手；如果对应客户端允许副手持包，再加入另一只绿色包到副手。每次只移除一只，核对对应图标和模型消失；不要把三只包的相同贴图当作复制。
4. 一旦复现，同时记录 Paper 槽、Geyser 玩家菜单槽与发往该客户端的容器更新、装备包或外观属性，再看预览和第三人称。只报告槽号、颜色/类型和“相同/不同”，避免记录真实物品内容。Paper 已有重复实例则查服务端写入；Paper 正确但桥接包槽错误则查对应转换；两端数据正确但视图错误才查资源、客户端缓存或显示层。

`tools/Verify-EquipmentSlots150.sh` 在固定 b1352 JAR 上执行上述纯索引方法并核查确切装备 getter；`tools/Verify-Paper150.sh` 复测 Paper 的真实物品组件、槽位和独立/重复实例。两个脚本不启动服务，也不能代替 Windows/Android 验收。

## 第三方真实头盔写入：EssentialsX

已核对 EssentialsX 2.22.1-dev+27-e70bdb8 的 [Commandhat](https://github.com/EssentialsX/Essentials/blob/e70bdb8/Essentials/src/main/java/com/earth2me/essentials/commands/Commandhat.java) 和 [命令别名](https://github.com/EssentialsX/Essentials/blob/e70bdb8/Essentials/src/main/resources/plugin.yml#L193-L196)：它可以把零耐久的主手物品直接写入头盔位，不经过普通物品栏点击。Paper b273 的 CraftInventoryPlayer.setHelmet 最终直接写 EntityEquipment；PlayerSwapWithEquipmentSlotEvent 只覆盖原版物品自身的交换流程，装备变化通知本身不能取消。离线已用真实 Paper 装备结构确认：直接写入可接受明明标为胸位的物品。**这是一个确认存在的入口，不是旧截图来源的证明。**

适配仅绑定上述精确 EssentialsX 版本的真实 essentials:hat Bukkit PluginCommand，且所有权与原始执行器都必须匹配。其已知别名或命名空间路由还必须解析到同一对象；普通物品、取下旧帽子、其他插件原有的替代命令、补全和控制台行为继续交给原处理器。只拒绝把主手 DogBackpacks 普通包或融合胸甲戴到头上，不修改当前物品，不处理历史装备和其他插件直接写槽。禁用时只回退仍由自己持有的执行器。实际服务器仍需验证插件绑定和操作；基岩多重图标的网络原因仍未确认。
