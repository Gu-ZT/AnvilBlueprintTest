# AnvilBlueprintTest

本仓库在 Minecraft **26.4.1** 上独立试验铁砧工艺 `releases/26.1/1.6`（`e26b05837`）的蓝图语义。无需安装铁砧工艺。

- `blueprint` 是 Java 库，负责蓝图数据与世界操作，不注册模组内容。
- `test` 是 NeoForge 客户端测试模组，开发运行时同时加载两个模块。分发用测试模组 JAR 包含蓝图库和所需的 AnvilLib 模块。

使用 JDK 25，执行 `./gradlew build` 构建，执行 `./gradlew :test:runClient` 启动客户端。Windows 使用 `gradlew.bat`。存档目录为 `test/run-26.4.1/saves`。

项目原创代码与资源采用 [All Rights Reserved](LICENSE)。Gradle Wrapper 与第三方依赖保留各自的许可。

## 客户端试验

运行 `./gradlew :test:runClient`，新建开启命令的创造模式世界。执行 `/function anvilblueprinttest:kit` 领取结构磁盘、建筑杖、朝向标记方块、木桶、楼梯和盔甲架。

1. 搭一个不对称的样例，给木桶放入物品。主手拿结构磁盘，依次右击选区的两个角。潜行右击取消选区。选区由 AnvilLib SpaceSelect 绘制，写入成功后磁盘名称显示尺寸。
2. 把磁盘放到副手，主手拿建筑杖，右击目标表面。锚点是相邻格。再次右击可移动预览。青色轮廓表示可放置，红色表示阻挡，紫色表示实体，金色表示锚点和标记方块的正面。
3. 按 `R` 顺时针旋转、`M` 镜像、`Enter` 确认、`X` 取消、`U` 撤销最近一次放置。按键可在控制设置中修改。确认前在目标内放一块石头，可验证障碍复核。放置后向木桶加入物品，可验证撤销冲突保护。

测试只允许具有游戏管理员权限的创造模式玩家操作。磁盘指向该存档的 `blueprints/disks/<UUID>.nbt`；重新扫描会创建新文件，已复制的旧磁盘仍然有效。实验结束后可删除不再使用的测试存档。不要把测试磁盘当成跨存档文件使用。

`test` 使用 AnvilLib Registrum 注册物品、方块、磁盘编号组件与玩家附件。Network 传递有长度上限的预览和带版本号的按键，RPC 只向客户端发送结果和清理预览的通知。服务端根据自己的快照放置，不接受客户端上传的世界状态。GameTest 会用模拟玩家验证磁盘读写、过期确认拒绝、旋转放置和撤销；JUnit 验证预览与按键包的编解码。

## 交换与编辑蓝图

命令使用副手磁盘和**当前存档**下的 `blueprints/` 目录。路径只接受单个文件名，含空格或中文时请加双引号。只导入可信文件，蓝图可包含完整容器和实体数据。

```mcfunction
/blueprint save example.nbt
/blueprint load example.nbt
/blueprint load "测试结构.litematic"
/blueprint info
/blueprint replace 0 0 0 minecraft:stone
/blueprint replace 1 0 0 minecraft:oak_stairs[facing=east] all
```

`save` 不覆盖原文件。`load` 和 `replace` 会将结果写到新磁盘编号。`replace` 使用未旋转蓝图的局部坐标，原点是选区最小角。`all` 只替换与所选格完整状态相同的方块。`info` 给出尺寸、格数、实体数、计划刻数与前 12 种状态的格数。

## 快照与格式

`Blueprint` 保存局部方块、方块实体、非玩家实体和计划刻。方块按 Y、Z、X 排序，`replace` 按坐标或完整状态编辑副本，`counts` 返回格数。`BlueprintPlacement` 统一预览与放置的镜像、旋转和锚点。

`BlueprintNbt` 识别 `26.1` 的 `Name/Properties` 与 `26.4.1` 的 `id/properties`，保存 `anvilcraft:captured_at`、`anvilcraft:scheduled_ticks` 和 `anvilcraft:replaced_part`。多调色板结构读取第一组。`BlueprintFiles` 读取原始或 GZIP 压缩的 `.nbt`、`.litematic` 并导出当前版本 `.nbt`，不覆盖已有文件。最大选区 16×16×16，输入文件上限 2 MiB，NBT 读取预算 16 MiB。拒绝未知方块、越界位置、重复格及重叠的 Litematica 区域。原模组专属方块仍需相应注册表，不会被静默替换成空气。

`./gradlew :test:test` 在 NeoForge 的 JUnit 环境中验证公开 API。库的公开类型、构造器和方法使用 `///` Markdown Javadoc，每个类型独立成文件。命名、缩进和导入顺序参照铁砧工艺 `26.1` 的 `style.xml`，打包数组由原版 `PackedBitStorage` 解析。

## 服务端放置

在服务端主线程用 `BlueprintCapture.capture(level, first, last)` 扫描。`BlueprintPlan` 提供 `projection`、`obstructions`、`place`；`place` 成功后返回 `BlueprintUndo`。宿主应先校验玩家权限、距离和蓝图来源。实验策略只向空气写入，不扣除材料，不覆盖已有方块。装有物品的容器会复制内容，仅可用于受信任的创造模式测试。

`./gradlew :test:runGameTestServer` 使用独立测试世界验证木桶物品与旋转、放置前障碍复核、门的跨界补全、实体复制与撤销、方块和流体计划刻、方块实体类型错误时的整组回滚。撤销只影响本次写入的格子与实体，拒绝覆盖放置后已变更的方块和容器。它不回溯其他方块的后续变化或整个世界的时间。
