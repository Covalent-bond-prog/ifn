package com.covalent.ifn.loom.k0;

import com.covalent.ifn.loom.LoomTextCommands.*;
import com.covalent.ifn.loom.LoomVolume;
import com.covalent.ifn.loom.ScriptJobs;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class ProcessPipe {
    private final Deque<Stage> stages;
    private final Map<String, String> sources = new HashMap<>();
    private final String target, original;
    private final boolean scripted;

    ProcessPipe(Pipeline plan, ProcessFiles files) throws IOException {
        this(plan, files, false);
    }

    ProcessPipe(Pipeline plan, ProcessFiles files, boolean scripted) throws IOException {
        this.scripted = scripted;
        stages = new ArrayDeque<>(plan.stages());
        if (stages.size() > (scripted ? 8 : 7)) throw new IOException("E_PIPE");
        target = plan.target();
        if (target != null) {
            LoomVolume.requireTextTarget(target);
            if (files.directory(target)) throw new IOException("E_ISDIR");
            original = files.read(target);
            if (original != null && !plan.append()) throw new IOException("E_EXIST");
        } else original = null;
        for (var stage : stages) {
            if (stage instanceof Filter filter) filter.apply("");
            else if (stage instanceof Program program) {
                String path = program.path();
                if (!GuestDisk.script(path) && !path.endsWith(".exl") && !path.endsWith(".lvm"))
                    throw new IOException("E_SUFFIX");
                String source = files.read(path);
                if (source == null) throw new IOException("E_NOENT " + path);
                sources.put(path, source);
            }
        }
    }

    String source(String path) { return sources.get(path); }

    void failed(ScriptJobs.Job job) throws IOException {
        String text = job.captured();
        if (target == null && stages.isEmpty()) job.shellWrite(text);
    }

    Program advance(ScriptJobs.Job job) throws IOException {
        return advance(job, job.captured());
    }

    Program advance(ScriptJobs.Job job, String text) throws IOException {
        while (!stages.isEmpty()) {
            var step = stages.removeFirst();
            if (step instanceof Program program) {
                job.stage(program.path(), program.arguments(), text);
                return program;
            }
            text = ((Filter) step).apply(text);
            if (text.getBytes(StandardCharsets.UTF_8).length > LoomVolume.MAX_TEXT)
                throw new IOException("E_OUTPUT_LIMIT");
        }
        if (target == null) {
            if (scripted) job.shellWrite(text);
            else job.publish(text);
        } else {
            job.files().unchanged(target, original);
            job.files().save(target, original == null ? text : original + text);
            if (!scripted) job.publish("OK " + target);
        }
        return null;
    }
}
