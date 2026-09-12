# 风险登记册

| ID | 风险 | 严重度 | 可能性 | 缓解 | 状态 |
|---|---|---|---|---|---|
| R1 | **Steam 独占设备** → 差异化能力（触控板原始坐标/IMU/触觉）与"Deck 游戏模式 + Steam 浮层"互斥，目标场景被堵死 | 高 | 中 | E1 实测；准备 SidecarBackend 逃生舱；必要时把产品定位降为"通用 gamepad mod + 无 Steam 增强模式" | **未决，E1 裁决** |
| R2 | **协议是逆向的**：0x42 布局 / feature report 语义来自 SDL 与社区逆向，非 Valve 规范；固件更新可静默改变行为（已有先例：`ValveSoftware/steam-for-linux#13251` —— 固件更新后 SC26 在游戏里失效） | 高 | 高 | 以 SDL 上游为唯一事实源并跟随；协议层做成单文件 `TritonProtocol`，字段解码加校验与降级；DebugHud 暴露原始报告便于自诊；CI 加"report 长度/ID 断言" | 常态管理 |
| R3 | Lizard Mode 8 秒看门狗 / 心跳线程失稳 → 游戏中突然变回鼠标，输入"消失" | 中 | 中 | 3s 心跳（对齐 SDL）+ 读循环 5s 无数据即重发 lizard-off + 明确的用户可见状态指示 | 设计已含 |
| R4 | **jInput 看不到 XInput-only 设备**（Steam Input 虚拟手柄、Xbox 手柄本体都可能枚举为空） → 零依赖 MVP 假设落空 | 中-高 | 中 | E3 裁决；失败则 XInputBackend(JNA) 由"可选"升为"必做"，代价 +1 周与三平台打包 | 未决，E3 |
| R5 | 双输入冲突：SC26 同时以 lizard 键鼠/虚拟手柄 + 我们的 vendor backend 进入 MC | 中 | 高（若 R1 判共存） | `ConflictGuard`；默认只信任一个来源；提供"来源"调试视图 | 设计已含 |
| R6 | hid4java 携带的 JNA 5.x 与 GTNH 大包内其他 mod 的 JNA 冲突 / 类加载器问题 | 中 | 中 | 评估 shade + relocate；在 GTNH 环境实测共存 | 待测 |
| R7 | Java 8 与现代化基线的分裂：GTNH 主线已跑 LWJGL3 + Java 21（lwjgl3ify），而 vanilla 1.7.10 Forge 是 Java 8 | 中 | 高 | 决策 D5：以 Java 8 为最低基线编译（Java 21 向后兼容运行），避免分裂两条码 | 未决 |
| R8 | 非 Steam appid 下 Steamworks 初始化不被官方支持 → glyph / action set 自动切换这条价值拿不到 | 中 | 中 | 降级为自绘按键提示（不依赖 Steamworks）；T4 列为可选 | 未决，附带项 |
| R9 | 触觉/LED 在 SC26 上的 Steamworks 路径无官方确认（文档仍写仅 VSC 支持） | 低-中 | 中 | 走裸 HID 输出报告（SDL 已证）；LED 直接放弃 | 已缓解 |
| R10 | 模拟量移动在联机可能触发反作弊 → 服务器/ UHC 场景不可用 | 中 | 中 | 抄 Controllable 先例：服务端可配置自动关 B 类注入，仅留 A 类按键 | 设计已含 |
| R11 | 需求侧单一：1.7.10 实际活跃用户几乎只有 GTNH 一圈（其他列举的包属 1.5/1.8 世代） | 中 | 高 | 决策 D4：是否把通用 gamepad mod 作为对外主打（受众从"SC26 玩家"扩到"所有 1.7.10 手柄玩家"） | 未决 |
| R12 | macOS 完全未取证（hid4java 支持 macOS，但 Triton 在 mac 上的枚举/权限未验证） | 低 | 中 | 首发只承诺 Windows + Linux，macOS 标注"未支持/未验证" | 决策 D6 |
| R13 | 老工具链的持续可用性（FG 上游已坏，靠 GTNH fork；老 maven 资源/ assets 下载） | 低 | 中 | 锁死 Gradle 4.4.1 + GTNH FG fork + 首次构建后固化缓存；必要时提供 fat 构建说明 | 已缓解 |
| R14 | Wayland/XWayland：1.7.10 的 LWJGL2 无 Wayland 后端；lwjgl3ify 自身仍有鼠标 warp bug（#215/#341） | 低 | 中 | 我们的 GUI 虚拟指针在 Java 层实现，不依赖 OS 绝对指针注入（相对优势，写进文档） | 已缓解 |

## 已排除的伪风险

- "Java 里读不了 vendor/feature report" → hid4java 0.8.0 原生支持，单 jar 双位数打包（E2 待实机确认，但文档层面已闭环）。
- "1.7.10 没有 Mixin" → UniMixins 官方支持 1.7.10。
- "GUI 导航需要伪造 OS 鼠标事件" → 不需要，直接调 `GuiScreen` 方法。
