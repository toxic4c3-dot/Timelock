# Scalp Signals TP1–TP5 (TradingView indicator)

1 minute chart ke liye scalping indicator. Har signal pe chart pe dikhata hai:

* **BUY / SELL** label + entry price
* **Red box** = loss zone (Entry → Stop Loss)
* **Green box** = profit zone (Entry → TP5)
* **TP1 … TP5** lines = 1:1, 1:2, 1:3, 1:4, 1:5 (settings me badal sakte ho)
* TP hit hone par **"TP2 ✓"** marker, SL hit par result label (jaise `SL hit -1R`, `SL after TP2 +1R`, `TP5 FULL +5R`)
* Top-right **Stats table**: total trades, win rate, har TP kitni baar hit hua, Total R

## Strategy
| | Rule |
|---|---|
| Trend | Price 50 EMA ke upar → sirf BUY, neeche → sirf SELL |
| Signal 1 | 9 EMA ne 21 EMA ko cross kiya (trend ki direction me) |
| Signal 2 (pullback) | Trend me price 9 EMA tak wapas aaya, phir strong candle trend ki direction me close hui |
| Filters | RSI (BUY 50–75, SELL 25–50), dead market (low ATR) me signal nahi |
| Stop loss | Pichhli 5 candles ka low/high (swing) – ATR se min/max limit |
| After TP | Trail: TP1 ke baad SL entry pe, TP2 ke baad SL TP1 pe, ... |

Signal **candle close hone par** aata hai, isliye repaint nahi karta.

## Win rate badhane wale filters (Settings → "Accuracy filters")
| Filter | Kya karta hai |
|---|---|
| Higher timeframe trend | 5m chart ka trend (50 EMA) bhi same direction me ho tabhi signal |
| Session | Sirf London + New York time (07:00–20:00 UTC) – Asia ka slow/choppy market skip |
| ADX | Trend kamzor ho (ADX < 20) to signal nahi – sideways market me SL zyada hote hain |
| Spike / late entry | Badi spike candle ya EMA se bahut door price ho to entry nahi |
| Momentum confirm | BUY tabhi jab candle pichhli candle ke high ke upar close ho (SELL me low ke neeche) |
| SL ke baad ruko | SL hit hone ke baad 5 candles koi signal nahi (choppy market se bachav) |

**Partial close (TP1 pe profit book):** TP1 hit hote hi 50% position band (setting se % badlo).
Pehle jo trades TP1 ke baad breakeven pe band hoti thi (table me "BE"), wo ab chhote profit me band hoti hain –
isse win rate seedha badhta hai. Ye tabhi sach hoga jab aap real trade me bhi TP1 pe utna lot close karo.

**Mode** setting:
* **High Accuracy** (default) – saare filters ON. Kam signals, behtar quality
* **Balanced** – HTF trend + session + ADX
* **More Signals** – koi extra filter nahi (pehle jaisa)
* **Custom** – har filter ka switch khud chuno

Teeno modes ko ek-ek karke chart pe lagao aur stats table me **Win rate** aur **Total R** compare karo –
jo mode aapke chart pe sabse achha ho wahi rakho.

## TradingView me kaise lagayein
1. TradingView kholo → koi bhi chart (jaise `XAUUSD` ya `OANDA:XAUUSD`) → timeframe **1m**.
2. Neeche **Pine Editor** tab kholo.
3. Wahan jo code hai sab delete karo aur `ScalpSignalsTP.pine` ka poora code paste karo.
4. **Save** karo → **Add to chart**.
5. Settings (⚙) se TP ratios, SL type, filters badal sakte ho.

Mobile app pe Pine Editor nahi hota – ek baar PC/laptop browser se add karo, phir mobile app me bhi indicator dikhega (Indicators → My scripts).

## Alerts (phone pe notification)
Chart pe **Alert (⏰)** → Condition: **ScalpTP** → **Any alert() function call** → Create.
Isse BUY/SELL (Entry, SL, TP1–TP5 ke saath), har TP hit aur SL hit ka alert aayega.

## Zyada / kam signals
* Zyada signals: `Sirf trend ki direction me signal` OFF, ya `RSI filter` OFF
* Kam lekin behtar signals: `Pullback signals` OFF

## ⚠️ Zaroori
Koi indicator 100% accurate nahi hota. Stats table chart ki history pe asli result dikhata hai –
trade lene se pehle win rate aur Total R dekho, aur pehle demo pe try karo. 1m chart pe spread aur
news (NFP, CPI, FOMC) ka asar bahut hota hai.
