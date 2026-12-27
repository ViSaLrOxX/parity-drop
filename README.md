# PARITY DROP

**Match the bit. Make the drop.** A two-minute booth game about one rule, in plain Kotlin.

![A parity drop landing on the last turn](docs/parity-drop.png)

You are a courier on a night grid. Pick up data shards, carry them to the drop pad, and get out of the way of the drones. Everything that matters is either a **0** or a **1**: the shards, the gates, the pad, and you.

> Walking never changes your bit. Anything else flips it.

That is a real invariant, not a special effect. Your bit is `(x + y + turn) mod 2`. A step changes `x + y` by one and `turn` by one, so it cancels out. Waiting, bumping a wall, dashing, riding a belt or pulsing does not cancel, so you flip. Land on the pad with the pad's bit and the drop pays double, then x3, x4 and x5 as you chain them.

## Play it

Needs Java 11 or newer. Nothing else.

    java -jar dist/parity-drop.jar            # the window
    java -jar dist/parity-drop.jar --booth    # full screen, no Quit, resets itself when abandoned
    java -jar dist/parity-drop.jar --terminal # the same game in a terminal

First time? Choose **Learn to play**. It takes about a minute.

| | Window | Terminal |
|---|---|---|
| Walk | arrows or WASD | `w a s d` |
| Wait (flips your bit) | Space | `.` or an empty line |
| Dash two cells (2 charge) | Shift + direction, or F then a direction | `W A S D` |
| Pulse, stuns drones within 2 (3 charge) | E | `e` |
| Threat markers | T | `t` |
| Ask the house bot (makes it practice) | H | `h` |
| Undo (makes it practice) | U | `u` |
| Restart the same shift | R | |
| Pause / quit | Esc / F11 for full screen | `q` |

Several terminal moves fit on one line: `ddsW`. Other terminal commands: `daily`, `gauntlet`, `classic`, `lessons`, `demo`, `watch CODE`, `verify CODE`, `scores`, `guide`, `help`. A bare number is still a seed, as it was in v2.1.

## Rules on one page

- A shift is 40 turns. You start on 3 shields.
- **Shards.** Eight on the grid. A shard that matches your bit also gives 1 charge. Your bag holds 6.
- **The drop.** Cargo pays only at the pad: 1 shard pays 10, 2 pay 30, 4 pay 100, 6 pay 210. On the pad's bit that is x2, and each parity drop in a row adds one more, up to x5. A mismatched drop pays x1 and ends the chain. The pad then moves.
- **Loud cargo.** Carry 5 or more and tracers move every turn instead of every second one.
- **Getting hit** costs a shield, half your cargo and your chain. You are safe for the next two turns.
- **Grazing.** End a turn right beside a drone, unhurt, for 1 charge and 5 points.
- **Contracts.** Three side jobs per shift, paid the moment they are done.
- **Survive** all 40 turns for 25 per shield left. Lose, and you keep what you banked.

| Drones | | Cells | | Tiles | |
|---|---|---|---|---|---|
| Tracer | steps toward you every second turn | Shield | +1 shield | Firewall | blocks everyone |
| Hound | shortest path, rests every third turn | Freeze | stops drones | Zero / one gate | opens only for that bit |
| Interceptor | aims three steps ahead of you | Magnet | pulls shards in | Warp | out of the other one |
| Patrol | walks a line, turns at walls | Ghost | nothing can hit you | Belts (4) | one extra cell, flips you |
| Sentry | fires down its row and column every 4th turn | Double | next drop x2 | Static | drains 1 charge |
| Mirror | steps opposite to you | Bait | leaves a decoy | | |
| Echo | walks your trail, 5 turns behind | Wild bit | match both bits | | |
| Jammer | nothing matches within 2 cells | Power cell | +3 charge | | |

## What is in it

1. **One rule with depth**: shards, gates, pads, dashes, belts and warps all follow from the parity formula.
2. **Eight drone types**, each with its own movement and its own silhouette.
3. **Four tiers**, Rookie to Elite, on **twelve hand-drawn boards**, with telegraphed reinforcement waves.
4. **Eight cells, ten tiles, dash and pulse**, and a charge bar that rewards playing close to danger.
5. **Threat markers** that show every cell that could hurt you next turn. The test suite checks that no hit ever comes from an unmarked one.
6. **Gauntlet**: five shifts on one set of shields, drafting from twelve modules.
7. **Daily shift** with a rotating mutator, the same for everyone that day.
8. **Replay codes.** A whole run fits in under 80 characters. Paste one in to watch it, or to play the same shift against its ghost.
9. **A leaderboard that checks itself.** Records store the replay, never the score. Loading the file replays every run, so editing it can delete a record but cannot invent one.
10. **The house bot** sets a score to beat on every shift, plays behind the title, and answers hints. It cannot see future spawns.
11. **Six one-idea lessons, 24 contracts, 40 achievements**, a field guide and career totals.
12. **Booth mode**, five palettes (one red-green safe, one high contrast), a reduced-motion setting, and no sound at all.
13. **Classic v2.1** kept frame for frame, locked by 40 transcripts recorded from the original engine.

![Choosing a tier](docs/tiers.png)

## Build and test

Needs a JDK (11+) and JetBrains `kotlinc` on the PATH. There is no Gradle and nothing to download.

    ./build.sh          # or build.bat: makes dist/parity-drop.jar and build/parity-drop.jar
    ./build.sh test     # 1,430 tests, about a minute
    ./build.sh docs     # tests, then regenerates the checklist below and docs/
    ./build.sh verify   # plays a full shift through the real window with OS key events

The v2.1 commands still work unchanged:

    kotlinc src/main/kotlin -include-runtime -d build/parity-drop.jar
    java -jar build/parity-drop.jar [seed]
    kotlinc src/main/kotlin src/test/kotlin -include-runtime -d build/parity-drop-tests.jar
    java -cp build/parity-drop-tests.jar paritydrop.GameTestKt

In IntelliJ IDEA, open the folder and use the shared run configurations: Play, Play in booth mode, All tests, Engine tests.

## How it is put together

| | |
|---|---|
| `src/main/.../Shift.kt` | The v3 engine. One class, no clock, no global randomness. `act(Action)` is its only input |
| `src/main/.../Parts.kt`, `Tuning.kt`, `Sector.kt` | The vocabulary: bits, actions, tiles, drones; every balance number; the boards |
| `src/main/.../Codec.kt`, `Records.kt`, `Modes.kt`, `Profile.kt` | Replay codes and ghosts; the verified leaderboard; daily, gauntlet, lessons; career and settings |
| `src/main/.../Bot.kt` | Beam search over copies of the real engine |
| `src/main/.../Game.kt` | Classic, the v2.1 engine and public API |
| `src/main/.../Terminal.kt`, `Main.kt` | The terminal front end |
| `src/ui/...` | `App.kt` is the whole window as a state machine with no window; `Painter.kt` draws it; `ParityDropSwing.kt` is the thin Swing shell |
| `src/test`, `src/uitest` | Engine tests and window tests |
| `src/dev/...` | `Shots.kt` makes the images in `docs/`; `AutoPlayer.kt` is the v2.1 demo bot |

**Determinism.** A `ShiftConfig` plus a list of actions *is* the run. Ghosts, codes, undo, the leaderboard and the bot are all built on that one property.

## Assumptions

Decisions made without asking, so you can disagree with them:

- The v3 rules are a new engine beside `Game.kt`, not edits inside it. v2.1's API, seeds and behaviour are unchanged. The one fix is that boards too small to hold a drone now deal instead of hanging.
- A run keeps its banked score after a loss, because at a booth a score of zero is a bad goodbye.
- The daily uses the machine's local date. There is no server; leaderboards are per machine, and codes are how runs travel.
- The replay checksum catches typos. It is not a signature, and nothing relies on it being one: a forged code still has to be a legal run, and a legal run is a fair score. It does mean someone could submit the bot's run as their own.
- Records, career and settings live in two small text files in `~/.parity-drop`. `--data DIR` moves them.
- Hints and undo are free, and make the run unranked.
- Licensed MIT, as the hackathon needs an open-source licence at the root.
- No Cloud9, JetBrains or Riot names, logos or art appear in the game.

## Feature checklist

A feature here means one behaviour you could check for yourself, such as "a tracer cannot follow you through a gate". It is a fine-grained count: the thirteen headings above are the features in the ordinary sense. Where a table of content drives the game (drones, boards, palettes), each entry is tested and listed on its own. Regression, fuzz and golden-transcript tests are left out of the count.

<!-- checklist:start -->

**1168 features, each backed by a passing test of the same ID.** Generated by `AllTestsKt --checklist README.md`; do not edit by hand.

<details>
<summary><b>Classic mode</b>: 12 (code: Game.kt; tests: GameTest.kt)</summary>

- [x] 0001 Classic pays 10, 20, 30 for shards on consecutive turns `CLS-062`
- [x] 0002 A Classic combo ends on the first turn without a shard `CLS-063`
- [x] 0003 Standing beside a drone in Classic burns a shield each turn `CLS-064`
- [x] 0004 Classic shields recover on a turn spent clear of drones `CLS-065`
- [x] 0005 Touching a Classic drone throws you to a far cell `CLS-066`
- [x] 0006 Classic ends in a loss when the last shield burns `CLS-067`
- [x] 0007 A Classic game survives to a win at turn 40 `CLS-068`
- [x] 0008 Classic never spawns the v3 cells `CLS-075`
- [x] 0009 Classic stops you at the edge going up `CLS-077`
- [x] 0010 Classic stops you at the edge going down `CLS-078`
- [x] 0011 Classic stops you at the edge going left `CLS-079`
- [x] 0012 Classic stops you at the edge going right `CLS-080`

</details>

<details>
<summary><b>Moving</b>: 33 (code: Shift.kt; tests: RuleTests.kt)</summary>

- [x] 0013 Walking up moves the courier one cell up `MOV-001`
- [x] 0014 Walking down moves the courier one cell down `MOV-002`
- [x] 0015 Walking left moves the courier one cell left `MOV-003`
- [x] 0016 Walking right moves the courier one cell right `MOV-004`
- [x] 0017 Waiting leaves the courier where it is `MOV-005`
- [x] 0018 A walk takes exactly one turn `MOV-006`
- [x] 0019 A wait takes exactly one turn `MOV-007`
- [x] 0020 A dash takes exactly one turn `MOV-008`
- [x] 0021 A pulse takes exactly one turn `MOV-009`
- [x] 0022 Walking up off the edge of the board goes nowhere `MOV-010`
- [x] 0023 Walking down off the edge of the board goes nowhere `MOV-011`
- [x] 0024 Walking left off the edge of the board goes nowhere `MOV-012`
- [x] 0025 Walking right off the edge of the board goes nowhere `MOV-013`
- [x] 0026 A firewall stops a courier walking up `MOV-014`
- [x] 0027 A firewall stops a courier walking down `MOV-015`
- [x] 0028 A firewall stops a courier walking left `MOV-016`
- [x] 0029 A firewall stops a courier walking right `MOV-017`
- [x] 0030 A bump still costs the turn `MOV-018`
- [x] 0031 Dashing up moves two cells up `MOV-019`
- [x] 0032 Dashing down moves two cells down `MOV-020`
- [x] 0033 Dashing left moves two cells left `MOV-021`
- [x] 0034 Dashing right moves two cells right `MOV-022`
- [x] 0035 A dash costs 2 charge `MOV-023`
- [x] 0036 A dash without the charge for it is refused and costs nothing `MOV-024`
- [x] 0037 A dash cannot go through a firewall `MOV-025`
- [x] 0038 A dash cannot land in a firewall `MOV-026`
- [x] 0039 A dash cannot land off the board `MOV-027`
- [x] 0040 A dash can cross a gate that is shut `MOV-028`
- [x] 0041 A dash scoops up a shard it passes over `MOV-029`
- [x] 0042 A dash picks up both the shard it crosses and the one it lands on `MOV-030`
- [x] 0043 The trail remembers every cell the courier ended a turn on `MOV-032`
- [x] 0044 Nothing can be played once the shift is over `MOV-033`
- [x] 0045 Walking and waiting are always allowed, even into a wall `MOV-034`

</details>

<details>
<summary><b>The parity rule</b>: 35 (code: Parts.kt, Shift.kt; tests: RuleTests.kt)</summary>

