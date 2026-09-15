# Controller-GTNH

Minecraft **1.7.10 / Forge** 的游戏手柄支持 mod，首发目标设备为 **Valve Steam Controller (2026，代号 Triton)**，同时支持标准 Xbox 手柄。

> 命名说明：Valve 官方产品名就叫 *Steam Controller*（2026），社区称 SC2 / Steam Controller 2；Valve 在采访中明确表示**不叫** "Steam Controller 2"。本仓库内部统一简称 **SC26 / Triton**。

## 为什么要做这个

- **Java 版 Minecraft 从未官方支持手柄**（仅基岩版支持）。
- **1.7.10 是整个 MC 控制器支持的唯一空洞**：Prism Launcher 官方文档写明控制器 mod 从 1.12.2（Controllable）起步；1.7.10 只剩 2012 年的 Joypad Mod 遗物（停更、多数闭源、下载死链）。
- **需求真实存在**：GTNH 官方仓库 issue [#23030 "Controller support"](https://github.com/GTNewHorizons/GT-New-Horizons-Modpack/issues/23030)（2025-12-26 开，至今未解）；r/GTNH 多条 Steam Deck 帖抱怨"找不到 1.7.10 能用的控制器方案"。

## Non-Goals（明确不做，grill-me 2026-09-13 锁定）

| # | 不做 | 理由 |
|---|---|---|
| N1 | **本地分屏 / 多人同屏** | Java 版无分屏渲染能力；Joypad Mod 那套实为"多客户端实例 + 局域网同步"，是另一个量级的工程。`ControllerState` **预留 `playerIndex` 字段**但功能不做 |
| N2 | **macOS 支持** | 完全未取证；一期只承诺 Windows + Linux |
| N3 | 触控板当鼠标 / 全局键鼠模拟 | Steam Input 配置层已解决，mod 加不了价值 |
| N4 | 1.8.9 / 1.12.2 移植 | 那些版本不空洞（1.12.2 正是 Controllable 的起点） |
| N5 | 完整自由重映射 UI（一期） | 1.7.10 `GameSettings` 只有键盘槽位；一期只给预设布局 + 死区/曲线/摇杆交换/模态开关 |
| N6 | 触控板手势识别（捏合/旋转/多指） | 0x42 只给归一化坐标 + 压力，不是触点图；一期只用单指绝对定位 |
| N7 | 官方 glyph（Steamworks 路径） | 依赖未验证的"非 Steam appid 初始化"；一期用自绘按键提示 |
| N8 | **Steam Deck 游戏模式**（暂时） | E1 已在 Windows 上证明与 Steam 共存，但真 Deck 未验；不作为目标场景，见 `docs/DECISIONS.md` D1 |

## 支持矩阵

| 环境 | 运行时 | HID backend | 状态 |
|---|---|---|---|
| vanilla 1.7.10 + Forge 10.13.4.x | JDK 8 | hid4java 0.8.0（发布默认） | E5 实测过；**当前无验收环境**，见 `docs/RISKS.md` R7 |
| 现代化 1.7.10（GTNH / lwjgl3ify） | JDK 17 → 25 | hid4java 0.8.0（发布默认） | hid4java 已实测；Panama 仅为备选，Linux 真机路径已证损坏 |
| macOS | — | — | **不支持** |

交付形态 = **嵌套 jar + 私有 classloader**。MR-JAR 方案已被推翻：1.7.10 的 `LaunchClassLoader` 与 lwjgl3ify 都忽略 `META-INF/versions/*`。

## mod 相对"纯 Steam Input 配置"的增量价值（按难度升序）

| # | 能力 | 为什么配置层给不了 |
|---|---|---|
| 1 | 360° 模拟量移动（走/跑/潜行混合） | WASD 只能 8 方向 |
| 2 | GUI 焦点导航 + 虚拟指针（背包/箱子/按钮） | dpad→方向键体验差，Mouse Region 脆弱 |
| 3 | 自绘按键提示 | 配置层只能显示键盘字母 |
| 4 | 触觉/振动反馈（受伤、挖掘完成、GUI 悬停） | 配置层没有振动来源 |
| 5 | 上下文感知的径向菜单（热键栏/物品快速选择） | Touch Menu 静态且无状态反馈 |
| 6 | 联机反作弊兼容（服务器端自动关闭模拟移动） | 配置层无感知 |
| 7 | 聊天/文本输入接管（软键盘或游戏内文本输入） | 只能靠 Steam BPM overlay |
| 8 | 陀螺仪瞄准与相机状态联动（仅开镜/瞄准时激活） | 单本地玩家之外的场景配置做不到 |

## 文档索引

| 文件 | 内容 |
|---|---|
| `docs/RESEARCH.md` | 调研证据库（**五路**子调查的全部结论 + 源 URL + 未核实项） |
| `docs/PROTOCOL.md` | Triton 裸 HID 协议要点（报告布局、Lizard Mode、IMU、触觉、平台差异） |
| `docs/ARCHITECTURE.md` | mod 架构：可插拔 input backend、MC 补丁点、模块划分、验收清单 |
| `docs/EXPERIMENTS.md` | **Go/No-Go 实验 E1–E7**（含当前进度）——开工先读这个 |
| `docs/findings-E2.md` | **E2 实测记录**（Puck 拓扑、≈265Hz、触控板/IMU 已可用、成帧待查项） |
| `docs/findings-JNA.md` | **E7 JNA 隔离实测**（隔离 hid4java、共享游戏侧 JNA） |
| `docs/TOOLCHAIN.md` | 构建工具链与开发/测试工作流 |
| `docs/RISKS.md` | 风险登记册 R1–R19 |
| `docs/DECISIONS.md` | 决策清单 D1–D11 + 实现进度表 |
| `experiments/triton-probe/` | E2 探针（Java，双传输层：Panama FFM / hid4java），`--selftest` **34 项断言全过** |

## 当前状态

`research-complete / decisions-locked / mod-主体已落地 / E1·E2·E4·E7 已 PASS`

| | 状态 |
|---|---|
| 调研与决策 | 完成（2026-09-12 五路调研 → 2026-09-13 grill-me 锁定）|
| E1 Steam 共存 | **PASS 已结案**——5281 帧 @266.4 Hz，与关 Steam 时逐项一致 |
| E2 协议驱动 | **PASS 多轮**——Windows 5 轮 + Linux 真机端到端 261.6 Hz |
| E3 jInput 枚举 | **未开始**（环境已就绪：Xbox 手柄 + Windows）|
| E4 嵌套传输 | **PASS**（hid4java 分支；Panama 分支未验）|
| E5 工具链 | **PASS**——reobf jar 在真 vanilla Forge 1.7.10 + JDK 8 上加载并连续运行 8 分钟 |
| E6 触觉窗口 | 工具已就位，实验未跑 |
| E7 JNA 隔离 | **CLOSED**——隔离 hid4java、共享游戏侧 JNA |
| mod 代码 | 协议层 / 嵌套传输 / 按键注入 / 视角手势 / GUI 指针与焦点导航 / 配置界面 均已落地 |

`./gradlew check` green，**131 个单元测试全过**。开发流程 = **WSL 侧构建与单测 + Windows 侧 PrismLauncher 测试**（主测试实例为轻量 Java 25 实例，见 `docs/TOOLCHAIN.md` §十一）。

**承诺范围：只承诺做到 T1（MVP）**；T2/T3 各为独立可停点。个人项目，无维护承诺——协议逆向自 SDL，Valve 固件更新可能随时破坏兼容性。

## 许可

MIT（见 `LICENSE`）。

## 开发者环境

两套工具链并存（D11），共用同一份 `src/main/java`：

| 侧 | 工程 | 工具链 |
|---|---|---|
| **现代化（首选）** | `GTNewHorizons/ExampleMod1.7.10` 的 **starter.zip**（⚠️ `GTNHModTemplate` 不存在；也不要 clone ExampleMod 仓库本身） | Gradle 9.3.1 + **JDK 25** + RetroFuturaGradle/GTNHGradle，`enableModernJavaSyntax=jabel` → Java 8 字节码 |
| vanilla | 手写 FG 工程 | JDK 8 + Gradle **4.4.1** + `com.github.GTNewHorizons:ForgeGradle:1.2.11`（JitPack） |

2026-09-15 起，日常流程为：**WSL 侧开发、构建、测试、部署**（一条命令 `tools/handoff.sh`：跳 patch
版本号 + 格式化 + 构建 + 131 个测试 + 投放产物；首参写 `minor` 则跳 minor 版本），产物落在 **Windows 侧的轻量 Prism 主测试实例**。**不使用 Gradle 开发客户端**（`runClient25`）——同配置下它在这台机器上只有约 23fps，而 Prism 实例约 100fps。细节见 `docs/TOOLCHAIN.md` §十一。

- Forge `10.13.4.1614`（1.7.10，下载页仍在线）；Mixin 经 **UniMixins**
- 1.7.10 自带依赖（已核实）：`org.lwjgl.lwjgl:lwjgl:2.9.1`、`net.java.jinput:jinput:2.0.5`（含三平台 natives）
- ⚠️ **FFM 代码不能带编译期 `java.lang.foreign` 引用**（Jabel/Downgrader 不供新 API），而 **MR-JAR 在 1.7.10 的 LaunchClassLoader 下不生效** → backend 以嵌套 jar + 私有 loader 携带，见 `docs/ARCHITECTURE.md` §4.2
- 已验证的当前可用产物：`experiments/triton-probe/`（E2 探针，纯 javac 构建，**`--selftest` 34 项全通过**）

## 硬件

开发/验证设备：Steam Controller (2026) ×1、Xbox 手柄 ×1。

## 起步顺序

1. **E3**（jInput 三状态枚举，裁决 `JInputBackend` 去留）——环境已就绪
2. **E6**（触觉开/关窗口实验，探针 `--rumble-at` 已就绪，需 Windows）
3. `docs/MANUAL-TEST.md` 的剩余人工验收（真手柄端到端已由 E5 会话顺带跑通）
4. E4 收尾（Panama 分支）

进度与已完成部分见 `docs/EXPERIMENTS.md` 与 `docs/DECISIONS.md` 的“实现进度（2026-09-15）”表。
