# Go/No-Go 实验（E1–E3）

这三条决定架构里三个未定分支。**设备已在手**（Steam Controller 2026 ×1、Xbox 手柄 ×1），可在本机 WSL + Windows 双侧完成。
按顺序做，E1 失败会改变整个项目形态。

---

## E1 — Steam 运行时能否同时裸读 Triton HID（**命门**）

**问题**：Steam 客户端接管 SC26 时，第三方进程还能否从 `hidraw` / Windows HID 拿到 vendor report 0x42？
**为什么重要**：若不能，则"触控板原始坐标 / IMU / 触觉 / Grip Sense"这套差异化能力与"Steam Deck 游戏模式 + Steam 浮层"互斥，目标场景（GTNH 玩家在 Deck 上玩）直接堵死 → 项目必须降级为"标准 gamepad mod + 可选无 Steam 增强"。
**判据**：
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

## E2 — Java 8 里用 hid4java 驱动 Triton（**主路径自检**）

**问题**：hid4java 0.8.0 能否 (a) 打开 28DE 设备、(b) 发 64B feature report 关 Lizard 并压住 8 秒看门狗、(c) 开启 IMU、(d) 解析 0x42、(e) 触发触觉。
**判据**：连续 60s 稳定收到 0x42（不被看门狗弹回 lizard）；触控板手指拖动时 x/y/pressure 字段变化；发触觉输出报告时四颗 LRA 至少握把那颗有反应。
**前置**：Steam 关闭（基线），Windows 优先（这是最难的平台；Linux 侧随后对齐）。
**步骤**：
1. 起一个最小 Java 8 工程（**不要**先建 Forge 工程），依赖 hid4java 0.8.0。
2. `HidServices.enumerate()` 找 `28DE:1302/1304`，打印 product/usage page（确认是 `0xFF00`）。
3. 照 `SDL_hidapi_steam_triton.c` 的 `DisableSteamTritonLizardMode()` 组 64B 数组（`[0]=0x01` 是 Report ID，`type=0x87`，`SETTING_LIZARD_MODE=OFF`）→ `sendFeatureReport`，并起 3s 定时器重发。
4. 起读线程打日志（前 20 帧 hex + 字段解码），验证按钮/摇杆/扳机/触控板。
5. `SETTING_IMU_MODE` 开 IMU，验证四元数随转动变化。
6. 输出报告 0x80–0x85 试触觉（先照 SDL 的 rumble 结构，40ms 重发）。
**产出**：`docs/findings-E2.md`（字段解码表实测版 + 实际帧率）→ 回填 `PROTOCOL.md`。

## E3 — jInput 能否看到 Steam Input 的虚拟 Xbox 手柄（**兜底路径裁决**）

**问题**：`org.lwjgl.input.Controllers.create()`（1.7.10 自带 JInput/DirectInput）在 **Steam 运行、SC26 以 Steam Input 配置为键鼠/虚拟手柄** 时能否枚举到 `VID_045E&PID_028E` 设备。
**为什么重要**：决定要不要保留 JInputBackend 这条零依赖兜底路；也决定 **Xbox 手柄** 用户走哪条 backend（Xbox 手柄在 Windows 上同样是 XInput-only → JInput/DirectInput 很可能也看不到，这反而是更普遍的结论）。
**判据**：枚举到并能在 poll 中报告轴/键变化 = PASS；枚举为空 = FAIL（则 XInputBackend(JNA) 升为必做，不是可选项）。
**步骤**：最小 Java 8 程序，`Controllers.create()` 后打印 `Controllers.count()` 与每个 `Controller.getName()`；分别在 ①Steam 关 ②Steam 开+默认配置 ③Steam 开+虚拟 Xbox 手柄 三种状态下跑，全程插着 Xbox 手柄。

---

## 附带确认项（做完 E1–E3 顺手回答）

- Triton 实际帧率（裁决 60 vs 248Hz 矛盾）。
- BLE（0x1303）形态在 Windows/Linux 的枚举差异。
- 32 位 JVM 场景是否存在（hid4java 单 jar 双位数打包应已规避，但记录实测）。
- 与 GTNH 大包的 JNA 版本共存（hid4java 带 JNA 5.x，若 GTNH 里另有 JNA → 是否需要 relocate/shade）。
- （低优先）非 Steam appid 下 steamworks4j 能否初始化 → 决定是否做 T4 glyph。

## 实验后需要更新的文件

`PROTOCOL.md`（实测字段/帧率）、`ARCHITECTURE.md`（backend 优先级、ConflictGuard 是否必要）、`DECISIONS.md`（D2/D5 落定）。
