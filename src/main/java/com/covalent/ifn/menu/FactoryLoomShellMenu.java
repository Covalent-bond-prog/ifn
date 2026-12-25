package com.covalent.ifn.menu;

import appeng.api.storage.ITerminalHost;
import appeng.menu.AEBaseMenu;
import appeng.menu.guisync.GuiSync;
import appeng.menu.implementations.MenuTypeBuilder;
import com.covalent.ifn.IfnMod;
import com.covalent.ifn.builder.BuilderCommand;
import com.covalent.ifn.block.FactoryRouterBlockEntity;
import com.covalent.ifn.loom.*;
import static com.covalent.ifn.factory.FactoryNumbers.*;
import com.covalent.ifn.net.DeviceAddress;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import java.io.IOException;
import java.util.*;

public class FactoryLoomShellMenu extends AEBaseMenu {
    public static final MenuType<FactoryLoomShellMenu> TYPE = MenuTypeBuilder
            .create(FactoryLoomShellMenu::new, ITerminalHost.class)
            .buildUnregistered(ResourceLocation.fromNamespaceAndPath(IfnMod.MODID, "loom_shell"));
    public static final List<String> COMMANDS = java.util.stream.Stream.of(
            LoomFileCommands.READ, LoomFileCommands.WRITE, LoomTextCommands.FILTERS, LoomTextCommands.SOURCES,
            List.of("help","cpuinfo","meminfo","display","io/auto","ifn","collector","col","industrial","io/materials","err","reboot","cd","more","clear","nano","vim","compute","print","plan","resources","inspect","cancel","run","top","deps","kill","ping","resolve","firewall","route","tunnel","unpublish","recover","deliver","power","passwd","factory-reset","mpm","env","lsc","js","sfm","sh","check","legacy","pause","resume","send","service","request"))
            .flatMap(Collection::stream).toList();
    @GuiSync(10) public String output = "LoomShell";
    @GuiSync(11) public String fileName = "";
    @GuiSync(12) public String fileText = "";
    @GuiSync(13) public String paths = "";
    private FactoryRouterBlockEntity router;
    private final com.covalent.ifn.item.FactoryWirelessTerminal.Host mobile;
    private final com.covalent.ifn.block.DomainTerminalBlockEntity domain;
    public boolean domainTerminal() { return domain != null; }
    private int loginIp;
    @GuiSync(14) public boolean passwordPrompt;
    @GuiSync(15) public boolean remoteConnected;
    @GuiSync(16) public String knownHosts="";
    @GuiSync(17) public String identity="";
    @GuiSync(18) public String directory="/";
    @GuiSync(19) public String pageId = "";
    @GuiSync(20) public String restoredInput = "";
    @GuiSync(21) public String restoredDraft = "";
    @GuiSync(22) public String lastCommand = "";
    @GuiSync(23) public int restoredCaret;
    @GuiSync(24) public int restoredTop;
    @GuiSync(25) public int restoredScroll;
    @GuiSync(26) public boolean hasRestoredDraft;
    @GuiSync(27) public String editorDevices = "";
    @GuiSync(28) public String mpmTools = "";
    @GuiSync(29) public String mpmLibraries = "";
    @GuiSync(30) public String mpmHelp = "{}";
    private List<String> packageIndex = List.of();

    private String editorQuery = "";
    private int nextEditorProbe;
    private int editorRefresh;
    private String inspectedQuery = "";

    public void previewDevices(String query) { sendClientAction("editorDevices", query); }

    private void syncEditorDevices() {
        if (editorQuery.isEmpty() || fileName.isEmpty() || passwordPrompt) {
            editorDevices = "";
            inspectedQuery = "";
            return;
        }
        int tick = getPlayer().getServer().getTickCount();
        if (tick < nextEditorProbe || editorQuery.equals(inspectedQuery) && tick < editorRefresh) return;
        inspectedQuery = editorQuery;
        editorRefresh = tick + 20;
        nextEditorProbe = tick + 5;
        try {
            var host = machine();
            if (!host.status().ready() || !root(host) || !host.panel().machine().equals(editedMachine)) {
                editorDevices = "";
                return;
            }
            var snapshot = EditorDeviceInfo.inspect(host, editorQuery);
            editorDevices = EditorDeviceInfo.JSON.toJson(snapshot);
        } catch (IOException invalid) { editorDevices = ""; }
    }
    private java.nio.file.Path localPage;
    private net.minecraft.nbt.CompoundTag remotePage;
    private com.covalent.ifn.net.ShellViewPayload view;
    private net.minecraft.nbt.CompoundTag savedPage;
    private boolean setPassword;
    private BuilderCommand pendingBuilder;
    private boolean collectorView;
    private String equipmentIp="", pendingService;
    private UUID serviceFactory;
    private String industrial(LoomMachine host,String action,String arg) throws IOException {
        if (!host.panel().machine().equals(serviceFactory)) throw new IOException("E_FACTORY_CHANGED");
        return com.covalent.ifn.workshop.ServiceNode.command(host,equipmentIp,action,arg);
    }
    private void collection(LoomMachine host,String password,String action) throws IOException {
        checkSession(host);
        if (!root(host)) throw new IOException("E_PERM");
        LoomLogin.verifyPassword(host,(net.minecraft.server.level.ServerPlayer)getPlayer(),password);
        if (!host.panel().machine().equals(serviceFactory)) throw new IOException("E_FACTORY_CHANGED");
        pageOutput(com.covalent.ifn.workshop.ServiceNode.collection(host,equipmentIp,action.equals("start")));
    }
    private UUID resetDisk;
    private UUID resetMachine;
    public boolean wireless(){return mobile!=null;}
    public boolean authorized(LoomMachine m) {
        if (domain != null) return stillValid(getPlayer()) && domain.permits(getPlayer()) && router == m.router()
                && LoomLogin.factories(domain.network()).containsKey(router);
        if(mobile==null || mobile.network()==null || !stillValid(getPlayer()))return false;
        var s=LoomLogin.session(getPlayer().getUUID());
        if(s==null || s.terminal()!=mobile.mac() || !s.machine().equals(m.panel().machine()))return false;
        try{return LoomLogin.find(mobile.network(),s.address())==m.router();}catch(IOException offline){return false;}
    }
    private boolean root(LoomMachine m)throws IOException{return m.canWrite(getPlayer().getUUID()) || authorized(m);}

    private LoomMachine.Mount edited;
    private UUID editedMachine;
    private String original;
    private LoomBuiltins vm;
    private LoomHardware shellHardware;
    @FunctionalInterface
    private interface PendingCall { String run(LoomMachine host) throws IOException; }
    private PendingCall pending;
    private int due;
    private int checkAfter;
    private LoomPlanner preview;
    private long started;
    private int lastTick = Integer.MIN_VALUE;
    private int lastRequest = Integer.MIN_VALUE;
    private UUID sessionMachine;
    private UUID sessionDisk;
    private LoomHardware.Status observed;
    @GuiSync(31) public String hardwareCode = "";
    @GuiSync(32) public boolean vimEditor;
    @GuiSync(33) public int saveRevision;
    public boolean restricted() { return !hardwareCode.isEmpty(); }
    public boolean offline() { return hardwareCode.equals(LoomFault.POWER.code) || hardwareCode.equals(LoomFault.OFFLINE.code); }
    public List<String> commands() {
        if (hardwareCode.equals(LoomFault.OFFLINE.code)) return List.of("help", "err");
        return offline() ? LoomHardware.OFF_COMMANDS : restricted() ? LoomHardware.MAINTENANCE_COMMANDS : COMMANDS;
    }
    private String beforeTop;
    private int nextTop;

