# 架构草案

状态：**已评审（grill-me 2026-09-13）**。依赖实机实验的分支标 `TODO(E1..E4)`，结论回填 `DECISIONS.md` 的 B1–B5。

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
|   | DeviceBackend (可插拔)  ← 接口选择见 §4                    |
|   |  - PanamaHid/XInput  (JDK22+ FFM, 零依赖)  [主路径]      |
|   |  - Hid4JavaBackend   (JDK8 回退)          [vanilla 基线] |
|   |  - XInputBackend     (FFM/JNA xinput1_*)   [Xbox 手柄]    |
|   |  - JInputBackend     (自带 LWJGL2)   [去留待 E3]         |
|   |  - FakeBackend       (脚本注入)        [测试接缝 §5.1]   |
|   |  - SidecarBackend    (localhost UDP)      [逃生舱]       |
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
| **A0. `KeyBinding.setKeyBindState(code, pressed)` + `Entity.setAngles(yaw, pitch)`** | **数字量行走/跳/蹲/攻击/使用/物品栏 + 视角**（读自反编译源码，非推测） | **零 mixin、零 ASM**。`setKeyBindState` 直接写 `KeyBinding.pressed`（`KeyBinding.java:41`），而 MC 自己就是这么喂的（`Minecraft.java:1839`）；`EntityRenderer` 用公开的 `Entity.setAngles(float,float)` 转视角（`Entity.java:360`），我调同一个方法。**MVP 因此完全不需要 mixin**，B/C 只为"模拟量幅度"和"GUI 光标"服务 |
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
- **D1 已定**：一期目标场景是"Steam 未运行"，因此 ConflictGuard 属**防御性实现 + 可关闭**；若 E1 证明可与 Steam 共存，它升为必要功能（B2）。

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
  api/          ControllerState(+ playerIndex 预留, N1), DeviceBackend, Capabilities, InputSourceId
  backend/
    spi/        BackendSelector  ← 反射选实现；选不到时报明确错误，而不是 ClassNotFound 弹在半路
    triton/     TritonProtocol   ← **字节布局集中在这一个文件**；+ LizardGuard + Haptics
    panama/     WindowsHid(setupapi+hid+kernel32), WindowsXInput, LinuxHid(libc+hidraw+ioctl)
                ↑ JDK22+ 专用，放 META-INF/versions/22/
    hid4java/   Java 8 回退基线，放根目录
    fake/       FakeBackend（脚本化 ControllerState 序列）
    sidecar/    UDP
  router/       InputRouter, ConflictGuard, Deadzone, Curve, ActionSet
  mc/           MixinGuiScreen, MixinMinecraft, MixinMovementInput, KeyInjector, AnalogMovement
  ui/           GuiNavigator(虚拟指针), KeyPromptRenderer(自绘提示), RadialMenu(T2), BindScreen(N5 范围)
  haptics/      HapticsEngine, TritonHaptics(输出报告)
  config/       绑定 schema, 预设布局, 导入导出
  debug/        DebugHud (来源/原始值/帧率)
