# 架构草案

状态：**草案，未评审**。三处依赖实机实验（见 `EXPERIMENTS.md`）的分支未定，标 `TODO(E1/E2/E3)`。

## 1. 分层

```
+---------------------------------------------------------------+
|  Minecraft 1.7.10 (Forge) client                              |
|                                                               |
|   +--------------------- Mixin / FG patches ----------------+ |
|   | GuiScreen.handleInput        -> GuiNavigator            | |
|   | Minecraft.runTick            -> InputRouter (per tick)  | |
|   | KeyBinding.setKeyBindState   -> KeyInjector             | |
|   | MovementInputFromOptions     -> AnalogMovement          | |
|   +---------------------------------------------------------+ |
|              ^                                                |
|              | ControllerState (抽象帧)                       |
|   +----------+------------------------------------------------+
|   | InputRouter: 模式仲裁 + 死区/曲线/重复率 + action set     |
|   +----------+------------------------------------------------+
|              ^                                                |
|   +----------+------------------------------------------------+
|   | DeviceBackend (可插拔)                                     |
|   |  - TritonHidBackend   (hid4java, 裸 HID 0x42)  [SC26 原生] |
|   |  - XInputBackend      (JNA xinput1_4.dll)      [Xbox 手柄]  |
|   |  - JInputBackend      (自带 LWJGL2 Controllers) [遗留兜底]   |
|   |  - SidecarBackend     (localhost UDP)          [逃生舱]     |
|   +-----------------------------------------------------------+
|   HapticsEngine (独立 tick 线程, 40ms 重发)                     |
|   LizardGuard   (3s 心跳关蜥蜴, 仅 Triton)                      |
+---------------------------------------------------------------+
```

## 2. 关键设计决定

### 2.1 抽象帧 `ControllerState`（backend 与消费层的唯一契约）

必须能表达 SC26 超出标准 gamepad 的部分，否则 backend 抽象会漏：

```
buttons:        位图（含背键 L4/R4/L5/R5、触控板点击、摇杆电容触摸、Grip Sense）
axes:           左/右摇杆 x,y（归一化 float）+ 左右扳机（独立两轴，不做合并轴！）
touchpads[2]:   { present, x, y, pressure }        // Triton 归一化 s16 -> float
motion:         { accel(3), gyro(3), quat(4), ts }  // 可选，backend 不支持则 null
capabilities:   EnumSet<{TOUCHPAD, MOTION, HAPTICS, LED, GRIP_SENSE, STICK_TOUCH}>
```

消费层**只能**通过 `capabilities` 判断能不能用某特性——这保证 Xbox 手柄用户拿到的是同一个 mod 的降级体验，而不是另一个 mod。

### 2.2 三种"生效方式"并存，且必须可分别关闭

| 方式 | 用途 | 实现 |
|---|---|---|
| **A. 按键注入** | 原版键位语义（WASD/跳/潜行/攻击/使用） | 调 `KeyBinding.setKeyBindState(mcKeyCode, bool)`（1.7.10 里就是 `func_74510_a`），让原版逻辑照常跑 |
| **B. 直接改 `MovementInput`** | **模拟量**移动（A 做不到，键盘只有 0/1） | Mixin 注入 `MovementInputFromOptions.updatePlayerMoveState()` 末尾覆盖 `moveForward/moveStrafe` 为 float |
| **C. GUI 虚拟指针** | 背包/箱子/UI 导航 | **不经 OS**：在 `GuiScreen.handleInput` 的 mixin 里，用自己的光标坐标直接调 `mouseClicked/mouseMovedOrUp/keyTyped`，不伪造 LWJGL `Mouse` 事件 |

> C 用"直接调 GuiScreen 方法"而非"合成 Mouse 事件"，理由：① LWJGL2 `Mouse` 事件队列由 native 填充，Java 侧无法干净注入；② 不碰 OS 绝对指针，绕开 Wayland/gamescope 整串问题；③ 1.7.10 `Mouse.getEventX` 的读取点分散在 `runTick` 各处，伪造事件会与真实鼠标打架。
> ⚠️ 已知遗留冲突：MC 的 `Mouse.clipMouseCursor`/relative 抓取模式与"手柄 GUI 导航"如何切换 → `TODO`（Controllable 的做法要读源码抄）。

### 2.3 扳机不要走"合并轴"

LWJGL2/JInput 的 DirectInput 后端有把左右扳机合并成单轴的著名缺陷 → **JInputBackend 必须显式把合并轴还原**（值 >0 → 右扳机，<0 → 左扳机），而 XInput/Triton backend 天然独立两轴。抽象层用独立两轴，遗留 backend 做适配。

