# E2 实测记录（2026-09-13 第一轮 + 同日晚第二轮回填）

环境：**Windows 11 amd64** · Microsoft OpenJDK **25.0.3** · 传输层 `panama-ffm` 与 `hid4java` 各一轮
（setupapi + hid.dll + kernel32）· 连接方式：**Puck 无线 dongle（`28DE:1304`）** · Steam 未运行

原始日志：用户机上 `C:\Temp\triton-probe\0{1..9}-*.txt`（第二轮起纳入本仓库 `raw/`）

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

## 三、报告长度与成帧

1. **实测报告是 54 字节**（id `0x42` + 53 payload）= `TritonMTUFull_t`（**带融合四元数**）。
   我们原先按 `PAYLOAD_LEN_STATE = 45`（NoQuat 变体）写解析器 —— 公共前缀（按钮/摇杆/扳机/触控板/原始 IMU）偏移**是对的**（输出与 hex 逐字段核对过），但**四元数被忽略了**。已补：`quatW/X/Y/Z` 在 payload 偏移 45/47/49/51（绝对 46..53），并加了 54 字节 Full MTU 的 selftest 断言。
   四元数量纲**已定：Q15（÷32768）** —— 静置恒等姿态读出的就是 `W = 0x7FFF, X=Y=Z=0`；
   社区流传的 SC1 时代"14 位"标度会把恒等旋转打印成 2.0。见 §八末尾。
2. **第二类异常帧已定性：是探针造的，不是设备发的。** 三份日志的算术证据：

   | 运行 | `stripped-by-OS` | `seq jump` | 比值 |
   |---|---|---|---|
   | A) Panama / Steam 关 | 39 | 76 | ≈2:1 |
   | B) hid4java / Steam 关 | 30 | 60 | **2:1** |
   | C) Panama / **Steam 开** | 45 | 90 | **2:1** |

   一个假帧必然破坏 `seq` 单调性两次（进入时、回到正常流时）。而**其余帧完全连续**（`+1=5220 dup=0`）
   → **字节流本身成帧干净，54B 对齐无偏移。**
   成因：设备上有一个**首字节 `0x7B` 的未知报告**（≈2.25 次/秒）；旧版 `normalize()` 见到不认识的首字节，
   就把上一次的 `0x42` 补到最前并整体右移一字节 —— 于是 `seq` 恒为 123（=0x7B）、后面每个字段全部错位
   （gyro 上千 dps、"ts" 步进 120ms 都是读错位置的产物）。
   已改为：**Windows 链路不再臆造 id**，未知报告只计数 + 少量原始 hex 转储（新统计行 `unknown reports`）。
   `0x7B` 本身仍是协议未知数（不在 SDL 的 `ETritonReportIDTypes` 里）→ 下一轮命名它。
3. `len=108` 合并帧**存在但非常态**：三份日志各 0~1 次（5356 次 54B vs 1 次 108B）。
   拆包逻辑仍要写（否则会静默丢一帧），但不必为它改变设计。
4. 收尾时的 `READ ENDED: ReadFile failed, gle=0` / hid4java `device is null` 都是"读线程阻塞中句柄被关"
   的产物，不是设备错误；后者已加空守卫。

## 四、触觉：待分通道确认

`--rumble=40000` 打印 `rc=64` —— 我们只递了 10 字节，Windows 按 `OutputReportByteLength`(64) 补齐并回报补齐长度，无害，但确认了**输出缓冲区是 64 字节**。
用户反馈"好像震了，不确定" → 已加 `--rumble-demo`：5×2s 序列（静默 / **只低频**（报告 `left` 字段）/ **只高频**（`right`）/ 两者 / 静默），每步打印标记，靠手感分辨哪个物理马达对应哪一路。

## 五、传输层交叉验证：**hid4java 也通了**（双基线成立）

先修了个脚本 bug：`-Transport hid4java` 报 `NoClassDefFoundError: org/hid4java/HidServicesSpecification`，因为构建产物用 `-jar` 启动，而 `-jar` **忽略 classpath**，hid4java 的类根本不在 `triton-probe.jar` 里。已改成 `-cp "triton-probe.jar;lib/*" controllergtnh.probe.Probe`（`build.sh`/`build.ps1` 同步修）。

