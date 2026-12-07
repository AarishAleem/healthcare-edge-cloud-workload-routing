"""
Phase 4/5 analyzer for ifogsim_results.csv (produced by
HealthcareEdgeCloudSimulation.java).

Computes, per policy and per metric: mean, SD, 95% CI across seeds --
replacing the point-estimate-only reporting the reviewers flagged. Also runs
a paired t-test + Cohen's d for AI Decision Tree vs each baseline on
execution time, since every policy was run against the SAME per-seed task
stream (same seed -> same generated tasks in Java), so the comparison is
genuinely paired, exactly as in the original paper's methodology.

Usage: python3 analyze_ifogsim_results.py ifogsim_results.csv
"""

import sys
import numpy as np
import pandas as pd
from scipy import stats

METRICS = ["exec_time_s", "cloud_energy_Ws", "edge_energy_Ws",
           "p95_latency_ms", "deadline_violation_rate",
           "cloud_offload_pct", "throughput_tasks_per_sec"]


def mean_sd_ci(values, confidence=0.95):
    values = np.asarray(values, dtype=float)
    n = len(values)
    mean = values.mean()
    sd = values.std(ddof=1) if n > 1 else 0.0
    if n > 1:
        se = sd / np.sqrt(n)
        h = se * stats.t.ppf((1 + confidence) / 2.0, n - 1)
    else:
        h = 0.0
    return mean, sd, (mean - h, mean + h)


def cohens_d(a, b):
    a, b = np.asarray(a, dtype=float), np.asarray(b, dtype=float)
    n1, n2 = len(a), len(b)
    pooled_sd = np.sqrt(((n1 - 1) * a.std(ddof=1) ** 2 +
                         (n2 - 1) * b.std(ddof=1) ** 2) / (n1 + n2 - 2))
    return (a.mean() - b.mean()) / pooled_sd if pooled_sd > 0 else float("nan")


def main(csv_path="ifogsim_results.csv"):
    df = pd.read_csv(csv_path)
    policies = df["policy"].unique().tolist()

    print(f"Loaded {len(df)} rows across {len(policies)} policies "
          f"({df.groupby('policy').size().iloc[0]} seeds each)\n")

    summary_rows = []
    for policy in policies:
        sub = df[df["policy"] == policy]
        row = {"policy": policy}
        for metric in METRICS:
            mean, sd, ci = mean_sd_ci(sub[metric])
            row[f"{metric}_mean"] = mean
            row[f"{metric}_sd"] = sd
            row[f"{metric}_ci_low"] = ci[0]
            row[f"{metric}_ci_high"] = ci[1]
        summary_rows.append(row)

    summary_df = pd.DataFrame(summary_rows)
    pd.set_option("display.float_format", lambda x: f"{x:.4f}")
    print("--- Per-policy summary (mean, SD, 95% CI across seeds) ---\n")
    print(summary_df[["policy"] + [f"exec_time_s_{s}" for s in
                                    ["mean", "sd", "ci_low", "ci_high"]]].to_string(index=False))
    summary_df.to_csv("phase4_5_ifogsim_summary.csv", index=False)
    print("\nFull summary (all metrics) written to phase4_5_ifogsim_summary.csv")

    # Paired comparison: AI Decision Tree vs every baseline, on exec_time_s.
    # Valid because every policy ran against the identical per-seed task
    # stream (same seed -> same generated Java task list).
    ai_name = [p for p in policies if "AI" in p]
    if ai_name:
        ai_name = ai_name[0]
        ai_pivot = df[df["policy"] == ai_name].sort_values("seed")["exec_time_s"].values
        print(f"\n--- Paired comparison: {ai_name} vs. baselines (exec_time_s) ---\n")
        for policy in policies:
            if policy == ai_name:
                continue
            other = df[df["policy"] == policy].sort_values("seed")["exec_time_s"].values
            if len(other) != len(ai_pivot):
                print(f"{policy}: skipped (seed count mismatch, not paired)")
                continue
            t_stat, p_val = stats.ttest_rel(ai_pivot, other)
            d = cohens_d(ai_pivot, other)
            pct_diff = 100 * (other.mean() - ai_pivot.mean()) / other.mean()
            print(f"{policy}: {ai_name} is {pct_diff:.1f}% faster on average "
                  f"(t={t_stat:.3f}, p={p_val:.4f}, Cohen's d={d:.3f})")


if __name__ == "__main__":
    csv_path = sys.argv[1] if len(sys.argv) > 1 else "ifogsim_results.csv"
    main(csv_path)
