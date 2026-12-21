# 给工厂局域网添加网络源和网线

在附属模组构造器中向 **本模组的 IEventBus** 添加 `RegisterNetworksEvent` 监听器。IFN 在通用设置的主线程阶段向各模组总线投递一次事件，客户端和服务端都要注册同一套方块。初始化完成后只读。相同方块可以同时提供两个角色，同一角色重复注册会报错。

## 最小示例

以下方法可以直接放进模组入口类。把自己的方块注册对象传进来，在监听器中调用 `get()`。测试用例另见 [WorkshopChecks](../src/loomGameTest/java/com/covalent/ifn/loom/WorkshopChecks.java)。

~~~java
import com.covalent.ifn.api.network.*;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.bus.api.IEventBus;

static void registerNetwork(IEventBus modBus, Supplier<Block> source, Supplier<Block> cable) {
    modBus.addListener((RegisterNetworksEvent event) -> {
        event.provider(source.get(), (level, pos, state) -> {
            if (level.hasNeighborSignal(pos)) return NetworkProvider.Supply.OFFLINE;
            return new NetworkProvider.Supply(512L, 32, Set.of(Direction.EAST));
        });
        event.transmitter(cable.get(), (state, side) ->
                state.getValue(BlockStateProperties.AXIS) == side.getAxis());
    });
}
~~~

示例网线要定义 `AXIS` 属性。横放为 X 轴时只接东西两面。把源架空，东侧接两段 X 轴网线，末端贴一只木桶。查看弱电面板或输入 `devices`，应当看到木桶。将中间一段转成 Z 轴，等工厂复查后木桶消失。转回并给源通红石信号，仍应离线。测试时避开地板、控制器和其他网络源，以免存在第二条通路。

## 角色与预算

- `NetworkProvider.supply` 返回额外转发槽、额外厂内频道和输出面。`Supply.allSides(0, 0)` 只提供接入点。`OFFLINE` 关闭源。额度非负，每个有效源每次扫描仅计一次，直接加入所属工厂的公共预算，即使该源还没接设备。交换机先对工厂路由器的基础槽数翻倍，再加附属贡献。总路由上限 4,200,000,000，频道上限 147,456。溢出时按上限处理。
- `NetworkTransmitter.connects` 描述物理端口，供方块模型与服务端扫描共用。所有开放面互通，线段之间要求相对的两个面均开放。实现 `enabled(Level, BlockPos, BlockState)` 可按供电或方块实体状态暂停整段传输。兼任两种角色的方块关闭源后仍可转发，如需总断路请同时关闭传输。
- 工厂地板、控制器和活跃网络源均可接通线路。传输者和提供者属于网络基础设施，均不领取终端 IP。末端按现有工厂设备规则取得地址和频道，闭环与多条路径不会重复计数。设备必须位于本厂有效作业范围内。默认 DHCP 用完主地址段后会按路由规模扩展，用户自定义地址池保持原样。
- 这两个接口服务于 IFN 厂内 LAN。它们不会自动创建 AE2 节点、传输 AE 电力、取得根服务器权限或跨越工厂边界。需要 AE2 服务的设备请另行接好相应的 AE2 节点。IFN 原生线缆可与附属线缆互通厂内数据，其 AE2 节点与附属线缆隔离。

## 查询与生命周期

在服务端世界线程调用 `NetworkRegistry.connection(level, pos)`，可获得活跃网络源或线段所连接的主面板坐标、总路由、已用路由、总频道和已用频道。离线时返回 `Optional.empty()`。`NetworkRegistry.provider(block)` 和 `transmitter(block)` 只查询注册信息，未注册时返回 `null`。

工厂通常每 20 刻刷新一次。支持普通方块和带方块实体的方块。普通方块先按区段调色板筛选，再遍历可能命中的厂内部分。实际连通关系来自本次扫描，不写入附属存档。回调应只读、快速，不要在回调中递归查询总线、请求加载区块或修改世界。`connects` 也会在客户端执行，只使用传入的方块状态。

[车间与材料注册](workshop-api.md) · [工厂使用手册](loomvm/production.md)