    public FactoryLoomShellMenu(MenuType<FactoryLoomShellMenu> type, int id, Inventory inventory, ITerminalHost host) {
        super(type,id,inventory,host);
        domain = host instanceof com.covalent.ifn.block.DomainTerminalBlockEntity terminal ? terminal : null;
        mobile=host instanceof com.covalent.ifn.item.FactoryWirelessTerminal.Host terminal?terminal:null;
        router=host instanceof FactoryRouterBlockEntity r?r:null;
        registerClientAction("meStorage", () -> {
            if (domain != null && domain.permits(getPlayer()) && stillValid(getPlayer())) {
                appeng.menu.MenuOpener.open(com.covalent.ifn.menu.FactoryStorageMenu.TYPE,
                        getPlayer(), getLocator());
            }
        });
        registerClientAction("line",String.class,this::handle);
        registerClientAction("cancelPassword", () -> {
            if (!passwordPrompt) return;
            clearPrompt();
            report(text("shell.ifn.npassword_entry_canceled").strip());
        });
        registerClientAction("saveText", String.class, value -> save(value, false));
        registerClientAction("saveAndClose", String.class, value -> save(value, true));
        registerClientAction("closeFile",this::closeFile);
        registerClientAction("editorDevices",String.class, query -> editorQuery =
                !fileName.isEmpty() && query.length() <= 160 ? query : "");
        if(isServerSide()){
            String playerName=getPlayer().getGameProfile().getName();
            identity=playerName+(wireless()?"@wireless":"@local");
            output=text("shell.ifn.welcome");
            if (domain != null) {
                identity = playerName + "(admin)@domain";
                directory = "/net";
                if (domain.permits(getPlayer())) listShares();
            } else if(mobile!=null) {
                knownHosts=mobile.hosts();var grid=mobile.network();int ip=mobile.lease(grid);
                output="IFN SSH · RAM 1 KiB · disk 1 KiB\n"+(ip==0?"DHCP: —":com.covalent.ifn.net.DeviceAddress.text(ip))+"\nssh root@<router-ip>";
                if(LoomLogin.session(getPlayer().getUUID())!=null)try{var h=machine();enterRemote();openPage(h);}catch(IOException offline){}
            } else try {
                var h=machine();
                if(h.canWrite(getPlayer().getUUID())) identity=playerName+"(root)@local";
                openPage(h);
                if(!restricted() && !LoomLogin.configured(h) && (savedPage==null || savedPage.isEmpty()))report(h.canWrite(getPlayer().getUUID())?text("shell.ifn.setup_root"):hint("WAIT_ROOT_SETUP"));
            }catch(IOException offline){ markOffline(); }
        }
    }

    private void clearPrompt() {
        pendingBuilder = null;
        pendingService = null;
        setPassword = false;
        passwordPrompt = false;
    }
    public void cancelPassword() { sendClientAction("cancelPassword"); }
    public void submit(String value) { sendClientAction("line",value); }
    public void openMeStorage() { sendClientAction("meStorage"); }
    public String prompt() {
        if (restricted()) return (offline() ? "[OFF] " : "[ROM] ") + identity + " $";
        return identity + (wireless() && !remoteConnected ? "" : ":" + directory) + " $";
    }

    private void detachPage() {
        moreOutput = "";
        localPage=null; remotePage=null; savedPage=null; view=null; pageId="";
        restoredInput=""; restoredDraft=""; lastCommand=""; hasRestoredDraft=false;
        restoredTop=restoredCaret=restoredScroll=0;
    }

    private void updateMpmIndex() {
        var registry = MpmRegistry.current();
        packageIndex = registry.index();
        mpmHelp = registry.functionHelp(getPlayer());
        mpmTools = String.join("\n", registry.tools().keySet());
        mpmLibraries = String.join("\n", packageIndex.stream().map(p -> "/os/lib/mpm/" + p + ".mpm").toList());
    }

    private void openPage(LoomMachine host) throws IOException {
        detachPage();
        observed = null;
        hardwareCode = "";
        if (!observe(host).ready()) return;
        updateMpmIndex();
        if (mobile == null) localPage = ShellPageStore.local(host, getPlayer().getUUID());
        else remotePage = LoomLogin.session(getPlayer().getUUID()).page();
        pageId = UUID.randomUUID().toString();
        savedPage = localPage != null ? ShellPageStore.read(localPage) : remotePage.copy();
        sessionDisk = diskId(host);
        if (savedPage.isEmpty()) return;
        if (!Objects.equals(diskId(host), savedPage.hasUUID("systemDisk") ? savedPage.getUUID("systemDisk") : null)) {
            savedPage = null;
            return;
        }
        checkSession(host);
        var page = savedPage;
        output = page.getString("output");
        directory = page.getString("directory");
        if (directory.isEmpty()) directory="/";
        paths = page.getString("paths");
        lastCommand = page.getString("history");
        restoredInput = page.getString("input");
        restoredCaret = page.getInt("caret");
        restoredScroll = page.getInt("scroll");
        if (page.getBoolean("top")) { beforeTop=output; nextTop=0; }
        String path = page.getString("file");
        if (!path.isEmpty() && root(host) && page.hasUUID("volume")) {
            LoomMachine.Mount mount;
            try { mount = host.mount(path); }
            catch (IOException unavailable) { report(hint(unavailable.getMessage())); return; }
            if (!mount.id().equals(page.getUUID("volume"))) { report(diagnostic(LoomFault.CHANGED)); return; }

            original = page.contains("original") ? page.getString("original") : null;
            fileText = original == null ? "" : original;
            fileName = path; edited = mount; editedMachine = host.panel().machine();
            vimEditor = page.getBoolean("vim");
            hasRestoredDraft = page.contains("draft");
            restoredDraft = page.getString("draft");
            restoredTop = page.getInt("topLine");
        }
        view = new com.covalent.ifn.net.ShellViewPayload(containerId, pageId, fileName, restoredInput,
                hasRestoredDraft ? restoredDraft : fileText.replace("\r\n","\n").replace('\r','\n'),
                restoredCaret, restoredTop, restoredScroll);
    }

    private static UUID diskId(LoomMachine host) {
        return com.covalent.ifn.item.FactoryDiskItem.id(host.drive().getInternalInventory().getStackInSlot(0));
    }

    public void rememberView(com.covalent.ifn.net.ShellViewPayload update) {
        if (!pageId.isEmpty() && pageId.equals(update.page()) && fileName.equals(update.file())
                && !passwordPrompt && !BuilderCommand.sensitive(update.input()) && stillValid(getPlayer())) view=update;
    }

    private void checkpoint() {
        if (pageId.isEmpty() || getPlayer().getServer()==null) return;
        var page=new net.minecraft.nbt.CompoundTag();
        if (sessionDisk!=null) page.putUUID("systemDisk",sessionDisk);
        String transcript = beforeTop==null ? output : beforeTop;
        if (passwordPrompt) {
            int lastLine = transcript.lastIndexOf('\n');
            transcript = (lastLine < 0 ? "" : transcript.substring(0, lastLine)) + text("shell.ifn.npassword_entry_canceled");
        }
        page.putString("output",transcript);
        page.putBoolean("top",beforeTop!=null);
        page.putString("directory",directory);
        page.putString("paths",paths);
        page.putString("history",lastCommand);
        if (edited!=null) {
            page.putString("file",fileName); page.putUUID("volume",edited.id());
            if (vimEditor) page.putBoolean("vim", true);
            if(original!=null) page.putString("original",original);
        }
        if (view!=null && view.file().equals(fileName) && !passwordPrompt) {
            page.putString("input",view.input()); page.putInt("caret",view.caret());
            page.putInt("scroll",view.scroll()); page.putInt("topLine",view.topLine());
            if (edited!=null) page.putString("draft",view.draft());
        }
        if (page.equals(savedPage)) return;
        try {
            if (localPage!=null) ShellPageStore.write(localPage,page);
            else if (remotePage!=null) {
                for (var key : Set.copyOf(remotePage.getAllKeys())) remotePage.remove(key);
                remotePage.merge(page);
            }
            savedPage=page;
        } catch(IOException failure) {
            com.mojang.logging.LogUtils.getLogger().warn("Could not checkpoint LoomShell page",failure);
        }
    }

    private void enterRemote() {
        var session=LoomLogin.session(getPlayer().getUUID());
        remoteConnected=true;
        identity=getPlayer().getGameProfile().getName()+"(root)@"+DeviceAddress.text(session.address());
        directory=session.directory();
        paths="";
    }

    private void leaveRemote() {
        detachPage();
        observed=null; hardwareCode="";
        output="IFN SSH · ssh root@<router-ip>";
        packageIndex=List.of(); mpmTools=""; mpmLibraries=""; mpmHelp="{}";
        remoteConnected=false;
        identity=getPlayer().getGameProfile().getName()+"@wireless";
        directory="/";
        paths=""; router=null; resetExecution();
        clearPrompt(); closeFile();
    }

    private String resolve(String path) throws IOException {
        return LoomVolume.resolve(directory, path);
    }
    public void saveText(String value) { saveText(value, false); }
    public boolean saveText(String value, boolean close) {

        if (!LoomEncoding.valid(value)) {
            output += "\n" + LoomFault.tagged("E_ENCODING");
            return false;
        }
        if (value.length() > 12000 || new com.google.gson.Gson().toJson(value).length()>32767) {
            output += "\n" + LoomFault.tagged("E_EDITOR_SIZE");
            return false;
        }
        sendClientAction(close ? "saveAndClose" : "saveText", value);
        return true;
    }
    public void leaveEditor() { sendClientAction("closeFile"); }
    private void closeFile() { vimEditor=false; view=null; fileName=""; fileText=""; edited=null; original=null; editorQuery=""; editorDevices=""; }

    private void trimLocalRam(int reservedBytes){
        if(mobile==null || remoteConnected)return;
        byte[] bytes=output.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        int first=Math.max(0,bytes.length-(com.covalent.ifn.item.FactoryWirelessTerminal.Host.MEMORY-reservedBytes));
        while(first<bytes.length && (bytes[first]&0xc0)==0x80)first++;
        if(first>0)output=new String(bytes,first,bytes.length-first,java.nio.charset.StandardCharsets.UTF_8);
    }
    private String moreOutput = "";

