# Triton (Steam Controller 2026) 裸 HID 协议要点

> **唯一事实源规则**：本文件所有字节级细节来自 SDL3 上游实现与社区逆向文档，**不是** Valve 公开规范。
> 实现前必须重新比对 SDL 上游源码；本文件若与 SDL 冲突，以 SDL 为准并更新本文件。
>
> - SDL 驱动：`src/joystick/hidapi/SDL_hidapi_steam_triton.c`
>   https://github.com/libsdl-org/SDL/blob/main/src/joystick/hidapi/SDL_hidapi_steam_triton.c
> - 结构体：`src/joystick/hidapi/steam/controller_structs.h`
> - Linux 内核驱动（Linux 7.3 已合并）：`drivers/hid/hid-steam.c`
>   https://lore-kernel.gnuweeb.org/linux-input/20260807013334.2109386-3-vi@endrift.com/
> - 社区逆向：https://github.com/pattontim/sc2-research （`docs/HID_REPORT_FORMAT.md`、`CONTROLLER_CAPABILITIES.md`、`SDL3_REFERENCE.md`）

## 1. USB 标识

| 形态 | VID:PID | 拓扑 |
|---|---|---|
| 有线 | `28DE:1302` | **单一统一 HID 接口**，vendor usage page `0xFF00` |
| Puck 无线 dongle | `28DE:1304` | 7 接口：2×CDC ACM + **4×HID 手柄槽**（最多 4 个手柄）+ 1×HID 状态 |

**实测（2026-09-13，Windows）**：`1304` 在 Windows 上暴露 **5 个 HID 集合**：`mi_02..mi_05` = 四个槽位
（`col03`），`mi_06` = dongle 状态接口。**只有插了手柄的那个槽位能收到 `0x42`**；空槽与状态接口
打开成功但 `HidD_SetFeature` 返回 **gle=31（ERROR_GEN_FAILURE）**。
→ 判断“哪一槽有手柄”只能靠**试探**（打开→发 lizard-off→数 `0x42`），枚举信息不够；
`gle=31` 是“空槽”的可用指纹。
| BLE | `28DE:1303` | 单 HID 接口 |
| Nereid（未来 Steam Machine 内置接收器） | `28DE:1305` | 未发售，纯推断 |
| 固件 bootloader | `28DE:1005` | — |

## 2. 默认状态：Lizard Mode（必须先处理）

- 出厂默认固件处于 **Lizard Mode**：只发 **boot 鼠标报告 `0x40` / boot 键盘报告 `0x41`**，即设备表现为一套桌面键鼠。
- 关闭方式：发送 **64 字节 feature report（Report ID = `0x01`）**，内含 `type = 0x87`、`SETTING_LIZARD_MODE = OFF`。
- **固件看门狗约 8 秒**会自动重新开启 Lizard Mode；SDL 的做法是**每 3 秒重发一次**。我们的 mod 必须实现同样的心跳线程。
- **IMU 默认关闭**，需 `SETTING_IMU_MODE` 单独开启。
- Report 速率：SDL 注释 ~248 Hz，sc2-research 实测 ~266 Hz；另有第三方声称 ~60 Hz —— **矛盾未裁决，需实机测量**。

## 3. Input Report `0x42` — 主输入帧（**实测 54 字节 = 1 字节 id + 53 字节 payload**）

> 2026-09-13 E2 实测修正：Windows + Puck 链路上到的是 **`TritonMTUFull_t`（带四元数）**，
> 不是社区文档默认的 45 字节 NoQuat 变体。三种 MTU 变体共用前 29 字节 payload，只在尾部差：
> NoQuat = 45、NoQuat32TS = 47、**Full = 53**（含 id 共 54）。

绝对字节偏移（**含首字节 report id**；已与实测 hex 逐字段核对）：

| 偏移 | 字段 | 类型 | 备注 |
|---|---|---|---|
| 0 | report id | u8 | `0x42`（BLE 变体 `0x45`；带触控板时间戳的变体 `0x47`） |
| 1 | seq_num | u8 | 逐帧 +1 —— 成帧是否干净就看它 |
| 2..5 | buttons | u32 LE | 位定义见下 |
| 6..7 / 8..9 | 左 / 右扳机 | s16 | **0 = 完全松开**（非居中，已实测） |
| 10..17 | 左X 左Y 右X 右Y | s16 ×4 | SDL 对 Y 取负；实测静置 ≈0.014/0.017（有轻微偏置，需死区） |
| 18..19 / 20..21 | 左触控板 X / Y | s16 | 归一化：`x/65536+0.5`、`y=-y/65536+0.5` |
| 22..23 | 左触控板压力 | u16 | `p/32768`；实测可读到 0.89 |
| 24..29 | 右触控板 X / Y / 压力 | 同上 | |
| 30..33 | IMU timestamp | u32 | 单位 µs（`0x47` 变体改为 u16 且单位 32µs，并把触控板时间戳插在 18..19 之前，后面整体 +2） |
| 34..39 | accel X/Y/Z | s16 ×3 | `(raw/32768) × 2 g`；实测静置合矢量 ≈1.0 g ✓ |
| 40..45 | gyro X/Y/Z | s16 ×3 | `(raw/32768) × 2000 °/s` |
| 46..53 | **融合四元数 W/X/Y/Z** | s16 ×4 | 只有 Full MTU 有；实测 W=0x7FFF 饱和，**标度未确认**（见待查项） |

