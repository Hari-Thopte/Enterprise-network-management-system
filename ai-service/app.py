from typing import List
import math
import numpy as np
from fastapi import FastAPI
from pydantic import BaseModel, Field

try:
    from sklearn.ensemble import IsolationForest
    HAS_SKLEARN = True
except ImportError:
    HAS_SKLEARN = False

app = FastAPI(title="ENMS AI & ML Service", version="2.0.0")


class MetricSeriesRequest(BaseModel):
    device_name: str
    metric_name: str
    values: List[float] = Field(min_length=1)


class ForecastRequest(BaseModel):
    device_name: str
    metric_name: str
    values: List[float] = Field(min_length=1)
    steps_ahead: int = 3


class DiagnoseRequest(BaseModel):
    event: str
    affectedDepartments: List[str] = Field(default_factory=list)
    affectedDevices: int = 0
    commonUpstreamDevice: str = "none"
    upstreamStatus: str = "unknown"
    uplinkStatus: str = "unknown"
    recentEvents: List[str] = Field(default_factory=list)


@app.get("/")
def root():
    return {
        "service": "ENMS AI & ML Service",
        "version": "2.0.0",
        "status": "running",
        "endpoints": ["/health", "/anomaly", "/forecast", "/diagnose", "/docs"],
    }


@app.get("/health")
def health():
    return {"status": "ok", "sklearn": HAS_SKLEARN}


@app.post("/anomaly")
def detect_anomaly(req: MetricSeriesRequest):
    vals = np.array(req.values, dtype=float)
    observed = float(vals[-1])
    baseline = vals[:-1] if len(vals) > 1 else vals
    expected = float(np.mean(baseline))
    std = float(max(1e-6, np.std(baseline)))
    z_score = abs(observed - expected) / std

    if HAS_SKLEARN and len(vals) >= 6:
        model = IsolationForest(contamination=0.15, random_state=42)
        preds = model.fit_predict(vals.reshape(-1, 1))
        score = float(-model.decision_function([[observed]])[0])
        is_anomaly = bool(preds[-1] == -1 and z_score >= 2.0)
        model_version = "python-isolation-forest-v1"
    else:
        score = float(z_score)
        is_anomaly = bool(z_score >= 2.5)
        model_version = "python-zscore-v1"

    summary = (
        f"Anomaly: {req.metric_name}={observed:.2f} (baseline {expected:.2f})"
        if is_anomaly
        else f"Normal: {req.metric_name}={observed:.2f} (baseline {expected:.2f})"
    )
    return {
        "device_name": req.device_name,
        "metric_name": req.metric_name,
        "is_anomaly": is_anomaly,
        "observed_value": observed,
        "expected_value": expected,
        "anomaly_score": score,
        "summary": summary,
        "model_version": model_version,
    }


@app.post("/forecast")
def forecast(req: ForecastRequest):
    vals = np.array(req.values, dtype=float)
    n = len(vals)
    x = np.arange(n, dtype=float)
    slope, intercept = np.polyfit(x, vals, 1) if n >= 2 else (0.0, float(vals[-1]))
    target_x = (n - 1) + req.steps_ahead
    predicted = float(slope * target_x + intercept)

    fitted = slope * x + intercept
    rmse = float(math.sqrt(np.mean((vals - fitted) ** 2))) if n > 2 else 0.0
    margin = 1.96 * rmse
    low = predicted - margin
    high = predicted + margin

    return {
        "device_name": req.device_name,
        "metric_name": req.metric_name,
        "predicted_value": predicted,
        "confidence_interval_low": low,
        "confidence_interval_high": high,
        "steps_ahead": req.steps_ahead,
        "summary": f"Forecast +{req.steps_ahead} intervals: {predicted:.2f} (95% CI [{low:.2f}, {high:.2f}])",
        "model_version": "python-linear-trend-v1",
    }


@app.post("/diagnose")
def diagnose(req: DiagnoseRequest):
    evidence = [f"{req.affectedDevices} affected device(s) reported for event '{req.event}'"]
    if req.commonUpstreamDevice != "none":
        evidence.append(
            f"Shared upstream device: {req.commonUpstreamDevice} (status: {req.upstreamStatus})"
        )
    if req.affectedDepartments:
        evidence.append("Departments impacted: " + ", ".join(req.affectedDepartments))
    if req.recentEvents:
        evidence.append("Recent events: " + "; ".join(req.recentEvents[:5]))

    if req.affectedDevices > 1 and req.commonUpstreamDevice != "none":
        cause = f"Possible shared upstream switch/uplink fault at {req.commonUpstreamDevice}"
        confidence = "moderate"
    elif req.affectedDevices == 0:
        cause = "No active faults observed in provided evidence"
        confidence = "high"
    else:
        cause = "Localized device or interface connectivity issue"
        confidence = "moderate"

    actions = [
        "Verify physical/logical link and power state on affected devices",
        f"Inspect uplink and error counters on {req.commonUpstreamDevice}"
        if req.commonUpstreamDevice != "none"
        else "Inspect interface counters and recent configuration changes",
        "Obtain administrator approval before executing any configuration change",
    ]
    return {
        "probable_causes": [{"cause": cause, "evidence": evidence, "confidence": confidence}],
        "recommended_actions": actions,
        "requires_human_approval": True,
    }