    private void pageOutput(String message) {
        if (message.length() <= 2500) {
            moreOutput = "";
            report(message);
            return;
        }
        int split = message.lastIndexOf('\n', 2400);
        if (split < 1200) {
            split = 2400;
            if (Character.isLowSurrogate(message.charAt(split))) split--;
        }
        moreOutput = message.substring(split + (message.charAt(split) == '\n' ? 1 : 0));
        report(message.substring(0, split) + "\n" + text("shell.ifn.next_page"));
    }

    private void report(String message) {
        message = LoomEncoding.prefix(message, 2560);
        String joined = output + "\n" + message;
        output = LoomEncoding.suffix(joined, 4800);
        trimLocalRam(0);
        if (vm!=null) vm.log(message);
    }

    private void listShares() {
        paths = LoomLogin.factories(domain.network()).keySet().stream()
                .map(r -> r.getData(com.covalent.ifn.registry.IfnAttachments.DEVICE_ADDRESS))
                .filter(DeviceAddress::present).map(a -> "/net/" + a.ipText()).sorted().distinct().limit(128)
                .collect(java.util.stream.Collectors.joining("\n"));
        report("cd /net/<IPv4>  ·  ls /net\n" + paths);
    }

    private boolean domainCommand(String cmd, String arg) throws IOException {
        if (!domain.permits(getPlayer()) || !stillValid(getPlayer())) throw new IOException("E_NO_NETWORK");
        if (cmd.equals("pwd") && router == null) { report(directory); return true; }
        if (cmd.equals("ls") && (arg.equals("/net") || router == null && arg.isEmpty())) {
            listShares();
            return true;
        }
        if (!cmd.equals("cd")) return false;
        var path = resolve(arg.isEmpty() ? "/" : LoomFileCommands.singlePath(arg));
        if (!path.equals("/net") && !path.startsWith("/net/")) return false;
        var parts = path.split("/", 4);
        var target = parts.length > 2 ? LoomLogin.find(domain.network(), LoomPing.ipv4(parts[2])) : null;
        String folder = parts.length > 3 ? "/" + parts[3] : "/";
        if (target != null && !folder.equals("/")) {
            LoomMachine.at(target).status().requireReady();
            var mount = LoomMachine.at(target).mount(folder);
            mount.volume().list(mount.name());
        }
        closeFile();
        resetExecution();
        router = target;
        sessionMachine = null;
        observed = null;
        hardwareCode = "";
        paths = "";
        directory = target == null ? "/net" : folder;
        identity = getPlayer().getGameProfile().getName() + "(admin)@" + (target == null ? "domain" : parts[2]);
        if (target == null) listShares();
        else observe(LoomMachine.at(target));
        return true;
    }

    private LoomMachine machine() throws IOException {
        if (domain != null) {
            if (router == null || !domain.permits(getPlayer()) || !stillValid(getPlayer())) throw new IOException("E_NO_ROUTE");
            var ip = router.getData(com.covalent.ifn.registry.IfnAttachments.DEVICE_ADDRESS).address();
            if (LoomLogin.find(domain.network(), ip) != router) throw new IOException("E_FACTORY_CHANGED");
            return LoomMachine.at(router);
        }
        if(mobile!=null) {
            var s=LoomLogin.session(getPlayer().getUUID());
            if(s==null || s.terminal()!=mobile.mac() || !stillValid(getPlayer()))throw new IOException("E_LOGIN");
            router=LoomLogin.find(mobile.network(),s.address());
            var h=LoomMachine.at(router);
            if(!h.panel().machine().equals(s.machine()))throw new IOException("E_FACTORY_CHANGED");
            return h;
        }
        if (router==null || getPlayer().distanceToSqr(router.getBlockPos().getCenter())>256 || !stillValid(getPlayer()))
            throw new IOException("E_SESSION");
        return LoomMachine.at(router);
    }

    private static String read(LoomMachine.Mount m) throws IOException {
        var value = m.volume().read(m.name());
        if (value==null) throw new IOException("E_NOENT");
        return value;
    }

    private String diagnostic(LoomFault fault) {
        return fault.code + "  " + text(fault.key);
    }

    private void resetExecution() {
        if (shellHardware != null) shellHardware.closeShell(vm);
        shellHardware = null;
        vm = null;
        pending = null;
        cancelPlan();
        if (beforeTop != null) { output = beforeTop; beforeTop = null; }
        resetDisk = null;
        resetMachine = null;
    }

    private void markOffline() {
        if (hardwareCode.equals(LoomFault.OFFLINE.code)) return;
        paths=""; packageIndex=List.of(); mpmTools=""; mpmLibraries=""; mpmHelp="{}";
        checkpoint();
        detachPage();
        closeFile();
        resetExecution();
        observed = null;
        hardwareCode = LoomFault.OFFLINE.code;
        report(diagnostic(LoomFault.OFFLINE));
    }

    private void reportMode(LoomHardware.Status hw) {
        if (hw.ready()) {
            report(text("shell.ifn.boot.ready"));
            return;
        }
        report(text(hw.powered() ? "shell.ifn.boot.maintenance" : "shell.ifn.boot.off"));
        report(diagnostic(hw.fault()));
        if (!hw.detail().isEmpty()) report(hint(hw.detail()));
        if (hw.powered() && hw.diskFault() != null && hw.memory() < BOOT_BYTES) report(diagnostic(LoomFault.RAM));
        report(text("shell.ifn.boot.commands") + String.join(" ", commands()));
    }

    private LoomHardware.Status observe(LoomMachine host) throws IOException {
        var hw = host.status();
        var machineId = host.panel().machine();
        if (hw.equals(observed) && Objects.equals(machineId,sessionMachine)) return hw;
        boolean first = observed == null && hardwareCode.isEmpty();
        boolean remount = !Objects.equals(machineId,sessionMachine) || !Objects.equals(hw.disk(),sessionDisk);
        boolean transition = !first && (observed == null || observed.fault() != hw.fault() || remount);
        if (transition || !hw.ready()) {
            if (!first && observed != null && observed.ready()) checkpoint();
            detachPage();
            closeFile();
            paths=""; directory="/";
            packageIndex=List.of(); mpmTools=""; mpmLibraries=""; mpmHelp="{}";
        }
        resetExecution();
        observed=hw;
        sessionMachine=machineId;
        sessionDisk=hw.disk();
        hardwareCode=hw.ready() ? "" : hw.fault().code;
        if (!hw.ready()) {
            if (first && mobile == null && domain == null) output = "LoomShell";
            reportMode(hw);
        }
        else if (transition) {
            if (remount) output = "LoomShell";
            if (domain == null) openPage(host);
            reportMode(hw);
            if (domain == null && !LoomLogin.configured(host)) report(text("shell.ifn.owner_setup"));
        }
        return hw;
    }

    private void checkSession(LoomMachine host) throws IOException {
        var hw = observe(host);
        hw.requireReady();
        if (vm==null) {
            updateMpmIndex();
            shellHardware = host.router().hardware();
            vm = shellHardware.openShell(host);
        }
    }

    private void reportMemory(LoomMachine host) {
        var hw=host.status();
        int used=host.usedMemory();
        var slot=host.memorySlot();
        report(text("shell.ifn.hw.board") + ONBOARD_BYTES + " B · " + text("shell.ifn.hw.cards")
                + slot.capacityBytes() + " B (" + slot.cardCount() + "/" + com.covalent.ifn.block.MemorySlotBlockEntity.SLOT_COUNT + ")");
        report(text("shell.ifn.hw.used") + used + "/" + hw.memory() + " B · "
                + text("shell.ifn.hw.free") + (hw.memory()-used) + " B · I/O " + slot.ioPerTick() + "/t");
    }

