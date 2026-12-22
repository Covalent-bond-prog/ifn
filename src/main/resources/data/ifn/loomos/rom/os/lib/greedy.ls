import "std/solver" as solver;

let ticket = solver.next();
if (ticket == "") { return 0; }
let solution = solver.greedy(ticket);
print solver.commit(ticket, solution);
return 0;
