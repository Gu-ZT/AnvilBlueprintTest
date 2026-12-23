---
name: debug-command-client-test
description: Run JVM game-client integration tests in debug mode, capture screenshots through the game API, and inspect FPS/runtime telemetry with JDB/JDI instead of Computer Use or GUI automation.
metadata:
  short-description: Debug client tests with screenshots and JDB telemetry
---

# Debug command-driven client testing

在用户要求“测试使用 debug 模式运行，然后执行命令测试”时使用本技能。测试必须由测试代码、游戏命令、JVM 调试连接和日志完成；**禁止使用 Computer Use、鼠标键盘自动化、截图识别或 GUI 操作来控制游戏**。

## 目标

- 让客户端和集成服务器真实启动，而不是只做静态编译或单元测试。
- 通过可重复的测试代码执行游戏命令并断言游戏状态。
- 通过 JVM debug socket 和 JDB/JDI 连接调试，而不是操作客户端窗口。
- 输出稳定、可检索的通过标记，失败时提供足够的日志和调试信息。

## 工作流程

### 1. 先检查项目和运行入口

确认以下内容后再改代码：

- 客户端测试 source set、Gradle 任务和 JDK 版本；
- 游戏目录、客户端日志位置和测试资源目录；
- 项目是否已经有测试驱动器、命令函数、GameTest 或协议测试；
- 运行任务是否支持 `--debug-jvm`，以及 debug socket 的实际端口和地址。

优先复用项目已有的测试设施，不要为了自动化测试引入 GUI 依赖或额外的桌面控制框架。

### 2. 编写命令驱动的测试代码

- 为每个场景建立独立的测试类或明确的步骤列表。
- 通过客户端测试代码取得集成服务器、玩家和世界对象，使用命令分发器、服务器命令源或项目已有的命令函数执行 `/function`、`/give`、`/setblock`、`/summon` 等命令。
- 需要验证命令时，同时通过游戏状态、实体、方块、物品、网络附件或服务端结果做断言；不要只依赖聊天文本。
- 每个步骤都应有“开始日志、动作、完成条件、超时处理和通过日志”。避免固定长时间 `sleep`，优先按 tick 轮询完成条件。
- 测试末尾只在所有断言通过后输出稳定标记，例如：

  ```text
  BLUEPRINT_CLIENT_TEST_PASS <scenario-id>
  ```

- 失败或超时时抛出明确异常，记录当前世界、玩家位置、步骤名称、版本号和必要的服务端状态。
- 涉及网络包、RPC、预览版本或撤销操作时，同时覆盖成功、过期/未知动作和回滚路径。

测试代码可以调用游戏命令，但不要要求用户在客户端聊天框手动输入命令；命令应由测试代码或受控的服务端命令入口执行。

### 3. 以 JVM debug 模式启动客户端

在仓库根目录使用项目实际的客户端测试任务。PowerShell 示例：

```powershell
Set-Location '<repo>'
$log = 'test/build/runclienttest-jvm-debug.log'
.\gradlew.bat :test:runClientTest --console=plain --debug --debug-jvm *> $log
```

- `--debug` 用于保留 Gradle 运行诊断；`--debug-jvm` 应使目标客户端 JVM 在启动后暂停等待调试器。
- 如果项目的任务名称不同，替换为实际任务；不要因为任务名称不同而退回 GUI 测试。
- 让 Gradle 任务在独立终端会话中运行，同时在另一个终端检查进程、端口和日志。
- 不要把 `--debug-jvm` 误用成 Gradle daemon 的调试选项；确认暂停的是游戏客户端 JVM。

### 4. 使用 JDB/JDI 连接并继续执行

先从 Java 进程命令行或 TCP 监听状态中取得真实的 JDWP 地址，不要盲信默认端口：

```powershell
Get-CimInstance Win32_Process |
    Where-Object {
        $_.Name -match 'java|javaw' -and
        $_.CommandLine -match 'jdwp'
    } |
    Select-Object ProcessId, CommandLine

Get-NetTCPConnection -State Listen -ErrorAction SilentlyContinue |
    Where-Object { $_.LocalPort -eq 5005 }
```

连接后先继续目标 JVM：

```powershell
jdb -connect 'com.sun.jdi.SocketAttach:hostname=::1,port=5005'
cont
```

地址、端口或 IPv4/IPv6 与示例不同时，以进程命令行和监听结果为准。需要定位故障时才设置断点或检查栈，例如 `stop in`、`stop at`、`threads`、`where`、`locals`、`print`、`next` 和 `cont`。调试完成后让 JDB 和 Gradle 会话正常退出，不要用 GUI 关闭客户端。

### 5. 获取游戏截图和运行时指标

截图必须由游戏自己的渲染 API 完成，不使用操作系统截图、桌面截图、Computer Use 或窗口抓取。测试代码在渲染线程调用 `net.minecraft.client.Screenshot`，需要稳定文件名时使用带 `forceName` 的重载：