- [x] 0046 Walking up keeps your bit `BIT-001`
- [x] 0047 Walking down keeps your bit `BIT-002`
- [x] 0048 Walking left keeps your bit `BIT-003`
- [x] 0049 Walking right keeps your bit `BIT-004`
- [x] 0050 Waiting flips your bit `BIT-005`
- [x] 0051 Waiting twice puts your bit back `BIT-006`
- [x] 0052 Bumping a wall to the north flips your bit `BIT-007`
- [x] 0053 Bumping a wall to the south flips your bit `BIT-008`
- [x] 0054 Bumping a wall to the west flips your bit `BIT-009`
- [x] 0055 Bumping a wall to the east flips your bit `BIT-010`
- [x] 0056 Dashing up flips your bit `BIT-011`
- [x] 0057 Dashing down flips your bit `BIT-012`
- [x] 0058 Dashing left flips your bit `BIT-013`
- [x] 0059 Dashing right flips your bit `BIT-014`
- [x] 0060 Pulsing flips your bit `BIT-015`
- [x] 0061 A belt running up flips your bit (^) `BIT-016`
- [x] 0062 A belt running down flips your bit (v) `BIT-017`
- [x] 0063 A belt running left flips your bit (&lt;) `BIT-018`
- [x] 0064 A belt running right flips your bit (>) `BIT-019`
- [x] 0065 A warp an even distance away keeps your bit `BIT-020`
- [x] 0066 A warp an odd number of cells away flips your bit `BIT-021`
- [x] 0067 On Open Grid, no walk without a belt or warp ever flips your bit `BIT-022`
- [x] 0068 On Crossroads, no walk without a belt or warp ever flips your bit `BIT-023`
- [x] 0069 On Server Racks, no walk without a belt or warp ever flips your bit `BIT-024`
- [x] 0070 On Twin Warp, no walk without a belt or warp ever flips your bit `BIT-025`
- [x] 0071 On Gatehouse, no walk without a belt or warp ever flips your bit `BIT-026`
- [x] 0072 On Belt Line, no walk without a belt or warp ever flips your bit `BIT-027`
- [x] 0073 On Static Shore, no walk without a belt or warp ever flips your bit `BIT-028`
- [x] 0074 On The Spine, no walk without a belt or warp ever flips your bit `BIT-029`
- [x] 0075 On Loophole, no walk without a belt or warp ever flips your bit `BIT-030`
- [x] 0076 On Crossfire, no walk without a belt or warp ever flips your bit `BIT-031`
- [x] 0077 On Foundry, no walk without a belt or warp ever flips your bit `BIT-032`
- [x] 0078 On Blacksite, no walk without a belt or warp ever flips your bit `BIT-033`
- [x] 0079 Every flip is counted and announced `BIT-034`
- [x] 0080 A straight walk announces no flip `BIT-035`

</details>

<details>
<summary><b>Shards and cargo</b>: 27 (code: Shift.kt; tests: RuleTests.kt)</summary>

- [x] 0081 Walking onto a shard on 0 puts it aboard `SHD-001`
- [x] 0082 Walking onto a shard on 1 puts it aboard `SHD-002`
- [x] 0083 A shard on 0 gives 1 charge to a courier on 0 `SHD-003`
- [x] 0084 A shard on 1 gives 1 charge to a courier on 1 `SHD-004`
- [x] 0085 A shard on 0 gives no charge to a courier on 1 `SHD-005`
- [x] 0086 A shard on 1 gives no charge to a courier on 0 `SHD-006`
- [x] 0087 Charge stops at a full bar of 6 `SHD-007`
- [x] 0088 The bag holds 6 shards `SHD-008`
- [x] 0089 A full bag leaves the shard on the floor and says so `SHD-009`
- [x] 0090 Shards score nothing until they are dropped `SHD-010`
- [x] 0091 Cargo is loud from 5 shards up `SHD-011`
- [x] 0092 Every turn spent loud is counted `SHD-012`
- [x] 0093 A shift opens with 8 shards on the grid `SHD-013`
- [x] 0094 A collected shard is replaced the same turn `SHD-014`
- [x] 0095 Both bits turn up among the shards about equally `SHD-015`
- [x] 0096 On Open Grid, shards only ever lie on open floor, one to a cell `SHD-016`
- [x] 0097 On Crossroads, shards only ever lie on open floor, one to a cell `SHD-017`
- [x] 0098 On Server Racks, shards only ever lie on open floor, one to a cell `SHD-018`
- [x] 0099 On Twin Warp, shards only ever lie on open floor, one to a cell `SHD-019`
- [x] 0100 On Gatehouse, shards only ever lie on open floor, one to a cell `SHD-020`
- [x] 0101 On Belt Line, shards only ever lie on open floor, one to a cell `SHD-021`
- [x] 0102 On Static Shore, shards only ever lie on open floor, one to a cell `SHD-022`
- [x] 0103 On The Spine, shards only ever lie on open floor, one to a cell `SHD-023`
- [x] 0104 On Loophole, shards only ever lie on open floor, one to a cell `SHD-024`
- [x] 0105 On Crossfire, shards only ever lie on open floor, one to a cell `SHD-025`
- [x] 0106 On Foundry, shards only ever lie on open floor, one to a cell `SHD-026`
- [x] 0107 On Blacksite, shards only ever lie on open floor, one to a cell `SHD-027`

</details>

<details>
<summary><b>The drop</b>: 39 (code: Shift.kt; tests: RuleTests.kt)</summary>

- [x] 0108 Dropping 1 on the wrong bit banks 10 `DRP-001`
- [x] 0109 A parity drop of 1 banks 20 `DRP-002`
- [x] 0110 Dropping 2 on the wrong bit banks 30 `DRP-003`
- [x] 0111 A parity drop of 2 banks 60 `DRP-004`
- [x] 0112 Dropping 3 on the wrong bit banks 60 `DRP-005`
- [x] 0113 A parity drop of 3 banks 120 `DRP-006`
- [x] 0114 Dropping 4 on the wrong bit banks 100 `DRP-007`
- [x] 0115 A parity drop of 4 banks 200 `DRP-008`
- [x] 0116 Dropping 5 on the wrong bit banks 150 `DRP-009`
- [x] 0117 A parity drop of 5 banks 300 `DRP-010`
- [x] 0118 Dropping 6 on the wrong bit banks 210 `DRP-011`
- [x] 0119 A parity drop of 6 banks 420 `DRP-012`
- [x] 0120 With a chain of 1, a parity drop pays x3 `DRP-013`
- [x] 0121 With a chain of 2, a parity drop pays x4 `DRP-014`
- [x] 0122 With a chain of 3, a parity drop pays x5 `DRP-015`
- [x] 0123 With a chain of 4, a parity drop pays x5 `DRP-016`
- [x] 0124 The chain stops growing at 4, which pays x5 `DRP-017`
- [x] 0125 A mismatched drop pays x1 however long the chain was `DRP-018`
- [x] 0126 A mismatched drop ends the chain and says so `DRP-019`
- [x] 0127 Rookie pays 100% for a drop `DRP-020`
- [x] 0128 Agent pays 125% for a drop `DRP-021`
- [x] 0129 Veteran pays 160% for a drop `DRP-022`
- [x] 0130 Elite pays 200% for a drop `DRP-023`
- [x] 0131 Dropping empties the bag `DRP-024`
- [x] 0132 Standing on the pad with nothing aboard does nothing `DRP-025`
- [x] 0133 An empty visit to the pad does not break the chain `DRP-026`
- [x] 0134 Waiting on the pad cannot bank the same cargo twice `DRP-027`
- [x] 0135 The pad moves after every drop `DRP-028`
- [x] 0136 A new pad lands at least 3 cells from you `DRP-029`
- [x] 0137 The pad asks for each bit about half the time `DRP-030`
- [x] 0138 A dash onto the pad drops too `DRP-031`
- [x] 0139 Arriving on the pad by belt drops too `DRP-032`
- [x] 0140 The quoted drop value is what you are paid, matched or not `DRP-033`
- [x] 0141 The pad shows as matched only when a walk in would match `DRP-034`
- [x] 0142 The shift remembers its biggest drop `DRP-035`
- [x] 0143 Full loads are counted `DRP-036`
- [x] 0144 The turn of the first drop is remembered `DRP-037`
- [x] 0145 A drop in the last five turns counts as a late drop `DRP-038`
- [x] 0146 A parity drop and a plain drop are announced differently `DRP-039`

</details>

<details>
<summary><b>Shields, hits and grazing</b>: 28 (code: Shift.kt; tests: RuleTests.kt)</summary>

- [x] 0147 A shift starts on 3 shields `HIT-001`
- [x] 0148 Being hit costs one shield `HIT-002`
- [x] 0149 Being hit spills half your cargo, rounded up `HIT-003`
- [x] 0150 Spilled shards land around you and can be picked up again `HIT-004`
- [x] 0151 Spilled shards with nowhere to land are gone `HIT-005`
- [x] 0152 Being hit breaks your chain `HIT-006`
- [x] 0153 You cannot be hit again for the next two turns `HIT-007`
- [x] 0154 The drone that hit you is stunned for three turns `HIT-008`
- [x] 0155 Losing the last shield ends the shift `HIT-009`
- [x] 0156 Score already banked survives a loss `HIT-010`
- [x] 0157 Unbanked cargo is worth nothing at the end `HIT-011`
- [x] 0158 Surviving with 1 shield adds 25 `HIT-012`
- [x] 0159 Surviving with 2 shields adds 50 `HIT-013`
- [x] 0160 Surviving with 3 shields adds 75 `HIT-014`
- [x] 0161 A lost shift earns no survival bonus `HIT-015`
- [x] 0162 Surviving on the last turn wins the shift `HIT-016`
- [x] 0163 Grazing a drone gives 1 charge and 5 points `HIT-017`
- [x] 0164 Hanging around beside the same drone grazes it only once `HIT-018`
- [x] 0165 Get more than three cells clear and a drone can be grazed again `HIT-019`
- [x] 0166 Stepping back three cells is not far enough to graze the same drone again `HIT-020`
- [x] 0167 Grazing two drones at once pays for both `HIT-021`
- [x] 0168 A diagonal drone is not a graze `HIT-022`
- [x] 0169 A stunned drone cannot be grazed `HIT-023`
- [x] 0170 The turn you are hit, nothing counts as a graze `HIT-024`
- [x] 0171 A graze on Rookie pays 5 `HIT-025`
- [x] 0172 A graze on Agent pays 6 `HIT-026`
- [x] 0173 A graze on Veteran pays 8 `HIT-027`
- [x] 0174 A graze on Elite pays 10 `HIT-028`

</details>

<details>
<summary><b>Pulse</b>: 11 (code: Shift.kt; tests: RuleTests.kt)</summary>

- [x] 0175 A pulse costs 3 charge `PUL-001`
- [x] 0176 A pulse without the charge for it is refused and costs nothing `PUL-002`
- [x] 0177 A pulse reaches a drone 1 cell away `PUL-003`
- [x] 0178 A pulse reaches a drone 2 cells away `PUL-004`
- [x] 0179 A pulse does not reach a drone 3 cells away `PUL-005`
- [x] 0180 A pulse goes through walls `PUL-006`
- [x] 0181 One pulse stuns every drone in reach `PUL-007`
- [x] 0182 A pulsed drone sleeps through your next three turns `PUL-008`
- [x] 0183 A pulse protects you on the turn you use it `PUL-009`
- [x] 0184 A pulse with nothing in reach still costs the charge and the turn `PUL-010`
- [x] 0185 The pulse announces its reach for the ring on screen `PUL-011`

</details>

<details>
<summary><b>Cells</b>: 48 (code: Shift.kt; tests: RuleTests.kt)</summary>

- [x] 0186 Walking onto a Shield cell uses it up at once `CEL-001`
- [x] 0187 Picking up a Shield cell announces it by name `CEL-002`
- [x] 0188 Real shifts deal the Shield cell `CEL-004`
- [x] 0189 Walking onto a Freeze cell uses it up at once `CEL-005`
- [x] 0190 Picking up a Freeze cell announces it by name `CEL-006`
- [x] 0191 Real shifts deal the Freeze cell `CEL-008`
- [x] 0192 Walking onto a Magnet uses it up at once `CEL-009`
- [x] 0193 Picking up a Magnet announces it by name `CEL-010`
- [x] 0194 Real shifts deal the Magnet `CEL-012`
- [x] 0195 Walking onto a Ghost uses it up at once `CEL-013`
- [x] 0196 Picking up a Ghost announces it by name `CEL-014`
- [x] 0197 Real shifts deal the Ghost `CEL-016`
- [x] 0198 Walking onto a Double uses it up at once `CEL-017`
- [x] 0199 Picking up a Double announces it by name `CEL-018`
- [x] 0200 Real shifts deal the Double `CEL-020`
- [x] 0201 Walking onto a Bait uses it up at once `CEL-021`
- [x] 0202 Picking up a Bait announces it by name `CEL-022`
- [x] 0203 Real shifts deal the Bait `CEL-024`
- [x] 0204 Walking onto a Wild bit uses it up at once `CEL-025`
- [x] 0205 Picking up a Wild bit announces it by name `CEL-026`
- [x] 0206 Real shifts deal the Wild bit `CEL-028`
- [x] 0207 Walking onto a Power cell uses it up at once `CEL-029`
- [x] 0208 Picking up a Power cell announces it by name `CEL-030`
- [x] 0209 Real shifts deal the Power cell `CEL-032`
- [x] 0210 A shield cell restores one shield `CEL-033`
- [x] 0211 A shield cell cannot go past the cap `CEL-034`
- [x] 0212 A freeze cell stops drones that turn and for three more `CEL-035`
- [x] 0213 A magnet pulls in all eight neighbours `CEL-036`
- [x] 0214 A magnet lasts five more turns `CEL-037`
- [x] 0215 A magnet cannot overfill the bag `CEL-038`
- [x] 0216 A ghost walks through drones unhurt `CEL-039`
- [x] 0217 A ghost walks through a beam unhurt `CEL-040`
- [x] 0218 A ghost cannot graze `CEL-041`
- [x] 0219 Ghosting lasts four more turns `CEL-042`
- [x] 0220 A double cell doubles the next drop `CEL-043`
- [x] 0221 A double cell is spent by one drop `CEL-044`
- [x] 0222 A double cell waits as long as it takes `CEL-045`
- [x] 0223 Bait draws tracers away from you `CEL-046`
- [x] 0224 Bait lasts six more turns, then is gone `CEL-047`
- [x] 0225 On a wild bit, a shard on 0 matches from either side `CEL-048`
- [x] 0226 On a wild bit, a shard on 1 matches from either side `CEL-049`
- [x] 0227 On a wild bit, any pad is a parity drop `CEL-050`
- [x] 0228 On a wild bit, both gates are open `CEL-051`
- [x] 0229 A wild bit lasts five more turns `CEL-052`
- [x] 0230 A power cell adds 3 charge `CEL-053`
- [x] 0231 A power cell cannot overfill the bar `CEL-054`
- [x] 0232 A cell appears every eighth turn if the last one is gone `CEL-055`
- [x] 0233 There is never more than one cell on the grid `CEL-056`

