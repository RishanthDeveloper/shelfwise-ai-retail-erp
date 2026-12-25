# ── Build / Training Stage (includes CPU PyTorch only for DQN training & .npz export) ──
FROM python:3.11-slim AS builder

WORKDIR /app

RUN apt-get update && apt-get install -y --no-install-recommends gcc && rm -rf /var/lib/apt/lists/*

COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt && \
    pip install --no-cache-dir torch==2.3.0 --index-url https://download.pytorch.org/whl/cpu

COPY shelfwise_dqn_model.py export_dqn_weights.py train_all.py ./
RUN python train_all.py

# ── Runtime Stage (no PyTorch — pure NumPy DQN inference, <512 MB RAM) ──────────────────
FROM python:3.11-slim

WORKDIR /app

RUN addgroup --system appgroup && adduser --system --ingroup appgroup appuser

COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

COPY main.py shelfwise_dqn_model.py export_dqn_weights.py ./
COPY --from=builder /app/models ./models

RUN chown -R appuser:appgroup /app
USER appuser

ENV PORT=8000
ENV MODEL_DIR=/app/models
EXPOSE 8000

HEALTHCHECK --interval=30s --timeout=5s --start-period=15s --retries=3 \
  CMD python -c "import os, urllib.request; urllib.request.urlopen(f'http://localhost:{os.getenv(\"PORT\", \"8000\")}/health')" || exit 1

CMD ["sh", "-c", "uvicorn main:app --host 0.0.0.0 --port ${PORT:-8000}"]
