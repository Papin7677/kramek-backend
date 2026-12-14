# 2. Keep money in whole haléře

## Status
Accepted

## Context
Floating-point amounts lose haléře (`0.1 + 0.2` is not `0.3`), and a shop that is off by one haléř
per order fails an accounting check. Czech VAT on coffee is 12 % and on equipment 21 %, so a single
order can mix rates, including on its shipping.

## Decision
- Every amount is a `long` number of haléře (`Money`). Arithmetic uses `Math.*Exact`, which throws
  on overflow instead of wrapping.
- `BigDecimal` is used only for the VAT division (`Vat.fromGross`), rounding half-up to a haléř.
- VAT is rounded per order line.
- Shipping VAT is split by each rate's share of the goods (`Vat.allocate`); the parts always add
  up to the shipping amount, with rounding leftovers going to the largest share.

## Consequences
+ No rounding drift: totals are sums of integers.
+ One tested place for VAT rules.
- Every API and table field carries the `Hal` suffix, and the frontend formats it for display.
- These rules are for a demo, not tax advice.
