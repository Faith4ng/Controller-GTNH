# 风险登记册

状态更新于 2026-09-13（grill-me 决议后）；**2026-09-15 回填实验结论**。

| ID | 风险 | 严重度 | 可能性 | 缓解 | 状态 |
|---|---|---|---|---|---|
| R1 | **Steam 独占设备** → 差异化能力（触控板原始坐标/IMU/触觉）与"Deck 游戏模式 + Steam 浮层"互斥 | 高 | 中 | 目标场景保持 Steam 未运行；E1 已证共存，该风险不再阻塞开发 | **E1 已 PASS（共存成立）**；N8 升格回 goals 仍需真 SteamOS Deck 验证 |
| R2 | **协议是逆向的**：0x42 布局 / feature report 语义来自 SDL 与社区逆向，非 Valve 规范；固件更新可静默改变行为（已有先例：`ValveSoftware/steam-for-linux#13251` —— 固件更新后 SC26 在游戏里失效） | 高 | 高 | SDL 仅作先验；`TritonProtocol` 集中协议、快照单测检查漂移，`debug.logDiagnostics` 输出 `input: presses=[...] held=0x...` 与 `triton: seq(+1/dup/jump)=...` | 常态管理 |
| R3 | Lizard Mode 8 秒看门狗 / 心跳线程失稳 → 游戏中突然变回鼠标，输入"消失" | 中 | 中 | 3s 心跳（`TritonBackend.LIZARD_REFRESH_MS`）+ 每 5 秒重试 + 诊断日志 | 设计已含 |
| R4 | **jInput 看不到 XInput-only 设备**（Steam Input 虚拟手柄、Xbox 手柄本体都可能枚举为空） | 中-高 | 中 | E3 裁决；**已不致命**：Xbox 手柄改走 FFM 直调 `xinput1_4.dll`，不把宝押在 JInput 上 | 待 E3（**未开始**，环境已就绪） |
| R5 | 双输入冲突：SC26 同时以 lizard 键鼠/虚拟手柄 + 我们的 vendor backend 进入 MC | 中 | 高（若 R1 判共存） | E1 已证共存；`ConflictGuard` 未实现，当前不再需要该组件 | 不再阻塞；防冲突组件未实现 |
| R6 | hid4java 携带的 JNA 5.x 与 GTNH 大包内其他 mod 的 JNA 冲突 / 类加载器问题 | 中 | 中 | `TransportPolicy` 隔离 hid4java，并按父加载器是否已有 JNA 决定共享或隔离 JNA | **已闭环**：E7 结论由 `TransportPolicy` 固化（`docs/DECISIONS.md` §十八） |
| R7 | 基线分裂：vanilla 1.7.10 = Java 8 + LWJGL2，GTNH = Java 25 + LWJGL3 | 中 | 高 | 一个主 jar 内嵌传输层依赖，并由私有 classloader 加载；E4 已验证 | **已定并经 E4 验证**（嵌套 jar + 私有 loader；MR-JAR 被 R16 推翻）。**Java 8 / LWJGL2 基线无验收环境**，只剩构建期保证，仅在 LWJGL2 上出问题的行为测不出 |
| R15 | **Panama FFM 只在 JDK 22+ 定稿**（21 为 preview、17 无）→ "现代化 1.7.10"若停在 17 就用不到主路径 | 中 | 高（确定性约束） | 发布版统一走已在 Windows、Linux 真机验证的 hid4java；Panama 保留为 JDK 22+ 备选，启用前须修复 Linux 路径 | **Panama Linux 路径真机已证损坏**（`docs/EXPERIMENTS.md` E4 Linux 真机结果）；发布版全部走 hid4java |
| R8 | 非 Steam appid 下 Steamworks 初始化不被官方支持 → glyph / action set 自动切换这条价值拿不到 | 中 | 中 | **N7 已决**：一期用自绘按键提示，不依赖 Steamworks；T4 列为可选 | 已降级 |
| R9 | 触觉/LED 在 SC26 上的 Steamworks 路径无官方确认（文档仍写仅 VSC 支持） | 低-中 | 中 | 走裸 HID 输出报告（SDL 已证）；LED 直接放弃 | 已缓解 |
| R10 | 模拟量移动在联机可能触发反作弊 → 服务器/UHC 场景不可用 | 中 | 中 | 当前仅纯按键注入，摇杆做数字化；B 类与模拟量移动未实现，若后续实现再计划服务端开关 | 当前不适用（模拟量移动未实现） |
| R11 | 需求侧单一：1.7.10 实际活跃用户几乎只有 GTNH 一圈（其他列举的包属 1.5/1.8 世代） | 中 | 高 | **D1 已定**：发布意图面向全体 1.7.10 手柄玩家（Xbox 手柄用户占多数，SC26 是差异化而非主体）；GTNH 列为必测环境 | 已缓解 |
| R12 | macOS 完全未取证 | 低 | 中 | **N2 已决：不支持/未验证**，README 明写 | 已关闭 |
| R13 | 老工具链的持续可用性（FG 上游已坏，靠 GTNH fork；老 maven 资源/assets 下载） | 低 | 中 | 锁死 Gradle 4.4.1 + GTNH FG fork + 首次构建后固化缓存；**D7 选择不在 CI 里真起 MC**，正面绕开这个坑 | 已缓解 |
| R14 | lwjgl3ify 的鼠标 warp 与 LWJGL2 语义不一致（上游 #215 / #341） | 中 | 高（已发生） | 全部由 `GuiNavigator` 吸收，见状态栏 | **已确证并已修**：① 指针 captured 时 warp 静默 no-op（`setCursorPosition` 开头 `if (grabbed) return;`），而捕获正是 1.7.10 隐藏箭头的传统手段 → 改用透明 native cursor；② 它把 y 原样交给左上原点的 `SDL_WarpMouseInWindow`，读路径却翻成左下原点 → 每次 warp 垂直镜像 → 按后端翻转；③ `getX/getY` 事件泵后才刷新 → 回读校验不可用。上游修好后补偿是无害的多余动作 |
| R16 | ~~MR-JAR 语义不被 1.7.10 的 mod 类加载器透传~~ | 中 | — | **已发生（被证实）**：lwjgl3ify 主动忽略 `META-INF/versions/*`，RFB `LaunchClassLoader` 无版本选择，GTNH #10447 有报错先例 → 方案改为**嵌套 jar + 私有 loader**（E4），退路为纯反射 FFM | **已解决**：改为嵌套 jar + 私有 loader，E4 已 PASS 验证 |
| R17 | **两套构建工具链并存**（现代化 RFG/Gradle 9.3.1/JDK 25 与 vanilla FG1.2.11/Gradle 4.4.1/JDK 8），依赖与发布脚本双养 | 中 | 高 | E5 先测"RFG 产物能否在 vanilla Forge + Java 8 加载"；能则归一（Jabel 本就输出 Java 8 字节码） | **E5 已 PASS**：reobf jar 在真 vanilla Forge 1.7.10 + JDK 8 加载并连续运行 8 分钟；**可只养一套工具链** |
| R18 | **lwjgl3ify 的 ASM 重写**会把 `org/lwjgl/` 引用改成 `org/lwjglx/`，真 LWJGL3（GLFW）需 `@Lwjgl3Aware` / manifest 标记 | 中 | 高（在 GTNH 环境下） | 不在编译期直连 LWJGL3；当前无 JInputBackend，计划由尚未开始的 E3 决定是否实现 | 待 E3 |
| R19 | 从 GTNH 抄代码时的**许可证传染**：NewHorizonsCoreMod 是 GPL-3.0，lwjgl3ify/RFB/JVM Downgrader 是 LGPL | 中 | 中 | 只参考 **MIT/Apache** 项目（ExampleMod 模板 MIT、Controllable MIT、Jabel Apache）；LGPL 依赖只作外部引用不打包 | 严格规避 |

