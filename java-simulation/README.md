# Java workload-routing simulation

## Source files

All source files use package `healthcare.sim`:

- `HealthcareEdgeCloudSimulation.java` — main driver; initializes CloudSim, creates topology objects, executes four policies over 25 seeds, and writes a CSV.
- `FogTopologyUtils.java` — creates four heterogeneous edge `FogDevice` objects and a cloud `FogDevice`.
- `TaskGenerator.java` — generates the synthetic 24-hour Java workload and task attributes.
- `RoutingPolicies.java` — implements Cloud-Only, Edge-Only, Static Threshold, and the AI heuristic policies.

## Dependency setup

The source imports classes from iFogSim2/CloudSim, including `org.cloudbus.cloudsim.*` and `org.fog.*`. External framework dependencies are not copied into this repository.

1. Obtain the iFogSim2 source/dependency project from its official distribution.
2. Import that project into Eclipse or configure its libraries in your build system.
3. Add this repository's `src/healthcare/sim/` source files to the iFogSim2 project's source tree, preserving package names.
4. Use JDK 17 and build the project.
5. Run `healthcare.sim.HealthcareEdgeCloudSimulation`.

The exact library setup can differ between iFogSim2 distributions. Use the libraries and build configuration supplied with your iFogSim2 version; do not add arbitrary CloudSim jars on top of an existing dependency set.

## Output

The main class writes `ifogsim_results.csv` in the process working directory. The CSV contains one row per policy and seed, with execution time, estimated cloud/edge energy, P95 latency, deadline violation rate, cloud offload percentage, and throughput.

## Implementation scope

CloudSim is initialized and `FogDevice` objects are created, but task queues, routing, timing, and energy calculations are performed by custom simulation logic. The current driver does not call `CloudSim.startSimulation()`. The AI-labeled Java policy is a hand-coded heuristic and does not load the trained Python Decision Tree.
