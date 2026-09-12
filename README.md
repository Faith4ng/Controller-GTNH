# Controller-GTNH

Minecraft **1.7.10 / Forge** 的游戏手柄支持 mod，首发目标设备为 **Valve Steam Controller (2026，代号 Triton)**，同时支持标准 Xbox 手柄。

> 命名说明：Valve 官方产品名就叫 *Steam Controller*（2026），社区称 SC2 / Steam Controller 2；Valve 在采访中明确表示**不叫** "Steam Controller 2"。本仓库内部统一简称 **SC26 / Triton**。

## 为什么要做这个

- **Java 版 Minecraft 从未官方支持手柄**（仅基岩版支持）。
- **1.7.10 是整个 MC 控制器支持的唯一空洞**：Prism Launcher 官方文档写明控制器 mod 从 1.12.2（Controllable）起步；1.7.10 只剩 2012 年的 Joypad Mod 遗物（停更、多数闭源、下载死链）。
- **需求真实存在**：GTNH 官方仓库 issue [#23030 "Controller support"](https://github.com/GTNewHorizons/GT-New-Horizons-Modpack/issues/23030)（2025-12-26 开，至今未解）；r/GTNH 多条 Steam Deck 帖抱怨"找不到 1.7.10 能用的控制器方案"。

## 本项目不做的事（当前立场，待 grill 确认）

- 不做"把触控板映射成鼠标"——那是 Steam Input 配置层已经解决的问题，mod 加不了价值。
- 详见 `docs/DECISIONS.md`（未决项）与 `docs/RISKS.md`。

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
| `docs/RESEARCH.md` | 调研证据库（四路子调查的全部结论 + 源 URL + 未核实项） |
| `docs/PROTOCOL.md` | Triton 裸 HID 协议要点（报告布局、Lizard Mode、IMU、触觉） |
| `docs/ARCHITECTURE.md` | mod 架构草案：可插拔 input backend、MC 补丁点、模块划分 |
| `docs/EXPERIMENTS.md` | **Go/No-Go 实验**（E1–E3），决定 backend 优先级 |
| `docs/RISKS.md` | 风险登记册 |
| `docs/DECISIONS.md` | 决策清单（grill-me 的落点，含未决项） |

## 当前状态

`research-complete / pre-experiment`。调研已结束（2026-09-12，四路子调查），**尚未写任何实现代码**，三个实机实验未做。

## 开发者环境（尚未验证）

- JDK 8 + Gradle **4.4.1**（ForgeGradle 1.2 的上限）
- Forge `10.13.4.1614`（1.7.10，下载页仍在线）
- ForgeGradle：上游 `1.2-SNAPSHOT` 已坏，用 GTNH fork `com.github.GTNewHorizons:ForgeGradle:1.2.11`（JitPack）
- Mixin：经 **UniMixins**（Mixin 0.8.5+，支持 1.7.10~1.12.2）
- 1.7.10 自带依赖（已核实）：`org.lwjgl.lwjgl:lwjgl:2.9.1`、`net.java.jinput:jinput:2.0.5`（含三平台 natives）

## 硬件

开发/验证设备：Steam Controller (2026) ×1、Xbox 手柄 ×1。
