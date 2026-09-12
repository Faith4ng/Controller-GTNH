# E2 实测记录（2026-09-13，第一轮）

环境：**Windows 11 amd64** · Microsoft OpenJDK **25.0.3** · 传输层 `panama-ffm`
（setupapi + hid.dll + kernel32）· 连接方式：**Puck 无线 dongle（`28DE:1304`）** · Steam 未运行

原始日志：用户机上 `C:\Temp\triton-probe\0{1..6}-*.txt`（第二轮起纳入本仓库 `raw/`）

---

## 一、已证实（可行性的核心问题）

| # | 结论 | 证据 |
|---|---|---|
| 1 | **不发 Steam 就能在 Java 里拿到 Triton 的裸 HID 状态流**。`0x42` 报告持续流动，20s 内 5297 帧 | `02-e2-panama.txt` 末行 `LIZARD MODE IS OFF -- raw state reports flowing` |
| 2 | **lizard-off feature report 在 Windows 上有效**（`HidD_SetFeature` 返回 64 字节成功），且 **3s 心跳 + 8s 看门狗**这个模型成立：整轮 6 次心跳、全程无回弹 | `lizard-off = 64 bytes`、`lizard heartbeats: 6`，之后未再出现 boot 鼠标报告 |
| 3 | **实测帧率 ≈ 265 Hz**（265.2 / 269.3 / 264.8）→ 裁决调研中"60 vs 248/266 Hz"的矛盾：**~265Hz 为真**，60Hz 的说法不成立 | 三轮独立运行的 `~Hz` 输出 |
| 4 | **触控板原始坐标 + 压力 + 触碰位全部可用**（这是 mod 相对 Steam Input 的唯一硬增量）：`padR 0.285,0.668 T`、`padL 0.838,0.725 T`、`p=0.66/0.89` | 手指在触摸板上的帧 |
| 5 | **IMU 可开**：`SETTING_IMU_MODE = 0x18` 后 gyro/accel 有数据；静置时 accel ≈ (0.21, 0.00, 0.98) g（合矢量 ≈1g，量纲正确） | `03-e2-imu.txt` |
| 6 | **握持传感器（Grip Sense）位可见**：`btn=0x10000000`/`0x20000000`（右/左握把）随手持变化 | 多处按钮位 |
| 7 | **电池报告 `0x43` 正常**：`chargeState=1`(discharging) `level=49%` | 每 ~3s 一次 |
| 8 | **摇杆/扳机解码正确**：静置时左右摇杆 ≈ (0.014, 0.017)/(0.016, 0.030)（轻微偏移，死区可处理），扳机静置 = 0.00 → 证实 **扳机非居中，raw 0 = 松开** | 全部帧 |

## 二、Puck 链路的设备拓扑（新事实，文档原先没有）

`28DE:1304` 在 Windows 上暴露 **5 个 HID 集合**：

| 路径 | 含义 | 行为 |
|---|---|---|
| `mi_02&col03` | **槽位 1**（插着的那只手柄） | `STREAMS 184 state frames/700ms` ≈ **263Hz** |
| `mi_03&col03` | 槽位 2（空） | `HidD_SetFeature` 失败 **gle=31**（ERROR_GEN_FAILURE） |
| `mi_04&col03` | 槽位 3（空） | 同上 |
| `mi_05&col03` | 槽位 4（空） | 同上 |
| `mi_06` | dongle 状态接口 | 同上 |

→ **"哪个槽位有手柄"只能靠试**（打开→发 lizard-off→看有没有 `0x42`），枚举信息不够。
→ `gle=31` 是"空槽"的可用指纹。
→ 4 槽 = 未来"一个 dongle 接 4 只手"在**输入层是成立的**（分屏仍属 Non-Goal N1）。

## 三、报告长度与成帧：两处必须继续查的问题

1. **实测报告是 54 字节**（id `0x42` + 53 payload）= `TritonMTUFull_t`（**带融合四元数**）。
   我们原先按 `PAYLOAD_LEN_STATE = 45`（NoQuat 变体）写解析器 —— 公共前缀（按钮/摇杆/扳机/触控板/原始 IMU）偏移**是对的**（输出与 hex 逐字段核对过），但**四元数被忽略了**。已补：`quatW/X/Y/Z` 在 payload 偏移 45/47/49/51，并加了 54 字节 Full MTU 的 selftest 断言。
2. **观察到 `raw len=108`** —— 正好 2×54，说明 **Puck 会把两帧并进一个 HID report**（省 USB 中断）。已加拆帧（长度是 54 的整数倍时按 54 切）。
3. **存在第二类异常帧**：`seq` 恒为 123、gyro 出现 1718/−1796 dps 这类不合理值、`ts` 步进 ~120ms。同时日志里出现过一次 **`id=0x7B unknown`** —— `0x7B` **不在 SDL 上游的 `ETritonReportIDTypes` 里**（只有 0x42/43/45/46/47/79）。当前两条怀疑线：
   - 我的 `normalize()` 猜"Windows 剥掉了 Report ID 首字节"并补回 `lastId`，本轮统计 **stripped-by-OS=42**（而 present=5261）——这个启发式可能把某些帧**移错位**了，异常帧就是它造出来的；
   - 或者 Puck 链路真的会发 `0x7B` 这类新报告（→ R2 上游漂移的早期信号）。
   已加**成帧指纹**统计：长度直方图、`coalesced-splits`、`seq` 单调性（`+1 / dup / jump`）。`seq jump > 0` 就直接说明字节流没被干净成帧 —— 下一轮用它分辨到底是哪一种。
4. `READ ENDED: ReadFile failed, gle=0` 出现在每次正常收尾时（句柄被关而读线程阻塞中），是收尾顺序问题，不影响结论。

## 四、触觉：未定

`--rumble=40000` 打印 `rc=64`，但**我们只发了 10 字节的输出报告**（`HID_RUMBLE_OUTPUT_REPORT_BYTES`），Windows 的 `WriteFile` 却回报写了 64 字节 → 要么驱动按 `OutputReportByteLength` 补齐并回报补齐长度（无害），要么我把 out-param 读错了。**而且马达到底震没震只有人能判断 —— 第一轮没问。** 已列为待答。

## 五、脚本 bug（已修）

`-Transport hid4java` 报 `NoClassDefFoundError: org/hid4java/HidServicesSpecification`：构建产物用 `-jar` 启动，而 `-jar` **忽略 classpath**，hid4java 的类根本不在 `triton-probe.jar` 里。已改成 `-cp "triton-probe.jar;lib/*" controllergtnh.probe.Probe`（`build.sh`/`build.ps1` 同步修）。

## 六、下一轮要拿到的东西

1. 重跑 `probe`（新版）→ 看 `seq framing` 那行的 `jump=` 是否为 0，从而判定异常帧是我造的还是设备发的；看 `read lengths` 直方图里除了 54/108 还有没有别的长度
2. **E1**：Steam 正常运行时重跑同一命令（项目的命门）
3. 有线 `28DE:1302` 对照一次：若有线不合并帧（长度恒为 54），那 `108` 就是 Puck 特有，mod 的拆帧逻辑只需照顾一种链路
4. 人眼/手感确认：`--rumble` 时四颗 LRA 里哪几颗动了（握把？触控板？）
