# Go/No-Go 实验（E1–E7）

这七条决定架构里的未定分支。**当前状态（2026-09-15 回填）**：

| | 结论 | 证据 |
|---|---|---|
| **E1** | **PASS，已结案**：Steam 共存成立；5281 帧 `0x42` @ 266.4 Hz，与关闭 Steam 时逐项一致 | `docs/findings-E2.md` §六 |
| **E2** | **PASS，多轮通过**：Windows 至少 5 轮；Linux 真机端到端 **261.6 Hz** | `docs/findings-E2.md`；本文 E4 Linux 真机结果 |
| **E3** | **未开始**；Xbox 手柄 + Windows + Steam 三态环境已就绪 | 本文 E3 |
| **E4** | **PASS（hid4java 分支）**：本地嵌套 jar 冒烟及 Linux 真机均通过；Panama 分支与 `runClient` 目录形态仍待验证 | 本文 E4；`experiments/e4-nested-transport/` |
| **E5** | **PASS**：reobf 主 jar 在真 Windows vanilla Forge 10.13.4.1614 + JDK 8.0_51 上加载、初始化并连续运行 8 分钟（116784 帧，零类加载错误）| 本文 E5；`logs/fml-client-1.log` |
| **E6** | **工具已就位，实验未跑**：`0x44` 触觉窗口待实测 | 本文 E6 |
| **E7** | **CLOSED**：隔离 hid4java、共享游戏侧 JNA | 本文 E7；`docs/findings-JNA.md` |
**E2 遗留**：`0x7B` 未知报告未命名；四元数量纲未确认；触觉未分通道；有线 `1302` 未对照。

**后续顺序**：E3 → E6；E4 仅余 Panama 分支与 `runClient` 目录形态验证（真手柄端到端已由 E5 的真机会话顺带完成）。

### 探针当前能力（`experiments/triton-probe/`）

- `./build.sh run` → **`--selftest` 34 项全过**（含 54B Full MTU 的四元数偏移回归）
- `./gradlew check` → **BUILD SUCCESSFUL**；105 个单元测试全过（10 个测试类）
- `--list` / `--probe-ms` / 多集合**试探选流**（哪个集合能出 `0x42` 就选它）
- 新统计：`read lengths` 直方图、`coalesced-splits`、`seq framing`（`+1/dup/jump`）、`unknown reports`
- `--rumble-demo`：5×2s 序列分辨低频/高频对应哪个物理马达
- 扳机语义 **0 = 完全松开** 已硬件确认（不再是推断）

---

## E1 — Steam 运行时能否同时裸读 Triton HID（**命门**）

**问题**：Steam 客户端接管 SC26 时，第三方进程还能否从 `hidraw` / Windows HID 拿到 vendor report 0x42？
**为什么重要**：若不能，则"触控板原始坐标 / IMU / 触觉 / Grip Sense"这套差异化能力与"Steam Deck 游戏模式 + Steam 浮层"互斥，目标场景（GTNH 玩家在 Deck 上玩）直接堵死 → 项目必须降级为"标准 gamepad mod + 可选无 Steam 增强"。
**判据**（加强版已完成，结果见 `findings-E2.md` §六，**PASS，已结案**）：
- PASS：Steam 运行中仍持续收到 0x42（帧率与非 Steam 时同量级），且 Steam Input 的键鼠注入不因此消失。
- PARTIAL：能收到但内容/形态被 Steam 改变（例如只有 lizard 报告）→ 记录实测形态。
- FAIL：打不开设备 / 无数据。

**Linux 侧步骤**（WSL 不适用，需真机或可插 USB 的 Linux；SteamOS Deck 上 `steamos-cp` / Desktop mode 终端）：
```bash
lsusb -d 28de:            # 确认 1302(有线)/1304(Puck)/1303(BLE)
ls -l /dev/hidraw*        # SteamOS 出厂 0666
python3 -m pip install --user hidapi   # 或用现成 padctl
python3 - <<'PY'
import hid, time
d = hid.device(); d.open(0x28DE, 0x1302)   # 按实际形态改 PID
d.set_nonblocking(0)
n, t0 = 0, time.time()
while time.time() - t0 < 5:
    r = d.read(64)
    if r:
        n += 1
        if n <= 3: print('id=0x%02X len=%d' % (r[0], len(r)), r[:16].hex())
print('reports/s =', n/5.0)   # 期望 ~250Hz；0 = FAIL；只有 0x40/0x41 = 仍在 lizard mode
PY
```
分别在 **Steam 关闭** 与 **Steam 运行且该设备被 Steam Input 接管** 两种状态下各跑一次，对比输出。

