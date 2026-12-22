package com.covalent.ifn.loom.k0;

import com.covalent.ifn.item.FactoryDiskItem;
import com.covalent.ifn.loom.LoomMachine;
import com.covalent.ifn.loom.LoomVolume;
import com.covalent.ifn.loom.ScriptJobs;
import com.covalent.ifn.loom.mpm.GitHistory;
import java.io.IOException;
import java.util.Objects;
import java.util.UUID;

public final class ProcessFiles implements GitHistory.Files {
    private final LoomMachine host;
    private final ScriptJobs.Job job;
    private final UUID boot, data;

    public ProcessFiles(LoomMachine host, ScriptJobs.Job job) {
        this.host = host;
        this.job = job;
        boot = host.status().disk();
        data = FactoryDiskItem.id(host.drive().getInternalInventory().getStackInSlot(1));
    }

    public void checkVolume(String path) throws IOException {
        if ((path.equals("/data") || path.startsWith("/data/"))
                && !Objects.equals(data, FactoryDiskItem.id(host.drive().getInternalInventory().getStackInSlot(1))))
            throw new IOException("E_CHANGED");
    }

    boolean mounted(String path) throws IOException {
        checkVolume(path);
        return data != null || !(path.equals("/data") || path.startsWith("/data/"));
    }

    LoomMachine.Mount open(String path) throws IOException {
        host.status().requireReady();
        checkVolume(path);
        boolean second = path.startsWith("/data/") || path.equals("/data");
        var file = host.mount(path);
        if (!file.id().equals(second ? data : boot)) throw new IOException("E_CHANGED");
        return file;
    }

    public boolean exists(String path) throws IOException {
        var file = open(path);
        return file.volume().isDirectory(file.name()) || file.volume().read(file.name()) != null;
    }

    public String list(String path) throws IOException {
        var file = open(path);
        if (!file.volume().isDirectory(file.name())) throw new IOException("E_NOTDIR");
        return String.join("\n", file.volume().list(file.name()));
    }

    public String entries(String path) throws IOException {
        var file = open(path);
        var names = new java.util.StringJoiner("\n");
        String prefix = file.name().equals("/") ? "/" : file.name() + "/";
        for (String name : file.volume().list(file.name())) {
            names.add(file.volume().isDirectory(prefix + name) ? name + "/" : name);
        }
        return names.toString();
    }

    private LoomMachine.Mount editable(String path) throws IOException {
        if (!job.root(host)) throw new IOException("E_PERM");
        LoomVolume.requireTextTarget(path);
        return open(path);
    }

    public void mkdir(String path) throws IOException {
        var dir = editable(path);
        dir.volume().mkdir(dir.name(), true);
    }

    public void remove(String path) throws IOException {
        var file = editable(path);
        file.volume().remove(file.name(), file.volume().isDirectory(file.name()), false);
    }

    public void transfer(String source, String target, boolean move) throws IOException {
        var src = move ? editable(source) : open(source);
        if (src.volume().isDirectory(src.name())) throw new IOException("E_ISDIR");
        var dest = editable(target);
        src.volume().transfer(src.name(), dest.volume(), dest.name(), move, false);
    }

    @Override public boolean directory(String path) throws IOException {
        var file = open(path);
        return file.volume().isDirectory(file.name());
    }

    @Override public String read(String path) throws IOException {
        String image = LoomVolume.utilitySource(path);
        if (image != null) return image;
        var file = open(path);
        return file.volume().read(file.name());
    }

    @Override public void save(String path, String value) throws IOException {
        if (!job.root(host)) throw new IOException("E_PERM");
        if (path.startsWith("/os/") && !(path.startsWith("/os/bin/") && path.endsWith(".exl")))
            throw new IOException("E_READONLY");
        var file = open(path);
        file.volume().save(file.name(), value);
    }

    void unchanged(String path, String expected) throws IOException {
        if (!Objects.equals(read(path), expected)) throw new IOException("E_CHANGED");
    }
}
