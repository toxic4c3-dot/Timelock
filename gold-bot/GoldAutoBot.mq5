//+------------------------------------------------------------------+
//|                                                 GoldAutoBot.mq5  |
//|  XAUUSD (Gold) auto-trading Expert Advisor for MetaTrader 5      |
//|                                                                  |
//|  Strategy : Trend (EMA 50/200) + RSI pullback entry              |
//|  Exit     : closes the trade as soon as profit target is hit,    |
//|             then waits for the next signal                       |
//|  Lots     : calculated from account balance (risk % per trade)   |
//+------------------------------------------------------------------+
#property copyright "GoldAutoBot"
#property version   "1.00"
#property description "Gold auto bot: EMA trend + RSI pullback, auto profit close, balance-based lots"

#include <Trade/Trade.mqh>

//--------------------------- INPUTS --------------------------------
input group "=== Risk / Lot size (balance ke hisab se) ==="
input double RiskPercent          = 1.0;    // Risk per trade (% of balance) if SL hits
input bool   AllowMinLotFallback  = true;   // Balance chhota ho to min lot use karein?
input double MaxRiskPctForMinLot  = 3.0;    // ...lekin sirf tab jab min lot ka risk is % se kam ho
input double MaxLotCap            = 5.0;    // Kabhi bhi is se bada lot nahi

input group "=== Profit close / SL ==="
input double ProfitTargetPercent  = 0.5;    // Profit >= balance ka itna % -> trade close
input double MinProfitMoney       = 1.0;    // Kam se kam itna profit ($) ho tab close
input double SL_ATR_Mult          = 1.5;    // Stop loss = ATR x this
input double TP_ATR_Mult          = 2.0;    // Hard take profit (safety) = ATR x this
input bool   UseBreakEven         = true;   // Profit me aane par SL entry pe le jao
input double BE_Trigger_ATR       = 0.8;    // Kitna (ATR x) move hone par break-even

input group "=== Strategy ==="
input ENUM_TIMEFRAMES SignalTF    = PERIOD_M15; // Signal timeframe
input int    FastEMA              = 50;
input int    SlowEMA              = 200;
input int    RSIPeriod            = 14;
input double RSIBuyLevel          = 45;     // Uptrend me RSI is level ke upar cross kare -> BUY
input double RSISellLevel         = 55;     // Downtrend me RSI is level ke neeche cross kare -> SELL
input int    ATRPeriod            = 14;

input group "=== Safety filters ==="
input double MaxSpreadPrice       = 0.60;   // Max spread in $ (e.g. 0.60 = 60 cents)
input int    StartHour            = 2;      // Trading start (server time hour)
input int    EndHour              = 21;     // Trading end   (server time hour)
input int    CooldownBars         = 1;      // Trade close ke baad itne bars ruko
input double DailyLossLimitPct    = 3.0;    // Din me itna % loss -> aaj trading band
input int    MaxTradesPerDay      = 15;

input group "=== Misc ==="
input long   MagicNumber          = 777001;
input bool   ShowPanel            = true;

//--------------------------- GLOBALS -------------------------------
CTrade   trade;
int      hFast = INVALID_HANDLE, hSlow = INVALID_HANDLE;
int      hRSI  = INVALID_HANDLE, hATR  = INVALID_HANDLE;
datetime lastBarTime     = 0;
datetime lastCloseTime   = 0;
double   dayStartBalance = 0;
int      currentDay      = -1;
bool     dayBlocked      = false;
int      tradesToday     = 0;
double   closedProfitToday = 0;
string   lastStatus      = "Starting...";