    private void reportCpu(LoomMachine host, boolean details) {
        var cpu = host.compute();
        report(BOARD_CPU + " · " + text("shell.ifn.hw.board") + ONBOARD_CU + " CU/t · "
                + text("shell.ifn.hw.external") + cpu.external() + " CU/t · " + text("shell.ifn.hw.total") + cpu.total() + " CU/t");
        if (cpu.problem()!=null) report(diagnostic(cpu.problem()));
        if (cpu.external()==0) report(diagnostic(LoomFault.ONBOARD));
        if (!details) return;
        var config=cpu.policy();
        if (config != null) report(text("shell.ifn.compute_priority") + String.join(" → ", config.order().stream().map(this::sourceName).toList())
                + text("shell.ifn.fallback") + (config.fallback() ? text("shell.ifn.on") : text("shell.ifn.off")));
        var inventory=cpu.inventory();
        var server=getPlayer().getServer();
        var selected=cpu.selected();
        var current=LoomCompute.meter(server,selected);
        if (cpu.external()>0) report(text("shell.ifn.selected_source") + sourceName(selected.get(1).route()) + " · " + (selected.size()-1) + text("shell.ifn.devices"));
        report(text("shell.ifn.capacity") + current.capacity() + text("shell.ifn.cu_t_crafting") + current.reserved()
                + text("shell.ifn.script_peak_1_s") + current.scripts() + " CU/t");
        for (var source : inventory.sources().stream().limit(16).toList()) {
            var meter=LoomCompute.meter(server,List.of(source));
            report((source.route().equals("pool") ? text("shell.ifn.pool") : text("shell.ifn.main")) + sourceName(source.kind())
                    + text("shell.ifn.used_total") + meter.used() + "/" + meter.capacity() + " CU/t"
                    + (source.kind().equals("external") ? "" : text("shell.ifn.available_total") + source.bytes() + "/" + source.totalBytes() + text("shell.ifn.b_parallelism") + source.parallel()));
        }
        if (inventory.sources().size() > 16) report(text("shell.ifn.plus") + (inventory.sources().size() - 16) + text("shell.ifn.devices_36"));
        for (String issue : inventory.unavailable()) report(diagnostic(LoomFault.ADAPTER) + " " + issue);
        if (config != null) report(text("shell.ifn.compute_settings"));
    }

