package com.covalent.ifn.loom;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

@EventBusSubscriber(modid="ifn")
final class LoomSession {
    private record Session(UUID id,Path marker) {}
    private static final Map<MinecraftServer,Session> sessions=new IdentityHashMap<>();

    static UUID enter(MinecraftServer server,UUID previous) throws IOException {
        var session=sessions.get(server);
        if(session==null) {
            UUID id=UUID.randomUUID();
            Path dir=server.getWorldPath(LevelResource.ROOT).resolve("factory/loom-sessions");
            Files.createDirectories(dir);
            Path marker=dir.resolve(id+".open");
            Files.createFile(marker);
            session=new Session(id,marker);
            sessions.put(server,session);
        }
        if(previous!=null && !session.id.equals(previous)
                && !Files.notExists(session.marker.resolveSibling(previous+".open")))
            throw new IOException("E_UNCLEAN · inspect device before recovery");
        return session.id;
    }

    @SubscribeEvent public static void stopped(ServerStoppedEvent event) {
        var session=sessions.remove(event.getServer());
        if(session!=null) try { Files.deleteIfExists(session.marker); }
        catch(IOException error) { com.mojang.logging.LogUtils.getLogger().warn("Loom shutdown marker retained",error); }
    }
}
