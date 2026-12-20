FROM python:3.12-slim

ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1

RUN useradd -u 10001 -m -s /sbin/nologin appuser \
    && mkdir -p /var/lib/platter-whisper /var/lib/platter-media \
    && chown -R 10001:10001 /var/lib/platter-whisper /var/lib/platter-media

WORKDIR /app

COPY requirements.txt .
RUN pip install --no-cache-dir -r requirements.txt

COPY app ./app

USER appuser

EXPOSE 8000

CMD ["uvicorn", "app.main:app", "--host", "0.0.0.0", "--port", "8000", "--proxy-headers", "--forwarded-allow-ips", "172.16.0.0/12,127.0.0.1", "--no-server-header"]
