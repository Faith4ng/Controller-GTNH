## 测量

结论：**存在明显的单文件过大问题**。31 个生产 Java 文件中，7 个超过 300 LOC；`GuiNavigator` 达 1498 LOC、91 个字段，已经显著妨碍 AI Agent 安全编辑。

**口径**

- LOC：与 `wc -l` 一致；`read` 的 EOF 探针会多报告末尾空哨兵行，因此表中减 1。
- 方法数：构造器、抽象/default 方法、内部类方法均计入；用声明 grep 找候选，再用 `read` 核对多行签名和花括号。
- 最长方法：从声明到配对 `}`，含首尾行。
- 分支：正则 `\b(if|else|case|catch)\b|\?\?|&&|\|\|` 的**命中行数代理**；为可复现的原始 grep 口径，注释命中也保留。
- 字段数：类作用域变量声明，多个 declarator 分别计；含命名内部类字段。
- 内部类：命名嵌套 class/interface/enum，不计匿名类。

**实际执行的只读命令/工具调用**

```text
git ls-files src/main/java src/transport/java src/test
read(path=".../GuiNavigator.java", offset=10000, limit=1)
grep(path="src/main/java", glob="*.java",
     pattern="^[[:space:]]*(public|protected|private|static|final|...).*\\{[[:space:]]*$")
grep(path="<file>", pattern="\\b(if|else|case|catch)\\b|\\?\\?|&&|\\|\\|")
```

原始输出摘录：

```text
$ git ls-files src/main/java src/transport/java src/test
src/main/java/com/controllergtnh/ControllerMod.java
...
src/transport/java/com/controllergtnh/transport/hid4java/Hid4JavaLinkFactory.java

read GuiNavigator.java @10000:
Offset 10000 is beyond end of file (1499 lines total)
read ControllerInputHandler.java @10000:
Offset 10000 is beyond end of file (562 lines total)
read ControllerGtnhGuiBridge.java @10000:
Offset 10000 is beyond end of file (863 lines total)

grep 方法候选：
GuiNavigator.java:125: public void update(...)
GuiNavigator.java:162: private void buildTargets(...)
GuiFocus.java:108: public static Target next(...)
ControllerGtnhGuiBridge.java:538: public static boolean adjustSlider(...)
TritonProtocol.java:358: private static Frame parseState(...)

grep 分支：
ControllerInputHandler.java:97: if (event.phase != Phase.START) {
ControllerInputHandler.java:312: case 0x1:
GuiNavigator.java:1288: if (heldButton == BUTTON_LEFT ? left : right) {
```

生产源共 **31 个**（`src/main` 29、`src/transport` 2）；加 `src/test` 15 个正好是仓库所述 46 个 Java 文件。

