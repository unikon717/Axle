# Axle

**1.2.0 Alpha 29 · Forge / NeoForge / Fabric**

[下载 Alpha 29](https://github.com/unikon717/Axle/releases/tag/v1.2.0-alpha.29) · [更新说明](docs/1.2.0-alpha.29.md) · [上一版 Beta](https://github.com/unikon717/Axle/releases/tag/v1.1.1-beta)

Axle 是一款以惯性和动作衔接为核心的移动模组，灵感来自《Apex 英雄》。你可以从疾跑接滑铲跳，在空中转向，碰墙后蹬出，再借翻越加速登上下一处平台。操作沿用 Minecraft 的移动、疾跑、潜行和跳跃键，无需绑定滚轮。

## 操作

[普通与高级模式](docs/advanced-movement.md)共用地面加速、跳跃、空中转向、攀爬和翻越。开启高级模式后，连跳会疲劳，可使用 Superglide，上滚前进、下滚跳跃，滑铲加速冷却从 1 秒延长至 2 秒。高级模式默认关闭。

| 动作 | 操作方式 |
| --- | --- |
| 滑铲与滑铲跳 | 疾跑时按潜行，保持潜行再按跳跃。满速平地入铲约 0.25 秒后可获得起跳加速，低速入铲可提前。冷却中仍能滑铲和跳跃。 |
| 空中转向 | 起跳后分次按方向键。初速越高，单次能保速转过的角度越小。 |
| 蹬墙跳 | 斜向接近墙面，腾空后短暂面朝墙壁，松开前进并再次按跳跃。沿墙速度会影响离墙方向。 |
| 攀爬和翻越 | 跳向墙面，保持前进。到达能站立的边缘后，角色会翻上平台。 |
| 悬挂 | 抓住边缘后按前进翻上去，按潜行或后退松手。 |
| Mantle Boost | 在普通翻越接近结束时按潜行，借势向前腾跃。 |
| Superglide | 高级模式下，在翻越末段按跳跃，紧接着下一帧按潜行。 |

四种靴子附魔可以共存。空中再次跳跃时，优先使用二段跳，随后使用 Dash。攀爬让你能贴墙上冲，跑墙让你沿墙加速。详见[操作指南](docs/advanced-movement.md)。

## 安装与设置

在 [GitHub Releases](https://github.com/unikon717/Axle/releases) 下载文件名中游戏版本完全匹配的一个 JAR，移出旧版 Axle，再放进 `mods`。同一游戏版本的 NeoForge 和 Fabric 共用一个文件，1.21 只支持 NeoForge。动画资源包均为可选项。

**Minecraft 1.20.1** 请使用 Java 17 和 Forge 47.4.0 或更高的 47.x 版本。客户端与服务端均安装 `axle-1.2.0-alpha.29-mc1.20.1-forge.jar`。该文件已包含 MixinExtras。

| Minecraft | Forge / NeoForge 测试版本 | Fabric API 测试版本 | Java |
| --- | --- | --- | --- |
| 1.20.1 | Forge 47.4.0 | — | 17 |
| 1.21 | 21.0.167 | — | 21 |
| 1.21.1 | 21.1.265 | 0.116.19 | 21 |
| 1.21.11 | 21.11.48 | 0.141.7 | 21 |
| 26.1.2 | 26.1.2.130 | 0.155.5 | 25 |
| 26.2 | 26.2.0.95 | 0.161.2 | 25 |
| 26.3 | 26.3.0.119 | 0.169.4 | 25 |
| 26.4 | 26.4.0.34-beta | 0.169.4 | 25 |

Fabric 需要 Fabric Loader 0.20.1 或更高版本和对应的 Fabric API。在世界里输入 `/axle` 打开设置。Fabric 在 `config` 下使用独立的 `axle-slideconfig.properties` 和 `axle-visualconfig.properties`。多人游戏建议两端使用相同的游戏版本、加载器、Axle 版本和移动参数。Fabric 的移动配置目前需要两端自行保持一致。

NeoForge 可在模组菜单中打开设置。以下配置示例适用于 NeoForge。

- [移动参数](config-examples/axle-movement-server.toml) 控制疾跑速度、滑铲摩擦、自动跨越一格、攀墙和 Mantle Boost。
- [客户端设置](config-examples/axle-visual-client.toml) 控制自动疾跑、全向疾跑、高级身法模式、镜头倾斜和滑铲视野变化。
- 开启高级身法模式时会自动关闭全向疾跑，减少侧向起跳速度对 RS 的影响。如有需要，可在常用设置中重新开启。

## 从源码构建

准备 Python 3.10+ 和 JDK 21、25。将 `JAVA21_HOME` 与 `JAVA25_HOME` 设为对应的 JDK 根目录。构建 26.x 时还需要将 `GRADLE96` 指向 Gradle 9.6.0 的可执行文件，或在 PATH 中提供该版本的 `gradle`。在仓库根目录执行以下命令。

```sh
python tools/build_release.py 1.21.1
python tools/build_release.py
```

第一条只生成一个目标，第二条构建全部 NeoForge 和 Fabric 目标。成品在 `build/release/`。首次运行需要下载依赖。只开发 1.21.1 NeoForge 时可直接用 JDK 21 运行 `./gradlew -Pmc=1.21.1 check jar`。

[1.20.1 Forge](forge/README.md) 单独构建。安装 JDK 17 后，在仓库根目录运行 `./gradlew -p forge build`，发布文件位于 `forge/build/libs/`。

- `src/main` 以 1.21.1 NeoForge 为基础，包含共用物理、姿态、网络和资源。
- `gradle/targets.gradle` 按版本组合 `ports/` 下的覆盖文件，生成到各自的构建目录。
- `fabric/prepare.py` 从生成的源码和 `fabric/src/` 创建独立命名空间的 Fabric 适配层。Loom 处理 1.21.x 的映射。
- `tools/package_release.py` 合并两个加载器的产物，检查重复文件和嵌套 JAR。成品不内置加载器、第三方模组或动画资源包。

`check` 包含移动物理、碰撞、联机状态顺序、视野过渡和人物模型等回归测试。游戏内手感和其他模组的兼容性仍需在实际实例中验证。

## 音效与许可

滑铲摩擦声由 [slide.py](tools/foley/slide.py) 合成，方块接触声来自游戏当前资源。构建所需的 OGG 已随源码提供。仅重新生成音效时需要 Python、NumPy 和 FFmpeg。

项目采用 [MIT 许可证](LICENSE)。
