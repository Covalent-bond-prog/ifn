---
navigation:
  title: Cross-factory Services, Sessions and Tunnels
  parent: ifn:loom/os.md
  icon: ifn:factory_router_l3
---

# Cross-factory Services, Sessions and Tunnels

A factory can let another factory query stock or request an operation. A machine’s LAN address belongs to its own factory. A **service** running there decides what to expose. The caller contacts the remote factory router and identifies the service, version and method. The handler accesses its own machines and sends back a result.

## Preparing the two ends

**At the receiving factory**, read the router’s WAN address with goggles. The service script imports `std/net`, names the service and its version with `net.listen`, registers each method with `handle`, then calls `serve()` to start listening. Run the file and check the listener with `ps`. Closing the terminal leaves it running. Restart the job after a server restart.

**At the calling factory**, test the destination with `ping <receiver-WAN-or-name>`. Run `firewall list` and copy your factory UUID from the first line. At the receiver, the owner or SSH root enters `firewall allow <caller-UUID> <service> <version> <method>`. The rule continues to identify the caller if its address changes. Replace `allow` with `deny` to revoke it. A successful ping establishes reachability. The receiver still decides which method each caller may invoke.

A script opens a **session** with `net.connect`. To reuse the same destination, run `tunnel add <alias> <receiver-address-or-name> <service> <version>` at the calling factory. Scripts can then connect by alias. Remove an alias with `tunnel del <alias>`. Tunnel definitions and permissions stay on the router. Close each session when the script finishes using it.

## Network library

Import `"std/net" as net` in a standalone job to access the network API.

| Call | Purpose |
| --- | --- |
| `net.listen("stock", 1)` | Prepare a local service. |
| `server.handle("count", req => stock.count(req))` | Register a handler. Read the payload from req.body and identify the caller, job and request with req.caller, req.job and req.id. The return value goes back to the caller. |
| `server.serve()` | Publish the service and handle requests one at a time. Waiting yields compute. |
| `net.connect(host, "stock", 1)` | host is a string containing the receiver’s WAN address or DNS name. |
| `net.connect("remote-stock")` | Open a session using the local tunnel alias. |
| `session.request("count", {item: "minecraft:iron_ingot"})` | Wait for a structured reply. Optional arguments are a request ID string and timeout in ticks. Default 200, maximum 1200. |
| `session.close()` | Release the session. |

For 1200 ticks after completion, the server reuses the result for the same caller, method, request ID and body. A timed-out request may already have started. Reuse its ID when retrying a state-changing operation. Restarting clears sessions and short-term records. Send numbers, booleans, strings, arrays and plain objects. Device handles stay local.

Directly connected main networks need no extra route. At A, use `route add DEST_IP NEXT_HOP_IP` to relay through another reachable factory. Each hop must reach the next router over its own main network or an admitted pool connection. Routes allow up to eight hops. Remove entries with `route del DEST_IP` or `tunnel del ALIAS`.

The boot disk includes a matching pair of programs at `/os/lib/stock-service.ls` and `/os/lib/stock-client.ls`. Run `devices` at the receiving factory and use nano to replace the sample IP with the target barrel’s LAN address. The service selects the barrel by that address and exposes `count` on version 1 of `stock`. The client connects through `remote-stock` and reads `count` from the reply. To run the supplied files, use those names when configuring the tunnel and permission. To query another machine or item, save copies on the data disk and edit the service selector and the client request body respectively.
