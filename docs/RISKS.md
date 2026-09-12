# 风险登记册

状态更新于 2026-09-13（grill-me 决议后）。

| ID | 风险 | 严重度 | 可能性 | 缓解 | 状态 |
|---|---|---|---|---|---|
| R1 | **Steam 独占设备** → 差异化能力（触控板原始坐标/IMU/触觉）与"Deck 游戏模式 + Steam 浮层"互斥 | 高 | 中 | **D1 已降级**：Deck 游戏模式列为 Non-Goal（N8），一期目标场景一律"Steam 未运行"；E1 仍要做（若共存成立则把它升格回 goals），但**不阻塞 E2 开工**；SidecarBackend 作为逃生舱保留 | 降级，待 E1 |
| R2 | **协议是逆向的**：0x42 布局 / feature report 语义来自 SDL 与社区逆向，非 Valve 规范；固件更新可静默改变行为（已有先例：`ValveSoftware/steam-for-linux#13251` —— 固件更新后 SC26 在游戏里失效） | 高 | 高 | 以 SDL 上游为唯一事实源并跟随；协议层做成单文件 `TritonProtocol`；E2 录制真实帧 → **快照单测**（报告长度/ID 漂移即 CI 失败，见 ARCHITECTURE §5.1）；DebugHud 暴露原始报告便于自诊 | 常态管理 |
| R3 | Lizard Mode 8 秒看门狗 / 心跳线程失稳 → 游戏中突然变回鼠标，输入"消失" | 中 | 中 | 3s 心跳（对齐 SDL）+ 读循环 5s 无数据即重发 lizard-off + 用户可见状态指示 | 设计已含 |
| R4 | **jInput 看不到 XInput-only 设备**（Steam Input 虚拟手柄、Xbox 手柄本体都可能枚举为空） | 中-高 | 中 | E3 裁决；**已不致命**：Xbox 手柄改走 FFM 直调 `xinput1_4.dll`，不把宝押在 JInput 上 | 待 E3 |
| R5 | 双输入冲突：SC26 同时以 lizard 键鼠/虚拟手柄 + 我们的 vendor backend 进入 MC | 中 | 高（若 R1 判共存） | `ConflictGuard`（D1 后为防御性实现 + 可关闭）；默认只信任一个来源；DebugHud 显示来源 | 设计已含 |
| R6 | hid4java 携带的 JNA 5.x 与 GTNH 大包内其他 mod 的 JNA 冲突 / 类加载器问题 | 中 | 中 | **主路径已消除**：Panama FFM 零第三方库、零原生二进制分发。仅 Java 8 回退基线需要实测共存（E2 附带项） | 已绕过（降级） |
| R7 | 基线分裂：vanilla 1.7.10 = Java 8 + LWJGL2，GTNH = Java 25 + LWJGL3 | 中 | 高 | **D5 = (C) 双基线 + MR-JAR**（一个产物）；协议层与 backend 传输层严格解耦，共享约 80% 代码 | 已决，形态待 E4 |
| R15 | **Panama FFM 只在 JDK 22+ 定稿**（21 为 preview、17 无）→ "现代化 1.7.10"若停在 17 就用不到主路径 | 中 | 高（确定性约束） | MR-JAR 的 `versions/22/` 天然对应：JDK 8–21 自动落 hid4java 回退，22+ 用 FFM；启动日志打印实际选中的 backend | 设计已含，待 E4 |
| R8 | 非 Steam appid 下 Steamworks 初始化不被官方支持 → glyph / action set 自动切换这条价值拿不到 | 中 | 中 | **N7 已决**：一期用自绘按键提示，不依赖 Steamworks；T4 列为可选 | 已降级 |
| R9 | 触觉/LED 在 SC26 上的 Steamworks 路径无官方确认（文档仍写仅 VSC 支持） | 低-中 | 中 | 走裸 HID 输出报告（SDL 已证）；LED 直接放弃 | 已缓解 |
| R10 | 模拟量移动在联机可能触发反作弊 → 服务器/UHC 场景不可用 | 中 | 中 | 抄 Controllable 先例：服务端可配置自动关 B 类注入，仅留 A 类按键 | 设计已含 |
| R11 | 需求侧单一：1.7.10 实际活跃用户几乎只有 GTNH 一圈（其他列举的包属 1.5/1.8 世代） | 中 | 高 | **D1 已定**：发布意图面向全体 1.7.10 手柄玩家（Xbox 手柄用户占多数，SC26 是差异化而非主体）；GTNH 列为必测环境 | 已缓解 |
| R12 | macOS 完全未取证 | 低 | 中 | **N2 已决：不支持/未验证**，README 明写 | 已关闭 |
| R13 | 老工具链的持续可用性（FG 上游已坏，靠 GTNH fork；老 maven 资源/assets 下载） | 低 | 中 | 锁死 Gradle 4.4.1 + GTNH FG fork + 首次构建后固化缓存；**D7 选择不在 CI 里真起 MC**，正面绕开这个坑 | 已缓解 |
| R14 | Wayland/XWayland：1.7.10 的 LWJGL2 无 Wayland 后端；lwjgl3ify 自身仍有鼠标 warp bug（#215/#341） | 低 | 中 | GUI 虚拟指针在 Java 层实现，不依赖 OS 绝对指针注入（相对优势，已写进 README） | 已缓解 |
| R16 | ~~MR-JAR 语义不被 1.7.10 的 mod 类加载器透传~~ | 中 | — | **已发生（被证实）**：lwjgl3ify 主动忽略 `META-INF/versions/*`，RFB `LaunchClassLoader` 无版本选择，GTNH #10447 有报错先例 → 方案改为**嵌套 jar + 私有 loader**（E4），退路为纯反射 FFM | 已改设计 |
| R17 | **两套构建工具链并存**（现代化 RFG/Gradle 9.3.1/JDK 25 与 vanilla FG1.2.11/Gradle 4.4.1/JDK 8），依赖与发布脚本双养 | 中 | 高 | E5 先测"RFG 产物能否在 vanilla Forge + Java 8 加载"；能则归一（Jabel 本就输出 Java 8 字节码） | 待 E5 |
| R18 | **lwjgl3ify 的 ASM 重写**会把 `org/lwjgl/` 引用改成 `org/lwjglx/`，真 LWJGL3（GLFW）需 `@Lwjgl3Aware` / manifest 标记 | 中 | 高（在 GTNH 环境下） | 不编译期直连 LWJGL3：要么反射用字符串类名（避开改写），要么走 FFM完整绕开 LWJGL；JInputBackend 两侧分别实测 | 设计已约 |
| R19 | 从 GTNH 抄代码时的**许可证传染**：NewHorizonsCoreMod 是 GPL-3.0，lwjgl3ify/RFB/JVM Downgrader 是 LGPL | 中 | 中 | 只参考 **MIT/Apache** 项目（ExampleMod 模板 MIT、Controllable MIT、Jabel Apache）；LGPL 依赖只作外部引用不打包 | 严格规避 |

## 已排除的伪风险

- "Java 里读不了 vendor/feature report" → 两条路都通：Panama FFM 直调 `hid.dll`/`hidraw`（Java 22+），或 hid4java 0.8.0（Java 8，feature report 原生支持，单 jar 双位数打包）。E2 待实机确认，文档层面已闭环。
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
