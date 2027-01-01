# Android Gomoku (Five-in-a-Row): Human vs AI Plan

Stack: Kotlin, Jetpack Compose, MVVM. Scope: human vs AI only, focused on the machine side. Start in one `:gomoku` feature module; split components only when an independent reuse or build need exists. This is a plan; it contains no code.

Opening moves come from the supplied Zhihu article; rules and opening evaluations come from the sources in the last section. No move has been verified by this engine yet.

## 1. Key decisions

- 15×15 board with two rule profiles: **Free-style** (default) and **Renju move restrictions with free opening**. The profile is fixed per game and stored with the record. The v1 Renju profile does not implement an official match opening protocol.
- The player picks Black or White.
- A rule-based search engine chooses every move.
- On-device AI (a small CNN) is an optional second phase. A general LLM may comment on games but never picks moves.

## 2. Rule sets

| Topic | Free-style | Renju |
|---|---|---|
| Black wins with | five or more | exactly five |
| White wins with | five or more | five or more |
| Black forbidden | nothing | overline, double-four, double-three (a forbidden move loses) |
| Balance | proven first-player win (Allis) | Renju move restrictions; v1 uses a free opening |

### 2.1 Renju definitions (RIF rules)
- **Four:** one more stone makes five.
- **Straight four:** unbroken four with two different points that make five.
- **Three:** one more stone, without making five, gives a straight four.
- **Double-four / double-three:** one move creates two or more fours / threes meeting at that point.
- Five takes priority: a move making exactly five is never forbidden.

### 2.2 Forbidden-move detection (Black, point p)
1. Place p temporarily. Exact five in any direction → legal, Black wins.
2. Any line of six or more → forbidden.
3. Count fours, allowing two in the same direction. Two or more → forbidden.
4. For each direction, look for an empty q that turns it into a straight four. Count it as a three only if q is itself legal (check q recursively with p on the board).
5. Two or more real threes → forbidden. Otherwise legal.
6. Undo all temporary stones.

Step 4 handles false threes. Renju needs an 11-cell window for Black, and cached results must be invalidated when the position changes.

### 2.3 Engine changes under Renju
- Black candidates exclude forbidden points, including inside VCF/VCT.
- If Black's only block of a White five is forbidden, the position is lost.
- AI as White searches for traps that force Black onto a forbidden point.
- UI marks forbidden points and explains why. Under the Renju move profile, confirming a forbidden move loses; an optional Easy-mode assist may block the tap, but must be presented as assistance rather than a different rule result.

## 3. Opening rules (match protocol, not in v1)
v1 lets the player pick a colour and then play freely. Do not add an opening-protocol interface until a protocol is included in scope.

| Protocol | Steps |
|---|---|
| RIF (world championships 1996–2008) | Tentative Black places the first 3 stones (one of 26 openings); tentative White may swap; White plays move 4; Black offers two non-symmetric 5th moves; White picks one |
| Soosõrv-8 (current international renju) | Includes colour swaps; White declares 1–8 fifth-move offers with move 4. Take the full steps from RIF before building |
| Swap2 (gomoku) | First player places 2 black + 1 white; second player takes White and moves, takes Black, or adds 1 white + 1 black and lets the first player choose |

## 4. Modules

| Module | Responsibility |
|---|---|
| `:gomoku` | Board, patterns, evaluation, search, opening data, Compose screens, ViewModel, records and settings |

Keep the engine code independent of Android APIs inside this module. Add a separate module only if the model or engine later needs independent reuse or build lifecycle.

Engine input: position, difficulty, time budget. Output: move, depth, node count, proven-win flag.

## 5. Engine

### 5.1 Board and patterns
- 225-cell array, move stack, Zobrist hash, 72 lines of length ≥ 5.
- 9-cell window around a point; 8 neighbours × 3 states = 6,561-entry pattern table.
- Incremental updates on the four affected lines.

| Pattern | Score |
|---|---|
| Five | 1,000,000 |
| Open four | 100,000 |
| Simple four | 10,000 |
| Open three | 8,000 |
| Closed three | 800 |
| Open two | 500 |
| Closed two | 50 |

Double four, four-three and double three get extra weight. All scores are tuning starting points.

### 5.2 Move decision order
1. Win now.
2. Block the opponent's five.
3. Make an open four.
4. Search for VCF (victory by continuous fours).
5. Against open threes or opponent VCF, restrict to valid defences and counter-fours.
6. Opening book.
7. Full search.

### 5.3 Search
- Negamax with alpha-beta, iterative deepening, transposition table; PVS on Hard.
- Candidates within 2 cells of any stone, plus book moves. Forced defences are never cut off.
- Ordering: TT move, fives, fours and threes, killer/history, static or model score.
- VCT (continuous threats) runs separately with its own limits and must consider counter-fours. A timeout means "not proven".

### 5.4 Difficulty levels

