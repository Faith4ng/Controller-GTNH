# 决策清单

状态：`DECIDED` 已决（grill-me，2026-09-13）/ `BLOCKED` 等实验。
每条含**决定 / 理由 / 被否掉的选项与原因 / 影响**。

## 已决（调研阶段闭环）

| ID | 决定 | 依据 |
|---|---|---|
| D-A1 | 产品定位是"**1.7.10 控制器 mod，SC26 作为第一优先 backend**"，不是"SC26 专用 mod" | 需求是通用的（GTNH #23030 要的是"能用手柄玩"）；SC26 独占行为不受我们控制 |
| D-A2 | 不把"触控板当鼠标"作为设计目标 | Steam Input 配置层已解决，社区已有 GTNH 现成配置并实测可用 |
| D-A3 | Triton 协议实现以 **SDL3 上游源码**为唯一事实源 | 协议非 Valve 公开规范，只有 SDL 与内核驱动两处独立实现 |
| D-A4 | Java 侧 HID 访问候选收窄为：**Panama FFM（Java 22+）** 与 **hid4java 0.8.0（Java 8）** 两种；排除 usb4java（Windows 要换驱动）、purejavahidapi（2016 停更，仅作参考实现）、SDL-Java 绑定（SDL3 无绑定，libsdl4j 是 SDL2 且无 Triton 驱动） | 见 `RESEARCH.md` 轨道 4 |
| D-A5 | GUI 导航走"直接调 `GuiScreen` 方法 + 自绘光标"，不伪造 OS/LWJGL 鼠标事件 | LWJGL2 事件队列由 native 填充不可干净注入；且绕开 Wayland/gamescope 绝对指针问题 |
| D-A6（**已被源码取证修正**） | 原列 4 个补丁点。实测**前三个都不必 mixin**：`GuiScreen.handleInput()` / `Minecraft.runTick()` / `KeyBinding.setKeyBindState` / `MovementInputFromOptions` | Forge javadoc + 1.7.10 patch 已取证；`handleInputClick` 不存在于任何版本 |

## 已决（grill-me 2026-09-13）

### D1 目标场景 = (a) PC + SC26 无 Steam 为构建目标，(c) 面向 1.7.10 社区为发布意图
- **(b) Steam Deck 游戏模式仍列为 Non-Goal**：E1 已 PASS，只证明 Windows 上可共存；真 Deck 尚未验证。
- E1 已结案，不阻塞后续实现。
- 影响：`ConflictGuard` 从未实现——E1 已证共存成立，不需要冲突守卫。原方案（"防御性实现 + 可关闭"。

### D3 版本范围 = 仅 MC 1.7.10 / Forge
- 否：加 1.8.9（有 LambdaControls 谱系）、加 1.12.2（**正是 Controllable 起点**）——那些版本不空洞，且跨版本会验证成本 ×3，而最难的设备层**一行都不用重抄**。

### D5 运行时基线 = (C) 双基线（**2026-09-13 修正：MR-JAR 被推翻**）
- 支持矩阵：**vanilla 1.7.10 + Forge + JDK 8** ∥ **现代化 1.7.10（GTNH / lwjgl3ify，JDK 17→25）**。发布版两条基线当前都走 **hid4java**；Panama 因 Linux 真机路径损坏仅作待修备选，见 §二十三。
- **验收环境只有现代化那一条**（轻量 Prism 实例）。Java 8 / LWJGL2 基线靠**构建期保证**（Java 8
  字节码、不直连 LWJGL3）而不是测试，见 `docs/RISKS.md` R7。

> **修正**：下面原本写的"交付形态优先 Multi-Release JAR"**不成立**。证据：① lwjgl3ify
> README 明确它的 mixin 让 UniMixins 的 JarDiscoverer **忽略 `META-INF/versions/*`**
> （"not Java 9-aware"）；② RetroFuturaBootstrap 的 `LaunchClassLoader` 直接按
> `jar!/path` 取类，不做版本选择；③ GTNH 整合包 issue #10447 有读
> `META-INF/versions/11/...` 报错的先例。且 Jabel 不提供新 JDK 的 API，JVM Downgrader
> 的 stub 是精选子集——两者都**不会**让你编译期引用 `java.lang.foreign`。