## 已排除的伪风险

- "Java 里读不了 vendor/feature report" → 两条路都通：Panama FFM 直调 `hid.dll`/`hidraw`（Java 22+），或 hid4java 0.8.0（Java 8，feature report 原生支持，单 jar 双位数打包）。**E2 已多轮实测通过**（Windows + Linux 真机）。
- "1.7.10 没有 Mixin" → UniMixins 官方支持 1.7.10。
- "GUI 导航需要伪造 OS 鼠标事件" → 不需要，直接调 `GuiScreen` 方法。
- "选 Panama 才能用 SDL3" → 不成立：**SDL3 没有任何 Java 绑定**（libsdl4j 是 SDL2，且 SDL2 无 Triton 驱动）。放宽基线买到的是 FFM 的零依赖，不是 SDL。
- "FFM 可以编译期直写然后由 Jabel/JVM Downgrader 降级" → 不成立（两者都不提供 `java.lang.foreign`），所以一开始就按"零编译期引用 + 嵌套 jar"设计，而不是先写错再返工。

**R2 更新（2026-09-13，实测 + 上游定名）**：Triton 协议仍在动 —— 上游 `enum ETritonReportIDTypes`
2025-11-12 才引入，之后**已两次增补**（`0x45` BLE、`0x47` 带时间戳状态报告，后者 2026-05-28 入主干），
而我们实测到的 `0x44`/`0x7B` **上游根本没有**（其 switch 会静默丢弃）。→ 反证"以 SDL 为唯一权威"
不足以覆盖现场固件：**协议真相必须来自设备本身**（运行时按 id 探测 + 未知 id 容错），
`PROTOCOL.md` 只作先验。已把"未知 id 丢弃、不按长度判型、不臆造 id"写进 backend 硬约束。
新增第三方线索源：`CouchTurtle/sc2-research`、`safijari/openpuck`（Puck 固件复刻，`0x7B` 链路状态/RSSI）。