| Setting | Easy | Normal | Hard |
|---|---|---|---|
| Depth target | 2 | 4–6 | 8–12 |
| Candidates | 8 | 12 | 20 |
| Time limit | 0.3 s | 1 s | 3 s |
| VCF / VCT | none | shallow VCF | deep VCF + VCT |
| Book | none | verified entries only | verified entries only |
| Randomness | top 3 weighted | near-equal only | minimal |

Every level takes a five and blocks a five. Calibrate depth and time on real devices.

### 5.5 Optional on-device model
- Small residual CNN with policy and value heads, trained offline on self-play data.
- Quantized LiteRT model under 5 MB, used for move ordering and evaluation.
- Ship only if it wins at least 55% against pure search at equal time.

### 5.6 Concurrency
- Search on `Dispatchers.Default` against a board copy, checking cancellation and deadline regularly.
- Tag requests with game ID and move version; drop stale results after undo or restart.

## 6. Game features

- **Flow:** idle → player turn ⇄ AI thinking → win/loss/draw/resign; pause from any active state.
- **Undo:** after a completed player/AI turn pair, removes both moves. If AI is still thinking after the player's move, cancel that search, invalidate its request version, and remove the player's pending move only. A cancelled or stale search result must never be applied. An AI opening move with no player move to pair cannot be undone. Limits: Easy unlimited, Normal 3, Hard 1.
- **Time:** per-move and total thinking time for both sides, plus game duration, using a monotonic clock. Pauses and background time are excluded.
- **Slow-move alert:** 30 s hint, 60 s vibration and text, then every 30 s. Configurable; no forfeit.
- **Points:** base win/draw/loss deltas: Easy +10/+2/−3, Normal +25/+5/−5, Hard +50/+10/−8. For a win only, calculate `roundHalfUp(baseWin × (1 − 0.20 × min(undoCount, 3)) × (1 + fastBonus))`, where `fastBonus` is 0.10 when mean thinking time is under 10 seconds and 0 otherwise. The mean includes every completed player and AI turn in the game, including turns later undone; cancelled searches are excluded. Draw and loss use their base delta. Apply the resulting delta once at game end; total points cannot fall below 0.
- **Screen:** level, score, duration; Canvas board with last-move and winning-line marks; timers and AI indicator; undo, restart, resign, pause; tap-to-preview then confirm.

## 7. Opening framework (shared by all openings)

**Coordinates:** columns A–O, rows 1–15, centre H8. Offsets are relative to H8.

**Rule scope:** the reference evaluations are for renju under the old RIF opening rule. A *complete, proven* Black win in renju also holds in free-style, because White's options are the same and Black's only grow. White-favoured results and single-move ratings do not transfer; re-evaluate them per rule set.

**Applicability:** B1 must be H8, W2 one of its 8 neighbours, and B3 inside the central 5×5. Otherwise skip the book.

**Normalization:** rotate/reflect so W2 becomes H9 (direct) or I9 (indirect). Then mirror so B3 has `dx ≥ 0` (direct) or `dx ≥ dy` (indirect). Keep the transform and apply its inverse to the book move.

**Entry fields:** ID, names, B3, W4, B5 candidates, rating, source, verified flag, minimum level.

**Who chooses what:** as Black, the AI picks B3 to fit the player's W2. As White, it picks W2 and W4; the player picks B3.

**B3 selection as AI Black:** Normal and Hard may choose only entries with a solver status for the exact rule profile and position. Prefer proven results; unverified article candidates must not influence move selection. Under the Renju move profile, never picks Youxing or Huixing when the applicable verified data marks them as losing.

**Safety check before any book move:** the point is empty and legal for the active rule profile; no immediate win or mandatory defence is missed. A shallow search may reject an obvious tactical blunder, but cannot prove a move safe. Unknown or unverified entries are not used; if a search has not proved the book claim, treat the entry as a heuristic candidate only and let the normal search choose the move. Fall back to search when a check fails.

## 8. Verification of opening data
- Ratings in the article state no rule set, so treat them as hints, not engine evaluations. The supplied opening entries are unverified and are disabled for move selection until checked.
- Solver result per exact rule profile and position: proven win, unrefuted, refuted, or unverified. Unverified entries are excluded from runtime selection. Only proven wins are labelled "Win" in the app; refuted moves are removed. Unrefuted entries may be used only as low-priority candidates and must not be described as safe or winning.
- The article's "6-move forced win" section is excluded because its diagrams are unavailable. Its proverbs (stay close, press, probe, counter) are only low-weight ordering features, kept if self-play shows a gain.

## 9. Testing
- Unit tests: win detection, patterns at edges, hash undo, all 8 transforms, every book point legal.
- Renju tests: overline, double-four on one line, false three, recursive double-three, five overriding a forbidden shape.
- Every enabled book move is checked for legality under its declared rule profile; entries intended for both profiles are checked under both. Tests also verify unverified entries cannot reach move selection and that shallow search results are never reported as proofs.
- Tactical puzzles per level; self-play with swapped colours (higher level wins ≥ 80%).
- Timeout overshoot under 100 ms; undo during search, rotation, background and process death.