### 2.4 `InputRouter` 的模式仲裁（本项目独有的硬需求）

因为 SC26 同时可能被 Steam Input 伪装成键鼠/虚拟手柄，**同一物理手柄可能被 MC 看到两次**：

- 启动时探测：Steam 进程是否存在、是否枚举到 `VID_045E&PID_028E` 虚拟设备、Triton vendor 设备是否可见。
- 冲突守卫：若 Triton vendor backend 活跃，则**忽略**来自虚拟 Xbox / lizard 键鼠的等价输入（至少不能同时驱动移动）。
- 提供"来源"显示（调试 HUD：每帧显示当前生效 backend + 原始值），这本身也是验收工具。
- `TODO(E1)`：Steam 运行时能否共存，决定这套守卫是"必要功能"还是"根本不会遇到"。

### 2.5 线程模型

- Triton 设备读取线程：独立 daemon 线程 `HidBackend.read`（阻塞读 0x42，~250Hz），写入"最新帧 + 序列号"，MC 主线程按 tick 采样。**不要**在 MC tick 里做同步 HID 读（USB 抖动会掉帧）。
- LizardGuard：3s 定时重发 feature report（对齐 SDL）。
- HapticsEngine：40ms 重发输出报告（对齐 SDL 的 rumble 行为），带自动停止（离开游戏窗口/暂停即停）。

### 2.6 配置与联机

- 键位映射存 `config/controller-gtnh/*.json`，**不要用 MC 的 options.txt**（1.7.10 KeyBinding 只有键盘语义，`setKeyCode` 会污染原版键位表）。
- 服务器端兼容：模拟量移动在联机下可能触发反作弊。抄 Controllable 的先例——**服务端可配置自动关闭 B 类（直接改 MovementInput），只留 A 类按键注入**。1.7.10 服务器多为 Forge/Cauldron，需要一并考虑"无本 mod 的服务器"下的自检策略。

## 3. 模块划分（建议 Gradle 单工程起步）

```
src/main/java/.../
  api/          ControllerState, DeviceBackend, Capabilities, InputSourceId
  backend/      triton/  (hid4java + TritonProtocol + LizardGuard)
                xinput/  (JNA)
                jinput/  (LWJGL2 Controllers, 兜底)
                sidecar/ (UDP)
  router/       InputRouter, ConflictGuard, Deadzone, Curve
  mc/           MixinGuiScreen, MixinMinecraft, MixinMovementInput, KeyInjector, AnalogMovement
  ui/           GuiNavigator(虚拟指针), GlyphRenderer(自绘按键提示), RadialMenu, BindScreen
  haptics/      HapticsEngine, TritonHaptics(输出报告)
  config/       绑定 schema, 导入导出
  debug/        DebugHud (来源/原始值/帧率)
```

## 4. 构建

- JDK 8 + Gradle 4.4.1 + `com.github.GTNewHorizons:ForgeGradle:1.2.11`（JitPack）
- Mixin 经 UniMixins
- 依赖：`net.java.hid4java:hid4java:0.8.0`（需 shade/ relocate JNA 吗？→ `TODO`：1.7.10 环境里 JNA 版本可能与 LWJGL/其他 mod 冲突，hid4java 依赖 JNA 5.x，需实测与 GTNH 大包共存）
- ⚠️ GTNH 目标平台已可用 lwjgl3ify（LWJGL 3.3.1 + Java 21）→ 是否以"1.7.10 vanilla Forge"为基线、把 GTNH 作为下游集成目标，属产品决策（见 `DECISIONS.md` D5）。

## 5. 参考实现优先级

1. `MrCrayfish/Controllable`（MIT）— 架构蓝本：SDL2 枚举、虚拟指针、径向菜单、服务端关模拟移动。
2. `ElSublimePeluca/GamepadCompanionVS` — GUI 虚拟指针 + 12 槽径向菜单 + Ctrl/Shift 修饰切换的具体做法。
3. `libsdl-org/SDL` `SDL_hidapi_steam_triton.c` — Triton 协议的**权威**实现（照抄字节布局与心跳节奏）。
4. `ljsimin/MinecraftJoypadSplitscreenMod` — 1.7.10 时代在 MC 里做虚拟光标的可行路径（含踩坑）。
5. `johnson-cooper/xinput-mod`（1.4.7）+ JXInput — 老版本 MC 里 JNI/JNA 直读手柄的先例。
