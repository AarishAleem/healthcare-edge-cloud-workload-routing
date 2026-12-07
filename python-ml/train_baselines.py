"""
Phase 2 — Baseline comparison: Decision Tree vs. Random Forest vs. Logistic
Regression on the Phase 1 synthetic dataset.

Addresses the reviewer's W6 (insufficient statistical reporting) by using
RepeatedStratifiedKFold (5 splits x 6 repeats = 30 folds, matching the
"20-30 seeds" the review asked for) and reporting mean +/- SD and a 95%
confidence interval for every metric, not just a point estimate.

Also reports:
  - held-out 80/20 stratified test-set metrics (comparable to the original
    paper's Table III/IV) for each model,
  - Gini feature importance for the two tree-based models,
  - a plain-language note on the label-circularity caveat, since phi_E's
    dominance here is expected given how Phase 1 generated the labels.

Usage: python3 train_baselines.py synthetic_dataset.csv
"""

import sys
import numpy as np
import pandas as pd
from scipy import stats
from sklearn.model_selection import RepeatedStratifiedKFold, train_test_split
from sklearn.tree import DecisionTreeClassifier
from sklearn.ensemble import RandomForestClassifier
from sklearn.linear_model import LogisticRegression
from sklearn.preprocessing import StandardScaler
from sklearn.metrics import (accuracy_score, roc_auc_score, f1_score,
                              precision_score, recall_score, confusion_matrix)

FEATURES = ["phi_E_cpu_pct", "delta_network_ms", "m_E_memory_mb",
            "L_max_latency_ms", "s_task_size_mb"]
TARGET = "label"

N_SPLITS = 5
N_REPEATS = 6  # 5 x 6 = 30 folds total, matching the "20-30 seeds" request
RANDOM_STATE = 42


def build_models():
    return {
        "Decision Tree (depth=5)": DecisionTreeClassifier(
            max_depth=5, min_samples_split=10, criterion="gini",
            random_state=RANDOM_STATE),
        "Random Forest (100 trees)": RandomForestClassifier(
            n_estimators=100, max_depth=8, min_samples_split=10,
            random_state=RANDOM_STATE, n_jobs=-1),
        "Logistic Regression": LogisticRegression(
            max_iter=2000, random_state=RANDOM_STATE),
    }


def mean_ci(values, confidence=0.95):
    values = np.asarray(values, dtype=float)
    n = len(values)
    mean = values.mean()
    sd = values.std(ddof=1)
    if n > 1:
        se = sd / np.sqrt(n)
        h = se * stats.t.ppf((1 + confidence) / 2.0, n - 1)
    else:
        h = 0.0
    return mean, sd, (mean - h, mean + h)


def repeated_cv_evaluation(X, y, models):
    rskf = RepeatedStratifiedKFold(n_splits=N_SPLITS, n_repeats=N_REPEATS,
                                    random_state=RANDOM_STATE)
    results = {name: {"accuracy": [], "auc": [], "f1": []} for name in models}

    for name, model in models.items():
        needs_scaling = isinstance(model, LogisticRegression)
        for train_idx, test_idx in rskf.split(X, y):
            X_train, X_test = X.iloc[train_idx], X.iloc[test_idx]
            y_train, y_test = y.iloc[train_idx], y.iloc[test_idx]

            if needs_scaling:
                scaler = StandardScaler()
                X_train_s = scaler.fit_transform(X_train)
                X_test_s = scaler.transform(X_test)
            else:
                X_train_s, X_test_s = X_train, X_test

            m = model.__class__(**model.get_params())
            m.fit(X_train_s, y_train)
            pred = m.predict(X_test_s)
            proba = m.predict_proba(X_test_s)[:, 1]

            results[name]["accuracy"].append(accuracy_score(y_test, pred))
            results[name]["auc"].append(roc_auc_score(y_test, proba))
            results[name]["f1"].append(f1_score(y_test, pred))

    return results


