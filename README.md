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
| N8 | **Steam Deck 游戏模式**（暂时） | 被 R1/E1 卡着；有结论前不作为目标场景，见 `docs/DECISIONS.md` D1 |

## 支持矩阵

| 环境 | 运行时 | HID backend | 状态 |
|---|---|---|---|
| vanilla 1.7.10 + Forge 10.13.4.x | JDK 8 | hid4java 0.8.0 | 目标 |
| 现代化 1.7.10（GTNH / lwjgl3ify） | JDK 17 → 25 | **Panama FFM（主路径，零依赖）** | 目标 |
| macOS | — | — | **不支持** |

交付形态优先 **Multi-Release JAR**（一个文件覆盖两条基线），待 E4 验证；退路为双产物。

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
| `docs/EXPERIMENTS.md` | **Go/No-Go 实验 E1–E5**（含当前进度）——开工先读这个 |
| `docs/findings-E2.md` | **E2 实测记录**（Puck 拓扑、≈265Hz、触控板/IMU 已可用、成帧待查项） |
| `docs/RISKS.md` | 风险登记册 R1–R19 |
| `docs/DECISIONS.md` | 决策清单 D1–D11 + 实现进度表 |
| `experiments/triton-probe/` | E2 探针（Java，双传输层：Panama FFM / hid4java），`--selftest` 已过 |

## 当前状态

`research-complete / decisions-locked / **E2 第一轮已跑（硬件可行已证）**`。调研结束（2026-09-12，五路）；计划 2026-09-13 经 grill-me 锁定；E2 首轮实测结论见 `docs/findings-E2.md`。**尚未写 mod 代码**，E1/E3/E4/E5 未做。

**承诺范围：只承诺做到 T1（MVP）**；T2/T3 各为独立可停点。个人项目，无维护承诺——协议逆向自 SDL，Valve 固件更新可能随时破坏兼容性。

## 许可

MIT（见 `LICENSE`）。

## 开发者环境

两套工具链并存（D11），共用同一份 `src/main/java`：

| 侧 | 工程 | 工具链 |
|---|---|---|
| **现代化（首选）** | `GTNewHorizons/ExampleMod1.7.10` 的 **starter.zip**（⚠️ `GTNHModTemplate` 不存在；也不要 clone ExampleMod 仓库本身） | Gradle 9.3.1 + **JDK 25** + RetroFuturaGradle/GTNHGradle，`enableModernJavaSyntax=jabel` → Java 8 字节码 |
| vanilla | 手写 FG 工程 | JDK 8 + Gradle **4.4.1** + `com.github.GTNewHorizons:ForgeGradle:1.2.11`（JitPack） |

- Forge `10.13.4.1614`（1.7.10，下载页仍在线）；Mixin 经 **UniMixins**
- 1.7.10 自带依赖（已核实）：`org.lwjgl.lwjgl:lwjgl:2.9.1`、`net.java.jinput:jinput:2.0.5`（含三平台 natives）
- ⚠️ **FFM 代码不能带编译期 `java.lang.foreign` 引用**（Jabel/Downgrader 不供新 API），而 **MR-JAR 在 1.7.10 的 LaunchClassLoader 下不生效** → backend 以嵌套 jar + 私有 loader 携带，见 `docs/ARCHITECTURE.md` §4.2
- 已验证的当前可用产物：`experiments/triton-probe/`（E2 探针，纯 javac 构建，**`--selftest` 29 项全通过**）

## 硬件

开发/验证设备：Steam Controller (2026) ×1、Xbox 手柄 ×1。

## 起步顺序

1. **E2 硬件部分**（唯一卡点：手柄未插入）——插上手柄、关 Steam，在 Windows 上跑
   `java --enable-native-access=ALL-UNNAMED -jar triton-probe.jar --seconds=20 --raw`
2. **E1**（Steam 独占性 → 决定 N8 能否升格回 goals）
3. **E3**（jInput 可见性 → 决定 JInputBackend 去留）
4. **E5 → E4**（先定工具链数量，再定 backend 携带方式）

进度与已完成部分见 `docs/EXPERIMENTS.md` 开头的“E2 进度”段与 `docs/DECISIONS.md` 末尾的“实现进度”表。