//+------------------------------------------------------------------+
int OnInit()
{
   hFast = iMA(_Symbol, SignalTF, FastEMA, 0, MODE_EMA, PRICE_CLOSE);
   hSlow = iMA(_Symbol, SignalTF, SlowEMA, 0, MODE_EMA, PRICE_CLOSE);
   hRSI  = iRSI(_Symbol, SignalTF, RSIPeriod, PRICE_CLOSE);
   hATR  = iATR(_Symbol, SignalTF, ATRPeriod);
   if(hFast == INVALID_HANDLE || hSlow == INVALID_HANDLE ||
      hRSI  == INVALID_HANDLE || hATR  == INVALID_HANDLE)
   {
      Print("GoldAutoBot: indicator create failed");
      return INIT_FAILED;
   }

   trade.SetExpertMagicNumber(MagicNumber);
   trade.SetDeviationInPoints(100);
   trade.SetTypeFillingBySymbol(_Symbol);

   if(StringFind(_Symbol, "XAU") < 0 && StringFind(_Symbol, "GOLD") < 0)
      Print("GoldAutoBot WARNING: ye bot Gold (XAUUSD) ke liye bana hai. Current symbol: ", _Symbol);

   if(!TerminalInfoInteger(TERMINAL_TRADE_ALLOWED))
      Print("GoldAutoBot: 'Algo Trading' button ON karein, warna trade nahi lagegi.");

   ResetDayIfNeeded(true);
   return INIT_SUCCEEDED;
}

//+------------------------------------------------------------------+
void OnDeinit(const int reason)
{
   IndicatorRelease(hFast);
   IndicatorRelease(hSlow);
   IndicatorRelease(hRSI);
   IndicatorRelease(hATR);
   Comment("");
}

//+------------------------------------------------------------------+
void OnTick()
{
   ResetDayIfNeeded(false);

   double atr = GetATR();
   ManageOpenPositions(atr);
   CheckDailyLoss();

   // Naye bar pe hi entry dekhenge (candle close confirm hone ke baad)
   datetime barTime = iTime(_Symbol, SignalTF, 0);
   if(barTime != 0 && barTime != lastBarTime)
   {
      lastBarTime = barTime;
      TryEntry();
   }

   if(ShowPanel) DrawPanel(atr);
}

//+------------------------------------------------------------------+
//| Track closed trades (for cooldown + daily stats)                 |
//+------------------------------------------------------------------+
void OnTradeTransaction(const MqlTradeTransaction &trans,
                        const MqlTradeRequest &request,
                        const MqlTradeResult &result)
{
   if(trans.type != TRADE_TRANSACTION_DEAL_ADD) return;
   if(!HistoryDealSelect(trans.deal)) return;
   if(HistoryDealGetInteger(trans.deal, DEAL_MAGIC) != MagicNumber) return;
   if(HistoryDealGetString(trans.deal, DEAL_SYMBOL) != _Symbol) return;

   long entry = HistoryDealGetInteger(trans.deal, DEAL_ENTRY);
   if(entry == DEAL_ENTRY_IN)
   {
      tradesToday++;
   }
   else if(entry == DEAL_ENTRY_OUT || entry == DEAL_ENTRY_OUT_BY)
   {
      lastCloseTime = (datetime)HistoryDealGetInteger(trans.deal, DEAL_TIME);
      double p = HistoryDealGetDouble(trans.deal, DEAL_PROFIT)
               + HistoryDealGetDouble(trans.deal, DEAL_SWAP)
               + HistoryDealGetDouble(trans.deal, DEAL_COMMISSION);
      closedProfitToday += p;
      lastStatus = StringFormat("Trade closed: %.2f %s. Agli trade dhoondh raha hoon...",
                                p, AccountInfoString(ACCOUNT_CURRENCY));
      Print("GoldAutoBot: ", lastStatus);
   }
}

//+------------------------------------------------------------------+
void ResetDayIfNeeded(bool force)
{
   MqlDateTime t;
   TimeToStruct(TimeCurrent(), t);
   if(force || t.day_of_year != currentDay)
   {
      currentDay        = t.day_of_year;
      dayStartBalance   = AccountInfoDouble(ACCOUNT_BALANCE);
      dayBlocked        = false;
      tradesToday       = 0;
      closedProfitToday = 0;
   }
}

//+------------------------------------------------------------------+
double GetATR()
{
   double a[1];
   if(CopyBuffer(hATR, 0, 1, 1, a) < 1) return 0;
   return a[0];
}