- **新的交付形态（取代 MR-JAR）**：一个 jar，根目录全部是 **Java 8 字节码**；FFM 实现以
  **嵌套 jar + 私有类加载器**携带：启动时判 `java.specification.version >= 22`，把内层
  `backend-panama.jar` 解到临时目录并用 `URLClassLoader` 加载。
  - 优点：不受 LaunchClassLoader 的 versions 盲区影响；Java 8 环境根本不去碰 FFM 类。
  - 代价：内层类不能引用外层类型（只能过 `Transport` 接口 + 反射构造），需验证 mod
    类加载器能看见从私有 loader 返回的对象（**E4 已重写为此**）。
  - **退路：纯反射驱动 FFM**（`Class.forName("java.lang.foreign.Linker")` 等）——GTNH 调研
    推荐的形态。代码能写，但 `MemoryLayout` 组合写起来很丑，所以不作第一选择。
- 选 Panama 的**真正收益**（保留）：零第三方库、零原生二进制分发 → **消灭 R6（JNA 与 GTNH 包内其他 JNA 用户冲突）** 与 32/64 位打包问题。
  - Windows：FFM → `setupapi.dll` + `hid.dll`(`HidD_GetFeature/SetFeature`) + `kernel32`(CreateFile/ReadFile)
  - Linux：FFM → `libc` + `/dev/hidraw*` + `HIDIOCSFEATURE` ioctl
  - 参考实现：purejavahidapi 的 Windows 后端是同一套调用的 JNA 版本
- 否：只留 Panama（会砍掉 vanilla 用户，与 D1 的发布意图冲突）、只留 hid4java（保留 R6）。

### D11 构建工具链 = 两条并存，**现代化侧先做**（新增 2026-09-13）
- 现代化侧：**`GTNewHorizons/ExampleMod1.7.10` 的 starter.zip**（⚠️ `GTNHModTemplate`
  这个仓库**不存在**，社区口传的"模板库"就是它）→ Gradle **9.3.1** + **JDK 25** +
  RetroFuturaGradle / GTNHGradle（**不用 ForgeGradle 1.2**），开
  `enableModernJavaSyntax=jabel` 以 Java 17 语法产出 **Java 8 字节码**。
- vanilla 侧：JDK 8 + Gradle 4.4.1 + `com.github.GTNewHorizons:ForgeGradle:1.2.11`。
- 起步（现代化侧，由用户执行，不属长构建但首次确实耗时）：解压 starter.zip → 改
  `gradle.properties`（modName/modId/modGroup）+ `LICENSE-template`→`LICENSE` +
  `src/main/java/com/myname/mymodid/` 包名与 Tags → `git init` + 首 commit（版本号取
  git tag）→ `./gradlew build`。
- 约：首次构建**必须联网**（Gradle 9.3.1 / MCP / MC jar / Forge / mappings / JDK25 toolchain），
  `--offline` 首次必然失败。
- **已验（E5 PASS）**：starter/RFG 产出的 jar 在真 vanilla Forge + JDK 8 上加载并连续运行 8 分钟
  → **只留一套工具链**。

### D7 MVP 验收 = (甲) 两层
- **逻辑层全自动**：`DevSignalBackend` 注入脚本化 `ControllerState` 序列 + JUnit，**不启动 MC**。断言至少含：死区内输出严格 0；模拟量→`MovementInput.moveForward/moveStrafe` 是连续 float 而非 ±1/0；虚拟光标坐标→`slotUnderMouse` 正确；设备拔出→`KeyBinding.unPressAllKeys()` 被调用且无卡键。
- **集成层人工清单**：6 项勾验（见 `ARCHITECTURE.md` §6），在现代化基线上各一次。
- **端到端延迟不设 T1 门槛**，只记录基线数值（软件渲染下测量口径说不清，第一版定死会被自己卡住）。
- 否：(乙) CI 里 xvfb + llvmpipe 真起 MC 端到端断言（老 FG 依赖 + 软件 GL + AWT，成本 R13；且只有"要做成公开维护的 mod"才值）；(丙) 全人工（中后期回归成本陡增）。

### D6 / D8 / N1..N7 边界 → 见 `README.md` 的 Non-Goals
- **N1 本地分屏：不做**，但 `ControllerState` **预留 `playerIndex` 字段**（成本近零，避免日后重造接口）。
- **N2 macOS：明确不支持/未验证**。
- **N5：一期不做完整手柄重映射 UI**，只给预设布局 + 少量开关（死区/曲线/摇杆交换/模态）。
- **N6：一期不做触控板手势识别**（0x42 只给归一化坐标+压力，非触点图；`0xAC` 无人用过），只用单指绝对定位 + 压力。
- **N7：一期不接 Steamworks glyph**（R8/B4 未验证），用自绘按键提示。