</details>

<details>
<summary><b>Tiles</b>: 38 (code: Shift.kt, Sector.kt; tests: RuleTests.kt)</summary>

- [x] 0234 The zero gate opens for a courier on 0 `TIL-001`
- [x] 0235 The zero gate stays shut to a courier on 1 `TIL-002`
- [x] 0236 Wait once and the zero gate opens `TIL-003`
- [x] 0237 Bumping a shut zero gate flips you onto its bit `TIL-004`
- [x] 0238 The one gate opens for a courier on 1 `TIL-006`
- [x] 0239 The one gate stays shut to a courier on 0 `TIL-007`
- [x] 0240 Wait once and the one gate opens `TIL-008`
- [x] 0241 Bumping a shut one gate flips you onto its bit `TIL-009`
- [x] 0242 Walking out of a gate is never blocked `TIL-011`
- [x] 0243 A belt running up carries you one extra cell `TIL-012`
- [x] 0244 A belt running down carries you one extra cell `TIL-013`
- [x] 0245 A belt running left carries you one extra cell `TIL-014`
- [x] 0246 A belt running right carries you one extra cell `TIL-015`
- [x] 0247 Belts carry you once, even onto another belt `TIL-016`
- [x] 0248 Standing still on a belt does not move you again `TIL-017`
- [x] 0249 A belt pushing into a wall leaves you on the belt `TIL-018`
- [x] 0250 A belt will not push you into a shut gate `TIL-019`
- [x] 0251 A belt will carry you through a gate that is open for you `TIL-020`
- [x] 0252 A belt picks nothing up from the belt cell, only where you end `TIL-021`
- [x] 0253 Stepping on a warp puts you out of the other one `TIL-022`
- [x] 0254 Warps work both ways `TIL-023`
- [x] 0255 Waiting on a warp does not send you back `TIL-024`
- [x] 0256 A belt can feed a warp `TIL-025`
- [x] 0257 A dash can land on a warp `TIL-026`
- [x] 0258 Static drains 1 charge when you step in `TIL-027`
- [x] 0259 Static drains nothing from an empty bar `TIL-028`
- [x] 0260 Standing in static does not keep draining `TIL-029`
- [x] 0261 Dashing clean over static costs no extra charge `TIL-030`
- [x] 0262 The field guide explains floor `TIL-032`
- [x] 0263 The field guide explains firewall `TIL-034`
- [x] 0264 The field guide explains zero gate `TIL-036`
- [x] 0265 The field guide explains one gate `TIL-038`
- [x] 0266 The field guide explains warp `TIL-040`
- [x] 0267 The field guide explains belt up `TIL-042`
- [x] 0268 The field guide explains belt down `TIL-044`
- [x] 0269 The field guide explains belt left `TIL-046`
- [x] 0270 The field guide explains belt right `TIL-048`
- [x] 0271 The field guide explains static `TIL-050`

</details>

<details>
<summary><b>Drones</b>: 71 (code: Shift.kt, Parts.kt; tests: DroneTests.kt)</summary>

- [x] 0272 Walking into a Tracer costs a shield `DRN-001`
- [x] 0273 A hit stuns the Tracer that landed it `DRN-002`
- [x] 0274 Pulsing beside a Tracer stuns it `DRN-003`
- [x] 0275 You can walk over a stunned Tracer unhurt `DRN-004`
- [x] 0276 A stunned Tracer stays exactly where it is `DRN-005`
- [x] 0277 A freeze cell holds a Tracer still `DRN-006`
- [x] 0278 Walking into a frozen Tracer still hurts `DRN-007`
- [x] 0279 The field guide explains the Tracer `DRN-009`
- [x] 0280 Walking into a Hound costs a shield `DRN-011`
- [x] 0281 A hit stuns the Hound that landed it `DRN-012`
- [x] 0282 Pulsing beside a Hound stuns it `DRN-013`
- [x] 0283 You can walk over a stunned Hound unhurt `DRN-014`
- [x] 0284 A stunned Hound stays exactly where it is `DRN-015`
- [x] 0285 A freeze cell holds a Hound still `DRN-016`
- [x] 0286 Walking into a frozen Hound still hurts `DRN-017`
- [x] 0287 The field guide explains the Hound `DRN-019`
- [x] 0288 Walking into an Interceptor costs a shield `DRN-021`
- [x] 0289 A hit stuns the Interceptor that landed it `DRN-022`
- [x] 0290 Pulsing beside an Interceptor stuns it `DRN-023`
- [x] 0291 You can walk over a stunned Interceptor unhurt `DRN-024`
- [x] 0292 A stunned Interceptor stays exactly where it is `DRN-025`
- [x] 0293 A freeze cell holds an Interceptor still `DRN-026`
- [x] 0294 Walking into a frozen Interceptor still hurts `DRN-027`
- [x] 0295 The field guide explains the Interceptor `DRN-029`
- [x] 0296 Walking into a Patrol costs a shield `DRN-031`
- [x] 0297 A hit stuns the Patrol that landed it `DRN-032`
- [x] 0298 Pulsing beside a Patrol stuns it `DRN-033`
- [x] 0299 You can walk over a stunned Patrol unhurt `DRN-034`
- [x] 0300 A stunned Patrol stays exactly where it is `DRN-035`
- [x] 0301 A freeze cell holds a Patrol still `DRN-036`
- [x] 0302 Walking into a frozen Patrol still hurts `DRN-037`
- [x] 0303 The field guide explains the Patrol `DRN-039`
- [x] 0304 Walking into a Sentry costs a shield `DRN-041`
- [x] 0305 A hit stuns the Sentry that landed it `DRN-042`
- [x] 0306 Pulsing beside a Sentry stuns it `DRN-043`
- [x] 0307 You can walk over a stunned Sentry unhurt `DRN-044`
- [x] 0308 A stunned Sentry stays exactly where it is `DRN-045`
- [x] 0309 A freeze cell holds a Sentry still `DRN-046`
- [x] 0310 Walking into a frozen Sentry still hurts `DRN-047`
- [x] 0311 The field guide explains the Sentry `DRN-049`
- [x] 0312 Walking into a Mirror costs a shield `DRN-051`
- [x] 0313 A hit stuns the Mirror that landed it `DRN-052`
- [x] 0314 Pulsing beside a Mirror stuns it `DRN-053`
- [x] 0315 You can walk over a stunned Mirror unhurt `DRN-054`
- [x] 0316 A stunned Mirror stays exactly where it is `DRN-055`
- [x] 0317 A freeze cell holds a Mirror still `DRN-056`
- [x] 0318 Walking into a frozen Mirror still hurts `DRN-057`
- [x] 0319 The field guide explains the Mirror `DRN-059`
- [x] 0320 Walking into an Echo costs a shield `DRN-061`
- [x] 0321 A hit stuns the Echo that landed it `DRN-062`
- [x] 0322 Pulsing beside an Echo stuns it `DRN-063`
- [x] 0323 You can walk over a stunned Echo unhurt `DRN-064`
- [x] 0324 A stunned Echo stays exactly where it is `DRN-065`
- [x] 0325 A freeze cell holds an Echo still `DRN-066`
- [x] 0326 Walking into a frozen Echo still hurts `DRN-067`
- [x] 0327 The field guide explains the Echo `DRN-069`
- [x] 0328 Walking into a Jammer costs a shield `DRN-071`
- [x] 0329 A hit stuns the Jammer that landed it `DRN-072`
- [x] 0330 Pulsing beside a Jammer stuns it `DRN-073`
- [x] 0331 You can walk over a stunned Jammer unhurt `DRN-074`
- [x] 0332 A stunned Jammer stays exactly where it is `DRN-075`
- [x] 0333 A freeze cell holds a Jammer still `DRN-076`
- [x] 0334 Walking into a frozen Jammer still hurts `DRN-077`
- [x] 0335 The field guide explains the Jammer `DRN-079`
- [x] 0336 Dashing over a Tracer is safe `DRN-081`
- [x] 0337 Dashing over a Hound is safe `DRN-082`
- [x] 0338 Dashing over an Interceptor is safe `DRN-083`
- [x] 0339 Dashing over a Patrol is safe `DRN-084`
- [x] 0340 Dashing over a Sentry is safe `DRN-085`
- [x] 0341 Dashing over a Mirror is safe `DRN-086`
- [x] 0342 Dashing over a Jammer is safe `DRN-087`

</details>

<details>
<summary><b>Tracer</b>: 9 (code: Shift.kt; tests: DroneTests.kt)</summary>

- [x] 0343 A tracer rests on odd turns `TRC-001`
- [x] 0344 A tracer steps toward you on even turns `TRC-002`
- [x] 0345 A tracer closes the longer gap first `TRC-003`
- [x] 0346 A tracer blocked one way slides the other `TRC-004`
- [x] 0347 Loud cargo makes tracers move every turn `TRC-005`
- [x] 0348 Quiet cargo lets them rest again `TRC-006`
- [x] 0349 A tracer that reaches you hits you `TRC-007`
- [x] 0350 A tracer cannot follow you through a gate `TRC-008`
- [x] 0351 A tracer cannot stand where another drone is `TRC-009`

</details>

<details>
<summary><b>Hound</b>: 6 (code: Shift.kt; tests: DroneTests.kt)</summary>

- [x] 0352 A hound runs two turns and rests the third `HND-001`
- [x] 0353 A hound goes around walls that would hold a tracer `HND-002`
- [x] 0354 A hound takes a shortest path `HND-003`
- [x] 0355 A hound with no way to you stays put `HND-004`
- [x] 0356 A hound will not enter a gate to reach you `HND-005`
- [x] 0357 Bait draws a hound too `HND-006`

</details>

<details>
<summary><b>Interceptor</b>: 5 (code: Shift.kt; tests: DroneTests.kt)</summary>

- [x] 0358 An interceptor moves on even turns `INT-001`
- [x] 0359 An interceptor aims three steps ahead of you `INT-002`
- [x] 0360 Standing still from the start, you are its target `INT-003`
- [x] 0361 An interceptor's aim stops at walls `INT-004`
- [x] 0362 Bait beats prediction `INT-005`

</details>

<details>
<summary><b>Patrol</b>: 6 (code: Shift.kt; tests: DroneTests.kt)</summary>

- [x] 0363 A patrol moves every turn `PTR-001`
- [x] 0364 A patrol turns back at the end of its line `PTR-002`
- [x] 0365 A patrol turns back at walls `PTR-003`
- [x] 0366 A patrol chooses the longer line when it arrives `PTR-004`
- [x] 0367 A patrol ignores where you are `PTR-005`
- [x] 0368 A patrol boxed in on both sides waits `PTR-006`

</details>

<details>
<summary><b>Sentry</b>: 9 (code: Shift.kt; tests: DroneTests.kt)</summary>

- [x] 0369 A sentry fires every fourth turn `SEN-001`
- [x] 0370 A sentry warns you the turn before it fires `SEN-002`
- [x] 0371 Standing in the beam when it fires costs a shield `SEN-003`
- [x] 0372 Stepping out of line dodges the beam `SEN-004`
- [x] 0373 Firewalls block the beam `SEN-005`
- [x] 0374 The beam passes through gates `SEN-006`
- [x] 0375 The beam covers the whole row and column `SEN-007`
- [x] 0376 A sentry never moves `SEN-008`
- [x] 0377 Stunning a sentry delays its next shot `SEN-009`

