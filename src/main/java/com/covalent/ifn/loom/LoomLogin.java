package com.covalent.ifn.loom;

import com.covalent.ifn.IfnMod;
import com.covalent.ifn.block.FactoryRouterBlockEntity;
import com.covalent.ifn.registry.IfnAttachments;
import appeng.api.networking.IGrid;
import java.io.IOException;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

@EventBusSubscriber(modid=IfnMod.MODID)
public final class LoomLogin {
    public record Session(UUID machine,long terminal,int address,String directory, net.minecraft.nbt.CompoundTag page) {}
    private static final Map<UUID,Session> sessions=new HashMap<>();
    private static final Map<UUID,Long> nextAttempt=new HashMap<>();
    private static Path file(LoomMachine m){return m.router().getLevel().getServer().getWorldPath(LevelResource.ROOT)
            .resolve("factory/machines").resolve(m.panel().machine().toString()).resolve("root.auth");}
    public static boolean configured(LoomMachine m){return Files.isRegularFile(file(m));}
    public static void reset(LoomMachine m) throws IOException {
        Files.deleteIfExists(file(m));
        sessions.values().removeIf(s -> s.machine().equals(m.panel().machine()));
    }
    private static byte[] hash(String secret,byte[] salt)throws IOException {
        var spec=new PBEKeySpec(secret.toCharArray(),salt,120000,256);
        try{return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();}
        catch(GeneralSecurityException e){throw new IOException("E_AUTH_PROVIDER",e);}finally{spec.clearPassword();}
    }
    public static void set(LoomMachine m,ServerPlayer owner,String password)throws IOException{
        if(!m.canWrite(owner.getUUID()) || password.isBlank() || password.length()>128)throw new IOException("E_PASSWORD");
        byte[] salt=new byte[16];new SecureRandom().nextBytes(salt);
        var dest=file(m);Files.createDirectories(dest.getParent());var tmp=Files.createTempFile(dest.getParent(),"auth-",".tmp");
        try{byte[] bytes=new byte[48];System.arraycopy(salt,0,bytes,0,16);System.arraycopy(hash(password,salt),0,bytes,16,32);
            Files.write(tmp,bytes);Files.move(tmp,dest,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
        finally{Files.deleteIfExists(tmp);}
        sessions.values().removeIf(s->s.machine.equals(m.panel().machine()));
    }
    public static void login(LoomMachine m,ServerPlayer p,long terminal,int ip,String password)throws IOException{
        m.router().services().require("sshd");
        verifyPassword(m,p,password);
        nextAttempt.put(p.getUUID(), (long) p.server.getTickCount() + 40);
        sessions.put(p.getUUID(),new Session(m.panel().machine(),terminal,ip,"/", new net.minecraft.nbt.CompoundTag()));
    }

    public static void verifyPassword(LoomMachine m, ServerPlayer p, String password) throws IOException {
        m.status().requireReady();
        long now=p.server.getTickCount();
        if(now<nextAttempt.getOrDefault(p.getUUID(),0L))throw new IOException("E_AUTH_WAIT");
        nextAttempt.put(p.getUUID(),now+40);
        if(password.length()>128 || !configured(m))throw new IOException("E_LOGIN");
        byte[] saved=Files.readAllBytes(file(m));
        if(saved.length!=48 || !MessageDigest.isEqual(hash(password,Arrays.copyOf(saved,16)),Arrays.copyOfRange(saved,16,48)))throw new IOException("E_LOGIN");
        nextAttempt.remove(p.getUUID());
    }
    public static Map<FactoryRouterBlockEntity,IGrid> factories(IGrid grid) {
        var result = new LinkedHashMap<FactoryRouterBlockEntity,IGrid>();
        for (var segment : com.covalent.ifn.net.NetworkTopology.reachable(grid)) {
            for (var router : segment.getMachines(FactoryRouterBlockEntity.class))
                if (router.getMainNode().isActive() && !com.covalent.ifn.factory.ChannelGate.blocksWork(router.getMainNode().getNode()))
                    result.put(router, segment);
            for (var head : segment.getMachines(com.covalent.ifn.pool.PoolControllerBlockEntity.class))
                for (var connector : head.loadedConnectors()) {
                    if (!connector.onlineInPool()) continue;
                    for (var router : connector.subnet().getMachines(FactoryRouterBlockEntity.class))
                        if (router.getMainNode().isActive() && connector.admits(router.getMainNode().getNode()))
                            result.put(router, segment);
                }
        }
        return result;
    }

    public static FactoryRouterBlockEntity find(IGrid grid, int ip) throws IOException {
        if (grid == null || ip == 0) throw new IOException("E_NO_ROUTE");
        var all = factories(grid);
        FactoryRouterBlockEntity found = null;
        for (var router : all.keySet()) {
            if (router.getData(IfnAttachments.DEVICE_ADDRESS).address() != ip) continue;
            if (found != null) throw new IOException("E_IP_CONFLICT");
            found = router;
        }
        if (found == null || !com.covalent.ifn.net.NetworkTopology.forward(grid, all.get(found),
                com.covalent.ifn.net.NetworkIdentity.mac(found), ip)) throw new IOException("E_NO_ROUTE");
        return found;
    }
    public static Session session(UUID player){return sessions.get(player);}
    public static void changeDirectory(UUID player,String directory){
        sessions.computeIfPresent(player,(id,s)->new Session(s.machine(),s.terminal(),s.address(),directory,s.page()));
    }
    public static void disconnect(UUID machine) { sessions.values().removeIf(s -> s.machine.equals(machine)); }
    public static void exit(UUID id){sessions.remove(id);}
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e){exit(e.getEntity().getUUID());nextAttempt.remove(e.getEntity().getUUID());}
    @SubscribeEvent public static void stop(ServerStoppedEvent e){sessions.clear();nextAttempt.clear();}
}
