# Workload Routing for Healthcare Edge–Cloud Systems

A four-node comparative simulation of healthcare workload-routing policies.

This repository contains a Java simulation driver, Python synthetic-data and ML experiments, analysis scripts, experimental summaries, and the revised IEEE-style research paper.

## Compared routing policies

1. **Cloud-Only** — sends every task to the cloud.
2. **Edge-Only** — executes tasks at edge devices.
3. **Static Threshold** — applies a fixed task-size threshold for cloud offloading.
4. **AI Decision Tree (heuristic)** — a manually implemented Java heuristic for choosing an edge destination.

The Java experiment contains 25 seeds per policy (100 policy/seed result rows). The separate Python experiment evaluates Decision Tree, Random Forest, and Logistic Regression on a synthetic dataset.

## Repository structure

- `java-simulation/` — Java simulation source and setup instructions.
- `python-ml/` — synthetic-data generation, baseline model evaluation, and result analysis.
- `datasets/` — synthetic dataset and Python cross-validation summary.
- `results/` — raw Java simulation output and per-policy statistical summary.
- `docs/` — methodology and demonstration notes.
- `documentation/paper/` — IEEE-style paper source and PDF.

## Topology

| Node | MIPS | RAM | Busy power | Idle power | Uplink |
|---|---:|---:|---:|---:|---:|
| Edge 0 | 250 | 1024 MB | 16 W | 10 W | 50 ms |
| Edge 1 | 150 | 512 MB | 13 W | 8 W | 60 ms |
| Edge 2 | 350 | 2048 MB | 20 W | 12 W | 40 ms |
| Edge 3 | 200 | 1024 MB | 15 W | 9 W | 45 ms |
| Cloud | 1000 | 4096 MB | 100 W | 83.4 W | — |

## Requirements

- Java 17 and an external iFogSim2/CloudSim dependency project for the Java source.
- Python 3.9+.
- Python packages: NumPy, pandas, SciPy, scikit-learn.

Install Python packages with `python -m pip install -r requirements.txt`.

## Run Python experiments

```bash
python python-ml/generate_dataset.py
python python-ml/train_baselines.py datasets/synthetic_dataset.csv
python python-ml/analyze_ifogsim_results.py results/ifogsim_results.csv
```

The generator and analysis scripts write output files to the current working directory by default. Keep generated files separate from the tracked reference results.

## Run the Java simulation

See `java-simulation/README.md`. Configure the external iFogSim2/CloudSim dependency project, import the four files in `java-simulation/src/healthcare/sim/` with package name `healthcare.sim`, and run `healthcare.sim.HealthcareEdgeCloudSimulation`.

## Important implementation and interpretation notes

- The Java `AI Decision Tree (heuristic)` is **not** the trained Python Decision Tree and does not load the Python model.
- The Java driver initializes CloudSim and creates `FogDevice` objects, but workload queues, routing, timing, and energy calculations are implemented using custom simulation logic. It does **not** call `CloudSim.startSimulation()`.
- Energy values are model-based estimates, not physical measurements.
- The Python target label is generated using a queuing rule that includes CPU utilization, which is also a model feature. This label-feature circularity limits what high model scores establish.
- The average Java workload in the recorded results is approximately 3,227 tasks per run, above the initial 2,000-task target. Workload and latency assumptions need further validation with realistic traces and measured systems.
- The synthetic Python dataset/model experiment is separate from the Java simulation; the Java driver does not read the Python dataset.

## Included results

- `results/ifogsim_results.csv`: 100 rows, 4 policies × 25 seeds.
- `results/phase4_5_ifogsim_summary.csv`: means, standard deviations, and 95% confidence intervals.
- `datasets/phase2_cv_summary.csv`: results from the separate Python baseline experiment.

## Authors

Md Aarish Aleem and Chandra Prakash  
Vellore Institute of Technology (VIT)  
Supervisor: Dr. Sathiyamoorthy E.

## License

No open-source license has been assigned. All rights remain with the respective copyright holders unless a license is added.
