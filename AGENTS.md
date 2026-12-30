# LogiFlow — Agent instructions

## Agent skills

### Issue tracker

Issues and specifications are tracked as local Markdown files under `.scratch/<feature-slug>/`. See `docs/agents/issue-tracker.md`.

### Triage labels

Use the five standard Matt Pocock triage labels. See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: a shared root glossary and architecture decision records under `docs/adr/`. See `docs/agents/domain.md`.

## LogiFlow project constraints

- Respect the existing functional specifications in `extension/LogiFlow_Specifications_Fonctionnelles.md` and `extension/specifications/`.
- Consult the existing technical skills in `extension/.agent/skills/`, the backend architecture in `logisphere/docs/ARCHITECTURE.md`, and the API contract in `logisphere/docs/openapi.yaml` when relevant.
- Preserve existing functionality and user changes. Follow the existing modular architecture and tenant isolation rules.
- For the shipment workflow increment, do not start application development before the business requirements, specification, and vertical tickets are approved. Then implement approved tickets using TDD.
