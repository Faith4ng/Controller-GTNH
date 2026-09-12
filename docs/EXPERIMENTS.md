# Go/No-Go 实验（E1–E5）

这五条决定架构里的未定分支。**当前状态（2026-09-13 晚，两轮实机已跑）**：

| | 结论 | 证据 |
|---|---|---|
| **E2** | **PASS**（Windows 11 + Puck + JDK 25，Panama 与 hid4java 两条链路均通） | `docs/findings-E2.md` |
| **E1** | **初步 PASS**：Steam 运行时仍能收到 5311 帧 `0x42`@265.8Hz。待“Steam Input 真正接管”的加强版 | `09-E1-steam-open.txt` |
| **E3** | 未开始（需 LWJGL2/JInput 枚举探针） |
| **E5** | **前半已证（2026-09-13）**：官方 GTNH starter 工具链在本机跑通，`:reobfJar` 产出的 class 是 **major=52（Java 8 字节码）** → RFG 路线确实能产出可在 JDK 8 上运行的 jar。仍待：把这个 jar 丢进**真·vanilla Forge 1.7.10 + JDK 8** 实例里验加载（后半）|
| **E4** | 未开始（`backend-panama.jar` 嵌套 + 私有 `URLClassLoader`）。**注意：jabel 把编译 toolchain 钉在 JDK 17，`java.lang.foreign` 不在主 source set 类路径上** → E4 不是优化项，是唯一可行路径 |
| E2 遗留 | `0x7B` 未知报告未命名；四元数量纲未确认；触觉未分通道；有线 `1302` 未对照 |

**开工顺序**：E1 加强版 + 触觉/未知报告分拆（同一轮跑完）→ E3 → E4/E5 → T1 MVP。

### 探针当前能力（`experiments/triton-probe/`）

- `./build.sh run` → **`--selftest` 34 项全过**（含 54B Full MTU 的四元数偏移回归）
- `--list` / `--probe-ms` / 多集合**试探选流**（哪个集合能出 `0x42` 就选它）
- 新统计：`read lengths` 直方图、`coalesced-splits`、`seq framing`（`+1/dup/jump`）、`unknown reports`
- `--rumble-demo`：5×2s 序列分辨低频/高频对应哪个物理马达
- 扳机语义 **0 = 完全松开** 已硬件确认（不再是推断）

---

## E1 — Steam 运行时能否同时裸读 Triton HID（**命门**）

**问题**：Steam 客户端接管 SC26 时，第三方进程还能否从 `hidraw` / Windows HID 拿到 vendor report 0x42？
**为什么重要**：若不能，则"触控板原始坐标 / IMU / 触觉 / Grip Sense"这套差异化能力与"Steam Deck 游戏模式 + Steam 浮层"互斥，目标场景（GTNH 玩家在 Deck 上玩）直接堵死 → 项目必须降级为"标准 gamepad mod + 可选无 Steam 增强"。
**判据**（→ E1 第一轮已跑，结果见 `findings-E2.md` §六：**初步 PASS**）：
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

---

## 附带确认项（做完 E1–E5 顺手回答）

- Triton 实际帧率（裁决 60 vs 248/266 Hz 矛盾）。
- HID 帧→位移的**端到端延迟基线值**（D7：**只记录不设门槛**）。
- SC26 BLE（0x1303）形态在 Windows/Linux 的枚举差异。
- 32 位 JVM 场景是否存在（Panama 主路径不涉及；仅 hid4java 回退路关心）。
- 与 GTNH 大包的 JNA 版本共存（**只在 Java 8 回退基线上需要测**；Panama 路径已绕开）。
- （低优先）非 Steam appid 下 steamworks4j 能否初始化 → 决定是否做 T4 glyph。

## 实验后需要更新的文件

`PROTOCOL.md`（实测字段/帧率/平台差异）、`ARCHITECTURE.md`（backend 优先级、JInputBackend 去留、ConflictGuard 是否必要）、`DECISIONS.md`（B1–B6 落定）。

## E4 状态更新：**升回必做**

原判断（"hid4java + `shadowImplementation` 很便宜，所以 E4 可降级为优化"）**已被 `ShadowModule.java`
主源否证**：默认 auto-relocation 会连传递依赖的 JNA 一起改名，而 JNA 改了名就死。详见
`docs/DECISIONS.md` 十七与 `docs/TOOLCHAIN.md` 九。E4 现在是发布件的正解，不再是可选优化。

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

## E6（可选，未排期）：`0x44` 的同进程开/关判据

先要清掉一个矛盾记录（§9.2 最后一条）：Windows 侧两份日志的 `0x44` 计数互相打架，判据是

```powershell
cd C:\Temp\triton-probe\logs   # 或日志所在目录
foreach ($f in "10-capture","11-hid4java","12","13-rumble-rms","14-caps") {
  $n = (Select-String -Path "$f*.txt","$f*.log" -Pattern "id=0x44" -ErrorAction SilentlyContinue | Measure-Object).Count
  "{0,-16} 0x44 lines = {1}" -f $f, $n
}
```


现状：4 个会话里 `0x44` 出现 2 次（`11`、`13`），缺席 2 次（`10`、`12`、`14` 共 3 次），
且**与是否驱动触觉不相关**（`11` 不跑 demo 也有）。跨会话计数已经用尽，剩下的判据只能在
**一个进程内**做：

1. `--monitor 24`：前 12 s 只观察，第 12 s 发一帧 `0x80` 触觉，再观察 12 s
2. 若 `0x44` 只在后半出现 → 触觉启动、**且锁存在会话里**（与 `13` 有 `10` 无并不矛盾，因为
   `10`/`12` 可能是发过触觉之后的独立新会话）
3. 若前后都无 → 它跟触觉无关，是固件某个状态位；停止追查，v1 只需继续"跳过并计数"

价值仅在于分类卫生与 poll 预算预期，**不影响正确性**（未知 id 已一律安全跳过），所以不做也不阻塞 T1。
