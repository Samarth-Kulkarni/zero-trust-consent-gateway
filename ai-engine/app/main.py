import os
import joblib
import pandas as pd
from fastapi import FastAPI, HTTPException
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field
from typing import List, Optional

app = FastAPI(
    title="AI Zero Trust Consent Scoring Engine",
    description="Trained Scikit-Learn DecisionTree classifier + Deterministic Least-Privilege Rule Layer",
    version="1.1.0"
)

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

# Load trained Scikit-learn model artifact
MODEL_PATH = os.path.join(os.path.dirname(__file__), "model.joblib")
model_pipeline = None

try:
    if os.path.exists(MODEL_PATH):
        model_pipeline = joblib.load(MODEL_PATH)
        print(f"Loaded trained Scikit-Learn model from {MODEL_PATH}")
    else:
        print(f"Warning: {MODEL_PATH} not found, will use heuristic fallback")
except Exception as e:
    print(f"Error loading model: {e}")

class UserHistory(BaseModel):
    prior_apps_count: int = Field(default=0, ge=0)
    avg_scope_breadth: float = Field(default=1.0, ge=0.0)
    time_since_last_use: Optional[int] = Field(default=0, ge=0)
    historical_access_frequency: Optional[float] = Field(default=0.0, ge=0.0)

class ScoreRequest(BaseModel):
    app_id: str
    app_category: Optional[str] = "personal_finance"
    requested_scopes: List[str]
    user_history: Optional[UserHistory] = None

class ScoreResponse(BaseModel):
    recommended_scopes: List[str]
    suggested_duration_days: int
    risk_score: float
    risk_level: str
    flags: List[str]

SENSITIVE_SCOPES = {"payments:write", "transfers:write"}
MINIMAL_READ_SCOPES = ["accounts:read", "balances:read"]

def predict_ml_risk(category: str, requested_scopes: List[str], history: UserHistory) -> tuple[float, str]:
    has_write = any(s in SENSITIVE_SCOPES for s in requested_scopes)
    is_first_time = (history.prior_apps_count == 0)

    if model_pipeline is not None:
        try:
            input_df = pd.DataFrame([{
                "app_category": category,
                "requested_scope_count": len(requested_scopes),
                "has_write_scope": int(has_write),
                "historical_access_frequency": history.historical_access_frequency or 0.0,
                "time_since_last_use": history.time_since_last_use or 0,
                "is_first_time_request": int(is_first_time),
                "prior_apps_count": history.prior_apps_count,
                "avg_scope_breadth": history.avg_scope_breadth
            }])

            # DecisionTree predict_proba
            classes = list(model_pipeline.classes_)
            probas = model_pipeline.predict_proba(input_df)[0]
            prob_dict = dict(zip(classes, probas))

            # Calculate weighted probability score
            high_p = prob_dict.get("high", 0.0)
            med_p = prob_dict.get("medium", 0.0)
            low_p = prob_dict.get("low", 0.0)

            score = (high_p * 0.90) + (med_p * 0.50) + (low_p * 0.15)
            score = round(max(0.05, min(0.95, score)), 2)

            predicted_label = model_pipeline.predict(input_df)[0].upper()
            return score, predicted_label
        except Exception as e:
            print(f"ML prediction error: {e}, using heuristic")

    # Fallback heuristic
    score = 0.20
    if is_first_time: score += 0.20
    if len(requested_scopes) > 3: score += 0.25
    if has_write: score += 0.30
    level = "HIGH" if score >= 0.65 else ("MEDIUM" if score >= 0.35 else "LOW")
    return round(score, 2), level

@app.get("/health")
def health_check():
    return {
        "status": "healthy",
        "service": "ai-engine",
        "model_loaded": model_pipeline is not None,
        "version": "1.1.0"
    }

@app.post("/score", response_model=ScoreResponse)
def score_consent(request: ScoreRequest):
    if not request.requested_scopes:
        raise HTTPException(status_code=400, detail="requested_scopes must not be empty")

    history = request.user_history or UserHistory()
    category = request.app_category or "personal_finance"
    scope_count = len(request.requested_scopes)
    is_first_time = (history.prior_apps_count == 0)
    has_write_scope = any(s in SENSITIVE_SCOPES for s in request.requested_scopes)

    # 1. Run ML inference
    ml_score, ml_level = predict_ml_risk(category, request.requested_scopes, history)

    flags: List[str] = []
    if is_first_time:
        flags.append("first_time_app_request")
    if scope_count > 3:
        flags.append("excessive_scope_requested")
    if has_write_scope:
        flags.append("sensitive_write_permission_requested")
    if category in {"crypto_trading", "unknown", "micro_lending"}:
        flags.append("high_risk_app_category")
    if (history.time_since_last_use or 0) > 60:
        flags.append("stale_account_inactivity_detected")

    # 2. Least Privilege Deterministic Rule Layer (Non-negotiable security overrides)
    recommended = list(request.requested_scopes)

    # Mandatory Rule: If requested > 3 AND first-time -> force minimal subset
    if scope_count > 3 and is_first_time:
        recommended = [s for s in request.requested_scopes if s in MINIMAL_READ_SCOPES]
        if not recommended:
            recommended = ["accounts:read"]
        flags.append("least_privilege_minimal_read_enforced")

    # Mandatory Rule: Untrusted write scopes trimmed if high risk
    if (ml_score >= 0.65 or ml_level == "HIGH") and has_write_scope:
        recommended = [s for s in recommended if s not in SENSITIVE_SCOPES]
        flags.append("sensitive_scopes_trimmed_due_to_risk")

    # Duration recommendation
    if ml_level == "HIGH" or ml_score >= 0.65:
        duration_days = 7
    elif ml_level == "MEDIUM" or ml_score >= 0.35:
        duration_days = 30
    else:
        duration_days = 90

    return ScoreResponse(
        recommended_scopes=recommended,
        suggested_duration_days=duration_days,
        risk_score=ml_score,
        risk_level=ml_level,
        flags=flags
    )

if __name__ == "__main__":
    import uvicorn
    uvicorn.run("app.main:app", host="0.0.0.0", port=8000, reload=True)
