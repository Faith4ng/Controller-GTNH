# 构建工具链（E4/E5 的地基，2026-09-13 由 starter.zip 实物核验）

本文所有事实来自**逐字节比对过的官方产物**，不是记忆或推测：

```
https://github.com/GTNewHorizons/ExampleMod1.7.10/releases/download/master-packages/starter.zip
size   : 63147
sha256 : 33ba88c40583451659607380a19abdf550c644c4e8a3b4fefbf16f40051154f3
tag    : master-packages -> commit 2cc3ce4e862ddcb2943312038fe9a3a7ab42c19d（= master HEAD）
```

本仓库已把其中**构建侧文件原样拷入**（`build.gradle.kts` / `settings.gradle.kts` /
`gradle.properties` / `dependencies.gradle` / `repositories.gradle` / `gradlew(.bat)` /
`gradle/` / `.java-version` / CI workflow），**示例 mod 源码（`com/myname/mymodid/*`）故意没拷**。

---

## 一、最重要的一条：不要手写 `build.gradle`

官方模板自 2025-02-16（commit `c945a6ca`，PR #285）起，`build.gradle.kts` 全文只有 3 行：

```kotlin
plugins {
    id("com.gtnewhorizons.gtnhconvention")
}
```

全部构建逻辑都在 **GTNHGradle 插件**里，项目侧配置只有三处：
`gradle.properties`（主开关）、`dependencies.gradle`（依赖）、`repositories.gradle`（仓库）。

→ 任何"网上找来的 1.7.10 build.gradle 长脚本"都是 2024-01 之前的形态，官方已不维护。
→ 我们**不要**去维护一份自定义 `build.gradle`，那等于把自己从"可被 `updateBuildScript` 跟进"
  的官方轨道上摘下来。

## 二、键名（我原先记错的那几个都已按原文改正）

| 正确键名 | 我原先以为的（**不存在**） |
|---|---|
| `modGroup` | `modGroupId` |
| `usesMixins`（带 s） | `useMixins` |
| `channel` + `mappingsVersion` | `mcp.mappingVersion` |

本项目现值：`modName = Controller GTNH`、`modId = controllergtnh`、`modVersion`（与 `build.gradle.kts` 的 `version` 同步）、
`modGroup = com.controllergtnh`、`generateGradleTokenClass = com.controllergtnh.Tags`、
`minecraftVersion = 1.7.10`、`forgeVersion = 10.13.4.1614`、`channel = stable` +
`mappingsVersion = 12`、`enableModernJavaSyntax = jabel`、`usesMavenPublishing = false`
（走 Modrinth，不发 GTNH Maven）。

## 三、版本与 JDK（多头并存，按"谁是权威"列）

| 项 | 值 | 权威来源 |
|---|---|---|
| Gradle | **9.3.1**（wrapper 的 `distributionUrl`） | 模板 pin；`NEWEST_GRADLE_VERSION=9.4.0` 只是 `updateBuildScript` 的目标 |
| Gradle daemon JDK | **25**（`.java-version`、`gradle/gradle-daemon-jvm.properties` 的 `toolchainVersion=25`） | 模板文件 |
| **编译 toolchain** | `jabel` → **JDK 17**，用 `--release 8` 出 **Java 8 字节码** | GTNHGradle `ToolchainModule.computeToolchainVersion` |
| 插件 id | **`com.gtnewhorizons.retrofuturagradle`**（`...retrofuturabuild` **不存在**） | RFG example + GTNH Maven marker 坐标 |
| RFG 版本 | 模板经 GTNHGradle 2.0.20 解析到 **2.0.2**；RFG 自身最新 **2.0.4**（2026-09-06） | `gtnhgradle-2.0.20.pom` / RFG release |
| GTNHGradle | 模板 pin **2.0.20**，最新 **2.0.29** | `settings.gradle.kts` / GTNH Maven 元数据 |
| Gradle 下限 | **RFG 2.x 源码硬性要求 ≥ 9.2**（`UserDevPlugin.java` 直接 throw） | 源码；RFG `README.MD` 里"7.6–8.8"是 1.x 时代的**陈旧**描述，别信 |

`gradlew` 会用 wrapper 自己下载 Gradle 9.3.1 → **不需要预装 Gradle**，只需要一个能用的 JDK。

## 四、git tag（GTNHGradle 的硬要求）

