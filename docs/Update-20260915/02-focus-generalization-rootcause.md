## 链路

1. **注册入口**
   - `ClientProxy` 把同一个 `ControllerInputHandler` 注册到 FML tick bus 与 Forge GUI draw bus：`src/main/java/com/controllergtnh/proxy/ClientProxy.java:46-58`。
   - GUI 按键/焦点入口是 `ClientTickEvent.START`：`src/main/java/com/controllergtnh/client/ControllerInputHandler.java:96`。
   - GUI 自由指针入口是 `RenderTickEvent.END`：`src/main/java/com/controllergtnh/client/ControllerInputHandler.java:188`。

2. **输入采样与路由**
   - 主 tick `backend.poll()` → `ControllerState`：`ControllerInputHandler.java:134-135`。
   - 先处理背包键关闭，避免同 tick 重开：`ControllerInputHandler.java:148`、`:491-500`。
   - `GameKeyInjector.sample(...,!guiOpen)` 锁住 GUI 后方移动：`ControllerInputHandler.java:151-153`。
   - GUI 打开时进入 `guiNav.update`：`ControllerInputHandler.java:157-164`。
   - render tick 再 poll；GUI 内调用 `updatePointer`，世界内调用 `applyLook`：`ControllerInputHandler.java:202-214`。

3. **屏幕切换**
   - 每次比较 `mc.currentScreen != screen`：`src/main/java/com/controllergtnh/client/GuiNavigator.java:125-133`、`:508-520`。
   - `enter` 居中指针、清空旧焦点并重置重复计时：`GuiNavigator.java:859-876`。
   - 清理焦点/owner/targets：`GuiNavigator.java:878-894`；GUI 关闭或断线走 `reset`：`:896-905`。
   - draw 时再次校验正在画的 screen，修复过跨屏残影：`GuiNavigator.java:632-636`；来源 commit `ca53f4d`。

4. **焦点图构建与控件识别**
   - 每 tick 重建，而非缓存：`GuiNavigator.java:153-162`。
   - `GuiScreen.buttonList` → 可见、启用的 `GuiButton`：`GuiNavigator.java:164-171`；protected 读取由 bridge：`src/main/java/net/minecraft/client/gui/ControllerGtnhGuiBridge.java:66-76`。
   - `GuiContainer.inventorySlots` → 16×16 `Slot`：`GuiNavigator.java:174-186`；容器原点 bridge：`src/main/java/net/minecraft/client/gui/inventory/ControllerGtnhContainerBridge.java:22-28`。
   - 反射扫描 screen 字段中的 vanilla `GuiSlot`：`ControllerGtnhGuiBridge.java:79-112`；每个可见 row 变 target：`GuiNavigator.java:191-220`。
   - `GuiListExtended` 私有 entry button 再反射：`ControllerGtnhGuiBridge.java:390-493`。
   - 另扫 Forge `GuiScrollingList`：`ControllerGtnhGuiBridge.java:114-145`；行 target：`GuiNavigator.java:223-247`。

5. **初始落点与方向移动**
   - 非容器取最上方；容器取中心最近：`GuiNavigator.java:250-272`。
   - 每 tick 以几何位置重新锚定新 target：`GuiNavigator.java:273-281`。
   - 双摇杆取各轴绝对值较大者；阈值 0.55：`GuiNavigator.java:292-316`。
   - repeat/方向切换：`GuiNavigator.java:318-341`。
   - 纯矩形方向算法、同行 wrap、topmost/nearest：`src/main/java/com/controllergtnh/client/GuiFocus.java:77-212`、`:240-307`、`:309-353`、`:364-380`。
   - 现有几何算法已有纯 JVM 测试：`src/test/java/com/controllergtnh/client/GuiFocusTest.java:96`、`:297`、`:408`。

6. **确认、拖拽、文本键**
   - A/右触控板点击/R2 → 左键；X → 右键；L2 临时写 Shift 状态：`GuiNavigator.java:1273-1312`。
   - 普通控件经 bridge 调 screen 自己的 `mouseClicked/drag/release`：`ControllerGtnhGuiBridge.java:38-50`。
   - 列表 row 绕过普通 screen click：`GuiNavigator.java:1419-1454`；vanilla/extended 分派：`ControllerGtnhGuiBridge.java:833-850`；Forge：`:367-384`。
   - B 走 screen 自己的 `keyTyped(Esc)`：`GuiNavigator.java:1488-1497`、`ControllerGtnhGuiBridge.java:859-861`。
   - 确认关闭屏幕后 A 不再顺带跳跃，由 `ButtonGate.suppressUntilReleased` 消费：`GameKeyInjector.java:142-148`、`ButtonGate.java:67-84`；commit `9696064`。