//+------------------------------------------------------------------+
//| Signal: +1 BUY, -1 SELL, 0 none  (uses closed bars 1 and 2)      |
//+------------------------------------------------------------------+
int GetSignal()
{
   double fast[], slow[], rsi[];
   ArraySetAsSeries(fast, true);
   ArraySetAsSeries(slow, true);
   ArraySetAsSeries(rsi,  true);
   if(CopyBuffer(hFast, 0, 1, 2, fast) < 2) return 0;
   if(CopyBuffer(hSlow, 0, 1, 2, slow) < 2) return 0;
   if(CopyBuffer(hRSI,  0, 1, 2, rsi)  < 2) return 0;

   double close1 = iClose(_Symbol, SignalTF, 1);

   bool upTrend   = fast[0] > slow[0] && fast[0] > fast[1] && close1 > fast[0];
   bool downTrend = fast[0] < slow[0] && fast[0] < fast[1] && close1 < fast[0];

   // Pullback khatam hua aur trend ki direction me momentum wapas aaya
   if(upTrend   && rsi[1] < RSIBuyLevel  && rsi[0] >= RSIBuyLevel)  return  1;
   if(downTrend && rsi[1] > RSISellLevel && rsi[0] <= RSISellLevel) return -1;
   return 0;
}

//+------------------------------------------------------------------+
bool HasOpenPosition()
{
   for(int i = PositionsTotal() - 1; i >= 0; i--)
   {
      ulong ticket = PositionGetTicket(i);
      if(ticket == 0) continue;
      if(PositionGetString(POSITION_SYMBOL) == _Symbol &&
         PositionGetInteger(POSITION_MAGIC) == MagicNumber)
         return true;
   }
   return false;
}

//+------------------------------------------------------------------+
void TryEntry()
{
   if(HasOpenPosition())          { lastStatus = "Trade open hai - profit ka wait..."; return; }
   if(dayBlocked)                 { lastStatus = "Daily loss limit hit - aaj trading band"; return; }
   if(tradesToday >= MaxTradesPerDay) { lastStatus = "Aaj ki max trades ho gayi"; return; }
   if(!TerminalInfoInteger(TERMINAL_TRADE_ALLOWED) || !MQLInfoInteger(MQL_TRADE_ALLOWED))
                                  { lastStatus = "Algo Trading OFF hai"; return; }

   MqlDateTime t;
   TimeToStruct(TimeCurrent(), t);
   if(t.hour < StartHour || t.hour >= EndHour) { lastStatus = "Trading hours ke bahar"; return; }

   if(lastCloseTime > 0 && CooldownBars > 0)
   {
      int barsSince = iBarShift(_Symbol, SignalTF, lastCloseTime);
      if(barsSince >= 0 && barsSince < CooldownBars) { lastStatus = "Cooldown..."; return; }
   }

   double ask = SymbolInfoDouble(_Symbol, SYMBOL_ASK);
   double bid = SymbolInfoDouble(_Symbol, SYMBOL_BID);
   if(ask - bid > MaxSpreadPrice) { lastStatus = StringFormat("Spread zyada hai (%.2f)", ask - bid); return; }

   int sig = GetSignal();
   if(sig == 0) { lastStatus = "Signal ka wait..."; return; }

   double atr = GetATR();
   if(atr <= 0) return;

   double slDist = atr * SL_ATR_Mult;
   double tpDist = atr * TP_ATR_Mult;
   double minStop = (SymbolInfoInteger(_Symbol, SYMBOL_TRADE_STOPS_LEVEL) + 5) * _Point;
   slDist = MathMax(slDist, minStop);
   tpDist = MathMax(tpDist, minStop);

   ENUM_ORDER_TYPE type = (sig > 0) ? ORDER_TYPE_BUY : ORDER_TYPE_SELL;
   double price = (sig > 0) ? ask : bid;
   double lots  = CalcLots(type, price, slDist);
   if(lots <= 0) return;

   double sl = (sig > 0) ? price - slDist : price + slDist;
   double tp = (sig > 0) ? price + tpDist : price - tpDist;
   sl = NormalizePrice(sl);
   tp = NormalizePrice(tp);

   bool ok = (sig > 0) ? trade.Buy(lots, _Symbol, 0, sl, tp, "GoldAutoBot BUY")
                       : trade.Sell(lots, _Symbol, 0, sl, tp, "GoldAutoBot SELL");
   if(ok && (trade.ResultRetcode() == TRADE_RETCODE_DONE || trade.ResultRetcode() == TRADE_RETCODE_PLACED))
      lastStatus = StringFormat("%s %.2f lot @ %.2f  SL %.2f  TP %.2f",
                                sig > 0 ? "BUY" : "SELL", lots, price, sl, tp);
   else
      lastStatus = StringFormat("Order fail: %d %s", trade.ResultRetcode(), trade.ResultRetcodeDescription());
   Print("GoldAutoBot: ", lastStatus);
}