`GitVersionModule` 要求仓库至少有 1 个 git tag，否则报
`This mod must be version controlled by Git AND the repository must provide at least one Git tag`。
本仓库已有 `v0.0.1`，要求已满足；新 clone（无 tag）需 `git tag v0.0.1` 或 `VERSION=x ./gradlew build`。

但**产物版本不来自 git**：`build.gradle.kts` 显式声明 `version`，`gradle.properties` 同值声明
`modVersion`，两处注释写明了理由——git 推导会拿"构建之前的那个 commit"给人命名，拿到测试 jar 的人
无从判断手里是哪一版。版本按三档推进，**每档谁拍板是明确的**：

| 档 | 什么时候升 | 谁定 | 怎么执行 |
|---|---|---|---|
| patch | 一轮修复：改行为、修 bug，不动已承诺的操作契约 | 工具自动，不必问人 | `tools/handoff.sh`（自带 `bumpPatch`），或单跑 `./gradlew bumpPatch` |
| minor | 一轮定稿：布局定型，或新增/重做一块能感知到的能力，旧操作方式仍然有效 | **AI 会话全权拍板**，在汇报里说明理由 | `tools/handoff.sh minor` / `./gradlew bumpMinor` |
| major | 破坏性变更：`controllergtnh.cfg` 项改名或删除（旧配置失效）、按键语义变到需要重新学、放弃某个基线（LWJGL2 或 lwjgl3ify 之一） | **AI 只能提议，人类拍板** | `./gradlew bumpMajor -PhumanApproved`（`handoff.sh major` 同理） |

抬一位时低位的数字归零（0.5.15 + minor = 0.6.0）。`bumpMajor` 缺 `-PhumanApproved` 直接失败且不改
文件——那道闸挡的是"没人点头就抬 major"，不挡人。git 提交与 tag / push 仍按仓库约定：由用户口令
触发（见仓库根 `AGENTS.md`）。

改这张表时，`AGENTS.md` 里的副本要一起改：那个文件是给 AI 会话看的操作约定，本§是做法与理由。

## 五、对 D5（双基线）的**具体后果**

`enableModernJavaSyntax = jabel` ⇒ 编译期 toolchain 是 **JDK 17** ⇒
**`java.lang.foreign` 不在这个 source set 的编译类路径上**（FFM 是 JDK 22+ 才有的 API）。

所以 Panama FFM 那半必须：
1. 用**独立 toolchain（JDK 22+）单独编译**成 `backend-panama.jar`；
2. 作为**嵌套 jar** 打进主 jar，运行时用私有 `URLClassLoader` 装载，主 jar 里
   **不得有任何 `java.lang.foreign` 的编译期引用**（连常量池引用都不行——这正是
   `HidLink` 把传输层做成接口、且 `experiments/triton-probe` 里 FFM 代码单独成包的原因）；
3. Java 8 侧走 `hid4java` 回退（E2 第三轮已实测 hid4java 与 Panama 两条链路结果一致）。

这就是 **E4**（嵌套 jar 能否在 `LaunchClassLoader` 下被加载）要验的东西——MR-JAR 方案已因
1.7.10 忽略 `META-INF/versions/` 而废弃（D5）。

## 六、UniMixins

`usesMixins = false`（当前）。翻成 `true` 时 GTNHGradle `MixinModule` 自动：
- 依赖 `io.github.legacymoddingmc:unimixins:0.3.1:dev`（`UpdateableConstants.NEWEST_UNIMIXINS`）
- 生成 `src/main/resources/mixins.<modId>.json`，并往 manifest 注入
  `TweakClass` / `MixinConfigs` / `ForceLoadAsMod`
- annotationProcessor 带 `asm-debug-all:5.0.4` + guava + gson
- **`mixinsPackage` 指向的包必须真实存在，否则构建失败**

→ 所以 mixin 的开启必须和**第一个 mixin 类同一个 commit 落地**，不能先翻开关。
→ 我们需要的补丁点（`MovementInputFromOptions`、`GuiScreen.handleInput`、`KeyBinding.setKeyBindState`、
  `Minecraft.runTick`）都走这里。

## 七、构建与验收

当前流程见 §十一。

## 八、**首次构建实测结果（2026-09-13 02:00，用户机器 / WSL / JDK 25.0.4）**

```
./gradlew setupDecompWorkspace   ->  BUILD SUCCESSFUL in 47s   (16 tasks)
./gradlew build                  ->  FAILED :spotlessJavaCheck  (仅格式)
./gradlew spotlessApply build    ->  BUILD SUCCESSFUL in 6s    (29 tasks)
```