    private void handle(String raw) {
        if (!isServerSide() || raw.length()>512 || raw.contains("\n") || raw.contains("\r")) return;
        if (!passwordPrompt && raw.startsWith("\uFEFF")) raw = raw.substring(1);
        int now=getPlayer().getServer().getTickCount();
        if (now==lastRequest) return;
        lastRequest=now;
        var pair=raw.strip().split("\\s+|(?=[|>])",2);
        String cmd=pair[0].toLowerCase(Locale.ROOT), arg=pair.length==2 ? pair[1].strip() : "";
        if (!cmd.equals("factory-reset")) { resetDisk = null; resetMachine = null; }
        try {
            LoomEncoding.require(raw);
            collectorView=false;
            if(beforeTop!=null){output=beforeTop;beforeTop=null;if(cmd.equals("q")||cmd.equals("cancel"))return;}
            if(mobile!=null && !remoteConnected){
                int bytes=raw.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
                if(bytes>com.covalent.ifn.item.FactoryWirelessTerminal.Host.MEMORY)throw new IOException("ENOMEM");
                trimLocalRam(bytes);
            }
            if(passwordPrompt) {
                passwordPrompt=false;
                if (pendingService!=null) {
                    String action=pendingService;
                    pendingService=null;
                    collection(machine(),raw,action);
                    return;
                }
                if (pendingBuilder != null) {
                    var operation = pendingBuilder;
                    pendingBuilder = null;
                    var target = machine();
                    checkSession(target);
                    report(operation.apply(target,(net.minecraft.server.level.ServerPlayer)getPlayer(),root(target),raw));
                    return;
                }
                if(setPassword) {
                    setPassword=false;var target=machine();checkSession(target);LoomLogin.set(target,(net.minecraft.server.level.ServerPlayer)getPlayer(),raw);report(text("shell.ifn.root_password_saved"));return;
                }
                if(mobile==null)throw new IOException("E_LOGIN");
                var target=LoomMachine.at(LoomLogin.find(mobile.network(),loginIp));
                LoomLogin.login(target,(net.minecraft.server.level.ServerPlayer)getPlayer(),mobile.mac(),loginIp,raw);
                mobile.remember(loginIp);knownHosts=mobile.hosts();enterRemote();router=target.router();resetExecution();closeFile();
                output="LoomShell";openPage(target);report(text("shell.ifn.logged_in_as_root"));return;
            }

            view=null;
            lastCommand = BuilderCommand.sensitive(raw) ? "" : cmd.equals("passwd") ? "passwd" : raw.strip();
            if (!cmd.equals("more")) moreOutput = "";
            String context = LoomFileCommands.READ.contains(cmd) || LoomFileCommands.WRITE.contains(cmd)
                    || List.of("cat", "nano", "vim", "cd","ping","run","ps","kill").contains(cmd) ? raw.strip() : pair[0];
            report(prompt()+" "+context);
            if (domain != null && domainCommand(cmd, arg)) return;
            if(mobile!=null && cmd.equals("exit")) {
                if(remoteConnected) LoomLogin.exit(getPlayer().getUUID());
                leaveRemote();report("ssh root@<router-ip>");return;
            }
            if(mobile!=null && cmd.equals("ssh")){
                if(arg.contains("@") && !arg.startsWith("root@"))throw new IOException("E_LOGIN");
                loginIp=com.covalent.ifn.block.DnsServerBlockEntity.resolve(mobile.network(),arg.startsWith("root@")?arg.substring(5):arg);
                if ((loginIp >>> 24)==127) throw new IOException("E_NO_SSH_SERVER · localhost");
                var h=LoomMachine.at(LoomLogin.find(mobile.network(),loginIp));
                h.router().services().require("sshd");
                if(!LoomLogin.configured(h))throw new IOException("WAIT_ROOT_SETUP");
                passwordPrompt=true;report(text("shell.ifn.enter_the_root_password"));return;
            }
            if((cmd.equals("ping") || cmd.equals("resolve")) && mobile!=null && !remoteConnected){
                int ip=com.covalent.ifn.block.DnsServerBlockEntity.resolve(mobile.network(),arg);
                report(cmd.equals("resolve") ? arg+" → "+DeviceAddress.text(ip) : text("shell.ifn.reply_from")+LoomPing.probe(null,mobile.network(),ip));return;
            }
            if (cmd.equals("err")) {
                if (arg.isBlank()) {
                    report(text("shell.ifn.err.usage"));
                    report(String.join("  ",Arrays.stream(LoomFault.values()).map(f -> f.code).toList()));
                } else {
                    var fault = LoomFault.lookup(arg);
                    report(fault == null ? text("shell.ifn.err.usage") : diagnostic(fault));
                }
                return;
            }
            if(mobile!=null && LoomLogin.session(getPlayer().getUUID())==null)throw new IOException("ssh root@<router-ip>");
            if (cmd.equals("help") && router == null) { report(text("shell.ifn.help") + String.join(" ",commands())); return; }
            if (cmd.equals("help") && hardwareCode.equals(LoomFault.OFFLINE.code)) {
                report(diagnostic(LoomFault.OFFLINE));
                report(text("shell.ifn.boot.commands") + "help err");
                return;
            }
            var host=machine();
            var hw=observe(host);
            if (cmd.equals("help")) {
                if (hw.ready()) report(text("shell.ifn.help") + String.join(" ",commands()));
                else reportMode(hw);
                return;
            }
            if (!hw.allows(cmd,arg)) {
                report(diagnostic(hw.powered() ? LoomFault.MAINTENANCE : LoomFault.POWER));
                reportMode(hw);
                return;
            }
            if (cmd.equals("reboot")) {
                if (!root(host)) throw new IOException("E_PERM");
                ScriptJobs.reset(host);
                resetExecution();
                host.router().hardware().invalidate();
                var refreshed=observe(host);
                if (hw.equals(refreshed)) reportMode(refreshed);
                return;
            }
            if (cmd.equals("cpuinfo") || cmd.equals("compute")) { reportCpu(host,cmd.equals("compute")); return; }
            if (cmd.equals("meminfo")) { reportMemory(host); return; }
            if (cmd.equals("power") && arg.isEmpty()) { report(host.panel().power().status()); return; }
            if (cmd.equals("factory-reset")) {
                factoryReset(host, arg);
                return;
            }
            if (hw.ready()) checkSession(host);
            if(cmd.equals("passwd") && domain==null && mobile==null && host.canWrite(getPlayer().getUUID())) {
                setPassword=true;passwordPrompt=true;report(text("shell.ifn.enter_a_new_root_password"));return;
            }
            if (domain == null && !LoomLogin.configured(host) && (hw.ready() || !root(host)))
                throw new IOException("WAIT_ROOT_SETUP");
            if (Set.of("ifn","collector","col","industrial").contains(cmd)) {
                hw.requireReady();
                if (!root(host)) throw new IOException("E_PERM");
                if (cmd.equals("ifn")) {
                    var words=MpmRegistry.arguments(arg);
                    int n=words.size();
                    if ((n!=6 && n!=7) || !words.get(0).equals("-u") || !words.get(2).equals("-p")
                            || !words.get(n-2).equals("-tr")) throw new IOException("ifn -u root -p [password] <ip> -tr true|false");
                    if (!words.get(1).equals("root") && !words.get(1).equals(getPlayer().getGameProfile().getName()))
                        throw new IOException("E_LOGIN");
                    String action=switch(words.getLast()) {
                        case "true","ture","t" -> "start";
                        case "false","flase","f" -> "stop";
                        default -> throw new IOException("E_BOOLEAN");
                    };
                    equipmentIp=words.get(n-3);
                    serviceFactory=host.panel().machine();
                    if (n==7) collection(host,words.get(3),action);
                    else { pendingService=action; passwordPrompt=true; report(text("shell.ifn.enter_the_root_password")); }
                } else if (cmd.equals("collector")) {
                    if (!arg.isEmpty()) { equipmentIp=arg; serviceFactory=host.panel().machine(); }
                    industrial(host,"status","");
                    collectorView=true; beforeTop=output; nextTop=0;
                } else if (cmd.equals("col")) {
                    String[] parts=arg.split("\\s+",2);
                    pageOutput(industrial(host,parts[0].equals("-p")?"watch":parts[0],parts.length>1?parts[1]:""));
                } else {
                    String[] parts=arg.split("\\s+",3);
                    if (parts.length<2) throw new IOException("industrial <ip> status|connect <endpoint> <key>|submit <json>|cancel");
                    pageOutput(com.covalent.ifn.workshop.ServiceNode.command(host,parts[0],parts[1],parts.length==3?parts[2]:""));
                }
                return;
            }
            if (cmd.equals("io/materials")) {
                hw.requireReady();
                pageOutput(BuilderCommand.materials(host, arg));
                return;
            }
            if (cmd.equals("io/auto")) {
                hw.requireReady();
                String result = BuilderCommand.begin(host,(net.minecraft.server.level.ServerPlayer)getPlayer(),
                        root(host),arg,operation -> { pendingBuilder=operation; passwordPrompt=true; });
                report(result==null ? text("shell.ifn.enter_the_root_password") : result);
                return;
            }
            var env = hw.ready() && (cmd.startsWith("$") || arg.contains("$")) ? new MpmEnvironment(host) : null;
            if (env != null) cmd = env.expand(pair[0]).toLowerCase(Locale.ROOT);
            if (LoomTextCommands.supports(cmd)) {
                textCommand(host, hw, cmd, arg, env);
                return;
            }
            if ((arg.contains("|") || arg.contains(">")) && (cmd.equals("sh") || LoomTextCommands.program(cmd) || commandName(cmd))) {
                var plan = LoomTextCommands.parse(arg, FactoryLoomShellMenu::commandName);
                if (plan.composed()) {
                    hw.requireReady();
                    String args = env == null ? plan.args() : env.expandArguments(plan.args());
                    pipeline(host, plan, env, program(host, cmd, args, false), "");
                    return;
                }
            }
            if (cmd.startsWith("/os/bin/") && (cmd.equals("/os/bin/mpm") || MpmRegistry.current().tools().containsKey(cmd.substring(8))))
                cmd = cmd.substring(8);
            cmd = MpmRegistry.expandIndex(packageIndex, cmd);
            if (env != null) {
                boolean words = LoomFileCommands.WRITE.contains(cmd) || LoomTextCommands.program(cmd)
                        || List.of("sh", "legacy", "request", "lsc", "cd", "nano", "vim", "deps", "check", "unpublish").contains(cmd)
                        || MpmRegistry.current().tools().containsKey(cmd) || commandName(cmd);
                arg = words ? env.expandArguments(arg) : env.expand(arg);
            }
            if (LoomFileCommands.WRITE.contains(cmd)) {
                var files = new LoomFileCommands(host, this::resolve, directory);
                report(files.run(cmd, arg, root(host)).text());
                paths = "";
                return;
            }
            switch (cmd) {
                case "more" -> {
                    if (moreOutput.isEmpty()) report(text("shell.ifn.end_pages"));
                    else pageOutput(moreOutput);
                }
                case "clear" -> output = "";
                case "display" -> {
                    hw.requireReady();
                    pageOutput(host.router().display().command(host, arg, root(host), name -> fileText(host, name)));
                }
                case "mpm" -> {
                    if (arg.equalsIgnoreCase("index")) {
                        report("MPM · " + packageIndex.size());
                        for (int i=0; i<packageIndex.size(); i++) report("@" + (i+1) + "  " + packageIndex.get(i));
                    } else if (arg.equalsIgnoreCase("list") && !packageIndex.isEmpty()) {
                        for (String id : packageIndex) report(MpmRegistry.current().summary(id, getPlayer()));
                    } else {
                        var request = arg.split("\\s+", 2);
                        report(MpmRegistry.current().manage(getPlayer(), request.length == 2
                                ? request[0] + " " + MpmRegistry.expandIndex(packageIndex, request[1]) : arg));
                    }
                }
                case "env" -> report(new MpmEnvironment(host).command(arg,root(host)));
                case "resolve" -> report(arg+" → "+DeviceAddress.text(com.covalent.ifn.block.DnsServerBlockEntity.resolve(host.mainGrid(),arg)));
                case "ping" -> {
                    int ip=com.covalent.ifn.block.DnsServerBlockEntity.resolve(host.mainGrid(),arg);
                    if((ip >>> 24)!=127 && router.scriptNetwork().gateway(ip)!=null && !DeviceAddress.sameSubnet(ip,com.covalent.ifn.factory.FactoryNumbers.SUBNET,com.covalent.ifn.factory.FactoryNumbers.PREFIX)){
                        ScriptNetworkConfig.resolve(host,ip);
                        report(text("shell.ifn.reply_from")+DeviceAddress.text(ip)+text("shell.ifn.routed"));
                    }else report(text("shell.ifn.reply_from")+LoomPing.probe(host,host.mainGrid(),ip));
                }
                case "firewall","route","tunnel" -> {
                    String result = router.scriptNetwork().configure(cmd,arg,host,root(host));
                    report(result.isEmpty() ? text("shell.ifn.empty") : result);
                }
                case "service" -> report(router.services().command(host, arg, getPlayer().getUUID(), root(host)));
                case "request" -> {
                    var words = MpmRegistry.arguments(arg);
                    if (words.size() != 4) throw new IOException("request <host> <service> <method> <path>");
                    if (pending != null) throw new IOException("E_BUSY");
                    pending = m -> m.router().services().request(m, words.get(0), words.get(1), words.get(2), words.get(3));
                    due = 16; checkAfter = 0;
                    report("[16 CU] request");
                }
                case "pause","resume","send" -> report(ScriptJobs.control(host,cmd,arg,getPlayer().getUUID(),root(host)));
                case "kill" -> report(ScriptJobs.status(host,arg,true,getPlayer().getUUID(),root(host)));
                case "top" -> {beforeTop=output;nextTop=0;}
                case "deps" -> {
                    String path=resolve(LoomFileCommands.singlePath(arg));
                    List<String> rows=new ArrayList<>();scriptDeps(host,path,new LinkedHashSet<>(),rows);
                    report(String.join("\n",rows));
                }
                case "power" -> {
                    var power=host.panel().power();
                    if(!arg.isEmpty()) {
                        var parts=arg.toLowerCase(Locale.ROOT).split("\\s+");
                        if(parts.length==3 && parts[0].equals("send")){
                            if(!root(host))throw new IOException("E_PERM");
                            var side=net.minecraft.core.Direction.byName(parts[1]);
                            long amount;
                            try{amount=Long.parseLong(parts[2]);}catch(NumberFormatException e){throw new IOException("E_AMOUNT");}
                            if(side==null || amount<=0)throw new IOException("power send <side> <FE>");
                            report("sent "+power.send(side,amount)+" FE");
                            return;
                        }
                        if(parts.length!=2 || !List.of("output","reserve-first").contains(parts[0]) || !List.of("on","off").contains(parts[1]))
                            throw new IOException("power output|reserve-first on|off · power send <side> <FE>");
                        if(!root(host)) throw new IOException("E_PERM");
                        power.configure(parts[0].equals("output"),parts[1].equals("on"));
                    }
                    report(power.status());
                }
                case "lsc" -> {
                    var words = MpmRegistry.arguments(arg);
                    if (words.size() != 3 || !words.get(1).equals("-o")) throw new IOException("lsc <file.ls> -o <file.exl>");
                    launch(host, resolve(words.getFirst()), resolve(words.getLast()));
                }
                case "check" -> launch(host, resolve(LoomFileCommands.singlePath(arg)), "");
                case "run", "js", "sfm", "sh", "legacy" -> runProgram(host, cmd, arg);
                case "unpublish" -> { String path=resolve(LoomFileCommands.singlePath(arg)); router.loom().unpublish(host,path,getPlayer()); report("unpublished "+path); }
                case "deliver" -> { router.loom().finishDelivery(host,getPlayer(),arg); report("received "+arg); }
                case "recover" -> { router.loom().recover(host,getPlayer(),arg); report("recovered "+arg); }
                case "cancel" -> { pending=null; cancelPlan(); report("ok"); }
                case "plan" -> {
                    if (preview!=null) throw new IOException("E_BUSY");
                    var args=arg.split("\\s+");
                    if (args.length!=2) throw new IOException("plan <item> <count>");
                    var id=ResourceLocation.tryParse(args[0]);
                    if(id==null) throw new IOException("E_ITEM");
                    var item=net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(id).orElseThrow(()->new IOException("E_ITEM"));
                    long quantity;
                    try { quantity=Long.parseLong(args[1]); } catch(NumberFormatException ex) { throw new IOException("E_RANGE"); }
                    preview=LoomPlanner.begin(router.getLevel(),host.mainGrid(),
                            appeng.api.networking.security.IActionSource.ofPlayer(getPlayer(),router),
                            appeng.api.stacks.AEItemKey.of(item),quantity);
                    started=router.getLevel().getGameTime();
                    report("plan ["+preview.backend()+"] "+arg);
                }
                case "inspect" -> {
                    var args=arg.split("\\s+");
                    if(args.length!=2) throw new IOException("inspect <ip> <side>");
                    var side=net.minecraft.core.Direction.byName(args[1].toLowerCase(Locale.ROOT));
                    if(side==null) throw new IOException("E_SIDE");
                    var bus=host.panel().bus();
                    var matches=bus.members().stream().filter(m->m.address()!=0 && com.covalent.ifn.net.DeviceAddress.text(m.address()).equals(args[0])).toList();
                    if(matches.size()!=1) throw new IOException("E_DEVICE");
                    var pos=matches.getFirst().pos();
                    if(!router.getLevel().isLoaded(pos)) throw new IOException("E_DEVICE_OFFLINE");
                    report(String.join("\n",LoomResources.inspect((ServerLevel)router.getLevel(),pos,side)));
                }
                case "resources" -> {
                    var grid=domain == null ? host.mainGrid() : domain.network();
                    if(grid==null) throw new IOException("E_NO_NETWORK");
                    var rows=new ArrayList<String>();
                    for(var entry:grid.getStorageService().getCachedInventory()) {
                        var key=entry.getKey();
                        String row=key.getType().getId()+" "+key.getId()+" "+key.getDisplayName().getString()+" "+key.getType().formatAmount(entry.getLongValue(),appeng.api.stacks.AmountFormat.FULL);
                        if(arg.isEmpty() || row.contains(arg)) rows.add(row);
                        if(rows.size()==32) break;
                    }
                    report(rows.isEmpty()?"0":String.join("\n",rows));
                }
                case "cd" -> {
                    String dir = arg.isEmpty() ? "/" : resolve(LoomFileCommands.singlePath(arg));
                    var m = host.mount(dir);
                    var entries = m.volume().list(m.name());
                    String prefix = dir.equals("/") ? "/" : dir + "/";
                    paths = String.join("\n", entries.stream().map(n -> prefix + n).limit(80).toList());
                    directory = dir;
                    if (remoteConnected) LoomLogin.changeDirectory(getPlayer().getUUID(), dir);
                }
                case "nano", "vim" -> {
                    String path = resolve(LoomFileCommands.singlePath(arg));
                    view=null;
                    var m=host.mount(path);
                    if (!root(host)) throw new IOException("E_PERM");
                    if (m.name().equals("/") || m.volume().isDirectory(m.name())) throw new IOException("E_ISDIR");
                    original=m.volume().read(m.name());
                    if (original!=null && original.length()>12000) throw new IOException("E_EDITOR_SIZE");
                    edited = m;
                    editedMachine = host.panel().machine();
                    fileText = original == null ? "" : MpmRegistry.current().displayFile(path, original, getPlayer());
                    vimEditor = cmd.equals("vim");
                    fileName = path;
                }
                case "compute", "cpuinfo" -> reportCpu(host,cmd.equals("compute"));
                case "meminfo" -> reportMemory(host);
                case "print" -> {
                    if (pending!=null) throw new IOException("E_BUSY");
                    var call=LoomBuiltins.parse(arg);
                    pending=m -> vm.execute(call,(ServerLevel)m.router().getLevel(),
                            call.name().equals("vm.alloc") ? m.memory()-m.usedMemory() : Integer.MAX_VALUE); due=call.cost(); checkAfter=0;
                    report("["+due+" CU] "+arg);
                }
                default -> {
                    var f = MpmRegistry.current().tools().get(cmd);
                    if (f == null) {
                        launch(host, commandFile(host, cmd), null, MpmRegistry.arguments(arg));
                        return;
                    }
                    if (pending != null) throw new IOException("E_BUSY");
                    var args = MpmRegistry.arguments(arg);
                    if (args.size()!=f.arity()) throw new IOException("E_ARITY " + f.help());
                    if (f.rootOnly() && !root(host)) throw new IOException("E_PERM");
                    pending = m -> LoomScript.display(MpmRegistry.invoke(f, root(m), MpmRegistry.context(m), args));
                    due = f.cost(); checkAfter = 0;
                    report("[" + due + " CU] " + cmd);
                }
            }
        } catch(IOException ex) { report(hint(ex.getMessage())); }
    }