**结论**：两种状态已完成逐项对照；Steam 运行时收到 5281 帧 `0x42` @ 266.4 Hz，与关闭 Steam 时一致，故 E1 **PASS 并结案**。

> 注意：不要照抄第三方工具的"检测到 Steam 就让出"策略——那是别人的产品选择，我们要的是内核/hidraw 层的真实共存性。

**Windows 侧**：hidapi 写个小 C 程序，或直接用 hid4java 跑同样的读循环（同时就是 E2 的实现验证）。

---

## E2 — Java 侧驱动 Triton（**主路径自检，开工第一步**）

**问题**：(a) 能否打开 28DE 设备、(b) 发 64B feature report 关 Lizard 并压住 8 秒看门狗、(c) 开启 IMU、(d) 解析 0x42、(e) 触发触觉 —— 并且**这五件事在 Panama(FFM) 与 hid4java 两套传输层上都要成立**（D5 双基线的前提）。
**判据**：连续 60s 稳定收到 0x42（不被看门狗弹回 lizard）；触控板手指拖动时 x/y/pressure 字段变化；发触觉输出报告时四颗 LRA 至少握把那颗有反应。
**前置**：Steam 关闭（基线），Windows 优先（这是最难的平台；Linux 侧随后对齐）。
**步骤**：
1. 起一个最小 Java 工程（**不要**先建 Forge 工程），**先做 Panama 版（JDK 22+，FFM 直调 setupapi/hid/kernel32）**，这将是主路径。
2. 枚举 `28DE:1302/1304`，打印 product / usage page（确认 `0xFF00`）与 report 描述符长度。
3. 照 `SDL_hidapi_steam_triton.c` 的 `DisableSteamTritonLizardMode()` 组 64B 数组（`[0]=0x01` 是 Report ID，`type=0x87`，`SETTING_LIZARD_MODE=OFF`）→ `sendFeatureReport`，并起 3s 定时器重发。
4. 起读线程打日志（前 20 帧 hex + 字段解码），验证按钮/摇杆/扳机/触控板。
5. `SETTING_IMU_MODE` 开 IMU，验证四元数随转动变化。
6. 输出报告 0x80–0x85 试触觉（先照 SDL 的 rumble 结构，40ms 重发）。
7. **同一套跑第 2 遍，换成 hid4java 0.8.0 实现**（Java 8 基线）；两实现共享 `TritonProtocol`，差异只在传输层。
8. 顺手录 10–20 帧原始 0x42 作为单测快照（喂给 §5.1 的解析断言）。
**产出**：`docs/findings-E2.md`（字段解码表实测版 + 实际帧率 + 两平台 Report ID 首字节差异记录）→ 回填 `PROTOCOL.md`。

> ⚠️ 本实验同时是 R2 的第一个信号：若 0x42 长度/ID 与 SDL 当前源码不一致，先查固件版本并更新上游比对，不要自己猜字段。

## E3 — jInput 能否看到 Steam Input 的虚拟 Xbox 手柄（**兜底路径裁决**）

**状态**：**未开始**；**环境已就绪**（Xbox 手柄 + Windows + Steam 三态可测），随时可跑。

**问题**：`org.lwjgl.input.Controllers.create()`（1.7.10 自带 JInput/DirectInput）在 **Steam 运行、SC26 以 Steam Input 配置为键鼠/虚拟手柄** 时能否枚举到 `VID_045E&PID_028E` 设备。
**为什么重要**：决定要不要保留 JInputBackend 这条零依赖兜底路；也决定 **Xbox 手柄** 用户走哪条 backend（Xbox 手柄在 Windows 上同样是 XInput-only → JInput/DirectInput 很可能也看不到，这反而是更普遍的结论）。
**判据**：枚举到并能在 poll 中报告轴/键变化 = PASS；枚举为空 = FAIL（则 XInputBackend(JNA) 升为必做，不是可选项）。
**步骤**：最小 Java 8 程序，`Controllers.create()` 后打印 `Controllers.count()` 与每个 `Controller.getName()`；分别在 ①Steam 关 ②Steam 开+默认配置 ③Steam 开+虚拟 Xbox 手柄 三种状态下跑，全程插着 Xbox 手柄。

