# AnvilBlueprintTest

本仓库在 Minecraft **26.4.1** 上独立试验铁砧工艺 `releases/26.1/1.6`（`e26b05837`）的蓝图语义。无需安装铁砧工艺。

- `blueprint` 是 Java 库，负责蓝图数据与世界操作，不注册模组内容。
- `test` 是 NeoForge 客户端测试模组，开发运行时同时加载两个模块。分发用测试模组 JAR 包含蓝图库和所需的 AnvilLib 模块。

使用 JDK 25，执行 `./gradlew build` 构建，执行 `./gradlew :test:runClient` 启动客户端。Windows 使用 `gradlew.bat`。存档目录为 `test/run-26.4.1/saves`。

项目原创代码与资源采用 [All Rights Reserved](LICENSE)。Gradle Wrapper 与第三方依赖保留各自的许可。

## 快照与格式

`Blueprint` 保存局部方块、方块实体、非玩家实体和计划刻。方块按 Y、Z、X 排序，`replace` 按坐标或完整状态编辑副本，`counts` 返回格数。`BlueprintPlacement` 统一预览与放置的镜像、旋转和锚点。

`BlueprintNbt` 识别 `26.1` 的 `Name/Properties` 与 `26.4.1` 的 `id/properties`，保存 `anvilcraft:captured_at`、`anvilcraft:scheduled_ticks` 和 `anvilcraft:replaced_part`。多调色板结构读取第一组。`BlueprintFiles` 读取压缩 `.nbt`、`.litematic` 并导出当前版本 `.nbt`，不覆盖已有文件。最大选区 16×16×16，压缩文件上限 2 MiB，NBT 读取预算 16 MiB。拒绝未知方块、越界位置、重复格及重叠的 Litematica 区域。原模组专属方块仍需相应注册表，不会被静默替换成空气。

`./gradlew :test:test` 在 NeoForge 的 JUnit 环境中验证公开 API。库的公开类型、构造器和方法使用 `///` Markdown Javadoc，每个类型独立成文件。命名、缩进和导入顺序参照铁砧工艺 `26.1` 的 `style.xml`，打包数组由原版 `PackedBitStorage` 解析。

## 服务端放置

在服务端主线程用 `BlueprintCapture.capture(level, first, last)` 扫描。`BlueprintPlan` 提供 `projection`、`obstructions`、`place`；`place` 成功后返回 `BlueprintUndo`。宿主应先校验玩家权限、距离和蓝图来源。实验策略只向空气写入，不扣除材料，不覆盖已有方块。装有物品的容器会复制内容，仅可用于受信任的创造模式测试。

`./gradlew :test:runGameTestServer` 使用独立测试世界验证木桶物品与旋转、放置前障碍复核、门的跨界补全、实体复制与撤销、方块和流体计划刻、方块实体类型错误时的整组回滚。撤销只影响本次写入的格子与实体，拒绝覆盖放置后已变更的方块和容器。它不回溯其他方块的后续变化或整个世界的时间。
