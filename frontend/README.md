# WorkTrack frontend

React and TypeScript, built with Vite. It talks to the backend in this repository and contains no data of its own.

## Run it

1. Start the backend on port 8080. See "ENVIRONMENT SETUP" in `../HANDOFF.md`.
2. In this folder, with Node 22.22 or newer:

```
npm ci
npm run dev
```

3. Open http://localhost:5173. The backend allows exactly this address by default. For another one set `WORKTRACK_CORS_ORIGINS` in the backend.

If the backend has another address, copy `.env.example` to `.env.local` and change it there. Values in `VITE_` variables end up in the browser, so never put a secret in them.

## Commands

| Command | Does |
|---------|------|
| `npm run build` | Checks the types and writes the site to `dist/`. The web server must answer unknown paths with `index.html` |
| `npm run types` | Generates `src/api/schema.d.ts` from the backend's `openapi.json`. Run it after every change to the API |
| `npm test` | Unit tests |
| `npm run e2e` | Browser tests against the packaged backend and MySQL |

The browser tests share one database and run one after the other. Only `home.spec.ts` uses the department Design, because it counts items. They need `mvnw package` in the folder above, `npx playwright install chromium` once, free ports 18080 and 5174, and a disposable MySQL 8 server whose account may create databases:

```
$env:WORKTRACK_E2E_MYSQL = "mysql://root:<password>@127.0.0.1:3306"
npm run e2e
```

They create one database named `worktrack_e2e_<random>`, use only that one, and drop it at the end.

## Why each dependency

| Package | Reason |
|---------|--------|
| `react`, `react-dom` | User interface |
| `react-router` | One address per page, so that reload, back and notification links work |
| `@tanstack/react-query` | Loading, caching and refreshing what the backend returns |
| `@fontsource-variable/schibsted-grotesk` | The typeface (open licence), served with the site, so nothing is loaded from a third party |
| `lucide-react` (ISC) | The icons of the menu. Only the ones that are imported become part of the site |
| `recharts` (MIT) and `react-is`, which it requires | The charts of the start page: animation, tooltips and axes that fit every width. Only `src/components/charts.tsx` uses it, and it is loaded after the page, so the other pages do not get larger (122 kB compressed). Every chart also has a table or labels with the same numbers |
| `@dnd-kit/core` (MIT) | Dragging cards on the board and the plan, with a mouse or a finger. Without dragging, every card has a "Move" button, which also works with the keyboard |
| `openapi-fetch`, `openapi-typescript` | Requests checked against the API description. A wrong path or field name does not compile |
| `vite`, `vitest`, `@playwright/test`, `@axe-core/playwright` (accessibility rules), `mysql2` and types | Building and testing only. Not part of the site |

## Choices

- The token is kept in `sessionStorage`: it survives a reload and ends with the browser tab. A script injected into the page could read it, so never render HTML that came from the API.
- The pages decide only what to show. The backend checks every request again.
- Errors are decided by the backend's `code`, in `src/api/errors.ts`. Every 401 except `INVALID_CREDENTIALS` ends the session.
- The look is described in `../docs/DESIGN.md`. Read it before you add a page: colours, sizes and shadows are variables in `src/styles/tokens.css`, and most pages need no new CSS.
- The theme: work is a line with stations. `Track` shows real numbers from the dashboards, and every status has one colour (`.tone-…` in `src/styles/tokens.css`) on every page. The headline of a start page is the most important fact, see `src/work/status.ts`.
- `useChange` in `src/work/project.ts` is used for every change. It loads the affected data again, also when the backend refused the change because somebody else was faster.
- An edit sends only the fields that were changed, so two people can edit different fields of one item.
- What a button offers follows the backend's rules in `src/work/item.ts` and `src/work/people.ts`. When a rule changes in the backend, change it there as well.
- Times of the API have no zone and are read as UTC, so run the backend with `-Duser.timezone=UTC`.
