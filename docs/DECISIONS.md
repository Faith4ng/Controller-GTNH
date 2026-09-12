# 决策清单

状态标记：`OPEN` 未决 / `DECIDED` 已决 / `BLOCKED` 等实验结果。
本文件是 grill-me 的落点；每条决议写清**决定 / 理由 / 被否掉的选项 / 影响**。

## 已定（调研阶段闭环，无需再议）

| ID | 决定 | 依据 |
|---|---|---|
| D-A1 | 产品定位是"**1.7.10 控制器 mod，SC26 作为第一优先 backend**"，不是"SC26 专用 mod" | 需求是通用的（GTNH #23030 要的是"能用手柄玩"）；SC26 独占行为不受我们控制；通用 backend 决定项目能否积累用户 |
| D-A2 | 不把"触控板当鼠标"作为设计目标 | Steam Input 配置层已解决，社区已有 GTNH 现成配置并实测"玩得很爽" |
| D-A3 | Triton 协议实现以 **SDL3 上游源码**为唯一事实源 | 协议非 Valve 公开规范，只有 SDL 与内核驱动两处独立实现 |
| D-A4 | 裸 HID 路径选 **hid4java 0.8.0**（MIT，Java 8，feature report，单 jar 32/64 位原生库） | 对比 purejavahidapi（停更）/usb4java（Windows 要换驱动）/SDL3-Java（不存在） |
| D-A5 | GUI 导航走"直接调 `GuiScreen` 方法 + 自绘光标"，不伪造 OS/LWJGL 鼠标事件 | LWJGL2 事件队列由 native 填充不可干净注入；且这样绕开 Wayland/gamescope 绝对指针问题 |
| D-A6 | 补丁点：`GuiScreen.handleInput()` / `Minecraft.runTick()` / `KeyBinding.setKeyBindState` / `MovementInputFromOptions` | Forge javadoc + 1.7.10 patch 已取证；`handleInputClick` 不存在于任何版本 |

## OPEN（待用户裁定）

| ID | 问题 | 我的推荐 |
|---|---|---|
| D1 | 头号目标用户/场景是谁：GTNH 客厅+Xbox 手柄、还是自己的 SC26 on PC、还是 Deck 游戏模式？ |  |
| D2 | Steam 共存结果出来后如何取舍（若 FAIL：是否放弃"Deck 游戏模式"场景） |  |
| D3 | 首发版本范围：只做 Forge 1.7.10，还是同代码基兼容 1.7.10/1.8.9/1.12.2？ |  |
| D4 | 对外主打卖点：通用 gamepad mod（受众大、撞车 1.12+ 生态）还是 SC26 原生体验（差异化、受众小）？ |  |
| D5 | 运行时基线：JDK 8 / LWJGL2 为最低要求，还是允许要求 lwjgl3ify（Java 21）以用 SDL3 后端？ |  |
| D6 | 平台承诺范围：Win + Linux，macOS 是否明确不支持？ |  |
| D7 | MVP 验收标准（可机验的清单）到底是什么？ |  |
| D8 | 是否做分屏/多手柄（Puck 支持 4 手柄槽，Joypad Mod 有先例）？ |  |
| D9 | 许可证与分发（Modrinth 首发？是否允许 CurseForge？） |  |
| D10 | 时间预算与"可放弃点"：哪些部分做到 60% 就停？ |  |

## BLOCKED（等实验）

| ID | 依赖 |
|---|---|
| B1 | backend 优先级与 JInputBackend 去留 ← **E3** |
| B2 | ConflictGuard 是"必要功能"还是"永不触发" ← **E1** |
| B3 | 触控板/IMU/触觉这套差异化能力是否可用 ← **E1 + E2** |
| B4 | T4（Steamworks glyph）是否立项 ← 附带确认项（非 Steam appid 初始化） |
