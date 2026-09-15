## 能力现状

> “已实现”表示源码中存在完整调用链；真机/整合包兼容性仅在文档明确记录时另行注明。

| # / 能力 | 状态 | 仓库证据与审计结论 |
|---|---|---|
| 1. 360° 模拟量移动 | **未实现** | 左摇杆被阈值化为 W/A/S/D 布尔量：`GameKeyInjector.java:111-129`；`docs/CONTROLS.md`“现在做不到的”明确推一半与推到底同速。当前仍只有 8 向组合，不是 README 所称的 360° 比例移动。 |
| 2. GUI 焦点导航 + 虚拟指针 | **已实现，但第三方覆盖部分验证** | 按钮、容器槽、Vanilla `GuiSlot`、Forge `GuiScrollingList` 均进入焦点目标：`GuiNavigator.java:129-221`；点击、拖拽、右键、Shift-click：`GuiNavigator.java:1259-1378`；桥接原版 protected 方法：`ControllerGtnhGuiBridge.java:28-50`。未见 NEI、任务书等具体适配或验收证据。 |
| 3. 自绘按键提示 | **未实现** | `src/main/java` 没有 glyph/提示绘制实现；现有绘制只有焦点框/槽位括号：`GuiNavigator.java:501-635`。`docs/CONTROLS.md`“Steam 按键图标”只说一期用文字提示，但源码中也未找到文字提示。 |
| 4. 触觉反馈 | **部分实现** | 受伤通过 `hurtTime` 触发：`ControllerInputHandler.java:403-416`；输出与 40ms 重发完整：`TritonBackend.java:213-252`。挖掘完成、GUI 悬停均未实现；正式 E6 仍未跑（`docs/DECISIONS.md`“实现进度”）。 |
| 5. 上下文径向菜单 | **未实现** | 实际热栏功能只是 D-pad 调 `changeCurrentItem`：`ControllerInputHandler.java:443-484`；架构模块表没有 radial/menu 模块（`docs/ARCHITECTURE.md` §3）。 |
| 6. 联机反作弊兼容、自动关闭模拟移动 | **未实现** | 没有模拟移动，也没有服务器握手或检测；`docs/ARCHITECTURE.md` 开头明确 `ConflictGuard`、多 backend 等原草案分支已删除；R10 亦说明“若后续实现再计划服务端开关”。 |
| 7. 聊天/文本输入接管 | **未实现** | GUI 桥只能发送给当前 `GuiScreen` 的单个 `keyTyped`：`ControllerGtnhGuiBridge.java:674-676`，目前仅用于 Esc；没有软键盘、IME、文本合成或 Steam 输入调用。 |
| 8. 陀螺仪瞄准与相机状态联动 | **部分实现** | IMU 已启用、解析并写入状态：`TritonBackend.java:110-115`、`TritonProtocol.java:342-378`；相机实际只消费右触控板/右摇杆：`LookControl.java:75-101`，没有 gyro 消费或瞄准状态。 |
| Triton 裸 HID 协议/backend | **已实现** | Lizard Mode、IMU、轮询、热插拔重试均有调用链：`TritonBackend.java:81-116`、`ControllerInputHandler.java:220-260`；未知报告容错与 108B 拆帧：`ReportStream.java:49-90`。文档记录 Windows/Linux hid4java 真机通过：`docs/DECISIONS.md` §二十三。 |
| 数字按键映射与短按闸门 | **已实现** | 265Hz 短按锁存到 20Hz tick：`ButtonGate.java:1-107`；直接驱动玩家现有 KeyBinding，并处理 NEI 同键码冲突：`GameKeyInjector.java:52-79,233-278`。 |
| 触控板/右摇杆视角 | **已实现** | 触控板首帧播种、噪声/跳变抑制及摇杆死区曲线：`LookControl.java:103-171`；每 render tick 更新而非仅 20Hz：`ControllerInputHandler.java:164-202`。 |
| GUI 高级操作 | **已实现于通用 Vanilla/Forge 控件** | Shift-click、拖物品、列表选中/双击、滑条最小步长、创造栏滚动分别见 `GuiNavigator.java:1259-1498`、`ControllerGtnhGuiBridge.java:430-589`、`ControllerGtnhCreativeScroll.java:29-73`。 |
| 模态切换、热栏循环、暂停/背包开关 | **已实现** | GUI 开启时锁移动和相机：`ControllerInputHandler.java:133-160`；暂停、热栏、背包开关：同文件 `420-513`。 |
| 游戏内配置即时生效 | **部分实现** | 死区、曲线、速度、焦点、触觉等配置齐全：`ControllerSettings.java:20-86,107-263`；Done 后重载：`ClientProxy.java:68-83`。但 N5 所述“预设布局、摇杆交换”没有实现，当前只有固定布局。 |
| 标准 Xbox 手柄 | **未实现** | 唯一真实 provider 只按 Valve VID 枚举并构造 `TritonBackend`：`TransportBackendProvider.java:41-68`；没有 XInput/JInput backend。E3 尚未开始（`docs/DECISIONS.md` B1）。 |
| Panama FFM backend | **部分实现/发布禁用** | 文档记录 Windows 跑通、Linux `HIDIOCSFEATURE` 损坏，发布统一用 hid4java：`docs/DECISIONS.md` §二十三；当前 provider 也只调用 `openHid4Java()`：`TransportBackendProvider.java:73-77`。 |
| JNA 隔离与双 Java 基线交付 | **已实现，验收面有限** | 私有 loader/委托策略见 `docs/ARCHITECTURE.md` §2；E4/E5/E7 有文档结果。R7 同时承认当前没有持续的 Java 8/LWJGL2 验收环境。 |
| 设备诊断、电池、热插拔 | **已实现** | 5 秒重探与诊断日志：`ControllerInputHandler.java:32-33,220-260,515-568`；电池报告消费：`TritonBackend.java:159-162`。 |

