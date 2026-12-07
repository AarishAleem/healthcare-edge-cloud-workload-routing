# Methodology and experiment notes

## System configuration

The Java simulation represents four heterogeneous edge nodes and one cloud node. Their configured MIPS, RAM, busy/idle power, and edge uplink latency values are listed in the root README.

## Workload and policies

The Java `TaskGenerator` creates a simulated 24-hour workload using seeded random generation. The main driver executes four routing policies across 25 seeds each. The raw results contain 100 rows in total.

The policies are Cloud-Only, Edge-Only, Static Threshold, and AI Decision Tree (heuristic). The last policy is a custom heuristic in Java, not the trained Python Decision Tree model.

## Metrics

The result CSV records:

- `exec_time_s`: simulated overall execution time in seconds.
- `cloud_energy_Ws`, `edge_energy_Ws`: model-estimated energy in watt-seconds.
- `p95_latency_ms`: 95th-percentile latency in milliseconds.
- `deadline_violation_rate`: fraction of tasks exceeding their modeled deadline.
- `cloud_offload_pct`: percentage of tasks routed to cloud.
- `throughput_tasks_per_sec`: tasks per second.

## Analysis

`analyze_ifogsim_results.py` calculates per-policy mean, sample standard deviation, and 95% t-based confidence intervals across seeds. It also runs paired t-tests and calculates a pooled-standard-deviation effect size for execution-time comparisons. Statistical significance should be distinguished from practical importance; near-identical execution-time means do not imply a useful real-world speedup.

## Separate Python ML experiment

`generate_dataset.py` and `train_baselines.py` constitute a separate experiment. The synthetic dataset is not consumed by the Java simulation. Since the target is constructed using a queuing expression that includes `phi_E_cpu_pct`, and that variable is also a feature, the model results are subject to label-feature circularity.

## Limitations

The Java driver does not use CloudSim's native event execution loop. Energy is estimated from configured power values and simulation calculations, not measured on hardware. Workload assumptions and modeled latency should be validated against realistic traces and physical deployments before making operational claims.
