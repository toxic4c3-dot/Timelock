# GoldAutoBot – Exness Gold (XAUUSD) Auto Trading Bot (MT5)

Ye ek **MetaTrader 5 Expert Advisor (EA)** hai. Gold chart pe lagao, aur ye khud:

1. **Strategy ke hisab se trade lagata hai** (EMA 50/200 trend + RSI pullback, M15)
2. **Lot size balance ke hisab se** nikalta hai (default: SL hit hone par max 1% balance ka loss)
3. **Profit target aate hi trade band** kar deta hai (default: balance ka 0.5%, kam se kam $1)
4. Phir **agli trade ke signal ka wait** karta hai – ek time pe sirf 1 trade

## Strategy (simple language)
| Step | Rule |
|---|---|
| Trend | EMA50 > EMA200 aur EMA50 upar ja raha ho → sirf BUY. Ulta ho → sirf SELL |
| Entry | Uptrend me RSI 45 ke neeche gaya (pullback) aur wapas 45 ke upar close hua → **BUY**. Downtrend me RSI 55 ke upar gaya aur wapas neeche → **SELL** |
| Stop Loss | ATR × 1.5 (market volatility ke hisab se) |
| Take Profit | ATR × 2 (safety TP) – lekin usse pehle hi **profit target** aate hi bot close kar deta hai |
| Break-even | Price 0.8 × ATR favour me chala gaya to SL entry pe shift – trade loss me nahi jayega |

## Safety
* **Daily loss limit 3%** – din me 3% equity loss ho gaya to bot trades close karke aaj ke liye ruk jata hai
* Spread $0.60 se zyada ho to trade nahi (news time)
* Server time 02:00–21:00 ke beech hi nayi trade
* Ek din me max 15 trades
* Balance itna kam ho ki 0.01 lot bhi 3% se zyada risk ho → trade skip (log me message aayega)

## Install kaise karein (important)
> ⚠️ **Exness mobile app / MT5 mobile app pe EA (bot) nahi chalta.** Bot chalane ke liye **MT5 desktop (Windows PC/laptop) ya VPS** chahiye. Exness eligible accounts ko free VPS bhi deta hai (Personal Area → VPS). Mobile app se aap sirf trades dekh sakte ho.

1. Exness Personal Area se **MT5** download karke apne Exness account se login karein.
2. MT5 me: **File → Open Data Folder → MQL5 → Experts** – yahan `GoldAutoBot.mq5` copy karein.
3. MT5 me **Navigator** (Ctrl+N) → Expert Advisors → right click → **Refresh**.
   (Ya file ko MetaEditor (F4) me khol ke **Compile** (F7) dabayein.)
4. **XAUUSD** (Exness me `XAUUSDm` bhi ho sakta hai) ka chart kholo, koi bhi timeframe.
5. `GoldAutoBot` ko chart pe drag karein → **Common** tab me *Allow Algo Trading* ✔ → Inputs me settings → OK.
6. Upar toolbar me **Algo Trading** button **ON (green)** karein.
7. Chart ke top-left pe panel dikhega: balance, profit target, status ("Signal ka wait..." etc).

PC/VPS on aur MT5 khula rehna chahiye, tabhi bot trade karega.

## Settings (Inputs)
| Input | Default | Matlab |
|---|---|---|
| RiskPercent | 1.0 | SL hit hone par balance ka kitna % loss |
| ProfitTargetPercent | 0.5 | Profit itna % ho gaya → close |
| MinProfitMoney | 1.0 | Isse kam profit pe close nahi (spread cover ho) |
| SL_ATR_Mult / TP_ATR_Mult | 1.5 / 2.0 | SL/TP distance ATR ke multiple me |
| SignalTF | M15 | Signal timeframe (chart ka TF matter nahi karta) |
| MaxSpreadPrice | 0.60 | Max spread $ me |
| DailyLossLimitPct | 3.0 | Daily stop |
| MagicNumber | 777001 | Bot apni trades isi number se pehchanta hai – manual trades ko touch nahi karta |

**Chhota balance (<$200)?** Gold me 0.01 lot ka bhi risk zyada hota hai. Exness **Cent account** use karein ya `RiskPercent` / `MaxRiskPctForMinLot` dhyan se set karein.

## Pehle TEST karein – real paisa baad me
1. MT5 → **View → Strategy Tester** (Ctrl+R) → Expert: GoldAutoBot, Symbol: XAUUSD, Model: *Every tick based on real ticks*, 6–12 mahine ka data → Start. Result dekh kar settings adjust karein.
2. Phir kam se kam **2–4 hafte Exness Demo account** pe chalayein.
3. Sab theek lage tabhi chhote real balance se shuru karein.

## ⚠️ Risk Warning
Koi bhi bot ya strategy **profit ki guarantee nahi deti**. Gold bahut volatile hai; news (NFP, CPI, FOMC) pe tez move aur spread widen hote hain. "Profit pe jaldi close" karne se jeet zyada baar hoti hai, lekin jab SL hit hota hai to ek loss kai chhote profits kha sakta hai. Utna hi paisa lagayein jitna khone ki capacity ho.
