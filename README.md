# Fantasy Football Predictor

Compare NFL wide receivers for a fantasy lineup spot using projected weekly PPR points. The app estimates each player's score from games played before the selected week, checks the schedule for the matchup, and recommends the player with the highest projection.

## Start/Sit Demo

For Week 17 of the 2026 season, the model projected Ja'Marr Chase for **18.03 PPR** against Baltimore and Justin Jefferson for **16.43 PPR** against the Jets. It recommended Chase by **1.60 points**. These are model projections from the checked data snapshot.

Open the desktop player picker.

```bash
mvn compile exec:java -Dexec.mainClass=com.vaathavale07.App -Dexec.args=ui
```

Compare two or more receivers in the terminal.

```bash
mvn compile exec:java -Dexec.mainClass=com.vaathavale07.App \
  -Dexec.args="compare 17 \"Ja'Marr Chase\" \"Justin Jefferson\""
```

The player list comes from recorded games before the selected week. If a receiver has changed teams since their latest recorded game, the terminal accepts a team override such as `"Ja'Marr Chase@CIN"`. Check current roster and injury news before setting a lineup.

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

If the predictions agree, the script writes `holdout-predictions.csv` and `coefficients.properties` to `target/regression/`. The Java app can load those coefficients for the backtest, terminal comparison, or desktop picker. This example opens the desktop picker.

```bash
mvn compile exec:java -Dexec.mainClass=com.vaathavale07.App \
  -Dfantasy.coefficients=target/regression/coefficients.properties -Dexec.args=ui
```

## Motivation and Research Background

Fantasy football is more than a competitive game; it provides a shared activity that helps people maintain friendships and stay connected, even when they are geographically separated.

As part of Carnegie Mellon's 76-101 Interpretation & Argument course, I conducted research on this topic in my paper, [Fantasy Football’s Impact on Maintaining Relationships with Hometown Friends for First-Year College Students](docs/fantasy-football-contribution-essay.pdf). I surveyed 33 first-year CMU students who played fantasy football and found that their leagues provided a regular reason to communicate with friends from home. Participants also reported a smaller decline in closeness with friends in their leagues, although current levels of closeness did not differ significantly.

This research reinforced my interest in fantasy football and its social significance. Through this project, I aim to combine my interests in sports, computer science, and machine learning to make fantasy football more accessible and engaging by helping players make informed, data-driven decisions.

## Roadmap

- [ ] Expand the projection and comparison tools to additional fantasy positions.
- [ ] Move selected ML experiments and visualization code to Python. Use NumPy and scikit-learn to check that the Python implementation matches the Java backtest on the same data splits and metrics.
- [ ] Migrate the Java Swing GUI to a modern, interactive web interface using JavaScript or TypeScript, with improved player search, comparison tools, and data visualizations.
