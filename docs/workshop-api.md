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

最小示例需要 5×5 地板和三层完整的墙，第三层中间的 3×3 空间用指定墙材、吊顶灯或冷排铺满。放入过滤器和总控。拆掉顶板或弱电室后，复查时结构失效。游戏测试中的 [无尘车间](../src/loomGameTest/java/com/covalent/ifn/loom/WorkshopChecks.java)还要求嵌入设备室，且仅在测试源集中注册，不占用其他模组的名称。

## 材料和尺寸

- `WorkshopMaterials.Wall` 与 `Floor` 为独立的材质标识。新方块也可以继承 `WorkshopWallBlock` 或 `WorkshopFloorBlock`，在构造器中传入材质。已继承基类的方块无需再次映射。同一种材质可由多个外观方块实现。一个方块只允许映射到一种材质。
- `builder(id, controller, ...walls)` 的墙层顺序为**从内向外**。每层向外扩一格，四角和墙底都要完整。默认地板为 `STANDARD`，也可以用 `floors(a, b)` 允许两种地板混铺。顶板可选，使用 `ceiling(wall)` 后必须在可用高度上方铺满顶板。无顶板时连续完整墙层决定高度。
- 用 `event.fixture(lamp.get(), WorkshopMaterials.LIGHT)` 注册吊顶灯，用 `event.fixture(fan.get(), WorkshopMaterials.FAN)` 注册风扇或冷排。可通过 `WorkshopRegistry.fixture(block)` 查询类别。顶板内部可混用这些设备和 `ceiling(wall)` 指定的墙材，也可全部用墙材封顶。外圈和侧墙仍按各层墙材检查，地板要求不变。未设置 `ceiling` 的车间仍可敞顶。
- `minimum(x, z, y)` 和 `maximum(x, z, y)` 是可用内部尺寸。默认至少 1×1×2。工厂上限为 96×96×16，墙体与顶板都要在厂内。`placement` 默认 `WALL`，还可选 `FLOOR_OR_WALL`、`ANY`。`controllers(n)` 设定同室控制器上限，默认一台。每种类型使用独立的带方块实体的控制器方块。重复 ID 或控制器会在注册时被拒绝。
- `requires(a, b)` 要求同厂同时存在两种有效车间。外层类型调用 `allowChildren()`，内层类型调用 `inside(parentId)` 才能按父子关系成型。内层全部墙体和顶板必须放在外层净空内，双方地板材质要求需要兼容。注册顺序不影响依赖解析，循环依赖不会成型。`devices` 根据方块实体选设备，`validate` 可追加只读条件。父子空间相交时，选择各自专用的设备，避免重复计算产能。

## 控制器如何判断可运行

附属控制器的方块实体可实现 `WorkshopControllerHost`，在 `bindWorkshop(BlockPos factoryPanel)` 中记下主面板坐标。绑定可能重复发生。每次准备工作前调用 `WorkshopRegistry.at(level, factoryPanel, worldPosition)` 确认当前快照有效。失效或卸载时返回空值。坐标仅用于查找，不能作为永久授权。`room.min()` 和 `max()` 包含最内层墙角，`contains` 只包含净空，`controllers` 和 `devices` 为当次扫描的位置快照。

扫描通常每 20 刻执行一次。使用纯函数做判定，避免强加载区块或在回调里递归查询工厂。大型组装间可用多层墙和最小尺寸约束，分级房间可共享材料并使用不同控制器和验证规则。特殊非矩形结构、独立于工厂的结构及超出厂区的结构尚需额外扫描器。

## 模拟处理机适配

在注册回调内调用 `WorkshopMachines.register(machineBlock, adapter)` 注册单方块处理机。适配器获得世界、机器物品副本、输入和输出两份只读 `Map<AEItemKey, Long>`。对照当前配方管理器核对所有物品、组件、数量、模具和副产物。无法确定真实产物时返回 `false`。仅适用于纯物品、确定性、单方块的处理过程。IFN 会在发布样板和实际执行前检查配方。适配器不得扣料或产生物品。