```java
Minecraft minecraft = Minecraft.getInstance();
String name = "client-test-" + scenarioId + ".png";
Path screenshot = minecraft.gameDirectory.toPath().resolve("screenshots").resolve(name);

minecraft.execute(() -> Screenshot.grab(
    minecraft.gameDirectory,
    name,
    minecraft.gameRenderer.mainRenderTarget(),
    1,
    message -> LOGGER.info("SCREENSHOT_SAVED {}", screenshot)
));
```

- `Screenshot.grab(Minecraft, boolean)` 适合普通截图；需要测试断言和归档时优先使用 `Screenshot.grab(File, String, RenderTarget, int, Consumer<Component>)`，这样可以得到确定的 `screenshots/<name>` 路径。
- 截图写入使用异步 I/O。动作发出后按 tick 轮询 `Files.exists` 和 `Files.size`，确认文件非空后再输出 `SCREENSHOT_READY <absolute-path>`；不要立即假定文件已经写完。
- 截图前先通过代码等待世界、玩家和目标画面稳定；不要用键盘快捷键打开界面或让用户手动操作。
- 截图属于测试产物，默认留在 `build/` 或运行目录并加入忽略规则，不要把大 PNG 提交到 Git。需要检查图像时读取该本地文件或使用非交互式图像工具，不通过 GUI 控制游戏。

帧率和帧时间通过 JDB 在目标 JVM 中读取。Minecraft 26.4.1 的客户端对象提供 `Minecraft#getFps()` 和 `Minecraft#getFrameTimeNs()`；还可以读取 `Minecraft#getWindow().getWidth()` / `getHeight()` 等窗口指标。先让客户端运行足够时间，再在客户端渲染线程或 `Minecraft#getFps` 处设置临时断点：

```text
stop in net.minecraft.client.Minecraft.getFps
cont
threads
where
print this.getFps()
print this.getFrameTimeNs()
print this.getWindow().getWidth()
print this.getWindow().getHeight()
cont
```

如果当前 JDB 或映射不支持方法调用，改为在断点帧中读取字段（例如 `print fps`、`print this.frameTimeNs`），或者增加仅测试使用的 `ClientTestTelemetry` 探针，在渲染线程更新 `volatile` 的 `fps`、`frameTimeNs`、窗口宽高字段，再由 JDB `print` 这些字段。探针必须独立成顶层类，不要创建静态内部类。

JDB 暂停 JVM 会改变后续帧率，因此断点读到的是一个运行时快照，不能把暂停期间的数值当作性能样本。需要连续数据时，让测试探针每秒采样并记录 `FPS_SAMPLE fps=<n> frameTimeNs=<n>`，再使用 JDB 查看字段和调用栈；性能结论应基于断点前的采样窗口，而不是停顿后的单帧。
### 6. 验证结果

至少同时检查：

1. 客户端测试日志中存在唯一的 `*_PASS` 标记；
2. Gradle 输出中存在 `BUILD SUCCESSFUL`，并且没有测试异常、未处理的 `ERROR` 或超时；
3. 关键命令确实改变了预期的游戏状态；
4. debug 运行结束后没有残留本次启动的客户端进程或监听端口。

建议使用 PowerShell 检查日志：

```powershell
Select-String `
    -Path 'test/build/client-test/logs/latest.log' `
    -Pattern 'PASS|FAIL|Exception|ERROR|timeout|超时'
```

日志中的开发环境警告（例如依赖库的 reference map 缺失）只有在不影响测试结果时才可记录为已知警告；不能用警告掩盖测试失败。

### 7. 失败处理和清理

- 若测试超时，先读取测试日志、Gradle 日志和 JDB 栈，再停止本次启动的进程。
- 只终止本次通过 JDWP 命令行识别出的目标进程，不要按端口或名称误杀其他 Java/Minecraft 进程。
- 修复代码后重新编译并重复完整流程；不要只在已经运行的 JVM 上假设热修改生效。
- 保留有助于复现的测试日志路径，但不要把 `build/` 生成物或大日志提交到 Git。

### 8. 代码质量和仓库操作

遵守项目已有的命名、格式、Javadoc、模块边界和注册表规范。完成修改后至少执行：

```powershell
.\gradlew.bat <compile-task> <test-task> --console=plain
git diff --check
git status --short --branch
```

如果项目明确要求每轮提交并推送，使用项目指定的提交身份和远程分支执行；否则不要自行推送到远程。最终报告运行命令、JDB 连接方式、通过标记、失败检查结果、提交哈希和工作区状态。

## 明确禁止

- 不使用 `mcp__cua_repl`、Computer Use、鼠标点击、键盘宏、截图/OCR 或客户端 GUI 来完成测试控制。
- 不把“手动打开客户端并输入命令”当作自动化测试；命令必须由测试代码、服务端命令入口或受控调试连接执行。
- 不仅凭“窗口看起来正常”判断成功；必须有日志标记和程序化断言。
- 不在没有确认目标进程和路径的情况下批量结束 Java 进程、删除存档或修改其他项目文件。
