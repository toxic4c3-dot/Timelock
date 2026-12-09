# Confluence Scalper 1M: design, validation and audit

Files:
* `ConfluenceScalper1M.pine` is the **indicator**: live signals, chart drawings, dashboard and alerts.
* `ConfluenceScalper1M_Backtest.pine` is the **strategy**: the same engine, with real orders for the Strategy Tester and an in-sample vs out-of-sample table.

Both use Pine Script v6. They have **not been compiled or run by the author** because no TradingView compiler was available in the build environment. The first compile happens on your side. If there is an error, send the line and the message.

---

## Phase 1–2: Architecture and why each part is there

A signal needs **one trigger + enough confluence + every hard gate passed**.

### Triggers (at least one is required; each is used only once per structure)
| Trigger | Weight | Why it may have an edge |
|---|---|---|
| Liquidity sweep: a wick through an unbroken swing that closes back inside | 15 | Stops are clustered at swings. A failed break traps breakout traders, who then fuel the reversal. |
| FVG retest: price returns into a fresh imbalance and rejects it | 12 | The imbalance marks aggressive one-sided flow. The first retest is often defended. |
| BOS / CHoCH: a close beyond the last confirmed swing | 10 | This is a structural trend continuation or a reversal confirmation. |
| EMA pullback: a touch of the 21 EMA that closes back with the trend | 8 | This is a simple continuation entry. It has the lowest weight and is the most frequent. |

When several triggers fire together, each extra one adds +3 (the total is capped at 15).

### Context score (normalised to 0–100)
| Factor | Points | Note |
|---|---|---|
| HTF trend (5m **and** 15m close vs 50 EMA) | 20 | This is the strongest filter for 1m noise |
| EMA 21/55 alignment and price on the correct side | 15 | |
| VWAP side | 10 | Intraday institutional bias. Skipped automatically if there is no volume |
| Structure direction (+5 if a BOS happened in the last 10 candles) | 15 | |
| Trigger | 15 | from the table above |
| RSI > 50 and rising (or < 50 and falling) | 5 | |
| MACD histogram rising or falling | 5 | Kept small on purpose because it is redundant with RSI and the EMAs |
| Volume spike (tick volume) | 10 | Skipped if the symbol has no volume |
| Candle quality (strong close or engulfing) | 5 | |

### Hard gates (score cannot override them)
* ATR divided by its 100-candle average must be between 0.6 and 2.5. This blocks dead markets and news spikes.
* Session: 07:00–20:00 UTC by default.
* The stop must not be wider than 2.5 × ATR. If the structure is too far away, the setup is skipped and the stop is never squeezed.
* **Room to target:** an unbroken opposing swing must not be closer than `minRR` (1.5R). This drops trades that run straight into resistance.
* RSI ceiling and floor: no buys above 75 and no sells below 25.
* Only one trade at a time, so BUY and SELL can never be active together. Reversal is optional and off by default.
* Cooldown: **1 candle** after an exit by default. A new setup can appear 2 candles after the previous trade ends.

### Stops and targets
* SL is placed at the lowest low (or highest high) of the last 5 candles plus 0.2 × ATR, with a minimum of 0.5 × ATR.
* TPs are R multiples of that **structural** risk: 1R, 1.5R, 2.5R and 4R. They are dynamic because R comes from structure and volatility, not from a fixed number of pips.
* Exits are split 40 / 30 / 20 / 10 %. After TP1 the stop moves to breakeven. After TP2 it trails to the previous TP.
* There is a time exit after 45 candles.

### TP probability engine (nothing is invented)
* **Model confidence** is the confluence score. It is *not* a probability.
* **Historical hit rate** is the TP hit rate across all trades that already **closed** earlier on the chart.
* **Estimated probability** is the hit rate of trades in the same score bucket (60–69 / 70–79 / 80+), shrunk toward the overall rate: `(bucket hits + k·overall) / (bucket n + k)`.
* It is shown only after at least 20 closed trades. Before that it reads "n/a".
* Only past closed trades are used, so there is no look-ahead.

---

## Phase 4: Backtest strategy
* Orders fill at the **next candle's open** (`process_orders_on_close = false`). They are 4 partial exits with the same TP and SL prices as the indicator. Stops are re-sent after each TP.
* Costs: commission is **0.15 per unit per side**, about 0.30 round trip, which matches an XAUUSD spread plus slippage. For another symbol, change it under *Properties*. The dashboard R engine deducts `Round-trip cost`.
* Sizing: 1 % of equity is risked per trade.
* **In-sample vs out-of-sample:** the last N days (4 by default) are out-of-sample. The dashboard shows both columns: win rate, profit factor, average win and loss, expectancy, net R, max drawdown, max losing streak, average duration, TP1–TP4 hit rates, and results by regime (Trend / Range / Mixed by ADX).
* The Strategy Tester's own report shows PF, drawdown, the trade list and the equity curve with real fills.