### D9 发布姿态
- 许可证 **MIT**（与蓝本 Controllable 一致、可双向抄；hid4java 亦 MIT；**排除 GPL**——会污染从 MIT 项目抄来的结构；Apache-2.0 为备选）。
- **Modrinth 首发**（实测接受 1.7.10，forge+1.7.10 = 914 项；CF 2026 起下载要 API key）。
- **E1/E2/E3 有结论后才去 GTNH #23030 回帖**（提前回帖 = 公开承诺 + roadmap 被别人排期）。当前 E1、E2 已 PASS，E3 未开始，条件**尚未满足**。
- README 明确写"个人项目，无维护承诺；协议逆向自 SDL，Valve 固件更新可能随时破坏"。

### D10 承诺范围 = **只承诺做到 T1**
- T1（MVP）完成后重评；T2（触觉/IMU/径向菜单）、T3（通用 backend 打磨）各为独立可停点。
- 理由：一次承诺到 T4 的项目，通常死在 R2（上游固件漂移）上。

## BLOCKED（等实验）

| ID | 状态（2026-09-15） | 依赖 / 结论 | 证据 |
|---|---|---|---|
| B1 | **未解** | `JInputBackend` 去留；E3 三状态枚举未开始 | `docs/EXPERIMENTS.md:78-86` |
| B2 | **实质已解** | E1 已 PASS，证明 Steam Input 接管时裸 HID 仍可共存；`ConflictGuard` 不再是必要前提 | `docs/EXPERIMENTS.md:26-32`；最终结果见 `docs/findings-E2.md:232-235` |
| B3 | **实质已解** | E2 多轮已证触控板原始坐标、IMU 与触觉能力可用 | `docs/EXPERIMENTS.md:48-73,141-163` |
| B4 | **未解** | T4（Steamworks glyph）是否立项；非 Steam appid 初始化未验 | `docs/EXPERIMENTS.md:192` |
| B5 | **已解** | 嵌套 jar + 私有 loader 的 hid4java 分支 E4 PASS；Panama 分支仍待收尾 | `docs/EXPERIMENTS.md:87-141` |
| B6 | **已解** | E5 PASS：reobf jar 在真 vanilla Forge 10.13.4.1614 + JDK 8 加载并连续运行 → **可只养一套工具链**，FG1.2.11 工程不再必需 | `docs/EXPERIMENTS.md` E5 |

## 实现进度（2026-09-15）

| 项 | 状态 |
|---|---|
| `experiments/triton-probe` 协议层 | `--selftest` **34 项全通过**；54B Full MTU、拆帧、`seq` 成帧统计与四元数解析已补齐 |
| **E1 Steam 共存** | **PASS 已结案**：Steam Input 真正接管后 5281 帧 @266.4 Hz，与 Steam 关闭时逐项一致 |
| **E2 协议驱动** | **PASS 多轮**：Windows 5 轮；Linux 真游戏端到端 **261.6 Hz**，触控板、IMU、触觉等能力已证 |
| Panama FFM 传输层 | Windows 真机 E2 已通过；Linux **真机已证损坏**：`HIDIOCSFEATURE` 抛异常，errno 读取亦有误。发布版不采用 |
| hid4java 传输层 | **Windows 与 Linux 真机均通过**，现为所有发布版本默认路径 |
| **E3 jInput 枚举** | **未开始**；Windows + Xbox 手柄环境已就绪 |
| **E4 嵌套传输** | **PASS（hid4java 分支）**；跨 loader 接口、嵌套 JNA 原生加载与 Linux LiveRead 已通过。Panama 分支未验 |
| **E5 工具链** | **PASS**：reobf 主 jar 在真 Windows vanilla Forge 10.13.4.1614 + JDK 8.0_51 上加载、初始化并连续运行 8 分钟（116784 帧，零类加载错误，真手柄；证据 `logs/fml-client-1.log`）|
| **E6 `0x44` 触觉窗口** | `--rumble-at` 工具已就位，实验未跑 |
| **E7 JNA 隔离** | **CLOSED**：隔离 hid4java、共享游戏侧 JNA；`TransportPolicy` + 6 项测试已固化 |
| mod 主体 | `src/` 下 **46 个 `.java`**；协议层、嵌套传输、按键闸门、视角手势、GUI 指针与焦点导航、配置界面及 3 个 `net.minecraft.*` 桥接类已落地 |
| 构建与测试 | `./gradlew check` **BUILD SUCCESSFUL**；`./gradlew test` **131 个单元测试全过**（11 个测试类，0 fail / 0 skip） |
| 发布产物 | 主 jar `build/libs/controllergtnh-<version>.jar`；`META-INF/controllergtnh/` 下 transport jar、hid4java、JNA 布局完整，`shadow/com/sun/jna` 计数为 0 |

