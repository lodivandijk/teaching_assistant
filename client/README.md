# Client — Year 4 Teacher Assistant

React SPA, built as a PWA. See `../docs/technical-spec.md` §1 and §6 for the
full architecture and rationale.

## What this depends on

Only the backend's **REST contract** (see `technical-spec.md` §5 — the
"also exposed as plain REST endpoints" tools, plus the chat SSE endpoint),
not any backend implementation detail. That's deliberate: this client can be
built out in parallel with the backend's Tier 2 domain modules once endpoint
shapes are agreed, per the module boundaries in `technical-spec.md` §2.

## Local development

```sh
npm install
npm run dev
```

The dev server proxies `/api/*` to `http://localhost:8080` (see
`vite.config.ts`) — run the backend locally alongside this for a working
setup.

## Status

Scaffold only. `src/App.tsx` is a placeholder chat + viewer shell with no
real logic yet.