//+------------------------------------------------------------------+
//| Lot size from balance & risk %                                   |
//+------------------------------------------------------------------+
double CalcLots(ENUM_ORDER_TYPE type, double price, double slDist)
{
   double tickSize  = SymbolInfoDouble(_Symbol, SYMBOL_TRADE_TICK_SIZE);
   double tickValue = SymbolInfoDouble(_Symbol, SYMBOL_TRADE_TICK_VALUE_LOSS);
   if(tickValue <= 0) tickValue = SymbolInfoDouble(_Symbol, SYMBOL_TRADE_TICK_VALUE);
   if(tickSize <= 0 || tickValue <= 0) { lastStatus = "Symbol tick info missing"; return 0; }

   double balance    = AccountInfoDouble(ACCOUNT_BALANCE);
   double riskMoney  = balance * RiskPercent / 100.0;
   double lossPerLot = slDist / tickSize * tickValue;
   if(lossPerLot <= 0) return 0;

   double minLot = SymbolInfoDouble(_Symbol, SYMBOL_VOLUME_MIN);
   double maxLot = SymbolInfoDouble(_Symbol, SYMBOL_VOLUME_MAX);
   double step   = SymbolInfoDouble(_Symbol, SYMBOL_VOLUME_STEP);
   if(step <= 0) step = minLot;

   double lots = MathFloor((riskMoney / lossPerLot) / step) * step;

   if(lots < minLot)
   {
      double minLotRiskPct = minLot * lossPerLot / balance * 100.0;
      if(AllowMinLotFallback && minLotRiskPct <= MaxRiskPctForMinLot)
         lots = minLot;
      else
      {
         lastStatus = StringFormat("Balance kam hai: min lot ka risk %.1f%% (limit %.1f%%) - trade skip",
                                   minLotRiskPct, MaxRiskPctForMinLot);
         Print("GoldAutoBot: ", lastStatus);
         return 0;
      }
   }
   lots = MathMin(lots, MathMin(maxLot, MaxLotCap));

   // Margin check: free margin ka 90% se zyada use na ho
   double freeMargin = AccountInfoDouble(ACCOUNT_MARGIN_FREE);
   double margin = 0;
   while(lots >= minLot)
   {
      if(OrderCalcMargin(type, _Symbol, lots, price, margin) && margin <= freeMargin * 0.9)
         break;
      lots -= step;
   }
   if(lots < minLot) { lastStatus = "Margin kam hai - trade skip"; return 0; }

   int volDigits = (int)MathMax(0, MathCeil(-MathLog10(step)));
   return NormalizeDouble(lots, volDigits);
}

//+------------------------------------------------------------------+
double NormalizePrice(double p)
{
   double ts = SymbolInfoDouble(_Symbol, SYMBOL_TRADE_TICK_SIZE);
   if(ts > 0) p = MathRound(p / ts) * ts;
   return NormalizeDouble(p, _Digits);
}

