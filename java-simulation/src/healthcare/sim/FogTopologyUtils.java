package healthcare.sim;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;

import org.cloudbus.cloudsim.Host;
import org.cloudbus.cloudsim.Pe;
import org.cloudbus.cloudsim.Storage;
import org.cloudbus.cloudsim.power.PowerHost;
import org.cloudbus.cloudsim.provisioners.BwProvisionerOverbooking;
import org.cloudbus.cloudsim.provisioners.PeProvisionerOverbooking;
import org.cloudbus.cloudsim.provisioners.RamProvisionerSimple;

import org.fog.entities.FogDevice;
import org.fog.entities.FogDeviceCharacteristics;
import org.fog.policy.AppModuleAllocationPolicy;
import org.fog.scheduler.StreamOperatorScheduler;
import org.fog.utils.FogLinearPowerModel;
import org.fog.utils.FogUtils;

/**
 * Builds the healthcare edge-cloud topology for Phase 3: one cloud datacenter
 * and N heterogeneous edge gateway nodes (varying MIPS, RAM, and power
 * profile), using genuine iFogSim/CloudSim device classes.
 *
 * This follows the classic iFogSim "DCNS" tutorial pattern for
 * createFogDevice(). Written without access to a compiled iFogSim/CloudSim
 * jar in this environment -- if a method signature doesn't match your
 * installed version, share the compiler error and it's a quick fix.
 */
public class FogTopologyUtils {

    /** Cloud datacenter spec, matching the paper's single-node figures. */
    public static final long CLOUD_MIPS = 1000;
    public static final int CLOUD_RAM = 4096;
    public static final double CLOUD_BUSY_POWER = 100.0;
    public static final double CLOUD_IDLE_POWER = 83.4; // standard CloudSim textbook figures

    /**
     * Heterogeneous edge node specs (Phase 3 requirement): MIPS, RAM (MB),
     * busy power (W), idle power (W), uplink latency to cloud (ms).
     * Node 0 matches the paper's original single-edge spec (250 MIPS / 1GB /
     * 16W-10W); nodes 1-3 are added to create genuine heterogeneity.
     */
    public static final long[] EDGE_MIPS        = {250, 150, 350, 200};
    public static final int[]  EDGE_RAM         = {1024, 512, 2048, 1024};
    public static final double[] EDGE_BUSY_POWER = {16.0, 13.0, 20.0, 15.0};
    public static final double[] EDGE_IDLE_POWER = {10.0, 8.0, 12.0, 9.0};
    public static final double[] EDGE_UPLINK_MS  = {50.0, 60.0, 40.0, 45.0}; // heterogeneous network paths

    public static FogDevice createFogDevice(String nodeName, long mips, int ram,
            long upBw, long downBw, int level, double ratePerMips,
            double busyPower, double idlePower) {

        List<Pe> peList = new ArrayList<Pe>();
        peList.add(new Pe(0, new PeProvisionerOverbooking(mips)));

        int hostId = FogUtils.generateEntityId();
        long storage = 1_000_000;
        int bw = 10_000;

        PowerHost host = new PowerHost(
                hostId,
                new RamProvisionerSimple(ram),
                new BwProvisionerOverbooking(bw),
                storage,
                peList,
                new StreamOperatorScheduler(peList),
                new FogLinearPowerModel(busyPower, idlePower)
        );

        List<Host> hostList = new ArrayList<Host>();
        hostList.add(host);

        String arch = "x86";
        String os = "Linux";
        String vmm = "Xen";
        double timeZone = 10.0;
        double costPerSec = 3.0;
        double costPerMem = 0.05;
        double costPerStorage = 0.001;
        double costPerBw = 0.0;
        LinkedList<Storage> storageList = new LinkedList<Storage>();

        FogDeviceCharacteristics characteristics = new FogDeviceCharacteristics(
                arch, os, vmm, host, timeZone, costPerSec, costPerMem,
                costPerStorage, costPerBw);

        FogDevice fogDevice = null;
        try {
            fogDevice = new FogDevice(nodeName, characteristics,
                    new AppModuleAllocationPolicy(hostList), storageList,
                    10, upBw, downBw, 0, ratePerMips);
        } catch (Exception e) {
            e.printStackTrace();
        }

        if (fogDevice != null) {
            fogDevice.setLevel(level);
        }
        return fogDevice;
    }

    /** Builds the cloud device. */
    public static FogDevice createCloud() {
        return createFogDevice("cloud", CLOUD_MIPS, CLOUD_RAM,
                100000, 10000, 0, 0.01, CLOUD_BUSY_POWER, CLOUD_IDLE_POWER);
    }

    /** Builds all edge gateway devices (Phase 3: N heterogeneous nodes). */
    public static List<FogDevice> createEdgeNodes() {
        List<FogDevice> edges = new ArrayList<FogDevice>();
        for (int i = 0; i < EDGE_MIPS.length; i++) {
            FogDevice d = createFogDevice("edge-" + i, EDGE_MIPS[i], EDGE_RAM[i],
                    10000, 10000, 1, 0.0, EDGE_BUSY_POWER[i], EDGE_IDLE_POWER[i]);
            edges.add(d);
        }
        return edges;
    }

    /** Instantaneous power (Watts) of an edge/cloud host at a given
     * utilization fraction (0..1), read from its FogLinearPowerModel. */
    public static double instantPowerWatts(FogDevice device, double utilization) {
        try {
            PowerHost host = (PowerHost) device.getHost();
            return host.getPowerModel().getPower(Math.max(0.0, Math.min(1.0, utilization)));
        } catch (Exception e) {
            return 0.0;
        }
    }
}
