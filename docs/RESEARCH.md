# 调研证据库（2026-09-12）

四路并行子调查的结论汇总。每条结论标出**已核实 / 未核实 / 矛盾**。

---

## 轨道 1：SC26 硬件与 API

| 结论 | 状态 |
|---|---|
| 官方名 "Steam Controller"（2026），代号 Triton / Puck(Proteus) / Nereid；`k_ESteamInputType_SteamController2026` | 已核实 |
| 2025-11-12 公布，2026-05-04 发售 $99，不捆绑 Steam Machine/Frame（后者延期） | 已核实 |
| **裸 HID report 0x42 直接含双触控板 X/Y + 压力 + 摇杆 + 扳机 + 按钮 + IMU** | 已核实（内核补丁逐字节 + SDL 源码） |
| 默认 Lizard Mode，需 feature report 关闭，8 秒看门狗，IMU 默认关闭 | 已核实 |
| Windows 上既不枚举 XInput 也不枚举 DirectInput；Steam 关闭时对非 Steam 程序只是键鼠 | 第三方实测，**无 Valve 官方文档确认** |
| `ISteamInput` 不暴露触控板原始坐标 | 已核实（SDK 头文件） |
| 帧率 60 vs 248/266 Hz | **矛盾未裁决** |
| SC26 上 `TriggerSimpleHapticEvent` / `SetLEDColor` 是否生效 | **未确认**（文档仍写仅 VSC） |

主源：内核 hid-steam 补丁 https://lore-kernel.gnuweeb.org/linux-input/20260807013334.2109386-3-vi@endrift.com/ ・
SDL3 PR https://github.com/libsdl-org/SDL/pull/15528 ・
sc2-research https://github.com/pattontim/sc2-research ・
SteamlessController https://github.com/ddeverill/SteamlessController ・
ISteamInput 文档 https://partner.steamgames.com/doc/api/ISteamInput ・
Verge 上手 https://www.theverge.com/games/815061/valve-steam-controller-hands-on-deck-frame-machine ・
Windows 无 XInput 实测 https://www.windowscentral.com/gaming/pc-gaming/steam-controller-does-not-work-without-third-party-apps-on-xbox-pc

## 轨道 2：MC 1.7.10 技术底座

- **工具链**：Forge 10.13.4.1614 installer/src/universal 仍在线 https://files.minecraftforge.net/net/minecraftforge/forge/index_1.7.10.html ；上游 ForgeGradle 1.2-SNAPSHOT 已坏（Maven Central 501 / files.minecraftforge.net 308 / S3 403），现役方案 GTNH fork `com.github.GTNewHorizons:ForgeGradle:1.2.11` + Gradle 4.4.1 + JDK 8。
  https://legacymoddingmc.github.io/wiki/troubleshooting-1.7.10-build-scripts/ ・https://gist.github.com/makamys/27bfbcb3fe6ec4a35f1e809476e651d7
  坑：`--offline` 无效（FG #731）、assets 下载失效（GTNH fork 已修）。"Petrodata" 镜像**未找到**，大陆实际生态是 Lss233's.Mirror() / ForgeGradleCN。
- **输入底座**：`FML/jsons/1.7.10.json` 铁证 LWJGL **2.9.1** + **jinput 2.0.5**（含 win/linux/osx natives）——**本仓库已独立抓取复核**。
  LWJGL2 的 `org.lwjgl.input.Controllers` 实现即 JInput 包装（https://github.com/LWJGL/lwjgl/blob/master/src/java/org/lwjgl/input/Controllers.java），Windows 后端是 **DirectInput 而非 XInput**。
  **MC 从不调用 `Controllers.create()`**，LWJGL2 源码中**没有任何系统属性开关**——`-Dorg.lwjgl.input.Controller=true` 是流传误记，不存在。
  现代对照事故：Mojira **MC-132113**（1.13-pre4 起 LWJGL3 枚举到坏手柄配置直接崩溃）解释了官方为何不碰手柄枚举。