---

## D11 补（2026-09-13，starter.zip 实物核验后落定，详见 `docs/TOOLCHAIN.md`）

原先"D11：两套工具链并存"是**推断**，现在有了逐字节核对过的事实，且其中两条会直接改变写法：

1. **不写 `build.gradle`**。官方模板当前是 3 行 shim（`id("com.gtnewhorizons.gtnhconvention")`），
   配置全在 `gradle.properties` + `dependencies.gradle` + `repositories.gradle`。已把官方构建文件
   原样拷入本仓库，**示例 mod 源码故意不拷**。
2. **`jabel` ⇒ 编译 toolchain 是 JDK 17 ⇒ `java.lang.foreign` 不在主 source set 的编译类路径上**。
   这把 D5 从"我们选择不用 MR-JAR"变成"**在主 jar 里根本编译不出 FFM 代码**"——
   Panama 实现必须由独立 toolchain 编成 `backend-panama.jar` 再嵌套装载。E4 因此是**必做项**，不是优化项。
3. 首次构建**硬阻断**：`GitVersionModule` 要求仓库至少 1 个 git tag（本仓库当前为 0）。
   方案 A `git tag v0.0.1` / B `VERSION=...` / C `gtnh.modules.gitVersion=false` —— A 需用户确认。
4. `usesMixins` 必须与**第一个 mixin 类同 commit** 落地（`mixinsPackage` 指向不存在的包会直接构建失败）。

插件/版本事实（含互相矛盾处）：Gradle wrapper 9.3.1（daemon JDK 25）、RFG 插件 id 是
`com.gtnewhorizons.retrofuturagradle`（**不是** `retrofuturabuild`）、模板经 GTNHGradle 2.0.20
解析到 RFG **2.0.2**（RFG 自身最新 2.0.4）、**RFG 2.x 源码要求 Gradle ≥ 9.2**（其 README 的
"7.6–8.8"是 1.x 时代陈旧描述）。UniMixins 由 `usesMixins=true` 自动接入 `0.3.1:dev`。

## 十五、MVP 的 mixin 数量 = 0（2026-07-13，读反编译源码得出）

`setupDecompWorkspace` 之后本地就有真 1.7.10 源码（`build/rfg/minecraft-src/java`），逐条查证：

| 我以为要 mixin 的东西 | 实际入口 | 证据 |
|---|---|---|
| 数字量动作注入 | `KeyBinding.setKeyBindState(int,boolean)` **公开静态**，直接写 `pressed` | `settings/KeyBinding.java:41`，MC 自己在 `Minecraft.java:1839` 同一调用 |
| "按下"语义（背包/冲刺这种一次性） | `KeyBinding.onTick(int)` → `++pressTime`，`isPressed()` 消费 | `KeyBinding.java:28/105` |
| 视角旋转 | `Entity.setAngles(float yaw,float pitch)` **公开** | `entity/Entity.java:360`，`EntityRenderer.java:1061` 用的就是它 |
| 暂停菜单 | `Minecraft.displayGuiScreen(GuiScreen)` 公开 + `GuiIngameMenu` 无参构造 | `Minecraft.java:829` |
| 受伤触觉 | `EntityLivingBase.hurtTime` **public int** | `EntityLivingBase.java:69` |

仍然需要补丁的只剩两类，都不在 MVP 关键路径上：**模拟量幅度**（B 方案，键盘只有 0/1）与
**GUI 虚拟光标/列表滚动**（C 方案，`GuiScreen` 的 `handleKeygenButton`/`mouseClicked` 是 protected）。

连带收益（写下来以免将来又想回去）：
- `usesMixins` 继续 `false` → 不碰 UniMixins、不碰 GTNH  mixin owner 冲突、不需要 mixin 配置文件
- 风险 R7（1.7.10 mixin 兼容性）与 §3.4 的 mixin 命名空间问题**移出 MVP 关键路径**
- 兼容性面从"改 MC 字节码"降到"调用公开 API"，被其他 mod 打破的概率大幅下降

反向代价，说清楚：走公开 API 就**拿不到模拟量**，摇杆轻推只能是"走/不走"两档；
这属于产品手感问题，不是能力问题，等 B/C 方案一起做。

