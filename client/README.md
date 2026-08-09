# Client — Year 4 Teacher Assistant

React SPA, built as a PWA. See `../docs/technical-spec.md` §1 and §6 for the
full architecture and rationale.

## What this depends on

The backend's **chat SSE endpoint**, for everything. There is no separate
REST browsing path — even a routine lookup like "what topics do I have
planned" goes through the agent loop and comes back as a rendered
document. REST is used only to fetch the raw bytes of a cached calendar
image once the agent has already referenced one in its answer (see
`technical-spec.md` §1/§5, `get_week_calendar_image`).

## Local development

```sh
npm install
npm run dev
```

The dev server proxies `/api/*` to `http://localhost:8080` (see
`vite.config.ts`) — that covers the image-serving path only; the chat SSE
endpoint is separate. Run the backend locally alongside this for a working
setup.

## Status

Prototype: `src/App.tsx` is a real chat + viewer shell — sends messages to
the backend's SSE endpoint, streams tool-call status and the final reply,
and renders whatever markdown the agent's last turn produced (via
`marked`) in the viewer pane.