- **GUI/输入架构**：`handleInputClick` **在任何 MC 版本都不存在**（Forge 1.7.10 javadoc 方法全集 + 全网零命中）。真实补丁点：`GuiScreen.handleInput() → handleMouseInput()/handleKeyboardInput() → mouseClicked/keyTyped`；主循环 `Minecraft.runTick()` 内 `while (Mouse.next())` / `while (Keyboard.next())` → `KeyBinding.setKeyBindState(code, pressed)` / `KeyBinding.onTick`，再按 `currentScreen != null` 分流。
  证据：https://raw.githubusercontent.com/MinecraftForge/MinecraftForge/1.7.10/patches/minecraft/net/minecraft/client/Minecraft.java.patch ・https://skmedix.github.io/ForgeJavaDocs/javadoc/forge/1.7.10-10.13.4.1614/net/minecraft/client/gui/GuiScreen.html
  实体输入：`net.minecraft.util.MovementInput{moveForward,moveStrafe,jump,sneak}`，子类 `MovementInputFromOptions` 读 KeyBinding，`EntityPlayerSP.movementInput` 消费。
- **Mixin**：**可用**。UniMixins（Mixin 0.8.5+，1.7.10~1.12.2，推荐）等 7 个加载器 https://legacymoddingmc.github.io/wiki/comparison-of-1.7.10-mixin-loaders/ ；第二条路线 Legacy Fabric 亦支持 1.7.10。
- **既有先例（全部停更）**：

  | mod | 版本 | 实现路径 | 许可证 |
  |---|---|---|---|
  | Xbox Controller Enabler (Zebo1) | 1.7.10 | 游戏内固定映射 | 闭源，下载死链 |
  | MCGamepad (Furyhunter) | 1.8β/1.7.10/1.7.2 | **LWJGL JInput** + 虚拟鼠标导航 GUI | 闭源，1.8 已坏 |
  | Joypad Mod (ljsimin/eastsider) | 1.4–1.7.10 | 虚拟光标，~350K 下载 | 开源 https://github.com/ljsimin/MinecraftJoypadSplitscreenMod |
  | xinput-mod (johnson-cooper) | 1.4.7 | **JXInput 纯 XInput-JNI** | 公开 https://github.com/johnson-cooper/xinput-mod |
  | Minecontrol (joshjcarrier) | 外部程序 | 摇杆→WASD 脉冲 | https://github.com/joshjcarrier/minecontrol |
  | **Controllable (MrCrayfish)** | **1.12.2+** | SDL2 + GameControllerDB + Mixin + 模拟键鼠/虚拟鼠标/模拟量移动 + 服务端关模拟移动 | **MIT** https://github.com/MrCrayfish/Controllable |
  | LambdaControls→MidnightControls | 1.16.2–1.18 | GLFW 回调 | 1.7.10 移植实测无效（GTNH #23030） |
  | Controlify (isXander) | 1.19.4+ | 现代输入栈 | 许可证**未核** |

  ⚠️ 作者纠错：Controllable 作者是 **MrCrayfish**，不是 Shedaniel。"MCXInput"、"Steam Controller Mod (mchrisg)"、"GameStage/BetterControllers（手柄语境）"、"Oz-alt 控制器补丁"**均查无此物**，判定为名称误记。
- **官方立场**：Java 版**从未**官方支持手柄，仅基岩版 https://minecraft.wiki/w/Tutorial:Playing_with_a_controller
- **分发**：Modrinth 接受 1.7.10（API 实测 forge+1.7.10 = 914 个项目）；官方 CurseForge Maven 已死（实测 403），替代 CurseMaven（对 FG1.2 构建链影响有限，仅 `deobfCompile` 引别的 CF mod 时需要）。

## 轨道 3：老引擎接入实践 + 需求侧

- **Valve 官方双轨制**：未接 API 的老游戏走 **Legacy 模式**（SIC 当"超级按键映射器"，把任何物理输入翻成键鼠/Xbox 手柄，**零代码改动**）；接了才是 **Native 模式**（action-based，glyph / haptics / 自动 action set）。官方文档明确承认 legacy 的缺陷：glyph 对不上、游戏可能"同时收到手柄和鼠标输入"而出 bug。
  https://partner.steamgames.com/doc/features/steam_controller/concepts ・
  https://partner.steamgames.com/doc/features/steam_controller/steam_input_gamepad_emulation_bestpractices ・
  https://partner.steamgames.com/doc/features/steam_controller/input_source_modes