---

## E4 — 嵌套 backend jar + 私有类加载器能不能用（**已重写：MR-JAR 方案被推翻**）

**为何变**：有证据表明 1.7.10 的 mod 类加载器不看 `META-INF/versions/`（lwjgl3ify 明确让
UniMixins 的 JarDiscoverer 忽略它；RetroFuturaBootstrap 的 `LaunchClassLoader` 无版本选择；
GTNH #10447 有报错先例）。详见 `DECISIONS.md` D5 修正。

**新形态**：主 jar（全 Java 8 字节码）内含 `libs/backend-panama.jar`；启动时若
`java.specification.version >= 22`，则将其解到临时目录并用 `URLClassLoader` 加载，通过反射拿
`Transport` 实例。

**具体问题**：
1. 从私有 loader 返回的对象能否被父 loader 加载的主代码正常调用（`Transport` 接口必须对两者
   都可见，否则 `ClassCastException` / `LinkageError`）？
2. 临时目录写入与多实例（Prism 多个 instance）下的文件锁定/清理。
3. 老 LaunchClassLoader 的 `classLoaderExceptions` 是否遮蔽 `java.lang.foreign`？

**步骤**：复用 E5 的工程，参加一个假 `backend-panama.jar`（内部类只打印自己的 `Location` 与
loader）；在 ①vanilla Forge + JDK 8 ②GTNH/lwjgl3ify + JDK 25 两侧各跑一次，看能否打印
`backend=panama` 且无 LinkageError。dev（目录形态）与 jar（发布形态）**两种都要测**。
**判据**：两侧都能反射拿到实例并完成一次调用 = PASS；否则改用退路：**纯反射驱动 FFM**
（`Class.forName("java.lang.foreign.Linker")` 等，GTNH 调研推荐形态）。

### E4 结果（hid4java 分支）：**PASS**，证据在本地可复跑

**复跑确认**：用当前产物 `build/libs/controllergtnh-0.4.3.jar` 手动执行 SmokeTest，输出 **`E4 SMOKE PASS`**。

> **脚本缺陷（已修）**：`run.sh:9` 曾用 glob `controllergtnh-v*.jar`，而当前产物无 `v` 前缀，因此它静默选中了旧产物 `controllergtnh-v0.0.1-master.26+ca434bd828-dirty.jar`——验收对象错误，只是结论恰好同为 PASS，未造成假绿。现改为从 `build.gradle.kts` 读取 `version` 精确定位产物；复跑输出 `using controllergtnh-0.4.4.jar` + `E4 SMOKE PASS`。

以下输出为此前脚本留档；它证明当时选中的构建产物可工作，但不是 2026-09-15 当前产物的复跑证据：

`experiments/e4-nested-transport/run.sh`（目标是只把**构建产物**放上类路径，杜绝开发类路径带来的假通过）：

```
mod jar on classpath      = .../controllergtnh-v0.0.1-master.12+a62a101818-dirty.jar
JNA visible to the mod?   = false
parent provides JNA       = false
  ok   factory is the mod jar's interface type
  ok   factory class came from the nested loader
transport                 = hid4java-0.8.0
  ok   com.sun.jna.Native came from the nested jar
  ok   hid4java came from the nested jar
  ok   create() returns the mod jar's HidLink type
WARNING: java.lang.System::load has been called by com.sun.jna.Native in an unnamed module
         (file:/tmp/controllergtnh-transport-*/jna-5.16.0.jar)
valve devices found       = 0
E4 SMOKE PASS
```

这一行的含金量在**那条 `System::load` 警告**：JNA 从**嵌套 jar 内部**抽出了自己的原生
dispatch 库。它走的是 JNA 里硬编码的 `"/com/sun/jna/" + RESOURCE_PREFIX` 资源路径——正因为
**没有重定位**才找得到。JNI 符号 `Java_com_sun_jna_Native_*` 同理。

