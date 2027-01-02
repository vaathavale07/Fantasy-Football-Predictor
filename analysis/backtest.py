"""Analyze a holdout prediction CSV exported by the Java backtest."""

import argparse
from pathlib import Path

import matplotlib

matplotlib.use("Agg")

import matplotlib.pyplot as plt
import numpy as np
import pandas as pd


TIERS = ("<5", "5 to <10", "10 to <15", "15+")
PPR_COLUMNS = ("actual_ppr", "predicted_ppr", "tier_reference_ppr")


def summarize(predictions):
    required = {"season", "model", *PPR_COLUMNS}
    missing = required.difference(predictions.columns)
    if missing:
        raise ValueError(f"Missing CSV columns: {', '.join(sorted(missing))}")
    if predictions.empty or predictions["season"].nunique(dropna=False) != 1:
        raise ValueError("Expected one nonempty held-out season.")
    if predictions[["season", "model"]].isna().any().any():
        raise ValueError("Every prediction row must have a season and model.")

    scores = predictions.loc[:, list(PPR_COLUMNS)].apply(pd.to_numeric, errors="raise")
    reference = scores["tier_reference_ppr"].where(np.isfinite(scores["tier_reference_ppr"]))
    valid = np.isfinite(scores["actual_ppr"]) & np.isfinite(scores["predicted_ppr"])
    errors = (scores["predicted_ppr"] - scores["actual_ppr"]).where(valid)

    rows = pd.DataFrame({
        "model": predictions["model"],
        "tier": pd.cut(reference, bins=[-np.inf, 5, 10, 15, np.inf], labels=TIERS, right=False),
        "error": errors,
        "absolute_error": errors.abs(),
        "squared_error": errors.pow(2),
    })
    models = pd.Index(rows["model"].unique(), name="model")

    metrics = {
        "games": ("error", "count"),
        "mae": ("absolute_error", "mean"),
        "mse": ("squared_error", "mean"),
        "mean_error": ("error", "mean"),
    }
    overall = rows.groupby("model").agg(**metrics).reindex(models)
    overall["skipped"] = rows.groupby("model").size() - overall["games"]

    tier_index = pd.MultiIndex.from_product([models, TIERS], names=["model", "tier"])
    by_tier = rows.groupby(["model", "tier"], observed=True).agg(**metrics).reindex(tier_index)
    by_tier["games"] = by_tier["games"].fillna(0).astype(int)

    for summary in (overall, by_tier):
        summary["rmse"] = np.sqrt(summary.pop("mse"))
    return overall[["games", "skipped", "mae", "rmse", "mean_error"]], by_tier


def plot_metrics(overall, by_tier, season, destination, position, scoring):
    figure, (summary_ax, tier_ax) = plt.subplots(
        1, 2, figsize=(12, 4.6), layout="constrained", width_ratios=(1, 1.5)
    )
    figure.suptitle(f"{season} {position} fantasy football backtest · {scoring}", fontsize=16, fontweight="bold")
    labels = overall.index.tolist()
    y = np.arange(len(labels))

    summary_ax.set_title("Overall MAE", loc="left")
    bars = summary_ax.barh(y, overall["mae"], color="#236783", height=0.55)
    summary_ax.bar_label(
        bars, labels=[f"{value:.3f}" if np.isfinite(value) else "—" for value in overall["mae"]],
        padding=4, fontsize=9
    )
    summary_ax.set_yticks(y, labels)
    summary_ax.invert_yaxis()
    summary_ax.set_xlim(0, max(1, overall["mae"].max() * 1.22))
    summary_ax.set_xlabel("Absolute error (fantasy points)")
    summary_ax.grid(axis="x", alpha=0.2)
    summary_ax.set_axisbelow(True)
    summary_ax.spines[["top", "right", "left"]].set_visible(False)

    matrix = by_tier["mae"].unstack("tier").reindex(index=labels, columns=TIERS).to_numpy()
    finite_cells = matrix[np.isfinite(matrix)]
    max_mae = max(1, finite_cells.max()) if len(finite_cells) else 1
    heatmap = tier_ax.imshow(matrix, cmap="Blues", aspect="auto", vmin=0, vmax=max_mae)
    tier_ax.set_title("MAE by projected scoring tier", loc="left")
    tier_ax.set_xticks(range(len(TIERS)), TIERS)
    tier_ax.set_yticks(y, labels)
    tier_ax.set_xlabel("Combined-average projection (fantasy points)")
    for row, column in np.ndindex(matrix.shape):
        value = matrix[row, column]
        label = f"{value:.2f}" if np.isfinite(value) else "—"
        tier_ax.text(column, row, label, ha="center", va="center",
                     color="white" if value > 0.63 * max_mae else "#172e42")
    figure.colorbar(heatmap, ax=tier_ax, label="MAE (fantasy points)", shrink=0.85)
    figure.savefig(destination, dpi=170, facecolor="white")
    plt.close(figure)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("predictions", type=Path, help="CSV from Java's backtest [CSV_PATH] command")
    parser.add_argument("--output-dir", type=Path, default=Path("target/backtest"))
    args = parser.parse_args()

    try:
        predictions = pd.read_csv(args.predictions)
        overall, by_tier = summarize(predictions)
        season = predictions["season"].iat[0]
        position = predictions["position"].iat[0] if "position" in predictions else "WR"
        formats = predictions["scoring"].unique().tolist() if "scoring" in predictions else ["ppr"]
        labels = {"standard": "Non-PPR", "half-ppr": "Half PPR", "ppr": "Full PPR"}
        if len(formats) != 1 or formats[0] not in labels:
            raise ValueError("Expected exactly one supported scoring format.")
        args.output_dir.mkdir(parents=True, exist_ok=True)
        overall.to_csv(args.output_dir / "metrics.csv")
        by_tier.to_csv(args.output_dir / "metrics-by-tier.csv")
        plot_metrics(overall, by_tier, season, args.output_dir / "backtest-mae.png", position, labels[formats[0]])
    except (OSError, ValueError) as error:
        parser.exit(1, f"Analysis failed: {error}\n")

    print(overall.to_string(float_format=lambda value: f"{value:.3f}"))
    print(f"\nWrote metrics and chart to {args.output_dir}")


if __name__ == "__main__":
    main()