模拟处理车间只接本机样板。合成 CPU 选定真实输入和批量后，车间生成一次性任务票。任务绑定订单、控制器、槽位、样板、机器和实际原料。求解器根据目标行提交非负整数权重，车间只据此调整本批生产用时。适配器仍须独立验证配方，生产时按真实数量扣料并交付全部产物、模具和容器返还。求解器不能指定物品，也不能用较小的拟合值少交原料。

`WorkshopMachines.register` 与 `Adapter.matches` 的签名保持不变。内置熔炉、高炉、烟熏炉和切石机按实际投入件数计次。其他机器及通过 `register` 注册的适配器默认每次执行一张样板计一次。**适配器应保证一次匹配对应一次真实操作。** 如果设备每次消耗 2 个矿石、产出 3 份粉末，请只接受 2 进 3 出。拒绝把 64 次操作合并为 128 进 192 出的等比例样板，以免少计生产次数。

## 求解器数据

每个样板槽单独选择求解器。默认使用 `/os/lib/greedy.ls`，也可以选 `/os/lib/descent.ls` 或 `/home/` 下以 `.ls` 结尾的文件，路径全长最多 120 个字符。车间给独立运行的脚本提供只读任务数据和 `std/solver`。脚本提交一次后，车间验算并决定生产用时。填 `@ls` 可让具有本厂 root 权限的普通 LS 作业领取任务。适配器无需调用求解器或自行维护任务状态。

生成任务时，车间从本批实际投入出发，在同厂各车间发布的样板中为每个输入键选取首个主产物匹配的样板。最多向上展开一层，子配方执行次数为整批需求除以单次主产出后向上取整。若输入键也出现在本配方的输出中，或子配方的输入中包含该键或本配方的任意输出键，就跳过该分支。合并相同的 `AEKey`，跳过任何会使行数超过 81、数量超过无符号 128 位上限或引入非物品输入的分支。新增行只影响评分，不重复扣料。带数据组件、产生容器返还或同时出现在输入和输出中的键必须精确拟合。令 `scale` 为最大数量除以 1,000,000 后向上取整的值，各行目标为本行数量除以 `scale` 后向上取整的值。

`solver.read(t,key)` 返回文本，`solver.size(t)` 和 `solver.target(t,i)` 返回数值。下标从 0 开始。下表中每行的后缀 `0` 都可换成其他有效下标。

| 字段 | 含义 |
| --- | --- |
| `id`、`seed`、`deadline` | 本次任务票号、随机种子和截止游戏刻。 |
| `size`、`batch`、`scale` | 行数、本批实际操作次数和统一缩放值。 |
| `item0`、`qty0`、`target0`、`hard0` | 物品标识、原始数量、向上取整后的目标和硬约束标记。`hard0` 为 `1` 时该行必须精确匹配。 |
| `baselineSteps`、`ops` | 基准成本和算子效果及单价。 |
| `threshold`、`high` | 允许提交和享受完整加速的最低拟合百分比，分别为 80 和 95。 |
| `status`、`detail` | 普通 LS 作业查询状态和明细。评分后可读取基准成本、实际成本、绝对误差总和与用时。 |

`solver.commit(t,solution)` 的第二个参数是按行排列的十进制整数串，每行四个权重，全部以英文逗号分隔。末行联合权重为零。单个权重上限 1,000,000，整串最多 4,096 个 ASCII 字符。自动求解器收到 `QUEUED` 代表解已送验。普通 LS 作业收到 `OK` 才算验算通过，收到 `ERR_*` 需检查错误原因。领取与提交必须来自同一进程，跨进程提交返回 `ERR_OWNER`，订单变动返回 `ERR_STALE`。若有效订单在 1,200 刻内未得到合格解，则任务票超时，按基准 40 刻生产并记录 `ERR_EXPIRED`。失效的订单无法用旧票生产。

普通 LS 作业的 `solver.next`、`solver.read`、`solver.commit` 均要求本厂 root 权限，基础调用成本依次为 8、4、32。每台路由器最多同时保留 64 张活动票。已领取的手动票结束后，路由器还会临时保留最近 64 条回执，原进程可以继续查 `status` 和 `detail`。计分、示例和故障排查见下方玩家指南。

[网络提供者和网线](network-api.md) · [玩家建造指南](../src/main/resources/assets/ifn/ae2guide/_zh_cn/factory/workshops.md)