## 10. Milestones (one developer)
1. Board, patterns, Easy: 1 week.
2. UI, undo, timers, points: 1 week.
3. Alpha-beta, TT, VCF, Normal, Renju detection: 2–3 weeks.
4. VCT, opening book, verification, Hard: 2–3 weeks.
5. Optional model: 3+ weeks.

## 11. Direct openings (W2 = H9)


### D01 Hanxing (Cold Star) 寒星

- **Key:** B1 H8, W2 H9, B3 H10 (offset +0,+2). **Levels:** Hard.
- **Article-reported evaluation (Renju, unverified):** sure Black win. Do not use as book priority until proven for the active rule profile. If encountered, search deeply on Hard.
- **Shape:** B1–B3 are collinear but W2 sits between them, so that line is dead. Do not score it.
- **Symmetry:** the 3-stone position mirrors onto itself. Store one side and match mirrored W4 moves (I10↔G10, J10↔F10, J9↔F9).

Source: article, unverified.

| W4 | B5 Win | B5 Favoured | B5 Balanced | Avoid / unrated |
|---|---|---|---|---|
| I10 | G8, G9, I9 | – | – | – |
| J10 | F8, G9 | – | – | – |
| H11 | G7, I9 | – | – | – |
| J9 | F8, G9, I9 | – | – | – |

- **AI as Black:** on a listed W4, try Win, then Favoured, then Balanced moves; each must pass the safety check. Unlisted W4 → search.
- **AI as White:** probe W4 in the order J10 → H11 → I10 → J9; every listed W4 claims a Black win, so also search unlisted W4 moves.
- **Verify:** replay each of the 10 claimed-win B5 moves with the solver.

### D02 Xiyue (Creek Moon) 溪月

- **Key:** B1 H8, W2 H9, B3 I10 (offset +1,+2). **Levels:** Hard.
- **Article-reported evaluation (Renju, unverified):** sure Black win. Do not use as book priority until proven for the active rule profile. If encountered, search deeply on Hard.
- **Shape:** B1 and B3 share no line. Build through shared intersections; no immediate two.
- **Transposition:** same shape as 峡月. Moves below are transformed into this opening's coordinates. The board position is shifted, so re-verify edge-sensitive lines.

Source: derived from Xiayue (Gorge Moon) by rotation/reflection plus shift, unverified.

| W4 | B5 Win | B5 Favoured | B5 Balanced | Avoid / unrated |
|---|---|---|---|---|
| I9 | J9 | G10, I8 | – | – |
| I8 | G10 | J10, J7 | J9, I9 | – |
| I7 | J10, G10, J9 | – | – | – |
| J10 | G9, I8, G8 | – | J9 | – |

- **AI as Black:** on a listed W4, try Win, then Favoured, then Balanced moves; each must pass the safety check. Unlisted W4 → search.
- **AI as White:** probe W4 in the order I9 → I8 → I7 → J10; every listed W4 claims a Black win, so also search unlisted W4 moves.
- **Verify:** replay each of the 8 claimed-win B5 moves with the solver.

### D03 Shuxing (Sparse Star) 疏星

- **Key:** B1 H8, W2 H9, B3 J10 (offset +2,+2). **Levels:** Hard.
- **Article-reported evaluation (Renju, unverified):** mostly equal, slightly better for White. Treat as contested; no forced line is assumed and AI White may favour a counter-attack.
- **Shape:** B1–B3 form a jump two (one gap at I9). Score the gap and both ends.

Source: article, unverified.

| W4 | B5 Win | B5 Favoured | B5 Balanced | Avoid / unrated |
|---|---|---|---|---|
| I9 | – | – | G9, I8, I11, J8, J9 | – |
| I8 | I9, J7, J9 | – | – | – |
| G7 | I9, I11 | – | – | – |
| G8 | I9, I10 | – | J9 | – |

- **AI as Black:** on a listed W4, try Win, then Favoured, then Balanced moves; each must pass the safety check. Unlisted W4 → search.
- **AI as White:** probe W4 in the order I9 → G7 → G8 → I8; I9 list no Black win.
- **Verify:** replay each of the 7 claimed-win B5 moves with the solver.

### D04 Huayue (Flower Moon) 花月

- **Key:** B1 H8, W2 H9, B3 I9 (offset +1,+1). **Levels:** Normal, Hard.
- **Article-reported evaluation (Renju, unverified):** sure Black win. Do not use as book priority until proven for the active rule profile. If encountered, search deeply on Hard.
- **Shape:** B1–B3 form a connected two. Check both extensions for open-three potential.

Source: article, unverified.

| W4 | B5 Win | B5 Favoured | B5 Balanced | Avoid / unrated |
|---|---|---|---|---|
| I8 | G7, I7, J7 | – | – | – |
| J7 | G7, I7, I8 | – | – | – |

- **AI as Black:** on a listed W4, try Win, then Favoured, then Balanced moves; each must pass the safety check. Unlisted W4 → search.
- **AI as White:** probe W4 in the order I8 → J7; every listed W4 claims a Black win, so also search unlisted W4 moves.
- **Verify:** replay each of the 6 claimed-win B5 moves with the solver.

### D05 Canyue (Waning Moon) 残月

