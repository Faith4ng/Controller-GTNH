# 架构

2026-09-15 重写为**实际实现**的描述。原设计草案中未落地的分支（Mixin 补丁层、独立读取线程、
`InputRouter`、`ConflictGuard`、`HapticsEngine`、多 backend、`ControllerState.capabilities`）
已删除——实现走了一条更保守的路，见下文各节的"为什么"。

## 1. 数据流

全部发生在 **MC 客户端主线程**。`ControllerInputHandler` 是唯一把控制器接进 MC 的类，
由两个事件驱动：`ClientTickEvent`（START，管按键与 GUI）与 `RenderTickEvent`（END，管视角与指针）。

```
ClientTickEvent.START ─┐
RenderTickEvent.END  ──┤
                       ↓
              ControllerInputHandler
                       │
   ┌───────────────────┴────────────────────────────────────────┐
   │ 设备开启（首次 / 每 100 tick 重试）                          │
   │  ensureBackend()                                            │
   │    → BackendProvider.create()                               │
   │    → TransportBackendProvider                               │
   │        → TransportClassLoader.openHid4Java()   嵌套 jar 解包 │
   │        → Hid4JavaLink.enumerate(VID)  → 按 path 去重        │
   │        → new TritonBackend(link, target, clock)             │
   │    → TritonBackend.open()                                   │
   │        → disableLizardMode() + enableImu()  （feature 报告）│
   └─────────────────────────────────────────────────────────────┘

   帧 → 状态
   poll() → HidLink.read(buf, 0)         非阻塞
          → ReportStream.accept(...)     108B 合帧拆成两帧 / 未知 id 丢弃
          → TritonProtocol.parse(...)    纯 Java 8，字节布局集中在此
          → Frame.toState()              缩放 → ControllerState
          → 单 poll 内按钮按位或           265Hz 采样不丢按下

   状态 → MC
   ├─ GameKeyInjector.sample() → ButtonGate（265Hz→20Hz 闸门）
   │      → KeyBinding.setKeyBindState(玩家自己的键位) + onTick
   ├─ LookControl.update() → Entity.setAngles(yaw, pitch)
   ├─ GuiNavigator.update()/updatePointer() → GuiCursor + GuiFocus
   │      → Mouse.setCursorPosition() + 同包桥接类直调 GuiScreen
   │      → 列表边缘滚动（GuiSlot.scrollBy / Forge scrollDistance）
   │      → 滑条左右调值（合成 mousePressed）
   └─ applyHaptics() → TritonBackend.setHaptics() → output 报告（40ms 重发）
```

## 2. 关键决定

| 决定 | 实现 | 为什么 |
|---|---|---|
| **零 Mixin、零 ASM、零字节码改写** | 把桥接类放进 vanilla 包（`net.minecraft.client.gui.*`），靠**包内可见**调 `GuiScreen` 的 protected 方法；调用点经 SRG 重映射后对玩家有效。**Forge 自己的包不能这么做**（jar 有签名，见 `DECISIONS.md` §二十二），那里只能用反射 | `usesMixins = false`；MVP 不需要改 vanilla 逻辑，只需要**调用**它。少一个 ASM 依赖少一类崩溃 |
| **零线程，HID 在主线程非阻塞读** | `Hid4JavaLink` 显式 `setNonBlocking(true)`，`read(buf, 0)` | 独立读取线程要处理同步、生命周期、退出清理，而 MC 的 tick 本身已提供稳定节拍 |
| **抽象帧 `ControllerState` 字段固定** | 不可变 final 字段（buttons / 双摇杆 / 双扳机 / 双触控板 / IMU / `playerIndex`），无 `capabilities` | 当前只有一个真实 backend（Triton）。Xbox 手柄支持尚未实现，`capabilities` 是那时的设计，现在加了就是空壳 |
| **按键注入走玩家自己的键位** | `KeyBinding.setKeyBindState(gs.keyBindXxx.getKeyCode(), …)` + `onTick`；未绑定的 code==0 直接跳过 | 尊重玩家的键位配置；不伪造 OS 键盘事件 |
| **视角用 `Entity.setAngles`** | `LookControl` 出增量 → 乘灵敏度曲线 → 交给原版方法 | 它是公开 API，`EntityRenderer` 自己也用它 |
| **GUI 用真实 OS 指针** | `GuiCursor` 做数学，`Mouse.setCursorPosition` 落地；点击/拖拽经桥接类直调 `GuiScreen.mouseClicked` 等 protected 方法 | LWJGL2 的事件队列由 native 填充，Java 侧无法干净注入；直接用真实指针则 tooltip、悬停高亮等原版行为自动正确 |
| **传输隔离用嵌套 jar + 私有 loader** | 主 jar 内嵌 `META-INF/controllergtnh/transport-hid4java.jar` + hid4java + jna；`TransportClassLoader` 解包到临时文件、child-first 加载 | MR-JAR 在 1.7.10 不生效（`LaunchClassLoader` 与 lwjgl3ify 都忽略 `META-INF/versions/*`）。详见 `DECISIONS.md` D5 |
| **`TransportPolicy` 决定委托方向** | `com.controllergtnh.api.*` 恒 parent-first；`com.sun.jna.*` 看父加载器有无可用版本（≥5.8.0）→ 有则共享、无则隔离；hid4java 恒隔离 | 两份不同版本 JNA 同进程会死在 `Native.<clinit>`。游戏侧已有 JNA 时共享它是唯一安全解 |
| **265Hz 采样闸到 20Hz tick** | `ButtonGate`：sticky 采样 + 释放延迟一 tick；`clearAll` 保证静默时全释放 | 265Hz 帧里的一次短按必须被 20Hz tick 看到；设备拔出时必须立刻松开所有键 |

