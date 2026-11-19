---
name: offline-world-reader
description: How to read blocks from a saved Minecraft 26.x world without starting the game (region files), used to find what blocks a stuck vehicle
metadata:
  type: reference
---

A ~70-line Python Anvil reader (NBT parser + palette lookup) answered "what is in the way" definitively in phase 11
(a lamp post and a wooded hill blocked the big tank's road). Region files: `<world>/dimensions/minecraft/overworld/region/r.X.Z.mca`.
26.x palette entries are a plain string, or a compound `{'Name': ...}`, `{'id': ..., 'properties': ...}` or `{'': name}`;
handle all four. Block index in a section: `((y&15)*16 + (z&15))*16 + (x&15)`, bits = max(4, bitlen(len(palette)-1)),
values do not span longs. Read the test copy (`testrun/saves/...`) after a run, never Ethan's live world while it runs.

**How to apply:** when a war unit is "stuck" at a place, map the top block per column around it from the saved testrun
world before guessing at the cause. See [[walk-test-traps]] for heightmap/chunk-loading traps.