明确边界：

| Non-Goal | 状态 | 说明 |
|---|---|---|
| N1 分屏 | **已明确放弃** | `ControllerState.playerIndex` 只是预留字段：`ControllerState.java:62-69`，无多玩家路由。 |
| N2 macOS | **已明确放弃** | 无 backend、无取证；只承诺 Windows/Linux。 |
| N3 触控板当全局鼠标 | **已明确放弃** | 世界中只用于相机；GUI 指针是 mod 内导航，不是全局键鼠模拟。 |
| N4 其他 MC 版本 | **已明确放弃** | `ControllerMod.java:18-25` 将版本限定为 `[1.7.10]`。 |
| N5 完整自由重映射 UI | **一期放弃** | 当前配置没有 action-to-button 映射；固定映射见 `GameKeyInjector.java:23-35`。 |
| N6 多指/捏合/旋转 | **一期放弃** | 状态模型只有每块触控板单点 X/Y/压力：`ControllerState.java:48-55`。 |
| N7 官方 Steamworks glyph | **一期放弃** | 非 Steam appid 初始化未解：`docs/DECISIONS.md` B4；自绘替代尚未落地。 |
| N8 Steam Deck 游戏模式 | **暂时放弃** | E1 只证 Windows 与 Steam 共存；真 Deck 未验：`docs/DECISIONS.md` D1。 |

## 用户画像

| 画像/约束 | 对产品卖点的实际影响 |
|---|---|
| GTNH 超长流程 | 手感稳定、零卡键、热插拔恢复和低疲劳比一次性“炫技”更重要。长时间潜行、挖掘、搬运、查配方应优先降低重复操作，但不能演变成自动化作弊。 |
| GUI 占比高 | 背包、箱子、合成、机器 GUI、NEI、任务书决定可用性。当前通用槽位/按钮导航是好基础，但“能玩 GTNH”必须单独验证 NEI overlay、搜索框、书页、自绘 widget，不能由 Vanilla 容器支持直接外推。 |
| Steam Deck/沙发 | 大屏距离、无键盘、文本输入和小槽位命中是痛点；但 N8 意味着目前只能宣传“客厅 PC/掌机式操作意图”，不能承诺 Deck 游戏模式。 |
| 1.7.10 生态 | 没有现代 controller/focus API；第三方 GUI 结构不统一且不可改。现实路线只能是通用反射/几何识别、按具体 mod 做外置 adapter，并始终保留自由指针降级。 |
| 联机与反作弊 | 当前数字 KeyBinding 最终走原版移动/交互路径，但仓库没有反作弊认证，不能承诺“所有服务器兼容”。未来比例移动、自动行走、连发或宏必须默认在未知服务器关闭。 |
| 双运行时 | GTNH/lwjgl3ify 与 Vanilla LWJGL2 的鼠标、键盘内部不同；Shift-click 已用运行时探测兼容：`GuiNavigator.java:1307-1392`，但每项新输入能力都需双基线人工验收。 |

