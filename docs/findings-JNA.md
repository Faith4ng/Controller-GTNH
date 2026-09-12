# E7 实测：嵌套 loader 到底能不能解决 JNA 冲突

日期 2026-07-13。环境 Linux x86-64 / JDK **25.0.4** / `hid4java 0.8.0` / JNA **5.13.0 vs 5.16.0**。
可复现：`experiments/jna-isolation/run.sh`（先 `./fetch-deps.sh`）。

结论一句话：**类加载器隔离救不了 JNA 版本偏差；能救的是"hid4java 隔离、JNA 共享"。**

## 一、三种场景与实测结果

| # | 场景 | 结果 |
|---|---|---|
| **A** | app classpath **没有** JNA；两个 child-first loader 各带一份**不同版本** JNA | **两份都 OK**。各自 `Native.getNativeVersion()` 报 **6.1.6 / 7.0.2** → 各自绑到了自己的 `jnidispatch`，hid4java `start()/enumerate/shutdown` 全通 |
| **B1** | pack 那份 JNA（app classpath）**先初始化**，之后我们再用 child-first loader 带另一版本 | **死在 `Native.<clinit>`**：`Error: There is an incompatible JNA native library installed on this system / Expected: 7.0.3 / Found: 6.1.6 (at ~/.cache/JNA/temp/jna9879920913830550533.tmp)` |
| **B2** | 同 B1，但把 `com.sun.jna.` 改成 **parent-first 委托**（hid4java 仍 child-first） | **OK**。`Native` 与 pack 是**同一个 Class 对象**（`sameClassAsPack=true`），hid4java 0.8.0 跑在 pack 的 5.13 上，`start()` → `getAttachedHidDevices()`=0 → `shutdown()` 全部正常 |

`getNativeVersion()` 是**真进 native 的一次调用**，报的是"当前生效的那份 `jnidispatch`"的版本，
所以它比任何 Java 侧的类名检查都直接——这也是 B1 能在初始化阶段就被抓到的原因。

## 二、由此定下的 loader 策略（不是偏好，是实测的推论）

1. **`com.sun.jna` 永不重定位**（见 `TOOLCHAIN.md` 九：JNI 符号名 + `FindClass` 字面量 + 资源路径字面量）。
2. 传输 loader 的委托顺序：**`com.sun.jna.` 先问 parent；parent 没有才用我们自己带的那份。**
   hid4java 反过来：**child-first**（它只是 JNA 接口 + 纯 Java，隔离它安全，B2 已证）。
3. 用 parent 那份之前**必须校验版本下限**：`com.sun.jna.Version.VERSION` ≥ **5.8.0**
   （`hid4java-0.8.0.pom` 声明 `net.java.dev.jna:jna [5.8.0,)`）。不满足就**我们自己报错并写清版本**，
   不要放它去 `Native.<clinit>` 抛一个用户读不懂的 Error。
4. 我们**仍然要随包带一份 JNA**：干净的原版 Forge 1.7.10 没有 JNA，那时 parent 问不到，就得落到我们这份。

## 三、没测出来的东西（明确划界）

- **为什么 A 能两份共存、B 不能**：机制未查。观测上的差别是"parent/app 里是否已有一份"。
  **不得**把 A 当成"多份 JNA 可以共存"的许可证——真实整合包的形状是 B。
- **Windows 侧行为**：未测（本机 WSL 无 USB，`devices=0` 属预期）。Windows 的 `jnidispatch.dll`
  加载与符号解析路径不同，B1/B2 需要在 maxwell 或用户的 Windows 上复跑一次才算完整。
- **JDK 24+ 的 `--enable-native-access`**：JDK 25 上实测到的是
  `WARNING: java.lang.System::load has been called by com.sun.jna.Native in an unnamed module`，
  即**当前是警告不是失败**；未来会变（librarian 取证：Forge 论坛已有人在 JDK 24 上要加该参数）。
- **GC/生命周期**：B2 里 hid4java 在子 loader、JNA 在 parent，parent 的 `Native` 持有
  子 loader 里 `Callback` 实例的引用（回调注册），子 loader 能否被回收而未验证。
  v1 不做热卸载，风险记在 R 表里。

## 四、对整体架构的反作用

Panama 后端（JDK 22+）**一行 JNA 都不碰**。E7 把这条从"理论上更干净"变成了有对照数据的论断：
兜底路径要背 B1/B2 这套委托与版本校验，主路径不用。所以 **Panama 为主、hid4java 为兜底**的
原始决定（D1/N7）拿到了一次独立支持。
