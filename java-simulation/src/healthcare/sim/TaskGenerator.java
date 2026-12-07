package healthcare.sim;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Generates a stream of healthcare IoT tasks over a simulated 24-hour window,
 * using the same six task categories and proportions as the Phase 1 Python
 * dataset generator, and the same double-Gaussian shift-change/afternoon
 * arrival-intensity shape. Unlike Phase 1 (where CPU utilization phi_E was a
 * synthetic column), here load emerges from the actual simulated queueing --
 * phi_E is now computed at simulation time from each device's real backlog,
 * not pre-assigned.
 */
public class TaskGenerator {

    public static class Task {
        public final int id;
        public final String category;
        public final String criticality;
        public final double arrivalTimeSec; // seconds since simulated day start
        public final double sizeMB;
        public final double maxLatencyMs;
        public final int homeEdgeIndex; // which edge gateway this device is physically attached to

        Task(int id, String category, String criticality, double arrivalTimeSec,
             double sizeMB, double maxLatencyMs, int homeEdgeIndex) {
            this.id = id;
            this.category = category;
            this.criticality = criticality;
            this.arrivalTimeSec = arrivalTimeSec;
            this.sizeMB = sizeMB;
            this.maxLatencyMs = maxLatencyMs;
            this.homeEdgeIndex = homeEdgeIndex;
        }
    }

    private static final String[] NAMES = {
            "EmergencyAlert", "ECGMonitoring", "HeartRateMonitoring",
            "BloodPressureMonitoring", "LaboratoryResults", "MedicalImaging"};
    private static final String[] CRIT = {
            "Critical", "High", "Medium", "Medium", "Low", "Low"};
    private static final double[] MAX_LATENCY_MS = {100, 150, 500, 500, 2000, 5000};
    private static final double[] PROPORTION = {0.045, 0.238, 0.294, 0.211, 0.108, 0.104};
    private static final double[] SIZE_MIN_MB = {0.05, 0.2, 0.05, 0.05, 0.5, 5.0};
    private static final double[] SIZE_MAX_MB = {0.5, 2.0, 0.5, 0.5, 5.0, 50.0};

    private static final double SECONDS_PER_DAY = 86400.0;

    /** Double-Gaussian intensity multiplier peaking at ~08:00 and ~15:00,
     * matching Phase 1's phi_E shape (returns a value in roughly [0,1]). */
    private static double intensity(double hourOfDay) {
        double morning = Math.exp(-0.5 * Math.pow((hourOfDay - 8.0) / 2.2, 2));
        double afternoon = Math.exp(-0.5 * Math.pow((hourOfDay - 15.0) / 2.2, 2));
        return Math.min(1.0, morning + afternoon);
    }

    /**
     * Generates tasks via a non-homogeneous Poisson arrival process
     * (thinning method), targeting approximately targetTaskCount tasks
     * across the simulated day, and assigns each a random "home" edge node
     * (its physically attached ward gateway).
     */
    public static List<Task> generate(int targetTaskCount, int numEdgeNodes, long seed) {
        Random rng = new Random(seed);
        List<Task> tasks = new ArrayList<Task>();

        // Calibrate base rate so the expected total roughly matches targetTaskCount.
        // Average intensity over 24h for this double-Gaussian shape is ~0.24.
        double avgIntensity = 0.24;
        double baseRatePerSec = targetTaskCount / (SECONDS_PER_DAY * (0.3 + 2.5 * avgIntensity));
        double lambdaMax = baseRatePerSec * (0.3 + 2.5 * 1.0); // upper bound for thinning

        double t = 0.0;
        int id = 0;
        while (t < SECONDS_PER_DAY) {
            double u1 = rng.nextDouble();
            double interArrival = -Math.log(1 - u1) / Math.max(lambdaMax, 1e-9);
            t += interArrival;
            if (t >= SECONDS_PER_DAY) break;

            double hourOfDay = (t / 3600.0) % 24.0;
            double localRate = baseRatePerSec * (0.3 + 2.5 * intensity(hourOfDay));
            double acceptProb = localRate / lambdaMax;
            if (rng.nextDouble() > acceptProb) continue; // thinning: reject this candidate arrival

            int catIdx = sampleCategory(rng);
            double size = SIZE_MIN_MB[catIdx] + rng.nextDouble() * (SIZE_MAX_MB[catIdx] - SIZE_MIN_MB[catIdx]);
            int homeEdge = rng.nextInt(numEdgeNodes);

            tasks.add(new Task(id++, NAMES[catIdx], CRIT[catIdx], t, size,
                    MAX_LATENCY_MS[catIdx], homeEdge));
        }
        return tasks;
    }

    private static int sampleCategory(Random rng) {
        double u = rng.nextDouble();
        double cumulative = 0.0;
        for (int i = 0; i < PROPORTION.length; i++) {
            cumulative += PROPORTION[i];
            if (u <= cumulative) return i;
        }
        return PROPORTION.length - 1;
    }
}