- **Source 1 官方游戏最终都做了原生移植**：TF2（action sets + glyphs）、L4D2（The Last Stand 2020-09 更新加 SI）、Portal 2（官方 repo 里就有 SIAPI camera action bug 单）、CS:GO（[STEAMINPUT] 持续迭代）→ 即"先 legacy 兜底，再逐步原生化"，而非"老游戏只靠映射"。
- **必须改游戏代码的场景**（官方文档归纳）：① 正确 glyph；② 振动/触觉/LED；③ 自动 action set 切换；④ 游戏内文本输入 `ShowGamepadTextInput`；⑤ 区分真实鼠标 vs 模拟鼠标；⑥ 特定陀螺仪策略。→ **这六条就是 mod 的增量价值上界**。
- **架构参考**：Controllable（MC 语境最佳蓝本）、OpenMW（SDL gamecontroller + 键盘焦点模型）、ScummVM PR #1681/#2046（虚拟鼠标 + Launcher 焦点）、ioquake3 `code/sdl/sdl_input.c`（最简范式：轴/键直接映射）、Vintage Story **GamepadCompanionVS**（虚拟指针 + 12 槽径向菜单 + 键位重映射，"GUI 虚拟指针"现成实现）https://github.com/ElSublimePeluca/GamepadCompanionVS
- **Java 侧接 Steamworks**：**steamworks4j**（code-disaster，MIT，活跃，Java 8 可编译）的 `SteamController` 已封装 `getGlyphForActionOrigin`、`getDigital/AnalogActionOrigins`、`triggerHapticPulse/triggerVibration`、`setLEDColor`、`getMotionData`、`showBindingPanel`。
  https://github.com/code-disaster/steamworks4j
  ⚠️ 纠错：**Terraria 用的是 Steamworks.NET（C#），不是 steamworks4j**。用 steamworks4j 的知名 Java 游戏是 **Mojang 的 Crown and Council**、Slay the Spire、Wildermyth 等，但公开案例多为成就/云存档，**没有知名 Java 游戏公开实现完整 ISteamInput glyph+haptics** → Java 侧这部分要自研。
  另有 hack 路线 `steamdeck4j`（经 CEF debugger 读 SteamClient 裸输入，需 Decky）https://github.com/isXander/steamdeck4j 与基于其上的 `mc-deck-native-controls`。
- **Linux 老 Java 游戏的坑**：LWJGL2 无 Wayland（只能 XWayland，LWJGL#118）；Steam Input 在 Linux 经 **uinput** 注入，Wayland 限制绝对指针（gamescope#1307 不抓取 SI 模拟的鼠标）；Java AWT 混合 DPI 无解（JEP 263 只解决单逻辑缩放）。
  **反向好消息**：mod 在 Java 层自绘虚拟指针做 GUI 导航 → **完全不碰 OS 层绝对指针注入，绕开上面整串 Wayland/gamescope 问题**。
  现代对照：GTNH 的 **lwjgl3ify** 已让 1.7.10 跑 LWJGL 3.3.1 + Java 21（GTNH 2.7+ 默认 Java 21）→ "Java 8 + LWJGL2"这个约束在头号目标平台上其实不成立 https://github.com/GTNewHorizons/lwjgl3ify
  但 lwjgl3ify 自身仍有鼠标 warp 问题：issues #215、#341。
- **需求侧**：1.7.10 仍活跃的实际上只有 **GTNH** 一枝独秀（2k stars，2025-12 仍在收 issue）；Hexxit 属 1.5.2 世代、MindCrack UHC 属 1.8 世代（"Bumblefield" 查无、"CTMC" 疑指 CTM 地图社区）。用户画像：GTNH 硬核包玩家（**客厅/大电视场景**）、怀旧包玩家。
- **纯 Steam Input 方案已被社区验证可用**：SteamInputDB 上已有 GTNH 专用手柄配置 https://www.steaminputdb.com/config/3678944125 ；r/GTNH 有人反馈"社区布局下玩得很爽" https://www.reddit.com/r/GTNH/comments/1sxgp5i/gtnh_steam_deck

## 轨道 4：Java 侧裸 HID 可行性

