# Security review — static review only (RC1.2)

**Result: NOT CLEARED FOR PRODUCTION.** This is a source-level review, not a penetration test or independent security certification.

## Improvements in this candidate
- JDBC connection no longer silently defaults to MySQL `root` with an empty password; missing/placeholder credentials fail closed.
- Application configuration example uses a dedicated application account placeholder and does not disable TLS explicitly.
- Staff permissions are centralized; DAO/service operations call permission checks for sensitive actions. JUnit role matrix tests were added.
- Customer/staff authentication uses BCrypt; login and core DAO queries use prepared statements in reviewed code paths.
- COD cancellation requires a pending COD payment and verifies exactly one payment transition before commit; stock restoration and state changes share a transaction.
- Restore target is restricted to a `dumindu_bookshop_test_...` schema prefix.

## Open findings / release blockers
1. **No full-source SAST/DAST or penetration test has run.** Review every DAO/controller and all user-controlled query paths.
2. **MySQL privilege model is not provisioned or verified.** Create separate least-privilege runtime and DBA/backup accounts; test the exact grants.
3. **Backup security is incomplete.** Confirm OS-only file permissions, encryption at rest, off-device copy, retention, monitoring and restore authorization on the deployment OS.
4. **Restore is not a disaster-recovery certification.** It must be rehearsed against a disposable schema and checked for row-count/data consistency.
5. **Session state is a static in-process singleton.** This is acceptable only for a single-user desktop process; it is not a multi-session server architecture. Verify logout/session invalidation and workstation access controls.
6. **No login throttling/account lockout or MFA has been acceptance-tested.** Decide policy and implement before internet-facing exposure.
7. **PDFBox basic text drawing does not shape Sinhala complex scripts.** Sinhala PDF output is blocked pending a shaping-capable renderer and visual acceptance.
8. **ESC/POS encoding/cut/feed is hardware-specific.** No physical device has been tested.
9. **No JDK 25/Maven dependency vulnerability scan has run in this environment.** Run SCA in CI and resolve critical/high findings.

## Deployment rules
- Never commit `db.properties`, database dumps, customer data or credentials.
- Never run test/restore workflows against the live database.
- Do not expose the desktop MySQL port to the public internet.
- Restrict backups and logs to authorized staff; sanitize any customer data in exported diagnostics.
- A qualified reviewer must sign off the unresolved findings before production deployment.