已证实的事实：

| 检查 | 结果 |
|---|---|
| Gradle daemon 起在 JDK 25 + wrapper 9.3.1 | ✓（`Starting a Gradle Daemon`，无需预装 Gradle） |
| Forge 10.13.4.1614 decompile / **311 patches** / **589 missing generics** 注入 | ✓（`remapDecompiledJar`、`compilePatchedMcJava` 绿） |
| `git tag v0.0.1` 被 git-version 解析 | ✓ 产物名 `controllergtnh-v0.0.1.jar` |
| `generateGradleTokenClass` 生成 token 类 | ✓ `com/controllergtnh/Tags.class`（`public static final String VERSION`） |
| **jabel 生效** | ✓ 日志 `Jabel: initialized` |
| **字节码 = Java 8** | ✓ `javap -v` → `major version: 52`（`HidLink.class`、`ControllerState.class`） |
| `:jar` + `:reobfJar` | ✓ `build/libs/` 三个产物（主 jar / `-dev` / `-sources`） |

**教训（写进流程）**：GTNH 约定**强制 spotless（palantir 风格）+ checkstyle**。
任何手写 Java 在 `build` 之前必须先 `./gradlew spotlessApply`，否则 `check` 阶段必红。
所以**格式不是人工审查项**，是构建前置动作——不要为格式手工返工，也不要因为
"格式被自动改了很多行"而怀疑语义变了（这次 4 个契约文件全被重排，语义未变）。

另：`Build script update from 2.0.20 to 2.0.29 available!` —— 这是 `UpdaterModule` 的正常提示。
**当前不动它**：等 T1 逻辑层稳定后再单独一次 commit 跑 `./gradlew updateBuildScript`，
免得把"工具链变更"和"代码变更"混在一次改动里排查。

### `build/libs/` 会累积所有历史版本

产物名 = `controllergtnh-<version>.jar`，版本在 `build.gradle.kts` 显式声明。早期曾由 git tag 推导，
`build/libs/` 里那些 `controllergtnh-v0.0.1-master.N+<sha>-dirty.jar` 是那时的残留（共 61 个文件），
**从未清理过**。

核对内容前一定按**当前 version 串**挑文件，否则会验到过期 jar 里根本没有新类——
`experiments/e4-nested-transport/run.sh` 的 glob 就吃过这个亏（见 `docs/EXPERIMENTS.md` E4 节）。

## 九、`shadowImplementation` 对 JNA 是**陷阱**，不是出口（我上一条判断作废）

`dependencies.gradle` 注释里那句"the dependency is included in your jar under a renamed package
name"看着像 R6（整合包 JNA 冲突）的现成答案。**读了 GTNHGradle 的 `ShadowModule.java` 主源之后
判定相反**：

```java
if (configuration.minimizeShadowedDependencies) { sj.minimize(); }          // 默认 true
if (configuration.relocateShadowedDependencies) {                            // 默认 true
    sj.getRelocationPrefix().set(configuration.modGroup + ".shadow");
    sj.getEnableAutoRelocation().set(true);                                  // 连传递依赖一起改名
}
```

而 JNA **不能改名**：它的 JNI 符号是 `Java_com_sun_jna_Native_*`，`JNI_OnLoad` 里还有
`FindClass("com/sun/jna/Pointer")` 这类硬编码字面量；资源路径同样是
`"/com/sun/jna/" + Platform.RESOURCE_PREFIX + "/" + mappedName` 的字符串常量。三条主源：

- JNA issue **#679**（2016，至今未修的功能请求）：shadow **不重定位可用，重定位即
  `UnsatisfiedLinkError: a.com.sun.jna.Native.sizeof(I)I`
  <https://github.com/java-native-access/jna/issues/679>
- Apache Submarine **SUBMARINE-487**：`readelf` 证明 `libjnidispatch.so` 里就是
  `Java_com_sun_jna_Native_getNativeVersion` <https://issues.apache.org/jira/browse/SUBMARINE-487>
- 两个 2025 年的 Minecraft mod 实战翻车（Forge 1.8.9 / OSHI 讨论区），错误都落在
  `Native.<clinit>` 的 `getNativeVersion()`
  <https://stackoverflow.com/questions/79722502/> · <https://github.com/oshi/oshi/discussions/2882>

