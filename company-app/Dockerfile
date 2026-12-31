FROM python:3.12-slim
WORKDIR /app
COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

# Download the language model now (30 MB), so that the app later starts without the internet.
COPY search.py .
RUN python -c "import search"
ENV HF_HUB_OFFLINE=1

COPY . .
CMD ["streamlit", "run", "app.py", "--server.address", "0.0.0.0", "--server.port", "8502"]
