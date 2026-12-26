package com.covalent.ifn.loom;

import static com.covalent.ifn.loom.LoomScript.*;

import com.covalent.ifn.loom.ScriptJobs.Job;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.CompletableFuture;

final class ScriptRpc {
    record Key(UUID machine, String service, int version) {}

    record Session(Job client, Job server, int address, Key key) {}

    record Request(
            UUID id,
            Session session,
            String method,
            Object body,
            String token,
            int expires,
            CompletableFuture<Object> result) {}

    record Receipt(UUID machine, Key key, String method, String token) {}

    record Completed(Object body, Object value, String error, int expires) {}

    private final Map<Key, Job> servers = new HashMap<>();
    private final Set<Session> sessions = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Map<UUID, Request> pending = new HashMap<>();
    private final Map<Receipt, Completed> receipts = new LinkedHashMap<>();

    Obj library(Job caller) {
        return name ->
                switch (name) {
                    case "listen" ->
                            fn(
                                    2,
                                    args -> {
                                        check(caller.privileged, "E_PERM");
                                        Key key =
                                                caller.world(
                                                        m ->
                                                                new Key(
                                                                        caller.machine,
                                                                        ScriptNetworkConfig.name(
                                                                                string(
                                                                                        args
                                                                                                .getFirst())),
                                                                        ScriptNetworkConfig.version(
                                                                                display(
                                                                                        args.get(
                                                                                                1)))));
                                        return listener(caller, key);
                                    });
                    case "connect" ->
                            (Native)
                                    args -> {
                                        check(args.size() == 1 || args.size() == 3, "E_ARITY");
                                        Session session =
                                                caller.world(m -> connect(m, caller, args));
                                        return connection(caller, session);
                                    };
                    default -> throw fault("E_METHOD " + name);
                };
    }

    private Session connect(LoomMachine machine, Job caller, List<Object> args) throws IOException {
        var target =
                args.size() == 1
                        ? machine.router().scriptNetwork().tunnel(string(args.getFirst()),machine)
                        : new ScriptNetworkConfig.Endpoint(
                                com.covalent.ifn.block.DnsServerBlockEntity.resolve(machine.mainGrid(),string(args.getFirst())),
                                ScriptNetworkConfig.name(string(args.get(1))),
                                ScriptNetworkConfig.version(display(args.get(2))));
        var router = ScriptNetworkConfig.resolve(machine, target.address());
        var key =
                new Key(
                        LoomMachine.at(router).panel().machine(),
                        target.service(),
                        target.version());
        Job server = servers.get(key);
        if (server == null || server.finished || server.stopped)
            throw new IOException("E_NO_SERVICE");
        if (sessions.stream().filter(s -> s.client == caller).count() >= 16)
            throw new IOException("E_SESSION_LIMIT");
        var session = new Session(caller, server, target.address(), key);
        sessions.add(session);
        return session;
    }

    private Obj listener(Job job, Key key) {
        return method ->
                switch (method) {
                    case "handle" ->
                            fn(
                                    2,
                                    args -> {
                                        String name = string(args.getFirst());
                                        check(
                                                name.matches("[A-Za-z_][A-Za-z_0-9.-]{0,39}"),
                                                "E_METHOD");
                                        if (!(args.get(1) instanceof Native handler))
                                            throw fault("E_FUNCTION");
                                        check(job.handlers.size() < 32, "E_METHOD_LIMIT");
                                        job.handlers.put(name, handler);
                                        return null;
                                    });
                    case "serve" -> fn(0, args -> serve(job, key));
                    default -> throw fault("E_METHOD " + method);
                };
    }

    private Object serve(Job job, Key key) {
        job.world(
                m -> {
                    m.router().services().require("network");
                    if (servers.putIfAbsent(key, job) != null)
                        throw new IOException("E_SERVICE_IN_USE");
                    return null;
                });
        while (!job.stopped) {
            job.allocated = LoomScript.retained(job.handlers.values());
            check(job.allocated + job.memory.used() <= job.capacity, "E_NO_MEMORY");
            job.state = "LISTEN " + key.service;
            Request request;
            try {
                request = job.inbox.take();
            } catch (InterruptedException ex) {
                throw new ScriptJobs.Stopped();
            }
            if (!job.world(
                    m -> {
                        if (!pending.containsKey(request.id)) return false;
                        String failure = routeError(request);
                        if (failure == null) return true;
                        finish(
                                request,
                                null,
                                failure,
                                m.router().getLevel().getServer().getTickCount());
                        return false;
                    })) continue;
            invoke(job, request);
        }
        throw new ScriptJobs.Stopped();
    }

    private void invoke(Job job, Request request) {
        Object result = null;
        String failure = null;
        try {
            Native handler = job.handlers.get(request.method);
            if (handler == null) throw fault("E_METHOD " + request.method);
            Map<String, Object> message = new HashMap<>();
            message.put("body", copy(request.body));
            message.put("caller", request.session.client.machine.toString());
            message.put("id", request.token);
            message.put("job", (long) request.session.client.id);
            result = copy(handler.call(List.of(message)));
        } catch (Fault error) {
            failure = error.getMessage();
        }
        Object value = result;
        String error = failure;
        job.world(
                m -> {
                    String routeFailure = routeError(request);
                    finish(
                            request,
                            value,
                            routeFailure == null ? error : routeFailure,
                            m.router().getLevel().getServer().getTickCount());
                    return null;
                });
    }