## 十七、传输层打包：JNA 不可重定位 ⇒ 嵌套 jar 从"优化"升回"正解"

### 前提（都已一手取证）

| 约束 | 事实 |
|---|---|
| Java 8 基线要有能用的人机传输 | hid4java 0.8.0（E2 实测跑通，与 Panama 结果逐项一致）——但它**依赖 JNA** |
| JNA 不能改名 | JNI 符号 `Java_com_sun_jna_Native_*` + `FindClass` 字面量 + `"/com/sun/jna/"` 资源路径字面量（§TOOLCHAIN 九，三条主源） |
| GTNH 的 `shadowImplementation` 默认就是改名 | `ShadowModule.java`：`relocateShadowedDependencies`/`minimizeShadowedDependencies` 默认 true |
| Panama FFM 进不了主源集 | jabel 把编译钉在 JDK 17，`java.lang.foreign` 不存在（E4 前提） |
| 重定位关不掉得干净 | 可以 `relocateShadowedDependencies=false`，但那是**全局**开关，会把我们自己该隔离的东西也暴露出去 |

### 结论

**嵌套 jar + 私有 child-first `URLClassLoader`** 是唯一同时满足两条的机制：

1. **不改名**就能带自己的 hid4java+JNA（类层面与整合包隔离，JNI 符号仍然对得上）；
2. 主源集零 FFM 引用的前提下带 Panama 后端（D5 不变）；
3. 一个机制装两种传输：`transport-hid4java.jar`（JNA，Java 8+）与 `transport-panama.jar`（JDK 22+），
   运行时按 `java.specification.version` 选。

于是 **E4 不再是"可选优化"，而是发布件的正解**；`shadowImplementation` 那条便宜路被取证否证。

### 但有一件事嵌套 loader 救不了，必须先实测再依赖

`System.load` 是**进程全局**的：一个 JVM 里只有一份真正生效的 `jnidispatch`。JNA 自己也承认这点
（"Not a problem if already loaded in another class loader… we can't distinguish the difference"）。
所以两个类加载器各带一份 JNA 时，第二份的 `initIDs` 是对着**先加载的那个 native 库**跑的。
版本一致则无事，不一致就是 JNA 那句响亮的 `There is an incompatible JNA native library installed`。

> **E7（新增，必须先做）**：一个最小实验——同进程放两份不同版本 JNA、各自私有 loader，验证
> `HidServices.getDevices()` 能否同时工作。**在 E7 出结果前，"嵌套 loader 解决 JNA 冲突"这句话
> 不许写进 README 或 issue 回复。**

### 顺带一条时间炸弹

lwjgl3ify 路线上若真跑到 JDK 24+，JEP 472 之后需要 `--enable-native-access=com.sun.jna`
（Forge 论坛有实例）。v1 不碰，但**装包文档里要留一句**。

## 十八、传输 loader：**隔离 hid4java，共享 JNA**（E7 实测推翻了我原来的设想）

我原以为"私有 child-first loader 让我们带自己的 JNA"。E7 的 **B1** 把它打掉了：pack 的 JNA
一旦先初始化，我们那份**在 `Native.<clinit>` 就抛 `Error`**，类加载器隔离完全无效。
能用的形状是 **B2**：

| 包 | 委托方向 | 为什么 |
|---|---|---|
| `com.controllergtnh.*`（api 契约） | **parent-first（永远）** | 跨 loader 的 `instanceof`/字段读要求同一 Class 身份 |
| `com.sun.jna.*` | **parent-first（若环境有），否则用自己的** | JNA 全进程只能有一份生效；改名会死（JNI 符号 + `FindClass` + 资源路径三重字面量） |
| `org.hid4java.*` | **child-first** | 它只是 JNA 接口 + 纯 Java，B2 已证可跑在 parent 的 JNA 上 |

配套硬要求：
- 用 parent 那份之前先校验 `Version.VERSION >= 5.8.0`（hid4java 0.8.0 的 POM 下限），
  **我们自己报错**，别放它去 `Native.<clinit>` 抛用户读不懂的 Error
- 仍须随包带一份 JNA：干净的原版 Forge 1.7.10 没有 JNA，那时 parent 问不到
- `minimizeShadowedDependencies=false`（JNA 靠字面量找自己的类，minimize 会削掉）
- 验收命令：`unzip -l <jar> | grep -c "shadow/com/sun/jna"` 必须为 **0**

