# AI 推理服务（langgraph 推理子脑）。Python 3.12 slim，避免装 torch（embedding 走阿里 DashScope）。
FROM python:3.12-slim
WORKDIR /app

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1

COPY backend/ai-service/pyproject.toml ./
RUN pip install --no-cache-dir .

COPY backend/ai-service/app ./app

# 非 root 运行；资料二进制走共享卷 /data/materials（P1 接入）
RUN adduser --disabled-password --gecos "" aiuser || true
USER aiuser

EXPOSE 8000
CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000"]
