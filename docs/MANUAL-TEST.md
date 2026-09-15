# 手工验收清单（D7 乙：跑一次 MC 的部分只能人工）

现在就能跑的是**假后端**：它不需要手柄、不需要驱动、不需要 USB，只验证"MC 这一侧接对了没有"。

进游戏后打开：**Mods → 选中 "Controller GTNH" → Config → 勾上 `debug.fakeBackend` → Done**
（推荐）。改动**立即生效**，不用重启。也可以直接改 Windows 实例下的
`minecraft\config\controllergtnh.cfg`，把 `B:fakeBackend=false` 改为 `true`；直接改文件后要重启游戏。

## 零、怎么把这一版送进游戏

**不要在 WSL 里启动 MC client。** 本机 WSL 工作目录是 `/home/oyxl/Projects/Controller-GTNH`。

`tools/handoff.sh` 一次做完：跳版本号（默认 patch；首参写 `minor` 则跳 minor）、`spotlessApply`、
`build`（含 **131 个**纯 JVM 测试，不需要 Minecraft 或硬件）、部署到 Windows 的**主测试实例**
（轻量 Java 25 + lwjgl3ify）：

```bash
cd /home/oyxl/Projects/Controller-GTNH
tools/handoff.sh
```

它会删掉实例 `mods/` 里本 mod 的旧 jar，再拷入新产物并校验 sha256——FML 会把 `mods/` 里每个 jar 都
加载，两个版本同时在场是不行的。目标目录默认为下面这个路径，可用 `-PtestModsDir=<路径>` 覆盖：

```text
/mnt/c/Users/user/AppData/Roaming/PrismLauncher/instances/Controller-GTNH-Lightweight-Java25-0.5.1/.minecraft/mods
```

该路径已从 WSL **实测可写**。以上包含用户名 `user` 的路径是本机布局；其他人必须替换成自己的
PrismLauncher 安装位置。

部署后到 Windows 打开 PrismLauncher，启动 **`Controller-GTNH-Lightweight-Java25-0.5.1`**，
按本文开头的方法启用假后端，进入世界后从 §一逐项验收。

本项目的验收环境只有轻量实例；完整 GTNH 实例用于发布前的整合包兼容验证。分工见
`docs/TOOLCHAIN.md` §十一。

**mod jar 改动后必须重启游戏再验；在 Mods → Config 界面修改配置则立即生效，不需要重启。**

**若启动或进世界时崩在音频上，先确认是不是已知的 vanilla 竞态**：Minecraft 1.7.10 的
`SoundHandler` 会把 SoundSystem 初始化两次（初始资源加载 + 资源重载各一次）。两次重叠时，第二次撞上
`Only one OpenAL context may be instantiated at any one time`，此后播音乐就是 `UnsatisfiedLinkError`。
判据有两条：崩溃栈里**没有 mod 的类**（全是 `paulscode.sound` / `net.minecraft.client.audio`），
而且失败日志里能在 `OpenAL initialized` **之前**看到第二次 `Starting up SoundSystem`——成功的那次
它在之后。这是 vanilla 的时序问题，重启通常即好；反复出现才值得考虑 `OpenALFix` 这类外部手段。

## 一、假后端应看到什么（按顺序勾）

| # | 期望 | 说明什么 |
|---|---|---|
| 1 | **在主菜单里它一动不动** | 有意的：它的 A 键在界面里等于"在光标处点击"，所以界面开着时它完全静默 |
| 2 | 进世界后角色**自动往前/往一侧走**，约 4 秒后停下并侧移 | 左摇杆 → `KeyBinding.setKeyBindState` 生效 |
| 3 | 期间每 2 秒**跳一次**，共 6 次，节奏均匀 | 上升沿 + `onTick` 生效（不是"一直按住跳"） |
| 4 | 视角**持续向右平移** | 触控板 → `Entity.setAngles` 生效，灵敏度曲线对得上 |
| 5 | 约 12 秒后**全部停下**，不再自动重复 | 单次触发；且结束时摇杆与按键都被释放 |
| 6 | 按键盘 **E** 打开背包 | 假手柄立刻一声不响，光标不会被它带着飘 |
| 7 | 关掉背包回到世界 | **再跑一轮**（可重复，但不循环） |
| 8 | 日志出现 `Controller online: dev-signal` | `@Mod` 生命周期 + proxy + tick 注册通了 |
| 9 | 打开背包时日志不再出现 `Controller disappeared` | 静默不是掉线 |

**全部勾上 = MC 侧胶水层成立**。之后接真手柄只剩"喂进同样的 `ControllerState`"。

## 一点五、传输层已接线：先在日志里确认它起来了

游戏日志在 Windows 实例的 `minecraft\logs\latest.log`，但 **mod 自己的日志（`[ControllerGTNH/]` 开头）
只写在 `minecraft\logs\fml-client-1.log`**——找不到 `Transport ready:` 时先看这个文件。
两个文件都可用编辑器打开，或直接看 PrismLauncher 控制台窗口。

`debug.fakeBackend=false`（默认）时，启动世界后日志应出现（无需手柄）：

```
Transport ready: hid4java-0.8.0 (using the bundled JNA)
```

