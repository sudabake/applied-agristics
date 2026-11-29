# Applied Agristics 应用农业

Minecraft **26.1.2 / NeoForge / Java 25**，AE2 × Mystical Agriculture 农业附属。

当前版本为 **1.4.1 Beta**。本分支用于 Minecraft 26.1.2。

下载见 [GitHub Releases](https://github.com/sudabake/applied-agristics/releases)、[CurseForge](https://www.curseforge.com/minecraft/mc-mods/applied-agristics)。

Minecraft 1.21.1 见 [主分支](https://github.com/sudabake/applied-agristics/tree/main)。Minecraft 1.20.1 / Forge / Java 17 的构建说明见 [Forge 分支](https://github.com/sudabake/applied-agristics/tree/port/forge-1.20.1)。

## 主要内容

- 基础种植机使用种子和合适的土壤生产，水提供加速。特殊作物按要求在机器下方放置基座。
- 内置原版树苗、杜鹃和下界巨型菌规则，无需安装 Botany Pots 即可种植。树木默认 2400 tick，每轮 1～4 根原木／菌柄，5% 额外种植材料；橡树和深色橡树另有 5% 苹果，周期与掉落可通过数据包调整。
- 生物棉签右键采样，不伤害生物。ME 生物培养器消耗已采样棉签、营养试剂和空白生物种子，直接生成对应种子。基础 10 秒、4 AE/t，无耗水，支持四张独立加速卡及 AE 加工样板。
- ME 农业阵列为 3×3×4，多方块成型后通过唯一的 ME 接入模块联网，自身不占频道。普通种子仓和输出口支持前期使用，ME 种子仓与作物仓提供后期仓储。
- 速度、并行模块各最多四块，默认满配分别为 256 倍速度与 256 并行容量。实际产量取决于占用种子数、作物周期和输出能力。
- 新生种子优先进入同阵列 ME 种子仓，其余收获物优先进入作物仓。作物仓有容量限制时，超出的收获先送入 ME 网络，余量再走输出口。普通种子仓不自动回填。
- ME 种子仓支持手动收容、自动收容、分类过滤和二次确认推出。种类不限，默认每种最多 256 个，可通过服务端配置修改。控制器可设置新发现作物默认启用，默认关闭。
- 转换模块只作用于神秘农业与本 Mod 生物精华作物，先补并行，再将新生余量按 1∶1 转为精华。普通作物的种子收存保持正常。
- ME 注魔祭坛替换原注魔中心，使用八个真实神秘农业基座，支持 AE 下单、四张独立加速卡和按面自动输出。
- 多方块成型、拆除和重新成型保留部件朝向。接入模块、普通种子仓／输入口和输出口支持六向旋转，ME 种子仓与作物仓保持水平旋转，成型控制器锁定朝向。
- 扳手可旋转和 Shift＋右键拆卸。仅 ME 种子仓与作物仓随方块保留库存，其他机器内部物品单独掉落。
- JEI 提供配方、种植产物和可拖动结构页，GuideME 提供说明。可选 Jade 支持已通过本版依赖组合验证。26.1.2 暂未移植 Botany Pots 回调。JDTE、沉浸工程、MekMM、EAEP、Cell4 和 NeoEcoAE 在本版尚未联调。

阵列使用独立完整面，五面共用机壳、功能正面单独绘制，三种模块六面复用各自贴图。培养舱透明，控制器保留屏幕状态动画。

## 1.4.1 更新

- 修复部分模组树苗在进世界时触发的崩溃。无法使用的配方会跳过，收获异常只暂停对应作物。
- 统一种子仓、种植机和 JEI 的作物识别。普通作物的库存目标使用稳定的主产物。
- 玩家进服复用作物目录，目录分批同步。旧种子仓的数量和物种身份保留。

客户端与服务器需同步安装本版。详见 [26.1.2 Beta 更新日志](docs/NEOFORGE_26.1.2_RELEASE_NOTES.md)。

## 1.4.0 更新

- GuideME 提供英文与简体中文分页，阵列页含最低用料、逐层预览和联网步骤。
- 控制器新增一键搭建，生存模式消耗背包材料，创造模式建立满配模板。缺料时在聊天栏提示，被占用的格子会闪烁标记。
- 服务端 TOML 按设备和用途分类并附中英文注释。已有设置会自动归入对应分类。
- 基础种植机在收获结算时显示满进度。控制器在被上方方块遮挡时按面板正前方取光。

## 构建

安装 JDK 25 和 Python 3.10 或更新版本，然后在项目根目录运行：

```sh
python tools/fetch_ftb_dependencies.py
bash gradlew build runGameTestServer
```

Windows 可用 `gradlew.bat build runGameTestServer`。成品位于 `build/libs/`。如需使用 JEI 和 Jade 启动开发客户端，可运行 `gradlew.bat runClient -PjeiTests -PjadeTests`。

依赖版本来自 FTB Evolution 2 **1.11.0** 的清单。下载工具会核对每个文件的 SHA-256。

| 组件 | 验证版本 |
| --- | --- |
| Minecraft | 26.1.2 |
| NeoForge | 26.1.2.129 |
| Applied Energistics 2 | 26.1.13-beta |
| Mystical Agriculture | 9.0.11 |
| GuideME | 26.1.17-beta |
| Cucumber | 9.0.8 |
| JEI / MezzConfig（可选） | 29.54.0.123 / 0.7.1 |
| Jade（可选） | 26.1.12 |

[FTB Evolution 2 1.11.0 清单](https://api.feed-the-beast.com/v1/modpacks/modpack/135/100634)

## 项目资料

- [机器与多方块规则](docs/ME_MULTIBLOCK.md)
- [作物数据与公式](docs/CROP_DATA.md)
- [当前版本更新日志](docs/NEOFORGE_26.1.2_RELEASE_NOTES.md)
- [1.3.0 历史更新日志](docs/CHANGELOG_NEXT.md)

许可证为 LGPL-3.0-only。第三方声明见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
