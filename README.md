# Fantasy Football Predictor

Compare NFL wide receivers, running backs, tight ends, quarterbacks, kickers, and team defenses for a fantasy lineup spot using projected weekly fantasy points. The app estimates each player's score from games played before the selected week, checks the schedule for the matchup, and recommends the player with the highest projection.

## Start/Sit Demo

For Week 17 of the 2026 season, the model projected Ja'Marr Chase for **18.03 PPR** against Baltimore and Justin Jefferson for **16.43 PPR** against the Jets. It recommended Chase by **1.60 points**. These are model projections from the checked data snapshot.

Open the browser-based player picker. The picker offers **WR, RB, TE, QB, FLEX, SUPERFLEX, K, and D/ST**, in that order. Choose **Non-PPR**, **Half PPR**, or **Full PPR** in the scoring menu. It opens on FLEX to compare WRs, RBs, and TEs. Choose SUPERFLEX to include QBs. The command generates a standalone page at `target/fantasy-web/index.html`. If it does not open automatically, open that file in your browser. Player headshots load from NFL.com when available. To reopen the generated page without retraining, run `open target/fantasy-web/index.html` on macOS.

```bash
mvn compile exec:java -Dexec.mainClass=com.vaathavale07.App -Dexec.args=ui
```

Compare two or more receivers in the terminal.

```bash
mvn compile exec:java -Dexec.mainClass=com.vaathavale07.App \
  -Dexec.args="compare 17 \"Ja'Marr Chase\" \"Justin Jefferson\""
```

The player list comes from recorded games before the selected week. If a receiver has changed teams since their latest recorded game, the terminal accepts a team override such as `"Ja'Marr Chase@CIN"`. Check current roster and injury news before setting a lineup.

## Browser backtest

Open **Backtest** in the same browser page to compare model accuracy on the 2026 holdout. Select a position and scoring format. The overall chart can show MAE or RMSE, and the scoring-tier chart shows MAE and game counts. Lower error is better. The generated page bundles these results for offline use.

## Setup

Requires Java 25 and Maven 3.9 or later. Put the data in `data/raw/` before running the app. These CSVs are ignored by Git.

- **Required** — `player_stats_2020.csv` through `player_stats_2026.csv` and `schedules.csv`.
- **Optional** — `players.csv` and `snap_counts_2020.csv` through `snap_counts_2026.csv`. Add the complete set to enable the snap-share regression.

