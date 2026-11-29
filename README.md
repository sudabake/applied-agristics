# Applied Agristics 应用农业

Minecraft **1.20.1 / Forge / Java 17**，AE2 × Mystical Agriculture 农业附属。

本分支以 1.21.1 版 **1.4.1** 为基线，提供 **1.20.1 Forge Beta**。两个 Minecraft 版本各用对应存档。

下载和更新说明见 [GitHub Releases](https://github.com/sudabake/applied-agristics/releases/tag/v1.4.1-forge-1.20.1) 和 [CurseForge](https://www.curseforge.com/minecraft/mc-mods/applied-agristics)。

## 1.4.1 更新

同步树苗识别、坏配方回退、单作物故障隔离和目录分页同步。旧种子仓的库存继续保留。客户端与服务端需要使用同一版本。

## 1.4.0 更新

同步新版双语指南、一键搭建、仓储容量设置、基础种植机进度和控制器光照修复。详细说明见 [Forge 更新日志](docs/FORGE_1.20.1_RELEASE_NOTES.md)。

## 主要内容

- 基础种植机使用种子和合适的土壤生产，水提供加速。特殊作物按要求在机器下方放置基座。
- 内置原版树苗、杜鹃和下界巨型菌规则，无需安装 Botany Pots 即可种植。树木默认 2400 tick，每轮 1～4 根原木／菌柄，5% 额外种植材料；橡树和深色橡树另有 5% 苹果，周期与掉落可通过数据包调整。
- 生物棉签右键采样，不伤害生物。ME 生物培养器消耗已采样棉签、营养试剂和空白生物种子，直接生成对应种子。基础 10 秒、4 AE/t，无耗水，支持四张独立加速卡及 AE 加工样板。
- ME 农业阵列为 3×3×4，多方块成型后通过唯一的 ME 接入模块联网，自身不占频道。普通种子仓和输出口支持前期使用，ME 种子仓与作物仓提供后期仓储。
- 速度、并行模块各最多四块，默认满配分别为 256 倍速度与 256 并行容量。实际产量取决于占用种子数、作物周期和输出能力。
- 新生种子优先进入同阵列 ME 种子仓，其余收获物优先作物仓、随后输出口。普通种子仓不自动回填。作物仓接受本阵列全部收获，AE 仅可提取。
- ME 种子仓支持手动收容、自动收容、分类过滤和二次确认推出。控制器可设置新发现作物默认启用，默认关闭。
- 转换模块只作用于神秘农业与本 Mod 生物精华作物，先补并行，再将新生余量按 1∶1 转为精华。普通作物的种子收存保持正常。
- ME 注魔祭坛替换原注魔中心，使用八个真实神秘农业基座，支持 AE 下单、四张独立加速卡和按面自动输出。
- 多方块成型、拆除和重新成型保留部件朝向。接入模块、普通种子仓／输入口和输出口支持六向旋转，ME 种子仓与作物仓保持水平旋转，成型控制器锁定朝向。
- 扳手可旋转和 Shift＋右键拆卸。仅 ME 种子仓与作物仓随方块保留库存，其他机器内部物品单独掉落。
- JEI 提供配方、种植产物和可拖动结构页，GuideME 提供说明。Jade、JDTE 与 Botany Pots 适配均为可选。

阵列使用独立完整面，五面共用机壳、功能正面单独绘制，三种模块六面复用各自贴图。培养舱透明，控制器保留屏幕状态动画。

## 1.3.2 更新

修复 ME 注魔祭坛与生物培养器 Shift＋右键安装加速卡、Cell4 环境下种子库存异常显示、输出口和 ME 加工结果投递。新增通用树苗及沉浸工程／MekMM 种植配方支持，并优化多作物阵列的服务端计算。详细中英文日志见 [1.3.2 更新说明](docs/RELEASE_NOTES.md)。

客户端与服务器需同步更新。遇到此前 Cell4 异常库存显示时，请完整重启游戏或服务器以清除运行时缓存。

## 构建

安装 JDK 17，在项目根目录运行 `gradlew.bat build`（Windows）或 `bash gradlew build`。生成的 Forge 测试包为 `build/libs/applied-agristics-1.4.0-forge-1.20.1.jar`。运行 `gradlew.bat runGameTestServer` 执行游戏测试。

开发依赖为 Forge 47.4.20、AE2 15.4.10、Mystical Agriculture 7.0.24、GuideME 20.1.15 和 Cucumber 7.0.16。客户端测试可用 `runClient -PclientSmoke -PjeiTests -PmachineModelChecks`。可选联动测试把对应的 JAR 放在单独目录，通过 `-PruntimeFixtures=<目录>` 加载。

## 项目资料

- [机器与多方块规则](docs/ME_MULTIBLOCK.md)
- [作物数据与公式](docs/CROP_DATA.md)
- [当前版本更新日志](docs/RELEASE_NOTES.md)
- [1.3.0 历史更新日志](docs/CHANGELOG_NEXT.md)

许可证为 LGPL-3.0-only。第三方声明见 [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md)。