</details>

<details>
<summary><b>Mirror</b>: 8 (code: Shift.kt; tests: DroneTests.kt)</summary>

- [x] 0378 Walk up and a mirror steps down `MIR-001`
- [x] 0379 Walk down and a mirror steps up `MIR-002`
- [x] 0380 Walk left and a mirror steps right `MIR-003`
- [x] 0381 Walk right and a mirror steps left `MIR-004`
- [x] 0382 Wait and a mirror waits `MIR-005`
- [x] 0383 Bump a wall and a mirror does not move `MIR-006`
- [x] 0384 A mirror stops at walls `MIR-007`
- [x] 0385 A dash moves a mirror only one cell `MIR-008`

</details>

<details>
<summary><b>Echo</b>: 5 (code: Shift.kt; tests: DroneTests.kt)</summary>

- [x] 0386 An echo sleeps for its first five turns `ECH-001`
- [x] 0387 An echo walks exactly where you walked, five turns later `ECH-002`
- [x] 0388 Stand still for five turns and the echo catches you `ECH-003`
- [x] 0389 Stunning an echo puts it further behind for good `ECH-004`
- [x] 0390 An echo follows you through gates `ECH-005`

</details>

<details>
<summary><b>Jammer</b>: 9 (code: Shift.kt; tests: DroneTests.kt)</summary>

- [x] 0391 A jammer 1 cell away jams you `JAM-001`
- [x] 0392 A jammer 2 cells away jams you `JAM-002`
- [x] 0393 Three cells away you are clear of a jammer `JAM-003`
- [x] 0394 Jammed, a matching shard gives no charge `JAM-004`
- [x] 0395 Jammed, a matched pad pays as a plain drop `JAM-005`
- [x] 0396 A jammer beats a wild bit `JAM-006`
- [x] 0397 A stunned jammer jams nothing `JAM-007`
- [x] 0398 A frozen jammer jams nothing `JAM-008`
- [x] 0399 A jammer creeps toward you every third turn `JAM-009`

</details>

<details>
<summary><b>Waves</b>: 16 (code: Shift.kt, Tuning.kt; tests: DroneTests.kt)</summary>

- [x] 0400 Rookie opens with tracer, tracer `WAV-001`
- [x] 0401 On Rookie, turn 15 brings a patrol `WAV-002`
- [x] 0402 On Rookie, turn 30 brings a tracer `WAV-003`
- [x] 0403 Agent opens with tracer, tracer, patrol `WAV-004`
- [x] 0404 On Agent, turn 15 brings an interceptor `WAV-005`
- [x] 0405 On Agent, turn 30 brings a hound `WAV-006`
- [x] 0406 Veteran opens with tracer, tracer, interceptor, sentry `WAV-007`
- [x] 0407 On Veteran, turn 15 brings a mirror `WAV-008`
- [x] 0408 On Veteran, turn 30 brings a hound and a patrol `WAV-009`
- [x] 0409 Elite opens with tracer, hound, sentry, mirror `WAV-010`
- [x] 0410 On Elite, turn 15 brings an echo and an interceptor `WAV-011`
- [x] 0411 On Elite, turn 30 brings a jammer and a patrol `WAV-012`
- [x] 0412 Every arrival is marked on the grid two turns ahead `WAV-013`
- [x] 0413 Nothing arrives within two cells of you `WAV-014`
- [x] 0414 Stand two cells from an arrival marker and the drone lands somewhere else `WAV-015`
- [x] 0415 Opening drones start more than three cells away `WAV-016`

</details>

<details>
<summary><b>Threat markers</b>: 17 (code: Shift.kt; tests: DroneTests.kt)</summary>

- [x] 0416 On Open Grid, no hit ever comes from an unmarked cell `THR-001`
- [x] 0417 On Crossroads, no hit ever comes from an unmarked cell `THR-002`
- [x] 0418 On Server Racks, no hit ever comes from an unmarked cell `THR-003`
- [x] 0419 On Twin Warp, no hit ever comes from an unmarked cell `THR-004`
- [x] 0420 On Gatehouse, no hit ever comes from an unmarked cell `THR-005`
- [x] 0421 On Belt Line, no hit ever comes from an unmarked cell `THR-006`
- [x] 0422 On Static Shore, no hit ever comes from an unmarked cell `THR-007`
- [x] 0423 On The Spine, no hit ever comes from an unmarked cell `THR-008`
- [x] 0424 On Loophole, no hit ever comes from an unmarked cell `THR-009`
- [x] 0425 On Crossfire, no hit ever comes from an unmarked cell `THR-010`
- [x] 0426 On Foundry, no hit ever comes from an unmarked cell `THR-011`
- [x] 0427 On Blacksite, no hit ever comes from an unmarked cell `THR-012`
- [x] 0428 An armed sentry's whole beam is marked `THR-013`
- [x] 0429 A resting tracer marks only its own cell `THR-014`
- [x] 0430 A stunned drone marks nothing `THR-015`
- [x] 0431 A frozen drone marks only its own cell `THR-016`
- [x] 0432 A patrol marks the cell it is about to take `THR-017`

</details>

<details>
<summary><b>Determinism</b>: 37 (code: Shift.kt; tests: ContentTests.kt)</summary>

- [x] 0433 The same seed and moves replay frame for frame on Rookie `DET-001`
- [x] 0434 The same seed and moves replay frame for frame on Agent `DET-002`
- [x] 0435 The same seed and moves replay frame for frame on Veteran `DET-003`
- [x] 0436 The same seed and moves replay frame for frame on Elite `DET-004`
- [x] 0437 The same seed and moves replay frame for frame on Open Grid `DET-005`
- [x] 0438 The same seed and moves replay frame for frame on Crossroads `DET-006`
- [x] 0439 The same seed and moves replay frame for frame on Server Racks `DET-007`
- [x] 0440 The same seed and moves replay frame for frame on Twin Warp `DET-008`
- [x] 0441 The same seed and moves replay frame for frame on Gatehouse `DET-009`
- [x] 0442 The same seed and moves replay frame for frame on Belt Line `DET-010`
- [x] 0443 The same seed and moves replay frame for frame on Static Shore `DET-011`
- [x] 0444 The same seed and moves replay frame for frame on The Spine `DET-012`
- [x] 0445 The same seed and moves replay frame for frame on Loophole `DET-013`
- [x] 0446 The same seed and moves replay frame for frame on Crossfire `DET-014`
- [x] 0447 The same seed and moves replay frame for frame on Foundry `DET-015`
- [x] 0448 The same seed and moves replay frame for frame on Blacksite `DET-016`
- [x] 0449 The same seed and moves replay frame for frame under Rush hour `DET-017`
- [x] 0450 The same seed and moves replay frame for frame under Swarm `DET-018`
- [x] 0451 The same seed and moves replay frame for frame under Glass courier `DET-019`
- [x] 0452 The same seed and moves replay frame for frame under Fog `DET-020`
- [x] 0453 The same seed and moves replay frame for frame under Dry grid `DET-021`
- [x] 0454 The same seed and moves replay frame for frame under Loud cargo `DET-022`
- [x] 0455 The same seed and moves replay frame for frame under Small bag `DET-023`
- [x] 0456 The same seed and moves replay frame for frame under Surplus `DET-024`
- [x] 0457 The same seed and moves replay frame for frame with Spare cell aboard `DET-025`
- [x] 0458 The same seed and moves replay frame for frame with Hot start aboard `DET-026`
- [x] 0459 The same seed and moves replay frame for frame with Deep pockets aboard `DET-027`
- [x] 0460 The same seed and moves replay frame for frame with Light feet aboard `DET-028`
- [x] 0461 The same seed and moves replay frame for frame with Low noise aboard `DET-029`
- [x] 0462 The same seed and moves replay frame for frame with Quiet soles aboard `DET-030`
- [x] 0463 The same seed and moves replay frame for frame with Long pulse aboard `DET-031`
- [x] 0464 The same seed and moves replay frame for frame with Close shave aboard `DET-032`
- [x] 0465 The same seed and moves replay frame for frame with Heavy shards aboard `DET-033`
- [x] 0466 The same seed and moves replay frame for frame with Chain lock aboard `DET-034`
- [x] 0467 The same seed and moves replay frame for frame with Scavenger aboard `DET-035`
- [x] 0468 The same seed and moves replay frame for frame with Zip bag aboard `DET-036`
- [x] 0469 Different seeds deal different shifts `DET-037`

</details>

<details>
<summary><b>Boards</b>: 53 (code: Sector.kt; tests: ContentTests.kt)</summary>

- [x] 0470 Open Grid can be crossed without ever using a gate `BRD-002`
- [x] 0471 Open Grid starts you on open floor with a way out on at least two sides `BRD-003`
- [x] 0472 Open Grid is dealt by at least one tier `BRD-004`
- [x] 0473 The house bot can survive and score on Open Grid `BRD-006`
- [x] 0474 Crossroads can be crossed without ever using a gate `BRD-008`
- [x] 0475 Crossroads starts you on open floor with a way out on at least two sides `BRD-009`
- [x] 0476 Crossroads is dealt by at least one tier `BRD-010`
- [x] 0477 The house bot can survive and score on Crossroads `BRD-012`
- [x] 0478 Server Racks can be crossed without ever using a gate `BRD-014`
- [x] 0479 Server Racks starts you on open floor with a way out on at least two sides `BRD-015`
- [x] 0480 Server Racks is dealt by at least one tier `BRD-016`
- [x] 0481 The house bot can survive and score on Server Racks `BRD-018`
- [x] 0482 Twin Warp can be crossed without ever using a gate `BRD-020`
- [x] 0483 Twin Warp starts you on open floor with a way out on at least two sides `BRD-021`
- [x] 0484 Twin Warp is dealt by at least one tier `BRD-022`
- [x] 0485 The house bot can survive and score on Twin Warp `BRD-024`
- [x] 0486 Gatehouse can be crossed without ever using a gate `BRD-026`
- [x] 0487 Gatehouse starts you on open floor with a way out on at least two sides `BRD-027`
- [x] 0488 Gatehouse is dealt by at least one tier `BRD-028`
- [x] 0489 The house bot can survive and score on Gatehouse `BRD-030`
- [x] 0490 Belt Line can be crossed without ever using a gate `BRD-032`
- [x] 0491 Belt Line starts you on open floor with a way out on at least two sides `BRD-033`
- [x] 0492 Belt Line is dealt by at least one tier `BRD-034`
- [x] 0493 The house bot can survive and score on Belt Line `BRD-036`
- [x] 0494 Static Shore can be crossed without ever using a gate `BRD-038`
- [x] 0495 Static Shore starts you on open floor with a way out on at least two sides `BRD-039`
- [x] 0496 Static Shore is dealt by at least one tier `BRD-040`
- [x] 0497 The house bot can survive and score on Static Shore `BRD-042`
- [x] 0498 The Spine can be crossed without ever using a gate `BRD-044`
- [x] 0499 The Spine starts you on open floor with a way out on at least two sides `BRD-045`
- [x] 0500 The Spine is dealt by at least one tier `BRD-046`
- [x] 0501 The house bot can survive and score on The Spine `BRD-048`
- [x] 0502 Loophole can be crossed without ever using a gate `BRD-050`
- [x] 0503 Loophole starts you on open floor with a way out on at least two sides `BRD-051`
- [x] 0504 Loophole is dealt by at least one tier `BRD-052`
- [x] 0505 The house bot can survive and score on Loophole `BRD-054`
- [x] 0506 Crossfire can be crossed without ever using a gate `BRD-056`
- [x] 0507 Crossfire starts you on open floor with a way out on at least two sides `BRD-057`
- [x] 0508 Crossfire is dealt by at least one tier `BRD-058`
- [x] 0509 The house bot can survive and score on Crossfire `BRD-060`
- [x] 0510 Foundry can be crossed without ever using a gate `BRD-062`
- [x] 0511 Foundry starts you on open floor with a way out on at least two sides `BRD-063`
- [x] 0512 Foundry is dealt by at least one tier `BRD-064`
- [x] 0513 The house bot can survive and score on Foundry `BRD-066`
- [x] 0514 Blacksite can be crossed without ever using a gate `BRD-068`
- [x] 0515 Blacksite starts you on open floor with a way out on at least two sides `BRD-069`
- [x] 0516 Blacksite is dealt by at least one tier `BRD-070`
- [x] 0517 The house bot can survive and score on Blacksite `BRD-072`
- [x] 0518 The seed picks among Rookie's 3 boards, and all of them come up `BRD-073`
- [x] 0519 The seed picks among Agent's 5 boards, and all of them come up `BRD-074`
- [x] 0520 The seed picks among Veteran's 5 boards, and all of them come up `BRD-075`
- [x] 0521 The seed picks among Elite's 4 boards, and all of them come up `BRD-076`
- [x] 0522 A board can be chosen instead of dealt `BRD-077`