Download the required CSVs from [nflverse](https://github.com/nflverse/nflverse-data/releases).

```bash
mkdir -p data/raw
for year in {2020..2026}; do
  curl -fL "https://github.com/nflverse/nflverse-data/releases/download/stats_player/stats_player_week_${year}.csv" \
    -o "data/raw/player_stats_${year}.csv" || break
done
curl -fL https://github.com/nflverse/nflverse-data/releases/download/schedules/games.csv \
  -o data/raw/schedules.csv
```

Download the player ID crosswalk and snap counts to enable the optional model.

```bash
curl -fL https://github.com/nflverse/nflverse-data/releases/download/players/players.csv \
  -o data/raw/players.csv
for year in {2020..2026}; do
  curl -fL "https://github.com/nflverse/nflverse-data/releases/download/snap_counts/snap_counts_${year}.csv" \
    -o "data/raw/snap_counts_${year}.csv" || break
done
```

## Scoring formats

Non-PPR awards zero points per reception, Half PPR awards 0.5, and Full PPR awards one. Other scoring follows the data source. Each format uses separately fitted models and matchup histories. Full PPR is the default.

For terminal comparisons, backtests, or Python feature export, pass `-Dfantasy.scoring=standard`, `-Dfantasy.scoring=half-ppr`, or `-Dfantasy.scoring=ppr`. For example, export a Half PPR RB backtest with:

```bash
mvn compile exec:java -Dexec.mainClass=com.vaathavale07.App \
  -Dfantasy.position=RB -Dfantasy.scoring=half-ppr \
  -Dexec.args="backtest target/backtest/rb-half-ppr.csv"
```

Exports include a `scoring` column. Existing CSV field names ending in `_ppr` are retained for compatibility and contain points in the recorded format. Python coefficient files also record the format. Use matching position and scoring flags when loading them in Java.

## Model Evaluation

The project tunes its weighted-average baseline and fits the regressions on 2021–2025. The backtest reports overall MAE, RMSE, and MAE by projected scoring tier on available 2026 games. On 2,148 games in the checked snapshot, the weighted-average baseline averaged **4.470** points of absolute error, linear regression **4.411**, and regression with snap share **4.386**.

```bash
mvn clean test
mvn compile exec:java -Dexec.mainClass=com.vaathavale07.App -Dexec.args=backtest
```

### Python backtest analysis

Java can export each held-out prediction as a CSV, including its actual score, model prediction, and combined-average tier reference. A Python script uses pandas and NumPy to compute MAE, RMSE, and mean signed error overall and by tier. Positive mean error means overprediction. Matplotlib plots overall and tiered MAE.

Run from the repository root with Python 3.10 or newer.

```bash
python3 -m pip install -r analysis/requirements.txt
mvn compile exec:java -Dexec.mainClass=com.vaathavale07.App \
  -Dexec.args="backtest target/backtest/predictions.csv"
python3 analysis/backtest.py target/backtest/predictions.csv
```

The report writes `metrics.csv`, `metrics-by-tier.csv`, and `backtest-mae.png` to `target/backtest/`. Use `--output-dir` to choose another output folder.

### Train regression in Python

The feature export uses the same pregame inputs as Java. Scikit-learn fits on 2021–2025 and checks its 2026 predictions against the Java regressions, including their fallback behavior. The snap-share variant is included when snap data is available.

```bash
python3 -m pip install -r analysis/requirements.txt
mvn compile exec:java -Dexec.mainClass=com.vaathavale07.App \
  -Dexec.args="export-features target/regression/features.csv"
python3 analysis/train_regression.py target/regression/features.csv
```

If the predictions agree, the script writes `holdout-predictions.csv` and `coefficients.properties` to `target/regression/`. The Java app can load those coefficients for the backtest, terminal comparison, or browser picker. This example opens the browser picker.

```bash
mvn compile exec:java -Dexec.mainClass=com.vaathavale07.App \
  -Dfantasy.coefficients=target/regression/coefficients.properties -Dexec.args=ui
```

### Running backs

Use `-Dfantasy.position=RB` with the comparison, browser picker, backtest, or feature export. Terminal comparisons use one position at a time. The browser picker supports FLEX comparisons across positions. RB projections add recent carries to the model inputs. Defensive matchup features measure opponent points allowed to RBs.

```bash
mvn compile exec:java -Dexec.mainClass=com.vaathavale07.App \
  -Dfantasy.position=RB -Dexec.args='compare 17 "Bijan Robinson" "Jahmyr Gibbs"'
mvn compile exec:java -Dexec.mainClass=com.vaathavale07.App \
  -Dfantasy.position=RB -Dexec.args="export-features target/rb/features.csv"
python3 analysis/train_regression.py target/rb/features.csv --output-dir target/rb
```

Open the RB browser picker.

```bash
mvn compile exec:java -Dexec.mainClass=com.vaathavale07.App \
  -Dfantasy.position=RB -Dexec.args=ui
```

On 1,359 held-out 2026 RB games, the tuned combined average had the lowest MAE (4.327 PPR points). The snap-share regression had the lowest RMSE (6.076 PPR points).

To use the Python fit in Java, pass `-Dfantasy.position=RB` and `-Dfantasy.coefficients=target/rb/coefficients.properties` together.

### Tight ends

Use `-Dfantasy.position=TE` with the comparison, browser picker, backtest, or feature export. The app trains a separate TE model using recent targets, and opponent PPR allowed to TEs. The snap-share variant also uses recent offensive playing time.

```bash
mvn compile exec:java -Dexec.mainClass=com.vaathavale07.App \
  -Dfantasy.position=TE -Dexec.args=ui
mvn compile exec:java -Dexec.mainClass=com.vaathavale07.App \
  -Dfantasy.position=TE -Dexec.args='compare 17 "Trey McBride" "Brock Bowers"'
```

To train in Python, export TE features with `-Dfantasy.position=TE -Dexec.args="export-features target/te/features.csv"`, then run `python3 analysis/train_regression.py target/te/features.csv --output-dir target/te`.

### Quarterbacks

Use `-Dfantasy.position=QB` for QB-only runs. The quarterback model uses the selected scoring format. It uses recent passing attempts, passing yards, and rushing yards along with fantasy production and opponent points allowed to QBs. The snap-share variant adds recent offensive snap share.

```bash
mvn compile exec:java -Dexec.mainClass=com.vaathavale07.App \
  -Dfantasy.position=QB -Dexec.args=backtest
mvn compile exec:java -Dexec.mainClass=com.vaathavale07.App \
  -Dfantasy.position=QB -Dexec.args='compare 17 "Josh Allen" "Lamar Jackson"'
```

To train in Python, export QB features with `-Dfantasy.position=QB -Dexec.args="export-features target/qb/features.csv"`, then run `python3 analysis/train_regression.py target/qb/features.csv --output-dir target/qb`.

A projection uses historical usage and matchup data. It can include backup QBs, so check the announced starter before using a recommendation.

### Kickers and team defense

Use **K** or **D/ST** in the browser picker. For terminal comparisons, pass `-Dfantasy.position=K` or `-Dfantasy.position=DST`. Search for a defense by team name or abbreviation. Each slot has a separate regression trained on recent scoring and opponent history.

| Slot | Scoring preset |
| --- | --- |
| K | 1 per made extra point. Made field goals score 3 from under 40 yards, 4 from 40–49, and 5 from 50+. Misses have no penalty. |
| D/ST | 1 per sack, 2 per interception, opponent fumble recovery, safety, or blocked kick, and 6 per defensive or special-teams touchdown. |

The D/ST model adds a points-allowed adjustment based on the opponent's final score. The tiers are 0 points allowed = +10, 1–6 = +7, 7–13 = +4, 14–20 = +1, 21–27 = 0, 28–34 = −1, and 35+ = −4. Using the final score means this preset also counts points scored against the team's offense. Match these rules to your league before using the projections.

On the 2026 holdout, kicker regression had **3.657 MAE** across 483 games, and D/ST regression had **3.929 MAE** across 478 games. Both beat their tuned moving/season-average baseline.

K and D/ST scores are the same in all three PPR formats. Use their dedicated slots for comparisons. The models use the existing player statistics and schedule data.

```bash
mvn compile exec:java -Dexec.mainClass=com.vaathavale07.App \
  -Dfantasy.position=DST -Dexec.args='compare 17 DEN SEA'
```

## Motivation and Research Background

Fantasy football is more than a competitive game; it provides a shared activity that helps people maintain friendships and stay connected, even when they are geographically separated.

As part of Carnegie Mellon's 76-101 Interpretation & Argument course, I conducted research on this topic in my paper, [Fantasy Football’s Impact on Maintaining Relationships with Hometown Friends for First-Year College Students](docs/fantasy-football-contribution-essay.pdf). I surveyed 33 first-year CMU students who played fantasy football and found that their leagues provided a regular reason to communicate with friends from home. Participants also reported a smaller decline in closeness with friends in their leagues, although current levels of closeness did not differ significantly.

This research reinforced my interest in fantasy football and its social significance. Through this project, I aim to combine my interests in sports, computer science, and machine learning to make fantasy football more accessible and engaging by helping players make informed, data-driven decisions.

## Roadmap

- [x] Add running back projections and start/sit comparisons.
- [x] Add tight end projections and start/sit comparisons.
- [x] Add quarterback projections and start/sit comparisons.
- [x] Add QB eligibility in SUPERFLEX comparisons.
- [x] Add standard (non-PPR), half-PPR, and full PPR scoring options.
- [x] Add kicker (K) and team defense/special teams (D/ST) projections and comparisons.
- [x] Compare WRs, RBs, and TEs for a FLEX spot in the browser.
- [x] Add Python backtest reports and scikit-learn regression training, with verified Java parity.
- [x] Move player search and start/sit comparisons to a JavaScript browser interface.
- [x] Add a Backtest tab with model accuracy charts by position, scoring format, and projected scoring tier.
- [ ] Evaluate pregame weather features for outdoor games and exclude outside weather when the stadium roof is closed.
- [ ] Polish the design of the UI.
- [ ] Launch a public link to the browser app so anyone can use it without Java or Maven.