**没有找到任何一个"重定位成功的 JNA"实例**（JNA tracker、mod 构建脚本、Maven Central
`jna-shaded` 零命中都查过）。所以这是硬规则，不是偏好：

> **规矩：`com.sun.jna` 永远不得被重定位。**
> 验收命令：`unzip -l <jar> | grep -c "shadow/com/sun/jna"` 必须为 **0**。

顺带两条同样从主源读出来的事实：`minimize()` 默认开启，而 GTNH 自己的注释承认"有些库靠反射访问
自己的类，minimize 不可靠"——JNA 正是靠字面量找自己的类，**必须 `minimizeShadowedDependencies=false`**；
`shadowJar` 的 classifier 是 `dev`，`jar` 变成 `dev-preshadow`，`reobfJar` 吃的是 `shadowJar` 的输出。

## 十、我自己踩的一次数据损失（写在这儿免得下次再踩）

为了挡住一个迟到的子代理覆盖，执行了 `git checkout HEAD -- <dir>`，**把自己提交之后的未提交改动
一起回滚了**。原因：把"我提交的版本"当成了"我的最新版本"。
规矩：撤销他人覆盖前先 `git stash` 或先把自己的工作提交；或者只对**确认被改**的文件做 checkout。

## 十一、开发与测试工作流（2026-09-15 修订：WSL 构建 + 轻量 Prism 验证）

两层，**不用 Gradle 开发客户端**：

| 层 | 位置 | 职责 |
|---|---|---|
| **WSL** | `/home/oyxl/Projects/Controller-GTNH` | 编辑、`spotlessApply build`、**131 个**纯 JVM 单元测试 |
| **轻量 Prism（主测试）** | 实例 `Controller-GTNH-Lightweight-Java25-0.5.1` | 手感、行为、GUI、真手柄验证 |
| **完整 GTNH** | `GT_New_Horizons_2.9.0-beta-2_Java_17-25` | 发布前整合包冲突验证（启动慢，不常用） |

### 为什么不用 `./gradlew runClient25`

同一个项目里 `runClient25` 在这台机器上只有 **~23fps**，而配置相同的轻量 Prism 实例有 **~100fps**。
逐项排除的结果：

| 假设 | 结论 | 依据 |
|---|---|---|
| GPU / 驱动 / 软件渲染 | 排除 | 两边都是 Intel Arc 140V + OpenGL 4.6.0 |
| 显存 / 堆 / GC | 排除 | 453MB / 6144MB，远未吃紧 |
| VSync 量化 | 排除 | 关闭 VSync 后仍 19–23fps |
| 缺少 Angelica 等渲染优化 mod | 排除 | 轻量实例同样只有 vanilla 渲染路径，却 94–117fps |
| JetBrains Runtime | 排除 | 把轻量实例换成同一个 JBR 25.0.4.1，仍 94fps |
| lwjgl3ify / LWJGL 版本 | 排除 | 升到 `3.0.31 + LWJGL 3.4.2+13` 后帧率不变 |
| 构建来源（WSL vs Windows） | 排除 | 两个 checkout 的 jar sha256 逐字节相同 |
| 启动方式 / classpath 规模 | 排除 | 只影响启动耗时；两条路径都走 RFB `MainStartOnFirstThread` |

剩下的差异只有**反编译重编译的 Minecraft**（`build/rfg/recompiled_minecraft-1.7.10.jar`）与 dev
独有的 Hodgepodge / GTNHLib / GTNHExtLib，两者都无法在不破坏 dev 环境的前提下单独排除。

23fps 不足以判断右摇杆手感，所以测试主路径移到 Prism 实例。`runClient25` 需要单步调试时仍可用，
但**它不是验收环境**。

### 迭代循环

```bash
cd /home/oyxl/Projects/Controller-GTNH
tools/handoff.sh          # 跳 patch 版本号 + spotlessApply + build + test + 部署
tools/handoff.sh minor    # 同上，但跳 minor（布局、功能定稿的那一轮）
```

它做两件事：`./gradlew bumpPatch`（或 `bumpMinor`；把 `gradle.properties` 的 `modVersion` 与 `build.gradle.kts`
的 `version` 一起抬一位，低位的数字归零），然后 `./gradlew spotlessApply build deployToTest`（初始化、编译、
**131 个**纯 JVM 测试、把 reobf 产物拷进实例的 `mods/`，并删掉那里的旧版本——FML 会把 `mods/` 里
每个 jar 都加载）。