</details>

<details>
<summary><b>Tiers and ranks</b>: 26 (code: Tuning.kt; tests: ContentTests.kt)</summary>

- [x] 0523 Harder tiers pay more `TIE-001`
- [x] 0524 On Rookie, 150 points earns a C `TIE-002`
- [x] 0525 On Rookie, 400 points earns a B `TIE-003`
- [x] 0526 On Rookie, 800 points earns an A `TIE-004`
- [x] 0527 On Rookie, 1400 points earns an S `TIE-005`
- [x] 0528 Rookie can be chosen by name or by its first letter `TIE-006`
- [x] 0529 A careless courier who never waits for a gap survives Rookie less than half the time `TIE-007`
- [x] 0530 On Agent, 200 points earns a C `TIE-008`
- [x] 0531 On Agent, 500 points earns a B `TIE-009`
- [x] 0532 On Agent, 1000 points earns an A `TIE-010`
- [x] 0533 On Agent, 1700 points earns an S `TIE-011`
- [x] 0534 Agent can be chosen by name or by its first letter `TIE-012`
- [x] 0535 A careless courier who never waits for a gap survives Agent less than half the time `TIE-013`
- [x] 0536 On Veteran, 250 points earns a C `TIE-014`
- [x] 0537 On Veteran, 600 points earns a B `TIE-015`
- [x] 0538 On Veteran, 1200 points earns an A `TIE-016`
- [x] 0539 On Veteran, 2200 points earns an S `TIE-017`
- [x] 0540 Veteran can be chosen by name or by its first letter `TIE-018`
- [x] 0541 A careless courier who never waits for a gap survives Veteran less than half the time `TIE-019`
- [x] 0542 On Elite, 300 points earns a C `TIE-020`
- [x] 0543 On Elite, 700 points earns a B `TIE-021`
- [x] 0544 On Elite, 1500 points earns an A `TIE-022`
- [x] 0545 On Elite, 2700 points earns an S `TIE-023`
- [x] 0546 Elite can be chosen by name or by its first letter `TIE-024`
- [x] 0547 A careless courier who never waits for a gap survives Elite less than half the time `TIE-025`
- [x] 0548 Every drone kind appears on Elite `TIE-026`

</details>

<details>
<summary><b>Mutators</b>: 22 (code: Tuning.kt; tests: ContentTests.kt)</summary>

- [x] 0549 Rush hour ends the shift at turn 30 `MUT-001`
- [x] 0550 Rush hour moves the waves up to turns 11 and 22 `MUT-002`
- [x] 0551 Swarm adds one tracer at the start `MUT-003`
- [x] 0552 Glass courier gives you one shield `MUT-004`
- [x] 0553 A glass courier is lost on the first hit `MUT-005`
- [x] 0554 Fog hides anything more than three cells away `MUT-006`
- [x] 0555 Fog moves with you `MUT-007`
- [x] 0556 A dry grid never spawns a cell `MUT-008`
- [x] 0557 A dry grid never asks you to collect cells `MUT-009`
- [x] 0558 Loud cargo starts at 3 shards `MUT-010`
- [x] 0559 A small bag holds 4 `MUT-011`
- [x] 0560 Surplus starts you on a full charge bar `MUT-012`
- [x] 0561 Surplus never asks you to fill the bar it already filled `MUT-013`
- [x] 0562 Rush hour raises the payout by 25 points of percent `MUT-014`
- [x] 0563 Swarm raises the payout by 25 points of percent `MUT-016`
- [x] 0564 Glass courier raises the payout by 50 points of percent `MUT-018`
- [x] 0565 Fog raises the payout by 25 points of percent `MUT-020`
- [x] 0566 Dry grid raises the payout by 15 points of percent `MUT-022`
- [x] 0567 Loud cargo raises the payout by 25 points of percent `MUT-024`
- [x] 0568 Small bag raises the payout by 20 points of percent `MUT-026`
- [x] 0569 Surplus lowers the payout by 10 points of percent `MUT-028`
- [x] 0570 Mutators stack `MUT-030`

</details>

<details>
<summary><b>Gauntlet modules</b>: 26 (code: Tuning.kt; tests: ContentTests.kt)</summary>

- [x] 0571 Spare cell raises the shield cap to 4 `MOD-001`
- [x] 0572 Hot start begins a shift with 2 charge `MOD-002`
- [x] 0573 Deep pockets lets you carry 8 `MOD-003`
- [x] 0574 A full load of 8 banks 360 before multipliers `MOD-004`
- [x] 0575 Light feet makes a dash cost 1 `MOD-005`
- [x] 0576 Low noise makes a pulse cost 2 `MOD-006`
- [x] 0577 Quiet soles keeps cargo quiet up to 6 shards `MOD-007`
- [x] 0578 Long pulse reaches 3 cells `MOD-008`
- [x] 0579 Close shave makes a graze worth 20 `MOD-009`
- [x] 0580 Heavy shards are worth 12 each `MOD-010`
- [x] 0581 Chain lock survives a mismatched drop `MOD-011`
- [x] 0582 Chain lock does not survive a hit `MOD-012`
- [x] 0583 Scavenger brings the first cell on turn 5 `MOD-013`
- [x] 0584 Zip bag keeps every shard aboard through a hit `MOD-014`
- [x] 0585 Spare cell says what it does in one line on the draft screen `MOD-015`
- [x] 0586 Hot start says what it does in one line on the draft screen `MOD-016`
- [x] 0587 Deep pockets says what it does in one line on the draft screen `MOD-017`
- [x] 0588 Light feet says what it does in one line on the draft screen `MOD-018`
- [x] 0589 Low noise says what it does in one line on the draft screen `MOD-019`
- [x] 0590 Quiet soles says what it does in one line on the draft screen `MOD-020`
- [x] 0591 Long pulse says what it does in one line on the draft screen `MOD-021`
- [x] 0592 Close shave says what it does in one line on the draft screen `MOD-022`
- [x] 0593 Heavy shards says what it does in one line on the draft screen `MOD-023`
- [x] 0594 Chain lock says what it does in one line on the draft screen `MOD-024`
- [x] 0595 Scavenger says what it does in one line on the draft screen `MOD-025`
- [x] 0596 Zip bag says what it does in one line on the draft screen `MOD-026`

</details>

<details>
<summary><b>Contracts</b>: 30 (code: Tuning.kt; tests: ContentTests.kt)</summary>

- [x] 0597 Every shift deals three different contracts `CON-001`
- [x] 0598 Every contract turns up `CON-002`
- [x] 0599 "Collect 8 shards" can be completed, and pays 60 `CON-003`
- [x] 0600 "Collect 14 shards" can be completed, and pays 120 `CON-005`
- [x] 0601 "Collect 4 matched shards" can be completed, and pays 60 `CON-007`
- [x] 0602 "Collect 8 matched shards" can be completed, and pays 120 `CON-009`
- [x] 0603 "Make 3 drops" can be completed, and pays 60 `CON-011`
- [x] 0604 "Make 5 drops" can be completed, and pays 120 `CON-013`
- [x] 0605 "Land 2 parity drops" can be completed, and pays 80 `CON-015`
- [x] 0606 "Land 4 parity drops" can be completed, and pays 160 `CON-017`
- [x] 0607 "Chain 3 parity drops" can be completed, and pays 140 `CON-019`
- [x] 0608 "Drop a full load" can be completed, and pays 100 `CON-021`
- [x] 0609 "Bank 300 in one drop" can be completed, and pays 120 `CON-023`
- [x] 0610 "Graze 3 drones" can be completed, and pays 60 `CON-025`
- [x] 0611 "Graze 6 drones" can be completed, and pays 120 `CON-027`
- [x] 0612 "Dash 3 times" can be completed, and pays 60 `CON-029`
- [x] 0613 "Pulse twice" can be completed, and pays 70 `CON-031`
- [x] 0614 "Stun 3 drones" can be completed, and pays 80 `CON-033`
- [x] 0615 "Collect 2 cells" can be completed, and pays 60 `CON-035`
- [x] 0616 "Collect 4 cells" can be completed, and pays 120 `CON-037`
- [x] 0617 "Fill the charge bar" can be completed, and pays 70 `CON-039`
- [x] 0618 "Drop by turn 10" can be completed, and pays 60 `CON-041`
- [x] 0619 "Drop in the last 5 turns" can be completed, and pays 80 `CON-043`
- [x] 0620 "Dash onto the pad" can be completed, and pays 90 `CON-045`
- [x] 0621 "Finish without a hit" can be completed, and pays 150 `CON-047`
- [x] 0622 "Finish without a bump" can be completed, and pays 60 `CON-049`
- [x] 0623 Contracts on Rookie pay 100% of their face value `CON-051`
- [x] 0624 Contracts on Agent pay 125% of their face value `CON-052`
- [x] 0625 Contracts on Veteran pay 160% of their face value `CON-053`
- [x] 0626 Contracts on Elite pay 200% of their face value `CON-054`

</details>

<details>
<summary><b>The house bot</b>: 15 (code: Bot.kt; tests: ContentTests.kt)</summary>

- [x] 0627 The house bot survives Rookie and averages a B or better `BOT-001`
- [x] 0628 The house bot plays the same Rookie shift the same way every time `BOT-002`
- [x] 0629 The house bot survives Agent and averages a B or better `BOT-003`
- [x] 0630 The house bot plays the same Agent shift the same way every time `BOT-004`
- [x] 0631 The house bot survives Veteran and averages a B or better `BOT-005`
- [x] 0632 The house bot plays the same Veteran shift the same way every time `BOT-006`
- [x] 0633 The house bot survives Elite and averages a B or better `BOT-007`
- [x] 0634 The house bot plays the same Elite shift the same way every time `BOT-008`
- [x] 0635 The bot never suggests an illegal move `BOT-009`
- [x] 0636 The bot has nothing to say about a finished shift `BOT-010`
- [x] 0637 The bot cannot see future spawns: its planning copy deals a different future `BOT-012`
- [x] 0638 The bot picks up the shard in front of it `BOT-013`
- [x] 0639 The bot banks a full bag when the pad is one step away `BOT-014`
- [x] 0640 The bot waits a turn to match the pad when nothing is chasing it `BOT-015`
- [x] 0641 The bot gets out of a beam `BOT-016`

</details>

<details>
<summary><b>Replay and challenge codes</b>: 54 (code: Codec.kt; tests: ModeTests.kt)</summary>

- [x] 0642 A Rookie run survives being turned into a code and back `COD-001`
- [x] 0643 A Agent run survives being turned into a code and back `COD-002`
- [x] 0644 A Veteran run survives being turned into a code and back `COD-003`
- [x] 0645 A Elite run survives being turned into a code and back `COD-004`
- [x] 0646 A code remembers that the board was Open Grid `COD-005`
- [x] 0647 A code remembers that the board was Crossroads `COD-006`
- [x] 0648 A code remembers that the board was Server Racks `COD-007`
- [x] 0649 A code remembers that the board was Twin Warp `COD-008`
- [x] 0650 A code remembers that the board was Gatehouse `COD-009`
- [x] 0651 A code remembers that the board was Belt Line `COD-010`
- [x] 0652 A code remembers that the board was Static Shore `COD-011`
- [x] 0653 A code remembers that the board was The Spine `COD-012`
- [x] 0654 A code remembers that the board was Loophole `COD-013`
- [x] 0655 A code remembers that the board was Crossfire `COD-014`
- [x] 0656 A code remembers that the board was Foundry `COD-015`
- [x] 0657 A code remembers that the board was Blacksite `COD-016`
- [x] 0658 A code remembers Rush hour `COD-017`
- [x] 0659 A code remembers Swarm `COD-018`
- [x] 0660 A code remembers Glass courier `COD-019`
- [x] 0661 A code remembers Fog `COD-020`
- [x] 0662 A code remembers Dry grid `COD-021`
- [x] 0663 A code remembers Loud cargo `COD-022`
- [x] 0664 A code remembers Small bag `COD-023`
- [x] 0665 A code remembers Surplus `COD-024`
- [x] 0666 A code remembers the Spare cell module `COD-025`
- [x] 0667 A code remembers the Hot start module `COD-026`
- [x] 0668 A code remembers the Deep pockets module `COD-027`
- [x] 0669 A code remembers the Light feet module `COD-028`
- [x] 0670 A code remembers the Low noise module `COD-029`
- [x] 0671 A code remembers the Quiet soles module `COD-030`
- [x] 0672 A code remembers the Long pulse module `COD-031`
- [x] 0673 A code remembers the Close shave module `COD-032`
- [x] 0674 A code remembers the Heavy shards module `COD-033`
- [x] 0675 A code remembers the Chain lock module `COD-034`
- [x] 0676 A code remembers the Scavenger module `COD-035`
- [x] 0677 A code remembers the Zip bag module `COD-036`
- [x] 0678 In a code, 'U' means walk up `COD-037`
- [x] 0679 In a code, 'D' means walk down `COD-038`
- [x] 0680 In a code, 'L' means walk left `COD-039`
- [x] 0681 In a code, 'R' means walk right `COD-040`
- [x] 0682 In a code, '-' means wait `COD-041`
- [x] 0683 In a code, 'u' means dash up `COD-042`
- [x] 0684 In a code, 'd' means dash down `COD-043`
- [x] 0685 In a code, 'l' means dash left `COD-044`
- [x] 0686 In a code, 'r' means dash right `COD-045`
- [x] 0687 In a code, 'P' means pulse `COD-046`
- [x] 0688 A finished 40-turn run fits in under 80 characters `COD-055`
- [x] 0689 Changing any one character of a code makes it unreadable `COD-056`
- [x] 0690 A code cut short is unreadable `COD-057`
- [x] 0691 Spaces around a pasted code are ignored `COD-058`
- [x] 0692 A challenge code carries the shift and nobody's moves `COD-069`
- [x] 0693 A replay with an illegal move does not play `COD-070`
- [x] 0694 A replay with moves after the end does not play `COD-071`
- [x] 0695 Classic runs have codes too `COD-074`

