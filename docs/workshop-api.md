# 注册新车间和建筑材料

每种车间用独立的 `ResourceLocation` 标识。IFN 负责在集成工厂范围内检查地板、矩形围墙、顶板、控制器和依赖。附属负责自己的设备行为、能耗、配方、面板和持久化。内置的四种车间与附属使用同一套结构定义。注册事件在通用设置阶段由 **模组事件总线** 投递，监听器应在模组构造器中注册，客户端与服务端使用相同的定义。

## 示例：无尘车间

下面使用示例命名空间 `example`。传入自有的方块注册对象即可。示例的地板、墙和顶板采用新材料。内部至少 3×3×2，控制器紧贴内墙，同厂需要弱电室，室内必须有一台过滤器。控制器和过滤器都应有方块实体。

~~~java
import com.covalent.ifn.api.workshop.*;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.IEventBus;

static void installRooms(IEventBus bus, Supplier<Block> controller, Supplier<Block> filter,
                         Supplier<Block> tile, Supplier<Block> panel) {
    bus.addListener((RegisterWorkshopsEvent event) -> {
        var floor = new WorkshopMaterials.Floor(ResourceLocation.parse("example:sealed"));
        var wall = new WorkshopMaterials.Wall(ResourceLocation.parse("example:filtered"));
        event.floor(tile.get(), floor);
        event.wall(panel.get(), wall);
        event.register(WorkshopType.builder(ResourceLocation.parse("example:dust_free"),
                        controller.get(), wall)
                .floors(floor).ceiling(wall).minimum(3, 3, 2)
                .requires(WorkshopRegistry.NETWORK)
                .devices(be -> be.getBlockState().is(filter.get()))
                .validate((level, room) -> !room.devices().isEmpty())
                .build());
    });
}
~~~

最小示例需要 5×5 地板和三层完整的墙，第三层中间的 3×3 空间铺满同材质顶板。放入过滤器和总控。拆掉顶板或弱电室后，复查时结构失效。游戏测试中的 [无尘车间](../src/loomGameTest/java/com/covalent/ifn/loom/WorkshopChecks.java)还要求嵌入设备室，且仅在测试源集中注册，不占用其他模组的名称。

## 材料和尺寸

- `WorkshopMaterials.Wall` 与 `Floor` 为独立的材质标识。新方块也可以继承 `WorkshopWallBlock` 或 `WorkshopFloorBlock`，在构造器中传入材质。已继承基类的方块无需再次映射。同一种材质可由多个外观方块实现。一个方块只允许映射到一种材质。
- `builder(id, controller, ...walls)` 的墙层顺序为**从内向外**。每层向外扩一格，四角和墙底都要完整。默认地板为 `STANDARD`，也可以用 `floors(a, b)` 允许两种地板混铺。顶板可选，使用 `ceiling(wall)` 后必须在可用高度上方铺满顶板。无顶板时连续完整墙层决定高度。
- `minimum(x, z, y)` 和 `maximum(x, z, y)` 是可用内部尺寸。默认至少 1×1×2。工厂上限为 96×96×16，墙体与顶板都要在厂内。`placement` 默认 `WALL`，还可选 `FLOOR_OR_WALL`、`ANY`。`controllers(n)` 设定同室控制器上限，默认一台。每种类型使用独立的带方块实体的控制器方块。重复 ID 或控制器会在注册时被拒绝。
- `requires(a, b)` 要求同厂同时存在两种有效车间。外层类型调用 `allowChildren()`，内层类型调用 `inside(parentId)` 才能按父子关系成型。内层全部墙体和顶板必须放在外层净空内，双方地板材质要求需要兼容。注册顺序不影响依赖解析，循环依赖不会成型。`devices` 根据方块实体选设备，`validate` 可追加只读条件。父子空间相交时，选择各自专用的设备，避免重复计算产能。

## 控制器如何判断可运行

附属控制器的方块实体可实现 `WorkshopControllerHost`，在 `bindWorkshop(BlockPos factoryPanel)` 中记下主面板坐标。绑定可能重复发生。每次准备工作前调用 `WorkshopRegistry.at(level, factoryPanel, worldPosition)` 确认当前快照有效。失效或卸载时返回空值。坐标仅用于查找，不能作为永久授权。`room.min()` 和 `max()` 包含最内层墙角，`contains` 只包含净空，`controllers` 和 `devices` 为当次扫描的位置快照。

扫描通常每 20 刻执行一次。使用纯函数做判定，避免强加载区块或在回调里递归查询工厂。大型组装间可用多层墙和最小尺寸约束，分级房间可共享材料并使用不同控制器和验证规则。特殊非矩形结构、独立于工厂的结构及超出厂区的结构尚需额外扫描器。

## 模拟处理机适配

在注册回调内调用 `WorkshopMachines.register(machineBlock, adapter)` 注册单方块处理机。适配器获得世界、机器物品副本、输入和输出两份只读 `Map<AEItemKey, Long>`。对照当前配方管理器核对所有物品、组件、数量、模具和副产物。无法确定真实产物时返回 `false`。仅适用于纯物品、确定性、单方块的处理过程。IFN 会在发布样板和实际执行前检查配方。适配器不得扣料或产生物品。

[网络提供者和网线](network-api.md) · [玩家建造指南](../src/main/resources/assets/ifn/ae2guide/_zh_cn/factory/workshops.md)
