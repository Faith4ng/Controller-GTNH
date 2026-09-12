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
| BLE | `28DE:1303` | 单 HID 接口 |
| Nereid（未来 Steam Machine 内置接收器） | `28DE:1305` | 未发售，纯推断 |
| 固件 bootloader | `28DE:1005` | — |

## 2. 默认状态：Lizard Mode（必须先处理）

- 出厂默认固件处于 **Lizard Mode**：只发 **boot 鼠标报告 `0x40` / boot 键盘报告 `0x41`**，即设备表现为一套桌面键鼠。
- 关闭方式：发送 **64 字节 feature report（Report ID = `0x01`）**，内含 `type = 0x87`、`SETTING_LIZARD_MODE = OFF`。
- **固件看门狗约 8 秒**会自动重新开启 Lizard Mode；SDL 的做法是**每 3 秒重发一次**。我们的 mod 必须实现同样的心跳线程。
- **IMU 默认关闭**，需 `SETTING_IMU_MODE` 单独开启。
- Report 速率：SDL 注释 ~248 Hz，sc2-research 实测 ~266 Hz；另有第三方声称 ~60 Hz —— **矛盾未裁决，需实机测量**。

## 3. Input Report `0x42`（54 字节）— 主输入帧

| 字段 | 类型 | 说明 |
|---|---|---|
| 按钮位图 | `u32` | 含 ABXY/肩键/背键(L4/R4/L5/R5)/十字键/摇杆按下/触控板点击/View/Menu/Steam |
| 左右扳机 | `s16` ×2 | 霍尔效应模拟扳机 |
| 左右摇杆 | `s16` ×2 组 | TMR 磁摇杆（防漂移），另带电容触摸检测 |
| **左触控板 X/Y** | `s16` ×2 | **归一化坐标，不是像素级** |
| **左触控板压力** | `u16` | 压力感应 |
| **右触控板 X/Y + 压力** | 同上 | |
| IMU 块 | — | 时间戳 + 加速度 + 角速度 + 融合四元数 |
| 其他 | — | 握持传感器 Grip Sense、触点状态位等 |

- 真正的**传感器原始图像**只在 feature report `GET_TRACKPAD_RAW_DATA`（`0xAC`）里，公开资料中无用户层使用案例 → 不要按"像素级触控"设计。
- 其他输入报告：`0x43` 电池、`0x45`/`0x47` 状态（BLE 路径相关）、`0x79`/`0x46` 无线事件。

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

## 6. 平台读取差异（写 backend 前必读）

| | Windows | Linux (`/dev/hidraw`) |
|---|---|---|
| `ReadFile` / `read()` 返回的 input report | **不带 Report ID 首字节**（集合特定句柄已隐含 ID） | **带 Report ID 首字节** |
| `HidD_SetFeature` / `HIDIOCSFEATURE` 缓冲区 | 首字节必须是 Report ID | 同左 |
| 长度语义 | 报告长度 = 描述符里的 report length（**不含** ID 字节） | 含 ID 字节 |

- 这是 hidapi 在底层抹平的差异；我们走 FFM 直调系统 API 就**必须自己在 `TritonProtocol` 里抹平**，否则会出现"Windows 上解出的字段整体错位一格"这种最难查的 bug。
- SDL 的 steam common 代码（`src/joystick/hidapi/steam/controller_common.c`）里有按 `input_report_size` 判断是否补 ID 的处理 → 抄它的分支条件，别自己发明。
- hidapi 历史坑备查：#328（Windows 无编号设备 feature report 少 1 字节，#334 修复）、signal11#348（Win8-10 "Incorrect function"）、#750。
- **E2 的必验项**：两平台各录一帧原始字节，对比偏移量。若两平台都带 ID，则上面这行表要改正——以实测为准。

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
