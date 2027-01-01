# Ambiguous requirements — decisions

Intent: a few phrases in the source notes have more than one implementation. This file records the options, the v1 pick, and the risk. It does not assign implementation tasks. A new public API stays halted until a human signature.

Lifecycle: `REQUIREMENTS` / `REPLAN` → append `SDLC_AUDIT_LOG.json`.

---

## Default identity

**Vague phrase:** Microsoft Entra ID or a local IdP.

| Option | Risk |
| --- | --- |
| A. Local IdP only | The lab cannot show Entra SAML or Entra JWTs |
| B. Entra ID default; `local` profile for offline IdP `8080` and AS `8082` | Azure mode needs tenant environment variables |

**v1 pick: B.**

---

## Registration store

**Vague phrase:** persist registrations.

| Option | Risk |
| --- | --- |
| A. PostgreSQL | Adds Flyway, a database, and a Gate 4 test database the notes do not use |
| B. In-memory `ConcurrentHashMap` seeded with `reg-1001` | Records vanish on restart |

**v1 pick: B.** Notes 03 store records in process memory.

---

## Cross-origin SPA

**Vague phrase:** React on port 5173 calls Spring Boot on port 8081.

| Option | Risk |
| --- | --- |
| A. Browser calls `:8081` with CORS | ACS and entity ID would leave the Vite origin registered with Entra ID |
| B. Vite proxy locally; ACS, entity ID, and SLO stay on `http://localhost:5173` | Deploy must keep SPA and API on one site |

**v1 pick: B.**

---

## CSRF

**Vague phrase:** SAML uses a session cookie.

| Option | Risk |
| --- | --- |
| A. Disable CSRF and trust SameSite | Same-site requests can still forge `POST /logout` |
| B. Keep `csrf.spa()` on the SAML chain and send `X-XSRF-TOKEN` | SPA must read the CSRF cookie |
| C. Enable CSRF on `/api/registrations/**` | Bearer calls would need a CSRF header the notes do not send |

**v1 pick: B** for the SAML chain. CSRF stays disabled on the stateless JWT chain.

---

## Access token storage

**Vague phrase:** keep the SPA signed in.

| Option | Risk |
| --- | --- |
| A. `localStorage` or `sessionStorage` | XSS can read a long-lived copy |
| B. JavaScript memory; MSAL `memoryStorage` | Reload requires a new token acquire |

**v1 pick: B.** Local PKCE verifier may live in `sessionStorage` only for the redirect round-trip.

---

## Homemade JWT from SAML

**Vague phrase:** after SAML login, call the API.

| Option | Risk |
| --- | --- |
| A. Mint a JWT on the SP from the SAML session | The SP becomes an authorization server the notes rejected |
| B. Acquire an Entra or local AS access token and send Bearer | Two protocols stay visible |

**v1 pick: B.** A SAML session alone returns **401** on `/api/registrations/**`.

---

## Scope implication

**Vague phrase:** admin can do everything.

| Option | Risk |
| --- | --- |
| A. `registration.admin` implies read and write | Least privilege is harder to demo |
| B. Each route checks its own dotted scope | A token needs the matching scope |

**v1 pick: B.**

---

## Maven version

**Vague phrase:** notes print `1.0.0`.

**v1 pick:** first gated build uses `0.1.0`, matching the reference SDLC. The artifact id stays `azure-saml-oauth`.

---

## Unknown paths

**Vague phrase:** Spring Security `denyAll` on unmatched routes.

**v1 pick:** an unknown path returns **404** Problem Detail. `denyAll` that answers **401** is not the v1 behavior.

---

## Problem type

**Vague phrase:** RFC 9457 `type`.

**v1 pick:** `about:blank`.

---

## Frontend start

**Vague phrase:** generate frontend after Gate 2.

**v1 pick:** generate frontend specs now. Generate `frontend/src/**` and `frontend/package.json` only after backend Gate 4 is green.

---

## Page style and avatar

**Vague phrase:** a quiet lab page.

**v1 pick:** follow the live Control Center look at [https://www.controlcenter.com/](https://www.controlcenter.com/): champagne page, temper-mint header, hypermint primary button, Inter type. The signed-in header shows an original SVG human-figure avatar. Do not copy Evernorth logos or homepage photography.

---

## PKCS keys

**Vague phrase:** generate an RSA key.

**v1 pick:** PKCS#8. PKCS#1 keys are out of v1.

---

## Orchestration runtime

**v1 pick:** Cursor agent + `specs/greenfield/ORCHESTRATION_MANIFEST.md` + `GATE2_APPROVAL.txt` + append-only `SDLC_AUDIT_LOG.json` / `SDLC_METRICS.json`. The Spring process does not call an LLM.
