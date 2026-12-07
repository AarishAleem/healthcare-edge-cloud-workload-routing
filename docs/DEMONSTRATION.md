# Demonstration guide

Recommended order for an 8–10 minute project demonstration:

1. **Research problem and architecture** — explain why healthcare tasks may be processed at edge nodes or in the cloud.
2. **Topology** — open `FogTopologyUtils.java`; show four heterogeneous edge nodes and the cloud configuration.
3. **Workload generation** — open `TaskGenerator.java`; explain task attributes, arrival patterns, home-edge assignment, and seeded reproducibility.
4. **Routing strategies** — open `RoutingPolicies.java`; explain Cloud-Only, Edge-Only, Static Threshold, and the Java heuristic.
5. **Simulation driver** — open `HealthcareEdgeCloudSimulation.java`; show CloudSim initialization, device creation, policy list, seed loop, and CSV output.
6. **Execute** — run `healthcare.sim.HealthcareEdgeCloudSimulation` in the configured iFogSim2/Eclipse project.
7. **Raw output** — show `ifogsim_results.csv` and explain each metric column.
8. **Statistical analysis** — run `python python-ml/analyze_ifogsim_results.py results/ifogsim_results.csv` and show the generated summary.
9. **Separate ML experiment (optional)** — explain that `synthetic_dataset.csv` is used by the Python baseline experiment, not by the Java simulation.

## Be transparent about implementation boundaries

- The Java `AI Decision Tree (heuristic)` is not the trained Python Decision Tree.
- The Java driver initializes CloudSim and creates FogDevice objects, but uses custom/manual workload and metric calculations rather than `CloudSim.startSimulation()`.
- Energy figures are model-based estimates, not physical measurements.
- The Python synthetic-label construction uses CPU utilization both in the labeling rule and as a model feature; mention this when discussing ML metrics.
