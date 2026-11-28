# Applied Agristics 1.4.1

## 中文

应用农业 1.4.1 是 Minecraft 1.21.1 NeoForge 修复版，重点改善旧存档和模组作物兼容。

- 修复缺少原生长树定义的模组树苗可能导致进世界失败的问题。无效的土壤或掉落表定义会被跳过，机器会尝试下一条可用规则。
- 单种作物收获失败时暂停对应任务，释放占用的种子并保留已支付的进度。阵列中的其他作物可以继续运行。
- 种子仓、种植机和 JEI 使用统一的服务端作物识别。普通作物使用稳定的主产物作为库存目标，通用树苗的预览与生产使用同一个树干来源。
- 修正 Botany Pots 的配方回退。园艺玻璃罩与 MekMM 同时匹配时，优先采用可用的玻璃罩配方。
- 玩家进服复用已有目录，数据包重载时再刷新。作物目录分批同步。
- 升级会保留旧 ME 种子仓的种子数量与物种身份。默认每种 256 颗的上限只限制新存入。

联机时客户端和服务器需要同时升级。必需前置为 Applied Energistics 2 和 Mystical Agriculture。

## English

Applied Agristics 1.4.1 is a Minecraft 1.21.1 NeoForge patch focused on modded crops and save compatibility.

- Fix a world-join crash caused by modded saplings without native tree definitions. Invalid soil or loot table definitions are skipped so another usable recipe can take over.
- Pause an individual crop if its harvest fails, release its reserved seeds, and preserve paid progress. Other crops in the same array can continue.
- Share server-side crop recognition across seed storage, planters, and JEI. Use a stable primary item for ordinary crop stock targets and the same trunk source for generic tree previews and production.
- Fix Botany Pots recipe fallback. When both an Immersive Engineering cloche and a MekMM recipe match, prefer a usable cloche recipe.
- Reuse the crop catalog when players join and refresh it on datapack reload. Catalog data is synchronized in pages.
- Preserve existing ME Seed Storage counts and species when upgrading. The default limit of 256 per type applies to new deposits.

Update both the client and server. This build requires Applied Energistics 2 and Mystical Agriculture.
