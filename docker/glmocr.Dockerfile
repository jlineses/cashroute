FROM python:3.12-slim

WORKDIR /app

# Install system dependencies for OpenCV and other packages
RUN apt-get update && apt-get install -y \
    libgl1 \
    libglib2.0-0 \
    && rm -rf /var/lib/apt/lists/*

# Pre-install glmocr, server dependencies, and pymupdf for native PDF support
RUN pip install 'glmocr[selfhosted,server]' pymupdf

# The config and command will be provided by docker-compose
CMD ["python", "-m", "glmocr.server", "--config", "/app/config.yaml"]