| 文件（省略 `src/.../java/`） | LOC | 方法 | 最长 | 分支代理 | 字段 | 内部类 |
|---|---:|---:|---:|---:|---:|---:|
| main/com/controllergtnh/ControllerMod.java | 49 | 2 | 5 | 0 | 4 | 0 |
| main/com/controllergtnh/api/ControllerState.java | 197 | 13 | 32 | 0 | 45 | 1 |
| main/com/controllergtnh/api/DeviceBackend.java | 53 | 8 | 1 | 0 | 0 | 0 |
| main/com/controllergtnh/api/HidLink.java | 76 | 9 | 9 | 0 | 4 | 1 |
| main/com/controllergtnh/api/HidLinkFactory.java | 25 | 2 | 1 | 0 | 0 | 0 |
| main/com/controllergtnh/client/BackendProvider.java | 17 | 1 | 1 | 0 | 0 | 0 |
| main/com/controllergtnh/client/ButtonGate.java | 126 | 8 | 24 | 13 | 5 | 1 |
| main/com/controllergtnh/client/ControllerInputHandler.java | **561** | 15 | **92** | **82** | 26 | 0 |
| main/com/controllergtnh/client/DevSignalBackend.java | 123 | 11 | 33 | 5 | 6 | 0 |
| main/com/controllergtnh/client/GameKeyInjector.java | **368** | 15 | 48 | 49 | 20 | 0 |
| main/com/controllergtnh/client/GuiCursor.java | 114 | 12 | 32 | 6 | 3 | 0 |
| main/com/controllergtnh/client/GuiFocus.java | **340** | 12 | **111** | 36 | 15 | 1 |
| main/com/controllergtnh/client/GuiNavigator.java | **1498** | **42** | 88 | **126** | **91** | 1 |
| main/com/controllergtnh/client/LookControl.java | 172 | 7 | 45 | 18 | 12 | 0 |
| main/com/controllergtnh/client/TransportBackendProvider.java | 100 | 2 | 34 | 17 | 4 | 0 |
| main/com/controllergtnh/config/ControllerConfigGui.java | 43 | 2 | 14 | 0 | 0 | 0 |
| main/com/controllergtnh/config/ControllerGuiFactory.java | 38 | 4 | 4 | 0 | 0 | 0 |
| main/com/controllergtnh/config/ControllerSettings.java | 276 | 5 | **149** | 5 | 31 | 0 |
| main/com/controllergtnh/proxy/ClientProxy.java | 86 | 4 | 17 | 7 | 3 | 1 |
| main/com/controllergtnh/proxy/CommonProxy.java | 34 | 2 | 10 | 1 | 2 | 0 |
| main/com/controllergtnh/transport/TransportClassLoader.java | 255 | 13 | 24 | 30 | 7 | 0 |
| main/com/controllergtnh/transport/TransportException.java | 24 | 2 | 4 | 0 | 1 | 0 |
| main/com/controllergtnh/transport/TransportPolicy.java | 94 | 4 | 17 | 13 | 3 | 0 |
| main/com/controllergtnh/triton/ReportStream.java | 151 | 9 | 37 | 20 | 11 | 1 |
| main/com/controllergtnh/triton/TritonBackend.java | **301** | 23 | 50 | 27 | 22 | 1 |
| main/com/controllergtnh/triton/TritonProtocol.java | **529** | 28 | 80 | 22 | **95** | 2 |
| main/net/minecraft/client/gui/ControllerGtnhGuiBridge.java | **862** | **52** | 36 | **86** | 17 | 0 |
| main/net/minecraft/client/gui/inventory/ControllerGtnhContainerBridge.java | 30 | 2 | 4 | 0 | 0 | 0 |
| main/net/minecraft/client/gui/inventory/ControllerGtnhCreativeScroll.java | 90 | 6 | 27 | 14 | 3 | 0 |
| transport/com/controllergtnh/transport/hid4java/Hid4JavaLink.java | 135 | 9 | 27 | 18 | 2 | 0 |
| transport/com/controllergtnh/transport/hid4java/Hid4JavaLinkFactory.java | 25 | 2 | 3 | 0 | 0 | 0 |

## 阈值

| 档位 | 阈值 | 文件 |
|---|---|---|
| 严重 | >1000 LOC | `GuiNavigator` |
| 高风险 | 601–1000 | `ControllerGtnhGuiBridge` |
| 超标，应拆 | 301–600 | `ControllerInputHandler`、`TritonProtocol`、`GameKeyInjector`、`GuiFocus`、`TritonBackend` |
| 观察 | 201–300 | `ControllerSettings`、`TransportClassLoader` |
| 健康 | ≤200 | 其余 22 个 |

理由：

1. 600–1500 LOC 往往会占掉一次 Agent 任务的大部分上下文，设计说明和调用方被挤出。
2. 精确 `edit` 依赖唯一文本；91 个字段、42 个方法使相似状态块和重复条件增多，匹配错块风险上升。
3. 多责任共享可变状态导致“改 A 碰 B”：例如焦点、OS 光标、点击状态均在一个 `GuiNavigator` 对象中。
4. grep 命中动辄上百行，Agent 必须二次追踪字段所有者、生命周期和平台约束，定位成本高。
5. 300 LOC 不是绝对失败；`GuiFocus` 较内聚，但其 111 行核心方法仍应抽成可独测策略。

## 责任清单

