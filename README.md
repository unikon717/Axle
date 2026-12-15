# Axle

**Beta 1.0.11 · Minecraft 1.21.1 · NeoForge · Java 21**

Axle 是一款以惯性和动作衔接为核心的移动模组，灵感来自《Apex 英雄》。你可以从疾跑接滑铲跳，在空中转向，碰墙后蹬出，再借翻越加速登上下一处平台。操作沿用 Minecraft 的移动、疾跑、潜行和跳跃键，无需绑定滚轮。

## 操作

| 动作 | 操作方式 |
| --- | --- |
| 滑铲与滑铲跳 | 疾跑达到足够速度后按潜行。滑铲过程中按跳跃，带着当前动量离地。 |
| 空中转向 | 在空中按住左移或右移，同时向对应方向转动视角。 |
| 蹬墙跳 | 斜向接近墙面，腾空后短暂面朝墙壁，松开前进并再次按跳跃。沿墙速度会影响离墙方向。 |
| 攀爬和翻越 | 跳向墙面，保持前进。到达能站立的边缘后，角色会翻上平台。 |
| 悬挂 | 抓住边缘后按前进翻上去，按潜行或后退松手。 |
| Mantle Boost | 在普通翻越接近结束时按潜行，借势向前腾跃。 |

## 安装与设置

将构建出的 Axle JAR 放进实例的 `mods` 目录。多人游戏请在客户端和服务端安装同一版本。更新前移出旧版 JAR。

本版实测环境为 NeoForge 21.1.265。配置示例见 [config-examples](config-examples/)。

- [移动参数](config-examples/axle-movement-server.toml) 控制疾跑速度、滑铲摩擦、自动跨越一格、攀墙和 Mantle Boost。
- [客户端设置](config-examples/axle-visual-client.toml) 控制自动疾跑、镜头倾斜和滑铲视野变化。
- 使用 `/omni status` 查看全向疾跑状态，使用 `/omni on` 或 `/omni off` 切换。

## 从源码构建

安装 JDK 21，在仓库根目录运行以下命令。首次构建需要联网下载 Gradle 和 NeoForge 依赖。

**Windows PowerShell**

```powershell
.\gradlew.bat "-Pneo_version=21.1.265" check build
```

**Linux / macOS**

```sh
./gradlew -Pneo_version=21.1.265 check build
```

构建产物位于 `build/libs/`。上面的命令指定了实测版本，省略参数时使用 [gradle.properties](gradle.properties) 中的默认版本。

`check` 包含移动物理、碰撞、联机状态顺序、视野过渡和人物模型等回归测试。游戏内手感和其他模组的兼容性仍需在实际实例中验证。

## 音效与许可

滑铲摩擦声由 [slide.py](tools/foley/slide.py) 合成，方块接触声来自游戏当前资源。构建所需的 OGG 已随源码提供。仅重新生成音效时需要 Python、NumPy 和 FFmpeg。

项目采用 [MIT 许可证](LICENSE)。
