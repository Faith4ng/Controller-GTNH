# 手柄菜单移植方案（Controllable → Controller-GTNH）

> **状态：阶段 0、1 已实现（模组 0.7.6–0.7.24），阶段 2–6 未实现。** 实现完成后本文应并入 `docs/ARCHITECTURE.md` 的 GUI 章节，按仓库约定不保留"实现偏离说明"。
>
> 参考对象：Controllable 0.11.2（MC 1.12.2，`controllable-0.11.2-1.12.2.jar`）。
> 平台基线：Forge 1.7.10-10.13.4.1614。本文所有平台事实均来自本仓库可直接复核的来源，出处标注在 §2。

---

## 0. 锁定的决策

| 编号 | 决策 | 内容 |
|---|---|---|
| A | **自建数据层** | 自建 `PhysicalButton` / `LayoutGeometry` / 自画图集。不沿用 Controllable 的 17 键坐标数据（设备形状与键位都不同），只借用它的三项绘制技术 |
| B | **焦点吸附** | 所有控件都是标准 `GuiButton` 子类并加入 `buttonList`，由既有 `ButtonAdapter` 自动接管 d-pad/摇杆导航与高亮。**不**移植虚拟鼠标、不反射 `mouseClicked` |
| C | **文案硬编码** | 全部界面文案集中在 `MenuText` 常量类里硬编码英文。不新建 lang 文件、不引入 `I18n`/`StatCollector`（仅用 `StatCollector` 定位 vanilla 按钮，见 §2.4） |
| 1 | **保留 hub 屏** | 对齐原版屏树，hub 屏保留原版的四按钮布局与返回语义 |
| 2 | **Settings 自绘** | 自绘选项网格；滑条必须继承 Forge `GuiSlider`（硬约束，见 §6.4） |
| 3 | **Layout 与 Bindings 分开** | 两个独立屏，对应原版的两层模型（§3） |

---

## 1. 屏树与流程

```
GuiOptions
  └─[手柄图标按钮]                     ← 注入，锚定到 vanilla "Controls…" 按钮右侧
      └─ ControllerMenuScreen（hub）
           ├─ Settings → ControllerOptionsScreen（自绘选项网格）
           ├─ Bindings → ControllerBindingsScreen（分类列表：动作 → 源）
           ├─ Layout   → ControllerLayoutScreen（手柄图 + 实时自测 + 别名编辑）
           │               └─[扳手图标] → ControllerStickScreen（摇杆专属选项）
           └─ Back     → GuiOptions
```

hub 屏按钮顺序与几何**照抄原版**：`y = height - 32`，各 `72×20`，x = `width/2 - 154 / -76 / +4 / +82`。

**不做**原版 hub 的"未选中手柄则禁用 Layout/Bindings"gate 逻辑——本模组是单设备（`TransportBackendProvider.openTransport()` 只打开一个 HID 目标），列表区改为显示当前设备名与连接状态一行。

---

## 2. 已核实的事实基线

### 2.1 平台（Forge 1.7.10）

来源：`build/rfg/mcp_patched_minecraft-sources.jar`（本仓库构建产物）、`~/.gradle/caches/minecraft/net/minecraftforge/forge/1.7.10-10.13.4.1614-1.7.10/unpacked/{forgepatches.zip,binaries.jar}`。这些是**真源码与真字节码**，不是推测。

| 事实 | 出处 |
|---|---|
| `GuiScreenEvent.InitGuiEvent.Post` **存在**，且由 Forge 补丁在 `initGui()` 之后无条件 post（即使 Pre 被 cancel） | `forgepatches.zip` → `net/minecraft/client/gui/GuiScreen.java.patch` |
| `InitGuiEvent` 暴露 **public 字段** `gui` 与 `buttonList`（不是 `getGui()`/`getButtonList()`） | `javap GuiScreenEvent$InitGuiEvent` |
| `SubscribeEvent` 在 1.7.10 已有 `priority()` 与 `receiveCanceled()` | `javap cpw.mods.fml.common.eventhandler.SubscribeEvent` |
| `GuiButton`：`public int width/height/xPosition/yPosition/id`、`public String displayString`、`public boolean enabled`、**`public boolean visible`**、`public void drawButton(Minecraft,int,int)`、`public boolean mousePressed(Minecraft,int,int)` | `net/minecraft/client/gui/GuiButton.java:17-30,77,125` |
| `GuiScreen.buttonList` 是 `protected List<GuiButton>`；`width`/`height` 是 public | `GuiScreen.java:37,39,41` |
| **`GuiListExtended` + `IGuiListEntry` 存在**（`abstract class GuiListExtended extends GuiSlot`，`drawEntry/mousePressed/mouseReleased`） | `GuiListExtended.java:9,83-85` |
| 可缩放贴图 API 存在：`Gui.func_146110_a(int x,int y,float u,float v,int w,int h,float texW,float texH)` | `Gui.java:160` |
| Forge `cpw.mods.fml.client.config.GuiSlider`：`public double sliderValue`、`minValue`、`maxValue`、`showDecimal`、`precision`、`updateSlider()`、`setValue(double)`；构造 `(id,x,y,w,h,prefix,suffix,min,max,current,showDec,drawStr[,ISlider])`；`interface ISlider { void onChangeSliderValue(GuiSlider); }` | `javap cpw.mods.fml.client.config.GuiSlider`、`javap ...GuiSlider$ISlider` |
| `net.minecraft.client.gui.GuiSlider` **不存在**（只有 `GuiOptionSlider`） | 目录清单 |

