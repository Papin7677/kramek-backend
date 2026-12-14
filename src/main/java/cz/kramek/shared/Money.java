package cz.kramek.shared;

/** An amount in whole haléře. The *Exact methods throw instead of silently overflowing. */
public record Money(long hal) {
    public static final Money ZERO = new Money(0);

    public Money plus(Money other)  { return new Money(Math.addExact(hal, other.hal)); }
    public Money minus(Money other) { return new Money(Math.subtractExact(hal, other.hal)); }
    public Money times(int quantity) { return new Money(Math.multiplyExact(hal, quantity)); }
}