def holdout_evaluation(X, y, models):
    X_train, X_test, y_train, y_test = train_test_split(
        X, y, test_size=0.20, stratify=y, random_state=RANDOM_STATE)

    holdout = {}
    for name, model in models.items():
        needs_scaling = isinstance(model, LogisticRegression)
        if needs_scaling:
            scaler = StandardScaler()
            X_train_s = scaler.fit_transform(X_train)
            X_test_s = scaler.transform(X_test)
        else:
            X_train_s, X_test_s = X_train, X_test

        model.fit(X_train_s, y_train)
        pred = model.predict(X_test_s)
        proba = model.predict_proba(X_test_s)[:, 1]

        holdout[name] = {
            "accuracy": accuracy_score(y_test, pred),
            "auc": roc_auc_score(y_test, proba),
            "f1": f1_score(y_test, pred),
            "precision": precision_score(y_test, pred),
            "recall": recall_score(y_test, pred),
            "confusion_matrix": confusion_matrix(y_test, pred),
        }
        if hasattr(model, "feature_importances_"):
            holdout[name]["feature_importance"] = dict(
                zip(FEATURES, model.feature_importances_))

    return holdout


def cohens_d(a, b):
    a, b = np.asarray(a), np.asarray(b)
    n1, n2 = len(a), len(b)
    pooled_sd = np.sqrt(((n1 - 1) * a.std(ddof=1) ** 2 +
                         (n2 - 1) * b.std(ddof=1) ** 2) / (n1 + n2 - 2))
    return (a.mean() - b.mean()) / pooled_sd if pooled_sd > 0 else float("nan")


def main(csv_path="synthetic_dataset.csv"):
    df = pd.read_csv(csv_path)
    X, y = df[FEATURES], df[TARGET]

    models = build_models()

    print(f"Dataset: {len(df)} samples, {y.mean()*100:.1f}% Cloud / "
          f"{(1-y.mean())*100:.1f}% Edge\n")

    print(f"--- Repeated Stratified {N_SPLITS}-Fold CV "
          f"({N_SPLITS} x {N_REPEATS} = {N_SPLITS*N_REPEATS} folds) ---\n")
    cv_results = repeated_cv_evaluation(X, y, models)

    summary_rows = []
    for name in models:
        row = {"Model": name}
        for metric in ["accuracy", "auc", "f1"]:
            mean, sd, ci = mean_ci(cv_results[name][metric])
            row[f"{metric}_mean"] = mean
            row[f"{metric}_sd"] = sd
            row[f"{metric}_ci_low"] = ci[0]
            row[f"{metric}_ci_high"] = ci[1]
        summary_rows.append(row)

    summary_df = pd.DataFrame(summary_rows)
    pd.set_option("display.float_format", lambda x: f"{x:.4f}")
    print(summary_df.to_string(index=False))
    summary_df.to_csv("phase2_cv_summary.csv", index=False)

    # Effect size: Decision Tree vs Random Forest, and DT vs Logistic Regression
    dt_acc = cv_results["Decision Tree (depth=5)"]["accuracy"]
    rf_acc = cv_results["Random Forest (100 trees)"]["accuracy"]
    lr_acc = cv_results["Logistic Regression"]["accuracy"]
    print(f"\nEffect size (Cohen's d), accuracy, DT vs RF: {cohens_d(dt_acc, rf_acc):.3f}")
    print(f"Effect size (Cohen's d), accuracy, DT vs LogReg: {cohens_d(dt_acc, lr_acc):.3f}")
    t_stat, p_val = stats.ttest_rel(dt_acc, rf_acc)
    print(f"Paired t-test, DT vs RF accuracy (across folds): t={t_stat:.3f}, p={p_val:.4f}")

    print("\n--- Held-out 80/20 Stratified Test Set ---\n")
    holdout = holdout_evaluation(X, y, build_models())
    for name, res in holdout.items():
        print(f"{name}:")
        print(f"  Accuracy={res['accuracy']:.4f}  AUC={res['auc']:.4f}  "
              f"F1={res['f1']:.4f}  Precision={res['precision']:.4f}  "
              f"Recall={res['recall']:.4f}")
        print(f"  Confusion matrix [[TN,FP],[FN,TP]]:\n{res['confusion_matrix']}")
        if "feature_importance" in res:
            fi = sorted(res["feature_importance"].items(),
                        key=lambda kv: -kv[1])
            print("  Feature importance (Gini):",
                  ", ".join(f"{k}={v:.3f}" for k, v in fi))
        print()

    print("NOTE on label circularity: phi_E_cpu_pct parameterizes the Phase 1 "
          "labeling rule (M/M/1 wait time) as well as being a model feature "
          "here. Its high importance below is expected given how labels were "
          "constructed (see paper Section VI-A/VI-B) -- read it as a "
          "recovery check, not an independent discovery.")


if __name__ == "__main__":
    csv_path = sys.argv[1] if len(sys.argv) > 1 else "synthetic_dataset.csv"
    main(csv_path)
