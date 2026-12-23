# AnvilBlueprintTest

本仓库在 Minecraft **26.4.1** 上独立试验铁砧工艺 `releases/26.1/1.6`（`e26b05837`）的蓝图语义。无需安装铁砧工艺。

- `blueprint` 是 Java 库，负责蓝图数据与世界操作，不注册模组内容。
- `test` 是 NeoForge 客户端测试模组，开发运行时同时加载两个模块。分发用测试模组 JAR 包含蓝图库和所需的 AnvilLib 模块。

使用 JDK 25，执行 `./gradlew build` 构建，执行 `./gradlew :test:runClient` 启动客户端。Windows 使用 `gradlew.bat`。存档目录为 `test/run-26.4.1/saves`。

项目原创代码与资源采用 [All Rights Reserved](LICENSE)。Gradle Wrapper 与第三方依赖保留各自的许可。