同时验证的还有：工厂实例是**主 jar 的接口类型**（跨 loader 的 `instanceof` 成立，即设计要防的
`ClassCastException` 没有发生），且它的 Class 确实来自嵌套 loader。`devices = 0` 属预期——WSL
看不到 USB，`enumerate()` 走到 hidapi 但不报错本身就是结论。

**尚未验证**：Panama 分支（`java.lang.foreign`，需 JDK 22+ 与真实 runClient）；以及
`runClient` 里的目录形态（`build/resources/main`），因为该形态同样携带嵌套 jar，理论上与 jar
形态同路径，但仍需一次实机确认。

### E4 结果（Linux 真机，WSL + usbipd-win）：**PASS**，并暴露两个隐患

这台机器上从来没有 1.7.10 客户端，于是让 WSL 自己把手柄接过来：`usbipd-win` 转发 →
WSL 内核自带 `vhci-hcd` → `/dev/hidraw0`。环境反而比 Windows 更干净：内核只有
`hid-generic`、**没有 `hid-steam`** 来抢设备；转发后整个 WSL 只有这一个 HID 节点；权限由
`tools/wsl-usb-setup.sh` 写的 udev 规则给到 0666。

| 验证 | 方式 | 结果 |
|---|---|---|
| 枚举 | E4 `SmokeTest` | 认到设备，但 **hidapi 报了 3 条**（见隐患一） |
| 读数（探针） | `build.sh probe --transport=hid4java` | 700 ms 内 **190 个状态帧 ≈ 271 Hz** |
| 读数（mod 的传输层） | `LiveReadTest` | `LIVE READ PASS`；`accel z = 0.994` = 1g 重力，说明 IMU 字节是真的被解出来了 |
| 端到端（真游戏） | `./gradlew runClient` + `logDiagnostics=true` | **261.6 Hz**；`seq(+1/dup/jump)=32674/0/2`；`unknown={}`；`battery=56% imu=true` |

**隐患一：hidapi 会把同一个 hidraw 节点枚举多次。** 3 条记录的 `path` 全是 `/dev/hidraw0`
（Triton 一个接口上挂了多个 HID collection）。探针按"每条都开一次"跑，第三次直接
`free(): invalid size` + core dump —— **hidapi 的堆扛不住同进程重复打开同一节点**。
`TransportBackendProvider` 已按 `path` 去重：既防崩，也避免"第一次 open 失败后又去开同一台设备"。

**隐患二：Panama 的 Linux 路径在真机上是坏的。** `panama/LinuxHidTransport` 在
`HIDIOCSFEATURE`（关闭 lizard mode 那一步）抛异常，而且它报的 `errno=-1` 本身就不成立——
errno 不可能是负数，说明**读 errno 的方式也错了**。这条路径此前只在 Windows 上验证过
（`WindowsHidTransport`，E2）。**发布版因此继续以 hid4java 为准**：它是唯一在 Windows 与
Linux 都被真机验证过的传输路径。

**与 Windows 的差异（都是好消息）**：有线连接下 Linux 的报告长度同样是 54 字节；Windows 上
那些"未知报告"（`0x7B` 无线遥测 ~2.0 Hz、`0x44` 与触觉相关）在这次**有线 + Linux** 会话里
一个都没出现（`unknown={}`）——与 `0x7B` 的名字（radio telemetry）和 `0x44` 的触觉关联一致，
不是新问题。

## E5 — GTNH starter/RFG 产出的 jar 能否在 vanilla Forge 1.7.10 + Java 8 上加载

**问题**：现代化侧工具链（Gradle 9.3.1 + JDK 25 + RetroFuturaGradle + Jabel→Java 8 字节码）
产出的 mod jar，是否只依赖 vanilla 就能在 Forge 10.13.4.1614 + Java 8 上加载。
**为何重要**：能 → 只养**一套**构建工具链，D11 的双工具链成本归零，发布覆盖面不降级；
不能 → 必须同时养 FG1.2.11 / Gradle 4.4.1 工程。
**已知干扰项**：RFG/GTNHGradle 会注入 manifest 属性；`usesShadowedDependencies`、UniMixins
引导要求、GTNHLib/lwjgl3ify 依赖仅在 `modern` 模式下拉入。
**步骤**：用 starter 工程写一个只弹一条日志的假 mod → `./gradlew build` → 把
`build/libs/*.jar` 放进 vanilla 1.7.10 Forge 实例（JDK 8）→ 看日志与是否崩；同一 jar 再放进
GTNH 实例做对照。

