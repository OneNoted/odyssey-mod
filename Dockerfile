ARG HALL_BINARY=build

FROM docker.io/library/debian:trixie-slim@sha256:110eb7328fd5fe79e6ffe98b9049db1d444f645f6978f5b3575aefdf998d4dea AS build
RUN apt-get update && apt-get install -y --no-install-recommends ca-certificates curl clang git libc6-dev
ENV BLOOD_TOOLCHAIN=local BLOOD_CPU=generic PATH="/opt/blood:${PATH}"
WORKDIR /srv/backend
COPY backend/ ./
COPY protocol/ /srv/protocol/
COPY branding.toml /srv/
RUN sh install-blood.sh /opt/blood
RUN blood pkg fetch && blood build --frozen --release hall.main -o /srv/hall

FROM scratch AS prebuilt
COPY hall /srv/hall

FROM ${HALL_BINARY} AS selected

FROM gcr.io/distroless/base-debian13:nonroot@sha256:90ec1ffea069bc956aefca8e868eaf22db7126950e25fc63913c07a5c518ec75
WORKDIR /srv
ARG HALL_TREE
ENV HALL_TREE=$HALL_TREE
COPY --from=selected /srv/hall .
COPY branding.toml .
COPY backend/hall/data/ backend/hall/data/
COPY protocol/transport.toml protocol/
COPY backend/hall/baseline.sql backend/hall/
USER 65532:65532
EXPOSE 8080
ENTRYPOINT ["/srv/hall"]
