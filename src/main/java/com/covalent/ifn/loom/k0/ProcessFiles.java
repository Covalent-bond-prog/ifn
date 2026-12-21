package com.covalent.ifn.loom.k0;

import com.covalent.ifn.item.FactoryDiskItem;
import com.covalent.ifn.loom.LoomMachine;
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

    private LoomMachine.Mount open(String path) throws IOException {
        host.status().requireReady();
        boolean second = path.startsWith("/data/") || path.equals("/data");
        var file = host.mount(path);
        if (!file.id().equals(second ? data : boot)) throw new IOException("E_CHANGED");
        return file;
    }

    @Override public boolean directory(String path) throws IOException {
        var file = open(path);
        return file.volume().isDirectory(file.name());
    }

    @Override public String read(String path) throws IOException {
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