**环境与产物状态**：后半实验所需环境已就绪。Windows 侧 PrismLauncher `1.7.10` 实例为真 vanilla Forge 10.13.4.1614 + JDK 8（1.8.0_51）；现代化对照实例为 GTNH beta-2 + Java 25 + lwjgl3ify。

- `build/libs/controllergtnh-0.4.3.jar`（主 jar，非 `-dev.jar`）已是 reobf 产物：`ControllerGtnhGuiBridge.class` 常量池只有 `func_146273_a`、`func_148124_c`、`field_146292_n`、`field_71439_g` 等 SRG 名；同版本 `-dev.jar` 则是 MCP 名。
- Windows 实例内 `minecraft/mods/controllergtnh.jar` 与该主 jar 的 SHA-256 完全一致：`6cb453f0a1fd761e11062bb0b3b631e48a0afb14e4f05f40a07ee5f4a21812e5`；时间戳相差 6 秒，符合一次复制。
- 同期生成了 `minecraft/config/controllergtnh.cfg` 与 `minecraft/logs/`，说明 mod 在真 vanilla Forge + JDK 8 环境下至少已完成加载与初始化。
- jar 内含构建生成的 `com/controllergtnh/Tags.class`；它不在源码树中。

**结果（2026-09-15，Windows 真机）：PASS。**

`logs/fml-client-1.log` 记录了一次完整会话（真 vanilla Forge 10.13.4.1614 + **Java 1.8.0_51**）：

| 证据 | 内容 |
|---|---|
| 加载 | `Identified a mod of type Lcpw/mods/fml/common/Mod; (com.controllergtnh.ControllerMod) - loading`、`Enabling mod controllergtnh`、`Attempting to inject @SidedProxy classes` |
| 传输层 | `Transport ready: hid4java-0.8.0 (using the bundled JNA)` —— 嵌套 jar 在真 vanilla 环境成功装配 |
| 设备 | `Controller in use: 28DE:1302 Steam Controller` / `Controller online: triton/hid4java-0.8.0` —— **真手柄，有线 PID `1302`** |
| 连续 8 分钟 | `triton: reads=116784 frames=116784 coalesced=0 seq(+1/dup/jump)=116646/0/2 unknown={} lengths={54=116784} battery=93% imu=true` |
| 类加载错误 | **零**（全日志扫 `ClassNotFound`/`NoClassDefFound`/`UnsupportedClassVersion`/`LinkageError`/`NoSuchMethod` 均无命中）|

即 **RFG/Jabel 产出的 reobf jar 在真 vanilla Forge + Java 8 上加载、初始化并完整运行**，
顺带完成了 Windows 侧的真手柄端到端验证与"有线 `1302`"对照项。

三条附带事实：

- mod 自己的日志（`[ControllerGTNH/]`）写在 `logs/fml-client-1.log`，**不在 `latest.log`**。
- 该次会话跑的是 **0.4.1**；0.4.3 在同环境有加载证据（`Reloading ResourceManager: … FMLFileResourcePack:Controller GTNH`）。
- 日志暴露出诊断映射表漏项：`presses=[ bit20=1 bit24=1 ]` 实为 `BTN_TOUCH_RIGHT_STICK` / `BTN_TOUCH_LEFT_STICK`，已补全（连带补上另外 10 个位）。

---

## 附带确认项（做完 E1–E5 顺手回答）

- Triton 实际帧率（裁决 60 vs 248/266 Hz 矛盾）。
- HID 帧→位移的**端到端延迟基线值**（D7：**只记录不设门槛**）。
- SC26 BLE（0x1303）形态在 Windows/Linux 的枚举差异。
- 32 位 JVM 场景是否存在（Panama 主路径不涉及；仅 hid4java 回退路关心）。
- 与 GTNH 大包的 JNA 版本共存（**只在 Java 8 回退基线上需要测**；Panama 路径已绕开）。
- （低优先）非 Steam appid 下 steamworks4j 能否初始化 → 决定是否做 T4 glyph。