7. **滚动**
   - 聚焦列表边缘时，vanilla `GuiSlot.scrollBy` 与 Forge 反射 scroll：`GuiNavigator.java:406-451`。
   - 无相邻 target 时创造栏专用滚动：`GuiNavigator.java:386-395`。
   - 自由指针模式 D-pad 创造栏滚动及连发：`GuiNavigator.java:1461-1486`。
   - 创造栏实际改 `currentScroll` 并调 package-private `ContainerCreative.scrollTo`：`src/main/java/net/minecraft/client/gui/inventory/ControllerGtnhCreativeScroll.java:39-63`。

8. **滑块、列表、文本框特判**
   - 左右优先尝试调 slider；成功即不移动焦点：`GuiNavigator.java:356-373`。
   - owner/entry control 扫描与 slider 分派：`ControllerGtnhGuiBridge.java:538-613`。
   - vanilla option 最小步长探测：`:627-651`；Forge slider 精度：`:654-675`；音量 slider：`:678-693`。
   - 列表特判如上。
   - **没有任何 `GuiTextField` 识别**；自由鼠标可点文本框，但焦点图不会收录它。代码甚至把 text field 明确视为“不吸附对象”：`GuiNavigator.java:526-537`。

## leak 证据

### 量化

按可复核的词法口径统计当前 GUI 路径：

- **38 个显式 GUI 类型谓词**（每个 `instanceof`/`isAssignableFrom` 算一次），位于 **3 个文件**：
  - `GuiNavigator.java` 10 个；
  - `ControllerGtnhGuiBridge.java` 25 个；
  - `ControllerGtnhCreativeScroll.java` 3 个。
- 另有 **13 个硬编码身份假设**：Forge 私有成员名 9 个、创造栏双字段名 2 个、slider 的 button-id 语义 2 个。
- 因而 widget 导航共有 **51 个类型/身份决策原子，散布 3 文件**。
- 若把“Menu 直接构造 `GuiIngameMenu`”也算具体 screen 特判，则为 **52 个、4 文件**：`ControllerInputHandler.java:424-441`。
- 没有硬编码“第 N 个按钮/第 N 行”的索引；但有几何魔数，见下表。

### 穷举清单

