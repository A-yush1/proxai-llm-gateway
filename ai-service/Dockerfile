FROM python:3.12-slim
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

# Download the models now, so that the service later starts without the internet.
COPY embeddings.py verifier.py ./
RUN python -c "import embeddings, verifier"
ENV HF_HUB_OFFLINE=1

COPY . .
# The gateway keeps connections open for 5 seconds to use them again. We must not close them before it does.
CMD ["uvicorn", "main:app", "--host", "0.0.0.0", "--port", "8000", "--timeout-keep-alive", "60"]