| 超标文件 | 当前混合职责（真实行号） |
|---|---|
| `GuiNavigator.java` | `46-124` GUI/点击/滚动状态；`125-249` 收集按钮、容器槽、Vanilla/Forge 列表目标；`250-507` 焦点初始化、重复、滑条和列表边界导航；`508-757` 自由指针吸附与高亮绘制；`758-907` 焦点视觉状态及 screen 生命周期；`908-1272` stick/pad 移动、lwjgl3ify Y 补偿、透明 cursor、鼠标接管；`1273-1498` 左右键拖放、Shift 反射、列表双击、滚动和 Escape。 |
| `ControllerGtnhGuiBridge.java` | `38-89` protected GUI 输入/按钮桥；`90-151` 发现 Vanilla/Forge 列表；`153-386` Forge 列表反射、几何、滚动和激活；`387-499` Vanilla 扩展条目控件反射；`501-764` Vanilla/Forge/声音滑条步进；`766-851` GuiSlot 几何与激活；`853-862` close/key 桥。 |
| `ControllerInputHandler.java` | `31-94` 后端、GUI、诊断、热键状态；`96-187` client tick 总编排；`188-240` render tick/高亮事件；`242-309` dev script 与热插拔生命周期；`310-379` 按钮诊断格式；`381-423` look/haptic；`424-506` 菜单、hotbar、inventory 动作；`507-561` 诊断聚合输出。 |
| `TritonProtocol.java` | `31-167` USB/report/settings/button/长度常量；`168-239` feature 与 rumble 构造；`240-319` `Kind`/`Frame` 数据模型及 `toState`；`320-437` 报告分类和二进制解析；`438-529` 单位缩放及小端读取。 |
| `GameKeyInjector.java` | `35-110` 动作槽位、绑定和反射状态；`111-158` ControllerState→动作映射；`159-224` gate 提交、重申、释放；`225-309` `KeyBinding` 私有字段探测/写入；`310-368` Sink 派发与日志命名。 |
| `GuiFocus.java` | `13-76` 方向/阈值/Target 模型；`88-218` 横纵方向选择算法；`219-252` 几何辅助；`259-295` 同行移动与环绕；`307-340` topmost/nearest 初始选择。 |
| `TritonBackend.java` | `27-73` 时钟、链路及运行状态；`74-152` open/close 与 IMU/Lizard 初始化；`153-202` 有界轮询、Frame 消费和短按 latch；`203-248` haptic 调度；`249-270` watchdog refresh；`271-301` 诊断查询。 |

## 拆分蓝图

| 原文件 | 新类/package、职责与预计 LOC | 迁移类型 | 主要风险 |
|---|---|---|---|
| `GuiNavigator` | `client.gui.GuiTargetCollector`：采集目标，180；`GuiFocusController`：焦点/repeat/list 边界，260；`GuiPointerController`：stick/pad/OS 指针与 modality，340；`GuiClickDispatcher`：点击、拖放、Shift、Escape，220；`GuiHighlightRenderer`：视觉绘制，150；原类保留约 180 LOC facade。 | 采集/绘制纯移动；Pointer 引入 `PointerPlatform`；其余改内部调用 | 每 tick 分配、共享 cursor/focusOwner 生命周期；Shift 状态必须 `finally` 清除；lwjgl3ify Y 翻转和未激活窗口不得回归。 |
| `ControllerGtnhGuiBridge` | 保留 `net.minecraft...ControllerGtnhGuiBridge` 约 110 LOC，仅 protected 调用；`client.gui.VanillaListAccess` 210；`ForgeScrollingListAccess` 210；`EntryControlReflector` 150；`GuiSliderAdjuster` 220。 | 需给最小 bridge 增加 GuiSlot primitive；改 `GuiNavigator` 调用方 | protected/package 权限和 reobf 是硬约束；不能把类放进已签名的 `cpw.mods.fml.client` 包（现有说明 `:153-179`）；反射缓存/失败标志必须保持 sticky。 |
| `ControllerInputHandler` | `client.input.BackendSession`：重连/guard/provider，120；`FrameInputLoop`：tick/render 编排，140；`WorldActionController`：look/haptic/menu/hotbar/inventory，170；`InputDiagnostics`：边沿统计和日志，100；原 event handler 约 90。 | 引入 `BackendSession` 接口；保留构造器可避免改 `ClientProxy:46-48` | START/END phase、同 tick inventory 抑制顺序、双 poll 频率、provider 热切换必须不变。 |
| `TritonProtocol` | `triton.protocol.TritonIds` 150；`TritonReportBuilder` 80；`TritonFrame`/`TritonKind` 120；`TritonDecoder` 130；`TritonScaling` 70；原类 50 LOC 兼容 facade。 | 大部纯移动；若去 facade 则改全部调用方 | 公共常量及 `Frame` 是源码 API；54/46/48 字节变体、时间戳偏移和 Windows padding 不可混淆。 |
| `GameKeyInjector` | `client.input.ControllerBindingMapper`：状态→槽位，110；`KeyBindingAccess`：反射探测/写入，130；`InputSlotNames`：常量和日志名，60；原 injector/gate facade 100。 | Mapper 纯移动；Access 需接口注入；调用方可保持不变 | `pressed` 与 `pressTime` 不能探错；共享 keyCode 冲突规避、rising-edge 队列及 held reassert 顺序。 |
| `GuiFocus` | `client.focus.FocusTarget` 40；`DirectionalFocusStrategy` 165；`RowFocusStrategy` 80；`InitialFocusStrategy` 55；原 `GuiFocus` facade 60。 | 纯移动；可先保留 `GuiFocus.Target` 适配层 | Target 类型身份变化会破坏测试/import；浮点 tie-break、垂直 overlap 与同行 wrap 必须逐断言保持。 |
| `TritonBackend` | `triton.backend.TritonConnection`：open/close/guard，100；`TritonPoller`：有界读与 latch，105；`HapticScheduler`：重发/stop，80；原 backend facade 90。 | 需要内部 `FrameSink`/Clock 接口；外部 API 保持 | open 失败清理、empty Puck slot、短按跨帧 latch、64-frame 上限和 haptic cadence 都是时序敏感点。 |