| 位置 | 特判对象与原因 | 历史证据 | 能否泛化 |
|---|---|---|---|
| `GuiNavigator.java:174,181,266,464,574,581` | `GuiContainer`/`Slot`：收集、初始焦点、slot 样式、吸附 | `f383018` 假设“所有东西是 button/slot”；`c97c98b` 加焦点 | 可以：节点声明 `role=SLOT`、bounds、initial hint |
| `GuiNavigator.java:411,1422` | vanilla `GuiSlot`：边缘滚动、确认 | `5cd020a`：世界列表既非 button 也非 slot；`dd8b5ac`：需单击/双击语义 | 可以：`Scrollable`、`Activatable` 能力 |
| `GuiNavigator.java:434,1440` | Forge `GuiScrollingList`：边缘滚动、确认 | `76713d9`：Forge list 不继承 `GuiSlot` | 可以：单独 Forge adapter，不应留在 navigator |
| `ControllerGtnhGuiBridge.java:96,102` | 反射字段类型与 cast 前运行时再测 `GuiSlot` | `5cd020a`：避免按每个 screen 字段名适配 | 已是较好的泛化发现器，但只泛化到一个继承族 |
| `ControllerGtnhGuiBridge.java:129,135` | 同样扫描 `GuiScrollingList` | `76713d9`：mod list 漏掉 | 合并为“对象图 child provider” |
| `ControllerGtnhGuiBridge.java:423`（2 个谓词）, `:427,437,443,475,483` | `GuiConfigEntries` 排除、`GuiListExtended`、`IGuiListEntry`、`GuiKeyBindingList`、entry 内 `GuiButton` | `75e95f0`：options/key-binding row 内有独立按钮 | 能部分泛化为 child-node 发现；“buttonless category 不可点”仍需 adapter 语义 |
| `ControllerGtnhGuiBridge.java:539,542,558` | owner 是 `GuiButton` 或 `GuiListExtended`，再找实际按钮 | `75e95f0`：owner 被保存成 list，调整时只能重新扫描 entry | 应消除：target 直接携带 `adjust()`，不要保存裸 owner |
| `ControllerGtnhGuiBridge.java:578,581` | `GuiSlider`、`GuiOptionSlider` | `75e95f0`：左右应改值而非离开 | 可泛化成 `Adjustable`，实现仍由各 adapter 负责 |
| `ControllerGtnhGuiBridge.java:683` | screen 必须是 `GuiScreenOptionsSounds` | `75e95f0`：旧 `getEnclosingClass()` 在重写 jar 中失效 | 不能可靠 duck-type；适合一个 sound-slider adapter |
| `ControllerGtnhGuiBridge.java:706` | entry 继承层里扫描 `GuiButton` 字段 | `75e95f0` | 可泛化 child discovery |
| `ControllerGtnhGuiBridge.java:792,794,804,806,816` | `GuiConfigEntries`/`CategoryEntry` 三处几何分支 | `70a2af5`：Forge 配置项点不到 native control | 放进 Forge-config adapter |
| `ControllerGtnhGuiBridge.java:838,841` | `GuiListExtended` 与 `GuiConfigEntries` 激活路径不同 | `70a2af5`：普通 extended dispatch 不足，需额外 `mouseClicked` | 不能靠统一 click 完全推断，但可局部化为 adapter |
| `ControllerGtnhCreativeScroll.java:27,40,44` | `GuiContainerCreative` 与内部 `ContainerCreative` | `0dbcec6`：创造栏只认无法合成的 wheel event | 仍需专用 adapter/bridge |
| `ControllerGtnhGuiBridge.java:154-170` | Forge 成员 `"left","top","field_27261_r","bottom","slotHeight","scrollDistance","applyScrollLimits","getSize","elementClicked"` | `76713d9`、`75e95f0`；Forge jar 已签名，不能补同包类 | 只能封装在 Forge adapter；不能消灭反射脆弱性 |
| `ControllerGtnhCreativeScroll.java:74-77` | `"currentScroll"`/`"field_147067_x"` 双名 | `0dbcec6`：反射字符串不会 reobf | 只能封装；或 AT/Mixin，当前决策不采用 |
| `ControllerGtnhGuiBridge.java:589-590` | `button.id` 当 `GameSettings.Options` ordinal | `75e95f0`：获得 option 自己的最小步长 | adapter 可保留该规则 |
| `ControllerGtnhGuiBridge.java:683-689` | sound screen + `SoundCategory.categoryId == button.id` | `75e95f0`：修复音量 slider 无法识别 | adapter 可保留 |
| `ControllerInputHandler.java:440` | 直接创建 `GuiIngameMenu` | 菜单没有 vanilla key binding | 属于 action routing，不是 widget discovery；合理但仍是具体 screen |
| `GuiNavigator.java:943` | `Class.forName("org.lwjglx.input.Mouse")` | `7a79869`：lwjgl3ify Y 坐标镜像 | 非 widget leak，应移到 pointer backend |
| `GuiNavigator.java:1343-1383` | `"keyDownBuffer"`/`"sdlKeyPressedArray"`，逐 byte 探索 Shift 索引 | `7a79869`：`GuiContainer` 直接查 `Keyboard.isKeyDown(42)` | 非 widget leak，应移到 keyboard injection backend |

未计入 51 的几何/行为魔数包括：slot `16×16`（`GuiNavigator.java:184,589-594`）、GuiSlot/Forge 行偏移 `+4`（`ControllerGtnhGuiBridge.java:324-329,778-783`）、Forge config `150/300/18`（`:795-816`）、Forge 右边探测上限 `1024`（`:352-363`）、创造栏 `1/16`（`ControllerGtnhCreativeScroll.java:17-18`）、slider 探测序列及旧式 5% 回落（`ControllerGtnhGuiBridge.java:515-518`）。

最直接的“补丁增长”提交序列是：