**为什么是两个 invocation**：jar 的名字和写进 `Tags.VERSION` 的版本号都在**配置阶段**就定了，而
配置在任何任务跑之前就结束；所以把 bump 做成同一个 invocation 里的任务，构建出来的是**上一个**
版本号。每一步也可以单独跑：`./gradlew bumpPatch` / `./gradlew bumpMinor` / `./gradlew deployToTest`。

`deployToTest` 在拷完会校验目标 sha256 与产物一致，不一致就失败。目标目录可用
`-PtestModsDir=<路径>` 覆盖（默认值在 `build.gradle.kts` 里），所以换机器只需换这一个参数。

`spotlessApply` 与 `spotlessCheck` 的先后是显式声明的（`mustRunAfter`），不靠调度顺序。产物是
`build/libs/controllergtnh-<version>.jar`（reobf，玩家加载的那个）；同名的 `-dev.jar` 是开发用。
然后到 PrismLauncher 启动主测试实例。

主线仓库是 **GitHub private**：`https://github.com/Faith4ng/Controller-GTNH`（`origin`）。`v0.0.1` tag
是 GTNHGradle 硬性要求的存在性占位 tag，**不是 mod 版本**——真正的版本号来自 `build.gradle.kts`
的显式 `version`（见 §四）；定一个版本时另打 `v<version>` tag 作为发布标记。

### 实例布局

含用户名 `user` 的路径是本机布局，其他人必须替换成自己的 PrismLauncher 安装位置。

| 实例 | 环境 | 用途 |
|---|---|---|
| `Controller-GTNH-Lightweight-Java25-0.5.1` | lwjgl3ify 官方 multimc 模板 **3.0.33** + UniMixins 0.3.1 + 本 mod 的 reobf jar；LWJGL 3.4.2；游戏目录 `.minecraft\` | **主测试实例**，也是唯一的验收环境 |
| `GT_New_Horizons_2.9.0-beta-2_Java_17-25` | 243 个 mod；lwjgl3ify + LWJGL 3.4.2 + **Java 25.0.1**；游戏目录 `.minecraft\` | 完整 GTNH，发布前验证 |

轻量实例**不是** ExampleMod 的 deobf `runClient`，而是等价于生产运行时的最小实例：跑真 reobf jar、
真 RFB 组件栈、真 `mods/` 扫描，启动远快于完整包。

已实测：该实例上 `[ControllerGTNH]: Controller in use: 28DE:1302 Steam Controller` 与
`Transport ready: hid4java-0.8.0 (using the bundled JNA)` 均正常，即 Steam Controller 2026 的
Triton 协议与嵌套 JNA 传输在 Java 25 + lwjgl3ify 生产栈上工作正常。

以下路径相对实例的游戏目录（两个实例都是 `.minecraft\`）：

| 用途 | 路径 |
|---|---|
| mod 投放 | `mods\` |
| mod 配置 | `config\controllergtnh.cfg` |
| 游戏日志 | `logs\latest.log` |
| **mod 自己的日志** | `logs\fml-client-1.log`（`[ControllerGTNH/]` 开头的行**只在这里**）|

在 Windows 侧启动对应实例并验收现象。需要日志时用编辑器打开，或看 PrismLauncher 控制台；两者都可从 WSL 的 `/mnt/c/...` 直接访问。
**注意 mod 自己的日志（`[ControllerGTNH/]` 开头，如 `Transport ready:`、`Controller in use:`）只写入
`fml-client-1.log`，不在 `latest.log` 里。**

Windows 侧有真实 GPU 和手柄，实际手感以 Windows 测试为准。

### 分层验收纪律

| 问题类型 | 在哪里裁决 |
|---|---|
| 协议解析、状态机、几何计算 | WSL 单元测试 |
| 真手柄枚举、触觉窗口、GUI 手感（E3 / E6） | 轻量 Prism 主测试实例 |
| reobf 字节码、嵌套 jar 加载、production classloader、`mods/` 扫描 | 轻量 Prism（它跑的就是发布形态） |
| 与其他 GTNH mod 的冲突、整合包级兼容 | 完整 GTNH |

E3（jInput 三状态枚举）与 E6（触觉窗口）在主测试实例上进行；它跑的是 lwjgl3ify 的
`org.lwjglx` 兼容层，与玩家在 GTNH 里经过的输入路径一致，结论可以直接外推。