**联机失效边界：**

- 当前 GUI 导航、数字移动、热栏切换、软键盘候选、按键提示通常仍可用，因为它们是客户端输入层。
- 真比例移动若要求服务端 companion/握手，在未安装该组件的公共服务器上必须退化为数字移动，因此卖点本体失效。
- 客户端受伤震动可用；“挖掘完成/任务完成”若只靠客户端推断，延迟、回滚或服务器自定义逻辑会造成误报。
- 任何 auto-walk、批量点击、定时连发都可能违反服务器规则，不应作为核心卖点。

## 候选卖点

| 候选 | 一句话卖点 | Steam Input/旧 mod 为什么给不了 | 技术依赖 | 工作量 | Non-Goals | 风险与未验证假设 |
|---|---|---|---|---|---|---|
| **A. 真正兑现 Xbox 支持** | “普通 Xbox 手柄也能装上即玩，不必先启动 Steam。” | Steam Input 依赖 Steam；1.7.10 现存 mod 停更或失链（`docs/RESEARCH.md` 轨道2）。 | 复用 `DeviceBackend.java:22-53`、`ControllerState.java:19-69`、`BackendProvider.java:13-17`；替换当前 Triton-only provider：`TransportBackendProvider.java:41-68`。 | **L**：E3 未跑；Windows XInput/DirectInput、Linux、LWJGL2/lwjgl3ify 均需裁决和真机测试。 | 不冲突。 | JInput 可能枚举不到虚拟/实体 Xbox；跨平台可能需要两个 backend。联机可用。 |
| **B. GTNH GUI 兼容包** | “NEI、机器、任务书和大箱子都能只靠手柄完成，而不只是原版背包。” | 映射层不知道 widget 几何、选中态和列表边界；第三方 GUI 又没有统一焦点 API。 | 扩展 `GuiNavigator.java:129-221` 与 `ControllerGtnhGuiBridge.java:66-148`，增加按类名加载、失败软降级的外置 adapter。 | **L**：需要真实 GTNH GUI 矩阵与逐版本回归，不是单个反射补丁。 | 不冲突；不要求修改第三方 mod。 | NEI overlay、自绘书页可能没有可反射控件；混淆名和版本变化会破坏 adapter。联机通常有效。 |
| **C. 有状态的热栏/工具径向盘** | “按住一个键就能看见当前九格物品、数量并直接选中，不再盲按九次。” | Steam Touch Menu 是静态图标，不知道玩家热栏内容和数量；旧 mod 无 GTNH 状态集成。 | 复用热栏切换 `ControllerInputHandler.java:443-484`、GUI 绘制事件 `ClientProxy.java:41-55`、现有焦点几何。 | **M**：首版只读本地 inventory 并选择槽位；无需改服务器或第三方 GUI。 | 不冲突 N5：固定功能，不是自由重映射 UI。 | 需解决 overlay 与现有 GUI/鼠标的抢占；扩展到 NEI 收藏会升级为 L。标准热栏版本联机有效。 |
| **D. 语义触觉包** | “受伤、方块真正挖完、焦点切换时，手里会给出不同而克制的反馈。” | 配置层不知道 `hurtTime`、方块状态和 GUI 焦点；只能提供与游戏语义无关的震动。 | 复用 `ControllerInputHandler.java:403-416`、`TritonBackend.java:213-252`、`GuiNavigator` 的焦点变化。 | **M**：输出已有；主要工作是事件判定、节流与配置。 | 不冲突。 | E6 正式窗口实验未跑；挖掘完成在联机可能因延迟/回滚误判；Xbox haptics 还依赖 A。 |
| **E. 按住即用的陀螺仪精瞄** | “按住 L1/握持区时微调视角，放开立即回到摇杆或触控板。” | 映射层无法同时读取裸 IMU并调用游戏相机状态；Steam action 配置也不了解 MC 当前 GUI/世界模式。 | IMU 已在 `TritonProtocol.java:342-378` 解析并存入 `ControllerState.java:57-61`；接入 `LookControl.java:75-171`。 | **M**：需零偏校准、滤波、重心化、灵敏度与人工手感测试。 | 不冲突 N6；不是多指手势。 | MC 没有统一“瞄准”状态，建议显式按住而非猜物品；漂移和晕动风险。联机一般可用但不能保证反作弊容忍极端转速。 |
| **F. 无 Steam 软键盘** | “搜索 NEI、给物品命名、聊天时不用起身找键盘。” | Steam Input 只能依赖 BPM overlay；纯配置不能知道当前文本框或直接走 `GuiScreen` 输入逻辑。 | 复用 `ControllerGtnhGuiBridge.key(...):674-676`、GUI overlay 与焦点导航；实现屏幕键盘和字符布局。 | **L**：焦点识别、组合输入、键盘布局、聊天/告示牌/第三方搜索框均需验证。 | 不冲突。 | 中文 IME、剪贴板、快捷键和第三方直接轮询 Keyboard 的输入框可能失效。普通聊天联机有效，仍受服务器过滤。 |
| **G. 安全降级的比例移动** | “单机或明确支持的服务器里轻推慢走；公共服自动退回当前数字移动。” | WASD 映射只有 8 向和 0/1；需要介入 MC movement float，并知道服务器是否允许。 | 状态已有连续轴：`ControllerState.java:38-46`；当前数字回退：`GameKeyInjector.java:111-129`。需新增 MovementInput 接入和握手。 | **L**：打破当前零 Mixin 架构，还需服务端 companion、协议、回退和反作弊测试。 | 不冲突 N1–N8，但超出 T1 且改变 `docs/ARCHITECTURE.md` §2 的零 Mixin决策。 | 未改服务器上卖点失效；仅按地址白名单不可靠；反作弊行为未知。 |
| **H. 上下文自绘按键提示** | “当前能按什么直接显示 A/B/X 图标，不再记固定布局。” | 配置层只能显示键盘字母，不知道当前 screen、焦点及玩家改过的原版键位。 | 复用模态判断 `ControllerInputHandler.java:123-160`、焦点目标 `GuiNavigator.java:129-221`、按钮位 `TritonProtocol.java:114-158`。 | **S/M**：先做世界/容器/菜单三套提示；第三方精细语义另算。 | **符合 N7**：自绘而非官方 Steamworks glyph。 | 容易遮挡 GTNH 密集 GUI；需可关闭、延迟淡出和本地化。联机有效。 |

