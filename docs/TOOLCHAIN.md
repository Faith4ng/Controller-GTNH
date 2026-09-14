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
无从判断手里是哪一版。现在改为：每轮修复 bump patch，形态变化 bump minor。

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

## 十一、开发与测试工作流（2026-09-15 修订：WSL 构建 + Windows dev 迭代 + Prism 验收）

四层环境，各管一段，**不互相替代**：

| 层 | 位置 | 职责 |
|---|---|---|
| **WSL** | `/home/oyxl/Projects/Controller-GTNH` | 编辑、`spotlessApply build`、**121 个**纯 JVM 单元测试 |
| **Windows dev** | `C:\Users\user\Desktop\Controller-GTNH-dev`（GitHub private 同步） | **主开发环境**：`runClient25`，真手柄 / 真 GPU / 可断点 |
| **最小 Prism** | 轻量 Java 25 实例（lwjgl3ify 3.0.33） | **里程碑验收**：reobf jar + production classloader |
| **完整 GTNH** | `GT_New_Horizons_2.9.0-beta-2_Java_17-25` | 发布前整合包冲突验证（启动慢，不日常用） |

### WSL：构建与单元测试

```bash
cd /home/oyxl/Projects/Controller-GTNH
./gradlew spotlessApply build
./gradlew test
```

`spotlessApply` 必须在 `build` 前执行，否则 `:spotlessJavaCheck` 会红。`test` 包含 **121 个**纯 JVM
测试（11 个测试类），不需要 Minecraft 或手柄。当前主产物是 `build/libs/controllergtnh-<version>.jar`，版本在 `build.gradle.kts` 显式声明。

### 两个 checkout 的同步

主线仓库是 **GitHub private**：`https://github.com/Faith4ng/Controller-GTNH`（`origin`）。
WSL 侧 commit 后 push，Windows 侧 pull。

**`v0.0.1` tag 不是 mod 版本，它只是一个“存在即可”的占位 tag。** GTNHGradle 的 `GitVersionModule`
硬性要求仓库至少有 1 个 tag，否则构建直接失败（`This mod must be version controlled by Git AND
the repository must provide at least one Git tag`）。真正的版本号来自 `build.gradle.kts` 的显式
`version`（见 §四），与 tag 无关：

```
controllergtnh-v0.0.1-master.1+a7682b97e1-dirty.jar   # 旧：tag 推导时期残留
controllergtnh-0.5.1.jar                              # 现在：显式声明
```

所以 Windows clone 后的 `git tag --list` 看到 `v0.0.1` 是**正常的**——那一步验证的是“clone 有没有把
tag 带下来”，不是“版本号对不对”。

- 两个 clone **不共享 working tree**（OneDrive 目录禁放）；两侧 `~/.gradle` 与 `run/` 各自独立，但**不要同时在两端跑 Gradle**。
- 两侧 `version` 串必须一起 bump，否则会拿旧 jar 测新代码（§八 的老教训）。

### Windows dev：主开发环境

```powershell
cd C:\Users\user\Desktop\Controller-GTNH-dev
git fetch --all --tags     # 首次 clone 若早于 tag 推送，需要这一步
git pull
.\gradlew.bat spotlessApply build
.\gradlew.bat runClient25
```

`runClient25` 会自己下载它需要的 JDK 25 toolchain（JetBrains JBR，约百 MB），**不需要手工装 JDK 25**；
首次会慢，之后走缓存。控制台里的中文乱码（javac 的“某些输入文件使用或覆盖了已过时的 API”变成方块字）
是 Windows 控制台代码页与 javac 的 UTF-8 输出不匹配，内容只是反编译 MC 的提示，不影响构建。

构建日志会提示 `Build script update from 2.0.20 to 2.0.29 available`：**不要手动升级**（§三已锁定版本策略）。

**主命令是 `runClient25`，不是 `runClient`。** GTNHGradle 的 `ModernJavaModule` 给 `runClient25`
注入 lwjgl3ify + Hodgepodge + 现代 JVM 参数，运行在 **Java 25 + LWJGL3 + `org.lwjglx` 兼容层**上，
与玩家在 GTNH 里的实际路径同构；`runClient` 是 **Java 8 + LWJGL2** 的老基线。

