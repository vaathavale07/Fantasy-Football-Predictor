"""Fit the Java project's regressions in scikit-learn and verify holdout parity."""

import argparse
from pathlib import Path

import numpy as np
import pandas as pd
from sklearn.linear_model import LinearRegression

STANDARD_INPUTS = [
    "avg_ppr_last5", "avg_ppr_last10", "season_average_ppr",
    "avg_targets_last5", "opponent_avg_wr_ppr",
]
SNAP_INPUTS = [*STANDARD_INPUTS, "avg_offensive_snap_share_last5"]
IDENTITY = ["season", "week", "player_id", "team", "opponent"]


def feature_sets(frame):
    positions = frame["position"].unique().tolist() if "position" in frame else ["WR"]
    if positions == ["WR"]:
        return "WR", STANDARD_INPUTS, SNAP_INPUTS
    if positions == ["RB"]:
        standard = [*STANDARD_INPUTS[:-1], "opponent_avg_rb_ppr", "avg_carries_last5"]
        return "RB", standard, [*standard, "avg_offensive_snap_share_last5"]
    if positions == ["TE"]:
        standard = [*STANDARD_INPUTS[:-1], "opponent_avg_te_ppr"]
        return "TE", standard, [*standard, "avg_offensive_snap_share_last5"]
    if positions == ["QB"]:
        standard = [*STANDARD_INPUTS[:3], "avg_passing_attempts_last5", "opponent_avg_qb_ppr",
                    "avg_passing_yards_last5", "avg_rushing_yards_last5"]
        return "QB", standard, [*standard, "avg_offensive_snap_share_last5"]
    if positions in (["K"], ["DST"]):
        position = positions[0]
        standard = [*STANDARD_INPUTS[:3], f"opponent_avg_{position.lower()}_points"]
        return position, standard, [*standard, "avg_offensive_snap_share_last5"]
    raise ValueError("Expected a feature export for exactly one supported position.")


def fit(train, features):
    complete = np.isfinite(train[[*features, "actual_ppr"]]).all(axis=1)
    rows = train.loc[complete]
    if len(rows) < len(features) + 1:
        raise ValueError(f"Too few complete training rows for {features}")
    model = LinearRegression().fit(rows[features], rows["actual_ppr"])
    if model.rank_ != len(features):
        raise ValueError(f"Training features are linearly dependent: {features}")
    return model, len(rows)


def predict(model, rows, features, fallback):
    inputs = rows[features]
    complete = np.isfinite(inputs).all(axis=1)
    predictions = fallback.copy()
    if complete.any():
        predictions.loc[complete] = model.predict(inputs.loc[complete])
    return predictions


def verify_parity(predictions, reference):
    usable = np.isfinite(reference)
    if not np.array_equal(np.isfinite(predictions), usable) or not usable.any():
        raise ValueError(f"Prediction coverage differs from Java for {reference.name}")
    difference = (predictions[usable] - reference[usable]).abs().max()
    if difference > 1e-8:
        raise ValueError(f"{reference.name} differs from Java by up to {difference:.9g} points")
    return difference


def train_and_compare(frame):
    train = frame.loc[frame["split"].eq("train")]
    holdout = frame.loc[frame["split"].eq("holdout")]
    if train.empty or holdout.empty or train["season"].max() >= holdout["season"].min():
        raise ValueError("Expected a nonempty training split strictly before the holdout.")

    result = holdout[[*IDENTITY, "actual_ppr"]].copy()
    fallback = holdout["combined_ppr"]
    position, standard, snaps = feature_sets(frame)
    formats = frame["scoring"].unique().tolist() if "scoring" in frame else ["ppr"]
    if len(formats) != 1 or formats[0] not in ("standard", "half-ppr", "ppr"):
        raise ValueError("Expected exactly one supported scoring format.")
    scoring = formats[0]
    result["scoring"] = scoring
    coefficients = ["schema=1", f"position={position}", f"scoring={scoring}"]
    variants = [("standard", standard)]
    if holdout["java_snaps_ppr"].notna().any():
        variants.append(("snaps", snaps))
    for name, features in variants:
        model, train_count = fit(train, features)
        predictions = predict(model, holdout, features, fallback)
        reference = holdout[f"java_{name}_ppr"]
        max_difference = verify_parity(predictions, reference)
        result[f"python_{name}_ppr"] = predictions
        result[reference.name] = reference
        coefficients.append(f"{name}.intercept={model.intercept_:.17g}")
        coefficients.extend(
            f"{name}.{feature}={weight:.17g}"
            for feature, weight in zip(features, model.coef_, strict=True)
        )
        valid = np.isfinite(predictions) & np.isfinite(holdout["actual_ppr"])
        errors = predictions[valid] - holdout.loc[valid, "actual_ppr"]
        print(f"{name}: {train_count:,} training rows, {len(errors):,} holdout games, "
              f"MAE {errors.abs().mean():.3f}, RMSE {np.sqrt(errors.pow(2).mean()):.3f}, "
              f"max Java difference {max_difference:.2e} points")
        fallback = predictions
    return result, "\n".join(coefficients) + "\n"


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("features", type=Path)
    parser.add_argument("--output-dir", type=Path, default=Path("target/regression"))
    args = parser.parse_args()

    try:
        frame = pd.read_csv(args.features)
        predictions, coefficients = train_and_compare(frame)
        args.output_dir.mkdir(parents=True, exist_ok=True)
        predictions.to_csv(args.output_dir / "holdout-predictions.csv", index=False)
        (args.output_dir / "coefficients.properties").write_text(coefficients, encoding="utf-8")
    except (KeyError, OSError, ValueError) as error:
        parser.exit(1, f"Training failed: {error}\n")

    print(f"Wrote verified predictions and coefficients to {args.output_dir}")


if __name__ == "__main__":
    main()