## 推荐排序

| 排名 | 下一阶段核心卖点 | 选择理由 |
|---|---|---|
| **1** | **B. GTNH GUI 兼容包** | 目标用户大部分时间在 GUI；它直接决定“能否真正玩 GTNH”，也是配置层最难替代的能力。应先建立 NEI、箱子/机器、合成、任务书四类人工验收矩阵，再决定适配范围。 |
| **2** | **A. 真正兑现 Xbox 支持** | README 已对外声称支持 Xbox，而源码完全没有 backend。先补齐可避免产品定位与现实能力冲突，也扩大硬件覆盖，不把项目押在单一逆向协议上。 |
| **3** | **C. 有状态热栏径向盘** | 可完全在客户端读取真实物品并走原版槽位切换，联机风险低；比静态 Steam Touch Menu 有清晰、可演示且不依赖第三方 GUI 的增量价值。 |

**明确不做/暂不选：**

- **D 触觉**：保留为增强项；目前只有受伤事件，且 E6 未完成，不足以单独扛“核心卖点”。
- **E 陀螺仪**：硬件差异化强，但只惠及 Triton，且 MC 缺少可靠瞄准上下文；排在 Xbox 覆盖与 GTNH GUI 之后。
- **F 软键盘**：价值真实但工作量 L，中文/第三方文本框兼容面过宽；先做 H 的上下文提示可低成本验证 overlay 交互。
- **G 比例移动**：暂不做。公共服务器上必须失效或退化，还会引入 Mixin、服务端协议和反作弊风险，与当前保守架构方向相反。
- **H 按键提示**：适合作为 S/M 配套交付，不足以独立成为核心卖点。
- 继续遵守 **N1–N8**：不做分屏、macOS、全局触控鼠标、跨版本移植、一期完整重映射、多指手势、官方 glyph；真 Deck 验证前不宣传 Steam Deck 游戏模式。
- 不做 auto-craft、自动任务、批量搬运宏、定时连点或自动行走：这些既偏离控制器输入职责，也会扩大联机规则风险。

