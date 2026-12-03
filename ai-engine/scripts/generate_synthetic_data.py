import csv
import os
import random

random.seed(42)

CATEGORIES = [
    "personal_finance",
    "budgeting",
    "tax_preparation",
    "credit_monitoring",
    "wealth_management",
    "crypto_trading",
    "micro_lending",
    "unknown"
]

AVAILABLE_SCOPES = [
    "accounts:read",
    "balances:read",
    "transactions:read",
    "identity:read",
    "payments:write",
    "transfers:write"
]

def generate_dataset(n_samples=1000):
    rows = []
    for i in range(n_samples):
        category = random.choices(
            CATEGORIES,
            weights=[0.25, 0.25, 0.15, 0.10, 0.10, 0.08, 0.05, 0.02]
        )[0]
        
        is_first_time = random.choices([1, 0], weights=[0.35, 0.65])[0]
        
        if is_first_time:
            prior_apps_count = 0
            avg_scope_breadth = 0.0
            time_since_last_use = 0
            historical_access_freq = 0.0
        else:
            prior_apps_count = random.randint(1, 8)
            avg_scope_breadth = round(random.uniform(1.0, 3.5), 2)
            time_since_last_use = random.randint(1, 120)
            historical_access_freq = round(random.uniform(0.5, 30.0), 2)
            
        scope_count = random.randint(1, 5)
        # Select scopes
        if random.random() < 0.2:
            # Contains write scope
            scopes = random.sample(["payments:write", "transfers:write"], 1)
            remaining = random.sample(["accounts:read", "balances:read", "transactions:read", "identity:read"], min(scope_count - 1, 4))
            scopes.extend(remaining)
        else:
            scopes = random.sample(["accounts:read", "balances:read", "transactions:read", "identity:read"], min(scope_count, 4))
        
        has_write_scope = any(":write" in s for s in scopes)
        actual_scope_count = len(scopes)
        
        # Risk computation logic
        risk_score = 0.15  # baseline
        
        if is_first_time:
            risk_score += 0.20
        if actual_scope_count > 3:
            risk_score += 0.25
        if has_write_scope:
            risk_score += 0.35
        if category in ["crypto_trading", "unknown", "micro_lending"]:
            risk_score += 0.15
        if time_since_last_use > 60:
            risk_score += 0.10
        if historical_access_freq > 20:
            risk_score += 0.05
            
        # Add slight gaussian noise
        risk_score += random.gauss(0, 0.04)
        risk_score = max(0.01, min(0.99, round(risk_score, 3)))
        
        if risk_score >= 0.65:
            risk_label = "high"
        elif risk_score >= 0.35:
            risk_label = "medium"
        else:
            risk_label = "low"
            
        rows.append({
            "sample_id": f"s_{i+1:04d}",
            "app_category": category,
            "requested_scope_count": actual_scope_count,
            "has_write_scope": int(has_write_scope),
            "historical_access_frequency": historical_access_freq,
            "time_since_last_use": time_since_last_use,
            "is_first_time_request": is_first_time,
            "prior_apps_count": prior_apps_count,
            "avg_scope_breadth": avg_scope_breadth,
            "risk_score": risk_score,
            "risk_label": risk_label
        })
        
    return rows

def save_csv(rows, filepath):
    os.makedirs(os.path.dirname(filepath), exist_ok=True)
    with open(filepath, mode="w", newline="", encoding="utf-8") as f:
        writer = csv.DictWriter(f, fieldnames=list(rows[0].keys()))
        writer.writeheader()
        writer.writerows(rows)
    print(f"Generated {len(rows)} samples saved to {filepath}")

if __name__ == "__main__":
    out_path = os.path.join(os.path.dirname(__file__), "..", "data", "synthetic_consents.csv")
    samples = generate_dataset(1000)
    save_csv(samples, out_path)