### 2.2 本项目的 GUI 集成面

| 事实 | 出处 |
|---|---|
| 桥接类 7 个 public static 方法：`press` / `release` / `drag` / `key` / `buttons` / `entryCount` / `elementClicked`——触碰 vanilla protected 成员的唯一通道，**无需反射** | `net/minecraft/client/gui/ControllerGtnhGuiBridge.java:24,29,34,39,45,50,55` |
| 新屏只要 `extends GuiScreen` 且控件是 `GuiButton` 放进 `buttonList` → `ButtonAdapter` 自动接管，**无需注册适配器** | `focus/adapter/ButtonAdapter.java:47-66` |
| 焦点可用性判定 = `visible && enabled` | `ButtonAdapter.java:275-282` |
| 高亮由模组绘制（`GuiNavigator.drawHighlight` on `DrawScreenEvent.Post`），屏自己不用画；**没有按屏豁免机制** | `GuiNavigator.java:105-123`、`ControllerInputHandler.java:204-208` |
| B 键被 `handleEscape` 转成 ESC 注入任何屏 | `GuiClickDispatcher.java:166-174` |
| 事件注册：`ControllerInputHandler` 已同时注册在 FML 总线与 Forge 总线，新增 `@SubscribeEvent` **无需改 `ClientProxy`** | `proxy/ClientProxy.java:46-62` |
| 滑条的焦点调值只认 `cpw.mods.fml.client.config.GuiSlider` 与 vanilla `GuiOptionSlider`（及其声音滑条特例），其余一律 `UNSUPPORTED` | `ButtonAdapter.java:81-115,161-177` |
| 配置的读写是单向的：`load()` 只做「文件 → 字段」（它本身会 `cfg.save()` 落盘：`:122` 与末尾 `finally :262`），**没有**「字段 → Configuration」的写回；`private static Configuration shared` 保存实例 | `config/ControllerSettings.java:99,111,122,262` |
| 编译：JDK 17 toolchain + jabel，产出 Java 8 字节码；全项目**零 lambda**，一律匿名内部类 | `gradle.properties:52,237-239` |

### 2.3 原版 Controllable 的行为基线

| 事实 | 出处（反编译，CFR 0.152） |
|---|---|
| 唯一入口是选项屏注入的按钮，无 GuiFactory、无按键入口 | `client/GuiEvents.java:44-51` |
| hub 屏 → Settings / Bindings / Layout 三个子屏，Layout 下还有 Thumbstick 子屏 | `gui/ControllerSelectionScreen.java:81,85,89`、`gui/ControllerLayoutScreen.java:109` |
| Layout 屏：面板 `(50,0) 38×24` → 拉伸到 `190×120` 画在 `(w/2-95, h/2-85)`；图标三态靠 v 偏移（悬停 `+h*2`、按下或选中 `+h`）；缺映射叠 `(88,0) 4×15` 图标 | `gui/ControllerLayoutScreen.java:131-136`、`gui/widget/ControllerButton.java:42-67` |
| Layout 屏底部 Save / Reset / Cancel：`100×20`，`y = h-32`，x = `w/2-154/-50/+54`；右下角扳手 `ImageButton` 20×20 画在 `(panelX+95-10, panelY+90)`，图标 UV `(92,0) 16×16` | `gui/ControllerLayoutScreen.java:93-109` |
| 等待输入：全屏渐变遮罩 + 居中提示 `Listening for button input. Press ESC to cancel` | `gui/ControllerLayoutScreen.java:141`、`assets/controllable/lang/en_us.lang` |
| 两屏共用"点目标 → 等待 → 按物理键 → 写入"的机制 | `gui/ButtonBindingScreen.java:92-100`、`gui/ButtonBindingList.java:136` |
| `GuiControllerSettings` 是**死代码**（全树零构造点） | 全树 grep |
| `ControllerIcons` 枚举是**死代码**（零引用）；真正生效的是 `ControllerType` | 全树 grep |
| 图集 `controller.png`/`buttons.png` 实测 256×256，`cursor.png` 32×48；入口按钮图标 UV `(0,43)` 20×20，悬停 `(0,63)`；绑定列表删除图标 `(108,0) 16×16`；Toast 图标 `(20,43) 20×16` | 从 jar 解码实测 + `gui/widget/ControllerButton.java:21-33`、`ControllerToast.java:36` |
| 混入配置 `controllable.mixins.json`：11 个 client mixin，`compatibilityLevel: JAVA_8`，`injector.defaultRequire: 1` | jar 内文件原文 |

### 2.4 入口按钮的锚点（含一次订正）

**原版的落点语义是"紧贴 vanilla 的 `Controls…` 按钮右边"**，不是某个魔法行号。