## E4 状态更新：**升回必做**

原判断（"hid4java + `shadowImplementation` 很便宜，所以 E4 可降级为优化"）**已被 `ShadowModule.java`
主源否证**：默认 auto-relocation 会连传递依赖的 JNA 一起改名，而 JNA 改了名就死。详见
`docs/DECISIONS.md` 十七与 `docs/TOOLCHAIN.md` 九。E4 现在是发布件的正解，不再是可选优化。
当前验证状态、剩余分支与脚本 glob 缺陷见上文“E4 结果（hid4java 分支）”。

## E7 —— **CLOSED，结论比预期拧**：见 `docs/findings-JNA.md`

Linux / JDK 25 / hid4java 0.8.0 / JNA 5.13.0 vs 5.16.0，三场景实测：
**A** 无 parent JNA 时两个 child loader 各绑各的 `jnidispatch`（`6.1.6` 与 `7.0.2` 同时可用）；
**B1** parent 那份先初始化 → 我们的 child-first JNA 死在 `Native.<clinit>`
（`incompatible JNA native library / Expected 7.0.3 Found 6.1.6`）；
**B2** 把 `com.sun.jna.` 改 parent-first 委托 → hid4java 跑在 pack 的 JNA 上**全通**。
∴ **隔离 hid4java、共享 JNA**。已由 `TransportPolicy` + 6 项测试固化。
未决：Windows 侧未复跑（`System.load` 的符号解析与 Linux 不同）；子 loader 的回收未验。

### 原始判据（留档）

判据（最小可执行）：
1. 两个 child-first `URLClassLoader`，各带一份**不同版本**的 JNA + 一份 hid4java
2. 两边都调 `HidServices.getDevices()` 并断言返回非异常
3. 记录：谁先 `System.load` 了 `jnidispatch`、JNA 的 `jna.loaded` 属性、以及版本不一致时报错的原文
4. 通过 → README 可以写"与整合包内其他 JNA 并存"；失败 → 我们只能承诺"整包一份 JNA"，并把
   版本下限写进安装要求

## E6（工具已就位，实验未跑）：`0x44` 的同进程开/关判据

**背景已反转**：拿到权威计数后，`0x44` 与"写过触觉报告"是 **2/2 对 4/4** 的同现关系
（见 findings-E2 §十一 的"更正的更正"）。而历史上两次"否证"都用了坏尺子——行数统计跨构建
不可比，且 `--rumble-demo` 的"静默基线"本身每 40 ms 在写 `rumble(0,0)`。

现在一个会话就能判死活：probe 加了 `--rumble-at=A[,--rumble-dur=B]`，只在窗口内写触觉报告，
且汇总行改为**逐 id 打印首末时间戳与自身跨度速率**。

以下命令保留作历史记录，但**按当前 `build.ps1` 无法执行**：其 `param` 块不接收 `--` 后的位置参数，会报 `A positional parameter cannot be found`。

```powershell
cd C:\Temp\triton-probe
.\build.ps1 probe -Seconds 24 -- --rumble-at=8 --rumble-dur=8 2>&1 | Tee-Object 16-rumble-window.txt
```

**当前可用的直通命令**（在探针构建产物目录执行）：

```powershell
java --enable-native-access=ALL-UNNAMED -cp "triton-probe.jar;lib\*" controllergtnh.probe.Probe --transport=panama --seconds=24 --rumble-at=8 --rumble-dur=8
```

判读：
- `id=0x44` 的 `t=` 跨度**落在窗口内** → 触觉写入启动它；若窗口关闭后仍持续 → 锁存
- 跨度覆盖全程（窗口外也有）→ 与触觉无关，停止追查，只保留"跳过 + 计数"
- `id=0x7B` 应仍是 ~2.0 Hz 全程，作为**内部对照**（它不受本实验影响）

**代码侧已核对不需要改动**：265 + 27 ≈ 292 Hz → 每 tick 约 15 帧，`MAX_FRAMES_PER_POLL=64`
仍有 4 倍余量；未知 id 一律跳过并计数，行为与它是什么无关。


