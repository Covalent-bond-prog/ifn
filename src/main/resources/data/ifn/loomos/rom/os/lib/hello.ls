class Counter {
    constructor(start) { this.value = start; }
    add(n) { this.value += n; }
}

function sum(values) {
    const counter = new Counter(0);
    for (const n of values) {
        if (n > 0) { counter.add(n); }
    }
    return counter.value;
}

const p = vm.alloc(4);
try {
    vm.writeU8(p + 1, sum([5, 7, -1]));
    print vm.readU8(p + 1);
} finally {
    vm.free(p);
}
