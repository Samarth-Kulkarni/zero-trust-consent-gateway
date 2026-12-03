import os
import joblib
import pandas as pd
from sklearn.model_selection import train_test_split
from sklearn.compose import ColumnTransformer
from sklearn.preprocessing import OneHotEncoder, StandardScaler
from sklearn.tree import DecisionTreeClassifier
from sklearn.metrics import classification_report, accuracy_score

def train():
    data_path = os.path.join(os.path.dirname(__file__), "..", "data", "synthetic_consents.csv")
    if not os.path.exists(data_path):
        raise FileNotFoundError(f"Dataset not found at {data_path}. Run generate_synthetic_data.py first.")

    df = pd.read_csv(data_path)
    print(f"Loaded {len(df)} samples from {data_path}")

    categorical_features = ["app_category"]
    numeric_features = [
        "requested_scope_count",
        "has_write_scope",
        "historical_access_frequency",
        "time_since_last_use",
        "is_first_time_request",
        "prior_apps_count",
        "avg_scope_breadth"
    ]

    X = df[categorical_features + numeric_features]
    y = df["risk_label"]

    preprocessor = ColumnTransformer(
        transformers=[
            ("cat", OneHotEncoder(handle_unknown="ignore"), categorical_features),
            ("num", StandardScaler(), numeric_features)
        ]
    )

    clf = DecisionTreeClassifier(max_depth=5, random_state=42)

    from sklearn.pipeline import Pipeline
    pipeline = Pipeline(steps=[
        ("preprocessor", preprocessor),
        ("classifier", clf)
    ])

    X_train, X_test, y_train, y_test = train_test_split(
        X, y, test_size=0.2, random_state=42, stratify=y
    )

    pipeline.fit(X_train, y_train)

    y_pred = pipeline.predict(X_test)
    acc = accuracy_score(y_test, y_pred)
    print(f"Test Accuracy: {acc:.4f}\n")
    print("Classification Report:")
    print(classification_report(y_test, y_pred))

    model_dir = os.path.join(os.path.dirname(__file__), "..", "app")
    os.makedirs(model_dir, exist_ok=True)
    model_path = os.path.join(model_dir, "model.joblib")
    joblib.dump(pipeline, model_path)
    print(f"Trained model artifact saved to: {model_path}")

if __name__ == "__main__":
    train()
