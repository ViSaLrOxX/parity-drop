# Build evidence

- Built with JetBrains Kotlin compiler `kotlinc-jvm 2.5.0`, downloaded 13 Dec 2026 from the official JetBrains Kotlin release (tag v2.5.0). See `build/tool-version.log`.
- Build and test timestamps (UTC): see `build/build-date.log`, `build/compile-main.log`, `build/compile-test.log`, `build/test-run.log`.
- Compiler invoked with `-Xallow-pre-17-runtime-jdk` because the local runtime is JRE 11; documented at https://jb.gg/kotlin-compiler-jdk-17-migration.
- Test suite: 14 checks, all passing (see `build/test-run.log`).
- Scripted playthrough of the packaged jar: `build/playthrough.log`.

## JetBrains IDE evidence (IntelliJ IDEA 2025.3, build IU-253.28294.334)

- Project opened, indexed and inspected in IntelliJ IDEA 2025.3 (free feature set, no license or account used). The `.idea/` project folder and `parity-drop.iml` are committed, as the hackathon rules encourage.
- IDEA code inspection over `src/` with the Project Default profile completed with zero reported problems (output captured during the run; IDEA writes no result files when a profile reports no problems).
- IDEA formatter (`format.sh -allowDefaults`) run over all Kotlin sources; sources already conformed to the default Kotlin style.
- JDK table registered for headless runs; inspections used the IDE's own analysis engine over Game.kt, Main.kt and GameTest.kt.

## Playtest evidence

- `src/dev/kotlin/paritydrop/AutoPlayer.kt` is a scripted bot that plays a full seeded run. Compiled with the same JetBrains kotlinc invocation.
- Full run 13 Dec 2026, seed 7: WON, score 100, 40/40 turns. Transcript: `build/autoplay.log`.
- Visual proof: `build/playtest-start.png`, `build/playtest-mid.png`, `build/playtest-end.png`, `build/playtest.gif` (rendered from the actual game output above; same text, color-coded).

## Graphical front end and interactive verification (13 Dec 2026, second pass)

- Swing front end `src/ui/kotlin/paritydrop/ParityDropSwing.kt`: WASD/arrow keys, space wait, r restart, q quit; HUD shows turn, score, combo, shield. Same tested engine.
- Compiled with JetBrains kotlinc 2.5.0; engine test suite still 14/14 passing after all changes.
- Real interactive verification (not autoplay): run under Xvfb, 20 OS-level key events delivered via java.awt.Robot to the live window; per-key state logged in `build/ui-verify.log` (turns advance per key, shield drops on hazard adjacency, shard collected at turn 14, score 0 -> 10). Screen captures from the X server: `build/ui-shot-start.png`, `build/ui-shot-mid.png`, `build/ui-shot-end.png`.
- IDEA-driven implementation step: IntelliJ IDEA 2025.3 code inspection over the UI work reported 6 findings (CanBePrimaryConstructorProperty, ReplaceJavaStaticMethodWithKotlinAnalog x2, HasPlatformType x2, SpellCheckingInspection, unused parameter). All fixed in source; full recompile and test suite green after fixes. Caveat: a confirming re-inspection could not be re-run because IDEA's headless inspection served stale index results and clearing the index removed the headless SDK registration; the fixes are verified by recompile, tests, and source review.

## v2 feature pass (13 Dec 2026, overnight)

- New mechanics: drone waves escalate at the 3/8 and 3/4 marks (3 up to 5 drones), powerup cells spawn every 8 turns (shield '+' restores one shield up to the cap, freeze 'F' pauses drone drift for three drift-eligible turns), HUD shows drone count and frozen state.
- Test suite now 21 checks, all passing. The new tests caught and fixed two engine bugs (freeze decrementing on its collection turn; wave test exposed WAIT-heavy lethality, resolved by scaling wave marks to the turn limit).
- Autoplayer full run after v2: WON, score 130 (build/autoplay-v2.log).
- Interactive re-verification under Xvfb with 20 Robot key events: build/ui-verify.log; captures ui-shot-start/mid/end.png with a live shield powerup visible mid-run.

## v2.1 booth polish (13 Dec 2026)

- Title screen (press any key to start) and session-best tracking; restart returns to the title screen showing the session best.
- 21/21 tests still passing; interactive Xvfb + Robot run re-verified (ENTER consumed by the title screen, then 20 gameplay keys).

## v3.0 (16 Dec 2026)

Environment: Linux, JDK 21, `kotlinc-jvm 2.5.0` from the official JetBrains release (SHA-256 checked against the published one). Compiled for Java 11. Written from the v2.1 source and a brief. IntelliJ IDEA was not available in that environment, so **no IDEA inspection or formatter run is claimed for v3**. The files in `.run/` were written by hand and have not yet been opened in the IDE.

The v2.1 sections above refer to files in `build/` and to a committed `.idea/` folder. Neither was in the source zip v3 started from, so they are not in this package either.

### What was recorded first

- The v2.1 suite was run before any change: 21/21 passing.
- 40 scripted runs of the untouched v2.1 engine were hashed frame by frame. `GameTest.kt` replays all 40 against the current `Game.kt`.
- `AutoPlayer.kt` on seed 7 gives WON, score 130 on both the old and the new source, as in the v2 log.

### Results

| Check | Result |
|---|---|
| `./build.sh test` (engine, terminal, window, drawing) | 1,430 tests, 1,430 passed; 1,168 are listed as features |
| `GameTestKt`, compiled with the v2.1 command | 1,131 tests, all passed |
| Real window, OS key events through `java.awt.Robot` under Xvfb (`./build.sh verify`) | 40 keys, window score 2,776, engine score 2,776, same replay code |
| The same on a Java 11 runtime | Passed |
| Booth mode in the real window | Fills the display, no Quit, title demo running |
| `build.bat` | Not run: no Windows machine here |

### Do the tests notice when the game breaks?

30 one-line sabotages were applied one at a time, each followed by a full build and test run. 28 were caught first time. The two that survived were the distance at which a drone can be grazed again, and how close to you a reinforcement may land. A test was added for each, and both are now caught.

### Bugs found on the way

- `Profile` read its save file before its counters existed. The first launch worked and every later one would have crashed. Found by the "survives a restart" tests.
- The flip and gate lessons had their bits the wrong way round, so both could be passed without learning anything.
- There was no way out of the gauntlet's draft screen.
- In the high contrast palette, the code entry box was black on black.
- Full screen depended on the window manager agreeing to maximise.
- From v2.1: a board too small to hold a drone three cells away hung for ever. It now deals the furthest free cell.
- From v2.1, kept on purpose: two Classic drones can step onto the same cell. Fixing it would change old seeds.

### Balance

Simulated with a careless player who walks straight at shards and looks for drones on 60% of turns, 400 shifts per tier. Survival: Rookie 45%, Agent 26%, Veteran 15%, Elite 8%. Median score of the house bot over 30 shifts per tier: 1,315, 1,504, 1,704 and 2,210. These are models, not people. Nobody has playtested v3 yet.

The house bot's weights came from a random search over 56 shifts. On 56 shifts it had not seen, the payout-adjusted average went from 646 to 1,068.