原版代码 `w/2 + 5 + 150 + 4` 表示"右列列尾 + 4px"，`h/6 + 72 - 6` 是 vanilla 自己的行惯用式（1.7.10 里每排按钮都写成 `height/6 + N - 6`，N ∈ {48,72,96,120,144}）。但**两个版本的选项屏行数不同**：1.12.2 多了 `Skin Customization…`、少了 `Super Secret Settings…` 与 `stream`，所以同一行号的内容整体挪位：

| 行（N） | 1.12.2 | 1.7.10（`GuiOptions.java:77-85`） |
|---|---|---|
| 48 | — | 右列：Super Secret Settings… |
| 72 | Video Settings… \| **Controls…** ← 原版落点 | 音乐和声音(106) \| 直播设置(107) |
| **96** | Language… \| Chat Settings… | 视频设置(101) \| **控制…(100)** ← 1.7.10 的正确落点 |
| 120 | Resource Packs… \| Snooper Settings… | 语言(102) \| 多人游戏设置(103) |
| 144 | — | 资源包(105) \| 匿名信息反馈设置(104) |
| Done | `w/2-100, h/6+168` | 同 |

**因此不要写死任何数字，直接锚定到那个按钮本身**（`GuiButton.id/xPosition/yPosition/width` 在 1.7.10 全是 public）：

```java
private static final int VANILLA_OPTIONS_CONTROLS = 100;   // GuiOptions.java:80

@SubscribeEvent(receiveCanceled = true)
public void onInitGui(GuiScreenEvent.InitGuiEvent.Post event) {
    if (!(event.gui instanceof GuiOptions)) {
        return;
    }
    for (GuiButton button : event.buttonList) {
        if (button instanceof ControllerIconButton) {
            return;                     // 去重：Pre 被取消时 initGui 不执行、buttonList 不清空
        }
    }
    GuiButton anchor = findControlsButton(event.buttonList);
    if (anchor == null) {
        return;                         // 定位不到就不注入，不要塞到错误位置
    }
    event.buttonList.add(new ControllerIconButton(
        anchor.xPosition + anchor.width + 4,
        anchor.yPosition,
        new Runnable() {
            @Override
            public void run() {
                Minecraft.getMinecraft().displayGuiScreen(new ControllerMenuScreen(event.gui));
            }
        }));
}

/** 先按 vanilla 固定 id 找，再退回比对显示文本（GTNH 改过布局也能命中）。 */
private static GuiButton findControlsButton(List<GuiButton> buttons) {
    for (GuiButton button : buttons) {
        if (button.id == VANILLA_OPTIONS_CONTROLS) {
            return button;
        }
    }
    String expected = StatCollector.translateToLocal("options.controls");
    for (GuiButton button : buttons) {
        if (expected.equals(button.displayString)) {
            return button;
        }
    }
    return null;
}
```

> 这里用 `StatCollector` 是为了**定位 vanilla 按钮**（跟随语言与布局），与决策 C（本模组文案硬编码）不冲突。

---

## 3. 数据模型：两层

原版是两层（Layout 管"物理键→逻辑键"，Bindings 管"动作→物理键"），本项目采用同构的两层，但只有一份配置文件。

### 3.1 别名层（Layout 屏编辑）

```
remap: 物理位 → 逻辑位        默认恒等，只持久化非恒等项
```

用途：设备校准。例："我这台手柄上 R4 背键位置别扭，想让它等同 L1"。

### 3.2 动作层（Bindings 屏编辑）

```
binding: 槽位 → 源集合
源 = logical:0x…            （逻辑位）
   | axis:<name>@<threshold> （模拟轴，仅扳机）
```

槽位沿用现有常量（`GameKeyInjector.FORWARD…SPRINT`，`SLOT_COUNT = 10`）。

### 3.3 默认值 = 现有硬编码布局

来源：`client/InputSlotNames.java`（槽位常量）、`client/ControllerBindingMapper.java:73-110`（映射逻辑）、`client/GameKeyInjector.java:35-45`（公开别名）与 `docs/CONTROLS.md`。（Q1-b 拆分后这些代码搬过家，引用已更新。）

| 槽位 | 常量 | 默认源 | 进菜单？ |
|---|---|---|---|
| 0-3 | `FORWARD` / `BACK` / `STRAFE_LEFT` / `STRAFE_RIGHT` | `axis:stickLeft` + 死区/激活阈值 | ❌ 固定（模拟轴，不进 UI） |
| 4 | `JUMP` | `logical:0x00000001`（A） | ✅ |
| 5 | `SNEAK` | `axis:triggerLeft@0.85` | ✅ |
| 6 | `ATTACK` | `axis:triggerRight@0.85` | ✅ |
| 7 | `USE` | `logical:0x00000004`（X）**或** `logical:0x00000200`（R1） | ✅ |
| 8 | `INVENTORY` | `logical:0x00000008`（Y） | ✅ |
| 9 | `SPRINT` | `logical:0x00008000`（左摇杆按压） | ✅ |

`cfg.sprintOnStickEdge` 是叠加修饰，保留不动、不进映射表。

B 键与 VIEW 目前故意未分配（`sample()` 注释写明）——**这正是菜单的价值**：玩家可以把 B / 背键 / CLICK_* 分配上去。

### 3.4 求值

```java
logicalOf(physicalBit) = remap.getOrDefault(physicalBit, physicalBit)

slot 生效 ⟺ ∃ 物理位 p 按下，使 logicalOf(p) ∈ logicals(slot)
          ∨ ∃ axis 源 (轴, 阈值) 满足 轴值 > 阈值
```