- **Key:** B1 H8, W2 H9, B3 J9 (offset +2,+1). **Levels:** Hard.
- **Article-reported evaluation (Renju, unverified):** Black advantage. Do not use as book priority until verified; AI White searches for counter-threats.
- **Shape:** B1 and B3 share no line. Build through shared intersections; no immediate two.

Source: article, unverified.

| W4 | B5 Win | B5 Favoured | B5 Balanced | Avoid / unrated |
|---|---|---|---|---|
| J8 | I7 | G7, G10 | – | – |
| G8 | I10 | I8 | J10 | – |
| G7 | I8, I10 | – | – | – |
| J10 | I7, I8 | – | – | – |

- **AI as Black:** on a listed W4, try Win, then Favoured, then Balanced moves; each must pass the safety check. Unlisted W4 → search.
- **AI as White:** probe W4 in the order G8 → J8 → G7 → J10; every listed W4 claims a Black win, so also search unlisted W4 moves.
- **Verify:** replay each of the 6 claimed-win B5 moves with the solver.

### D06 Yuyue (Rain Moon) 雨月

- **Key:** B1 H8, W2 H9, B3 I8 (offset +1,+0). **Levels:** Hard.
- **Article-reported evaluation (Renju, unverified):** sure Black win. Do not use as book priority until proven for the active rule profile. If encountered, search deeply on Hard.
- **Shape:** B1–B3 form a connected two. Check both extensions for open-three potential.
- **Transposition:** same shape as 云月. Moves below are transformed into this opening's coordinates. The board position is shifted, so re-verify edge-sensitive lines.

Source: derived from Yunyue (Cloud Moon) by rotation/reflection plus shift, unverified.

| W4 | B5 Win | B5 Favoured | B5 Balanced | Avoid / unrated |
|---|---|---|---|---|
| G8 | I10 | J9, F7 | G9 | – |
| I7 | J10 | J9 | – | – |
| J8 | I7 | J10, G9 | I9, G7 | – |
| I9 | J8, G8 | – | J7 | I7 (losing) |

- **AI as Black:** on a listed W4, try Win, then Favoured, then Balanced moves; each must pass the safety check. Unlisted W4 → search.
- **AI as White:** probe W4 in the order I7 → G8 → J8 → I9; every listed W4 claims a Black win, so also search unlisted W4 moves.
- **Verify:** replay each of the 5 claimed-win B5 moves with the solver.

### D07 Jinxing (Golden Star) 金星

- **Key:** B1 H8, W2 H9, B3 J8 (offset +2,+0). **Levels:** Hard.
- **Article-reported evaluation (Renju, unverified):** sure Black win. Do not use as book priority until proven for the active rule profile. If encountered, search deeply on Hard.
- **Shape:** B1–B3 form a jump two (one gap at I8). Score the gap and both ends.

Source: article, unverified.

| W4 | B5 Win | B5 Favoured | B5 Balanced | Avoid / unrated |
|---|---|---|---|---|
| G8 | I10 | I9 | – | – |
| I10 | I7 | I9 | – | – |
| G7 | I7, I8, I9 | – | – | – |
| I9 | I7, I8 | – | – | – |

- **AI as Black:** on a listed W4, try Win, then Favoured, then Balanced moves; each must pass the safety check. Unlisted W4 → search.
- **AI as White:** probe W4 in the order G8 → I10 → I9 → G7; every listed W4 claims a Black win, so also search unlisted W4 moves.
- **Verify:** replay each of the 7 claimed-win B5 moves with the solver.

### D08 Songyue (Pine Moon) 松月

- **Key:** B1 H8, W2 H9, B3 H7 (offset +0,-1). **Levels:** Hard.
- **Article-reported evaluation (Renju, unverified):** slightly better for Black. Do not use as book priority until verified; AI White searches for counter-threats.
- **Shape:** B1–B3 form a connected two. Check both extensions for open-three potential.
- **Symmetry:** the 3-stone position mirrors onto itself. Store one side and match mirrored W4 moves (J8↔F8, I10↔G10).

Source: article, unverified.

| W4 | B5 Win | B5 Favoured | B5 Balanced | Avoid / unrated |
|---|---|---|---|---|
| H6 | – | I8 | I9, I10, J8 | – |
| J8 | I6 | G8 | – | – |
| H10 | I7, I8, J9 | – | – | – |
| I10 | G8, I8 | – | – | – |

- **AI as Black:** on a listed W4, try Win, then Favoured, then Balanced moves; each must pass the safety check. Unlisted W4 → search.
- **AI as White:** probe W4 in the order H6 → J8 → I10 → H10; H6 list no Black win.
- **Verify:** replay each of the 6 claimed-win B5 moves with the solver.

### D09 Qiuyue (Hill Moon) 丘月

- **Key:** B1 H8, W2 H9, B3 I7 (offset +1,-1). **Levels:** Hard.
- **Article-reported evaluation (Renju, unverified):** slightly better for Black. Do not use as book priority until verified; AI White searches for counter-threats.
- **Shape:** B1–B3 form a connected two. Check both extensions for open-three potential.
- **Data:** the article gives no continuations.
- **AI as Black:** after B3, run normal search for B5. **AI as White:** search W4 normally.
- **Verify:** generate W4/B5 candidates offline with the solver, review them, then add them to the book.