`f383018(button/slot)` → `5cd020a(GuiSlot)` → `dd8b5ac(双击)` → `76713d9(Forge list)` → `70a2af5(Forge config entry)` → `75e95f0(slider/entry button/逐行滚动)`。

它与用户描述完全一致：每次真实 GUI 暴露一个遗漏，就再加一种类型和一条派发路径。

## 抽象判定

**结论：几何算法按角色泛化了，但 GUI 集成层仍主要按控件类建模。**

正例：

- `GuiFocus` 只认矩形和方向，不依赖 MC：`GuiFocus.java:9-13,49-73`。
- `GuiCursor` 是纯坐标数学：`src/main/java/com/controllergtnh/client/GuiCursor.java:3-10`。
- `slotLists` 按字段类型发现，而非按 world/server screen 名字：`ControllerGtnhGuiBridge.java:79-110`。

根因反例：

- `GuiFocus.Target.owner` 只是 `Object`：`GuiFocus.java:59-72`。它没有“可确认、可调值、可滚动、文本、slot 样式”等能力。
- target 构建时知道它是什么，操作时却丢失语义，再在 `moveFocus`、`scrollFocusedList`、`adopt`、`pressListRow` 里反复 `instanceof`。
- entry button 的实际对象被降格为 owner=list：`GuiNavigator.java:201-208`；slider 调整时又反射扫描一次：`ControllerGtnhGuiBridge.java:542-568`。
- 焦点 targets 已支持列表，辅助吸附却仍只扫描 button/slot：`GuiNavigator.java:526-601`。同一种控件要分别补“焦点、吸附、确认、滚动、绘制角色”。
- `GuiTextField` 完全不在模型中，所以 NEI 搜索框必漏。

新增第三方控件族的当前生产代码成本：

- 标准 `buttonList` 中的 `GuiButton` 子类、普通 `Slot`、screen 字段中的 `GuiSlot`：通常 **0 文件**。
- 新控件族：至少改 **2 文件**（`GuiNavigator` 的构图/派发 + `ControllerGtnhGuiBridge` 的识别/动作）。
- 若需要另一个包的 protected/package-private 成员：再加 bridge，合计 **3 文件**；Forge 签名包甚至不能这样做。
- 加回归测试/文档后通常是 **3–5 文件**。

## 候选方案

### 方案 A：能力节点 + 有序 adapter registry（推荐）

**一句话：adapter 把任意旧 GUI 对象一次性转换为“矩形 + 能力”，navigator 永不再看控件类。**

```java
interface UiNode {
    Rect bounds();
    Object stableKey();
    UiRole role();                       // BUTTON, SLOT, ROW, TEXT, OTHER
    boolean activate(Activation kind);   // PRESS, RELEASE, OPEN, CONTEXT
    AdjustResult adjust(int units);      // UNSUPPORTED, MOVED, AT_LIMIT
    ScrollResult reveal(Direction dir);  // UNSUPPORTED, MOVED, AT_END
}

interface ScreenAdapter {
    boolean supports(Object screen);
    void collect(Object screen, List<UiNode> out, VanillaGuiAccess access);
}

interface VanillaGuiAccess {
    List<?> buttons(Object screen);
    void press(Object screen, int x, int y, int button);
    void release(Object screen, int x, int y, int button);
    void drag(Object screen, int x, int y, int button, long elapsedMs);
    void key(Object screen, char ch, int keyCode);
}
```

- 内建 adapter：`buttonList`、container slots、反射 `GuiSlot`、Forge `GuiScrollingList`、Forge config、creative、标准 `GuiTextField`。
- 第三方零改动：其控件若继承标准类、存在于 `buttonList`，或作为可访问字段持有标准 list/text field，自动命中。
- 自绘控件只需一个 adapter，把 bounds 与 click/adjust/scroll 封装进去；注册是唯一扩展点。
- 迁移：中等。重写 `buildTargets` 和 owner 派发，拆分当前 800 行 bridge；`GuiFocus`/`GuiCursor` 基本保留。
- 新控件：标准形状 **0 处**；特殊形状 **1 个 adapter + 一次注册**，navigator/算法均为 0。
- 失败：没有可发现对象、bounds 仅在 draw 临时计算、命中规则依赖纹理像素/隐藏状态时，必须专用 adapter。
- `net.minecraft.*` bridge：继续保留，但只做 protected 调用与 vanilla 几何访问；不再承载 Forge/config/slider 策略。它是稳定边界，不应是扩散点。
- 全部实现必须只在客户端加载；adapter 实现加 `@SideOnly(Side.CLIENT)` 或仅由 `ClientProxy` 构造。纯 `Rect/UiNode` DTO 可留 common。