固化在 `com.controllergtnh.transport.TransportPolicy`（+6 项测试），不是口头约定。

### 这条反过来给"Panama 为主"加了一分
Panama 后端（JDK 22+）一行 JNA 都不碰。D1/N7 那个"主路径 Panama、兜底 hid4java"的选择
原本理由是"零原生二进制"，现在多了一条**有对照数据**的理由：兜底路径要背整张 B1/B2 委托表，
主路径不需要。

## 十九、槽位识别可以用 caps，不必只靠"试着发一次看报不报错"

`HidP_GetCaps` 实测：承载状态流的 collection 是 `usage=0xFF00/0x1` +
`InputReportByteLength=54`。Puck 上另外四个空槽的判据本来是"发 feature 报告看是不是 gle=31"
（副作用探测）；现在多了一条**声明式**判据：先看 `InputReportByteLength` 是否为 54。

- 好处：不用先对空槽发一次写请求就能跳过它，探测更安静（也少一次可能被固件记账的 feature 写）
- 限制：只在 Windows 有这信息（Linux hidraw 没有 caps 查询），所以 **loader/transport 仍必须
  保留"逐个试"的回落路径**，caps 只是加速器
- 硬约束不变：**永远不得按长度分类报告**（54 是 OS 补齐的结果，不是报告本身的属性——本轮正好
  证明了两者可以差 4 倍以上）

## 二十、从日志取证的两条规矩（各用一个错记录换来）

1. **计数只能用汇总行**，不能用"某字符串出现的行数"。同一份 probe 在不同构建里对未知 id
   的打印详略不同，行数跨会话/跨构建**不可比**；`unknown reports : {id=次数}` 才是同一口径。
2. **"对照组"必须检查它真的没有自变量。** `--rumble-demo` 的 STEP-1 标着 "silence (baseline)"，
   代码里却每 40 ms 写一次 `rumble(0,0)`——用它去否证"某报告与触觉相关"是**自变量未控制**。
   以后写对照实验，先读对照组那一支的实现，不读标签。

连带：一个 id 可以是**活动耦合**的（只在某类写入期间出现）。所以"未知 id 是否出现"**不能**
当成设备差异或固件版本差异的证据，只能当成"本机这段时间做过什么"的证据。

## 二十一、嵌套传输的**具体布局**与防漂移措施

E4 落地后，`META-INF/controllergtnh/` 下的形状就是对外契约的一部分：

| 条目 | 内容 |
|---|---|
| `transport-hid4java.jar` | 我们自己的传输实现（`com.controllergtnh.transport.hid4java.*`），**Java 8 字节码**（独立 `--release 8` 编译，不继承主源集的 jabel 自由） |
| `lib/hid4java-0.8.0.jar` | 原样内嵌，不重打包 |
| `lib/jna-5.16.0.jar` | 原样内嵌，版本**显式钉住**（`transportLib` 配置 `transitive = false`，hid4java 的 POM 无法偷偷升版） |
| `LICENSE-hid4java.txt` | 上游 jar 里没有许可证文件，而 MIT 要求随附声明；文本逐字取自上游 `LICENSE` |

不重打包 hid4java/JNA 是有意的：重打包会动到它们的原生库、签名与许可证文件，而这三样恰恰是
`findings-JNA.md` 证明"不能碰"的东西。

**防漂移**：`TransportClassLoader.HID4JAVA_TRANSPORT_RESOURCES` 里写死了三个文件（含版本号），
而版本号会随依赖升级变化——所以加了 Gradle 任务 `verifyTransportLayout`（挂在 `check` 上），
在**构建期**断言产物里确有这三个条目。升级依赖却忘了改 loader，会红在构建上，而不是红在玩家的
第一次启动。

**已知弱点（明确记下）**：资源名带版本号意味着"升级 JNA"是两处编辑。若将来传输变多，
应改为构建期生成一份 manifest 资源，由 loader 读取；现在为两个文件引入这层机制不划算。

## 二十二、GUI 导航：**不用 AT、不用 Mixin**，用一个住在 vanilla 包里的桥接类

1.7.10 的 `GuiScreen.mouseClicked / mouseMovedOrUp / mouseClickMove / keyTyped` 都是 `protected`。
但 Java 的 `protected` **包含包内可见**，所以把桥接类放进 `net.minecraft.client.gui`
（`ControllerGtnhGuiBridge`）就能直接调用：

