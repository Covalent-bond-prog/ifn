package com.covalent.ifn.block;

import com.covalent.ifn.factory.IFactoryDevice;
import com.covalent.ifn.registry.IfnBlockEntities;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.TreeMap;
import java.util.UUID;
import java.util.regex.Pattern;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class DfsControllerBlockEntity extends BlockEntity implements IFactoryDevice {
    public static final int CAPACITY = 16 * 1024;
    public static final int FILE_LIMIT = 4096;
    public static final int COUNT_LIMIT = 32;
    private static final Pattern PATH = Pattern.compile("/[\\p{L}\\p{N}_-][\\p{L}\\p{N}_.-]{0,63}");
    private final TreeMap<String, String> files = new TreeMap<>();
    private UUID nodeId = UUID.randomUUID();
    private int used;

    public DfsControllerBlockEntity(BlockPos pos, BlockState state) {
        super(IfnBlockEntities.DFS_CONTROLLER.get(), pos, state);
    }

    @Override public String factoryDeviceName() { return getBlockState().getBlock().getName().getString(); }
    @Override public boolean needsFactoryAddress() { return true; }

    public String id() { return nodeId.toString(); }
    public int used() { return used; }
    public int fileCount() { return files.size(); }
    public String list() { return String.join("\n", files.keySet()); }

    private static void checkPath(String path) throws IOException {
        if (!PATH.matcher(path).matches()) throw new IOException("E_DFS_PATH");
    }

    public String read(String path) throws IOException {
        checkPath(path);
        String text = files.get(path);
        if (text == null) throw new IOException("E_DFS_NO_FILE");
        return text;
    }

    private static int bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8).length;
    }

    private int store(String path, String text) throws IOException {
        checkPath(path);
        if (text.length() > FILE_LIMIT) throw new IOException("E_DFS_FILE_SIZE");
        if (!StandardCharsets.UTF_8.newEncoder().canEncode(text)) throw new IOException("E_DFS_ENCODING");
        int size = bytes(text);
        if (size > FILE_LIMIT) throw new IOException("E_DFS_FILE_SIZE");
        String old = files.get(path);
        if (old == null && files.size() >= COUNT_LIMIT) throw new IOException("E_DFS_FILE_COUNT");
        int total = used - (old == null ? 0 : bytes(old)) + size;
        if (total > CAPACITY) throw new IOException("E_DFS_FULL");
        files.put(path, text);
        used = total;
        return size;
    }

    public long write(String path, String text) throws IOException {
        int size = store(path, text);
        setChanged();
        return size;
    }

    public boolean remove(String path) throws IOException {
        String text = read(path);
        files.remove(path);
        used -= bytes(text);
        setChanged();
        return true;
    }

    private void saveNode(CompoundTag tag) {
        tag.putUUID("nodeId", nodeId);
        var stored = new CompoundTag();
        files.forEach(stored::putString);
        tag.put("files", stored);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        saveNode(tag);
    }

    @Override
    protected void collectImplicitComponents(DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        var tag = new CompoundTag();
        addEntityType(tag, getType());
        saveNode(tag);
        components.set(DataComponents.BLOCK_ENTITY_DATA, CustomData.of(tag));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        if (tag.hasUUID("nodeId")) nodeId = tag.getUUID("nodeId");
        files.clear();
        used = 0;
        var stored = tag.getCompound("files");
        for (var path : stored.getAllKeys()) {
            if (files.size() >= COUNT_LIMIT) break;
            if (!stored.contains(path, Tag.TAG_STRING)) continue;
            try {
                store(path, stored.getString(path));
            } catch (IOException ignored) {
            }
        }
    }
}
