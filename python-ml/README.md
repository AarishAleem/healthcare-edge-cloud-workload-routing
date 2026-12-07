# Python experiments

## Dependencies

From the repository root:

```bash
python -m pip install -r requirements.txt
```

Packages used: NumPy, pandas, SciPy, and scikit-learn.

## Dataset generation

```bash
python python-ml/generate_dataset.py
```

Generates a synthetic healthcare edge–cloud dataset (default 8,000 samples, seed 42). The output path defaults to `synthetic_dataset.csv` in the current working directory.

## Baseline model evaluation

```bash
python python-ml/train_baselines.py datasets/synthetic_dataset.csv
```

Evaluates Decision Tree, Random Forest, and Logistic Regression using repeated stratified cross-validation and a held-out split. It writes `phase2_cv_summary.csv` to the current working directory.

**Interpretation warning:** the synthetic target label is produced by a queuing rule using edge CPU utilization, and CPU utilization is also included as a model feature. This label-feature circularity limits what the resulting scores can establish. The Python model evaluation is separate from Java simulation routing.

## Java simulation analysis

```bash
python python-ml/analyze_ifogsim_results.py results/ifogsim_results.csv
```

Computes per-policy means, standard deviations, and 95% confidence intervals, then performs paired t-tests and effect-size calculations for execution-time comparisons. The summary output is written to the current working directory.