若环境里已有 JNA（GTNH 整合包），会变成 `binding to the JNA already on the classpath` —— 两条都正常。
若出现 `Controller transport unavailable: ...`，说明嵌套 jar 缺失或被重新打包过；冒烟脚本
`experiments/e4-nested-transport/run.sh` 能直接定位（它只用构建产物跑同一条链路）。

插上 Puck/手柄后追加一行 `Controller in use: <path>`，并可看到每 5 秒一次的重试自动停下来。

## 一点五、配置界面（Mods 列表里的 Config 按钮）

| # | 操作 | 期望 |
|---|---|---|
| C1 | Mods 列表里选中 Controller GTNH | **Config 按钮可点**（老版本是灰的：Forge 只在 mod 声明了 `guiFactory` 时才启用它） |
| C2 | 点进去 | 列出 general / movement / look / feedback / debug 全部选项，每项带说明 |
| C3 | 勾上 `debug.fakeBackend`，点 **Done** | 假手柄**立即**开始表演，不用重启；日志出现 `Settings reloaded from the config screen` 与 `Using the scripted dev backend` |
| C4 | 点 Config 后按 Esc 退出 | 什么都没改（Forge 只在 Done 时写回） |

## 一点七、GUI 导航（假后端也能验一半）

假后端不产生"触控板/摇杆推到底"的信号，所以这一节要在**真手柄**下验；但日志与光标机制
本身在假后端下就会初始化。

| # | 操作 | 期望 |
|---|---|---|
| G1 | 打开背包（默认 E） | 光标停在界面正中；**角色不再随摇杆移动**、视角也不再转 |
| G2 | 右触控板划动 | 光标跟手移动，悬停到物品上出现 tooltip（是游戏自己的 tooltip） |
| G3 | A 键点一下 | 按下并释放，按钮/槽位正常响应；**按住并移动**能拖动物品 |
| G4 | B 键 | 等同 Esc（能关掉背包；对"确认退出"这类对话框也走它自己的逻辑） |
| G5 | 同时用真实鼠标 | 两者不打架：鼠标动过之后，点击落在鼠标所在处 |
| G6 | 关闭 GUI | 视角与移动立刻恢复，不需要再按一次键 |

| G7 | 创造模式下打开物品栏，按十字键上/下 | 物品列表滚动；按住会连发（先停顿 ~250ms 再连续） |
| G8 | 非创造模式或短列表里按十字键 | 什么都不发生，不报错 |
| G9 | 从暂停菜单返回游戏，随后打开熔炉或箱子 | 新 GUI 首帧不出现旧暂停菜单按钮的白框；下一 tick 槽位角标正常出现并持续显示 |
| G10 | 打开工作台或熔炉，白框停在输出格，把摇杆向下推 | 白框落到**正下方那格背包**，不是合成网格最后一行（熔炉是燃料格）|
| G10b | 打开 **Mods 列表**（或 Forge 配置界面），条目多到能滚动，白框推到看得见的最后一行后继续向下推，再一路向上推回去 | 向下带列表滚一行；再向上**同样**能带列表滚回来，白框不会跑到列表上方的标题处 |
| G11 | 打开 Controls（按键设置），白框推到当前可见的最后一行后继续向下推 | 列表跟着滚一行，白框落在新露出来的那一行上；滚到底后继续推才落到 `Done` |
| G11b | 同上，往回推（白框推到当前可见的第一行后继续向上推） | 列表**同样**跟着向回滚一行——两个方向对称，不存在只能下滚的列表 |
| G12 | 同上，把白框移到某一行上再左右推 | 白框在同行的**键位按钮**和 `Reset` 之间移动，而不是套住整行 |
| G13 | 打开 Video Settings，左右推 | 白框在**同一行左列/右列**之间走，框只套住一个控件 |
| G14 | 打开 Music & Sound Options，白框停在某个音量滑条上左右推 | 音量跟着变（单击 1%），白框**不移动**；按住不放会加速（最多每次 8%）；推到两端后再推才离开该滑条 |
| G14b | 打开 Video Settings，FOV 滑条上单击左 / 右 | FOV 每次只动 **1 度**（不是 4 度），按住不放才快速扫过整段 |

## 二、接真手柄后追加（传输层落地之后才适用）

Windows + Xbox 手柄 + Puck 环境已经就绪。手柄在 Windows 侧直连，不需要 `usbipd` 转发；
`tools/wsl-usb-setup.sh` 仅在 WSL 内直读硬件时才需要。

| # | 期望 |
|---|---|
| 7 | 拔掉手柄 → 日志 `Controller disappeared`，且**角色立刻停住**（不会一直往前跑，ButtonGate 的静默松开） |
| 8 | 重新插上 → 5 秒内自动恢复，无需重启游戏 |
| 9 | 手柄触控板画圈 → 视角跟手；**抬指再落下不瞬移**（LookControl 的 seed 规则） |
| 10 | 被打一下 → 短促震动一次后**停下来**（40ms 续发 + 显式全零，不是越震越久） |
| 11 | 拿着手柄**静止 30 秒** → 仍然每 5 秒有 `triton: … seq(+1/dup/jump)=N/0/0`，且**鼠标没被手柄抢走**（lizard 心跳在工作） |
| 12 | 诊断行里 `jump` 必须一直是 **0**。非 0 = 我们在错切帧，不是设备丢帧 |
