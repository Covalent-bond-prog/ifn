package com.covalent.ifn.loom;

import com.covalent.ifn.menu.FactoryLoomShellMenu;
import com.covalent.ifn.net.DeviceAddress;
import com.covalent.ifn.registry.IfnBlocks;
import com.google.gson.Gson;
import java.io.IOException;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

final class ProductionChecks {
    private ProductionChecks() {}
    private interface Action { void run() throws IOException; }
    private static void at(GameTestHelper test, int tick, Action action) {
        test.runAtTickTime(tick, () -> {
            try { action.run(); } catch (IOException e) { throw new IllegalStateException("tick " + tick + " " + e.getMessage(),e); }
        });
    }
    static void crafting(GameTestHelper test) throws IOException {
        var level = test.getLevel();
        var host = LoomGameFactory.build(test,test.absolutePos(new BlockPos(7,2,1)));
        var peer = LoomGameFactory.build(test,test.absolutePos(new BlockPos(1,2,1)));
        host.memorySlot().cardInventory().setItemDirect(0,com.covalent.ifn.registry.IfnItems.MEMORY_CARD_16K.get().getDefaultInstance());
        var player = FakePlayerFactory.getMinecraft(level);
        var owner = player.getUUID();
        LoomMachine.recordOwner(level,host.panel().machine(),owner);
        var root = host.router().getBlockPos();
        var drive = root.north();
        level.setBlockAndUpdate(drive,appeng.core.definitions.AEBlocks.DRIVE.block().defaultBlockState());
        level.setBlockAndUpdate(drive.above(),appeng.core.definitions.AEBlocks.CREATIVE_ENERGY_CELL.block().defaultBlockState());
        level.setBlockAndUpdate(drive.east(),appeng.core.definitions.AEBlocks.CRAFTING_STORAGE_1K.block().defaultBlockState());
        level.setBlockAndUpdate(drive.west(),IfnBlocks.ROOT_CONTROLLER_UNIT.get().defaultBlockState());
        var authority = (com.covalent.ifn.block.RootControllerUnitBlockEntity) level.getBlockEntity(drive.west());
        int ip = authority.subnet() + 2;
        var machines = new java.util.ArrayList<>(java.util.List.of(drive,root,drive.east(),drive.above(),peer.router().getBlockPos()));
        for (int x = 2; x <= 6; x++) {
            var link = drive.west(x);
            level.setBlockAndUpdate(link,appeng.core.definitions.AEBlocks.DRIVE.block().defaultBlockState());
            machines.add(link);
        }
        for (var pos : machines) {
            var device = level.getBlockEntity(pos);
            long mac = com.covalent.ifn.net.NetworkIdentity.mac(device);
            test.assertTrue(authority.lease(mac,ip),"Static lease");
            device.setData(com.covalent.ifn.registry.IfnAttachments.DEVICE_ADDRESS,
                    new DeviceAddress(ip,authority.prefixLength(),authority.gatewayOf(ip),mac));
            ip++;
        }
        var driveEntity = (appeng.blockentity.storage.DriveBlockEntity) level.getBlockEntity(drive);
        driveEntity.getInternalInventory().setItemDirect(0,appeng.core.definitions.AEItems.ITEM_CELL_1K.stack());
        var cable = root.south(2);
        var a = cable.south();
        var b = a.above();
        level.setBlockAndUpdate(cable.above(),IfnBlocks.FACTORY_CABLE.get().defaultBlockState());
        level.setBlockAndUpdate(a,Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(b,Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(cable,IfnBlocks.FACTORY_CABLE.get().defaultBlockState());
        var assembler = cable.above().east();
        level.setBlockAndUpdate(assembler, IfnBlocks.SEQUENCE.get(com.covalent.ifn.sequence.SequenceBlock.Kind.BASIC).get().defaultBlockState());
        var machine = (com.covalent.ifn.sequence.SequenceMachine)level.getBlockEntity(assembler);
        machine.configure(0);
        machine.configure(1);
        machine.receiveEnergy(30000,false);
        test.assertTrue(machine.ready(),"BASIC faces");
        var recovery = com.covalent.ifn.storage.OrderRecoveryCell.pack(
                appeng.api.stacks.AEFluidKey.of(net.minecraft.world.level.material.Fluids.WATER),Long.MAX_VALUE);
        var port = machine.port(net.minecraft.core.Direction.DOWN);
        test.assertTrue(!port.isItemValid(0,recovery) && port.insertItem(0,recovery,true)==recovery
                && port.insertItem(0,recovery,false)==recovery && machine.insertStep(1,recovery,1,true)==recovery
                && machine.insertStep(1,recovery,1,false)==recovery && machine.available()==0
                && recovery.get(appeng.api.ids.AEComponents.STORAGE_CELL_INV).getFirst().amount()==Long.MAX_VALUE,
                "A recovery cell with stored fluid must never be used as program data");
        for (var pos : java.util.List.of(a,b)) level.getBlockEntity(pos).getPersistentData().putBoolean(com.covalent.ifn.compat.ThermalChecks.FIXTURE,true);
        host.panel().invalidateBus();
        var bus = host.panel().bus();
        var input = (Container) level.getBlockEntity(a);
        var output = (Container) level.getBlockEntity(b);
        input.setItem(0,new ItemStack(Items.GLASS,2));
        String src = DeviceAddress.text(bus.memberAt(a).address()), dst = DeviceAddress.text(bus.memberAt(b).address());
        var vol = host.mount("/").volume();
        vol.save("/home/glass.loom",vol.read("/os/lib/glass.loom").replace("192.168.0.7",src));
        vol.save("/home/job.ls","""
                import "std/transfer" as tx;
                const glass = "minecraft:glass";
                craft glass x 1 timeout 2400;
                supply bind("ip:%s").one().input with glass x 1 timeout 1200;
                let fe = tx.energy("%s/up", "%s/up", 20);
                let water = tx.fluid("%s/down", "%s/down", "minecraft:water", 22);
                return fe + water;
                """.formatted(dst,src,dst,src,dst));
        vol.save("/home/rod.ls","""
                import "std/sequence" as sq;
                const m = bind("ip:%s").one();
                if (sq.faces(m) != 2 || sq.physical(m, "down") != 1) { return 1; }
                sq.put(m, "alpha", "minecraft:copper_ingot");
                sq.put(m, "beta", "minecraft:redstone");
                wait(sq.available(m, 1) > 0, 1200);
                if (sq.available(m, "alpha") != 1 || sq.available(m, 2) != 0) { return 2; }
                sq.take(m, "alpha", "minecraft:lightning_rod");
                if (sq.available(m, 1) != 0) { return 3; }
                return 42;
                """.formatted(DeviceAddress.text(bus.memberAt(assembler).address())));
        var kernel = host.router().kernel();
        var provider = host.router().loom();
        int[] ids = new int[3];
        at(test,150,() -> {
            test.assertTrue(host.status().ready() && peer.status().ready(), "Both factories formed " + host.status() + peer.status() + host.panel().power().status());
            var grid = host.mainGrid();
            var node = (appeng.me.GridNode) host.router().getMainNode().getNode();
            test.assertTrue(grid != null && !grid.getCraftingService().getCpus().isEmpty(),"Powered ME network with crafting CPU " + grid
                    + " power=" + node.isPowered() + " channel=" + node.meetsChannelRequirements() + " connections=" + node.getInWorldConnections().keySet()
                    + " protocol=" + com.covalent.ifn.factory.ChannelGate.reason(node));
            test.assertTrue(peer.mainGrid()==grid,"Peer grid");
            var remote = peer.router().services();
            var config = peer.router().scriptNetwork();
            remote.command(peer,"start httpd",owner,true);
            peer.mount("/").volume().save("/home/index.html","shift 42");
            String endpoint = DeviceAddress.text(peer.router().getData(com.covalent.ifn.registry.IfnAttachments.DEVICE_ADDRESS).address());
            String rule = host.panel().machine()+" httpd 1 get";
            for (int pass = 0; pass < 2; pass++) {
                try {
                    host.router().services().request(host,endpoint,"httpd","get","/");
                    test.fail("Remote read without a firewall rule");
                } catch (IOException denied) { test.assertTrue(denied.getMessage().equals("E_FIREWALL"),"Remote ACL " + denied.getMessage()); }
                if (pass == 0) {
                    config.configure("firewall","allow " + rule,peer,true);
                    test.assertTrue(host.router().services().request(host,endpoint,"httpd","get","/").equals("shift 42"),"Routed read");
                    config.configure("firewall","deny " + rule,peer,true);
                }
            }
            long amount = grid.getStorageService().getInventory().insert(appeng.api.stacks.AEItemKey.of(Items.SAND),2,
                    appeng.api.config.Actionable.MODULATE,appeng.api.networking.security.IActionSource.ofMachine(host.router()));
            test.assertTrue(amount==2,"ME drive accepts sand");
            for (var item : java.util.List.of(Items.COPPER_INGOT,Items.REDSTONE)) {
                long stored = grid.getStorageService().getInventory().insert(appeng.api.stacks.AEItemKey.of(item),1,
                        appeng.api.config.Actionable.MODULATE,appeng.api.networking.security.IActionSource.ofMachine(host.router()));
                test.assertTrue(stored==1,"ME sequence inputs");
            }
            provider.publish(host,"/home/glass.loom",player);
            ids[0] = kernel.submit(host,"/home/job.ls","/bin/job.exl",owner,()->false);
        });
        at(test,350,() -> {
            String result = ScriptJobs.status(host,Integer.toString(ids[0]),false,owner,true);
            test.assertTrue(result.contains("DONE K0") && provider.status().contains("online minecraft:glass"),"Publish + compile " + result + provider.status());
            ids[1] = kernel.submit(host,"/bin/job.exl",null,owner,()->false);
        });
        for (int t = 1500; t <= 9000; t += 1500) at(test,t,()->LoomGameFactory.supplyPower(host));
        at(test,3100,() -> {
            test.assertTrue(host.status().ready(), "Factory state " + host.status() + host.panel().power().status());
            ids[2]=kernel.submit(host,"/home/rod.ls",null,owner,()->false);
        });
        at(test,9600,() -> {
            var result = ScriptJobs.status(host,Integer.toString(ids[1]),false,owner,true);
            test.assertTrue(result.contains("DONE K0 exit=42") && input.countItem(Items.SAND)==1 && input.countItem(Items.GLASS)==1
                    && output.countItem(Items.GLASS)==1,"ME order and transfer " + result + " " + provider.status() + " " + kernel.status());
            var energy = net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK;
            var fluids = net.neoforged.neoforge.capabilities.Capabilities.FluidHandler.BLOCK;
            test.assertTrue(level.getCapability(energy,a,net.minecraft.core.Direction.UP).getEnergyStored()==105
                    && level.getCapability(energy,b,net.minecraft.core.Direction.UP).getEnergyStored()==145,"FE balance");
            test.assertTrue(level.getCapability(fluids,a,net.minecraft.core.Direction.DOWN).getFluidInTank(0).getAmount()==728
                    && level.getCapability(fluids,b,net.minecraft.core.Direction.DOWN).getFluidInTank(0).getAmount()==772,"Water balance");
            var sequence = ScriptJobs.status(host,Integer.toString(ids[2]),false,owner,true);
            var stock = host.mainGrid().getStorageService().getCachedInventory();
            test.assertTrue(sequence.contains("DONE K0 exit=42") && stock.get(appeng.api.stacks.AEItemKey.of(Items.LIGHTNING_ROD))==1,
                    "Sequence to ME " + sequence + " " + kernel.status());
            System.out.println("IFN_NATIVE_AE2_OK sequence=true firewall=true available=true " + kernel.status());
            test.succeed();
        });
    }

    static void industry(GameTestHelper test) throws IOException {
        var level = test.getLevel();
        var host = LoomGameFactory.build(test, test.absolutePos(new BlockPos(1,2,1)));
        host.memorySlot().cardInventory().setItemDirect(0,com.covalent.ifn.registry.IfnItems.MEMORY_CARD_16K.get().getDefaultInstance());
        var owner = UUID.randomUUID();
        LoomMachine.recordOwner(level, host.panel().machine(), owner);
        var cable = host.router().getBlockPos().south(2);
        var a = cable.south();
        var b = cable.above();
        level.setBlockAndUpdate(a, Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(b, Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(cable, IfnBlocks.FACTORY_CABLE.get().defaultBlockState());
        host.panel().invalidateBus();
        var bus = host.panel().bus();
        var source = (Container) level.getBlockEntity(a);
        var dest = (Container) level.getBlockEntity(b);
        source.setItem(0, new ItemStack(Items.COPPER_INGOT, 1));
        source.setItem(1, new ItemStack(Items.COPPER_INGOT, 5));
        var disk = host.mount("/").volume();
        disk.save("/home/plant.ls", """
                const copper = "minecraft:copper_ingot";
                let visits = 0;
                for (const d of bindAll("type:minecraft:barrel")) {
                    if (!d.online()) { continue; }
                    visits++;
                }
                const outlet = bind("ip:%s").one().output;
                const inlet = bind("ip:%s").one().input;
                wait(outlet.count(copper) == 6, 500);
                const max: u128 = 340282366920938463463374607431768211455;
                const high = io.ubigint("18446744073709551616");
                if (max / io.u128(high) != io.u128("18446744073709551615")) { return 5; }
                try { let overflow = max + 1; return 6; } catch (e) { if (e != "E_RANGE") { return 7; } }
                io outlet to inlet with copper x io.i128(3) timeout 500;
                try { io outlet to inlet with copper x io.bigint("-10") timeout 10; return 8; }
                catch (e) { if (e != "E_RANGE") { return 9; } }
                try { wait(false, 1); } catch (e) { visits += 10; }
                try { io outlet to inlet with copper x 1 timeout 0; } catch (e) { visits += 10; }
                try { supply inlet with copper x 1 timeout 1; } catch (e) { visits += 10; }
                try { craft copper x 1 timeout 1; } catch (e) { visits += 10; }
                if (time.tick() <= 0 || resource.kind("minecraft:water") != "fluid") { return 1; }
                return math.min(math.max(visits, 5), math.abs(-60));
                """.formatted(DeviceAddress.text(bus.memberAt(a).address()),DeviceAddress.text(bus.memberAt(b).address())));
        var kernel = host.router().kernel();
        disk.save("/home/wide.ls", """
                const outlet = bind("ip:%s").one().output;
                const inlet = bind("ip:%s").one().input;
                const amount = io.ubigint("340282366920938463463374607431768211456");
                try { io outlet to inlet with "minecraft:copper_ingot" x amount timeout 50; }
                catch (e) { return 42; }
                return 0;
                """.formatted(DeviceAddress.text(bus.memberAt(a).address()),DeviceAddress.text(bus.memberAt(b).address())));
        int compiler = kernel.submit(host,"/home/plant.ls","/bin/plant.exl",owner,()->false);
        int[] job = new int[1];
        at(test,300,() -> {
            var result = ScriptJobs.status(host,Integer.toString(compiler),false,owner,true);
            test.assertTrue(result.contains("DONE K0"),"Industrial LS " + result);
            job[0] = kernel.submit(host,"/bin/plant.exl",null,owner,()->false);
        });
        for (int t = 2000; t < 8000; t += 2000) at(test,t,()->LoomGameFactory.supplyPower(host));
        at(test,8100,() -> {
            var result = ScriptJobs.status(host,Integer.toString(job[0]),false,owner,true);
            test.assertTrue(result.contains("DONE K0 exit=42") && source.getItem(0).isEmpty()
                    && source.getItem(1).getCount()==3 && dest.getItem(0).getCount()==3,
                    "Industrial EXL " + result + " barrel=" + dest.getItem(0).getCount() + " " + kernel.status());
            job[0]=kernel.submit(host,"/home/wide.ls",null,owner,()->false);
        });
        at(test,11300,() -> {
            var result = ScriptJobs.status(host,Integer.toString(job[0]),false,owner,true);
            test.assertTrue(result.contains("DONE K0 exit=42") && source.countItem(Items.COPPER_INGOT)==0
                    && dest.countItem(Items.COPPER_INGOT)==6,"Wide transfer must move available stock then time out " + result);
            System.out.println("IFN_INDUSTRIAL_EXL_OK wide=true " + kernel.status());
            test.succeed();
        });
    }

    static void arguments(GameTestHelper test) throws IOException {
        var level = test.getLevel();
        var host = LoomGameFactory.build(test, test.absolutePos(new BlockPos(1, 2, 1)));
        host.memorySlot().cardInventory().setItemDirect(0, com.covalent.ifn.registry.IfnItems.MEMORY_CARD_16K.get().getDefaultInstance());
        var player = FakePlayerFactory.getMinecraft(level);
        player.setPos(host.router().getBlockPos().getCenter());
        var owner = player.getUUID();
        LoomMachine.recordOwner(level, host.panel().machine(), owner);
        LoomLogin.set(host, player, UUID.randomUUID().toString());
        var disk = host.mount("/").volume();
        disk.save("/home/args.ls", """
                import "std/process" as proc;
                if (proc.argv(0) != "/bin/args.exl") { return 5; }
                print proc.cwd();
                if (proc.argc() != 4) { return 1; }
                if (proc.argv(1) != "line one") { return 2; }
                if (proc.argv(2) != "") { return 3; }
                if (proc.argv(3) != "工厂") { return 4; }
                return 42;
                """);
        disk.save("/home/report log.js", "console.log('old name', mpm.call('std/process.argc'));");
        disk.save("/home/mail.js", "console.log('passed', mpm.call('std/process.argv', 1));");
        var shell = new FactoryLoomShellMenu(FactoryLoomShellMenu.TYPE, 4, player.getInventory(), host.router());
        var json = new Gson();
        at(test, 250, () -> shell.receiveClientAction("line", json.toJson("cd /home")));
        at(test, 255, () -> shell.receiveClientAction("line", json.toJson("lsc args.ls -o /bin/args.exl")));
        at(test, 500, () -> {
            var log = ScriptJobs.status(host,"",false,owner,true);
            test.assertTrue(host.mount("/").volume().read("/bin/args.exl") != null, "Compile process library " + log);
            shell.receiveClientAction("line", json.toJson("args 'line one' '' 工厂"));
        });
        at(test, 505, () -> shell.receiveClientAction("line", json.toJson("cd /")));
        at(test, 510, () -> shell.receiveClientAction("line", json.toJson("run /home/report log.js")));
        at(test, 900, () -> shell.receiveClientAction("line", json.toJson("run /home/mail.js -- publish")));
        at(test, 1050, () -> shell.receiveClientAction("line", json.toJson("which args")));
        at(test, 1055, () -> {
            test.assertTrue(shell.output.endsWith("/bin/args.exl"), "which EXL " + shell.output);
            shell.removed(player);
        });
        for (int tick = 2000; tick < 8000; tick += 2000) at(test, tick, () -> LoomGameFactory.supplyPower(host));
        at(test, 8000, () -> {
            var log = ScriptJobs.status(host,"",false,owner,true);
            test.assertTrue(log.contains("old name 1") && log.contains("passed publish") && log.contains("DONE K0 exit=42")
                    && log.contains("/bin/args.exl /home") && ScriptJobs.reservedBytes(host) == 0, "Shell to K0 arguments " + log);
            System.out.println("IFN_PROCESS_ARGUMENTS_OK");
            test.succeed();
        });
    }

    static void scriptFiles(GameTestHelper test) throws IOException {
        var host = LoomGameFactory.build(test, test.absolutePos(new BlockPos(1, 2, 1)));
        host.memorySlot().cardInventory().setItemDirect(0, com.covalent.ifn.registry.IfnItems.MEMORY_CARD_16K.get().getDefaultInstance());
        host.drive().getInternalInventory().setItemDirect(1, LoomGameFactory.formatDisk(test));
        UUID owner = UUID.randomUUID();
        LoomMachine.recordOwner(test.getLevel(), host.panel().machine(), owner);
        var disk = host.mount("/").volume();
        disk.save("/home/report.ls", """
                import "std/fs" as files;
                import "std/process" as proc;
                if (proc.argc() != 2) { return 6; }
                files.mkdir(proc.argv(1));
                files.write("/home/notes", "工厂");
                files.copy("/home/notes", "/home/tmp");
                files.move("/home/tmp", "/data/reports/shift/report");
                files.remove("/home/notes");
                if (!files.isDir("/data/reports/shift")) { return 7; }
                if (files.size("/data/reports/shift/report") != 6) { return 8; }
                if (files.read("/data/reports/shift/report") != "工厂") { return 9; }
                return 42;
                """);
        int[] job = new int[1];
        at(test, 300, () -> job[0] = host.router().kernel().submit(host, "/home/report.ls", null, owner, () -> false,
                new ScriptJobs.Invocation("/", java.util.List.of("/data/reports/shift"))));
        for (int tick = 2000; tick < 8000; tick += 2000) at(test, tick, () -> LoomGameFactory.supplyPower(host));
        at(test, 8000, () -> {
            var log = ScriptJobs.status(host, Integer.toString(job[0]), false, owner, true);
            var boot = host.mount("/").volume();
            var data = host.mount("/data").volume();
            test.assertTrue(log.contains("DONE K0 exit=42") && data.isDirectory("/reports/shift")
                    && boot.read("/home/tmp") == null && boot.read("/home/notes") == null
                    && "工厂".equals(data.read("/reports/shift/report")), "LS file operations " + log);
            System.out.println("IFN_SCRIPT_FILES_OK " + log);
            test.succeed();
        });
    }

    static void services(GameTestHelper test) throws IOException {
        var level = test.getLevel();
        var host = LoomGameFactory.build(test,test.absolutePos(new BlockPos(1,2,1)));
        host.memorySlot().cardInventory().setItemDirect(0,com.covalent.ifn.registry.IfnItems.MEMORY_CARD_16K.get().getDefaultInstance());
        UUID owner = UUID.randomUUID(), other = UUID.randomUUID();
        LoomMachine.recordOwner(level,host.panel().machine(),owner);
        var router = host.router();
        var services = router.services();
        var kernel = router.kernel();
        var volume = host.mount("/").volume();
        volume.save("/home/index.html","<h1>LoomOS</h1>");
        volume.save("/home/service.js","""
                mpm.call('std/net.listen','line');
                let value = '';
                while (value === '') { sleep(4); value = mpm.call('std/net.receive'); }
                mpm.call('std/fs.write','/home/out',value);
                while(true) { sleep(40); }
                """);
        volume.save("/home/client.ls","""
                import "std/net" as net;
                import "std/fs" as files;
                print net.send("localhost", "line", files.read("/home/index.html"));
                return 42;
                """);
        volume.save("/home/mail.js","""
                let pid = mpm.call('std/process.pid');
                mpm.call('std/process.send',pid,'local');
                let s = mpm.call('std/process.receive');
                console.log(s,mpm.call('std/process.sender') === pid);
                """);
        try { services.command(host,"start httpd",other,false); test.fail("Non-owner service start"); }
        catch (IOException denied) { test.assertTrue(denied.getMessage().equals("E_PERM"),"Service access"); }
        services.command(host,"enable line /home/service.js",owner,true);
        services.command(host,"enable httpd",owner,true);
        var saved = services.save();
        services.load(saved);
        test.assertTrue(services.active("httpd") && services.command(host,"list",owner,true).contains("line STOP enabled"),"Enable persistence");
        test.assertTrue(services.request(host,"localhost","httpd","get","/").equals("<h1>LoomOS</h1>"),"Read-only HTTP");
        services.command(host,"stop network",owner,true);
        test.assertTrue(!services.active("httpd") && !services.active("sshd"),"Stopped network");
        try { services.request(host,"localhost","httpd","get","/"); test.fail("Stopped service replied"); }
        catch (IOException expected) { test.assertTrue(expected.getMessage().startsWith("E_SERVICE_OFFLINE"),"Service error"); }
        services.command(host,"restart network",owner,true);
        services.command(host,"start gitd",owner,true);
        var init = MpmRegistry.current().tools().get("git.init");
        MpmRegistry.invoke(init,true,MpmRegistry.context(host),java.util.List.of("/home"));
        test.assertTrue(services.request(host,"localhost","gitd","log","/home").isEmpty(),"Git service");
        var commit = MpmRegistry.current().tools().get("git.commit");
        MpmRegistry.invoke(commit,true,MpmRegistry.context(host),java.util.List.of("/home/index.html","first report"));
        test.assertTrue(services.request(host,"localhost","gitd","log","/home").contains("first report"),"Committed git history");
        services.command(host,"start dfsd",owner,true);
        var ip = StorageChecks.verify(test,host);
        MpmRegistry.invoke(MpmRegistry.current().tools().get("dfs.write"),true,MpmRegistry.context(host),java.util.List.of(ip,"/report","done"));
        test.assertTrue(services.request(host,"localhost","dfsd","read",ip + "/report").equals("done"),"DFS service read");
        services.command(host,"stop storage",owner,true);
        test.assertTrue(!services.active("dfsd") && !services.active("gitd"),"Storage dependencies");
        services.command(host,"start storage",owner,true);
        int[] ids = new int[4];
        var permission = new java.util.concurrent.atomic.AtomicBoolean(true);
        at(test,300,() -> {
            services.command(host,"restart network",owner,true);
            String list = services.command(host,"list",owner,true);
            test.assertTrue(kernel.ready() && list.contains("line PID"),"Startup " + kernel.status() + list + ScriptJobs.status(host,"",false,owner,true));
            ids[0] = kernel.submit(host,"/home/client.ls",null,owner,()->false);
            ids[1] = kernel.submit(host,"/home/mail.js",null,owner,()->false);
        });
        at(test,3000,() -> {
            var log = ScriptJobs.status(host,"",false,owner,true);
            test.assertTrue(log.contains("DONE K0 exit=42") && log.contains("local true")
                    && "<h1>LoomOS</h1>".equals(host.mount("/").volume().read("/home/out")),"IPC and LS listener " + log);
            services.command(host,"restart line",owner,true);
            services.command(host,"stop line",owner,true);
            services.command(host,"disable line",owner,true);
            test.assertTrue(!services.command(host,"list",owner,true).contains("line PID"),"Stop unit");
            var disk = host.mount("/").volume();
            disk.save("/home/denied.js", "mpm.call('std/fs.write','/home/unauthorized','bad');");
            ids[2] = kernel.submit(host,"/home/denied.js",null,other,()->false);
            disk.save("/home/revoke.js", "sleep(150); mpm.call('std/fs.write','/home/unauthorized','later');");
            ids[3] = kernel.submit(host,"/home/revoke.js",null,other,permission::get);
            LoomGameFactory.supplyPower(host);
        });
        at(test,3100,()-> permission.set(false));
        at(test,3300,() -> {
            var log = ScriptJobs.status(host,Integer.toString(ids[2]),false,owner,true);
            test.assertTrue(log.contains("FAILED") && host.mount("/").volume().read("/home/unauthorized")==null,"Write denied " + log);
            test.assertTrue(ScriptJobs.reservedBytes(host)==0,"Service RAM release");
            test.assertTrue(ScriptJobs.status(host,Integer.toString(ids[3]),false,owner,true).contains("STOP"),"Delegation revoked");
            services.command(host,"enable line",owner,true);
            services.command(host,"enable temp /home/service.js",owner,true);
            services.command(host,"remove temp",owner,true);
            test.assertTrue(!services.command(host,"list",owner,true).contains("temp ")
                    && host.mount("/").volume().read("/home/service.js") != null,"Unregister preserves source");
            host.drive().getInternalInventory().setItemDirect(0,LoomGameFactory.formatDisk(test));
        });
        at(test,3600,()-> {
            var state = services.command(host,"list",owner,true);
            test.assertTrue(kernel.ready() && state.contains("line STOP enabled /home/service.js E_FACTORY_CHANGED")
                    && ScriptJobs.reservedBytes(host)==0,"New volume refused old unit " + state);
            System.out.println("IFN_SERVICES_OK " + kernel.status());
            test.succeed();
        });
    }
    static void verify(GameTestHelper test) throws IOException {
        var level = test.getLevel();
        var host = LoomGameFactory.build(test, test.absolutePos(new BlockPos(1, 2, 1)));
        var player = FakePlayerFactory.getMinecraft(level);
        player.setPos(host.router().getBlockPos().getCenter());
        var owner = player.getUUID();
        LoomMachine.recordOwner(level, host.panel().machine(), owner);
        LoomLogin.set(host, player, UUID.randomUUID().toString());
        var kernel = host.router().kernel();
        var disk = host.mount("/").volume();
        disk.save("/home/test.ls", "print \"HELLO\"; return 42;");
        disk.save("/home/io.js", "let s = readLine(); sleep(2); console.log(mpm.call('html.heading', s));");
        var cable = host.router().getBlockPos().south(2);
        var a = cable.south();
        var b = cable.above();
        level.setBlockAndUpdate(a, Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(b, Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(cable, IfnBlocks.FACTORY_CABLE.get().defaultBlockState());
        host.panel().invalidateBus();
        var bus = host.panel().bus();
        test.assertTrue(bus.locallyAddressable(a) && bus.locallyAddressable(b), "SFM barrels");
        var source = (Container) level.getBlockEntity(a);
        var dest = (Container) level.getBlockEntity(b);
        source.setItem(0, new ItemStack(Items.COPPER_INGOT, 6));
        disk.save("/home/move.sfm", """
                EVERY 2 TICKS DO
                    INPUT RETAIN 3 minecraft:copper_ingot FROM "%s" BOTTOM SIDE SLOTS 0
                    OUTPUT 1 TO "%s" TOP SIDE SLOTS 0
                END
                """.formatted(DeviceAddress.text(bus.memberAt(a).address()), DeviceAddress.text(bus.memberAt(b).address())));
        var shell = new FactoryLoomShellMenu(FactoryLoomShellMenu.TYPE, 2, player.getInventory(), host.router());
        shell.receiveClientAction("line", new Gson().toJson("lsc /home/test.ls -o /os/bin/demo.exl"));
        test.assertTrue(shell.output.contains("ps "), "Compile through menu " + shell.output);
        shell.removed(player);
        int[] ids = new int[5];
        at(test, 125, () -> {
            var log = ScriptJobs.status(host,"",false,owner,true);
            test.assertTrue(kernel.ready() && log.contains("DONE K0") && host.mount("/").volume().read("/os/bin/demo.exl") != null,
                    "Compile after closing terminal " + kernel.status() + log);
            var terminal = new FactoryLoomShellMenu(FactoryLoomShellMenu.TYPE, 3, player.getInventory(),host.router());
            terminal.receiveClientAction("line",new Gson().toJson("demo"));
            terminal.removed(player);
            ids[0] = kernel.submit(host,"/home/io.js",null,owner,()->false);
            test.assertTrue(host.usedMemory() <= host.memory() && ScriptJobs.reservedBytes(host) == 1088, "Combined RAM");
        });
        at(test, 380, () -> {
            var log = ScriptJobs.status(host,"",false,owner,true);
            test.assertTrue(log.contains("exit=42") && log.contains("HELLO") && log.contains("WAIT_INPUT"), "K0 EXL + JS " + log);
            String pid = Integer.toString(ids[0]);
            try { ScriptJobs.control(host, "send", pid + " wrong", UUID.randomUUID(), false); test.fail("PID ownership"); }
            catch (IOException expected) { test.assertTrue(expected.getMessage().equals("E_PERM"), "Wrong ownership error"); }
            ScriptJobs.control(host, "pause", pid, owner, false);
            ScriptJobs.control(host, "send", pid + " A&B", owner, false);
        });
        at(test, 410, () -> {
            String pid = Integer.toString(ids[0]);
            test.assertTrue(ScriptJobs.status(host,pid,false,owner,true).contains("PAUSED"), "Paused JS");
            ScriptJobs.control(host, "resume", pid, owner, false);
            ids[1] = kernel.submit(host,"/home/move.sfm",null,owner,()->false);
        });
        at(test, 765, () -> {
            var log = ScriptJobs.status(host,"",false,owner,true);
            test.assertTrue(log.contains("<h1>A&amp;B</h1>"), "JS billing " + log);
            test.assertTrue(source.getItem(0).getCount()==3 && dest.getItem(0).getCount()==3, "SFM inventory " + log);
            ScriptJobs.status(host,Integer.toString(ids[1]),true,owner,false);
            ids[2] = kernel.submit(host,"/home/test.ls",null,owner,()->false);
        });
        at(test, 985, () -> {
            var log = ScriptJobs.status(host,Integer.toString(ids[2]),false,owner,true);
            test.assertTrue(log.contains("DONE K0 exit=42") && log.contains("HELLO"), "Direct LS " + log);
            ids[3] = kernel.submit(host,"/home/io.js",null,owner,()->false);
        });
        var slots = host.drive().getInternalInventory();
        var boot = slots.getStackInSlot(0);
        at(test, 1060, () -> {
            host.mount("/").volume().save("/home/compat.ls", "let x = 1; while(true) { x = x + 1; }");
            kernel.submit(host,"/home/compat.ls","legacy",owner,()->false);
        });
        at(test, 1100, () -> {
            test.assertTrue(ScriptJobs.reservedBytes(host)==1088,"Legacy and JS reservations");
            slots.setItemDirect(0, ItemStack.EMPTY);
        });
        at(test, 1105, () -> {
            test.assertTrue(!kernel.ready() && ScriptJobs.reservedBytes(host)==0, "Boot volume removal");
            slots.setItemDirect(0,boot);
        });
        at(test, 1250, () -> {
            test.assertTrue(kernel.ready() && host.usedMemory()==640 && host.mount("/").volume().read("/os/bin/demo.exl") != null,
                    "Remount " + kernel.status());
            host.memorySlot().cardInventory().setItemDirect(0,com.covalent.ifn.registry.IfnItems.MEMORY_CARD_16K.get().getDefaultInstance());
            var active = host.panel().bus();
            String sample = """
                    import "std/transfer" as transfer;
                    const from = bind("ip:%s").one();
                    const to = bindAll("ip:%s").at(0);
                    return transfer.item(from.output, to.input, "minecraft:copper_ingot", 1);
                    """.formatted(DeviceAddress.text(active.memberAt(a).address()),DeviceAddress.text(active.memberAt(b).address()));
            host.mount("/").volume().save("/home/native.ls",sample);
            ids[4] = kernel.submit(host,"/home/native.ls","/bin/native.exl",owner,()->false);
        });
        at(test,1450,() -> {
            String result = ScriptJobs.status(host,Integer.toString(ids[4]),false,owner,true);
            test.assertTrue(result.contains("DONE K0"), "Native device compiler " + result);
            ids[4] = kernel.submit(host,"/bin/native.exl",null,owner,()->false);
        });
        at(test,3600,() -> {
            var result = ScriptJobs.status(host,Integer.toString(ids[4]),false,owner,true);
            test.assertTrue(result.contains("DONE K0 exit=1") && source.getItem(0).getCount()==2 && dest.getItem(0).getCount()==4,
                    "Native bind/transfer " + result + " " + kernel.status());
            test.assertTrue(kernel.ready(),"K0 after native transfer");
            kernel.submit(host,"/home/io.js",null,owner,()->false);
            host.panel().power().load(new net.minecraft.nbt.CompoundTag());
        });
        at(test,3605,() -> {
            test.assertTrue(!kernel.ready() && ScriptJobs.reservedBytes(host)==0,"Power loss stopped process");
            LoomGameFactory.supplyPower(host);
        });
        at(test,3740,() -> {
            test.assertTrue(kernel.ready() && host.usedMemory()==640,"Clean boot after power failure");
            System.out.println("IFN_PRODUCTION_K0_OK " + kernel.status());
            test.succeed();
        });
    }
}