日常开发以 `runClient25` 为准；`runClient` 只作 **Java 8 / LWJGL2 对照**，用来判断某个行为是不是
兼容层引入的。任务清单（`./gradlew tasks --all` 实测）：

```
runClient      Runs the deobfuscated client with your mod
runClient17    Runs the modded client using modern Java, lwjgl3ify and Hodgepodge
runClient21    Runs the modded client using modern Java, lwjgl3ify and Hodgepodge
runClient25    Runs the modded client using modern Java, lwjgl3ify and Hodgepodge
runObfClient   Runs the Forge obfuscated client with your mod
```

`run/` 和 `gradle.properties` 中的 `runClientWorkingDirectory` 保持不动。dev 环境的游戏目录是 `run/`。

**dev 环境能证什么、不能证什么**：`runClient25` 仍是 deobfuscated + Gradle 拼的 classpath，
它证不了 reobf 字节码、Prism 的 `mods/` 扫描与组件栈（RFB / UniMixins 加载顺序）。
凡属"分发物在玩家路径上是否成立"的问题，一律升级到 Prism 验收，不允许用 dev 绿灯代替。

### Prism 验收

以下路径相对实例根；含用户名 `user` 的路径是本机布局，其他人必须替换成自己的 PrismLauncher 安装位置。

| 实例 | 环境 | 用途 |
|---|---|---|
| `...\instances\1.7.10` | **Forge 10.13.4.1614 + JDK 8（1.8.0_51，`jre-legacy`）+ LWJGL 2.9.4**；纯 vanilla，无 lwjgl3ify；游戏目录 `minecraft\` | **vanilla 基线**；E5 后半实验环境 |
| `...\instances\GT_New_Horizons_2.9.0-beta-2_Java_17-25` | 243 个 mod；lwjgl3ify + LWJGL 3.4.2 + **Java 25.0.1**；游戏目录 `.minecraft\` | 完整 GTNH，发布前验证 |

**轻量 Java 25 验收实例**：Prism 实例名 `Controller-GTNH-Lightweight-Java25-0.5.1`，游戏目录
`.minecraft\`，由 lwjgl3ify 官方 multimc 模板（3.0.33）+ UniMixins 0.3.1 + 本 mod 的 reobf jar 组成，
不含 GTNH 的 243 个 mod，启动远快于完整包，但保留 lwjgl3ify 组件栈与 Java 25（`JavaVersion=25.0.1`）。
它**不是** ExampleMod 的 deobf `runClient`，而是等价于生产运行时的最小实例。

```bash
# 从 WSL 部署 reobf jar 到轻量验收实例（保留版本号，便于确认手里是哪一版）
VERSION=$(sed -n 's/^version = "\(.*\)"/\1/p' build.gradle.kts)
DST="/mnt/c/Users/user/AppData/Roaming/PrismLauncher/instances/Controller-GTNH-Lightweight-Java25-0.5.1/.minecraft/mods"
rm -f "$DST"/controllergtnh-*.jar          # 先清旧版，避免两个 jar 同时被加载
cp "build/libs/controllergtnh-$VERSION.jar" "$DST/"
```

注意该实例用 `.minecraft/`，vanilla 实例用 `minecraft/`——两种都是 Prism 合法布局（`gameRoot()` 的
判定顺序），照原样各投各的即可。部署路径已从 WSL **实测可写**。

以下路径相对实例的游戏目录（vanilla 实例是 `minecraft\`，GTNH 与轻量实例是 `.minecraft\`）：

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
| 真手柄枚举、触觉窗口、GUI 手感（E3 / E6） | Windows dev `runClient25`，**但最终 PASS 需在最小 Prism 复验** |
| reobf 字节码、嵌套 jar 加载、production classloader | 最小 Prism |
| 与其他 GTNH mod 的冲突、整合包级兼容 | 完整 GTNH |

E3（jInput 三状态枚举）与 E6（触觉窗口）在 `runClient25` 中开发调试，但**只有最小 Prism 复验通过后才算 PASS**——
E3 的对象是输入设备枚举，而 lwjgl3ify 恰好会改写输入层，dev 环境的结论不能外推。