### 方案 B：受限对象图扫描 + 结构化能力探针

**一句话：从 screen/buttonList 出发限深扫描字段，以“字段/方法形状”识别 bounds、children、value 与 click。**

```java
interface StructuralProbe {
    boolean matches(Class<?> type);
    void inspect(Object value, ProbeContext context, List<UiNode> out);
}

interface ProbeContext {
    Object read(Field field, Object owner);
    Method findMethod(Class<?> type, String[] names, Class<?>... args);
    boolean alreadyVisited(Object value);
}
```

- 可自动发现私有 `GuiTextField`、`GuiButton` 子类及嵌套 entry controls，适合零改动 NEI/GTNH。
- 限制扫描深度、包白名单、identity visited set，并缓存每个 `Class<?>` 的访问计划，避免每 tick 全图反射。
- 迁移成本中等偏高；新增标准形状 0，新增结构模式 1 probe。
- 失败模式严重：多个 float 无法可靠判断哪个是 value；方法同形异义；Java 反射拒绝；运行时重写/混淆；误把不可见对象当控件。
- bridge 仍需保留 protected 输入调用；Forge 签名限制不变。
- 适合做方案 A 的“兜底发现器”，不适合单独成为真相源。

### 方案 C：按 screen class 的声明式 profile

**一句话：用数据描述 class matcher、字段路径、几何和动作，避免每次重新编译 navigator。**

```java
interface WidgetProfile {
    String screenClassName();
    String[] childFieldPaths();
    UiRole role();
    String activateMethod();
    String scrollField();
}
```

- 第三方无需改代码，但需要随 mod/config 增加 profile。
- 迁移便宜；新增控件为一个 profile。
- 对 1.7.10 混淆非常脆弱：MCP/SRG/第三方混淆名、继承变化、方法签名变化都会使数据失效；复杂动态几何表达不出来。
- 不应作为主方案，只适合作为用户现场临时兼容层。
- 无法取代 vanilla bridge；Forge 包仍只能反射。

## 移动算法

当前也存在多条互不一致的映射路径：

- 状态层已统一轴范围与方向：`src/main/java/com/controllergtnh/api/ControllerState.java:8-14,35-49`，这是正例。
- 左摇杆“移动”实际上被数字化成 WASD，不是模拟量：
  - 径向 deadzone 后再按每轴 `stickActivation * 0.5`：`GameKeyInjector.java:111-129`；
  - 输出是四个 `ButtonGate` 槽，不写 `MovementInput`：`:120-132`。
- 右摇杆视角有完整径向 deadzone→重缩放→指数曲线→速度：`LookControl.java:129-153`。
- GUI 指针却使用固定 deadzone 0.25，越界后未重缩放/曲线：`GuiNavigator.java:50-51,909-924`。
- 焦点方向又用独立阈值 0.55：`GuiNavigator.java:292-316`。
- 扳机阈值 0.85 在世界和 GUI 各复制一次：`GameKeyInjector.java:50,136-138`、`GuiNavigator.java:77-81,1318-1322`。
- trackpad 的首帧播种、回中释放、seam/noise 是设备/手势特判：`LookControl.java:31-44,92-126`；来源 `8bef79a`。这是合理的 source adapter 行为，不应混入通用曲线。
- pad/stick 优先切换：`LookControl.java:73-89`；属于输入仲裁能力，也合理。
- `Entity.setAngles` 前再叠 vanilla sensitivity、全局倍率、invert：`ControllerInputHandler.java:381-405`。
- 没有显式“物理键盘 + 模拟移动”的混合策略；未来直接加模拟量可能与 WASD 双算或被 `MovementInputFromOptions` 下一 tick 覆盖。

可收敛为：

```java
interface AxisSource {
    Vec2 sample(ControllerState state, float dtSeconds); // pad source 可在这里做差分/播种
}

final class AxisProfile {
    float deadzone;
    float exponent;
    float gainX, gainY;
    boolean radial;
}

interface AxisSink {
    void accept(Vec2 mapped, float dtSeconds);
}
```