## 证据等级

| 等级 | 本报告中的结论 |
|---|---|
| **A：源码直接证实** | 数字移动、GUI 导航/点击/滑条、触控板与摇杆视角、受伤触觉、Triton-only provider、IMU“只读未消费”、配置项实际范围。 |
| **B：仓库实验/决策文档记录** | hid4java Windows/Linux 真机通过、E1 Steam 共存、E4/E5/E7、Panama Linux 损坏、E6 未跑。此次为只读审计，未重跑硬件实验或单测。 |
| **C：高置信推断** | GTNH GUI 适配、Xbox backend、径向盘可在现有 seam 上实现。依据是已有 `ControllerState`、GUI bridge、绘制事件和热栏 API；具体工期仍取决于真机/真整合包测试。 |
| **D：中等置信推断** | 软键盘能覆盖多数 `GuiScreen.keyTyped` 文本框、陀螺仪经显式按住可稳定使用、挖掘完成可客户端推断。第三方 GUI、IME、联机回滚均可能推翻部分假设。 |
| **不可声称** | “所有 GTNH GUI 已支持”“Xbox 已支持”“360° 模拟移动已支持”“所有服务器反作弊兼容”“Steam Deck 游戏模式可用”“131 个单测等于整合包验收”。 |

## 被高估项

| README/文档表述 | 审计判断 |
|---|---|
| **#1 360° 模拟量移动** | **明显高估**：源码是阈值化 W/A/S/D，README 增量表把未来能力写得像现有卖点。 |
| **#2 GUI 焦点导航覆盖背包/箱子/按钮** | 基础能力真实且是当前最强项，但若据此宣传“GTNH GUI 完整可用”仍属高估；没有 NEI、任务书、典型机器 GUI 的代码适配或验收记录。 |
| **#3 自绘按键提示** | **尚未实现**；现有白框是焦点提示，不是按钮 glyph/操作提示。 |
| **#4 受伤、挖掘完成、GUI 悬停触觉** | **范围高估**：只有受伤触觉进入游戏调用链；后两种事件不存在。 |
| **#6 联机反作弊兼容** | **价值表述高估且近乎空壳**：当前没有比例移动可关闭，也没有服务器检测/握手。数字 KeyBinding 风险较低不等于“反作弊兼容已实现”。 |
| **“同时支持标准 Xbox 手柄”** | **与源码不符**：抽象接口为它留好了位置，但唯一真实 backend 仍是 Triton。 |
| **N5 所称预设布局、摇杆交换、模态开关** | 只有一个固定布局及部分感觉/模态配置；没有多预设或摇杆交换。 |
| **Steam Deck/沙发叙事** | 沙发 PC 自洽；Steam Deck 游戏模式仍是 N8，未经真机验证前不能合并宣传。 |
| **131 个纯单元测试全过** | 对协议数学和输入逻辑有价值，但 `docs/ARCHITECTURE.md` §5 明确它们不启动 MC、不需硬件，不能替代 GTNH GUI、Java 8/LWJGL2、Xbox 与 Deck 验收。 |