**Correct procedure:**
1. Tune the settings while looking only at the **In-sample** column.
2. Look at the OOS column **once**.
3. If OOS profit factor < 1.1 or expectancy ≤ 0 after costs, the edge is not confirmed. Do not trade it live.

---

## Phase 5: Devil's Advocate audit

1. **Why should it have an edge?** Sweeps and FVG retests have a plausible basis in order flow (trapped traders, imbalance). EMA pullbacks have the weakest rationale, so they carry the lowest weight. The edge is **unproven** until the OOS column shows it.
2. **Redundant indicators.** RSI, MACD and the EMAs all measure momentum and trend, and they are correlated. MACD is therefore only 5 points and can be switched off. Bollinger and Stochastic were left out on purpose as more of the same.
3. **Sideways markets.** BOS signals whipsaw in ranges, and EMA-PB fires often there. The mitigations are the HTF filter, the ATR gate, the room-to-target gate and the regime breakdown in the table. If "Range" net R is negative, raise the min score or add an ADX gate.
4. **False signals.** The EMA-PB trigger produces most of the volume. If the trade count is high but expectancy is low, the main lever is to turn frequency to *Conservative*.
5. **Misleading win rate.** The TP1 hit rate will look high because TP1 is 1R and the stop moves to breakeven afterwards. Win rate alone is meaningless here. Judge by **profit factor and expectancy after costs**.
6. **Repainting.** Signals use `barstate.isconfirmed`. HTF data comes from the previous closed HTF candle (`[1]` with `lookahead_on`, the documented non-repainting pattern). Pivots are used only after confirmation. TP and SL marks are set when the high or low touches the level, so they can appear mid-candle in real time but never disappear afterwards.
7. **Unrealistic fills.** If one candle touches both SL and TP, **SL is assumed first** (pessimistic). The indicator's stats enter at the signal close, while the strategy uses the next open, so small differences are expected. On 1m gold, spread is often **10–15 % of R**, which is why costs are always deducted.
8. **High volatility.** ATR above 2.5× its average blocks new trades (news). An open trade is not protected from gaps or slippage beyond its stop.
9. **Different conditions.** Check the regime rows and run the strategy over several separate weeks. One good OOS window is not proof.
10. **Biggest weaknesses:**
    * 1m data history on TradingView is short (days to weeks, depending on plan), so samples are small and noisy.
    * Tick volume is not real volume.
    * The probability buckets need many trades before they mean anything.
    * The parameters are reasonable defaults, **not optimised on real data**.
    * Session times are in UTC and may need to match your broker.

## Phase 6: Bugs found during review and fixed
* VWAP factor: on symbols without volume, VWAP is `na` and would have silently cost every signal 10 points. It is now skipped.
* Method parameters shadowed the global trade variable. They were renamed.
* The stop alert fired only for an initial SL. It now fires for every stop, and the message says whether it was a protected stop.
* The dashboard re-merged cells on every tick. Merging now happens once.

## What was not possible here
* **No real-data backtest has been run.** An automatic download of XAUUSD history was attempted. The data host rate-limited the request, and retrying was not permitted in this environment. Every performance number must come from your Strategy Tester run.
* Pine cannot run walk-forward optimisation automatically. The IS/OOS split and the date range inputs are the manual equivalent.
* "Probabilities" are frequencies of past outcomes on your chart, not predictions.

## Settings quick guide
| Want | Change |
|---|---|
| More signals | Frequency → Aggressive, or turn the session filter off |
| Fewer but cleaner signals | Frequency → Conservative, Min score 70 |
| Signal again quickly after a trade | Cooldown 0–1 (default 1) |
| Bigger targets | TP R multiples, and move exit % toward TP3/TP4 |
| Other symbol | Round-trip cost input and strategy commission |

## Alerts
In the indicator, choose **one** of these:
* individual conditions (BUY, SELL, TP1, TP2, TP3, TP4, Stop hit), or
* **"Any alert() function call"**, which sends detailed messages with entry, SL and TPs.

Do not create both, or you will get duplicate notifications. Use the frequency "Once per bar".
