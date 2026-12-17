# Eurobake web client

The Angular single-page app for the register, inventory, sales and administration screens.

| | |
| --- | --- |
| Framework | Angular 22, standalone components, signals, zoneless change detection |
| Language | TypeScript 6 in strict mode with strict templates |
| Styles | SASS: design tokens, mixins and shared component classes in `src/styles` |
| Packages | Yarn 1 (`yarn.lock` is committed) |
| Build chores | Gulp (`gulpfile.mjs`): build stamp and the nginx maintenance page |
| Tests | Vitest with jsdom through `ng test` |

## Commands

```bash
yarn install
yarn start          # http://localhost:4200, proxies /api/* to the three services (proxy.conf.json)
yarn test           # unit and component specs
yarn build          # runs Gulp first (prebuild), then the production build into dist/
yarn format:check   # Prettier
```

The services must be running for `yarn start` to be useful: see the main README.

## Layout

```
src/app/core       models, API clients, session store, HTTP interceptors and guards, money and card helpers
src/app/shared     peso pipe, icons, brand, bar chart, receipt, toasts
src/app/layout     the signed-in shell: top bar and role-aware navigation
src/app/features   one folder per screen, each lazily loaded by the router
src/styles         _tokens, _mixins, _base, _components, _print
maintenance        static page compiled by Gulp and served by nginx while the API restarts
```

## Notes

- Money is handled in integer centavos on the client (`core/money.ts`), so totals never pick up floating-point error.
- Card numbers are checked with Luhn in the browser for instant feedback only. The server repeats every check and stores only the brand and last four digits.
- Each checkout carries a request id. A lost response keeps the id, so pressing Checkout again cannot charge twice; any change to the cart starts a new id.
- The session lives in `sessionStorage`: each tab is its own register, and closing it signs out.