</details>

<details>
<summary><b>Ghosts</b>: 5 (code: Codec.kt; tests: ModeTests.kt)</summary>

- [x] 0696 A ghost stands where its run stood on every turn `GHO-001`
- [x] 0697 A ghost knows its score on every turn `GHO-002`
- [x] 0698 You can see how far ahead of the ghost you are `GHO-003`
- [x] 0699 A ghost whose run ended early waits where it stopped `GHO-004`
- [x] 0700 A ghost only runs on the shift it was recorded on `GHO-005`

</details>

<details>
<summary><b>Daily shift</b>: 11 (code: Modes.kt; tests: ModeTests.kt)</summary>

- [x] 0701 Everyone gets the same shift on the same day `DAY-001`
- [x] 0702 Every day of a year is a different shift `DAY-002`
- [x] 0703 Monday's daily is Agent `DAY-003`
- [x] 0704 Tuesday's daily is Agent `DAY-004`
- [x] 0705 Wednesday's daily is Agent `DAY-005`
- [x] 0706 Thursday's daily is Veteran `DAY-006`
- [x] 0707 Friday's daily is Veteran `DAY-007`
- [x] 0708 Saturday's daily is Elite `DAY-008`
- [x] 0709 Sunday's daily is Elite `DAY-009`
- [x] 0710 Each daily has exactly one mutator, and all eight come round `DAY-010`
- [x] 0711 The daily for submission day can be played and finished `DAY-011`

</details>

<details>
<summary><b>Gauntlet</b>: 13 (code: Modes.kt; tests: ModeTests.kt)</summary>

- [x] 0712 The gauntlet is five shifts: Rookie, Agent, Agent, Veteran, Elite `GAU-001`
- [x] 0713 The gauntlet can be won `GAU-002`
- [x] 0714 The gauntlet total is the sum of its shifts `GAU-003`
- [x] 0715 After each survived shift you are offered three different modules `GAU-004`
- [x] 0716 A module you already have is never offered again `GAU-005`
- [x] 0717 The module you pick is aboard for every later shift `GAU-006`
- [x] 0718 Picking something that is not on offer does nothing `GAU-007`
- [x] 0719 You cannot pick before the shift is finished `GAU-008`
- [x] 0720 Damage carries over, with one shield repaired between shifts `GAU-009`
- [x] 0721 Losing any shift ends the gauntlet but keeps the total `GAU-010`
- [x] 0722 The same seed and picks give the same gauntlet `GAU-011`
- [x] 0723 A whole gauntlet fits in one code and replays to the same total `GAU-012`
- [x] 0724 A tampered gauntlet code is refused `GAU-013`

</details>

<details>
<summary><b>Records</b>: 25 (code: Records.kt; tests: ModeTests.kt)</summary>

- [x] 0725 A record's score comes from replaying it `REC-001`
- [x] 0726 Boards run from highest score to lowest `REC-002`
- [x] 0727 A board keeps the top ten `REC-003`
- [x] 0728 You are told which place you took `REC-004`
- [x] 0729 The same run cannot be entered twice `REC-005`
- [x] 0730 Zero points does not make a board `REC-006`
- [x] 0731 Records are still there after a restart `REC-007`
- [x] 0732 A record file edited by hand loses the edited line and keeps the rest `REC-008`
- [x] 0733 A score typed into the record file is ignored `REC-009`
- [x] 0734 A run cannot be moved onto another tier's board `REC-010`
- [x] 0735 A mutated run does not count on a tier board `REC-011`
- [x] 0736 The daily board takes only that day's shift `REC-012`
- [x] 0737 The gauntlet board takes only gauntlets `REC-013`
- [x] 0738 The Classic board takes only Classic runs `REC-014`
- [x] 0739 An unfinished run is not a record `REC-015`
- [x] 0740 A lost run can still make the board, marked as lost `REC-016`
- [x] 0741 Initials typed as "vsh" are kept as VSH `REC-017`
- [x] 0742 Initials typed as "v" are kept as VAA `REC-018`
- [x] 0743 Initials typed as "toolong" are kept as TOO `REC-019`
- [x] 0744 Initials typed as "a-b" are kept as ABA `REC-020`
- [x] 0745 Initials typed as "" are kept as AAA `REC-021`
- [x] 0746 Initials typed as "x1!" are kept as X1A `REC-022`
- [x] 0747 A missing record file is an empty leaderboard, not an error `REC-023`
- [x] 0748 The leaderboards can be wiped `REC-027`
- [x] 0749 Ties go to whoever was there first `REC-028`

</details>

<details>
<summary><b>Career and achievements</b>: 55 (code: Profile.kt; tests: ModeTests.kt)</summary>

- [x] 0750 Achievement: Clocked in. Finish a shift. `PRO-001`
- [x] 0751 Achievement: Signal held. Survive a shift. `PRO-002`
- [x] 0752 Achievement: Regular. Finish 10 shifts. `PRO-003`
- [x] 0753 Achievement: Old hand. Finish 50 shifts. `PRO-004`
- [x] 0754 Achievement: Reliable. Survive 10 shifts. `PRO-005`
- [x] 0755 Achievement: Delivered. Make a drop. `PRO-006`
- [x] 0756 Achievement: In phase. Land a parity drop. `PRO-007`
- [x] 0757 Achievement: Even odds. Land 25 parity drops. `PRO-008`
- [x] 0758 Achievement: Error free. Land 100 parity drops. `PRO-009`
- [x] 0759 Achievement: Data mule. Collect 100 shards. `PRO-010`
- [x] 0760 Achievement: Data centre. Collect 500 shards. `PRO-011`
- [x] 0761 Achievement: Linked. Chain 2 parity drops. `PRO-012`
- [x] 0762 Achievement: Unbroken. Chain 4 parity drops. `PRO-013`
- [x] 0763 Achievement: Heavy lifting. Drop a full load. `PRO-014`
- [x] 0764 Achievement: Big packet. Bank 500 in one drop. `PRO-015`
- [x] 0765 Achievement: Jumbo frame. Bank 1,000 in one drop. `PRO-016`
- [x] 0766 Achievement: Four figures. Score 1,000 in a shift. `PRO-017`
- [x] 0767 Achievement: Overtime. Score 2,500 in a shift. `PRO-018`
- [x] 0768 Achievement: Off the chart. Score 4,000 in a shift. `PRO-019`
- [x] 0769 Achievement: Clean run. Survive a shift without a hit. `PRO-020`
- [x] 0770 Achievement: By a thread. Survive with one shield after taking two hits. `PRO-021`
- [x] 0771 Achievement: Close call. Graze 8 drones in a shift. `PRO-022`
- [x] 0772 Achievement: Daredevil. Graze 100 drones. `PRO-023`
- [x] 0773 Achievement: Quick feet. Dash 6 times in a shift. `PRO-024`
- [x] 0774 Achievement: Crowd control. Stun 5 drones in a shift. `PRO-025`
- [x] 0775 Achievement: Light touch. Survive without a dash or a pulse. `PRO-026`
- [x] 0776 Achievement: On the buzzer. Make a drop on the last turn. `PRO-027`
- [x] 0777 Achievement: One track mind. Survive without flipping your bit more than 3 times. `PRO-028`
- [x] 0778 Achievement: Paid in full. Complete all three contracts in a shift. `PRO-029`
- [x] 0779 Achievement: Contractor. Complete 25 contracts. `PRO-030`
- [x] 0780 Achievement: Full kit. Use every kind of cell. `PRO-031`
- [x] 0781 Achievement: Knows the building. Play every board. `PRO-032`
- [x] 0782 Achievement: Agent. Survive an Agent shift. `PRO-033`
- [x] 0783 Achievement: Veteran. Survive a Veteran shift. `PRO-034`
- [x] 0784 Achievement: Elite. Survive an Elite shift. `PRO-035`
- [x] 0785 Achievement: S rank. Earn an S on any tier. `PRO-036`
- [x] 0786 Achievement: Daily commute. Finish a daily shift. `PRO-037`
- [x] 0787 Achievement: Ran the gauntlet. Survive all five gauntlet shifts. `PRO-038`
- [x] 0788 Achievement: Beat the house. Outscore the house bot on the same shift. `PRO-039`
- [x] 0789 Achievement: Trained. Finish every lesson. `PRO-040`
- [x] 0790 An achievement is announced once `PRO-041`
- [x] 0791 Finished shifts add up into career totals `PRO-042`
- [x] 0792 Unfinished shifts and lessons do not count toward your career `PRO-043`
- [x] 0793 Winning on a tier is remembered per tier `PRO-044`
- [x] 0794 Your career survives a restart `PRO-045`
- [x] 0795 The Night grid palette is remembered after a restart `PRO-046`
- [x] 0796 The Cloud day palette is remembered after a restart `PRO-047`
- [x] 0797 The High contrast palette is remembered after a restart `PRO-048`
- [x] 0798 The Red-green safe palette is remembered after a restart `PRO-049`
- [x] 0799 The Amber terminal palette is remembered after a restart `PRO-050`
- [x] 0800 Turning off motion is remembered after a restart `PRO-051`
- [x] 0801 Turning off show threats is remembered after a restart `PRO-052`
- [x] 0802 Turning off race ghosts is remembered after a restart `PRO-053`
- [x] 0803 Your initials are remembered after a restart `PRO-054`
- [x] 0804 Using every lesson earns the Trained achievement on the last one `PRO-056`

</details>

<details>
<summary><b>Lessons</b>: 14 (code: Modes.kt; tests: ModeTests.kt)</summary>

- [x] 0805 Lesson "Pick up" can be finished in 4 moves `LES-001`
- [x] 0806 Lesson "Pick up" explains itself in at most 25 words `LES-003`
- [x] 0807 Lesson "Drop" can be finished in 6 moves `LES-004`
- [x] 0808 Lesson "Drop" explains itself in at most 25 words `LES-006`
- [x] 0809 Lesson "Flip your bit" can be finished in 5 moves `LES-007`
- [x] 0810 Lesson "Flip your bit" explains itself in at most 25 words `LES-009`
- [x] 0811 Lesson "Gates" can be finished in 5 moves `LES-010`
- [x] 0812 Lesson "Gates" explains itself in at most 25 words `LES-012`
- [x] 0813 Lesson "Dash" can be finished in 2 moves `LES-013`
- [x] 0814 Lesson "Dash" explains itself in at most 25 words `LES-015`
- [x] 0815 Lesson "Pulse" can be finished in 5 moves `LES-016`
- [x] 0816 Lesson "Pulse" explains itself in at most 25 words `LES-018`
- [x] 0817 The flip lesson cannot be passed by just walking in `LES-019`
- [x] 0818 The gate lesson cannot be passed without flipping `LES-020`

</details>

<details>
<summary><b>Terminal</b>: 88 (code: Terminal.kt, Main.kt; tests: TerminalTests.kt)</summary>

