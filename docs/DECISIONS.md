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
| D-A6 | 补丁点：`GuiScreen.handleInput()` / `Minecraft.runTick()` / `KeyBinding.setKeyBindState` / `MovementInputFromOptions` | Forge javadoc + 1.7.10 patch 已取证；`handleInputClick` 不存在于任何版本 |

## 已决（grill-me 2026-09-13）

### D1 目标场景 = (a) PC + SC26 无 Steam 为构建目标，(c) 面向 1.7.10 社区为发布意图
- **(b) Steam Deck 游戏模式列为 Non-Goal**，直到 E1 有结论。
- E1 无论如何要做（它可能是真金矿），但**不阻塞 E2 开工**。
- 影响：`ConflictGuard` 降为"防御性实现 + 可关闭"，MVP 的验证环境全部是"Steam 未运行"。

### D3 版本范围 = 仅 MC 1.7.10 / Forge
- 否：加 1.8.9（有 LambdaControls 谱系）、加 1.12.2（**正是 Controllable 起点**）——那些版本不空洞，且跨版本会验证成本 ×3，而最难的设备层**一行都不用重抄**。

### D5 运行时基线 = (C) 双基线
- 支持矩阵：**vanilla 1.7.10 + Forge + JDK 8**（走 hid4java backend）∥ **现代化 1.7.10（GTNH / lwjgl3ify，JDK 17→25）**（走 Panama FFM backend，主路径）。
- **交付形态优先 Multi-Release JAR**（`META-INF/versions/22/` + 根目录 `--release 8` 基类，运行时反射选择）；退路才是两个独立下载。
- 选 Panama 的**真正收益**：零第三方库、零原生二进制分发 → **消灭 R6（JNA 与 GTNH 包内其他 JNA 用户冲突）** 与 32/64 位打包问题。
  - Windows：FFM → `setupapi.dll` + `hid.dll`(`HidD_GetFeature/SetFeature`) + `kernel32`(CreateFile/ReadFile)
  - Linux：FFM → `libc` + `/dev/hidraw*` + `HIDIOCSFEATURE` ioctl
  - 参考实现：purejavahidapi 的 Windows 后端是同一套调用的 JNA 版本
- 否：只留 Panama（会砍掉 vanilla 用户，与 D1 的发布意图冲突）、只留 hid4java（保留 R6）。
- 待验：E4（MR-JAR 在两套 mod 类加载器下是否被正确透传）。

### D7 MVP 验收 = (甲) 两层
- **逻辑层全自动**：`FakeBackend` 注入脚本化 `ControllerState` 序列 + JUnit，**不启动 MC**。断言至少含：死区内输出严格 0；模拟量→`MovementInput.moveForward/moveStrafe` 是连续 float 而非 ±1/0；虚拟光标坐标→`slotUnderMouse` 正确；设备拔出→`KeyBinding.unPressAllKeys()` 被调用且无卡键。
- **集成层人工清单**：6 项勾验（见 `ARCHITECTURE.md` §6），双基线各一次。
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
- **E1/E2/E3 有结论后才去 GTNH #23030 回帖**（提前回帖 = 公开承诺 + roadmap 被别人排期）。
- README 明确写"个人项目，无维护承诺；协议逆向自 SDL，Valve 固件更新可能随时破坏"。

### D10 承诺范围 = **只承诺做到 T1**
- T1（MVP）完成后重评；T2（触觉/IMU/径向菜单）、T3（通用 backend 打磨）各为独立可停点。
- 理由：一次承诺到 T4 的项目，通常死在 R2（上游固件漂移）上。

## BLOCKED（等实验）

| ID | 依赖 |
|---|---|
| B1 | JInputBackend 去留（零依赖兜底是否真的能用）← **E3** |
| B2 | ConflictGuard 是"必要功能"还是"永不触发" ← **E1** |
| B3 | 触控板原始坐标 / IMU / 触觉这套差异化能力是否可用 ← **E1 + E2** |
| B4 | T4（Steamworks glyph）是否立项 ← 附带确认项（非 Steam appid 初始化） |
| B5 | MR-JAR 交付形态能否成立（否则退回双产物） ← **E4** |