    private String fileText(LoomMachine host, String name) throws IOException {
        String path = resolve(name);
        var file = host.mount(path);
        if (file.volume().isDirectory(file.name())) throw new IOException("E_ISDIR");
        return MpmRegistry.current().displayFile(path, read(file), getPlayer());
    }

    private String which(LoomMachine host, String arg) throws IOException {
        var words = MpmRegistry.arguments(arg);
        if (words.size() != 1) throw new IOException("E_ARITY which <command>");
        String name = MpmRegistry.expandIndex(packageIndex, words.getFirst().toLowerCase(Locale.ROOT));
        if (name.equals("mpm") || MpmRegistry.current().tools().containsKey(name)) return "/os/bin/" + name;
        if (COMMANDS.contains(name)) return name + "  " + text("shell.ifn.builtin");
        return commandFile(host, name);
    }

    private String devices(LoomMachine host) throws IOException {
        var members = host.panel().bus().members();
        int count = 0;
        var result = new StringBuilder();
        for (var m : members) {
            if (!m.needsAddress()) continue;
            String address = m.address() == 0 ? text("shell.ifn.awaiting_dhcp") : DeviceAddress.text(m.address());
            result.append(address).append("  ").append(m.name()).append('\n');
            count++;
            if (result.length() > LoomTextCommands.LIMIT) return result.append("… [E_OUTPUT_LIMIT]").toString();
        }
        return result.append(text("shell.ifn.addressable_devices")).append(count).append(text("shell.ifn.suffix_17"))
                .append(members.size() - count).append(text("shell.ifn.channel_only_parts")).toString();
    }

    private void textCommand(LoomMachine host, LoomHardware.Status hardware, String cmd, String raw, MpmEnvironment env) throws IOException {
        var plan = LoomTextCommands.parse(raw, FactoryLoomShellMenu::commandName);
        if (plan.composed()) hardware.requireReady();
        boolean writing = plan.target() != null;
        if (writing && !root(host)) throw new IOException("E_PERM");
        String arg = env == null ? plan.args() : cmd.equals("ps") ? env.expand(plan.args()) : env.expandArguments(plan.args());
        var files = new LoomFileCommands(host, this::resolve, directory);
        String data;
        boolean stream = cmd.equals("cat") || cmd.equals("echo") || LoomTextCommands.FILTERS.contains(cmd);
        if (LoomFileCommands.READ.contains(cmd)) {
            var listing = files.run(cmd, arg, false, plan.composed());
            if (!listing.warning().isEmpty()) report(listing.warning());
            if (listing.paths() != null) paths = String.join("\n", listing.paths());
            data = listing.text();
            if (cmd.equals("df")) data = text("shell.ifn.volumes") + "\n" + data;
            if (!plan.composed() && data.isEmpty()) {
                report(text(cmd.equals("find") ? "gui.ifn.loomshell.no_match" : "shell.ifn.empty_directory"));
                return;
            }
        } else data = switch (cmd) {
            case "cat" -> fileText(host, LoomFileCommands.singlePath(arg));
            case "echo" -> LoomTextCommands.echo(arg);
            case "which" -> which(host, arg);
            case "devices" -> devices(host);
            case "pwd" -> directory;
            case "ps" -> ScriptJobs.status(host, arg, false, getPlayer().getUUID(), root(host));
            case "kernel" -> host.router().kernel().status();
            case "orders" -> router.loom().status();
            case "dmesg" -> vm.execute(new LoomBuiltins.Call("log.tail", List.of("12")), (ServerLevel) router.getLevel());
            default -> LoomTextCommands.filter(cmd, arg, null, path -> fileText(host, path));
        };
        if (plan.composed()) {
            if (!stream && !data.isEmpty() && !data.endsWith("\n")) data += "\n";
            if (plan.hasProgram()) {
                pipeline(host, plan, env, null, data);
                return;
            }
            data = plan.apply(data, env);
        }
        if (writing) {
            String target = env == null ? plan.target() : env.expandArguments(plan.target());
            files.redirect(LoomFileCommands.singlePath(target), plan.append(), data, root(host));
            report("OK");
        } else if (data.isEmpty() && (cmd.equals("grep") || !plan.filters().isEmpty())) {
            report(text("gui.ifn.loomshell.no_match"));
        } else {
            if ((!plan.filters().isEmpty() || stream && !cmd.equals("cat")) && data.endsWith("\n")) data = data.substring(0, data.length() - 1);
            pageOutput(data);
        }
    }

