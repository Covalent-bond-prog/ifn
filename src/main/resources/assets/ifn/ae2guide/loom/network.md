---
navigation:
  title: Query Another Factory's Inventory
  parent: ifn:loom/os.md
  icon: ifn:factory_router_l3
---

# Query Another Factory's Inventory

Equip factories A and B with boot and data disks, memory and compute, and connect both routers to the same main network. Read B's WAN address with goggles. Attach a single barrel to B's factory cable and place 17 iron ingots in it. This example expects exactly one barrel in B's device list.

1. At A, run `ping 192.168.0.1` to test the local controller, then `ping 10.0.0.22` with B's actual WAN address. Ping uses the in-game network. A wireless terminal can ping its bound main network before SSH login.
2. At A, run `firewall list`. Copy A's factory UUID from the first line. At B, as owner or SSH root, enter `firewall allow UUID_OF_A stock 1 count`. A rule matches the caller, service, version and method. B can grant different permissions to other factories.
3. At B, run `run /os/lib/stock-service.ls`. Check `ps` for `LISTEN stock`. The service binds the barrel, exposes its count method and keeps listening after the terminal closes.
4. At A, run `tunnel add remote-stock 10.0.0.22 stock 1` with B's address, then `run /os/lib/stock-client.ls`. Inspect the reply with `ps JOB_ID`. It should report 17. Change the barrel contents and rerun to get the new count.
5. At B, run `firewall deny UUID_OF_A stock 1 count`. A's next request returns `E_FIREWALL`. Stop B's service with `kill JOB_ID`. Tunnels and permissions persist on the router. Restart the service job after restarting the game.

## Network library

Import `"std/net" as net` in a standalone job to access the network API.

| Call | Purpose |
| --- | --- |
| `net.listen("stock", 1)` | Prepare a local service. |
| `server.handle("count", req => stock.count(req))` | Register a handler. Read the payload from req.body and identify the caller, job and request with req.caller, req.job and req.id. The return value goes back to the caller. |
| `server.serve()` | Publish the service and handle requests one at a time. Waiting yields compute. |
| `net.connect("10.0.0.22", "stock", 1)` | Open a session by destination factory, service and version. |
| `net.connect("remote-stock")` | Open a session using the local tunnel alias. |
| `session.request("count", {item: "minecraft:iron_ingot"})` | Wait for a structured reply. Optional arguments are a request ID string and timeout in ticks. Default 200, maximum 1200. |
| `session.close()` | Release the session. |

For 1200 ticks after completion, the server reuses the result for the same caller, method, request ID and body. A timed-out request may already have started. Reuse its ID when retrying a state-changing operation. Restarting clears sessions and short-term records. Send numbers, booleans, strings, arrays and plain objects. Device handles stay local.

Directly connected main networks need no extra route. At A, use `route add DEST_IP NEXT_HOP_IP` to relay through another reachable factory. Each hop must reach the next router over its own main network or an admitted pool connection. Routes allow up to eight hops. Remove entries with `route del DEST_IP` or `tunnel del ALIAS`.
