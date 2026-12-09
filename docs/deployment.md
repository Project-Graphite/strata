# Deployment

## Image

`app/Dockerfile` builds the production image in stages: it installs dependencies, builds the frontend and server, then copies the build, the production `node_modules`, the generated Prisma client and the Prisma schema and migrations into a `node:26-alpine` image. The container runs as the `node` user, listens on port 3000 and starts with:

```sh
npm run prisma:migrate:deploy && exec node server/dist/main.js
```

## Runtime

A deployment needs PostgreSQL, Redis and a writable volume mounted at `/data/files`. Set the variables in [Configuration](configuration.md). The container has a health check on `/api/v1/health`.

## Releases

Pushing a tag that starts with `v` runs the repository's Release workflow, which calls the organisation's reusable release workflow and builds an Android artifact when the Android project or Capacitor dependencies changed.

The production site is served at [strata.project-graphite.com](https://strata.project-graphite.com).

Back to the [docs home](README.md).