    private Obj connection(Job job, Session session) {
        return method ->
                switch (method) {
                    case "close" ->
                            fn(
                                    0,
                                    args ->
                                            job.world(
                                                    m -> {
                                                        sessions.remove(session);
                                                        return null;
                                                    }));
                    case "request" ->
                            (Native)
                                    args -> {
                                        check(args.size() >= 2 && args.size() <= 4, "E_ARITY");
                                        String name = string(args.getFirst());
                                        Object body = copy(args.get(1));
                                        String token =
                                                args.size() >= 3
                                                        ? string(args.get(2))
                                                        : UUID.randomUUID().toString();
                                        long timeout =
                                                args.size() == 4 ? integer(args.get(3)) : 200;
                                        check(
                                                !token.isBlank() && token.length() <= 64,
                                                "E_REQUEST_ID");
                                        check(timeout >= 1 && timeout <= 1200, "E_TIMEOUT_RANGE");
                                        var future =
                                                job.world(
                                                        m ->
                                                                submit(
                                                                        m,
                                                                        session,
                                                                        name,
                                                                        body,
                                                                        token,
                                                                        (int) timeout));
                                        job.state = "WAIT_REPLY";
                                        return copy(job.await(future));
                                    };
                    default -> throw fault("E_METHOD " + method);
                };
    }

    private CompletableFuture<Object> submit(
            LoomMachine machine,
            Session session,
            String method,
            Object body,
            String token,
            int timeout)
            throws IOException {
        if (!sessions.contains(session) || session.server.stopped || session.server.finished)
            throw new IOException("E_SESSION");
        if (ScriptNetworkConfig.resolve(machine, session.address) != session.server.router)
            throw new IOException("E_FACTORY_CHANGED");
        int now = machine.router().getLevel().getServer().getTickCount();
        var request =
                new Request(
                        UUID.randomUUID(),
                        session,
                        method,
                        body,
                        token,
                        now + timeout,
                        new CompletableFuture<>());
        if (!authorized(request)) throw new IOException("E_FIREWALL");
        Receipt key = receipt(request);
        Completed prior = receipts.get(key);
        if (prior != null) {
            if (!Objects.equals(prior.body, body)) throw new IOException("E_REQUEST_ID");
            if (prior.error != null) throw new IOException(prior.error);
            return CompletableFuture.completedFuture(prior.value);
        }
        for (Request active : pending.values()) {
            if (!receipt(active).equals(key)) continue;
            if (!Objects.equals(active.body, body)) throw new IOException("E_REQUEST_ID");
            return active.result;
        }
        if (pending.size() + receipts.size() >= 1024 || !session.server.inbox.offer(request))
            throw new IOException("E_BUSY");
        pending.put(request.id, request);
        return request.result;
    }

    private String routeError(Request r) {
        if (!authorized(r)) return "E_FIREWALL";
        try {
            var source = LoomMachine.at(r.session.client.router);
            return ScriptNetworkConfig.resolve(source, r.session.address) == r.session.server.router
                    ? null
                    : "E_FACTORY_CHANGED";
        } catch (IOException e) {
            return e.getMessage();
        }
    }

    private boolean authorized(Request request) {
        Session s = request.session;
        return sessions.contains(s)
                && servers.get(s.key) == s.server
                && s.server
                        .router
                        .scriptNetwork()
                        .allows(s.client.machine, s.key.service, s.key.version, request.method);
    }

    private Receipt receipt(Request r) {
        return new Receipt(r.session.client.machine, r.session.key, r.method, r.token);
    }

    private void finish(Request r, Object value, String error, int now) {
        if (pending.remove(r.id) == null) return;
        receipts.put(receipt(r), new Completed(r.body, value, error, now + 1200));
        if (error == null) r.result.complete(value);
        else r.result.completeExceptionally(fault(error));
    }

    void tick(int now) {
        receipts.values().removeIf(record -> now >= record.expires);
        for (Request r : List.copyOf(pending.values())) {
            if (r.session.client.stopped || r.session.server.stopped || !authorized(r))
                finish(r, null, "E_SESSION", now);
            else if (now >= r.expires) finish(r, null, "E_TIMEOUT", now);
        }
    }

    void remove(Job job) {
        servers.values().removeIf(v -> v == job);
        sessions.removeIf(s -> s.client == job || s.server == job);
    }

    void forgetMachine(UUID machine, int tick) {
        for (Request request : List.copyOf(pending.values())) {
            if (machine.equals(request.session.client.machine) || machine.equals(request.session.server.machine))
                finish(request, null, "E_SESSION", tick);
        }
        receipts.keySet().removeIf(receipt -> machine.equals(receipt.machine()) || machine.equals(receipt.key().machine()));
    }

    private static Object copy(Object value) {
        return copy(value, new int[] {0}, 0);
    }

    private static Object copy(Object value, int[] bytes, int depth) {
        check(depth <= 12 && (bytes[0] += 16) <= 4096, "E_MESSAGE_SIZE");
        if (value == null || value instanceof Long || value instanceof Boolean) return value;
        if (value instanceof String s) {
            check((bytes[0] += 2 * s.length()) <= 4096, "E_MESSAGE_SIZE");
            return s;
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> out = new LinkedHashMap<>();
            map.forEach(
                    (k, v) -> {
                        String name = string(k);
                        check(
                                name.length() <= 64 && (bytes[0] += 2 * name.length()) <= 4096,
                                "E_MESSAGE_SIZE");
                        out.put(name, copy(v, bytes, depth + 1));
                    });
            return out;
        }
        if (value instanceof List<?> list) {
            List<Object> out = new ArrayList<>();
            for (Object item : list) out.add(copy(item, bytes, depth + 1));
            return out;
        }
        throw fault("E_MESSAGE_TYPE");
    }
}