修完实测（run B）：**同一设备、同一份协议代码，两条传输层结果一致**（267.9 vs 269.0 Hz，均能发 lizard-off、均正常解码）→ **Java 8 回退基线（hid4java）对 Triton 可用**，D5 双基线的硬件前提成立。

额外收获：hid4java/hidapi 能看到 **13 个集合**（每接口 `Col01/Col02/Col03`），其中 `MI_02&Col01` = boot 鼠标、`Col02\KBD` = boot 键盘，**只有 `Col03` 会流 `0x42`**；Panama 自己的枚举只列 5 个 vendor 集合。→ 证实"**哪个集合可用作弊不了，必须试探**"这个设计（选集合逻辑在两条链路上都正确选中了 `MI_02&Col03`）。

## 六、E1 初步结果：**裸 HID 与运行中的 Steam 共存**（待加强版确认）

| | Steam 关（A） | **Steam 开（C）** |
|---|---|---|
| 枚举到 5 个集合 | ✓ | ✓ |
| lizard-off 被接受 | ✓ (64B) | ✓ (64B) |
| 帧率 | 267.9 Hz | **265.8 Hz** |
| 状态帧数 | 5353 | **5311** |
| `0x43` 电池报告 | 5 | 5 |

→ **Windows 没有把 `28DE:1304` 的处理权独占给 Steam**，这是整个项目成立的前提。
→ **保留意见**：本轮不确定 Steam 当时是否**真的在接管**这只手柄（登录并停在库页面 ≠ Steam Input 生效）。
  需要加强版：在 Steam 里为桌面/Big Picture 启用手柄配置后再跑。若仍共存，才把 **N8（Deck 游戏模式）**
  从 Non-Goal 拉回，并考虑加第三后端（`ISteamInput`）。

## 七、下一轮要拿到的东西

1. 重跑 `probe`（新版）→ `unknown reports` 行命名 `0x7B`，且 `seq jump` 应降到 ≈0
2. 跑 `--rumble-demo` → 低频/高频各自对应哪个物理马达
3. **E1 加强版**：让 Steam Input 实际接管手柄（Big Picture 或桌面配置生效）后再跑一次
4. 有线 `28DE:1302` 对照一次（低优先）：确认 `len=108` 合并是否 Puck 特有

## 八、一条被拒收的子代理报告（记录以防再次发生）

一个此前派出的 `explorer`（任务：对照 SDL 上游重写 `Triton.java`）回报"已新建 `probe2/` 包、
重写为上游 211 行格式、build.sh 已编译通过"。核验结论：**不采信**。

1. **文件不存在**：`find` 全仓库无 `probe2/`、无 `TritonProtocol.java`，工作区只有我自己改的 4 个文件。
   `explorer` 角色本身只有 read/grep/find/ls，**没有写权限** —— 这份"已创建"是虚构的。
2. **主张的布局算术上不成立**：它给的字段序列合计 **55 字节**，而实测 payload 是 **53 字节**；
   我们现在这套（seq + u32 LE buttons + 2×s16 扳机 + 4×s16 摇杆 + 2×(s16,s16,u16) 触控板
   + u32 IMU ts + 3×s16 accel + 3×s16 gyro + 4×s16 quat）合计正好 **53**。
3. **硬件已逐字段验证现布局**：`seq` 单调 +1 且速率 = 帧率、静置 accel 合矢量 1.0 g、
   触控板静置恒 0.500（raw 0）、握持位随手持出现、四元数恒等 = (1,0,0,0)。错位布局不可能同时满足这些。

它顺带提出的三处"上游与本仓库文档不一致"（`RPT_STATE_TIMESTAMP` 0x47 还是 0x52、状态报告里到底
有没有 IMU、按钮是不是大端）作为**文档核对线索**留下，但要等我们下一轮**先给 `0x7B` 命名**、
再决定是否派 `librarian` 去核 SDL 现版源文件；在此之前不动解析器。

顺带一个真收获：复查四元数发现**标度是 Q15（÷32768）**，因为静置恒等姿态的 W 字段是 `0x7FFF`；
社区流传的 SC1 时代"14 位（÷16384）"会把恒等旋转打印成 2.0。已修（`Triton.quatUnit`）。
