# 0004. RS256 tokens published as a JWK Set; client credentials between services

## Context

Three services must agree on who is signed in, without asking the auth service on every request and without sharing a secret that would let any service mint tokens.

## Decision

- The auth service signs JWTs with an RSA private key (RS256) and publishes the public key at `/oauth2/jwks`. Inventory and sales verify signatures and the issuer with that key, fetched once and cached.
- Tokens carry the employee id, username and role, and last one shift (8 hours by default). The browser keeps the token in `sessionStorage`, so closing the tab signs out and each tab is its own register.
- The sales service calls inventory with its own token from the OAuth 2 client-credentials grant, scoped to `inventory.write`. Deduction endpoints accept only that scope; a cashier's token cannot call them.

## Consequences

- Services verify tokens locally, so sign-in load does not grow with traffic.
- A token cannot be revoked before it expires. Blocking an employee stops new sign-ins; a shift-length lifetime bounds the rest.
- All auth replicas must share one key (`JWT_PRIVATE_KEY`). Without it, each instance generates its own and warns at start-up.
