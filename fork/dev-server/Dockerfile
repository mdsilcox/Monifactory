# Dedicated Forge server for this fork, run on `ssh dev` by compose.yaml.
# The itzg image installs Forge into /data on first start and wraps the server with RCON (rcon-cli) and a graceful stop.
# Pinned by digest so a rebuild never changes the server under you; bump it on purpose.
FROM itzg/minecraft-server:java17@sha256:1fcadbeed161c2d3ede0893c39301055000264d39f8cb02f35b530cfc33e008e

# Loader versions from manifest.json. Keep them in step when the manifest changes.
ENV EULA=TRUE \
    TYPE=FORGE \
    VERSION=1.20.1 \
    FORGE_VERSION=47.4.28