```

**硬约束**：`TritonProtocol`、解析、死区/曲线、`ControllerState` 必须与 backend 实现无关（只依赖 `byte[]` 与抽象帧）——这是"双基线只写一份协议代码"的前提，也是 D5 成立的条件。

## 4. 构建与交付形态（2026-09-13 修正：双工具链 D11 + MR-JAR 已死）

### 4.1 两套工具链

| 侧 | 工程来源 | 工具链 | 字节码 |
|---|---|---|---|
| **现代化（首选）** | `GTNewHorizons/ExampleMod1.7.10` 的 **starter.zip**（⚠️ 不是 clone 仓库；`GTNHModTemplate` 这个仓库**不存在**） | Gradle **9.3.1** + **JDK 25** + RetroFuturaGradle / GTNHGradle（**不用 ForgeGradle 1.2**） | `enableModernJavaSyntax=jabel` → **Java 8** |
| vanilla | 手写 FG 工程 | JDK 8 + Gradle 4.4.1 + `com.github.GTNewHorizons:ForgeGradle:1.2.11`（JitPack） | Java 8 |

两套共用同一份 `src/main/java`。能不能只留现代化那一套，取决于 **E5**。首次构建**必须联网**
（Gradle / MCP / MC jar / mappings / JDK toolchain），`--offline` 首次必失败。

### 4.2 FFM backend 的携带方式

- ❌ **不用 Multi-Release JAR**：1.7.10 的 `LaunchClassLoader`（含 RetroFuturaBootstrap 重写版）
  不看 `META-INF/versions/`，lwjgl3ify 还主动让 UniMixins 的 JarDiscoverer 忽略它（证据与
  先例见 `DECISIONS.md` D5 修正）。
- ✅ **主选**：主 jar 全 Java 8 字节码，内嵌 `libs/backend-panama.jar`（`--release 22`）；
  启动时仅当 `java.specification.version >= 22` 才解到临时目录 + `URLClassLoader` 加载 +
  反射取 `Transport` 实例。内层只能引用外层接口类与 JDK 类型。← 待 **E4** 验证
- 🔧 **退路**：完全反射驱动 FFM（`Class.forName("java.lang.foreign.Linker")` 等，零编译期
  引用，GTNH 调研推荐形态）；代价是 `MemoryLayout` 组装的代码可读性很差
- ⚠️ Jabel / JVM Downgrader **都不能**提供 `java.lang.foreign`：前者只放开语法检查，后者的
  stub 是精选子集 → FFM 代码无法"编译期直写然后降级"
- Mixin 经 UniMixins
- 依赖：**主路径零依赖**（FFM 直接打系统 API，不带任何原生二进制）→ 消灭 R6（JNA 与 GTNH 包内其他 JNA 用户的冲突）与 32/64 位打包问题；仅 Java 8 回退路带 `hid4java:0.8.0`（MIT，单 jar 内含 32/64 位原生库）
- Xbox 手柄：Windows 上是 XInput-only → 走 FFM 调 `xinput1_4.dll`（或回退基线上的 JNA），**不要依赖 JInput/DirectInput**（待 E3 裁决）

### 4.3 lwjgl3ify 环境的两个坑（影响 JInputBackend）

- lwjgl3ify 用 ASM 把字节码里的 `org/lwjgl/` 引用**重写成 `org/lwjglx/`**（LwjglRedirectTransformer）。
  想直连真 LWJGL3（`org.lwjgl.glfw.GLFW` 等）必须给类加 `@Lwjgl3Aware` 或 manifest
  `Lwjgl3ify-Aware: true`，否则引用被默默改写。**用字符串类名反射可以避开这个改写**。
- 所以 §2.3 的 JInput 合并轴还原逻辑在 lwjgl3ify 下实际跑在 `org.lwjglx.input` 兼容层上，
  行为与真 LWJGL2 **不保证一致** → JInputBackend 要在两侧分别实测（并入 E3）。

> ⚠️ Windows `ReadFile` 不返回 Report ID 首字节，Linux `hidraw` read 会带——两套 backend 必须在一个共享层里把差异抹平（详见 `PROTOCOL.md` §6）。

## 5. 测试接缝与验收（D7 = 甲）

### 5.1 逻辑层（CI 全自动，**不启 MC**）

`FakeBackend` 接收脚本化 `ControllerState` 序列，断言：

- 死区内（|v| < threshold）输出严格 `0.0`
- 左摇杆 45° 时模拟量结果**不是** ±1/0 的组合（证明走的是 B 类注入而非 A 类按键）
- 虚拟光标坐标 → `slotUnderMouse` 解析到期望 slot index
- 设备拔出 → `unPressAllKeys()` 被调用，且下一帧所有 KeyBinding 为释放态
- LizardGuard（3s）与 haptics（40ms）节奏可用假时钟驱动验证
- `TritonProtocol` 的 0x42 解析：对录制的真实帧做快照断言（报告长度/ID 漂移即失败 → R2 的早期预警）

### 5.2 集成层（人工清单，**双基线各跑一次**）

1. 左摇杆→平地连续角度移动（非 8 向）
2. 右摇杆→视角，幅度单调；松手即停无漂移
3. 箱子 GUI：虚拟光标到 slot → 按键捾起/放下生效
4. 按钮类 GUI（"Done" / 创造标签页）可点
5. 热插拔：拔插后 3s 内恢复，无卡键
6. 禁用 mod / 关闭配置后，键鼠行为与原版一致（无残留注入）
7. （仅记录不设门槛）HID 帧→玩家位移的端到端延迟基线值

## 6. 参考实现优先级

1. `MrCrayfish/Controllable`（MIT）— 架构蓝本：SDL2 枚举、虚拟指针、径向菜单、服务端关模拟移动。
2. `ElSublimePeluca/GamepadCompanionVS` — GUI 虚拟指针 + 12 槽径向菜单 + Ctrl/Shift 修饰切换的具体做法。
3. `libsdl-org/SDL` `SDL_hidapi_steam_triton.c` — Triton 协议的**权威**实现（照抄字节布局与心跳节奏）。
4. `ljsimin/MinecraftJoypadSplitscreenMod` — 1.7.10 时代在 MC 里做虚拟光标的可行路径（含踩坑）。
5. `johnson-cooper/xinput-mod`（1.4.7）+ JXInput — 老版本 MC 里 JNI/JNA 直读手柄的先例。