统一顺序应为：**source 归一化/手势差分 → 方向约定 → 径向 deadzone 与剩余行程重映射 → 曲线 → gain → sink**。焦点再从 mapped vector 离散为方向；WASD 是另一个离散 sink；视角输出角速度；未来模拟移动输出目标速度。

模拟移动目前未落地，与 README 的“360° 模拟量移动”价值描述存在实现差距。真正写 `MovementInput.moveForward/moveStrafe` 需要在 `MovementInputFromOptions` 覆盖之后介入（1.7.10 下通常是 AT/Mixin/事件可用性实测），并规定键盘混合：建议键盘向量与手柄向量相加后单位圆 clamp，或取幅度较大者，不能两个系统分别写。

## 推荐+验证

推荐 **方案 A 为主、方案 B 仅作标准旧控件的兜底发现器**：

1. 先引入纯 Java `UiNode`，让 `GuiFocus.Target` 持有节点而不是裸 `Object owner`。
2. 将 confirm/adjust/reveal/highlight role 全部调用节点能力。
3. 依次搬迁 button、slot、GuiSlot、Forge list、Forge config、creative adapter。
4. 最后删除 navigator 中所有 GUI `instanceof`；bridge 只留 package-access 操作。
5. 加标准 `GuiTextFieldAdapter`，但把“聚焦文本框”和“输入文字”视为两个能力。

最小无 GUI 实验：伪造一个完全不继承 MC 类型的未知控件，只新增 adapter；证明核心可导航、调值、确认且不认识其 class。

```java
@Test
public void unknownWidgetNeedsOnlyOneAdapter() {
    AlienWidget alien = new AlienWidget(40, 20, 80, 16);
    AdapterRegistry registry = new AdapterRegistry();
    registry.register(new AlienWidgetAdapter());

    List<UiNode> nodes = registry.collect(new FakeScreen(alien));
    UiNode node = nodes.get(0);

    assertEquals(new Rect(40, 20, 80, 16), node.bounds());
    assertEquals(AdjustResult.MOVED, node.adjust(1));
    assertTrue(node.activate(Activation.PRESS));
    assertEquals(1, alien.value);
    assertEquals(1, alien.pressCount);

    GuiFocus.Target target = node.asTarget();
    assertSame(target, GuiFocus.nearest(
        java.util.Collections.singletonList(target), 80f, 28f));
}
```

该实验沿用 `GuiFocusTest` 的纯矩形风格（`GuiFocusTest.java:442`）与 bridge 测试的 recording fake 风格（`ControllerGtnhGuiBridgeTest.java:115-141`）。这是提案，尚未落盘或执行；本次审计保持只读，`git status --short` 为空。

## 未知控件结论

- **NEI 搜索框**
  - 当前：不能进入焦点图，因为生产代码零 `GuiTextField`。
  - 新方案：若它是标准 `GuiTextField`，且存在于可扫描字段中，**第三方零改动、Controller-GTNH 零专项代码**；通用 text-field adapter 即可。
  - 例外：A 只能把焦点点进去；用手柄输入搜索文字仍需要软键盘/字符输入能力。若 NEI 是自绘搜索框，则需一个 NEI adapter。

- **GTNH 自绘控件**
  - 若最终委托给 `GuiButton`、`GuiSlot`、`GuiTextField`，或暴露可识别 bounds/click：可以 **不改代码**。
  - 若只在 `drawScreen` 临时画纹理、在私有 `mouseClicked` 用任意坐标判断，框架无法从外部推断“哪里可点、点后语义是什么”；必须 **一个 adapter**。
  - bounds/动作本身不可反射且没有稳定入口时，连 adapter 也可能做不到，只能改第三方、AT/Mixin 或退回真实指针。

- **Forge 配置 GUI**
  - 现有实现靠多个专项分支才能工作。
  - 迁移后普通 `GuiConfigEntries`/`GuiSlider` 可由内建 Forge adapter 覆盖，新增配置 screen 通常 **零代码**。
  - 新的自定义 `IConfigEntry` 若不使用标准 button/value/update 路径，需 **一个 adapter**。

因此不能承诺“所有未知控件都零代码”。可承诺的边界是：**标准继承族/可发现结构零代码；新语义只加一个 adapter；完全无元数据的自绘命中区不可能自动泛化。**
