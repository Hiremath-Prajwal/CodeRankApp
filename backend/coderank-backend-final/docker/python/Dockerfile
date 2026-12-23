# Pre-built Python runner for CodeRank. Libraries are installed ONCE here,
# so no run ever needs pip or the network.
FROM python:3.11-slim
RUN pip install --no-cache-dir numpy pandas matplotlib scipy sympy requests
ENV PYTHONUNBUFFERED=1 MPLBACKEND=Agg