轴向源**不经别名层**（别名层只处理位），与原版一致（原版 17 键全是数字量，扳机在 >0.5 时被合成为数字键）。

---

## 4. 持久化

全部落在既有的 `controllergtnh.cfg`（Forge `Configuration`），新增两个 category：

```
layout {
    S:alias=0x00020000:0x00000200,0x00040000:0x00000200
    S:warning=
}
bindings {
    S:jump=logical:0x00000001
    S:sneak=axis:triggerLeft@0.85
    S:attack=axis:triggerRight@0.85
    S:use=logical:0x00000004,logical:0x00000200
    S:inventory=logical:0x00000008
    S:sprint=logical:0x00008000
    S:extra=
}
```

> `S:` 是 Forge 的字符串类型前缀。`Property.Type.getID()` 返回类型名首字母（`Property.java:39-42`）：`B`=boolean、`I`=int、`D`=double、`S`=string。这里存的是逗号分隔的字符串，**不是**布尔/整数，写错前缀会让 `Type.tryParse` 按错误的类型解析。

- `alias` **只存非恒等项**，逗号分隔的 `物理位:逻辑位`；空值 = 全恒等。
- 轴向名的合法值：`triggerLeft`、`triggerRight`。
- 解析失败（手改配置打错）= 该键回默认 + 记一条 `warn`，**不抛异常**。
- 沿用现有"关屏统一存"约定：屏上改动先落内存，`Save` / `Done` 时写盘；`Cancel` 直接丢弃（编辑的是副本）。

新增写回路径（现在只有 `load()`）：

```java
// config/ControllerSettings.java
public void save() {
    // 逐字段写回 shared Configuration，再 cfg.save()
}
```

---

## 5. 物理输入枚举与图集

### 5.1 `PhysicalButton`

位型 24 个（值 = `TritonIds.BTN_*`，照抄 `triton/TritonIds.java:74-112`），全部进面板：

```
A 0x00000001   B 0x00000002   X 0x00000004   Y 0x00000008
QAM 0x00000010   START 0x00000040   SELECT 0x00004000   STEAM 0x00010000
R1 0x00000200   L1 0x00080000
DPAD_UP 0x00002000   DPAD_DOWN 0x00000400   DPAD_LEFT 0x00001000   DPAD_RIGHT 0x00000800
STICK_LEFT_PRESS 0x00008000   STICK_RIGHT_PRESS 0x00000020
PADDLE_L4 0x00020000   PADDLE_L5 0x00040000   PADDLE_R4 0x00000080   PADDLE_R5 0x00000100
CLICK_LEFT_TRIG 0x08000000   CLICK_RIGHT_TRIG 0x00800000
CLICK_LEFT_PAD 0x04000000   CLICK_RIGHT_PAD 0x00400000
```

轴型 2 个：`TRIGGER_LEFT`、`TRIGGER_RIGHT`（读 `ControllerState.triggerLeft/Right`）。

**不进面板但允许作映射源**：`TOUCH_RIGHT_STICK 0x00100000`、`TOUCH_RIGHT_PAD 0x00200000`、`TOUCH_LEFT_STICK 0x01000000`、`TOUCH_LEFT_PAD 0x02000000`、`GRIP_RIGHT_TOUCH 0x10000000`、`GRIP_LEFT_TOUCH 0x20000000`（感应位，不是按钮）。

`START` 是 0x40（右上方、三条横线的标记，开合暂停菜单），`SELECT` 是 0x4000（左上方、两个叠加矩形的标记，未使用）。

### 5.2 绘制层 `MenuAtlas`

**当前直接绘制，不用贴图。** 面板是 `LayoutGeometry.PANEL_MAP` 的字符图（76×44 格、每格 4 显示像素），按键是圆盘／扁圆／圆角卡片等图元，三态（`State.NORMAL/HOVERED/ACTIVE`）只换颜色不换形状。

| 区域 | 状态 | 内容 |
|---|---|---|
| 手柄底图 | 已实现 | `PANEL_MAP` 字符图，面板 304×176（`TEXTURE_W/H × SCALE`）；字符语义：`.` 透明、`B/b/d` 机身、`G/g/h` 握把、`T/t` 触控板、`P` 牌底、`S` strip 底（当前未用）、`D` 方向键十字 |
| 面板图标三态 | 已实现 | 图元直接绘制，`State` 取色 |
| 入口按钮图标 | 已实现（阶段 0） | 20×20，普通／悬停 |
| 缺映射感叹号 | 阶段 2 | 4×15 |
| 解绑（绑定列表删除） | 阶段 4 | 16×16 |
| 扳手（摇杆设置入口） | 阶段 6 | 16×16 |
| 扳机条与摇杆帽 | 已实现 | `drawTriggerBar` / `drawStickCap` |

三个尚未落地的图标仍在图元与自画图集 `assets/controllergtnh/textures/gui/menu.png` 之间选（原版是 Xbox 形状，本模组是 Steam Controller 2026）。

### 5.3 `LayoutGeometry`

纯数据、**无 Minecraft 类型**（便于单测）：