//+------------------------------------------------------------------+
//| Profit aate hi close + break-even                                |
//+------------------------------------------------------------------+
void ManageOpenPositions(double atr)
{
   double balance = AccountInfoDouble(ACCOUNT_BALANCE);
   double target  = MathMax(MinProfitMoney, balance * ProfitTargetPercent / 100.0);

   for(int i = PositionsTotal() - 1; i >= 0; i--)
   {
      ulong ticket = PositionGetTicket(i);
      if(ticket == 0) continue;
      if(PositionGetString(POSITION_SYMBOL) != _Symbol) continue;
      if(PositionGetInteger(POSITION_MAGIC) != MagicNumber) continue;

      double profit = PositionGetDouble(POSITION_PROFIT) + PositionGetDouble(POSITION_SWAP);

      // 1) Target profit mil gaya -> turant close
      if(profit >= target)
      {
         if(trade.PositionClose(ticket))
            Print(StringFormat("GoldAutoBot: profit target hit (%.2f >= %.2f) - closed", profit, target));
         continue;
      }

      // 2) Break-even: kaafi move ho gaya to SL entry ke paas le aao (loss me na jaye)
      if(UseBreakEven && atr > 0)
      {
         long   ptype = PositionGetInteger(POSITION_TYPE);
         double open  = PositionGetDouble(POSITION_PRICE_OPEN);
         double sl    = PositionGetDouble(POSITION_SL);
         double tp    = PositionGetDouble(POSITION_TP);
         double buffer = SymbolInfoInteger(_Symbol, SYMBOL_SPREAD) * _Point;
         double stopsLvl = SymbolInfoInteger(_Symbol, SYMBOL_TRADE_STOPS_LEVEL) * _Point;

         if(ptype == POSITION_TYPE_BUY)
         {
            double bid = SymbolInfoDouble(_Symbol, SYMBOL_BID);
            double newSL = NormalizePrice(open + buffer);
            if(bid - open >= atr * BE_Trigger_ATR && (sl < newSL || sl == 0) && bid - newSL > stopsLvl)
               trade.PositionModify(ticket, newSL, tp);
         }
         else
         {
            double ask = SymbolInfoDouble(_Symbol, SYMBOL_ASK);
            double newSL = NormalizePrice(open - buffer);
            if(open - ask >= atr * BE_Trigger_ATR && (sl > newSL || sl == 0) && newSL - ask > stopsLvl)
               trade.PositionModify(ticket, newSL, tp);
         }
      }
   }
}

//+------------------------------------------------------------------+
void CloseAllMine()
{
   for(int i = PositionsTotal() - 1; i >= 0; i--)
   {
      ulong ticket = PositionGetTicket(i);
      if(ticket == 0) continue;
      if(PositionGetString(POSITION_SYMBOL) == _Symbol &&
         PositionGetInteger(POSITION_MAGIC) == MagicNumber)
         trade.PositionClose(ticket);
   }
}

//+------------------------------------------------------------------+
void CheckDailyLoss()
{
   if(dayBlocked || DailyLossLimitPct <= 0 || dayStartBalance <= 0) return;
   double equity = AccountInfoDouble(ACCOUNT_EQUITY);
   double lossPct = (dayStartBalance - equity) / dayStartBalance * 100.0;
   if(lossPct >= DailyLossLimitPct)
   {
      CloseAllMine();
      dayBlocked = true;
      lastStatus = StringFormat("Daily loss %.2f%% - aaj ke liye trading band", lossPct);
      Print("GoldAutoBot: ", lastStatus);
   }
}

//+------------------------------------------------------------------+
void DrawPanel(double atr)
{
   double balance = AccountInfoDouble(ACCOUNT_BALANCE);
   double target  = MathMax(MinProfitMoney, balance * ProfitTargetPercent / 100.0);
   string cur     = AccountInfoString(ACCOUNT_CURRENCY);
   double spread  = SymbolInfoDouble(_Symbol, SYMBOL_ASK) - SymbolInfoDouble(_Symbol, SYMBOL_BID);

   string s = "==== GoldAutoBot ====\n";
   s += StringFormat("Symbol: %s   TF: %s\n", _Symbol, EnumToString(SignalTF));
   s += StringFormat("Balance: %.2f %s   Equity: %.2f\n", balance, cur, AccountInfoDouble(ACCOUNT_EQUITY));
   s += StringFormat("Risk/trade: %.1f%%   Close at profit: %.2f %s\n", RiskPercent, target, cur);
   s += StringFormat("ATR: %.2f   Spread: %.2f\n", atr, spread);
   s += StringFormat("Aaj: trades %d   closed P/L %.2f %s\n", tradesToday, closedProfitToday, cur);
   s += "Status: " + lastStatus;
   Comment(s);
}
//+------------------------------------------------------------------+