| 库 | 许可证 | 状态 | feature report | 位数打包 | 结论 |
|---|---|---|---|---|---|
| **hid4java 0.8.0** | MIT | 活跃（2024-04，内置 hidapi 0.14.0，POM 目标 1.8） | ✅ `getFeatureReport/sendFeatureReport` 自动加 Report ID | ✅ **单 jar 内含 32/64 位 win/linux 原生库，JNA 按 JVM 位数自动选** | **首选** |
| purejavahidapi | BSD-3 | 2016 停更 | ⚠️ API 有但自称未实测 | 纯 JNA | 仅作**参考实现**（其 Windows 后端 = JNA 调 SetupAPI + `HidD_SetFeature` + `IOCTL_HID_GET_FEATURE`） |
| usb4java | MIT | 1.3.0 (2018) 半停更 | ⚠️ 无 HID 报告层，且 Windows 需换驱动（WinUSB/libusbK） | 内置 32/64 | **不推荐** |
| javax.usb / codeminders javahidapi / org.hidport / java-hid(dt) / j-HIDAPI / SDL3-Java 绑定 | — | 死亡或**未找到公开资料** | — | — | 不可用（libsdl4j 是 SDL2，SDL2 无 Triton 驱动） |

- **hidapi report-ID 语义**：首字节必须 Report ID（无编号设备填 0x00），len/返回值均含该字节；历史 bug：libusb/hidapi#328（Windows 无编号设备少读 1 字节→#334 修复）、signal11#348（Win8-10 "Incorrect function"）、#750。Triton 是**编号报告（ID=0x01）**，恰好避开。
- **Forge mod 分发原生库先例**：**Vivecraft**（含 1.7.10 时代版本，JOpenVR/JNA 加载 `openvr_api`）https://github.com/Vivecraft/VivecraftMod ；**Controllable**（libsdl4j/JNA + SDL2，官方说明 "Natives will now be located in game directory"）。惯例帖：https://forums.minecraftforge.net/topic/8886-best-practice-how-and-where-to-put-nativesresources/
- **Sidecar 架构先例**：**Simple Voice Chat**（mod 内 UDP server + 独立客户端）https://github.com/henkelmax/simple-voice-chat ；**MumbleLink**（Forge mod + JNA 共享内存）→ 若裸 HID 在 Java 里受阻，"外挂进程 + localhost UDP"这条路在 MC 生态有成熟先例，且现成可抄的 SC26 sidecar 已有两个（SteamlessController / steam-puck-bridge）。
- **Q1：jInput（DirectInput 后端）能否看到 Steam Input 的虚拟 Xbox 手柄？**
  文档层面"能"：微软官方 XInput/DirectInput 页（2008 与 2025 文字相同）写 XUSB 设备 "**properly enumerated on DirectInput**"，且官方给出的 WMI 过滤 `IG_` 设备 ID 的代码本身就证明 DInput 枚举里会出现它们；jInput 侧有 SO 高票回答 "JInput uses DirectInput to poll the 360 controller" + jinput#8。
  生态层面"经常不行"：2019 实测文章直言 "Steam Input doesn't natively support DirectInput... games that aren't compatible"，需 XInputPlus + ViGEm 桥接；另有 Astor63/DirectInput-Generic-Controller-Fix 专治"Steam 环境下 DInput 手柄消失"。
  **jInput + Steam Input 虚拟手柄的直接实测：无任何先例** → 只能实机验证（E3）。且 jInput 2.0.5 的 plugins 目录（OSX/awt/common/linux/windows/wintab）**没有 XInput/raw-HID 插件**，替代要自带 `RalleYTN/XInput-Plugin-for-JInput` 或 JNA 直调。

## 轨道 5：GTNH mod 开发工具链（2026-09-13，因用户提示"社区有个做 mod 的库"而查）

- **⚠️ 社区口传的"GTNH mod 模板库"指 `GTNewHorizons/ExampleMod1.7.10` 的 project starter（starter.zip）**；`GTNHModTemplate` 这个仓库**不存在（404）**，`GTNewHorizons/CoreMod`、`GTNewHorizons/JavaVersionChecker` 也不存在（同名物是 chylex 的启动器工具，无关）。其 README 本身警告："Do not clone or fork this repository when creating a new mod… Use the project starter instead."
  https://github.com/GTNewHorizons/ExampleMod1.7.10 ・ https://github.com/GTNewHorizons/ExampleMod1.7.10/releases
- **工具链事实**：`.java-version` = 25，Gradle wrapper **9.3.1**，构建插件是 **RetroFuturaGradle + GTNHGradle**（RFG 自述目标即 "replace use of the legacy ForgeGradle toolchain"），**不再用 ForgeGradle 1.2**。→ 轨道 2 的"Gradle 4.4.1 + FG1.2.11"仍是 vanilla 基线的正确方案，但**已不是 GTNH 生态的方案**。
  https://github.com/GTNewHorizons/RetroFuturaGradle ・ https://github.com/GTNewHorizons/GTNHGradle
