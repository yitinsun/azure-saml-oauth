# Frontend design

Style reference: [https://www.controlcenter.com/](https://www.controlcenter.com/). Match that site’s color, type, header, and button treatment. Keep this product as one lab page: SAML sign-in, OAuth API calls, and sign-out. Do not copy Evernorth trademarks, the Health Services logo, marketing photography, or the public homepage articles.

## 1. Frame

* Full-width header bar in `--tempermint`. Wordmark **Control Center** in white or `--hypermint`.
* When a SAML session exists, the header also shows the original human-figure avatar and the signed-in name.
* Page background `--champagne`. Content sits in white cards, max **60rem**, centered, page padding **1.5rem**.
* One line under the header: “Sign in with SAML 2.0. Call registration APIs with OAuth 2.0.”
* Two protocol cards side by side on a wide viewport, stacked on a narrow viewport.
* A registration panel under the cards after sign-in.
* Corners **8px**. No glow.
* Footer bar in `--tempermint` with light text. No extra product links in v1.

## 2. Color and type

Tokens below are the live Control Center palette.

| Token | Value | Use |
| --- | --- | --- |
| `--hypermint` | `#3effc0` | Primary button fill |
| `--tempermint` | `#035c67` | Header, footer, links, focus ring |
| `--tempermint-dark` | `#012529` | Deep heading ink |
| `--darkmint` | `#002f32` | Body text |
| `--champagne` | `#edebe7` | Page |
| `--white` | `#ffffff` | Cards and inputs |
| `--button-ink` | `#00363d` | Text on the hypermint button |
| `--danger` | `#ea565b` | Problem `detail` |
| `--ok` | `#008f83` | Signed-in confirmation |

* All UI type: **Inter**.
* Headlines about **28px**, weight **600**, color `--tempermint-dark`.
* Tagline italic, color `--darkmint`.
* Body **16px**, weight **400**.
* Links color `--tempermint`, weight **500**, underlined.
* Primary button: fill `--hypermint`, text `--button-ink`, weight **500**, radius **8px**, padding about **16px 32px**.
* Inputs height about **3rem**. Focus ring **2px** `--tempermint`.
* Labels sit above inputs. Placeholders are not the only label.

Respect `prefers-reduced-motion`.

## 3. Human-figure avatar

The signed-in header shows an original SVG human-figure portrait, component `HumanAvatar`. It is a drawn person: oval face, hair, eyes, a calm mouth, neck, and shoulders. Skin is a warm medium tone. Hair is deep brown. The bust sits on a circular `--hypermint` field with a `--tempermint` ring. Size about **40px** in the header. `aria-hidden` is false; the accessible name is `Signed-in portrait`.

Do not use a stock photograph, a celebrity likeness, or a copied Control Center illustration. Do not replace the figure with initials-only when a session exists.

## 4. Protocol cards

* Title: `1. SAML 2.0` and `2. OAuth 2.0`.
* Signed-out SAML card shows the sign-in button.
* Signed-in SAML card shows the name, authorities, and **Single Logout (SLO)**.
* OAuth card shows **Test /api/registrations without Bearer Token** and **Get token and call /api/registrations**.
* Problem `detail` appears under the cards with `role="alert"`.

## 5. Registration panel

Visible after SAML sign-in. Lists records from `GET /api/registrations` after a token is acquired. Create uses `serviceName`. Admin actions appear only when the person requests an admin-scoped token.
