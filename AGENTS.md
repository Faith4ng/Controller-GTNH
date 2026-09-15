# Controller-GTNH — 会话操作约定

给 AI 会话看的短清单（pi 会把本文件拼进上下文）。做法与理由在 `docs/` 里，这里只写"谁拍板"。

## 版本号谁拍板

产物版本号钉在两个文件里：`gradle.properties` 的 `modVersion` 与 `build.gradle.kts` 的 `version`。
按语义化三档推进，**每档决定权不同**：

| 档 | 什么时候 | 谁定 | 执行 |
|---|---|---|---|
| patch | 一轮修复：改行为、修 bug，不动已承诺的操作契约 | 工具自动，不必问人 | `tools/handoff.sh`（自带 `bumpPatch`） |
| minor | 一轮定稿：布局定型，或新增/重做一块能感知到的能力，旧操作方式仍然有效 | **AI 全权**：自己判断、自己执行，在汇报里说明理由 | `tools/handoff.sh minor` / `./gradlew bumpMinor` |
| major | 破坏性变更：`controllergtnh.cfg` 项改名或删除导致旧配置失效、按键语义变到需要重新学、放弃某个基线（LWJGL2 或 lwjgl3ify 之一） | **AI 只能提议**，人类拍板 | `./gradlew bumpMajor -PhumanApproved` |

抬一位时低位的数字归零（0.5.15 + minor = 0.6.0）。`bumpMajor` 缺 `-PhumanApproved` 会失败且不改任何
文件：那道闸挡的是"没人点头就抬 major"。**不要绕过它，也不要替用户加这个参数。**

改这张表时，`docs/TOOLCHAIN.md` §四 的同一张表要一起改。

## 仓库约定

- git 提交由用户口令触发，本仓库的触发词是「commit」；tag 与 push 同样等人点头。
- 长构建（预计 >5 分钟）交回用户执行；本地删除只输出命令，不由助手执行。
- 文档直接描述当前状态，不做变更记录、不留"实现偏离说明"。