    private void pipeline(LoomMachine host, LoomTextCommands.Plan plan, MpmEnvironment env,
                          LoomTextCommands.Program first, String input) throws IOException {
        String target = null;
        if (plan.target() != null) {
            if (!root(host)) throw new IOException("E_PERM");
            target = resolve(LoomFileCommands.singlePath(env == null ? plan.target() : env.expandArguments(plan.target())));
        }
        var stages = new ArrayList<LoomTextCommands.Stage>();
        for (String step : plan.filters()) {
            var pair = step.split("\\s+", 2);
            String name = pair[0].toLowerCase(Locale.ROOT);
            String args = pair.length > 1 ? pair[1] : "";
            if (env != null) args = env.expandArguments(args);
            if (LoomTextCommands.FILTERS.contains(name)) {
                var filter = new LoomTextCommands.Filter(name, args);
                if (first == null) input = filter.apply(input);
                else stages.add(filter);
            } else {
                var program = program(host, name, args, false);
                if (first == null) first = program;
                else stages.add(program);
            }
        }
        if (first == null) throw new IOException("E_PIPE");
        var invocation = new ScriptJobs.Invocation(directory, first.arguments(), input);
        launch(host, first.path(), null, invocation, new LoomTextCommands.Pipeline(stages, target, plan.append()));
    }

    private static boolean commandName(String name) {
        return !name.isEmpty() && !COMMANDS.contains(name) && !MpmRegistry.current().tools().containsKey(name)
                && name.codePoints().allMatch(c -> Character.isLetterOrDigit(c) || c == '-' || c == '_');
    }

    private static String commandFile(LoomMachine host, String name) throws IOException {
        return LoomPrograms.commandFile(name, host.mount("/").volume()::read);
    }

    private void runProgram(LoomMachine host, String command, String raw) throws IOException {
        var program = program(host, command, raw, true);
        if (program != null) launch(host, program.path(), command.equals("legacy") ? "legacy" : null, program.arguments());
    }

    private LoomTextCommands.Program program(LoomMachine host, String command, String raw, boolean allowPublish) throws IOException {
        if (!List.of("run", "js", "sfm", "sh", "legacy").contains(command))
            return new LoomTextCommands.Program(commandFile(host, command), MpmRegistry.arguments(raw));
        if (raw.isBlank() && command.equals("sh")) throw new IOException("E_ARITY sh <file.sh> [args]");
        if (raw.isBlank()) throw new IOException(text("shell.ifn.run_script_publish"));
        boolean run = command.equals("run");
        int last = raw.lastIndexOf(' ');
        boolean publish = run && last >= 0 && raw.substring(last + 1).equalsIgnoreCase("publish");
        String literal = publish ? raw.substring(0, last).strip() : raw;
        List<String> words;
        if (!literal.startsWith("'") && !literal.startsWith("\"") && literal.length() <= 256
                && (literal.contains(" ") || literal.contains("'") || literal.contains("\""))
                && !literal.contains(" -- ") && !literal.endsWith(" --") && existingProgram(host, literal)) {
            words = publish ? List.of(literal, "publish") : List.of(literal);
        } else words = MpmRegistry.arguments(raw);
        if (words.isEmpty() || words.getFirst().isBlank()) throw new IOException("E_PATH");
        String name = words.getFirst();
        String path = resolve(name);
        if (path.endsWith(".sh")) publish = false;
        if (publish && words.size() > 2 && !words.get(1).equals("--")) throw new IOException(text("shell.ifn.run_script_publish"));
        if (publish && words.size() == 2) {
            if (!allowPublish) throw new IOException("E_PIPE");
            router.loom().publish(host, path, getPlayer());
            report(text("shell.ifn.published") + path);
            return null;
        }
        return LoomPrograms.resolve(directory, command, words, file -> {
            var mount = host.mount(file);
            return mount.volume().read(mount.name());
        });
    }

    private boolean existingProgram(LoomMachine host, String name) throws IOException {
        String path;
        try { path = resolve(name); }
        catch (IOException invalid) { return false; }
        var file = host.mount(path);
        return file.volume().read(file.name()) != null || path.lastIndexOf('.') <= path.lastIndexOf('/')
                && path.length() <= 252 && file.volume().read(file.name() + ".exl") != null;
    }

    private void launch(LoomMachine host, String path, String target) throws IOException {
        launch(host, path, target, List.of());
    }

    private void launch(LoomMachine host, String path, String target, List<String> arguments) throws IOException {
        var invocation = target == null || target.equals("legacy")
                ? new ScriptJobs.Invocation(directory, arguments) : ScriptJobs.Invocation.DEFAULT;
        launch(host, path, target, invocation, null);
    }

    private void launch(LoomMachine host, String path, String target, ScriptJobs.Invocation invocation,
                        LoomTextCommands.Pipeline pipeline) throws IOException {
        var user = getPlayer().getUUID();
        var terminal = domain;
        var server = getPlayer().getServer();
        java.util.function.BooleanSupplier delegated = () -> false;
        if (terminal != null && authorized(host)) {
            delegated = () -> {
                var player = server.getPlayerList().getPlayer(user);
                return player != null && !terminal.isRemoved() && terminal.permits(player)
                        && LoomLogin.factories(terminal.network()).containsKey(host.router());
            };
        } else if (mobile != null && authorized(host)) {
            var session = LoomLogin.session(user);
            delegated = () -> {
                var live = LoomLogin.session(user);
                return live != null && live.page() == session.page() && live.machine().equals(host.panel().machine());
            };
        }
        int job = pipeline == null
                ? host.router().kernel().submit(host, path, target, user, delegated, invocation)
                : host.router().kernel().submit(host, path, target, user, delegated, invocation, pipeline);
        report(text("shell.ifn.started_ls_job") + job + " · ps " + job + text("shell.ifn.to_view_output"));
    }

    private String text(String key) {
        return com.covalent.ifn.IfnText.text(getPlayer(), key);
    }

    private void factoryReset(LoomMachine host, String arg) throws IOException {
        if (domain != null || mobile != null || !host.canWrite(getPlayer().getUUID()))
            throw new IOException(text("shell.ifn.reset.local_only"));
        var slots = host.drive().getInternalInventory();
        var stack = slots.getStackInSlot(0);
        UUID disk = diskId(host);
        if (disk == null || !(stack.getItem() instanceof com.covalent.ifn.item.FactoryDiskItem boot))
            throw new IOException("NO VOLUME A:");
        if (disk.equals(com.covalent.ifn.item.FactoryDiskItem.id(slots.getStackInSlot(1))))
            throw new IOException("E_DUP_VOLUME");
        UUID machine = host.panel().machine();
        if (arg.isEmpty()) {
            resetDisk = disk;
            resetMachine = machine;
            report(text("shell.ifn.reset.warning"));
            return;
        }
        boolean confirmed = arg.equalsIgnoreCase("--confirm") && disk.equals(resetDisk) && machine.equals(resetMachine);
        resetDisk = null;
        resetMachine = null;
        if (!confirmed) throw new IOException(text("shell.ifn.reset.review"));
        if (host.router().loom().isBusy()) throw new IOException(text("shell.ifn.reset.busy"));

        var server = getPlayer().getServer();
        ShellPageStore.clearLocalPages(ShellPageStore.local(host, getPlayer().getUUID()).getParent());
        com.covalent.ifn.storage.FactoryVolumes.restoreBootImage(com.covalent.ifn.storage.FactoryVolumes.image(server, disk), boot.capacity());
        ScriptJobs.reset(host);
        host.router().loom().clear();
        host.router().services().load(new net.minecraft.nbt.CompoundTag());
        host.router().scriptNetwork().load(new net.minecraft.nbt.CompoundTag());
        host.router().setChanged();
        host.panel().power().configure(true, false);
        host.panel().power().configure(false, false);
        for (var player : server.getPlayerList().getPlayers()) {
            if (player != getPlayer() && player.containerMenu instanceof FactoryLoomShellMenu other
                    && other.router == host.router()) {
                other.detachPage();
                player.closeContainer();
            }
        }
        closeFile();
        resetExecution();
        directory = "/";
        paths = "";
        output = "LoomShell";
        openPage(host);
        LoomLogin.reset(host);
        report(text("shell.ifn.reset.done"));
    }

    private String sourceName(String route) {
        return switch (route) {
            case "pool" -> text("shell.ifn.main_network_pool");
            case "neoeco" -> text("shell.ifn.neo_eco_compute_subsystem");
            case "quantum" -> text("shell.ifn.quantum_computer");
            case "ae2" -> text("shell.ifn.ae2_crafting_cpu");
            case "external" -> text("shell.ifn.external_compute");
            default -> route;
        };
    }