- [x] 0819 Typing w will walk up `TER-001`
- [x] 0820 Typing s will walk down `TER-002`
- [x] 0821 Typing a will walk left `TER-003`
- [x] 0822 Typing d will walk right `TER-004`
- [x] 0823 Typing . will wait `TER-005`
- [x] 0824 Typing W will dash up `TER-006`
- [x] 0825 Typing S will dash down `TER-007`
- [x] 0826 Typing A will dash left `TER-008`
- [x] 0827 Typing D will dash right `TER-009`
- [x] 0828 Typing e will pulse `TER-010`
- [x] 0829 An empty line waits, as it did in v2.1 `TER-011`
- [x] 0830 Several moves can be typed on one line `TER-012`
- [x] 0831 Typing q leaves without saving anything `TER-013`
- [x] 0832 The end of input ends the game cleanly `TER-014`
- [x] 0833 A bare number is still a seed, as in v2.1 `TER-015`
- [x] 0834 play --tier rookie starts on a Rookie board `TER-016`
- [x] 0835 play --tier agent starts on a Agent board `TER-017`
- [x] 0836 play --tier veteran starts on a Veteran board `TER-018`
- [x] 0837 play --tier elite starts on a Elite board `TER-019`
- [x] 0838 play --board open-grid starts on Open Grid `TER-020`
- [x] 0839 play --board crossroads starts on Crossroads `TER-021`
- [x] 0840 play --board racks starts on Server Racks `TER-022`
- [x] 0841 play --board twin-warp starts on Twin Warp `TER-023`
- [x] 0842 play --board gatehouse starts on Gatehouse `TER-024`
- [x] 0843 play --board belt-line starts on Belt Line `TER-025`
- [x] 0844 play --board static-shore starts on Static Shore `TER-026`
- [x] 0845 play --board the-spine starts on The Spine `TER-027`
- [x] 0846 play --board loophole starts on Loophole `TER-028`
- [x] 0847 play --board crossfire starts on Crossfire `TER-029`
- [x] 0848 play --board foundry starts on Foundry `TER-030`
- [x] 0849 play --board blacksite starts on Blacksite `TER-031`
- [x] 0850 An unknown tier lists the real ones `TER-032`
- [x] 0851 An unknown board lists the real ones `TER-033`
- [x] 0852 A seed that is not a number is refused `TER-034`
- [x] 0853 An unknown command points to help `TER-035`
- [x] 0854 Help covers play `TER-036`
- [x] 0855 Help covers daily `TER-037`
- [x] 0856 Help covers gauntlet `TER-038`
- [x] 0857 Help covers classic `TER-039`
- [x] 0858 Help covers lessons `TER-040`
- [x] 0859 Help covers demo `TER-041`
- [x] 0860 Help covers watch `TER-042`
- [x] 0861 Help covers verify `TER-043`
- [x] 0862 Help covers scores `TER-044`
- [x] 0863 Help covers guide `TER-045`
- [x] 0864 Help covers --data `TER-046`
- [x] 0865 h asks the house bot, and makes the run practice `TER-048`
- [x] 0866 u takes back the last move `TER-049`
- [x] 0867 t marks the threatened cells with ! `TER-050`
- [x] 0868 ? lists the keys `TER-051`
- [x] 0869 A refused dash says how much charge it needs `TER-052`
- [x] 0870 A finished shift shows its score, rank and replay code `TER-053`
- [x] 0871 A finished shift ticks off its contracts `TER-054`
- [x] 0872 A board-worthy shift asks for initials and saves them `TER-055`
- [x] 0873 Practice runs are not ranked `TER-056`
- [x] 0874 play --code starts exactly the shift in a challenge code `TER-057`
- [x] 0875 play --code refuses a damaged code `TER-058`
- [x] 0876 watch plays a replay to its end `TER-059`
- [x] 0877 watch refuses a damaged code `TER-060`
- [x] 0878 verify prints the true score of a code `TER-061`
- [x] 0879 verify fails a code that does not replay `TER-062`
- [x] 0880 scores shows every board with its records `TER-063`
- [x] 0881 An empty leaderboard says how to fill it `TER-064`
- [x] 0882 daily starts today's shift `TER-065`
- [x] 0883 demo lets the house bot play a whole shift `TER-066`
- [x] 0884 classic plays the v2.1 game `TER-067`
- [x] 0885 The lessons can be finished from the terminal `TER-068`
- [x] 0886 A whole gauntlet can be played from the terminal `TER-069`
- [x] 0887 A bad module number asks again `TER-070`
- [x] 0888 The terminal guide lists the Tracer `TER-071`
- [x] 0889 The terminal guide lists the Hound `TER-072`
- [x] 0890 The terminal guide lists the Interceptor `TER-073`
- [x] 0891 The terminal guide lists the Patrol `TER-074`
- [x] 0892 The terminal guide lists the Sentry `TER-075`
- [x] 0893 The terminal guide lists the Mirror `TER-076`
- [x] 0894 The terminal guide lists the Echo `TER-077`
- [x] 0895 The terminal guide lists the Jammer `TER-078`
- [x] 0896 The terminal guide lists the Shield cell `TER-079`
- [x] 0897 The terminal guide lists the Freeze cell `TER-080`
- [x] 0898 The terminal guide lists the Magnet `TER-081`
- [x] 0899 The terminal guide lists the Ghost `TER-082`
- [x] 0900 The terminal guide lists the Double `TER-083`
- [x] 0901 The terminal guide lists the Bait `TER-084`
- [x] 0902 The terminal guide lists the Wild bit `TER-085`
- [x] 0903 The terminal guide lists the Power cell `TER-086`
- [x] 0904 Colour is off unless asked for `TER-087`
- [x] 0905 In colour, the two bits get different colours `TER-088`
- [x] 0906 The frame quotes what your next drop would pay `TER-090`

</details>

<details>
<summary><b>Menus</b>: 30 (code: App.kt; tests: UiTests.kt)</summary>

- [x] 0907 "Start a shift" on the title opens the right screen `MEN-001`
- [x] 0908 "Learn to play" on the title opens the right screen `MEN-002`
- [x] 0909 "Daily shift" on the title opens the right screen `MEN-003`
- [x] 0910 "Gauntlet" on the title opens the right screen `MEN-004`
- [x] 0911 "Records" on the title opens the right screen `MEN-005`
- [x] 0912 "Achievements" on the title opens the right screen `MEN-006`
- [x] 0913 "Field guide" on the title opens the right screen `MEN-007`
- [x] 0914 "Enter a code" on the title opens the right screen `MEN-008`
- [x] 0915 "Classic v2.1" on the title opens the right screen `MEN-009`
- [x] 0916 "Settings" on the title opens the right screen `MEN-010`
- [x] 0917 "Quit" on the title closes the game `MEN-011`
- [x] 0918 The menu wraps round at both ends `MEN-023`
- [x] 0919 From the title, pressing Enter twice starts a shift `MEN-024`
- [x] 0920 Pressing 1 picks Rookie `MEN-025`
- [x] 0921 Starting Rookie deals a Rookie shift `MEN-026`
- [x] 0922 Pressing 2 picks Agent `MEN-027`
- [x] 0923 Starting Agent deals a Agent shift `MEN-028`
- [x] 0924 Pressing 3 picks Veteran `MEN-029`
- [x] 0925 Starting Veteran deals a Veteran shift `MEN-030`
- [x] 0926 Pressing 4 picks Elite `MEN-031`
- [x] 0927 Starting Elite deals a Elite shift `MEN-032`
- [x] 0928 Arrows move between tiers and wrap `MEN-033`
- [x] 0929 Esc leaves the tiers screen for the title `MEN-034`
- [x] 0930 Esc leaves the records screen for the title `MEN-035`
- [x] 0931 Esc leaves the badges screen for the title `MEN-036`
- [x] 0932 Esc leaves the guide screen for the title `MEN-037`
- [x] 0933 Esc leaves the settings screen for the title `MEN-038`
- [x] 0934 Esc leaves the code screen for the title `MEN-039`
- [x] 0935 The house bot plays behind the title `MEN-040`
- [x] 0936 When its shift ends, the bot moves on to another board `MEN-041`

</details>

<details>
<summary><b>Controls in the window</b>: 41 (code: App.kt; tests: UiTests.kt)</summary>

- [x] 0937 Pressing the up arrow walks up `KEY-001`
- [x] 0938 Shift with the up arrow dashes up `KEY-002`
- [x] 0939 F then the up arrow dashes up with one hand `KEY-003`
- [x] 0940 Pressing the down arrow walks down `KEY-004`
- [x] 0941 Shift with the down arrow dashes down `KEY-005`
- [x] 0942 F then the down arrow dashes down with one hand `KEY-006`
- [x] 0943 Pressing the left arrow walks left `KEY-007`
- [x] 0944 Shift with the left arrow dashes left `KEY-008`
- [x] 0945 F then the left arrow dashes left with one hand `KEY-009`
- [x] 0946 Pressing the right arrow walks right `KEY-010`
- [x] 0947 Shift with the right arrow dashes right `KEY-011`
- [x] 0948 F then the right arrow dashes right with one hand `KEY-012`
- [x] 0949 Pressing W walks up `KEY-013`
- [x] 0950 Shift with W dashes up `KEY-014`
- [x] 0951 F then W dashes up with one hand `KEY-015`
- [x] 0952 Pressing S walks down `KEY-016`
- [x] 0953 Shift with S dashes down `KEY-017`
- [x] 0954 F then S dashes down with one hand `KEY-018`
- [x] 0955 Pressing A walks left `KEY-019`
- [x] 0956 Shift with A dashes left `KEY-020`
- [x] 0957 F then A dashes left with one hand `KEY-021`
- [x] 0958 Pressing D walks right `KEY-022`
- [x] 0959 Shift with D dashes right `KEY-023`
- [x] 0960 F then D dashes right with one hand `KEY-024`
- [x] 0961 Space waits `KEY-025`
- [x] 0962 Full stop waits `KEY-026`
- [x] 0963 E pulses `KEY-027`
- [x] 0964 X pulses `KEY-028`
- [x] 0965 Esc cancels an armed dash instead of pausing `KEY-029`
- [x] 0966 Without the charge, dashing explains how to earn it `KEY-030`
- [x] 0967 Without the charge, pulsing explains how to earn it `KEY-031`
- [x] 0968 Esc pauses a shift `KEY-032`
- [x] 0969 P pauses a shift `KEY-033`
- [x] 0970 Q pauses a shift `KEY-034`
- [x] 0971 T turns the threat markers off and on `KEY-035`
- [x] 0972 H gives the house bot's move and makes the run practice `KEY-036`
- [x] 0973 U undoes one turn and makes the run practice `KEY-037`
- [x] 0974 R restarts the same shift from turn 0 `KEY-039`
- [x] 0975 A restarted run is ranked again, even after a hint `KEY-040`
- [x] 0976 The pause menu goes back, restarts or leaves `KEY-042`
- [x] 0977 Pausing keeps the shift exactly as it was `KEY-043`

</details>

<details>
<summary><b>Results and initials</b>: 19 (code: App.kt; tests: UiTests.kt)</summary>

- [x] 0978 A finished shift goes straight to its result `RES-001`
- [x] 0979 A score that makes the board asks for initials `RES-002`
- [x] 0980 Initials can be typed `RES-003`
- [x] 0981 Initials can be dialled in with the arrows alone `RES-004`
- [x] 0982 The arrows move between letters without falling off either end `RES-005`
- [x] 0983 Your initials are filled in for you next time `RES-006`
- [x] 0984 Saving says which place you took `RES-007`
- [x] 0985 Esc skips the initials without saving `RES-008`
- [x] 0986 Practice runs never ask for initials or count toward achievements `RES-009`
- [x] 0987 The result compares you with the house bot on the same shift `RES-010`
- [x] 0988 Beating the house bot is remembered `RES-011`
- [x] 0989 C copies the replay code `RES-012`
- [x] 0990 V watches the run you just played `RES-013`
- [x] 0991 R replays the same shift against your own ghost `RES-014`
- [x] 0992 The ghost is your best run, not your last `RES-015`
- [x] 0993 With ghosts switched off there is no ghost `RES-016`
- [x] 0994 Enter plays another shift on the same tier `RES-017`
- [x] 0995 Esc on the result goes to the title `RES-018`
- [x] 0996 New achievements pop up one at a time `RES-019`

</details>

<details>
<summary><b>Daily, gauntlet, lessons and Classic in the window</b>: 25 (code: App.kt; tests: UiTests.kt)</summary>

- [x] 0997 The daily starts today's shift and ranks on today's board `SCR-001`
- [x] 0998 Replaying the daily races your best daily ghost `SCR-002`
- [x] 0999 The daily ghost comes back from the record board after a restart `SCR-003`
- [x] 1000 On the draft screen, 1 takes the first module `SCR-004`
- [x] 1001 On the draft screen, 2 takes the second module `SCR-005`
- [x] 1002 On the draft screen, 3 takes the third module `SCR-006`
- [x] 1003 Modules can be picked with arrows and Enter `SCR-007`
- [x] 1004 Esc on the draft screen opens the pause menu, and back again `SCR-008`
- [x] 1005 A whole gauntlet can be played and ranked `SCR-009`
- [x] 1006 The gauntlet has no undo `SCR-010`
- [x] 1007 The gauntlet has no restarts `SCR-011`
- [x] 1008 A hint in a gauntlet makes the whole gauntlet practice `SCR-012`
- [x] 1009 In the window, lesson 1 can be finished and leads to the next `SCR-013`
- [x] 1010 In the window, lesson 2 can be finished and leads to the next `SCR-014`
- [x] 1011 In the window, lesson 3 can be finished and leads to the next `SCR-015`
- [x] 1012 In the window, lesson 4 can be finished and leads to the next `SCR-016`
- [x] 1013 In the window, lesson 5 can be finished and leads to the next `SCR-017`
- [x] 1014 In the window, lesson 6 can be finished and leads to the tier screen `SCR-018`
- [x] 1015 A finished lesson waits for Enter and ignores other moves `SCR-019`
- [x] 1016 R starts a lesson over `SCR-020`
- [x] 1017 Running out of turns in a lesson starts it again `SCR-021`
- [x] 1018 Classic is playable in the window `SCR-022`
- [x] 1019 R in Classic deals the next seed, as it did in v2.1 `SCR-023`
- [x] 1020 Q leaves Classic `SCR-024`
- [x] 1021 A finished Classic game can make the Classic board `SCR-025`

