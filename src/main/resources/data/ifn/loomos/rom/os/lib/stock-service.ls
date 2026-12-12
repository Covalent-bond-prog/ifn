import "std/net" as net;

class StockService {
    constructor(machine) { this.machine = machine; }
    count(request) {
        return { count: this.machine.output.count(request.body.item) };
    }
}

const barrel = bind("ip:192.168.0.7").one();
const stock = new StockService(barrel);
const server = net.listen("stock", 1);
server.handle("count", request => stock.count(request));
server.serve();