按钮位（实测已看到触控触碰、压力、握持三类位活跃）：

- `0x1/0x2/0x4/0x8` = A/B/X/Y ・ `0x10` = QAM ・ `0x20` = R3 ・ `0x40` = View ・ `0x4000` = Menu
  - **实测补充**：`0x40` 是**右上**角小键、`0x4000` 是**左上**角小键，与 Valve/SDL 的标签
    相反（Steam Deck 是 View 左、Menu 右）。代码用 `BTN_RIGHT_SMALL` / `BTN_LEFT_SMALL`
    这组按位置命名的别名，不要直接拿 `BTN_VIEW`/`BTN_MENU` 去推断物理位置。
- `0x80` = R4 ・ `0x100` = R5 ・ `0x200` = R 肩键 ・ `0x400/0x800/0x1000/0x2000` = 十字键 下/右/左/上
- `0x8000` = L3 ・ `0x10000` = Steam ・ `0x20000` = L4 ・ `0x40000` = L5 ・ `0x80000` = L 肩键
- 电容/点击：`0x100000` 右摇杆触摸 ・ `0x200000` 右触控板触碰 ・ `0x400000` 右触控板点击 ・
  `0x800000` 右扳机点击 ・ `0x1000000` 左摇杆触摸 ・ `0x2000000` 左触控板触碰 ・
  `0x4000000` 左触控板点击 ・ `0x8000000` 左扳机点击 ・
  **`0x10000000` 右握持（实测见过） ・ `0x20000000` 左握持（实测见过）**

其他输入报告：`0x43` 电池（实测 `chargeState=1`=discharging、`level=49%`）、`0x45`/`0x47` 状态变体、
`0x79`/`0x46` 无线事件。**另实测到 `0x7B`，不在 SDL 的 `ETritonReportIDTypes` 里** → 待查（见
`findings-E2.md` §三.3）。

真正的**传感器原始触点图**只在 feature report `GET_TRACKPAD_RAW_DATA`（`0xAC`）里，公开资料无用户层
使用案例 → 不要按"像素级触控"设计，`0x42` 给的是归一化后的单点坐标。

### 3.1 成帧（Puck 链路特有，mod 必须处理）

- 实测到一次 `len=108` = **2×54** → **dongle 会把两帧并进一个 HID report**（省 USB 中断）。
  拆包规则：长度是 54 的整数倍且 >54 时按 54 切。
- 帧率实测 **≈265 Hz**（265.2 / 269.3 / 264.8 三轮独立运行）→ **裁决社区里"60Hz"的说法不成立**。
- Windows 上 Report ID 首字节：**绝大多数帧自带**（present=5261 / stripped=42）。那 42 次是否
  为探针启发式误补，用新加的 `seq framing` 统计（`+1 / dup / jump`）在下一轮分辨。

## 4. Output Reports `0x80`–`0x85` — 触觉/LED

- 支持 rumble、pulse、LFO tone、log sweep、scripted haptics。
- 控制器内有 **4 颗 LRA 马达**（逆向确认驱动器 ID：`0`/`1` = 左右握把，`3`/`4` = 左右触控板）。
- SDL 的 rumble 实现需要**每 40ms 重发**输出报告 —— 触觉是"持续订阅"模型，不是一次性触发，架构上要有专门的 haptics tick。
- RGBW LED：固件含校准串，`SetJoystickLED` 在 SDL 侧明确不支持；`ISteamInput::SetLEDColor` 对 SC26 是否生效未确认 → **不要依赖 LED**。

## 5. Steam 的占有关系（项目最大风险，必须实测）

| 环境 | Steam 运行 | 结果 |
|---|---|---|
| Windows | 是 | Steam 独占接管，注入 **Steam Input 虚拟 Xbox 手柄**（设备路径 `HID#VID_045E&PID_028E&IG_00`）；SC26 原生**既不枚举为 XInput 也不枚举为 DirectInput** |
| Windows | 否 | 只有 Lizard 键鼠（除非第三方关之）；参考 `ddeverill/SteamlessController`（README 第一行需求即 "Steam closed"） |
| Linux | 是 | `hid-steam` 内核驱动把触控板暴露为 `ABS_HAT0/1`，IMU 为独立 input 设备；`hidraw` 可直接读（SteamOS/Bazzite 出厂 udev 把 `/dev/hidraw*` 设为 0666）。`benashby/steam-puck-bridge` 是**主动检测到 steam 进程就让出**（策略而非内核限制）→ **共存性未证实，见 E1** |

> SDL 触控板 PR 作者的实测原话：**"It works fine when steam isn't running."** —— 即"无 Steam"是当前唯一被验证过的基线。

## 6. 平台读取差异（**已实测修正，2026-09-13**）