- **开箱能力**：UniMixins（独立 mixin source set / refmap）、`usesShadowedDependencies` + minimize + **relocate**、GTNH Nexus 发布（`nexus.gtnewhorizons.com`）、可选 Modrinth/CurseForge 发布、**Jabel**（Java 17 语法 → Java 8 字节码，Apache-2.0，GTNH fork 另加了"Remove record from output bytecode"）、**JVM Downgrader**、Spotless(blowdryer) + Checkstyle、AT、CI 复用 `GTNH-Actions-Workflows`（MIT）。
  https://github.com/GTNewHorizons/jabel ・ https://github.com/unimined/JvmDowngrader ・ https://gtnewhorizons.github.io/GTNHGradle/
- **❗ MR-JAR 在 1.7.10 上不可用（推翻 D5 原方案）**：① lwjgl3ify README 写明其 mixin 让 UniMixins JarDiscoverer **忽略 `module-info.class` 与 `META-INF/versions/*`**（"not Java 9-aware"）；② RetroFuturaBootstrap 的 `LaunchClassLoader` 按 `jar!/path` 直取类，无版本选择；③ GTNH 整合包 issue #10447 有读 `META-INF/versions/11/...` 报错先例。
  https://github.com/GTNewHorizons/lwjgl3ify/blob/master/README.MD ・ https://github.com/GTNewHorizons/RetroFuturaBootstrap/blob/master/src/main/java/net/minecraft/launchwrapper/LaunchClassLoader.java ・ https://github.com/GTNewHorizons/GT-New-Horizons-Modpack/issues/10447
- **❗ Jabel / JVM Downgrader 都不能提供 `java.lang.foreign`**：前者只放开 javac 对 Java 8 target 的语法检查（不供新 API）；后者的 stdlib stub 是精选子集（默认由 GTNHLib 提供，未含 FFM）→ **FFM 必须零编译期引用（反射）或跑在独立加载的嵌套 jar 里**。
- **lwjgl3ify**：最低 Java 17；把字节码里的 `org/lwjgl/` 引用**重写成 `org/lwjglx/`**（LwjglRedirectTransformer），直连真 LWJGL3 需 `@Lwjgl3Aware` 或 manifest `Lwjgl3ify-Aware: true`；运行时 classpath 含真 LWJGL3（GLFW joystick 可用）；`lwjgl-sdl` 被 minify 进去但**无高级 GameController 封装**。
  https://github.com/GTNewHorizons/lwjgl3ify/blob/master/src/main/java/me/eigenraven/lwjgl3ify/rfb/transformers/LwjglRedirectTransformer.java
- **GTNH 默认 JDK 25 属实**：wiki 推荐 Java 25（仅 GTNH 2.8+ 兼容）并建议用 Prism Launcher；模板自带 `runClient25` 任务。
  https://wiki.gtnewhorizons.com/wiki/Installing_and_Migrating ・ https://wiki.gtnewhorizons.com/wiki/Development
- **许可证**：模板 MIT；RFG / GTNHGradle LGPL-2.1；Jabel Apache-2.0；JvmDowngrader LGPL-2.1（+商用双许可）；lwjgl3ify / RetroFuturaBootstrap LGPL-3.0；UniMixins 标 NOASSERTION（正文未确认）；**NewHorizonsCoreMod GPL-3.0 → 不要拷其代码**。构建期插件/外部依赖不打包则无传染，以 MIT 发布可行。
- 未核实：Jabel 对 records/sealed 的完整运行约束；`--release 8` vs `-target 8` 的具体参数（影响编译期能否引用新 API）；UniMixins 许可正文。

---

## 尚未闭环的项（立项后需补）

1. `handleInput()` 在 `Minecraft.runTick()` 中的精确调用位置：方法存在已铁证，行号需 MCP 反编译确认（5 分钟级）。
2. Controlify 许可证、steamworks4j 对 `ISteamInput`（新接口，非老 SteamController）的覆盖与 Java 8 构建。
3. SC26 BLE（0x1303）在 Windows 的枚举形态。
4. 1.7.10 玩家 32/64 位 JVM 占比：无权威数据（modded 场景基本必须 64 位）。
5. Triton 实际 report 帧率（60 vs 248/266 Hz 矛盾）。