### D10 Xinyue (New Moon) 新月

- **Key:** B1 H8, W2 H9, B3 J7 (offset +2,-1). **Levels:** Hard.
- **Article-reported evaluation (Renju, unverified):** Black advantage. Do not use as book priority until verified; AI White searches for counter-threats.
- **Shape:** B1 and B3 share no line. Build through shared intersections; no immediate two.

Source: article, unverified.

| W4 | B5 Win | B5 Favoured | B5 Balanced | Avoid / unrated |
|---|---|---|---|---|
| G8 | I10 | F7 | – | – |
| I10 | G8 | I7 | – | – |
| G7 | I6 | G9 | – | – |
| I9 | J9 | I7 | – | – |

- **AI as Black:** on a listed W4, try Win, then Favoured, then Balanced moves; each must pass the safety check. Unlisted W4 → search.
- **AI as White:** probe W4 in the order G8 → I10 → G7 → I9; every listed W4 claims a Black win, so also search unlisted W4 moves.
- **Verify:** replay each of the 4 claimed-win B5 moves with the solver.

### D11 Ruixing (Lucky Star) 瑞星

- **Key:** B1 H8, W2 H9, B3 H6 (offset +0,-2). **Levels:** Hard.
- **Article-reported evaluation (Renju, unverified):** mostly equal, slightly better for Black. Do not use as book priority until verified; AI White searches for counter-threats.
- **Shape:** B1–B3 form a jump two (one gap at H7). Score the gap and both ends.
- **Symmetry:** the 3-stone position mirrors onto itself. Store one side and match mirrored W4 moves (I10↔G10, I7↔G7, J7↔F7).

Source: article, unverified.

| W4 | B5 Win | B5 Favoured | B5 Balanced | Avoid / unrated |
|---|---|---|---|---|
| I10 | I7 | – | – | F8 (unfav.), J8 (unfav.), G8 (losing), G9 (losing), I8 (unrated) |
| I7 | G7, I6, J7 | – | – | – |
| H7 | I5, I7 | – | – | – |
| J7 | G7, I8 | – | – | – |

- **AI as Black:** on a listed W4, try Win, then Favoured, then Balanced moves; each must pass the safety check. Unlisted W4 → search.
- **AI as White:** probe W4 in the order I10 → H7 → J7 → I7; every listed W4 claims a Black win, so also search unlisted W4 moves.
- **Verify:** replay each of the 8 claimed-win B5 moves with the solver.

### D12 Shanyue (Mountain Moon) 山月

- **Key:** B1 H8, W2 H9, B3 I6 (offset +1,-2). **Levels:** Hard.
- **Article-reported evaluation (Renju, unverified):** Black advantage. Do not use as book priority until verified; AI White searches for counter-threats.
- **Shape:** B1 and B3 share no line. Build through shared intersections; no immediate two.

Source: article, unverified.

| W4 | B5 Win | B5 Favoured | B5 Balanced | Avoid / unrated |
|---|---|---|---|---|
| G10 | I8 | I9 | – | – |
| F7 | G8 | I8, I10 | – | – |
| I10 | G8 | I7 | – | – |
| G7 | G8, I7, J7 | – | – | – |

- **AI as Black:** on a listed W4, try Win, then Favoured, then Balanced moves; each must pass the safety check. Unlisted W4 → search.
- **AI as White:** probe W4 in the order G10 → I10 → F7 → G7; every listed W4 claims a Black win, so also search unlisted W4 moves.
- **Verify:** replay each of the 6 claimed-win B5 moves with the solver.

### D13 Youxing (Wandering Star) 游星

- **Key:** B1 H8, W2 H9, B3 J6 (offset +2,-2). **Levels:** Hard.
- **Article-reported evaluation (Renju, unverified):** sure White win. AI Black must not avoid this B3 based on this claim until it is verified. If the player picks it, AI White searches VCF/VCT from move 4.
- **Shape:** B1–B3 form a jump two (one gap at I7). Score the gap and both ends.
- **Data:** missing from the article (name and point taken from standard renju naming).
- **AI as Black:** after B3, run normal search for B5. **AI as White:** search W4 normally.
- **Verify:** generate W4/B5 candidates offline with the solver, review them, then add them to the book.

## 12. Indirect openings (W2 = I9)


### I01 Changxing (Long Star) 长星

- **Key:** B1 H8, W2 I9, B3 J10 (offset +2,+2). **Levels:** Hard.
- **Article-reported evaluation (Renju, unverified):** mostly equal, slightly better for White. Treat as contested; no forced line is assumed and AI White may favour a counter-attack.
- **Shape:** B1–B3 are collinear but W2 sits between them, so that line is dead. Do not score it.
- **Symmetry:** the 3-stone position mirrors onto itself. Store one side and match mirrored W4 moves (H10↔J8, H9↔I8, I7↔G9, H11↔K8).