## 3. 模块划分（实际）

```
src/main/java/com/controllergtnh/
  ControllerMod           @Mod 入口，只接 preInit/init
  api/                    ControllerState、DeviceBackend、HidLink、HidLinkFactory
  triton/                 TritonProtocol（字节布局/报文构造）、ReportStream（成帧）、TritonBackend
  transport/              TransportClassLoader、TransportPolicy、TransportException
  client/                 ControllerInputHandler（唯一胶水）
                          GameKeyInjector + ButtonGate（按键）
                          LookControl（视角）
                          GuiNavigator + GuiCursor + GuiFocus（GUI）
                          TransportBackendProvider（造 backend）
                          DevSignalBackend（debug.fakeBackend 的脚本信号）
  config/                 ControllerSettings、ControllerConfigGui、ControllerGuiFactory
  proxy/                  CommonProxy / ClientProxy（FML 注册）
src/transport/java/       Hid4JavaLink、Hid4JavaLinkFactory —— 独立源集，
                          以 --release 8 + hid4java/JNA 为 classpath 单独编译成嵌套 jar
src/main/java/net/minecraft/client/gui/
                          ControllerGtnhGuiBridge、inventory/ControllerGtnhContainerBridge、
                          inventory/ControllerGtnhCreativeScroll —— 同包桥接类
```

**硬约束**：`TritonProtocol`、`ReportStream`、`ControllerState` 必须与传输实现无关（只依赖 `byte[]`
与抽象帧）。这是"协议代码只写一份"的前提，也是 E5 双基线成立的条件。

## 4. lwjgl3ify 环境的两个坑

- lwjgl3ify 用 ASM 把字节码里的 `org/lwjgl/` 引用**重写成 `org/lwjglx/`**（LwjglRedirectTransformer）。
  想直连真 LWJGL3（`org.lwjgl.glfw.GLFW` 等）必须给类加 `@Lwjgl3Aware` 或 manifest
  `Lwjgl3ify-Aware: true`，否则引用被默默改写。**用字符串类名反射可以避开这个改写**。
- 当前实现的传输路径不经过 LWJGL（hid4java 直调 hidapi），因此不受第一条影响；但若将来加
  JInputBackend，其 DirectInput 合并轴还原逻辑在 lwjgl3ify 下实际跑在 `org.lwjglx.input`
  兼容层上，行为与真 LWJGL2 **不保证一致** → 必须两侧分别实测（并入 E3）。

## 5. 测试

`src/test/java` 下 **11 个测试类、131 个 `@Test`**，全部为纯 JVM 单元测试（不启 MC、不需硬件）：

| 测试类 | 覆盖 |
|---|---|
| `TritonProtocolTest` | 真机录制帧的逐字段解码、缩放、feature/rumble 报文布局、截断与未知 id 不抛 |
| `TritonBackendTest` | open 双 feature 写、单一 poll 取最新帧、3s 蜥蜴心跳、40ms 触觉重发、空槽探测、死链 |
| `ReportStreamTest` | 108B 合帧拆分、seq 环绕与跳帧统计、未知 id 丢弃 |
| `TransportClassLoaderTest` | 隔离双身份、api 契约单身份、资源不外泄、缺传输报错 |
| `TransportPolicyTest` | 委托策略与 JNA 版本地板 |
| `ButtonGateTest` | 单 tick 内的 tap、释放延迟、静默自动释放 |
| `LookControlTest` | 触控板/摇杆切换、首帧播种、噪声过滤、灵敏度曲线 |
| `GuiCursorTest` / `GuiFocusTest` | 指针数学与坐标互转、焦点矩形规则（含容器内垂直重叠、最上面控件、按压抑制） |
| `ControllerGtnhGuiBridgeTest` | 列表条目点击派发（扩展列表一次 press/release、纯 `GuiSlot` 的双击语义）、滑条**最小步长实测**（FOV 1 度、帧率 10、连续项 1%）、Forge 列表行可见性边界 |
| `DevSignalBackendTest` | 脚本后端的生命周期与全释放 |

集成层（人工清单）见 `docs/MANUAL-TEST.md`。

## 6. 参考实现优先级

1. `MrCrayfish/Controllable`（MIT）— 架构蓝本：虚拟指针、径向菜单、服务端关模拟移动。
2. `libsdl-org/SDL` `SDL_hidapi_steam_triton.c` — Triton 协议的**权威**实现（字节布局与心跳节奏）。
3. `ElSublimePeluca/GamepadCompanionVS` — GUI 虚拟指针 + 径向菜单的具体做法。
4. `ljsimin/MinecraftJoypadSplitscreenMod` — 1.7.10 时代在 MC 里做虚拟光标的可行路径（含踩坑）。
5. `johnson-cooper/xinput-mod`（1.4.7）+ JXInput — 老版本 MC 里直读手柄的先例。