</details>

<details>
<summary><b>Records, codes, replays and settings screens</b>: 22 (code: App.kt; tests: UiTests.kt)</summary>

- [x] 1022 The records screen has a board for each tier, the daily, the gauntlet and Classic `BRO-001`
- [x] 1023 Left and right turn through the boards and wrap `BRO-002`
- [x] 1024 Enter on a record plays it back `BRO-003`
- [x] 1025 A replay plays itself `BRO-005`
- [x] 1026 A replay ends on the recorded score `BRO-006`
- [x] 1027 Space pauses a replay `BRO-007`
- [x] 1028 Right steps a replay forward one turn `BRO-008`
- [x] 1029 Left steps a replay back one turn, exactly `BRO-009`
- [x] 1030 Space at the end of a replay starts it again `BRO-010`
- [x] 1031 R during a replay lets you play that shift against that run `BRO-011`
- [x] 1032 Watching a replay adds nothing to your career `BRO-012`
- [x] 1033 A replay code can be typed in and watched `BRO-013`
- [x] 1034 A replay code can be pasted, stray line breaks and all `BRO-014`
- [x] 1035 A challenge code starts that exact shift `BRO-015`
- [x] 1036 A damaged code says so and stays put `BRO-016`
- [x] 1037 Backspace edits the code rather than leaving `BRO-017`
- [x] 1038 Left and right step through all five palettes `BRO-020`
- [x] 1039 "Motion" can be switched off on the settings screen `BRO-021`
- [x] 1040 "Show threats" can be switched off on the settings screen `BRO-022`
- [x] 1041 "Race ghosts" can be switched off on the settings screen `BRO-023`
- [x] 1042 A setting changed in the window is there after a restart `BRO-024`
- [x] 1043 The field guide has four pages and the achievements two `BRO-025`

</details>

<details>
<summary><b>Booth mode</b>: 6 (code: App.kt, ParityDropSwing.kt; tests: UiTests.kt)</summary>

- [x] 1044 In booth mode there is no Quit `BTH-001`
- [x] 1045 An abandoned booth game returns to the title after 45 seconds `BTH-002`
- [x] 1046 Any key keeps a booth game alive `BTH-003`
- [x] 1047 At home, an idle game waits for ever `BTH-004`
- [x] 1048 A booth visitor who walks off mid-initials is not saved `BTH-005`
- [x] 1049 A full shift takes 40 key presses, so a booth visit stays short `BTH-006`

</details>

<details>
<summary><b>What is drawn</b>: 119 (code: Painter.kt, Theme.kt; tests: UiTests.kt)</summary>

- [x] 1050 The title screen draws in Night grid `PNT-001`
- [x] 1051 The tiers screen draws in Night grid `PNT-002`
- [x] 1052 The play screen draws in Night grid `PNT-003`
- [x] 1053 The pause screen draws in Night grid `PNT-004`
- [x] 1054 The result screen draws in Night grid `PNT-005`
- [x] 1055 The draft screen draws in Night grid `PNT-006`
- [x] 1056 The records screen draws in Night grid `PNT-007`
- [x] 1057 The badges screen draws in Night grid `PNT-008`
- [x] 1058 The guide screen draws in Night grid `PNT-009`
- [x] 1059 The settings screen draws in Night grid `PNT-010`
- [x] 1060 The code screen draws in Night grid `PNT-011`
- [x] 1061 The title screen draws in Cloud day `PNT-012`
- [x] 1062 The tiers screen draws in Cloud day `PNT-013`
- [x] 1063 The play screen draws in Cloud day `PNT-014`
- [x] 1064 The pause screen draws in Cloud day `PNT-015`
- [x] 1065 The result screen draws in Cloud day `PNT-016`
- [x] 1066 The draft screen draws in Cloud day `PNT-017`
- [x] 1067 The records screen draws in Cloud day `PNT-018`
- [x] 1068 The badges screen draws in Cloud day `PNT-019`
- [x] 1069 The guide screen draws in Cloud day `PNT-020`
- [x] 1070 The settings screen draws in Cloud day `PNT-021`
- [x] 1071 The code screen draws in Cloud day `PNT-022`
- [x] 1072 The title screen draws in High contrast `PNT-023`
- [x] 1073 The tiers screen draws in High contrast `PNT-024`
- [x] 1074 The play screen draws in High contrast `PNT-025`
- [x] 1075 The pause screen draws in High contrast `PNT-026`
- [x] 1076 The result screen draws in High contrast `PNT-027`
- [x] 1077 The draft screen draws in High contrast `PNT-028`
- [x] 1078 The records screen draws in High contrast `PNT-029`
- [x] 1079 The badges screen draws in High contrast `PNT-030`
- [x] 1080 The guide screen draws in High contrast `PNT-031`
- [x] 1081 The settings screen draws in High contrast `PNT-032`
- [x] 1082 The code screen draws in High contrast `PNT-033`
- [x] 1083 The title screen draws in Red-green safe `PNT-034`
- [x] 1084 The tiers screen draws in Red-green safe `PNT-035`
- [x] 1085 The play screen draws in Red-green safe `PNT-036`
- [x] 1086 The pause screen draws in Red-green safe `PNT-037`
- [x] 1087 The result screen draws in Red-green safe `PNT-038`
- [x] 1088 The draft screen draws in Red-green safe `PNT-039`
- [x] 1089 The records screen draws in Red-green safe `PNT-040`
- [x] 1090 The badges screen draws in Red-green safe `PNT-041`
- [x] 1091 The guide screen draws in Red-green safe `PNT-042`
- [x] 1092 The settings screen draws in Red-green safe `PNT-043`
- [x] 1093 The code screen draws in Red-green safe `PNT-044`
- [x] 1094 The title screen draws in Amber terminal `PNT-045`
- [x] 1095 The tiers screen draws in Amber terminal `PNT-046`
- [x] 1096 The play screen draws in Amber terminal `PNT-047`
- [x] 1097 The pause screen draws in Amber terminal `PNT-048`
- [x] 1098 The result screen draws in Amber terminal `PNT-049`
- [x] 1099 The draft screen draws in Amber terminal `PNT-050`
- [x] 1100 The records screen draws in Amber terminal `PNT-051`
- [x] 1101 The badges screen draws in Amber terminal `PNT-052`
- [x] 1102 The guide screen draws in Amber terminal `PNT-053`
- [x] 1103 The settings screen draws in Amber terminal `PNT-054`
- [x] 1104 The code screen draws in Amber terminal `PNT-055`
- [x] 1105 Nothing on the title screen runs off the edge `PNT-056`
- [x] 1106 Nothing on the tiers screen runs off the edge `PNT-057`
- [x] 1107 Nothing on the play screen runs off the edge `PNT-058`
- [x] 1108 Nothing on the pause screen runs off the edge `PNT-059`
- [x] 1109 Nothing on the result screen runs off the edge `PNT-060`
- [x] 1110 Nothing on the draft screen runs off the edge `PNT-061`
- [x] 1111 Nothing on the records screen runs off the edge `PNT-062`
- [x] 1112 Nothing on the badges screen runs off the edge `PNT-063`
- [x] 1113 Nothing on the guide screen runs off the edge `PNT-064`
- [x] 1114 Nothing on the settings screen runs off the edge `PNT-065`
- [x] 1115 Nothing on the code screen runs off the edge `PNT-066`
- [x] 1116 In Night grid, text has at least 7.0:1 contrast `PNT-067`
- [x] 1117 In Night grid, quiet text has at least 4.5:1 contrast `PNT-068`
- [x] 1118 In Night grid, the 0 colour has at least 4.5:1 contrast `PNT-069`
- [x] 1119 In Night grid, the 1 colour has at least 4.5:1 contrast `PNT-070`
- [x] 1120 In Night grid, danger has at least 4.5:1 contrast `PNT-071`
- [x] 1121 In Night grid, good news has at least 4.5:1 contrast `PNT-072`
- [x] 1122 In Night grid, a highlighted row is readable `PNT-073`
- [x] 1123 In Cloud day, text has at least 7.0:1 contrast `PNT-074`
- [x] 1124 In Cloud day, quiet text has at least 4.5:1 contrast `PNT-075`
- [x] 1125 In Cloud day, the 0 colour has at least 4.5:1 contrast `PNT-076`
- [x] 1126 In Cloud day, the 1 colour has at least 4.5:1 contrast `PNT-077`
- [x] 1127 In Cloud day, danger has at least 4.5:1 contrast `PNT-078`
- [x] 1128 In Cloud day, good news has at least 4.5:1 contrast `PNT-079`
- [x] 1129 In Cloud day, a highlighted row is readable `PNT-080`
- [x] 1130 In High contrast, text has at least 7.0:1 contrast `PNT-081`
- [x] 1131 In High contrast, quiet text has at least 4.5:1 contrast `PNT-082`
- [x] 1132 In High contrast, the 0 colour has at least 4.5:1 contrast `PNT-083`
- [x] 1133 In High contrast, the 1 colour has at least 4.5:1 contrast `PNT-084`
- [x] 1134 In High contrast, danger has at least 4.5:1 contrast `PNT-085`
- [x] 1135 In High contrast, good news has at least 4.5:1 contrast `PNT-086`
- [x] 1136 In High contrast, a highlighted row is readable `PNT-087`
- [x] 1137 In Red-green safe, text has at least 7.0:1 contrast `PNT-088`
- [x] 1138 In Red-green safe, quiet text has at least 4.5:1 contrast `PNT-089`
- [x] 1139 In Red-green safe, the 0 colour has at least 4.5:1 contrast `PNT-090`
- [x] 1140 In Red-green safe, the 1 colour has at least 4.5:1 contrast `PNT-091`
- [x] 1141 In Red-green safe, danger has at least 4.5:1 contrast `PNT-092`
- [x] 1142 In Red-green safe, good news has at least 4.5:1 contrast `PNT-093`
- [x] 1143 In Red-green safe, a highlighted row is readable `PNT-094`
- [x] 1144 In Amber terminal, text has at least 7.0:1 contrast `PNT-095`
- [x] 1145 In Amber terminal, quiet text has at least 4.5:1 contrast `PNT-096`
- [x] 1146 In Amber terminal, the 0 colour has at least 4.5:1 contrast `PNT-097`
- [x] 1147 In Amber terminal, the 1 colour has at least 4.5:1 contrast `PNT-098`
- [x] 1148 In Amber terminal, danger has at least 4.5:1 contrast `PNT-099`
- [x] 1149 In Amber terminal, good news has at least 4.5:1 contrast `PNT-100`
- [x] 1150 In Amber terminal, a highlighted row is readable `PNT-101`
- [x] 1151 The Tracer can be told from every other drone by shape alone `PNT-102`
- [x] 1152 The Hound can be told from every other drone by shape alone `PNT-103`
- [x] 1153 The Interceptor can be told from every other drone by shape alone `PNT-104`
- [x] 1154 The Patrol can be told from every other drone by shape alone `PNT-105`
- [x] 1155 The Sentry can be told from every other drone by shape alone `PNT-106`
- [x] 1156 The Mirror can be told from every other drone by shape alone `PNT-107`
- [x] 1157 The Echo can be told from every other drone by shape alone `PNT-108`
- [x] 1158 The Jammer can be told from every other drone by shape alone `PNT-109`
- [x] 1159 0 and 1 are told apart by shape, not only colour `PNT-110`
- [x] 1160 At 640 by 360 the picture is scaled to fit and centred `PNT-111`
- [x] 1161 At 1920 by 1080 the picture is scaled to fit and centred `PNT-112`
- [x] 1162 At 1024 by 768 the picture is scaled to fit and centred `PNT-113`
- [x] 1163 At 900 by 1200 the picture is scaled to fit and centred `PNT-114`
- [x] 1164 With motion off, a waiting screen does not move at all `PNT-115`
- [x] 1165 With motion off, moves land at once instead of sliding `PNT-116`
- [x] 1166 The courier is drawn in the colour of its bit `PNT-117`
- [x] 1167 A parity drop is celebrated on the grid `PNT-118`
- [x] 1168 Under fog, hidden cells give nothing away `PNT-119`

</details>

<!-- checklist:end -->
