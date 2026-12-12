package com.covalent.ifn.menu;

import appeng.api.storage.ITerminalHost;
import appeng.menu.AEBaseMenu;
import appeng.menu.guisync.GuiSync;
import appeng.menu.implementations.MenuTypeBuilder;
import com.covalent.ifn.IfnMod;
import com.covalent.ifn.block.FactoryRouterBlockEntity;
import com.covalent.ifn.loom.*;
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
    public static final List<String> COMMANDS = List.of("help","pwd","cd","ls","cat","nano","compute","print","dmesg","plan","resources","devices","inspect","cancel","run","ps","top","deps","kill","ping","resolve","firewall","route","tunnel","unpublish","orders","recover","deliver","power","passwd","factory-reset","mpm","env");
    @GuiSync(10) public String output = "LoomShell";
    @GuiSync(11) public String fileName = "";
    @GuiSync(12) public String fileText = "";
    @GuiSync(13) public String paths = "";
    private FactoryRouterBlockEntity router;
    private final com.covalent.ifn.item.FactoryWirelessTerminal.Host mobile;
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
            if (!root(host) || !host.panel().machine().equals(editedMachine)) {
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
    private UUID resetDisk;
    private UUID resetMachine;
    public boolean wireless(){return mobile!=null;}
    public boolean authorized(LoomMachine m) {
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
    private int sessionMemory;
    private String beforeTop;
    private int nextTop;

    public FactoryLoomShellMenu(MenuType<FactoryLoomShellMenu> type, int id, Inventory inventory, ITerminalHost host) {
        super(type,id,inventory,host);
        mobile=host instanceof com.covalent.ifn.item.FactoryWirelessTerminal.Host terminal?terminal:null;
        router=host instanceof FactoryRouterBlockEntity r?r:null;
        registerClientAction("line",String.class,this::handle);
        registerClientAction("saveText",String.class,this::save);
        registerClientAction("closeFile",this::closeFile);
        registerClientAction("editorDevices",String.class, query -> editorQuery =
                !fileName.isEmpty() && query.length() <= 160 ? query : "");
        if(isServerSide()){
            String playerName=getPlayer().getGameProfile().getName();
            identity=playerName+(wireless()?"@wireless":"@local");
            output="LoomShell\n输入 help 查看命令，ls / 列出目录，devices 查看设备。";
            if(mobile!=null) {
                knownHosts=mobile.hosts();var grid=mobile.network();int ip=mobile.lease(grid);
                output="IFN SSH · RAM 1 KiB · disk 1 KiB\n"+(ip==0?"DHCP: —":com.covalent.ifn.net.DeviceAddress.text(ip))+"\nssh root@<router-ip>";
                if(LoomLogin.session(getPlayer().getUUID())!=null)try{var h=machine();enterRemote();openPage(h);}catch(IOException offline){}
            } else try {
                var h=machine();
                if(h.canWrite(getPlayer().getUUID())) identity=playerName+"(root)@local";
                openPage(h);
                if(!LoomLogin.configured(h) && (savedPage==null || savedPage.isEmpty()))report(h.canWrite(getPlayer().getUUID())?"首次启动，请输入 passwd 设置 root 密码":"WAIT_ROOT_SETUP");
            }catch(IOException offline){}
        }
    }

    public void submit(String value) { sendClientAction("line",value); }
    public String prompt() {
        return identity + (wireless() && !remoteConnected ? "" : ":" + directory) + " $";
    }

    private void detachPage() {
        localPage=null; remotePage=null; savedPage=null; view=null; pageId="";
        restoredInput=""; restoredDraft=""; lastCommand=""; hasRestoredDraft=false;
        restoredTop=restoredCaret=restoredScroll=0;
    }

    private void updateMpmIndex() {
        var registry = MpmRegistry.current();
        packageIndex = registry.index();
        mpmHelp = registry.functionHelp();
        mpmTools = String.join("\n", registry.tools().keySet());
        mpmLibraries = String.join("\n", packageIndex.stream().map(p -> "/os/lib/mpm/" + p + ".mpm").toList());
    }

    private void openPage(LoomMachine host) throws IOException {
        detachPage();
        updateMpmIndex();
        if (mobile == null) localPage = ShellPageStore.local(host, getPlayer().getUUID());
        else remotePage = LoomLogin.session(getPlayer().getUUID()).page();
        pageId = UUID.randomUUID().toString();
        savedPage = localPage != null ? ShellPageStore.read(localPage) : remotePage.copy();
        sessionDisk = diskId(host);
        if (savedPage.isEmpty()) return;
        if (!Objects.equals(diskId(host), savedPage.hasUUID("systemDisk") ? savedPage.getUUID("systemDisk") : null)) return;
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
            var mount = host.mount(path);
            if (!mount.id().equals(page.getUUID("volume"))) return;
            original = page.contains("original") ? page.getString("original") : null;
            fileText = original == null ? "" : original;
            fileName = path; edited = mount; editedMachine = host.panel().machine();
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
                && !passwordPrompt && stillValid(getPlayer())) view=update;
    }

    private void checkpoint() {
        if (pageId.isEmpty() || getPlayer().getServer()==null) return;
        var page=new net.minecraft.nbt.CompoundTag();
        if (sessionDisk!=null) page.putUUID("systemDisk",sessionDisk);
        String transcript = beforeTop==null ? output : beforeTop;
        if (passwordPrompt) {
            int lastLine = transcript.lastIndexOf('\n');
            transcript = (lastLine < 0 ? "" : transcript.substring(0, lastLine)) + "\n口令输入已取消";
        }
        page.putString("output",transcript);
        page.putBoolean("top",beforeTop!=null);
        page.putString("directory",directory);
        page.putString("paths",paths);
        page.putString("history",lastCommand);
        if (edited!=null) {
            page.putString("file",fileName); page.putUUID("volume",edited.id());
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
        output="IFN SSH · ssh root@<router-ip>";
        packageIndex=List.of(); mpmTools=""; mpmLibraries=""; mpmHelp="{}";
        remoteConnected=false;
        identity=getPlayer().getGameProfile().getName()+"@wireless";
        directory="/";
        paths=""; router=null; vm=null; pending=null;
        passwordPrompt=false; cancelPlan(); closeFile();
    }

    private String resolve(String path) throws IOException {
        if (path.isBlank() || path.indexOf('\\')>=0 || path.chars().anyMatch(Character::isISOControl))
            throw new IOException("E_PATH");
        String absolute=path.startsWith("/") ? path : directory+"/"+path;
        var parts=new ArrayDeque<String>();
        for (String part:absolute.split("/")) {
            if (part.isEmpty() || part.equals(".")) continue;
            if (part.equals("..")) parts.pollLast();
            else parts.addLast(part);
        }
        return LoomVolume.path("/"+String.join("/",parts));
    }
    public void saveText(String value) {
        if (new com.google.gson.Gson().toJson(value).length()>32767) {
            output += "\nE_EDITOR_SIZE";
            return;
        }
        sendClientAction("saveText",value);
    }
    public void leaveEditor() { sendClientAction("closeFile"); }
    private void closeFile() { view=null; fileName=""; fileText=""; edited=null; original=null; editorQuery=""; editorDevices=""; }

    private void trimLocalRam(int reservedBytes){
        if(mobile==null || remoteConnected)return;
        byte[] bytes=output.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        int first=Math.max(0,bytes.length-(com.covalent.ifn.item.FactoryWirelessTerminal.Host.MEMORY-reservedBytes));
        while(first<bytes.length && (bytes[first]&0xc0)==0x80)first++;
        if(first>0)output=new String(bytes,first,bytes.length-first,java.nio.charset.StandardCharsets.UTF_8);
    }
    private void report(String message) {
        if (message.length()>2560) message=message.substring(0,2560);
        String joined = output + "\n" + message;
        output = joined.substring(Math.max(0,joined.length()-4800));
        trimLocalRam(0);
        if (vm!=null) vm.log(message);
    }

    private LoomMachine machine() throws IOException {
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

    private static LoomCompute.Policy policy(LoomMachine host) throws IOException {
        return host.computePolicy();
    }

    private void checkSession(LoomMachine host) throws IOException {
        var drive = host.drive().getInternalInventory();
        var disk = com.covalent.ifn.item.FactoryDiskItem.id(drive.getStackInSlot(0));
        int bytes = host.memory();
        if (!Objects.equals(host.panel().machine(),sessionMachine) || !Objects.equals(disk,sessionDisk) || bytes!=sessionMemory) {
            vm=null; pending=null; cancelPlan(); closeFile(); sessionMachine=host.panel().machine(); sessionDisk=disk; sessionMemory=bytes;
        }
        if (disk==null) throw new IOException("NO VOLUME A:");
        if (bytes<2048) throw new IOException("E_NO_MEMORY");
        if (vm==null) {
            read(host.mount("/os/kernel"));
            updateMpmIndex();
            vm = new LoomBuiltins(bytes);
        }
    }

    private void handle(String raw) {
        if (!isServerSide() || raw.length()>512 || raw.contains("\n")) return;
        int now=getPlayer().getServer().getTickCount();
        if (now==lastRequest) return;
        lastRequest=now;
        var pair=raw.strip().split("\\s+",2);
        String cmd=pair[0].toLowerCase(Locale.ROOT), arg=pair.length==2 ? pair[1].strip() : "";
        if (!cmd.equals("factory-reset")) { resetDisk = null; resetMachine = null; }
        try {
            if(beforeTop!=null){output=beforeTop;beforeTop=null;if(cmd.equals("q")||cmd.equals("cancel"))return;}
            if(mobile!=null && !remoteConnected){
                int bytes=raw.getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
                if(bytes>com.covalent.ifn.item.FactoryWirelessTerminal.Host.MEMORY)throw new IOException("ENOMEM");
                trimLocalRam(bytes);
            }
            if(passwordPrompt) {
                passwordPrompt=false;
                if(setPassword) {
                    setPassword=false;LoomLogin.set(machine(),(net.minecraft.server.level.ServerPlayer)getPlayer(),raw);report("root 密码已保存");return;
                }
                if(mobile==null)throw new IOException("E_LOGIN");
                var target=LoomMachine.at(LoomLogin.find(mobile.network(),loginIp));
                LoomLogin.login(target,(net.minecraft.server.level.ServerPlayer)getPlayer(),mobile.mac(),loginIp,raw);
                mobile.remember(loginIp);knownHosts=mobile.hosts();enterRemote();router=target.router();pending=null;cancelPlan();closeFile();vm=null;
                output="LoomShell";openPage(target);report("已登录 root");return;
            }
            view=null;
            lastCommand = cmd.equals("passwd") ? "passwd" : raw.strip();
            String context = List.of("ls", "cat", "nano", "cd","ping","run","ps","kill").contains(cmd) ? raw.strip() : pair[0];
            report(prompt()+" "+context);
            if(mobile!=null && cmd.equals("exit")) {
                if(remoteConnected) LoomLogin.exit(getPlayer().getUUID());
                leaveRemote();report("ssh root@<router-ip>");return;
            }
            if(mobile!=null && cmd.equals("ssh")){
                if(arg.contains("@") && !arg.startsWith("root@"))throw new IOException("E_LOGIN");
                loginIp=com.covalent.ifn.block.DnsServerBlockEntity.resolve(mobile.network(),arg.startsWith("root@")?arg.substring(5):arg);
                if ((loginIp >>> 24)==127) throw new IOException("E_NO_SSH_SERVER · localhost");
                var h=LoomMachine.at(LoomLogin.find(mobile.network(),loginIp));
                if(!LoomLogin.configured(h))throw new IOException("WAIT_ROOT_SETUP");
                passwordPrompt=true;report("请输入 root 密码");return;
            }
            if((cmd.equals("ping") || cmd.equals("resolve")) && mobile!=null && !remoteConnected){
                int ip=com.covalent.ifn.block.DnsServerBlockEntity.resolve(mobile.network(),arg);
                report(cmd.equals("resolve") ? arg+" → "+DeviceAddress.text(ip) : "收到应答 "+LoomPing.probe(null,mobile.network(),ip));return;
            }
            if(mobile!=null && LoomLogin.session(getPlayer().getUUID())==null)throw new IOException("ssh root@<router-ip>");
            if (cmd.equals("help")) { report("文件：pwd、cd <目录>、ls、cat <路径>、nano <路径>\nLoomScript：run <文件> 运行，ps <作业号> 查看输出，run <文件> publish 发布样板\n网络：resolve <域名>、ping <IPv4 或域名>、firewall list、tunnel list、route list\n全部命令：" + String.join(" ",COMMANDS)); return; }
            var host=machine();
            if (cmd.equals("factory-reset")) {
                factoryReset(host, arg);
                return;
            }
            checkSession(host);
            if(cmd.equals("passwd") && mobile==null && host.canWrite(getPlayer().getUUID())) {
                setPassword=true;passwordPrompt=true;report("请输入新的 root 密码");return;
            }
            if(!LoomLogin.configured(host))throw new IOException("首次启动，请工厂所有者在本地输入 passwd 设置 root 密码");
            if (cmd.startsWith("$") || arg.contains("$")) {
                var env = new MpmEnvironment(host);
                cmd = env.expand(pair[0]).toLowerCase(Locale.ROOT);
                arg = env.expand(arg);
            }
            if (cmd.startsWith("/os/bin/")) {
                cmd = cmd.substring(8);
                if (!cmd.equals("mpm") && !MpmRegistry.current().tools().containsKey(cmd)) throw new IOException("E_COMMAND");
            }
            cmd = MpmRegistry.expandIndex(packageIndex, cmd);
            switch (cmd) {
                case "mpm" -> {
                    if (arg.equalsIgnoreCase("index")) {
                        report("MPM · " + packageIndex.size());
                        for (int i=0; i<packageIndex.size(); i++) report("@" + (i+1) + "  " + packageIndex.get(i));
                    } else if (arg.equalsIgnoreCase("list") && !packageIndex.isEmpty()) {
                        for (String id : packageIndex) report(MpmRegistry.current().summary(id));
                    } else {
                        var request = arg.split("\\s+", 2);
                        report(MpmRegistry.current().manage(request.length == 2
                                ? request[0] + " " + MpmRegistry.expandIndex(packageIndex, request[1]) : arg));
                    }
                }
                case "env" -> report(new MpmEnvironment(host).command(arg,root(host)));
                case "resolve" -> report(arg+" → "+DeviceAddress.text(com.covalent.ifn.block.DnsServerBlockEntity.resolve(host.mainGrid(),arg)));
                case "ping" -> {
                    int ip=com.covalent.ifn.block.DnsServerBlockEntity.resolve(host.mainGrid(),arg);
                    if((ip >>> 24)!=127 && router.scriptNetwork().gateway(ip)!=null && !DeviceAddress.sameSubnet(ip,com.covalent.ifn.factory.FactoryNumbers.SUBNET,com.covalent.ifn.factory.FactoryNumbers.PREFIX)){
                        ScriptNetworkConfig.resolve(host,ip);
                        report("收到应答 "+DeviceAddress.text(ip)+" · 路由");
                    }else report("收到应答 "+LoomPing.probe(host,host.mainGrid(),ip));
                }
                case "firewall","route","tunnel" -> report(router.scriptNetwork().configure(cmd,arg,host,root(host)));
                case "ps","kill" -> report(ScriptJobs.status(host,arg,cmd.equals("kill"),getPlayer().getUUID(),root(host)));
                case "top" -> {beforeTop=output;nextTop=0;}
                case "deps" -> {
                    String path=resolve(arg);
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
                case "run" -> {
                    if(arg.isBlank())throw new IOException("run <脚本路径> [publish]");
                    int space=arg.lastIndexOf(' ');
                    boolean publishing=space>=0 && arg.substring(space+1).equalsIgnoreCase("publish");
                    String path=resolve(publishing?arg.substring(0,space).strip():arg);
                    if(publishing){
                        router.loom().publish(host,path,getPlayer());report("已发布 "+path);
                    }else{
                        int job=ScriptJobs.start(host,path,read(host.mount(path)),getPlayer().getUUID(),root(host));
                        report("已启动 LS 作业 "+job+" · ps "+job+" 查看输出");
                    }
                }
                case "unpublish" -> { String path=resolve(arg); router.loom().unpublish(host,path,getPlayer()); report("unpublished "+path); }
                case "orders" -> report(router.loom().status());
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
                case "devices" -> {
                    var members = host.panel().bus().members();
                    var devices = members.stream().filter(m -> m.needsAddress()).toList();
                    for (var m : devices) {
                        String address = m.address() == 0 ? "等待 DHCP" : com.covalent.ifn.net.DeviceAddress.text(m.address());
                        report(address + "  " + m.name());
                    }
                    report("需地址设备 " + devices.size() + " 台，另有 " + (members.size() - devices.size()) + " 个仅占频道的构件");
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
                    var grid=host.mainGrid();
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
                case "pwd" -> report(directory);
                case "cd", "ls" -> {
                    boolean change=cmd.equals("cd");
                    String dir = arg.isEmpty() ? (change ? "/" : directory) : resolve(arg);
                    var m=host.mount(dir);
                    if(!m.volume().isDirectory(m.name()) && m.volume().read(m.name())!=null) throw new IOException("E_NOTDIR");
                    var entries=m.volume().list(m.name());
                    var prefix=dir.equals("/")?"/":dir+"/";
                    paths=String.join("\n",entries.stream().map(n->prefix+n).limit(80).toList());
                    if(change) {
                        directory=dir;
                        if(remoteConnected) LoomLogin.changeDirectory(getPlayer().getUUID(),dir);
                    } else report(entries.isEmpty() ? "目录为空" : String.join("  ",entries));
                }
                case "cat" -> report(read(host.mount(resolve(arg))));
                case "nano" -> {
                    String path=resolve(arg);
                    view=null;
                    var m=host.mount(path);
                    if (!root(host)) throw new IOException("E_PERM");
                    if (m.name().equals("/") || m.volume().isDirectory(m.name())) throw new IOException("E_ISDIR");
                    original=m.volume().read(m.name());
                    if (original!=null && original.length()>12000) throw new IOException("E_EDITOR_SIZE");
                    edited=m; editedMachine=host.panel().machine(); fileText=original==null?"":original; fileName=path;
                }
                case "compute" -> {
                    var inventory=LoomCompute.discover(host.mainGrid());
                    var config=policy(host);
                    var selected=inventory.select(config);
                    var server = getPlayer().getServer();
                    report("算力来源优先级：" + String.join(" → ", config.order().stream().map(FactoryLoomShellMenu::sourceName).toList())
                            + "；自动回退：" + (config.fallback() ? "开启" : "关闭"));
                    var current = LoomCompute.meter(server, selected);
                    report(selected.isEmpty() ? "等待算力：当前策略没有可调度的设备。检查主网上行、池连接器或调整来源优先级。"
                            : "当前来源：" + sourceName(selected.getFirst().route()) + "，" + selected.size() + " 台。"
                            + "总算力 " + current.capacity() + " CU/t，合成占用 " + current.reserved()
                            + "，脚本近一秒峰值 " + current.scripts() + " CU/t");
                    for (var source : inventory.sources().stream().limit(16).toList()) {
                        var meter = LoomCompute.meter(server, List.of(source));
                        String hardware = sourceName(source.kind());
                        report((source.route().equals("pool") ? "池内 · " : "主网 · ") + hardware
                                + "　已用/总算力 " + meter.used() + "/" + meter.capacity() + " CU/t"
                                + "　可调度/总存储 " + source.bytes() + "/" + source.totalBytes() + " B　并行数 " + source.parallel());
                    }
                    if (inventory.sources().size() > 16) report("另有 " + (inventory.sources().size() - 16) + " 台设备");
                    for (String issue : inventory.unavailable()) report("算力适配器读取失败：" + issue);
                    report("配置文件 /os/etc/compute.json　单位 CU/t 表示每游戏刻的算力");
                }
                case "print" -> {
                    if (pending!=null) throw new IOException("E_BUSY");
                    var call=LoomBuiltins.parse(arg);
                    pending=m -> vm.execute(call,(ServerLevel)m.router().getLevel()); due=call.cost(); checkAfter=0;
                    report("["+due+" CU] "+arg);
                }
                case "dmesg" -> report(vm.execute(new LoomBuiltins.Call("log.tail",List.of("12")),(ServerLevel)router.getLevel()));
                default -> {
                    var f = MpmRegistry.current().tools().get(cmd);
                    if (f == null) throw new IOException("E_COMMAND");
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

    private String message(String zh, String en) {
        return ((net.minecraft.server.level.ServerPlayer)getPlayer()).clientInformation().language().startsWith("zh") ? zh : en;
    }

    private void factoryReset(LoomMachine host, String arg) throws IOException {
        if (mobile != null || !host.canWrite(getPlayer().getUUID()))
            throw new IOException(message("请由工厂所有者在本地终端恢复出厂设置。", "Use the owner's local factory terminal."));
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
            report(message("恢复出厂会擦除 A 盘上的自建文件和设置，清除密码、会话、作业和已发布的样板，重置软件路由与供电策略。B 数据盘保留。确认请输入 factory-reset --confirm。其他命令可取消。",
                    "Erase custom files and settings on A, credentials, sessions, jobs and published patterns. Reset software routes and power policy. B is preserved. Type factory-reset --confirm to proceed. Any other command cancels."));
            return;
        }
        boolean confirmed = arg.equalsIgnoreCase("--confirm") && disk.equals(resetDisk) && machine.equals(resetMachine);
        resetDisk = null;
        resetMachine = null;
        if (!confirmed) throw new IOException(message("请先输入 factory-reset，查看当前启动盘的清除范围。", "Run factory-reset first to review the current boot disk."));
        if (host.router().loom().isBusy()) throw new IOException(message("ME 订单尚未结清。输入 orders 检查订单，完成交付或回收材料后再重试。",
                "An ME order is outstanding. Check orders, then deliver or recover its contents before retrying."));

        var server = getPlayer().getServer();
        ShellPageStore.clearLocalPages(ShellPageStore.local(host, getPlayer().getUUID()).getParent());
        com.covalent.ifn.storage.FactoryVolumes.restoreBootImage(com.covalent.ifn.storage.FactoryVolumes.image(server, disk), boot.capacity());
        ScriptJobs.reset(host);
        host.router().loom().clear();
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
        cancelPlan();
        pending = null;
        vm = null;
        directory = "/";
        paths = "";
        output = "LoomShell";
        openPage(host);
        LoomLogin.reset(host);
        report(message("已恢复出厂设置。输入 passwd 为 root 设置新密码。", "Factory settings restored. Run passwd to set a new root password."));
    }

    private static String sourceName(String route) {
        return switch (route) {
            case "pool" -> "主网虚拟池";
            case "neoeco" -> "Neo ECO 计算子系统";
            case "quantum" -> "量子计算机";
            case "ae2" -> "AE2 合成 CPU";
            default -> route;
        };
    }

    private static String hint(String error) {
        String help = switch (error) {
            case "E_COMPUTE_CONFIG" -> "请检查 /os/etc/compute.json 的来源顺序和回退开关";
            case "E_PATH" -> "路径格式无效。可用绝对路径，也可先 cd /data 再输入文件名";
            case "E_NOTDIR" -> "这里需要目录，输入的是文件名";
            case "E_COMMAND" -> "未识别上面的命令。输入 help 查看命令";
            case "E_NOENT" -> "找不到文件或目录。输入 ls / 或 ls /data 核对名称";
            case "E_ISDIR" -> "这里需要文件名。输入 ls 查看目录内容";
            case "E_PERM" -> "权限不足。请使用工厂所有者账户或以 root 远程登录";
            case "E_DEVICE", "E_NO_DEVICE" -> "找不到设备。输入 devices 查看当前工厂地址";
            case "E_SIDE" -> "方向可填 up、down、north、south、east 或 west";
            case "E_NO_MEMORY" -> "可用内存不足。启动 LoomOS 至少需要 2 KiB";
            case "NO VOLUME A:" -> "请在工厂驱动器 A 槽插入系统盘";
            case "NO VOLUME B:" -> "请在工厂驱动器 B 槽插入数据盘";
            case "E_LOGIN" -> "登录失败。请核对 root 口令和连接目标";
            case "E_NO_ROUTE" -> "无法连接目标工厂。请核对路由器的主网 IP";
            case "E_JOB_ID" -> "输入 ps 查看本厂可见作业，再输入 ps 加作业号查看输出";
            case "E_JOB_LIMIT" -> "作业数量已满。用 ps 查找作业，kill 加作业号可停止";
            case "E_ROUTE_LOOP" -> "路由形成了环路。用 route list 检查各工厂的下一跳";
            case "E_HOP_LIMIT" -> "路由超过八跳。请检查目的地址与下一跳";
            case "E_BUSY" -> "已有请求正在执行。可等待完成或输入 cancel";
            default -> "";
        };
        return help.isEmpty() ? error : error + "  " + help;
    }

    private void cancelPlan() {
        if (preview!=null) { preview.result().cancel(true); preview=null; }
    }

    private static void scriptDeps(LoomMachine host,String path,Set<String> seen,List<String> rows)throws IOException{
        if(!seen.add(path))return;
        if (path.startsWith("/os/lib/mpm/") && MpmRegistry.current().index().stream().anyMatch(k -> path.equals("/os/lib/mpm/" + k + ".mpm"))) {
            rows.add(path + " · MPM");
            return;
        }
        if(seen.size()>32)throw new IOException("E_MODULE_LIMIT");
        try{
            var imports=LoomScript.imports(read(host.mount(path)));
            rows.add(path+" → "+(imports.isEmpty()?"（无依赖）":String.join(", ",imports)));
            for(String entry:imports)if(entry.startsWith("/"))scriptDeps(host,entry,seen,rows);
        }catch(LoomScript.Fault fault){throw new IOException(fault.getMessage());}
    }

    @Override
    public void removed(net.minecraft.world.entity.player.Player player) {
        if (isServerSide()) checkpoint();
        cancelPlan();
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
            cancelPlan(); report("plan: "+ex.getMessage());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt(); cancelPlan(); report("E_INTERRUPTED");
        }
    }

    @Override
    public void broadcastChanges() {
        if(isServerSide()&&beforeTop!=null && getPlayer().getServer().getTickCount()>=nextTop){
            nextTop=getPlayer().getServer().getTickCount()+20;
            try{var host=machine();output="LS 作业 · 输入 q 退出\n"+ScriptJobs.status(host,"",false,getPlayer().getUUID(),root(host));}
            catch(IOException e){output=beforeTop;beforeTop=null;report(hint(e.getMessage()));}
        }
        if (isServerSide() && remoteConnected && LoomLogin.session(getPlayer().getUUID())==null) {
            leaveRemote(); report("远程会话已结束");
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
                        var sources=LoomCompute.discover(host.mainGrid()).select(policy(host));
                        if (sources.isEmpty()) {
                            checkAfter=now+20;
                            if (!output.endsWith("等待可用算力")) report("WAIT_COMPUTE · 等待可用算力");
                        }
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

    private void save(String text) {
        if (!isServerSide() || edited==null || text.length()>12000) return;
        try {
            var host=machine();
            checkSession(host);
            if (edited==null) throw new IOException("E_SESSION");
            if (!host.panel().machine().equals(editedMachine) || !root(host)) throw new IOException("E_PERM");
            var m=host.mount(fileName);
            if (!m.id().equals(edited.id()) || !Objects.equals(m.volume().read(m.name()),original)) throw new IOException("E_FILE_CHANGED");
            if (fileName.equals(MpmEnvironment.FILE)) MpmEnvironment.parse(text);
            if (fileName.equals("/os/etc/compute.json")) LoomCompute.Policy.parse(text);
            m.volume().save(m.name(),text);
            original=text; fileText=text;
            report("已保存 "+fileName);
        } catch(IOException ex) { report(hint(ex.getMessage())); }
    }
}