Source: article, unverified.

| W4 | B5 Win | B5 Favoured | B5 Balanced | Avoid / unrated |
|---|---|---|---|---|
| H10 | – | – | J8 | G9 (unfav.), G11 (unfav.), I7 (losing), I8 (losing), K7 (losing) |
| H9 | – | – | G9, I8, I10, I11, J8, J9 | – |
| I7 | – | – | H10, I8, I10, K9 | – |
| H11 | – | – | I8, I11, J8, J9 | – |

- **AI as Black:** on a listed W4, try Win, then Favoured, then Balanced moves; each must pass the safety check. Unlisted W4 → search.
- **AI as White:** probe W4 in the order H10 → H9 → I7 → H11; H10, H9, I7, H11 list no Black win.
- **Verify:** no claimed wins; compare candidates by self-play.

### I02 Xiayue (Gorge Moon) 峡月

- **Key:** B1 H8, W2 I9, B3 J9 (offset +2,+1). **Levels:** Hard.
- **Article-reported evaluation (Renju, unverified):** sure Black win. Do not use as book priority until proven for the active rule profile. If encountered, search deeply on Hard.
- **Shape:** B1 and B3 share no line. Build through shared intersections; no immediate two.

Source: article, unverified.

| W4 | B5 Win | B5 Favoured | B5 Balanced | Avoid / unrated |
|---|---|---|---|---|
| I8 | I7 | H10, J8 | – | – |
| J8 | H10 | H7, K7 | I7, I8 | – |
| K8 | H7, H10, I7 | – | – | – |
| H7 | I10, J8, J10 | – | I7 | – |

- **AI as Black:** on a listed W4, try Win, then Favoured, then Balanced moves; each must pass the safety check. Unlisted W4 → search.
- **AI as White:** probe W4 in the order I8 → J8 → K8 → H7; every listed W4 claims a Black win, so also search unlisted W4 moves.
- **Verify:** replay each of the 8 claimed-win B5 moves with the solver.

### I03 Hengxing (Fixed Star) 恒星

- **Key:** B1 H8, W2 I9, B3 J8 (offset +2,+0). **Levels:** Hard.
- **Article-reported evaluation (Renju, unverified):** sure Black win. Do not use as book priority until proven for the active rule profile. If encountered, search deeply on Hard.
- **Shape:** B1–B3 form a jump two (one gap at I8). Score the gap and both ends.

Source: article, unverified.

| W4 | B5 Win | B5 Favoured | B5 Balanced | Avoid / unrated |
|---|---|---|---|---|
| I8 | I7 | H9, I10 | – | – |
| H7 | I7 | I10, J9 | – | I8 (unrated) |
| I7 | I8 | H7, I10 | – | – |
| H6 | I8, J9 | – | – | – |

- **AI as Black:** on a listed W4, try Win, then Favoured, then Balanced moves; each must pass the safety check. Unlisted W4 → search.
- **AI as White:** probe W4 in the order I8 → H7 → I7 → H6; every listed W4 claims a Black win, so also search unlisted W4 moves.
- **Verify:** replay each of the 5 claimed-win B5 moves with the solver.

### I04 Shuiyue (Water Moon) 水月

- **Key:** B1 H8, W2 I9, B3 J7 (offset +2,-1). **Levels:** Hard.
- **Article-reported evaluation (Renju, unverified):** sure Black win. Do not use as book priority until proven for the active rule profile. If encountered, search deeply on Hard.
- **Shape:** B1 and B3 share no line. Build through shared intersections; no immediate two.

Source: article, unverified.

| W4 | B5 Win | B5 Favoured | B5 Balanced | Avoid / unrated |
|---|---|---|---|---|
| I5 | G8, I6 | G9, I10 | – | – |
| J8 | I7, K7 | H10 | – | – |
| H7 | I6, J6 | I8 | – | – |
| I7 | H6, I6 | – | I8 | – |

- **AI as Black:** on a listed W4, try Win, then Favoured, then Balanced moves; each must pass the safety check. Unlisted W4 → search.
- **AI as White:** probe W4 in the order I7 → J8 → H7 → I5; every listed W4 claims a Black win, so also search unlisted W4 moves.
- **Verify:** replay each of the 8 claimed-win B5 moves with the solver.

### I05 Liuxing (Meteor) 流星

- **Key:** B1 H8, W2 I9, B3 J6 (offset +2,-2). **Levels:** Hard.
- **Article-reported evaluation (Renju, unverified):** slightly better for White. Treat as contested; no forced line is assumed and AI White may favour a counter-attack.
- **Shape:** B1–B3 form a jump two (one gap at I7). Score the gap and both ends.

Source: article, unverified.

| W4 | B5 Win | B5 Favoured | B5 Balanced | Avoid / unrated |
|---|---|---|---|---|
| G9 | – | – | J9 | J8 (unfav.), H6 (losing), H9 (losing) |
| I7 | – | – | H6, I6, I8, K7 | – |
| G8 | – | J7 | H9, J8 | I7 (unfav.) |
| H9 | I7, J9 | – | – | J8 (unfav.) |

