import "std/solver" as solver;

let ticket = solver.next();
if (ticket == "") { return 0; }
let solution = solver.coordinateDescent(ticket);
print solver.commit(ticket, solution);
return 0;
