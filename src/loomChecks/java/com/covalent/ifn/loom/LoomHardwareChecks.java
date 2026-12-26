package com.covalent.ifn.loom;

import java.util.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import com.google.gson.JsonParser;

final class LoomHardwareChecks {
    private static void require(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }
    private static String resource(String path) throws IOException {
        try (var input = LoomHardwareChecks.class.getResourceAsStream(path)) {
            return new String(Objects.requireNonNull(input,path).readAllBytes(),StandardCharsets.UTF_8);
        }
    }
    static void run() throws Exception {
        var disk = UUID.randomUUID();
        var off = new LoomHardware.Status(false,1024,null,LoomFault.NO_BOOT);
        var rom = new LoomHardware.Status(true,1024,disk,null);
        var missing = new LoomHardware.Status(true,2048,null,LoomFault.NO_BOOT);
        var ready = new LoomHardware.Status(true,2048,disk,null);
        require(off.fault()==LoomFault.POWER && !off.allows("ls","") && off.allows("power",""),"Power gate");
        require(rom.fault()==LoomFault.RAM && missing.fault()==LoomFault.NO_BOOT && ready.ready(),"Boot thresholds");
        for (String cmd : List.of("run","nano","vim","mkdir","cp","mv","rm","touch","rmdir","passwd","factory-reset","env","mpm","kill","deliver","recover","print","$cmd","/os/bin/mpm"))
            require(!rom.allows(cmd,"") && !missing.allows(cmd,"") && !off.allows(cmd,""),cmd);
        require(!rom.allows("power","output on") && rom.allows("cat","/os/kernel") && rom.allows("err","1101"),"Read-only diagnostics");
        try { missing.requireReady(); throw new AssertionError("Booted without A"); }
        catch (IOException fault) { require(fault.getMessage().equals("IFN-1201"),"Missing disk code"); }
        var damaged = new LoomHardware.Status(true,2048,disk,LoomFault.VOLUME,"E_ENCODING");
        require(ready.detail().isEmpty() && !damaged.ready() && damaged.allows("cat","/os/kernel")
                && !damaged.allows("run","/home/test.ls"),"Corrupt volume maintenance gate");
        try { damaged.requireReady(); throw new AssertionError("Booted with corrupt text"); }
        catch (IOException fault) {
            require(fault.getMessage().equals("IFN-1202 E_ENCODING") && LoomFault.from(fault.getMessage()) == LoomFault.VOLUME,
                    "Boot encoding diagnostic");
        }
        String kernel = resource("/data/ifn/loomos/rom/os/kernel");
        require(LoomHardware.validateKernel(kernel)==null,"Packaged kernel");
        for (var bad : List.of("{}","[]","null",kernel.replace("sched","other"),kernel.replace("1","2"),kernel.replace("1","\"1\"")))
            require(LoomHardware.validateKernel(bad)==LoomFault.KERNEL,"Kernel " + bad);
        var policy = LoomCompute.Policy.parse(resource("/data/ifn/loomos/rom/os/etc/compute.json"));
        var nativeCpu = new LoomCompute.Source(new Object(),"ae2","ae2",1024,1024,0);
        var pool = new LoomCompute.Source(new Object(),"pool","external",0,0,0,64,64);
        var online = new LoomCompute.Inventory(List.of(nativeCpu,pool),Set.of());
        Object a = new Object(), b = new Object();
        var first = LoomHardware.allocate(a,true,policy,online,null);
        var second = LoomHardware.allocate(b,true,policy,online,null);
        require(first.total()==66 && first.external()==64 && online.sources().size()==2,"Private board and external priority");
        var budget = new LoomBudget();
        require(budget.spend(7,first.selected(),100)==66 && budget.spend(7,first.selected(),50)==0
                && budget.spend(7,second.selected(),100)==2 && budget.spend(8,second.selected(),100)==66,"Shared billing");
        var fallback = new LoomCompute.Inventory(List.of(nativeCpu),Set.of());
        require(LoomHardware.allocate(a,true,policy,fallback,null).total()==3,"Main grid fallback");
        require(LoomHardware.allocate(a,true,new LoomCompute.Policy(policy.order(),false),fallback,null).total()==2,"Local fallback");
        require(LoomHardware.allocate(a,false,policy,online,null).total()==0,"Powered down");
        require(LoomHardware.allocate(a,true,null,online,LoomFault.CONFIG).total()==2,"Invalid policy");
        require(ScriptJobs.nextQuantum(2)==8 && ScriptJobs.nextQuantum(16)==32 && ScriptJobs.nextQuantum(256)==256,"Bounded refill");
        for (String lang : List.of("zh_cn","en_us")) {
            var texts = JsonParser.parseString(resource("/assets/ifn/lang/"+lang+".json")).getAsJsonObject();
            for (var fault : LoomFault.values()) {
                require(LoomFault.lookup(fault.code)==fault && LoomFault.lookup(fault.code.substring(4))==fault,fault.code);
                require(!texts.get(fault.key).getAsString().isBlank(),fault.key);
            }
        }
        require(LoomFault.lookup("IFN-0000")==null && LoomFault.tagged("IFN-1201").equals("IFN-1201")
                && LoomFault.from("E_VOLUME_CRC")==LoomFault.VOLUME && LoomFault.from("E_NO_MEMORY")==LoomFault.ALLOCATION,"Diagnostics");
    }
}
