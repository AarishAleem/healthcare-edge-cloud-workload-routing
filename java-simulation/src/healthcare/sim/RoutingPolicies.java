package healthcare.sim;

import healthcare.sim.TaskGenerator.Task;

/**
 * The four routing policies compared in the paper, extended to the Phase 3
 * multi-edge topology. Each policy inspects the current queue backlog on
 * each device (a live, emergent utilization estimate -- not a pre-assigned
 * synthetic value as in the Phase 1 dataset) and returns a destination:
 * DEST_CLOUD, or an edge node index (0..numEdgeNodes-1).
 */
public class RoutingPolicies {

    public static final int DEST_CLOUD = -1;

    /** Tracks, per device, the simulated time at which it becomes free next
     * (a simple FCFS work-conserving queue) -- this is what makes edge load
     * a genuine emergent property of the simulation rather than a synthetic
     * input column. */
    public static class QueueState {
        public final double[] edgeBusyUntil;
        public double cloudBusyUntil;
        public final long[] edgeMips;
        public final double[] edgeUplinkMs;
        public final long cloudMips;

        public QueueState(int numEdgeNodes) {
            edgeBusyUntil = new double[numEdgeNodes];
            edgeMips = FogTopologyUtils.EDGE_MIPS;
            edgeUplinkMs = FogTopologyUtils.EDGE_UPLINK_MS;
            cloudMips = FogTopologyUtils.CLOUD_MIPS;
        }

        /** Backlog-based utilization estimate for an edge node at time t,
         * expressed 0-100%, saturating once backlog exceeds ~1 average
         * service time (mirrors the M/M/1 utilization used in Phase 1). */
        public double edgeUtilizationEstimate(int edgeIdx, double t, double avgServiceMs) {
            double backlogMs = Math.max(0.0, edgeBusyUntil[edgeIdx] - t);
            return 100.0 * Math.min(1.0, backlogMs / Math.max(avgServiceMs, 1e-6));
        }
    }

    public interface RoutingPolicy {
        String name();
        int selectDestination(Task task, QueueState state, double avgServiceMs);
    }

    public static class CloudOnlyPolicy implements RoutingPolicy {
        public String name() { return "Cloud-Only"; }
        public int selectDestination(Task task, QueueState state, double avgServiceMs) {
            return DEST_CLOUD;
        }
    }

    /** Never offloads to cloud; always uses the task's home/attached edge
     * gateway, regardless of that node's current load. */
    public static class EdgeOnlyPolicy implements RoutingPolicy {
        public String name() { return "Edge-Only"; }
        public int selectDestination(Task task, QueueState state, double avgServiceMs) {
            return task.homeEdgeIndex;
        }
    }

    /** Static Threshold baseline: task size alone decides Edge vs Cloud
     * (matches the paper's original >1MB rule); when routed to edge, always
     * uses the home/attached gateway (no cross-node load awareness). */
    public static class StaticThresholdPolicy implements RoutingPolicy {
        private static final double THRESHOLD_MB = 1.0;
        public String name() { return "Static Threshold"; }
        public int selectDestination(Task task, QueueState state, double avgServiceMs) {
            if (task.sizeMB > THRESHOLD_MB) return DEST_CLOUD;
            return task.homeEdgeIndex;
        }
    }

    /**
     * AI policy (heuristic approximation of the Phase 2 Decision Tree,
     * generalized to multi-edge selection -- see the caveat in the
     * accompanying notes: the literal trained tree was never fit on a
     * multi-edge-choice problem, so this reimplements its underlying logic
     * -- read live state, prefer the option that meets the deadline with
     * lowest projected latency -- rather than porting fixed thresholds).
     *
     * For every edge node, projects total latency = queue backlog + network
     * uplink + service time; picks the edge node with the lowest projected
     * latency. If even the best edge option would miss the task's deadline,
     * routes to cloud instead.
     */
    public static class AIHeuristicPolicy implements RoutingPolicy {
        public String name() { return "AI Decision Tree (heuristic)"; }

        public int selectDestination(Task task, QueueState state, double avgServiceMs) {
            int bestEdge = -1;
            double bestProjectedLatency = Double.MAX_VALUE;

            for (int i = 0; i < state.edgeBusyUntil.length; i++) {
                double serviceMs = serviceTimeMs(task.sizeMB, state.edgeMips[i]);
                double backlogMs = Math.max(0.0, state.edgeBusyUntil[i] - task.arrivalTimeSec * 1000.0);
                double projected = backlogMs + serviceMs + state.edgeUplinkMs[i] * 0.05; // small control-plane overhead, not full round trip
                if (projected < bestProjectedLatency) {
                    bestProjectedLatency = projected;
                    bestEdge = i;
                }
            }

            if (bestEdge >= 0 && bestProjectedLatency <= task.maxLatencyMs) {
                return bestEdge;
            }
            return DEST_CLOUD;
        }
    }

    /** Service time model shared by all policies: base cost + size-dependent
     * cost, scaled inversely by device MIPS relative to a 250-MIPS reference
     * (the paper's original single-edge spec). */
    public static double serviceTimeMs(double sizeMB, long deviceMips) {
        double referenceMips = 250.0;
        double baseMs = 8.0;
        double perMbMs = 6.0;
        double raw = baseMs + perMbMs * sizeMB;
        return raw * (referenceMips / Math.max(deviceMips, 1));
    }
}
