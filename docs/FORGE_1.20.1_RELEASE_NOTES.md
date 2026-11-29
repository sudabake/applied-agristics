# Applied Agristics 1.4.1 · Forge 1.20.1

## 中文

- 修复部分缺少原生长树定义的树苗可能阻断进世界的问题。无效土壤或掉落表会跳过并回退到下一条可用规则。
- 收获异常只暂停对应作物，释放占用的种子并保留已支付的进度。同阵列其他作物继续结算。
- 种子仓、种植机和 JEI 采用统一的服务端识别，普通作物使用稳定的主产物作为库存目标。
- 修正 Botany Pots 的配方回退。玻璃罩和 MekMM 同时匹配时，优先采用可用的玻璃罩配方。
- 进服复用作物目录，数据包重载时刷新，目录分批同步。保留旧 ME 种子仓的数量和物种身份。

Minecraft 1.20.1 Forge，Java 17。需要 Applied Energistics 2 和 Mystical Agriculture。联机时客户端和服务端需同时更新。

## English

- Skip modded saplings without native tree definitions during lookup. Invalid soil or loot definitions fall back to another usable recipe.
- Isolate harvest failures to the affected crop. Release its seed reservations and preserve paid work while other crops continue.
- Share server-side recognition across seed storage, planters, and JEI. Use stable primary outputs for ordinary crop stock targets.
- Continue past unsupported Botany Pots candidates. Prefer a usable cloche recipe when Immersive Engineering and MekMM both match.
- Reuse the catalog when players join, refresh it on datapack reload, and synchronize it in pages. Preserve existing ME Seed Storage counts and species.

Minecraft 1.20.1 Forge, Java 17. Requires Applied Energistics 2 and Mystical Agriculture. Update client and server together.
