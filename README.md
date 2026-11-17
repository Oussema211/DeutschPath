# DeutschPath

A guided German school for Tunisian students, from A0 to B2, with an AI teacher who explains in Tunisian Derja.

- Product & design plan: [`docs/MASTER_PLAN.md`](docs/MASTER_PLAN.md)
- Frontend: Angular 22 (standalone, zoneless, signals) + Tailwind v4 + Angular CDK — [`frontend/`](frontend)
- Backend: Spring Boot + PostgreSQL — arrives in Phase 2

## Frontend

> npm's global install on this machine is broken; the project uses **pnpm**.

```bash
cd frontend
pnpm install
pnpm start                       # http://localhost:4200  (opens the design system at /design)
pnpm exec ng test --watch=false  # unit tests (Vitest)
pnpm build                       # production build → dist/frontend
```

### Structure

```
frontend/src/
├─ styles/                 tokens.css (light/dark), base.css, forms.css
├─ app/core/               i18n (fr · ar-TN RTL · en), theme, safe storage
├─ app/design-system/      dp-* components, illustrations, app shell
└─ app/features/           design-gallery (internal reference), not-found
```

### Phase status

| Phase | Status |
|---|---|
| 1. Foundations & design system | ✅ done |
| 2. Backend skeleton, auth, landing, onboarding, dashboard | next |