- **AI as Black:** on a listed W4, try Win, then Favoured, then Balanced moves; each must pass the safety check. Unlisted W4 → search.
- **AI as White:** probe W4 in the order G9 → I7 → G8 → H9; G9, I7, G8 list no Black win.
- **Verify:** replay each of the 2 claimed-win B5 moves with the solver.

### I06 Yunyue (Cloud Moon) 云月

- **Key:** B1 H8, W2 I9, B3 I8 (offset +1,+0). **Levels:** Hard.
- **Article-reported evaluation (Renju, unverified):** sure Black win. Do not use as book priority until proven for the active rule profile. If encountered, search deeply on Hard.
- **Shape:** B1–B3 form a connected two. Check both extensions for open-three potential.

Source: article, unverified.

| W4 | B5 Win | B5 Favoured | B5 Balanced | Avoid / unrated |
|---|---|---|---|---|
| J8 | H10 | G9, K7 | J9 | – |
| H7 | G10 | G9 | – | – |
| G8 | H7 | G10, J9 | H9, J7 | – |
| H9 | G8, J8 | – | G7 | H7 (losing) |

- **AI as Black:** on a listed W4, try Win, then Favoured, then Balanced moves; each must pass the safety check. Unlisted W4 → search.
- **AI as White:** probe W4 in the order H7 → J8 → G8 → H9; every listed W4 claims a Black win, so also search unlisted W4 moves.
- **Verify:** replay each of the 5 claimed-win B5 moves with the solver.

### I07 Puyue (Shore Moon) 浦月

- **Key:** B1 H8, W2 I9, B3 I7 (offset +1,-1). **Levels:** Normal, Hard.
- **Article-reported evaluation (Renju, unverified):** sure Black win. Do not use as book priority until proven for the active rule profile. If encountered, search deeply on Hard.
- **Shape:** B1–B3 form a connected two. Check both extensions for open-three potential.

Source: article, unverified.

| W4 | B5 Win | B5 Favoured | B5 Balanced | Avoid / unrated |
|---|---|---|---|---|
| G9 | J7, J8 | J9 | H7, H9 | J6 (unfav.) |
| H7 | G9, J6, J8 | – | – | – |
| H6 | G9, I6, J6, J7 | – | – | – |
| J6 | G8, G9, H9, H10 | – | – | – |

- **AI as Black:** on a listed W4, try Win, then Favoured, then Balanced moves; each must pass the safety check. Unlisted W4 → search.
- **AI as White:** probe W4 in the order G9 → H7 → H6 → J6; every listed W4 claims a Black win, so also search unlisted W4 moves.
- **Verify:** replay each of the 13 claimed-win B5 moves with the solver.

### I08 Lanyue (Mist Moon) 岚月

- **Key:** B1 H8, W2 I9, B3 I6 (offset +1,-2). **Levels:** Hard.
- **Article-reported evaluation (Renju, unverified):** sure Black win. Do not use as book priority until proven for the active rule profile. If encountered, search deeply on Hard.
- **Shape:** B1 and B3 share no line. Build through shared intersections; no immediate two.

Source: article, unverified.

| W4 | B5 Win | B5 Favoured | B5 Balanced | Avoid / unrated |
|---|---|---|---|---|
| I10 | H7 | G9 | H6 | I8 (unfav.) |
| J8 | H7 | H10, K7 | – | – |
| H9 | G9 | J9 | – | – |
| G9 | J7 | J9, K8 | – | – |

- **AI as Black:** on a listed W4, try Win, then Favoured, then Balanced moves; each must pass the safety check. Unlisted W4 → search.
- **AI as White:** probe W4 in the order I10 → H9 → J8 → G9; every listed W4 claims a Black win, so also search unlisted W4 moves.
- **Verify:** replay each of the 4 claimed-win B5 moves with the solver.

### I09 Yinyue (Silver Moon) 银月

- **Key:** B1 H8, W2 I9, B3 H7 (offset +0,-1). **Levels:** Hard.
- **Article-reported evaluation (Renju, unverified):** Black advantage. Do not use as book priority until verified; AI White searches for counter-threats.
- **Shape:** B1–B3 form a connected two. Check both extensions for open-three potential.

Source: article, unverified.

| W4 | B5 Win | B5 Favoured | B5 Balanced | Avoid / unrated |
|---|---|---|---|---|
| H9 | G9 | – | I7, J9 | I8 (losing) |
| H6 | G8, I8 | – | – | – |
| G8 | H6, I8 | – | – | – |
| G9 | H9, I8 | – | – | – |

- **AI as Black:** on a listed W4, try Win, then Favoured, then Balanced moves; each must pass the safety check. Unlisted W4 → search.
- **AI as White:** probe W4 in the order H9 → H6 → G8 → G9; every listed W4 claims a Black win, so also search unlisted W4 moves.
- **Verify:** replay each of the 7 claimed-win B5 moves with the solver.

### I10 Mingxing (Bright Star) 明星

