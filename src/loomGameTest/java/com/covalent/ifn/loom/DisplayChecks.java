package com.covalent.ifn.loom;

import appeng.api.networking.GridFlags;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IGrid;
import appeng.core.definitions.AEBlocks;
import appeng.me.GridNode;
import com.covalent.ifn.display.DisplayFrame;
import com.covalent.ifn.display.DisplayHub;
import com.covalent.ifn.factory.ChannelGate;
import com.covalent.ifn.factory.FactoryBus;
import com.covalent.ifn.factory.FactoryMultiblock;
import com.covalent.ifn.registry.IfnAttachments;
import io.netty.buffer.Unpooled;
import java.io.IOException;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.neoforge.network.connection.ConnectionType;

import static com.covalent.ifn.registry.IfnBlocks.*;

final class DisplayChecks {
    static void run(GameTestHelper test) throws IOException {
        var level = test.getLevel();
        var port = test.absolutePos(new BlockPos(3, 2, 3));
        var screen = port.above();
        var facing = BlockStateProperties.HORIZONTAL_FACING;
        var panel = DISPLAY_PANEL.get().defaultBlockState().setValue(facing, Direction.NORTH);
        var hubBlock = DISPLAY_HUB.get().defaultBlockState().setValue(facing, Direction.NORTH);
        level.setBlockAndUpdate(port, hubBlock);
        level.setBlockAndUpdate(port.south(), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        for (int i = 0; i < 3; i++) level.setBlockAndUpdate(screen.east(i), panel);
        level.setBlockAndUpdate(screen.west(), panel.setValue(facing, Direction.SOUTH));
        var hub = (DisplayHub) level.getBlockEntity(port);

        var base = test.absolutePos(new BlockPos(8, 2, 8));
        var host = LoomGameFactory.build(test, base);
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++)
            level.setBlockAndUpdate(base.offset(x, -1, z), FACTORY_FLOOR.get().defaultBlockState());
        FactoryMultiblock.refresh(level, host.panel().getBlockPos());
        var largePort = base.offset(7, 0, 10);
        var first = largePort.west(6).above();
        level.setBlockAndUpdate(largePort, hubBlock);
        for (int x = 0; x < 14; x++) for (int y = 0; y < 7; y++)
            level.setBlockAndUpdate(first.offset(x, y, 0), panel);
        level.setBlockAndUpdate(largePort.south(), FACTORY_CABLE.get().defaultBlockState());
        level.setBlockAndUpdate(largePort.south(2), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        var large = (DisplayHub) level.getBlockEntity(largePort);

        test.runAtTickTime(60, () -> {
            test.assertTrue(hub.online() && hub.granted() == 7 && hub.input() == 1 && hub.width() == 3
                    && hub.height() == 1 && hub.topLeft().equals(screen.east(2)) && !hub.select(3),
                    "3x1 ad-hoc screen " + status(hub));
            test.assertTrue(GridHelper.getNodeHost(level, screen) == null
                    && GridHelper.getExposedNode(level, port, Direction.SOUTH) == hub.getGridNode()
                    && GridHelper.getExposedNode(level, port, Direction.NORTH) == null, "Rear port only");
            checkNodes(test, hub, 7);
            level.setBlockAndUpdate(screen.east(3), panel);
        });

        test.runAtTickTime(100, () -> {
            var bus = host.panel().bus();
            var member = bus.memberAt(largePort);
            var wire = GridHelper.getExposedNode(level, largePort.south(), Direction.NORTH);
            var supply = GridHelper.getExposedNode(level, largePort.south(2), Direction.NORTH);
            test.assertTrue(wire != null && supply != null && wire.getGrid() == large.getMainNode().getGrid()
                    && wire.getGrid() == supply.getGrid(), "Physical route hub -> cable -> energy " +
                    large.getGridNode().getConnectedSides() + " wire=" + (wire == null ? "missing" : wire.getConnectedSides())
                    + " supply=" + (supply == null ? "missing" : supply.getConnectedSides()));
            test.assertTrue(large.online() && large.granted() == 197 && large.width() == 14 && large.height() == 7
                    && large.topLeft().equals(first.east(13).above(6)) && member != null && member.channels() == 197
                    && !member.needsAddress() && member.address() == 0 && bus.memberAt(first) == null
                    && FactoryBus.atDevice(level, largePort) == bus, "Factory 14x7 " + status(large) + " " + member);
            checkNodes(test, large, 197);
            try {
                adapter(test, host, large);
            } catch (IOException error) {
                throw new IllegalStateException(error);
            }
            var saved = large.saveWithoutMetadata(level.registryAccess());
            var grid = large.getMainNode().getGrid();
            large.onChunkUnloaded();
            test.assertTrue(large.getGridNode() == null && !large.online() && count(grid) == 0,
                    "Display consumers leaked on unload");
            level.removeBlock(largePort, false);
            level.setBlockAndUpdate(largePort, hubBlock);
            level.getBlockEntity(largePort).loadWithComponents(saved, level.registryAccess());
        });

        test.runAtTickTime(120, () -> {
            checkNodes(test, hub, 9);
            test.assertTrue(hub.rectangular() && !hub.online() && hub.granted() < 9,
                    "Ad-hoc network must refuse 9/8 channels " + status(hub));
            level.removeBlock(screen.east(3), false);
            level.removeBlock(screen.east(2), false);
            level.setBlockAndUpdate(screen.above(), panel);
        });
        test.runAtTickTime(135, () -> {
            test.assertTrue(hub.panels() == 3 && !hub.rectangular() && !hub.online()
                    && hub.frame().equals(DisplayFrame.EMPTY), "L-shaped layout must stay dark " + status(hub));
            level.removeBlock(screen.above(), false);
        });
        test.runAtTickTime(195, () -> {
            checkNodes(test, hub, 5);
            test.assertTrue(hub.online() && hub.granted() == 5, "Recover after panel removal " + status(hub));
            hub.show(DisplayFrame.text("signal"));
            level.removeBlock(port.south(), false);
            var restored = (DisplayHub) level.getBlockEntity(largePort);
            test.assertTrue(restored.online() && restored.input() == 2 && restored.frame().equals(DisplayFrame.EMPTY),
                    "Persist HDMI choice only " + status(restored));
            checkNodes(test, restored, 197);
            level.removeBlock(first.offset(6, 3, 0), false);
        });
        test.runAtTickTime(235, () -> {
            test.assertTrue(!hub.online() && hub.frame().equals(DisplayFrame.EMPTY), "No image without power");
            var restored = (DisplayHub) level.getBlockEntity(largePort);
            test.assertTrue(!restored.online() && !restored.rectangular() && restored.panels() == 97
                    && host.panel().bus().memberAt(largePort).channels() == 195, "Detect interior hole");
            var grid = restored.getMainNode().getGrid();
            level.removeBlock(largePort, false);
            test.assertTrue(count(grid) == 0, "Display consumers leaked on removal");
            level.setBlockAndUpdate(port.south(), AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        });
        test.runAtTickTime(300, () -> {
            test.assertTrue(hub.online() && hub.frame().equals(DisplayFrame.EMPTY), "Clear a disconnected signal");
            test.assertTrue(host.panel().bus().memberAt(largePort) == null, "Release factory channels on removal");
            System.out.println("IFN_DISPLAY_OK adHoc=7/9/5 factory=197/195/0 HDMI=2 VRAM=36864 unload=ok");
            test.succeed();
        });
    }

    private static String status(DisplayHub hub) {
        return hub.width() + "x" + hub.height() + " " + hub.granted() + "/" + hub.factoryChannels()
                + " input=" + hub.input() + " topLeft=" + hub.topLeft().subtract(hub.getBlockPos())
                + " online=" + hub.online() + " powered=" + hub.getMainNode().isPowered()
                + " booted=" + hub.getMainNode().hasGridBooted();
    }

    private static int count(IGrid grid) {
        int n = 0;
        for (var node : grid.getMachineNodes(DisplayHub.class)) if (node.hasFlag(GridFlags.REQUIRE_CHANNEL)) n++;
        return n;
    }

    private static void checkNodes(GameTestHelper test, DisplayHub hub, int expected) {
        var grid = hub.getMainNode().getGrid();
        test.assertTrue(count(grid) == expected && hub.factoryChannels() == expected
                && !hub.getData(IfnAttachments.DEVICE_ADDRESS).present(), "Physical channel count " + status(hub));
        boolean forced = ChannelGate.isForced();
        try {
            ChannelGate.setForced(true);
            for (var node : grid.getMachineNodes(DisplayHub.class))
                test.assertTrue(!ChannelGate.addressEndpoint(node) && !ChannelGate.shouldDeny((GridNode) node),
                        "Display nodes cannot require an address");
        } finally {
            ChannelGate.setForced(forced);
        }
    }

    private static void adapter(GameTestHelper test, LoomMachine host, DisplayHub hub) throws IOException {
        var driver = host.router().display();
        var listing = driver.command(host, "list", false, name -> "");
        test.assertTrue(listing.contains("14x7") && listing.contains("197/197 online"), listing);
        try {
            driver.command(host, "write 1 forbidden", false, name -> "");
            test.fail("Read-only terminal wrote a display");
        } catch (IOException expected) {
            test.assertTrue(expected.getMessage().equals("E_PERM"), expected.getMessage());
        }
        driver.command(host, "write 1 Hello 世界", true, name -> "");
        test.assertTrue(hub.input() == 2 && hub.frame().text().equals("Hello 世界") && driver.used() == 12,
                "Count terminal VRAM in UTF-8 bytes");
        driver.command(host, "select 1 1", true, name -> "");
        test.assertTrue(hub.input() == 1 && hub.frame().equals(DisplayFrame.EMPTY), "HDMI 1 has no controller here");
        driver.command(host, "select 1 2", true, name -> "");
        test.assertTrue(hub.frame().text().equals("Hello 世界"), "HDMI 2 retains the last picture");
        String full = "汉字🚀ab".repeat(3072);
        driver.command(host, "load 1 frame.txt", true, name -> name.equals("frame.txt") ? full : "");
        test.assertTrue(driver.used() == 36 * 1024 && hub.frame().text().equals(full), "Load full UTF-8 framebuffer");
        try {
            driver.command(host, "load 1 large.txt", true, name -> full + "!");
            test.fail("Oversized image accepted");
        } catch (IOException expected) {
            test.assertTrue(expected.getMessage().startsWith("E_VRAM_FULL") && hub.frame().text().equals(full)
                    && driver.used() == 36 * 1024, "Overflow must preserve the previous frame");
        }
        var registries = test.getLevel().registryAccess();
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries, ConnectionType.NEOFORGE);
        try {
            var codec = ClientboundBlockEntityDataPacket.STREAM_CODEC;
            codec.encode(buf, ClientboundBlockEntityDataPacket.create(hub));
            var packet = codec.decode(buf);
            var copy = new DisplayHub(packet.getPos(), hub.getBlockState());
            copy.loadWithComponents(packet.getTag(), registries);
            test.assertTrue(!buf.isReadable() && copy.frame().equals(hub.frame()) && copy.input() == 2
                    && copy.online() && copy.topLeft().equals(hub.topLeft()) && copy.granted() == 197,
                    "36 KiB AE2 block update round trip");
        } finally {
            buf.release();
        }
    }
}
