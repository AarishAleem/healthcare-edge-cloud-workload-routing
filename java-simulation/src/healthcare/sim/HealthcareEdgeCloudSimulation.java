package healthcare.sim;

import java.io.FileWriter;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.cloudbus.cloudsim.core.CloudSim;
import org.fog.entities.FogDevice;

import healthcare.sim.RoutingPolicies.AIHeuristicPolicy;
import healthcare.sim.RoutingPolicies.CloudOnlyPolicy;
import healthcare.sim.RoutingPolicies.EdgeOnlyPolicy;
import healthcare.sim.RoutingPolicies.QueueState;
import healthcare.sim.RoutingPolicies.RoutingPolicy;
import healthcare.sim.RoutingPolicies.StaticThresholdPolicy;
import healthcare.sim.TaskGenerator.Task;

/**
 * Phase 3 driver: builds the multi-edge topology, runs all four routing
 * policies across NUM_SEEDS independent simulated days each (Phase 4:
 * 20-30 seeds instead of the original 10), and logs REAL per-run metrics
 * (Phase 5: execution time, cloud/edge energy, P95 latency, deadline
 * violation rate, cloud-offload percentage, throughput) to a CSV.
 *
 * All timing/backlog quantities inside the simulation loop are in
 * MILLISECONDS; Task.arrivalTimeSec is in seconds and is converted to ms
 * at first use below. Statistics (mean/SD/95% CI/effect size) across seeds
 * are intentionally NOT computed here -- run analyze_ifogsim_results.py on
 * the output CSV, so the same tested stats code from Phase 2 is reused
 * instead of re-implementing it in Java.
 *
 * IMPORTANT: this could not be compiled against a real iFogSim/CloudSim jar
 * in the environment it was written in. If a class/constructor doesn't
 * match your installed version, share the compiler error.
 */
public class HealthcareEdgeCloudSimulation {

    private static final int NUM_EDGE_NODES = 4;
    private static final int TARGET_TASKS_PER_DAY = 2000;
    private static final int NUM_SEEDS = 25; // Phase 4: within the requested 20-30 range
    private static final String OUTPUT_CSV = "ifogsim_results.csv";

