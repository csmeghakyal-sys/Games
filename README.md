# NSE Intraday Signals

A production-quality native Android app (Kotlin + Jetpack Compose) that scans NSE-listed equities on-device during market hours, applies two rule-based intraday strategies, back-tests them via walk-forward validation, and displays live BUY/SELL recommendations.

**Package:** `com.nseintraday.signals`  
**Min SDK:** 26 | **Target SDK:** 35

## Download APK

Pre-built APK files are in `app/build/outputs/apk/`:

| Variant | Path |
|---------|------|
| **Release** (recommended) | `app/build/outputs/apk/release/app-release-unsigned.apk` |
| **Debug** | `app/build/outputs/apk/debug/app-debug.apk` |

Install on device:
```bash
adb install app/build/outputs/apk/debug/app-debug.apk
```

## Module Map

```
NSEIntradaySignals/
├── app/          # Compose UI, Foreground Service, WorkManager, Hilt DI
├── domain/       # Pure Kotlin: indicators, filters, strategies, backtester
├── data/         # Network adapters (NSE/Yahoo/Bhavcopy/Google), Room DB
└── gradle/
```

### Architecture (Clean + MVVM)

| Layer | Responsibility |
|-------|----------------|
| **domain** | Indicators (SMA, EMA, VWAP, ATR, RSI, Supertrend, BB, ADX), universe filters, Strategy A (ORB-15), Strategy B (VWAP Pullback), walk-forward backtester |
| **data** | Swappable `MarketDataAdapter` implementations, `NseSession` cookie jar, Room persistence |
| **app** | `HomeViewModel`, Compose screens, `MarketScannerService`, `MarketScanWorker` |

## Build Steps

### Prerequisites
- JDK 17+
- Android SDK (API 35, Build-Tools 35)
- `ANDROID_HOME` set

### Commands
```bash
export JAVA_HOME=/path/to/jdk-17
export ANDROID_HOME=/path/to/android-sdk
echo "sdk.dir=$ANDROID_HOME" > local.properties

./gradlew :domain:test          # Unit tests (indicators + golden fixtures)
./gradlew :app:assembleDebug    # Debug APK
./gradlew :app:assembleRelease  # Release APK (unsigned)
```

## Endpoint Verification (2026-09-02)

| Source | Endpoint | Status | Notes |
|--------|----------|--------|-------|
| **A — NSE** | `GET https://www.nseindia.com` (warm-up) | ⚠️ 403 from datacenter IPs | Works on mobile/residential; requires cookie jar (`nsit`, `nseappid`) |
| **A — NSE** | `/api/marketStatus` | ✅ 200 | Returns `marketState[].marketStatus` |
| **A — NSE** | `/api/equity-stockIndices?index=NIFTY%20200` | ⚠️ Needs warm cookies | JSON: `{ data: [{ symbol, lastPrice, ... }] }` |
| **A — NSE** | `/api/quote-equity?symbol=RELIANCE` | ⚠️ Needs warm cookies | JSON with `priceInfo.lastPrice` |
| **A — NSE** | `/api/chart-databyindex?index=RELIANCEEQN` | ⚠️ Needs warm cookies | Intraday 1-min series |
| **B — Yahoo** | `query1.finance.yahoo.com/v8/finance/chart/RELIANCE.NS?interval=5m&range=60d` | ✅ 200 | Primary for historical 5-min bars |
| **B — Yahoo** | `^NSEI` (Nifty), `^INDIAVIX` (VIX) | ✅ 200 | Index symbols |
| **C — Bhavcopy** | `nsearchives.nseindia.com/content/cm/BhavCopy_NSE_CM_0_0_0_{YYYYMMDD}_F_0000.csv.zip` | ✅ Available | EOD daily OHLCV |
| **D — Google** | `google.com/finance/quote/RELIANCE:NSE` | ✅ 200 | Last-resort LTP scrape via `data-last-price` |

### Re-verify checklist
```bash
UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

# 1. NSE warm-up + market status
curl -sL -c /tmp/nse.txt -A "$UA" -H "Referer: https://www.nseindia.com/" https://www.nseindia.com -o /dev/null
curl -s -b /tmp/nse.txt -A "$UA" https://www.nseindia.com/api/marketStatus | jq .

# 2. NIFTY 200 constituents
curl -s -b /tmp/nse.txt -A "$UA" -H "Referer: https://www.nseindia.com/market-data/live-equity-market" \
  "https://www.nseindia.com/api/equity-stockIndices?index=NIFTY%20200" | jq '.data | length'

# 3. Yahoo 5-min bars
curl -s -A "$UA" "https://query1.finance.yahoo.com/v8/finance/chart/RELIANCE.NS?interval=5m&range=5d" | jq '.chart.result[0].meta.regularMarketPrice'

# 4. Bhavcopy (replace date)
curl -sI "https://nsearchives.nseindia.com/content/cm/BhavCopy_NSE_CM_0_0_0_20250829_F_0000.csv.zip" | head -3

# 5. Google Finance fallback
curl -s -A "$UA" "https://www.google.com/finance/quote/RELIANCE:NSE" | grep -o 'data-last-price="[^"]*"'
```

## Strategies

### A · ORB-15 Confirmed
Opening Range Breakout (09:15–09:30) with VWAP + volume confirmation. Entries 09:35–11:30. Target = 0.8R.

### B · VWAP Pullback Continuation
Trend-day pullback to VWAP/20-EMA with Supertrend + RSI. Entries 09:45–14:30. Target = 1.0R (capped at prior swing high).

## Accuracy Gate
Signals publish only when rolling 60-session walk-forward OOS accuracy ≥ 75% AND profit factor ≥ 1.2. Below threshold → monitor-only mode with muted signals.

## Data Sources & Fallback Order
1. NSE India JSON (live quotes, constituents)
2. Yahoo Finance chart API (historical 5-min bars)
3. NSE Bhavcopy (EOD daily)
4. Google Finance HTML (last-resort LTP)

## Disclaimer
This app is a **personal, rule-based technical-analysis tool**. Outputs are mechanical indicator results, **not investment advice**. Intraday trading carries substantial risk. Past performance does not guarantee future results. For personal use only — do not redistribute signals. Regulated under SEBI (Research Analysts) Regulations, 2014 for public distribution.

## Tests
```bash
./gradlew :domain:test
```
- `IndicatorsTest` — SMA, EMA, RSI, ATR, Bollinger, VWAP
- `GoldenFixtureTest` — Strategy A/B on flat/choppy fixtures

## License
For personal use only.
