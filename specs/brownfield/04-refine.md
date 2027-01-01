# 04 — Refine

Brownfield playbook. Run only after Gate 4 is green, and after any earlier signed playbook in this folder.

Allowed without a new API:

* Rename a private method.
* Add a test above the mandatory matrix in `TESTING_PLAN.md`.
* Adjust log field order. Keep JWT subject off metric dimensions. Keep tokens and SAML XML off log lines.
* Keep the Java package `com.yitinsun.registration` and Maven `groupId` `com.yitinsun`.

Not allowed here:

* A password-login or homemade token-exchange route.
* A change to **201** / **200** / **401** / **403** / **404**.
* A new `pom` dependency.
* A PostgreSQL table.

`mvn clean test` from `backend/` is still the exit check. Record the result in `specs/scenarios/02-brownfield.md` only after the command has run.

Repairing the implementation so it matches the current contract does not need a new human signature.