    public static void main(String[] args) {
        try {
            // Bootstrap CloudSim -- required before FogDevice/PowerHost objects
            // can be created, even though we drive the actual event loop
            // ourselves below rather than calling CloudSim.startSimulation().
            int numUsers = 1;
            CloudSim.init(numUsers, java.util.Calendar.getInstance(), false);

            FogDevice cloud = FogTopologyUtils.createCloud();
            List<FogDevice> edgeDevices = FogTopologyUtils.createEdgeNodes();

            List<RoutingPolicy> policies = Arrays.asList(
                    (RoutingPolicy) new CloudOnlyPolicy(),
                    new EdgeOnlyPolicy(),
                    new StaticThresholdPolicy(),
                    new AIHeuristicPolicy());

            PrintWriter csv = new PrintWriter(new FileWriter(OUTPUT_CSV));
            csv.println("policy,seed,num_tasks,exec_time_s,cloud_energy_Ws,edge_energy_Ws,"
                    + "p95_latency_ms,deadline_violation_rate,cloud_offload_pct,throughput_tasks_per_sec");

            double avgServiceMs = averageServiceTimeMs();

            for (RoutingPolicy policy : policies) {
                System.out.println("Running policy: " + policy.name());
                for (long seed = 1; seed <= NUM_SEEDS; seed++) {
                    RunResult r = runOneSimulatedDay(policy, cloud, edgeDevices, seed, avgServiceMs);
                    csv.println(String.join(",",
                            policy.name().replace(",", ";"),
                            String.valueOf(seed),
                            String.valueOf(r.numTasks),
                            String.format("%.4f", r.execTimeSec),
                            String.format("%.4f", r.cloudEnergyWs),
                            String.format("%.4f", r.edgeEnergyWs),
                            String.format("%.4f", r.p95LatencyMs),
                            String.format("%.4f", r.deadlineViolationRate),
                            String.format("%.4f", r.cloudOffloadPct),
                            String.format("%.4f", r.throughputTasksPerSec)));
                }
            }

            csv.close();
            System.out.println("Done. Results written to " + OUTPUT_CSV);
            System.out.println("Run: python3 analyze_ifogsim_results.py " + OUTPUT_CSV);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static double averageServiceTimeMs() {
        // Rough average across category sizes at the reference 250-MIPS node,
        // used only as a normalization constant for the (optional) utilization
        // estimate helper in QueueState; core routing decisions don't depend on it.
        double[] sizes = {0.27, 1.1, 0.27, 0.27, 2.75, 27.5};
        double sum = 0;
        for (double s : sizes) sum += RoutingPolicies.serviceTimeMs(s, 250);
        return sum / sizes.length;
    }

    private static class RunResult {
        int numTasks;
        double execTimeSec;
        double cloudEnergyWs;
        double edgeEnergyWs;
        double p95LatencyMs;
        double deadlineViolationRate;
        double cloudOffloadPct;
        double throughputTasksPerSec;
    }

    private static RunResult runOneSimulatedDay(RoutingPolicy policy, FogDevice cloud,
            List<FogDevice> edgeDevices, long seed, double avgServiceMs) {

        List<Task> tasks = TaskGenerator.generate(TARGET_TASKS_PER_DAY, NUM_EDGE_NODES, seed);
        QueueState state = new QueueState(NUM_EDGE_NODES);

        double cloudEnergyWs = 0.0;
        double[] edgeEnergyWs = new double[NUM_EDGE_NODES];
        List<Double> latenciesMs = new ArrayList<Double>();
        int violations = 0;
        int cloudCount = 0;

        for (Task task : tasks) {
            double arrivalMs = task.arrivalTimeSec * 1000.0;
            int dest = policy.selectDestination(task, state, avgServiceMs);

            double serviceMs, startMs, finishMs, networkMs, totalLatencyMs;

            if (dest == RoutingPolicies.DEST_CLOUD) {
                serviceMs = RoutingPolicies.serviceTimeMs(task.sizeMB, state.cloudMips);
                startMs = Math.max(arrivalMs, state.cloudBusyUntil);
                finishMs = startMs + serviceMs;
                state.cloudBusyUntil = finishMs;
                networkMs = state.edgeUplinkMs[task.homeEdgeIndex]; // home gateway's uplink to cloud
                totalLatencyMs = (startMs - arrivalMs) + serviceMs + networkMs;
                cloudEnergyWs += (serviceMs / 1000.0) * FogTopologyUtils.instantPowerWatts(cloud, 1.0);
                cloudCount++;
            } else {
                serviceMs = RoutingPolicies.serviceTimeMs(task.sizeMB, state.edgeMips[dest]);
                startMs = Math.max(arrivalMs, state.edgeBusyUntil[dest]);
                finishMs = startMs + serviceMs;
                state.edgeBusyUntil[dest] = finishMs;
                networkMs = 2.0; // negligible local-network overhead within the same ward
                totalLatencyMs = (startMs - arrivalMs) + serviceMs + networkMs;
                edgeEnergyWs[dest] += (serviceMs / 1000.0) * FogTopologyUtils.instantPowerWatts(edgeDevices.get(dest), 1.0);
            }

            latenciesMs.add(totalLatencyMs);
            if (totalLatencyMs > task.maxLatencyMs) violations++;
        }

        double makespanMs = state.cloudBusyUntil;
        for (double busy : state.edgeBusyUntil) makespanMs = Math.max(makespanMs, busy);

        RunResult r = new RunResult();
        r.numTasks = tasks.size();
        r.execTimeSec = makespanMs / 1000.0;
        r.cloudEnergyWs = cloudEnergyWs;
        r.edgeEnergyWs = sum(edgeEnergyWs);
        r.p95LatencyMs = percentile(latenciesMs, 95.0);
        r.deadlineViolationRate = tasks.isEmpty() ? 0.0 : (double) violations / tasks.size();
        r.cloudOffloadPct = tasks.isEmpty() ? 0.0 : 100.0 * cloudCount / tasks.size();
        r.throughputTasksPerSec = r.execTimeSec > 0 ? tasks.size() / r.execTimeSec : 0.0;
        return r;
    }

    private static double sum(double[] arr) {
        double s = 0;
        for (double v : arr) s += v;
        return s;
    }

    private static double percentile(List<Double> values, double p) {
        if (values.isEmpty()) return 0.0;
        List<Double> sorted = new ArrayList<Double>(values);
        java.util.Collections.sort(sorted);
        int idx = (int) Math.ceil((p / 100.0) * sorted.size()) - 1;
        idx = Math.max(0, Math.min(sorted.size() - 1, idx));
        return sorted.get(idx);
    }
}
