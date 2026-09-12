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
| 版本由 **git tag** 推导（无 `modVersion = ` 这一行） | `modVersion` |

本项目现值：`modName = Controller GTNH`、`modId = controllergtnh`、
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

## 四、首次构建的**硬阻断**：git tag

GTNHGradle 的 `GitVersionModule` 要求**仓库至少有 1 个 git tag**（或用 `VERSION` 环境变量，
或 `gtnh.modules.gitVersion = false` 关掉），否则报错原文包含
`This mod must be version controlled by Git AND the repository must provide at least one Git tag`。

**本仓库当前 `git tag -l` 为空** → 不解决就必然构建失败。三个选项：

| 选项 | 命令 | 适用 |
|---|---|---|
| A（推荐） | `git tag v0.0.1` | 正经版本轨迹的起点；palantir git-version 会由它推出 `0.0.1` |
| B | `VERSION=0.0.1-dev ./gradlew build` | 只想试构建、不想留 tag |
| C | `gradle.properties` 里 `gtnh.modules.gitVersion = false` | 长期手工管版本（会丢掉 tag→版本 的自动性） |

选 A 之前需要你确认（它会给仓库写下第一个版本号）。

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

## 七、首次构建：命令与验收（长任务，由用户执行）

```bash
cd /home/oyxl/Projects/Controller-GTNH
git tag v0.0.1                      # 见 §四，需你确认
java -version                       # 期望 25.x（daemon 需要 25）
./gradlew setupDecompWorkspace      # 首次要拉 Forge userdev + MCP 数据，久
./gradlew build
```

**成功长这样**：`BUILD SUCCESSFUL`，且 `build/libs/` 出现
`Controller-GTNH-0.0.1.jar` 与 `-dev` / `-sources` 伴生 jar（`customArchiveBaseName` 未设，
默认按 `modName` 派生）。

**失败时请把这些原样贴回来**：
- 报错含 `must provide at least one Git tag` → §四 的 tag 没生效
- 弹窗/提示 `Select an mcp conf dir for the deobfuscator` → 指到
  `~/.gradle/caches/minecraft/net/minecraftforge/forge/1.7.10-10.13.4.1614-1.7.10/unpacked/conf`
- 依赖拉取失败 → `./gradlew updateDependencies`，或 `./gradlew :faq` 看官方指引原文
- 任何 `Requires at least Gradle 9.2` → wrapper 被本地 Gradle 盖掉了，用 `./gradlew` 别用系统 `gradle`

注意：**全新环境 `--offline` 必败**（要下 Gradle 发行包 + GTNH Maven 插件 + MCP/Forge 数据）；
离线只会**跳过** `updateBuildScript` 的更新检查（`UpdaterModule.isOffline`）。
`./gradlew runServer` 另需 `run/server/eula.txt`（CI 里是显式 `echo "eula=true"`），
`runClient` 不需要。

---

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

### 产物名会随 git 状态变（我在这儿差点读了一个过期 jar）

| 仓库状态 | 产物名 |
|---|---|
| 只有 tag `v0.0.1`、无新 commit | `controllergtnh-v0.0.1.jar` |
| tag 之后有 1 个 commit 且工作区脏 | `controllergtnh-v0.0.1-master.1+a7682b97e1-dirty.jar` |

`build/libs/` **不会清掉旧名字**，所以 `ls build/libs` 会同时看到两代产物。核对内容前一定先按
**当前 version 串**去 unzip 对应那个，否则会像我第一次那样验到过期 jar 里根本没有新类。
（`dirty` 后缀 = 有未提交改动；commit 之后会消失。）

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
