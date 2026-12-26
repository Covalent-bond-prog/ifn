---
navigation:
  title: Lightning processing workshop
  icon: ifn:lightning_processing_controller
  parent: ifn:index.md
  position: 20
item_ids:
  - ifn:lightning_processing_controller
  - ifn:sequence_lightning
---

# Lightning processing workshop

## Structure and soundproofing

Install three range cards in the network room. Choose `lightning` for a **20×28×16** hall including floor and roof. Enclose the 16×24×14 interior with shielding inside reinforced walls. Fit a controller against the inner wall and place at least one station inside. Roof it with shielding, lamps or radiators. A powered hall rumbles every four to seven seconds.

The **22×30×17** `lightning_quiet` plan adds soundproof walls and a soundproof roof. Closing the outer doors completes the seal. An open door or a gap in the jacket only affects noise. Both plans supply four stations, an energy acceptor and an ME drive. Insert a lightning cell below the lightning emblem, power the acceptor and connect the hall cables to the factory bus. Address each station by its own IP.

## Batch accounting

Both the [overload matrix](overload_matrix.md) and these stations accept the four `lightning` recipes below. Stations reject ordinary sequences and matrix-only `overload` recipes. Each station has 36 logical faces and 16 lanes. Each step costs **two HV bolts** per batch. Final assembly costs **six more**. Every copy has a **25%** chance to yield its entire primary output twice. After collecting guaranteed output, use `sq.available` to find the excess.

This standalone LS script makes circuit boards. Substitute the IP of an online station. Provide ingredients on the main grid and ten HV bolts on the internal grid.

```
import "std/sequence" as sq;
let m = bind("ip:192.168.0.23").one();
sq.put(m, 1, "ae2lt:unoverloaded_circuit_board", 1);
sq.put(m, 9, "ae2lt:overload_crystal_dust", 1);
sq.take(m, 36, "ae2lt:overload_circuit_board", 2);
let extra = sq.available(m, 36);
if (extra > 0) {
    sq.take(m, 36, "ae2lt:overload_circuit_board", extra);
}
```

## Lightning recipes

<Recipe id="ifn:sequence/lightning_circuit" />

<Recipe id="ifn:sequence/lightning_processor" />

<Recipe id="ifn:sequence/lightning_cell" />

<Recipe id="ifn:sequence/lightning_singularity" />

## Controller and station

<RecipesFor id="ifn:lightning_processing_controller" />

<RecipesFor id="ifn:sequence_lightning" />