原先这一节写的是"Windows 的 `ReadFile` 不带 Report ID 首字节"。
**实测证伪**：本设备在 Windows 上 `present-in-stream=4264 / stripped-by-OS=0`（三轮一致）——
id 首字节**带着**。社区那条"经验"的适用条件是"该 top-level collection 只有一个 input report id"，
而 Triton 的 vendor 集合有多个（`0x42/0x43/0x44/0x45/0x47/0x79/0x7B`），所以不满足。

真正的平台差异是**另一件事：补齐**。

| | Windows | Linux (`/dev/hidraw`) | 实测依据 |
|---|---|---|---|
| input report 首字节 | **带 Report ID** | 带 Report ID | Win: `stripped=0`；Linux 侧 hidraw 语义 |
| 短报告的长度 | **补齐到 `InputReportByteLength`**（本设备 = `0x42` 的 54），尾部全 0 | 报告的**真实长度**（短报告就是短的） | 同一 `0x7B` 我们读到 54 B，第三方基线读到 13 B |
| `HidD_SetFeature` / `HIDIOCSFEATURE` 缓冲区 | 首字节 = Report ID，长度含该字节 | 同左 | 实测 `HidD_SetFeature` 64 B 成功 |
| 输出报告缓冲区 | 按 `OutputReportByteLength`(**64**) 发；我们只递 10 B，`WriteFile` 回报 `64` | 真实长度 | `--rumble` 的 `rc=64` |

由此得出两条 **backend 硬约束**：

1. **不准用长度判断报告类型**。只能 `id → 该 id 的最小必需长度`，按 id 语义解析、**忽略尾部**。
   否则 Linux 上能跑、Windows 上一堆幻影帧（或反之）。
2. **不准臆造/回填 Report ID**。看到不认识的首字节就当作未知报告丢弃。
   我们在这儿真踩过：把上次的 `0x42` 补到前面并右移一字节，造出一批 `seq` 恒为 123、
   gyro 上千 dps 的假帧；`stripped-by-OS` 与 `seq jump` 恰为 **2:1** 才把它揪出来
   （`findings-E2.md` §三.2）。唯一该回填的场景是平台**确实**剥 id（本设备不是）。

- 早期推论"`0x42` 一定是 45 字节 NoQuat"也被实测推翻：线上是 **`TritonMTUFull_t`，54 字节含 id**。
  上游 SDL 用 `r >= 1 + sizeof(TritonMTUNoQuat_t)` 作**最小长度门槛**、把尾部四元数丢掉 —— 它比 us 落后。
- 另有一条**尚未定因**：Windows 既然会补齐到 54，为何仍出现过一次 `len=108`（正好两帧）？
  拆帧逻辑对两种解释都无害，先保留，注释里标明原因未定。
- hidapi 历史坑备查：#328（Windows **无编号**设备 feature report 少 1 字节，#334 修复）、
  signal11#348（Win8-10 "Incorrect function"）、#750。本设备用**编号** feature report（id `0x01`/64 B），
  天然避开 #328。

## 7. Steamworks `ISteamInput`

- 有：`GetAnalogActionData`（鼠标类 action 返回像素 delta）、`GetDigitalActionData`、`Get*ActionOrigins`、`GetGlyph{PNG,SVG}ForActionOrigin` / `GetStringForActionOrigin`、`GetMotionData`（原始 IMU：±2g、±2000°/s、四元数）、`TriggerVibration` / `TriggerVibrationExtended` / `TriggerSimpleHapticEvent`、`SetLEDColor`、`GetInputTypeForHandle` → `k_ESteamInputType_SteamController2026`。
- **没有：触控板原始坐标**。API 只给 action 化后的值。
- 纠错：`GetInputValueForOrigin`、`PlayHapticActionData` **在 SDK 1.64 头文件与官方文档中均不存在**（`TriggerHapticPulse` 等以 `Legacy_` 前缀存在）。
  证据：https://github.com/ValveSoftware/Proton/blob/25880e88/lsteamclient/steamworks_sdk_164/isteaminput.h
- `TriggerSimpleHapticEvent` / `SetLEDColor` 的文档仍写"仅 VSC（2015）支持"，对 SC26 是否生效**无官方确认**。
- **非 Steam 应用（以快捷方式加入 Steam 的 MC，appid 0）能否初始化 Steamworks 拿 glyph/触觉，官方不背书**；只有 `-forcecontrollerappid` / `steam://forceinputappid` 这类调试用途 → 列为实验项。

## 8. 硬件构成（规格背景）

双触控板（Steam Deck 同款风格、内倾约 15°、压力感应，专用触控板 IC "Olympus"）+ 实体四向十字键 + 2× TMR 磁摇杆（带电容触摸）+ 2× 霍尔扳机 + 2× 肩键 + 4× 背键 + 2× 电容握持传感器 + 6 轴 IMU（ST LSM6DSV16X，片上四元数融合）+ 4× LRA + RGB LED，**无屏幕**。可拆卸锂电池 8.39Wh，约 35 小时。
2025-11-12 随 Steam Machine / Steam Frame 公布；**2026-05-04 发售，$99**（首发 2 小时售罄，预约排至 2027）；Steam Machine / Frame 因元器件与内存涨价推迟，截至 2026-09 仍无日期。