    private String hint(String error) {
        if (error == null) return diagnostic(LoomFault.UNKNOWN);
        var known = LoomFault.lookup(error);
        if (known != null) return diagnostic(known);
        String help = switch (error) {
            case "E_IP" -> text("shell.ifn.invalid_ip");
            case "E_NO_NETWORK" -> text("shell.ifn.offline");
            case "E_COMPUTE_CONFIG" -> text("shell.ifn.check_compute");
            case "E_ENCODING" -> text("shell.ifn.encoding");
            case "E_PATH" -> text("shell.ifn.invalid_path");
            case "E_EXIST" -> text("shell.ifn.exists");
            case "E_NOTEMPTY" -> text("shell.ifn.not_empty");
            case "E_ROFS", "E_READONLY" -> text("shell.ifn.read_only");
            case "E_PIPE" -> text("shell.ifn.pipe");
            case "E_MPM_QUOTE" -> text("shell.ifn.quote");
            case "E_OUTPUT_LIMIT" -> text("shell.ifn.output_limit");
            case "E_CWD" -> text("shell.ifn.cwd_busy");
            case "E_NOTDIR" -> text("shell.ifn.expected_a_directory_got_a_file");
            case "E_COMMAND" -> text("shell.ifn.unknown_command_type_help_for_a_list");
            case "E_NOENT" -> text("shell.ifn.file_missing");
            case "E_ISDIR" -> text("shell.ifn.expected_a_file_use_ls_to_list_the_directory");
            case "E_PERM" -> text("shell.ifn.access_denied");
            case "E_DEVICE", "E_NO_DEVICE" -> text("shell.ifn.device_missing");
            case "E_SIDE" -> text("shell.ifn.use_up_down_north_south_east_or_west");
            case "WAIT_ROOT_SETUP" -> text("shell.ifn.owner_setup");
            case "NO VOLUME A:" -> text("shell.ifn.insert_a_system_disk_into_drive_slot_a");
            case "NO VOLUME B:" -> text("shell.ifn.insert_a_data_disk_into_drive_slot_b");
            case "E_LOGIN" -> text("shell.ifn.login_failed");
            case "E_NO_ROUTE" -> text("shell.ifn.factory_unreachable");
            case "E_JOB_ID" -> text("shell.ifn.run_ps_to_list_jobs_then_ps_id_for_output");
            case "E_JOB_LIMIT" -> text("shell.ifn.job_limit");
            case "E_ROUTE_LOOP" -> text("shell.ifn.route_loop");
            case "E_HOP_LIMIT" -> text("shell.ifn.hop_limit");
            case "E_BUSY" -> text("shell.ifn.a_request_is_in_progress_wait_or_type_cancel");
            default -> "";
        };
        var fault=LoomFault.from(error);
        if (fault == LoomFault.UNKNOWN) return fault.code + "  " + error;
        return fault.code + "  " + error + "  " + (help.isEmpty() ? text(fault.key) : help);
    }

    private void cancelPlan() {
        if (preview!=null) { preview.result().cancel(true); preview=null; }
    }

    private void scriptDeps(LoomMachine host,String path,Set<String> seen,List<String> rows)throws IOException{
        if(!seen.add(path))return;
        if (path.startsWith("/os/lib/mpm/") && MpmRegistry.current().index().stream().anyMatch(k -> path.equals("/os/lib/mpm/" + k + ".mpm"))) {
            rows.add(path + " · MPM");
            return;
        }
        if(seen.size()>32)throw new IOException("E_MODULE_LIMIT");
        try{
            var imports=LoomScript.imports(read(host.mount(path)));
            rows.add(path+" → "+(imports.isEmpty()?text("shell.ifn.no_dependencies"):String.join(", ",imports)));
            for(String entry:imports)if(entry.startsWith("/"))scriptDeps(host,entry,seen,rows);
        }catch(LoomScript.Fault fault){throw new IOException(fault.getMessage());}
    }

    @Override
    public void removed(net.minecraft.world.entity.player.Player player) {
        if (isServerSide()) checkpoint();
        clearPrompt();
        resetExecution();
        super.removed(player);
    }

    private void pollPlan() {
        try {
            var host=machine();
            checkSession(host);
            if (preview==null) return;
            if (host.mainGrid()!=preview.grid() || router.getLevel().getGameTime()-started>1200)
                throw new IOException("E_PLAN_EXPIRED");
            if (!preview.result().isDone()) return;
            var plan=preview.result().get();
            preview=null;
            report("plan "+plan.finalOutput().amount()+" × "+plan.finalOutput().what().getDisplayName().getString()
                    +" · "+plan.bytes()+" B · patterns "+plan.patternTimes().size());
            int shown=0;
            for(var entry:plan.missingItems()) {
                report("missing "+entry.getLongValue()+" × "+entry.getKey().getDisplayName().getString());
                if(++shown==16) break;
            }
        } catch (IOException | java.util.concurrent.ExecutionException | java.util.concurrent.CancellationException ex) {
            cancelPlan(); report("plan: "+hint(ex.getMessage()));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt(); cancelPlan(); report(hint("E_INTERRUPTED"));
        }
    }

    @Override
    public void broadcastChanges() {
        if (isServerSide() && router!=null && !passwordPrompt && getPlayer().getServer().getTickCount()%5==0) {
            try { observe(machine()); }
            catch (IOException failure) { markOffline(); }
        }
        if(isServerSide()&&beforeTop!=null && getPlayer().getServer().getTickCount()>=nextTop){
            nextTop=getPlayer().getServer().getTickCount()+20;
            try{var host=machine();
                if (collectorView) {
                    checkSession(host);
                    if (!root(host)) throw new IOException("E_PERM");
                    output=LoomEncoding.prefix("IFN / COLLECTOR  "+equipmentIp+"     [q]"+ "\n"+industrial(host,"status","")
                            +"\ncol data <path>  |  col -p [router/]ip  |  col clear\ncol hosts [page] | col train <epochs> | col deploy\n"
                            +industrial(host,"sources",""),2500);
                } else output=text("shell.ifn.ls_jobs_q_to_exit_n")+ScriptJobs.status(host,"",false,getPlayer().getUUID(),root(host));}
            catch(IOException e){output=beforeTop;beforeTop=null;report(hint(e.getMessage()));}
        }
        if (isServerSide() && remoteConnected && LoomLogin.session(getPlayer().getUUID())==null) {
            leaveRemote(); report(text("shell.ifn.remote_session_ended"));
        }
        if(isServerSide() && mobile!=null && getPlayer().getServer().getTickCount()%100==0)mobile.lease(mobile.network());
        if (isServerSide() && preview!=null) pollPlan();
        if (isServerSide() && pending!=null && router!=null) {
            var level=(ServerLevel)router.getLevel();
            int now=level.getServer().getTickCount();
            if (now!=lastTick && now>=checkAfter) {
                lastTick=now;
                try {
                    var host=machine();
                    checkSession(host);
                    if (pending!=null) {
                        var sources=host.compute().selected();
                        due-=LoomBudget.spend(level.getServer(),sources,due);
                        if (due==0) {
                            var completed=pending;
                            pending=null;
                            report(completed.run(host));
                        }
                    }
                } catch(IOException ex) { pending=null; report(hint(ex.getMessage())); }
            }
        }
        if (isServerSide() && getPlayer().getServer().getTickCount()%100==0) checkpoint();
        if (isServerSide()) syncEditorDevices();
        super.broadcastChanges();
    }

    private void save(String text, boolean close) {
        if (!isServerSide() || edited == null) return;
        saveRevision++;
        try {
            LoomEncoding.require(text);
            if (text.length() > 12000) throw new IOException("E_EDITOR_SIZE");
            var host=machine();
            checkSession(host);
            if (edited==null) throw new IOException("E_SESSION");
            if (!host.panel().machine().equals(editedMachine) || !root(host)) throw new IOException("E_PERM");
            var m=host.mount(fileName);
            if (!m.id().equals(edited.id()) || !Objects.equals(m.volume().read(m.name()),original)) throw new IOException("E_FILE_CHANGED");
            if (fileName.equals("/os/kernel") && LoomHardware.validateKernel(text) != null) throw new IOException(LoomFault.KERNEL.code);
            if (fileName.equals(MpmEnvironment.FILE)) MpmEnvironment.parse(text);
            if (fileName.equals("/os/etc/compute.json")) LoomCompute.Policy.parse(text);
            m.volume().save(m.name(),text);
            if (fileName.equals("/os/kernel") || fileName.equals("/os/etc/compute.json")) host.router().hardware().invalidate();
            original=text; fileText=text;
            report(text("shell.ifn.saved")+fileName);
            if (close) closeFile();
        } catch(IOException ex) { report(hint(ex.getMessage())); }
    }
}
