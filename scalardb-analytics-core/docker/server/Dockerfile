# grpc_health_probe for Kubernetes:
# - https://kubernetes.io/blog/2018/10/01/health-checking-grpc-servers-on-kubernetes/
# The official image is a multi-platform index, so it serves both platforms that the Makefile
# builds for. You can confirm the digest with:
#   docker buildx imagetools inspect ghcr.io/grpc-ecosystem/grpc-health-probe:<tag>
FROM ghcr.io/grpc-ecosystem/grpc-health-probe:v0.4.63@sha256:1d6cc5716f1c80cbcf97d5bc7eef3cd5bd4c7a7b942c0dc4f533dea70dcb5173 AS grpc-health-probe

# Build stage
# You can see sha256 hash in the following page:
# - https://hub.docker.com/_/eclipse-temurin/tags
FROM eclipse-temurin:25.0.5.1_2-jdk-resolute@sha256:0b7981c0306dc94e3ecb33daa687a2c0f6f9b8f47b099c0b5f808e2cd84ebbd2 AS builder

WORKDIR /workspace

# Copy all source files
COPY . .

# Build the server distribution
# Mount secrets to avoid exposing credentials in image metadata
RUN --mount=type=secret,id=gpr_username \
    --mount=type=secret,id=gpr_password \
    GPR_USERNAME=$(cat /run/secrets/gpr_username 2>/dev/null || echo "") \
    GPR_PASSWORD=$(cat /run/secrets/gpr_password 2>/dev/null || echo "") \
    ./gradlew :server:app:installDist --no-daemon

# Runtime stage
# You can see sha256 hash in the following page:
# - https://hub.docker.com/_/eclipse-temurin/tags
FROM eclipse-temurin:25.0.5.1_2-jdk-resolute@sha256:0b7981c0306dc94e3ecb33daa687a2c0f6f9b8f47b099c0b5f808e2cd84ebbd2

LABEL org.opencontainers.image.licenses="Apache-2.0"

# netcat lets testcontainers check the ports this image exposes
RUN export DEBIAN_FRONTEND=noninteractive \
 && apt-get update \
 && apt-get upgrade -y --no-install-recommends \
 && apt-get install -y --no-install-recommends netcat-openbsd \
 && apt-get autoremove -y \
 && rm -rf /var/lib/apt/lists/* \
 && groupadd -r --gid 201 scalardb \
 && useradd -r --uid 201 -g scalardb -s /usr/sbin/nologin scalardb

COPY --from=grpc-health-probe /ko-app/grpc-health-probe /usr/local/bin/grpc_health_probe

WORKDIR /scalardb-analytics-server

# The application files stay owned by root so that the runtime user cannot modify them.
COPY --from=builder /workspace/server/app/build/install/scalardb-analytics-server/ /scalardb-analytics-server/

USER 201:201

EXPOSE 11051

ENTRYPOINT ["/scalardb-analytics-server/bin/scalardb-analytics-server"]

CMD ["start", "--config", "/scalardb-analytics-server/server.properties"]
