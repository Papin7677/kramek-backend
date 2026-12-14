# 1. Build Krámek as a modular monolith

## Status
Accepted

## Context
One developer, one PostgreSQL database and three outside partners (GoPay, Packeta, Heureka).

## Decision
One Spring Boot application split into modules (catalog, cart, checkout, order, payment,
shipping, notification, feed, admin). Spring Modulith checks the boundaries in a test.

## Consequences
+ One deployment, simple local setup, database transactions where they are needed.
- Module boundaries need discipline; the Modulith test enforces it.