```java
public final class LayoutGeometry {
    public static final int TEXTURE_W = 38;      // 几何单位：38×22 纹理格
    public static final int TEXTURE_H = 22;
    public static final int SCALE = 8;           // 1 纹理格 = 8 显示像素
    public static final int PANEL_W = TEXTURE_W * SCALE;   // 304
    public static final int PANEL_H = TEXTURE_H * SCALE;   // 176

    public static final int CELLS_PER_UNIT = 2;                     // 像素图比几何格细一倍
    public static final int PIXEL_SIZE = SCALE / CELLS_PER_UNIT;   // 4
    public static final int MAP_W = TEXTURE_W * CELLS_PER_UNIT;    // 76
    public static final int MAP_H = TEXTURE_H * CELLS_PER_UNIT;    // 44

    public static final String[] PANEL_MAP = { /* 76×44 字符图 */ };

    public static final class Hit {
        public final PhysicalButton button;
        public final int x, y, w, h;    // 纹理格空间，绘制时 ×SCALE
    }

    public static final Hit[] HITS = { /* 24 条，含 6 张 strip 卡片 */ };

    public static final int STICK_BOX = 5;
    public static final int PAD_X_LEFT = 6, PAD_X_RIGHT = 16, PAD_Y = 9, PAD_W = 8, PAD_H = 8;
    public static final int EXIT_RING_RADIUS = 10, EXIT_RING_TICKS = 20, EXIT_RING_TICK_SIZE = 2;
    public static final int TRIGGER_*_ANCHOR_X/Y;  // 左右扳机条锚点
    public static final int STICK_*_ANCHOR_X/Y;    // 左右摇杆锚点
}
```

---

## 6. 各屏实现规格

### 6.1 `ControllerMenuScreen`（hub）

- `extends GuiScreen`，构造 `(GuiScreen parent)`。
- `initGui()`：标题 + 一行设备信息（设备名 / 连接状态）+ 4 个 `72×20` 按钮（x = `w/2-154/-76/+4/+82`，y = `h-32`）+ 标题。
- 无列表、无 gate 逻辑（单设备）。
- `keyTyped`：`keyCode == 1` → 回 `parent`。

### 6.2 `ControllerLayoutScreen`

**已实现（阶段 1）**

- 屏打开期间**独占手柄**：`capturesRawInput()` 为真时输入处理器提前 `return`，焦点导航、菜单／背包开关、快捷栏切换、按键注入与触觉全部停摆；屏内自绘实时输入（`drawLiveInput` 画在 `super.drawScreen` 之后，摇杆帽不会被图标盖住）。
- 退出是**长按 B 三秒**（`HoldToExit` 纯逻辑类 + `EXIT_RING_*` 画进度环），ESC 直接回 `parent`。单按 B 不退出：B 同时是下一个屏的返回手势。
- 图标按钮 `enabled = false` 且不可聚焦，只作命中判定；按键高亮由 `HITS` 命中 + `MenuAtlas.drawIcon` 三态负责。
- 面板 304×176（`TEXTURE_W/H × SCALE`），命中矩形在 38×22 纹理格空间；十字键像素集与四条方向键命中框逐格判等（测试保证）。

**待加（阶段 2）**

- 持有 `working`（别名层副本）、`pendingPhysical`（等待输入的目标，-1 = 不在等待态）。
- `Save` / `Reset` / `Cancel`（`100×20`，y = `h-32`，x = `w/2-154/-50/+54`）；扳手 `ImageButton` 在面板右下 → `ControllerStickScreen`（阶段 6）。
- `drawScreen`：若在等待态则全屏渐变遮罩 + 居中提示后 `return`；否则画悬停 tooltip（`Button: <物理键名>` / `Mapped: <逻辑位名>` / `Click to change mapping...`）。
- `acceptRawButtons(int buttons, int prevButtons)`：`pendingPhysical >= 0` 时取最低置位的新按下位，执行 `RemapEdit.apply(working, physical, logical)`，清等待态。
- `acceptRawAxes(ControllerState)`：等待态下检测扳机越过阈值——本屏别名层只处理位，**取忽略，并在提示文案里说明**。
- `Save`：`settings.applyLayout(working)` + 一次性写盘 + 回 `parent`；`Reset`：`working = 恒等`；`Cancel`：直接回 `parent`。
- `keyTyped`：等待态下第一次 ESC 只取消等待；否则回 `parent`。
- **感叹号含义**：该物理键的别名目标逻辑位没有被任何动作槽位引用（白按）。
- **一致性检查**：`orphanLogicalSlots()` 返回"被动作层引用却无任何物理来源"的逻辑位；非空时在 Save 上方渲染红色警告（**警告但允许保存**，对齐原版 `invalid_layout` 的行为）。

### 6.3 `ControllerBindingsScreen`