- **Key:** B1 H8, W2 I9, B3 H6 (offset +0,-2). **Levels:** Hard.
- **Article-reported evaluation (Renju, unverified):** sure Black win. Do not use as book priority until proven for the active rule profile. If encountered, search deeply on Hard.
- **Shape:** B1–B3 form a jump two (one gap at H7). Score the gap and both ends.

Source: article, unverified.

| W4 | B5 Win | B5 Favoured | B5 Balanced | Avoid / unrated |
|---|---|---|---|---|
| H9 | G9 | – | I7, J6, J8, J9 | – |
| G9 | J9 | J8 | – | H7 (losing) |
| H7 | F8, G7, I7 | – | – | – |
| I10 | I7, J8 | – | – | H7 (losing), H9 (losing) |

- **AI as Black:** on a listed W4, try Win, then Favoured, then Balanced moves; each must pass the safety check. Unlisted W4 → search.
- **AI as White:** probe W4 in the order H9 → G9 → I10 → H7; every listed W4 claims a Black win, so also search unlisted W4 moves.
- **Verify:** replay each of the 7 claimed-win B5 moves with the solver.

### I11 Xieyue (Slant Moon) 斜月

- **Key:** B1 H8, W2 I9, B3 G7 (offset -1,-1). **Levels:** Hard.
- **Article-reported evaluation (Renju, unverified):** slightly better for Black. Do not use as book priority until verified; AI White searches for counter-threats.
- **Shape:** B1–B3 form a connected two. Check both extensions for open-three potential.
- **Symmetry:** the 3-stone position mirrors onto itself. Store one side and match mirrored W4 moves (H9↔I8, I10↔J9, G9↔I7, G8↔H7).

Source: article, unverified.

| W4 | B5 Win | B5 Favoured | B5 Balanced | Avoid / unrated |
|---|---|---|---|---|
| H9 | – | J9 | G9, I8 | G10 (unfav.), I10 (unfav.), I7 (losing) |
| I10 | I7 | F8 | – | F7 (losing), I8 (losing), G9 (unrated) |
| G9 | F7, F8 | F10 | – | F6 (unfav.), H9 (unrated) |
| G8 | F6, F7, H6 | – | I7 | – |

- **AI as Black:** on a listed W4, try Win, then Favoured, then Balanced moves; each must pass the safety check. Unlisted W4 → search.
- **AI as White:** probe W4 in the order H9 → I10 → G9 → G8; H9 list no Black win.
- **Verify:** replay each of the 6 claimed-win B5 moves with the solver.

### I12 Mingyue (Famous Moon) 名月

- **Key:** B1 H8, W2 I9, B3 G6 (offset -1,-2). **Levels:** Hard.
- **Article-reported evaluation (Renju, unverified):** Black advantage. Do not use as book priority until verified; AI White searches for counter-threats.
- **Shape:** B1 and B3 share no line. Build through shared intersections; no immediate two.

Source: article, unverified.

| W4 | B5 Win | B5 Favoured | B5 Balanced | Avoid / unrated |
|---|---|---|---|---|
| H9 | G9 | J9 | I8 | – |
| I10 | G9, E8 | I8 | – | – |
| I8 | H6 | I6 | – | – |
| J7 | H6, H9 | – | – | – |

- **AI as Black:** on a listed W4, try Win, then Favoured, then Balanced moves; each must pass the safety check. Unlisted W4 → search.
- **AI as White:** probe W4 in the order H9 → I8 → J7 → I10; every listed W4 claims a Black win, so also search unlisted W4 moves.
- **Verify:** replay each of the 6 claimed-win B5 moves with the solver.

### I13 Huixing (Comet) 彗星

- **Key:** B1 H8, W2 I9, B3 F6 (offset -2,-2). **Levels:** Hard.
- **Article-reported evaluation (Renju, unverified):** sure White win. AI Black must not avoid this B3 based on this claim until it is verified. If the player picks it, AI White searches VCF/VCT from move 4.
- **Shape:** B1–B3 form a jump two (one gap at G7). Score the gap and both ends.
- **Symmetry:** the 3-stone position mirrors onto itself. Store one side and match mirrored W4 moves (none needed).
- **Data:** missing from the article (name and point taken from standard renju naming).
- **AI as Black:** after B3, run normal search for B5. **AI as White:** search W4 normally.
- **Verify:** generate W4/B5 candidates offline with the solver, review them, then add them to the book.

## 13. Sources
- RIF, The International Rules of Renju: https://renju.se/rif/rifrules.htm
- Renju opening pattern (evaluations; the page is flagged as needing more citations): https://en.wikipedia.org/wiki/Renju_opening_pattern
- Soosõrv opening rule: https://en.wikipedia.org/wiki/Soos%C3%B5rv_opening_rule
- Gomoku and Swap2: https://en.wikipedia.org/wiki/Gomoku
- Allis et al., Go-Moku solved (summary): https://ics.uci.edu/~eppstein/cgt/gomoku.html
- Opening moves: https://zhuanlan.zhihu.com/p/551562016 (text supplied by you)
