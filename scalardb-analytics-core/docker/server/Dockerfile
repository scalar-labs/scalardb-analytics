# grpc_health_probe for Kubernetes:
# - https://kubernetes.io/blog/2018/10/01/health-checking-grpc-servers-on-kubernetes/
# The official image is a multi-platform index, so it serves both platforms that the Makefile
# builds for. You can confirm the digest with:
#   docker buildx imagetools inspect ghcr.io/grpc-ecosystem/grpc-health-probe:v0.4.60
FROM ghcr.io/grpc-ecosystem/grpc-health-probe:v0.4.65@sha256:f001ffa19b799e0e4b4e1f5aaffd01c0f5545cf154b72950e2099815970b4065 AS grpc-health-probe

# Build stage
# You can see sha256 hash in the following page:
# - https://hub.docker.com/_/eclipse-temurin/tags
FROM eclipse-temurin:21.0.13.1_2-jdk-resolute@sha256:bafa85c7fec16609937ed516e7d9218ff5b9a1f09eb8d61fb58be9ecbcf37b67 AS builder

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
FROM eclipse-temurin:21.0.13.1_2-jdk-resolute@sha256:bafa85c7fec16609937ed516e7d9218ff5b9a1f09eb8d61fb58be9ecbcf37b67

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