- `extends GuiScreen`，内含 `extends GuiListExtended` 的列表类。
- 列表：分类头（复用 vanilla `key.categories.movement/gameplay/inventory`，空分类不显示）+ 每个可编辑槽位一行；行内左侧动作名，右侧 20×20 自绘按钮显示当前源图标（位 = 图标，轴 = 扳机条图标），最右 16×16 解绑图标。
- 左键点行或按钮 → `pendingSlot = 槽位` 进等待态（与 Layout 共用遮罩与提示文案）；右键行 = 解绑。
- `acceptRawButtons`：等待态下取新按下位的**逻辑位**（经别名层归一）写入该槽位。
- `acceptRawAxes`：等待态下扳机越过阈值 → 写入 `axis:triggerLeft/Right@0.85`（保留模拟手感）。
- `Reset Binds`（恢复 §3.3 默认表）/ `Done`。
- **注意**：进等待态时给列表传 `-1, -1` 坐标防悬停，并吞掉列表的鼠标点击（对齐原版行为）。

### 6.4 `ControllerOptionsScreen`（自绘设置屏）

- 2 列网格：`x = w/2 - 155 + col*160`，`y = h/6 - 12 + row*24`（1.7.10 vanilla 惯用式）。
- 布尔项 → 自绘 `OptionToggle extends GuiButton`，标签 `Name: ON/OFF`，点击翻转。
- 数值项 → **必须 `extends cpw.mods.fml.client.config.GuiSlider`**（硬约束：`ButtonAdapter.adjustButton` 只认 `GuiSlider` 与 `GuiOptionSlider`，其余返回 `UNSUPPORTED`，见 §2.2）。构造用 12 参版本；同时实现 `GuiSlider.ISlider`，在 `onChangeSliderValue(GuiSlider)` 里按 `id` 写回字段。
- `Done` → `settings.save()` + 回 `parent`。

建议的选项归属（共 23 项，可按需裁剪；`devFakeBackend` 属开发开关，**不进菜单**）：

| 屏 | 项 |
|---|---|
| Settings | `enabled`、`lookSpeed`、`verticalLookRatio`、`invertLookY`、`preferTrackpadLook`、`guiCursorSpeed`、`guiPadSweeps`、`assistedCursor`、`snapRadius`、`hidePointer`、`focusNavigation`、`focusTextFields`、`hapticsEnabled`、`hurtHapticStrength`、`hurtHapticMillis`、`logDiagnostics` |
| Stick（Layout 的扳手子屏） | `stickDeadzone`、`stickActivation`、`sprintOnStickEdge`、`sprintThreshold`、`stickLookSpeed`、`stickLookDeadzone`、`stickLookCurve` |

字段清单出处：`config/ControllerSettings.java:26-88`。

### 6.5 `ControllerStickScreen`

`extends GuiScreen`，7 个选项（上表右列），布局与保存逻辑同 §6.4，`Done` 回 Layout 屏。

---

## 7. 输入短路与事件接线

`ControllerInputHandler.onClientTick` 中，插在 `backend.poll(); ControllerState s = backend.state();` **之后**、`keys.sample(...)` **之前**：

```java
GuiScreen current = mc.currentScreen;
boolean capturesRaw = current instanceof RawInputSink;
if (capturesRaw) {
    RawInputSink sink = (RawInputSink) current;
    sink.acceptRawButtons(s.buttons, prevButtons);
    sink.acceptRawAxes(s);
}
prevButtons = s.buttons;
```

`RawInputSink`（`client/menu/RawInputSink.java`）只有三个方法：`acceptRawButtons(int, int)`、`acceptRawAxes(ControllerState)`、`boolean capturesRawInput()`。用能力接口而不是 `instanceof ControllerLayoutScreen`，是因为焦点层刚花一整轮把类型分派换成了能力/节点模型，而「要原始输入」本来就是一条能力；以后再加需要等待输入的屏，处理器一行都不用改。

新增字段 `private int prevButtons;`（边沿用，仿 `applyMenuToggle` 的 `menuWasDown` 模式，`ControllerInputHandler.java:329-351`）。

**占有手柄**（阶段 1 已实现）：`capturesRaw` 为真时提前 `return`，整条 GUI 链路让位给屏自己驱动：

```java
if (capturesRaw) {
    applyMenuToggle(mc, s, guiOpen, true);
    keys.setInventorySuppressed(true);
    keys.sample(ControllerState.EMPTY, settings, false);   // 释放进屏前就按住的键
    keys.commit();
    look.reset();
    guiNav.trackOnly(s);
    return;
}
```

**边沿状态要跟踪而不是清零**：`GuiNavigator.reset()` 会清掉 `escapeWasDown/clickWasDown/rightWasDown`，于是长按 B 退出后仍按住的那一下会被下一个屏读成新按下、再退一层。`trackOnly(s)` 只更新边沿不触发动作，这是那段"连退两层"的修复。

**世界动作**不需要额外短路：`keys.sample(s, settings, !guiOpen)` 里 `guiOpen = mc.currentScreen != null`，所以任何屏打开时世界动作本就全停。**只有 `INVENTORY` 例外**——它故意无视 `allowMovement`（关背包用的是同一个键），因此非独占的原始输入屏仍要额外抑制（`setInventorySuppressed`）。

`GameKeyInjector.sample()` 里 6 个非移动槽位改为查表：