| 方案 | 代价 |
|---|---|
| Access Transformer | 需要 `accessTransformersFile`、SRG 名清单、构建期配置；宽化是全局的 |
| Mixin | 需要 `usesMixins=true` + UniMixins + 命名空间风险（R7 那一整摊） |
| **vanilla 包内的桥接类（选它）** | 一个新类；**reobf 会自动把调用点重映射成 SRG 名**——这是关键，反射字符串做不到 |

**为什么"reobf 自动重映射"这条是决定性的**：dev 环境跑 MCP 名、玩家环境跑 SRG 名。用反射就必须
两套名字都试，而且第一套（MCP 名）只在 dev 有效——**失败只出现在玩家侧**。桥接类是编译期引用，
重新混淆时被一起改写，dev 与线上走同一条代码路径。

**SRG 名从本地映射表查得，不是猜的**，而且猜错了一次：
`mouseMovedOrUp` 的真名是 `func_146286_b`；我原以为的 `func_146274_d` 其实是 `handleMouseInput`。
（来源：`~/.gradle/caches/minecraft/net/minecraftforge/forge/1.7.10-*/unpacked/srgs/srg-mcp.srg`）

**光标用真实指针**：不自己画，而是 `Mouse.setCursorPosition()` 把系统指针移到我们要的位置
（`EntityRenderer` 画光标用的就是 `Mouse.getX()/getY()`）。好处是**悬停、tooltip、按钮高亮、
点击目标全部是游戏自己的行为**，不存在"我们画一个、游戏判一个"的漂移。

**与人共用**：控制手柄不动时，反向从 `Mouse.getX()/getY()` 采纳指针位置（导航器每 tick 调
`cursor.set`，内部 clamp）。所以同一台机器上鼠标与手柄可以混用，不会互相拽回。

**已实现**：光标移动（右触控板相对量优先，右摇杆速度量兜底）、左键按下/拖拽/抬起、B 键发 Esc
（走 `keyTyped`，即屏幕自己的关闭逻辑，包括"确认退出"这类对话框）。

**创造栏滚动也已实现（`ControllerGtnhCreativeScroll`）**：原版只认 `Mouse.getEventDWheel()`，那是
无法合成的。做法是再放一个类进 `net.minecraft.client.gui.inventory`——因为
`GuiContainerCreative.ContainerCreative` 是**包私有**，在同包里 `inventorySlots` 与 `scrollTo(float)`
就是普通编译期引用；只有 `currentScroll` 是 private，才需要反射（双名字：`currentScroll` /
`field_147067_x`）。十字键上/下滚动，长按有初延迟+连发。

**Forge 自己的滚动列表也已接入**：`GuiModList` 的 mod 列表是 `GuiSlotModList extends GuiScrollingList`，
**不是** vanilla 的 `GuiSlot`，所以它一个条目都进不了焦点目标——选不中 mod，而依赖选中态才出现的
Config 按钮就永远隐藏。

**但它不能靠同包桥接类解决，这是踩过的坑**：`cpw.mods.fml.client` 的类来自**已签名**的 Forge
universal jar（`META-INF/FORGE.SF` / `FORGE.DSA`），而 vanilla `minecraft.jar` 的签名在 LaunchWrapper
加载时被剥离——所以 vanilla 包能放桥接类，Forge 包不能。JVM 的 `checkCerts` 拒绝把无签名类放进已有
签名类的包，抛 `SecurityException`：**加载即崩溃**，不是可以降级的错误。于是 Forge 的类只能走反射，
而且反射名必须是**产物里真实存在的名字**（从 class 常量池读出，不是猜）：

| 成员 | 产物里的名字 | 怎么用 |
|---|---|---|
| `left` / `bottom` / `slotHeight` / `scrollDistance` / `applyScrollLimits()` / `getSize()` / `elementClicked(int, boolean)` | 原名 | 反射读 / 调 |
| `top` | 原名（javap 复核产物：`protected final int top;`） | 二分搜索的**上界**，见 §二十四 |
| `listWidth` | 原名，但不用它 | 条目右边界由 `func_27256_c` 探测，行距改了也不会跟着错 |

`func_27256_c` 本身是 public，所以条目几何全部由它推导，Forge 改行距也不会跟着错。

**reobf 行为已在产物上验证**（不是推断）：从 reobf 后的 jar 反汇编，调用点确实被改写成 SRG：

```
GuiScreen.func_73864_a:(III)V     ← mouseClicked
GuiScreen.func_146286_b:(III)V    ← mouseMovedOrUp
GuiScreen.func_146273_a:(IIIJ)V   ← mouseClickMove
GuiScreen.func_73869_a:(CI)V      ← keyTyped
GuiContainerCreative$ContainerCreative.func_148329_a:(F)V   ← scrollTo
```

