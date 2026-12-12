import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))

from app import detect_anomaly, forecast, diagnose, MetricSeriesRequest, ForecastRequest, DiagnoseRequest


def test_anomaly_detection_flags_spike():
    res = detect_anomaly(MetricSeriesRequest(
        device_name="Switch1",
        metric_name="bandwidth_utilization_pct",
        values=[22.0, 24.0, 21.5, 23.0, 25.0, 22.5, 94.0],
    ))
    assert res["is_anomaly"] is True


def test_forecast_returns_confidence_bounds():
    res = forecast(ForecastRequest(
        device_name="Router0",
        metric_name="cpu_utilization",
        values=[20.0, 30.0, 40.0, 50.0],
        steps_ahead=2,
    ))
    assert res["predicted_value"] > 50.0
    assert res["confidence_interval_low"] <= res["predicted_value"] <= res["confidence_interval_high"]


def test_diagnose_requires_human_approval():
    res = diagnose(DiagnoseRequest(
        event="multiple_devices_unreachable",
        affectedDepartments=["Finance", "Human Resources"],
        affectedDevices=6,
        commonUpstreamDevice="Multilayer Switch1",
        upstreamStatus="reachable",
        recentEvents=["Device unreachable on Switch4"],
    ))
    assert res["requires_human_approval"] is True
    assert len(res["probable_causes"]) == 1