```java
gate.sample(JUMP,      allowMovement && map.matches(JUMP, s, cfg));
gate.sample(SNEAK,     allowMovement && map.matches(SNEAK, s, cfg));
gate.sample(ATTACK,    allowMovement && map.matches(ATTACK, s, cfg));
gate.sample(USE,       allowMovement && map.matches(USE, s, cfg));
gate.sample(INVENTORY, !inventorySuppressed && map.matches(INVENTORY, s, cfg));
gate.sample(SPRINT,    allowMovement && (map.matches(SPRINT, s, cfg)
                                        || (cfg.sprintOnStickEdge && mag > cfg.sprintThreshold)));
```

**必须保留的两处既有行为**（否则是回归）：
1. `!allowMovement && held(A)` → `gate.suppressUntilReleased(JUMP)`（`sample:141-144`，防止关屏那一下让角色跳起来）；
2. `INVENTORY` 无视 `allowMovement`（关背包用同一个键）。

---

## 8. 文件清单

| 文件 | 类型 | 说明 |
|---|---|---|
| `client/menu/MenuText.java` | 新建 | 全部界面文案常量 |
| `client/menu/ControllerIconButton.java` | 新建 | 20×20 自绘图标按钮（选项屏入口） |
| `client/menu/MenuEntryInjector.java` | 新建 | 选项屏入口注入（§2.4）：`InitGuiEvent.Post` + 去重 + 锚点定位 |
| `client/menu/ControllerMenuScreen.java` | 新建 | hub 屏 |
| `client/menu/ControllerLayoutScreen.java` | 新建 | 手柄图 + 实时自测 + 别名编辑 |
| `client/menu/ControllerBindingsScreen.java` | 新建 | 分类列表 + 动作编辑 |
| `client/menu/ControllerOptionsScreen.java` | 新建 | 自绘设置屏 |
| `client/menu/ControllerStickScreen.java` | 新建 | 摇杆专属设置 |
| `client/menu/RawInputSink.java` | 新建 | 原始输入能力接口（§7）：`acceptRawButtons` / `acceptRawAxes` / `capturesRawInput` |
| `client/menu/PhysicalButton.java` | 新建 | 物理输入枚举（§5.1） |
| `client/menu/LayoutGeometry.java` | 新建 | 纯数据命中矩形表 |
| `client/menu/RemapEdit.java` | 新建 | 别名层纯函数（apply/toggle/冲突） |
| `client/menu/LayoutMapping.java` | 新建 | 两层求值 + 编码解析（纯 JVM） |
| `client/menu/OptionToggle.java` | 新建 | 布尔选项控件 |
| `client/menu/OptionSlider.java` | 新建 | 数值选项控件，`extends cpw.mods.fml.client.config.GuiSlider` |
| `client/ControllerInputHandler.java` | 修改 | `onClientTick`：捕获原始输入 + 抑制 `INVENTORY` + `prevButtons`（§7；**不改** `guiNav.update` 的位置） |
| `proxy/ClientProxy.java` | 修改 | 注册 `MenuEntryInjector`（一行） |
| `client/GameKeyInjector.java` | 修改 | 6 个槽位改为查表（保留 §7 的两处既有行为） |
| `config/ControllerSettings.java` | 修改 | 新增 `layout`/`bindings` 两键的读写 + `save()` |
| `client/GuiNavigator.java` | 修改（可选） | 仅在双标记不可接受时加 `NoFocusHighlight` 豁免 |
| `net/minecraft/client/gui/ControllerGtnhGuiBridge.java` | **不改** | 已覆盖全部所需 protected 调用 |
| `assets/controllergtnh/textures/gui/menu.png` | 新建 | 自画图集（§5.2） |
| `src/test/java/.../menu/` | 新建 | 见 §11 |
| `docs/ARCHITECTURE.md` | 修改 | 实现后并入本文 |

---

## 9. 阶段划分与验收

| 阶段 | 状态 | 内容 | 验收标准 |
|---|---|---|---|
| **0** | ✅ 0.7.6 | `MenuText` + `ControllerIconButton` + `onInitGui` 注入 + hub 空壳（4 按钮 + 返回） | 选项屏出现图标，位置紧贴 `Controls…` 右侧、同水平；悬停变色；点进 hub；d-pad 可跳焦点、A 触发、B/Esc 回选项屏 |
| **1** | ✅ 0.7.24 | 绘制层 + `PhysicalButton` + `LayoutGeometry` + Layout 屏实时输入；**另含**屏内独占输入与长按 B 三秒退出 | 逐个按物理键，图上对应图标变按下态；摇杆／扳机有实时位移；屏打开期间世界与 GUI 动作不泄漏；长按 B 退出且不连退两层 |
| **2** | ☐ | 别名层 `RemapEdit` + Layout 屏等待输入 + Save/Reset/Cancel + cfg 读写 | 点图标 → 按物理键 → 别名生效并在重启后保留；Reset 只改内存；Cancel 丢弃；ESC 第一次取消等待、第二次返回 |
| **3** | 动作层 `LayoutMapping` + `GameKeyInjector` 接线（此时靠手改 cfg 验证） | 手改 `bindings.jump=logical:0x2` 后 B 键真的跳；`sprintOnStickEdge`、关屏 A 抑制、关背包 Y 三条旧行为不回归 |
| **4** | `ControllerBindingsScreen` | 列表分类正确；点行进等待、按物理键写入；右键解绑；`Reset Binds` 回默认；改动落 cfg |
| **5** | `ControllerOptionsScreen` + `ControllerSettings.save()` | 每个滑条都能用 d-pad 左右调整（走 `GuiSlider` 路径）；`Done` 写盘；`assistedCursor` 等开关即时生效 |
| **6** | `ControllerStickScreen`（Layout 的扳手入口） | 7 个摇杆项可读可写；`Done` 回 Layout 屏 |