同时确认**反射用的字符串没有被改写**（仍是 `"currentScroll"` / `"field_147067_x"`）——所以那两套
名字必须都试，且这套逻辑只在真机 GUI 里可验（`docs/MANUAL-TEST.md` G7）。

## 二十三、传输路径"已被真机验证"的状态（2026-09-14）

发布前必须分清哪条路径是**测过的**，哪条只是"写完了"：

| 路径 | Windows | Linux | 结论 |
|---|---|---|---|
| hid4java 0.8.0（+ 自带 JNA） | ✅ E1/E2 交叉验证 | ✅ Linux 真机：261.6 Hz、`seq 32674/0/2` | **发布默认** |
| Panama FFM | ✅ E2（`WindowsHidTransport`） | ❌ 真机失败（`HIDIOCSFEATURE`，且 errno 读取本身有错） | 未来优化，不阻塞发布 |

所以"JDK 22+ 走 Panama、否则 hid4java"这个矩阵**暂缓执行**：在 Linux 侧把 Panama 修好并重新
验证之前，所有版本都走 hid4java。这不是倒退——hid4java 打包了全平台原生库（含 Steam Deck 的
linux-arm64），两条基线都能跑，代价只是 jar 大 2.9 MB。

**2026-09-15 构建验证**：`./gradlew check` green，105 个单元测试全过；E4 冒烟使用当前 `build/libs/controllergtnh-0.4.3.jar` 复跑 **PASS**。

## 二十四、滑条步长、音量滑条识别、Forge 列表行的可见性（2026-09-15）

**滑条一次走"滑条自己的最小步长"，不是行程的固定比例。** 原来固定 0.05（5% 行程），在 FOV 上
等于一次 4 度。最小步长不在公开 API 里（`Options.valueStep` 是 private），所以**实测**：拿
`Options.denormalizeValue` 问"多走这一点会得到什么值"，从最小的试探比例往上找第一个让值改变的
比例，那就是一步——各向异性过滤那种"向上取 2 的幂"的特殊吸附因此自动跟上。没有 step 的连续项
（GAMMA、灵敏度等）与音量滑条取 1%（屏幕显示就是整数百分比）；Forge 配置滑条按它自己显示的小数
位（`showDecimal` / `precision` 是 public）。合成点击的像素取整从截断改成 `Math.round`：150px
滑条上 1 像素的截断差与"走一格"同量级，会把整格吃掉。

**单击 = 1 格，按住加速。** `GuiNavigator` 记同一方向连续按了几次，步长从 1 格涨到最多 8 格；
方向变化、松手、白框离开滑条都会从头开始。推到两端后仍然把方向让出去，否则最外侧那个滑条
会把白框永久困住。

**音量滑条不再靠 `getEnclosingClass()` 识别。** 那是 class 文件的 `InnerClasses` 属性，运行时
重写过类的环境不保证成立（实测症状：Music & Sound Options 的滑条完全调不动）。改用可靠事实：
当前屏幕是 `GuiScreenOptionsSounds`，且按钮 id 等于某个 `SoundCategory.getCategoryId()`——那个
屏幕就是这么构造滑条的。

**Forge 列表的行几何要算出来，不能靠 `func_27256_c` 二分。** 两个坑会叠在一起。其一：那条函数
不认列表自己的上边界，任何落在首行之上的 y 都会回一个行号，于是滚岀上边的行被当成"可见"——
`buildTargets` 在列表上方造出白框（白框跑出列表），向上滚动被拒（"上面那行已经可见"），而向下
不受影响，因为二分止于 `bottom`。其二：二分一旦夹到 `[top, bottom]`，返回的就不再是这一行真正的
顶边；白框被压到列表上沿后**中心落进了下一行的 band**，`func_27256_c(focusX, focusY)` 于是报出
下一行 —— 推上时测的是白框画着的那一行（"可见"），既拒结滚动又没有可去的行，按键完全没反应。
所以行顶边按列表自己的数字算（`top + headerPadding + index*slotHeight - (int)scrollDistance + 4`，
即 `func_27256_c` 的逆），可见性判据统一为**格子的中点在列表上下沿之间**（和 vanilla 列表分支
同一条规则）：边缘被切掉一半的行不是可以指的东西，越过它的那一行才是下一次按键要滚出来的。
