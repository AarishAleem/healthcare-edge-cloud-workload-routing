"""
Phase 1 — Synthetic healthcare edge-cloud workload dataset generator.

Reproduces the generative model described in the paper (Section IV-A) and
scales it from 1,000 to N_SAMPLES (default 8,000) records with the same
task-category composition, CPU/delay/memory distributions, and M/M/1-based
labeling rule.

KNOWN LIMITATION (unchanged from the original 1,000-sample version, and
flagged in the paper's Discussion, Section VI-A/VI-B): labels are generated
from a queuing model parameterized by phi_E (edge CPU utilization) and s
(task size), and phi_E is also a model input feature. This means a
classifier's high feature-importance score for phi_E is expected by
construction, not an independent discovery. Scaling N does not fix this;
only changing how labels are generated would. This script intentionally
keeps the same labeling rule as the original for continuity/comparability
with the numbers already published in the paper. If you want to reduce the
circularity in a future revision, the place to change it is the
`assign_label` function below.
"""

import numpy as np
import pandas as pd

RNG_SEED = 42
N_SAMPLES = 8000  # change to 5000-10000 as needed

# Task categories: (name, criticality, max_latency_ms, proportion, size_range_mb)
# Proportions match the original 1,000-sample composition (45/238/294/211/108/104 per 1000)
TASK_CATEGORIES = [
    ("Emergency Alert",      "Critical", 100,   0.045, (0.05, 0.5)),
    ("ECG Monitoring",       "High",     150,   0.238, (0.2, 2.0)),
    ("Heart Rate Monitoring","Medium",   500,   0.294, (0.05, 0.5)),
    ("Blood Pressure Monitoring","Medium",500,  0.211, (0.05, 0.5)),
    ("Laboratory Results",   "Low",      2000,  0.108, (0.5, 5.0)),
    ("Medical Imaging",      "Low",      5000,  0.104, (5.0, 50.0)),
]


def sample_phi_e(n, rng):
    """Edge CPU utilization (%): sinusoidal time-of-day pattern peaking at
    07:00-09:00 and 14:00-16:00, plus Gaussian noise (sigma=8%), clipped to
    [10, 95] as in the original paper."""
    hour = rng.uniform(0, 24, size=n)
    # Two peaks: morning shift-change (~08:00) and afternoon admissions (~15:00)
    morning = np.exp(-0.5 * ((hour - 8.0) / 2.2) ** 2)
    afternoon = np.exp(-0.5 * ((hour - 15.0) / 2.2) ** 2)
    base = 25 + 65 * np.clip(morning + afternoon, 0, 1)
    noise = rng.normal(0, 8, size=n)
    return np.clip(base + noise, 10, 95), hour


def sample_delta(n, rng):
    """Network delay (ms): log-normal, base range ~35-110 ms."""
    mu, sigma = np.log(60), 0.28
    delta = rng.lognormal(mu, sigma, size=n)
    return np.clip(delta, 20, 180)


def sample_memory(n, rng):
    """Available edge memory (MB): uniform 4000-8000."""
    return rng.uniform(4000, 8000, size=n)


def assign_task_category(n, rng):
    names, _, max_lat, props, size_ranges = zip(*TASK_CATEGORIES)
    idx = rng.choice(len(TASK_CATEGORIES), size=n, p=props)
    L = np.array([max_lat[i] for i in idx], dtype=float)
    s = np.array([rng.uniform(*size_ranges[i]) for i in idx], dtype=float)
    category = np.array([names[i] for i in idx])
    criticality = np.array([TASK_CATEGORIES[i][1] for i in idx])
    return category, criticality, L, s


def assign_label(phi_e, delta, m_e, L, s):
    """M/M/1-based ground truth: projected edge queuing latency vs L.
    rho = phi_e/100 (utilization); expected wait ~ service_time * rho/(1-rho).
    service_time scales with task size s; total projected latency = queuing
    wait + network delay. Label = Cloud(1) if projected > L else Edge(0).

    base=210, slope=155 were calibrated (by grid search over the same
    generative model) to reproduce the paper's original 45% Edge / 55% Cloud
    split at n=8000; adjust here if you change N_SAMPLES substantially or
    want a different balance, and re-check the resulting split before
    training on it.
    """
    rho = np.clip(phi_e / 100.0, 0.01, 0.99)
    service_time_ms = 210.0 + 155.0 * s
    wait_time_ms = service_time_ms * (rho / (1 - rho))
    projected_latency = wait_time_ms + delta
    label = (projected_latency > L).astype(int)  # 1 = Cloud, 0 = Edge
    return label, projected_latency


def main(n_samples=N_SAMPLES, seed=RNG_SEED, out_path="synthetic_dataset.csv"):
    rng = np.random.default_rng(seed)

    phi_e, hour = sample_phi_e(n_samples, rng)
    delta = sample_delta(n_samples, rng)
    m_e = sample_memory(n_samples, rng)
    category, criticality, L, s = assign_task_category(n_samples, rng)
    label, projected_latency = assign_label(phi_e, delta, m_e, L, s)

    df = pd.DataFrame({
        "hour_of_day": hour,
        "phi_E_cpu_pct": phi_e,
        "delta_network_ms": delta,
        "m_E_memory_mb": m_e,
        "task_category": category,
        "criticality": criticality,
        "L_max_latency_ms": L,
        "s_task_size_mb": s,
        "projected_latency_ms": projected_latency,
        "label": label,  # 0 = Edge, 1 = Cloud
    })

    df.to_csv(out_path, index=False)

    print(f"Generated {n_samples} samples -> {out_path}")
    print(f"Label distribution: Edge={sum(label==0)} ({(label==0).mean()*100:.1f}%), "
          f"Cloud={sum(label==1)} ({(label==1).mean()*100:.1f}%)")
    print("\nTask category counts:")
    print(df["task_category"].value_counts())
    return df


if __name__ == "__main__":
    main()