---

## 10. 陷阱清单

**平台（已在真源码核实）**
1. `InitGuiEvent.Post` 在 `Pre` 被取消时**仍会 post**，那时 `initGui()` 没跑、`buttonList` 没清空 → 注入必须去重。另外 **`buttonList` 是 raw `List`**（泛型只写在构造参数上，`net/minecraftforge/client/event/GuiScreenEvent.java:36`）：`for (GuiButton b : event.buttonList)` **编译不过**（元素静态类型是 `Object`）——用 `Object` 循环 + `instanceof` 收窄，或先做一次显式转换。
2. 事件里 `gui` / `buttonList` 是 **public 字段**，不是 `getGui()` / `getButtonList()`。
3. `GuiScreen.mouseClicked` 是 protected，但桥接类已同包直调，**不要写反射**。
4. 控件保持 `visible = true`：`focusable` 只看 `visible && enabled`（`ButtonAdapter.java:275-282`），用“隐藏”当禁用会同时丢掉焦点可达性。
5. 滑条若不继承 Forge `GuiSlider` / vanilla `GuiOptionSlider`，d-pad 左右调值直接 `UNSUPPORTED`。

**与既有体系的冲突**
6. `GuiHighlightRenderer` 会给焦点画白框，与自绘悬停态叠加 = 双重标记。**推荐先接受**（白框=焦点、悬停=指针，信息正交）；不可接受再加 5 行的 `NoFocusHighlight` 标记接口（现有代码没有任何按屏豁免机制）。
7. `GuiClickDispatcher.handleEscape` 把 B 转成 ESC 注入任何屏 → **B = 返回**是最省事的一致语义，别给 B 另设含义。
8. 两屏在等待态必须 `keys.releaseAll()`，否则刚按下的键会漏进世界。
9. 不要在新屏里自管鼠标生命周期（`GuiClickDispatcher` 已管拖拽与 `GuiShiftKey`）。

**数据层**
10. `PhysicalButton` 用 `START` / `SELECT` 命名这两位，不要沿用协议里的 View / Menu。
11. 4 个移动槽位（`FORWARD`/`BACK`/`STRAFE_*`）进 v1 的 UI 会把"轴驱动"和"键驱动"两套模型混在一起——**不要进**。
12. 触点 / GRIP 位不上面板但可作源：`PhysicalButton` 要能表达它们，`LayoutGeometry.HITS` 不包含它们。
13. 别名层只处理"位"。把轴放进别名层会让模型失去意义——等待态下扳机输入忽略。

---

## 11. 测试方案

全部纯 JVM 单测，不启动 Minecraft、不需硬件（沿用 `GuiFocusTest` / `GuiCursorTest` 的做法：把决策抽成无 Minecraft 类型的纯逻辑）。

| 测试 | 目标 |
|---|---|
| `LayoutMappingTest` | 两层求值：别名归一、多源并集、轴向阈值边界；`logical:0x…` / `axis:x@0.85` 的编码往返（`parse(encode(m)) == m`）；脏输入回默认不抛 |
| `RemapEditTest` | `apply`/`toggle` 的冲突清理、还原默认、幂等性 |
| `LayoutGeometryTest` | 命中矩形互不重叠、都落在面板矩形内、每个 `PhysicalButton` 至多一个图标；字符图 44×76、合法字符集、逐行镜像（方向键十字豁免）、strip 区全透明、正面命中框中心落在非空格上；十字键像素集 = 四条方向键命中框 ∪ 中心 2×2；四方向命中框与 ABXY 四条互为镜像（**可替代人工目检**） |

风格约束：`LayoutMapping` / `RemapEdit` / `LayoutGeometry` 全无 Minecraft 依赖；Minecraft 类型只留在各 `*Screen`；类注释英文、工具类 `final class` + 私有构造、**用匿名内部类不用 lambda**（jabel Java 8 字节码约定）。

---

## 12. 明确不移植的东西

1. **虚拟鼠标 + 反射 `GuiScreen.mouseClicked`** —— 已有焦点模型 + 桥接类，整套冗余。
2. **物理键 0..16 索引空间** —— 与 `TritonProtocol` 位分配冲突。
3. **17 个命中矩形与 Xbox 底图数据** —— 设备形状不同，只借技术不借数据。
4. **多设备列表（`ControllerList`）与"未选中则禁用"的 gate 逻辑** —— 单设备。
5. **三套配置文件**（`controllable-options.txt` / `mappings/*.json` / `bindings.properties`）—— 本项目一份 `controllergtnh.cfg`。
6. **`ControllerIcons` 枚举** —— 反编译树里是零引用的死代码，不要照着设计。
7. **原版的 Esc 缺陷** —— 原版 `ControllerSelectionScreen` / `ControllerLayoutScreen` / `ButtonBindingScreen` 都不重写 `keyTyped`，Esc 走 vanilla 默认直接退回游戏；本方案一律回父屏。