观察档暂不强拆：`ControllerSettings` 虽有 149 行 `load()`（`ControllerSettings.java:103-251`），但内容是线性配置映射；优先用配置描述表缩短。`TransportClassLoader` 责任较集中，保持现状比增加 classloader 接口更安全。

## 测试影响

| 测试 | 受影响内容与调整 |
|---|---|
| `ControllerGtnhGuiBridgeTest.java:114-219` | 6 个测试直接调用 list 激活、Forge 几何和 slider step。迁移后分别移到 `VanillaListAccessTest`、`ForgeScrollingListAccessTest`、`GuiSliderAdjusterTest`；若保留 facade，原断言继续作为兼容测试。 |
| `GuiFocusTest.java:95-445` | 25 个测试覆盖方向、容器几何、wrap、topmost/nearest；若 `Target` 顶层化需改 import。建议按三种 Strategy 分文件，但保留原所有 `assertSame/assertNull`，尤其 `:121-130`、`:310-323` 的回归断言。 |
| `TritonProtocolTest.java:30-222` | 15 个测试按 builder/decoder/scaling 拆文件；`Frame/Kind` 更名时更新类型。真实 54-byte frame、时间戳偏移、buffer 不变及 report layout 断言不得改弱。 |
| `TritonBackendTest.java:66-234` | 14 个测试分别落到 Connection/Poller/Haptic；`MAX_FRAMES_PER_POLL` 和 `featureAccepted` 当前包可见（`:101-108`、`:185-188`），移动 package 后需测试同包或提供 package-private adapter。 |
| `ReportStreamTest.java:16-35` | 使用 `TritonProtocol.Frame`；改为 `TritonFrame` 或通过 facade 保持。 |
| `LookControlTest.java:24,64`、`DevSignalBackendTest.java:111`、`ScriptedHidLink.java:37` | 仅依赖按钮/PID 常量；保留 `TritonProtocol` 常量别名则无需修改，否则改 import 到 `TritonIds`。 |
| 现有测试空白 | 没有测试直接引用 `GuiNavigator`、`ControllerInputHandler`、`GameKeyInjector`。拆前应新增 `GuiPointerControllerTest`、`GuiClickDispatcherTest`、`BackendSessionTest`、`ControllerBindingMapperTest`，否则最大拆分只能靠编译和手测发现时序回归。 |

只读审计未运行 Gradle：测试会写 `build/`，与本任务“禁止落盘”冲突。

## 优先级

**只先拆一个：`GuiNavigator.java`。**

它同时是最大文件（1498 LOC）、字段最多（91）、分支定位成本最高（126 命中行），混合了目标发现、焦点状态机、渲染、OS cursor、平台兼容和输入派发；任何局部修改都可能碰到远处共享状态。首步应先纯移动 `GuiHighlightRenderer` 和 `GuiTargetCollector`，再以 `PointerPlatform` 隔离 LWJGL，最后处理点击/焦点状态机。相比之下，862 行 Bridge 虽大，但方法短且已有 6 个直接测试，AI 修改风险略低。
