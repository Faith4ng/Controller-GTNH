# 第三方组件（随包分发）

本项目自身是 MIT（见 `LICENSE`）。下面这些组件**以原样 jar 内嵌在发布的 mod jar 里**
（`META-INF/controllergtnh/`），不在游戏类路径上，由 `TransportClassLoader` 从嵌套 jar 载入。
之所以内嵌而不是作为普通依赖，是因为 JNA 不能重定位、也不能同进程放第二份
（`docs/findings-JNA.md`）。

| 组件 | 版本 | 许可证 | 位置 |
|---|---|---|---|
| [hid4java](https://github.com/gary-rowe/hid4java) | 0.8.0 | **MIT**（© 2014 Gary Rowe） | `META-INF/controllergtnh/lib/hid4java-0.8.0.jar` |
| [JNA](https://github.com/java-native-access/jna) | 5.16.0 | **Apache-2.0**（其自身为 `Apache-2.0 OR LGPL-2.1` 双许可，本项目择 Apache-2.0） | `META-INF/controllergtnh/lib/jna-5.16.0.jar` |

## 为什么要自己带上许可证文本

- **JNA** 的 jar 里自带 `META-INF/LICENSE`（内容为 `SPDX-License-Identifier: Apache-2.0 OR LGPL-2.1`
  与双许可说明）。我们**不重打包**这些 jar，所以那份文件原样保留在包内。
- **hid4java** 的 0.8.0 jar 里**没有任何许可证文件**，而 MIT 要求"再分发时随附版权声明与许可声明"。
  因此本项目额外携带 `META-INF/controllergtnh/LICENSE-hid4java.txt`（与上游 `LICENSE` 逐字一致），
  见本目录 `src/main/resources/...`。

## 未核实项（明确划界，别当成已确认）

- hid4java 的 jar 内还打包了 **hidapi 的原生二进制**（`win32-*/hidapi.dll`、`linux-*/libhidapi*.so`、
  `darwin-*/libhidapi.dylib`）。hid4java 的 POM 声明是 "All source code is under the MIT license"，
  但这些 `.dll`/`.so` 来自 hidapi 项目，**其许可证文件是否随二进制一同分发，本项目尚未核实**。
  发布前应确认（hidapi 通常是 BSD-3-Clause，但以实际 vendored 源码为准）。
- JNA 选择 Apache-2.0 分支是**本项目的选择**，不是上游强制；若将来要与其它 LGPL 组件统一，
  可以改选 LGPL-2.1 而不必改代码（JNA 是双许可）。
