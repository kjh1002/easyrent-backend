# OCI Functions(ARM) 용. 로드밸런서(aarch64)에서 빌드해 OCIR 로 올린다.
FROM python:3.11-slim
RUN pip install --no-cache-dir fdk==0.1.83 && useradd -u 1000 fn
WORKDIR /function
COPY func.py .
ENV PYTHONPATH=/function
USER 1000
ENTRYPOINT ["/usr/local/bin/fdk", "/function/func.py", "handler"]
