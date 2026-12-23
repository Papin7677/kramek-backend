package cz.kramek;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Limits requests per address and minute on the endpoints worth abusing: checkout reserves stock,
 * notifications call GoPay, login guesses passwords. In memory, so it fits one server; several would
 * need a shared store.
 *
 * Runs right after Spring's forwarded-header filter (so it sees the customer's address, not Caddy's)
 * and before Spring Security (which answers the login itself and would never let us count it).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
class RateLimitFilter extends OncePerRequestFilter {
    private static final List<String> LIMITED = List.of("/api/checkout", "/api/payments/", "/api/admin/login");

    private record Window(long minute, AtomicInteger count) {}

    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private final int perMinute;

    RateLimitFilter(@Value("${kramek.rate-limit.per-minute}") int perMinute) { this.perMinute = perMinute; }

    private static String limited(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (path.equals("/api/checkout/shipping-options")) return null;        // just reads prices
        if (path.startsWith("/api/orders/by-token/") && path.endsWith("/pay")) return "/pay";
        return LIMITED.stream().filter(path::startsWith).findFirst().orElse(null);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) { return limited(request) == null; }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        long minute = System.currentTimeMillis() / 60_000;
        Window w = windows.compute(limited(req) + " " + req.getRemoteAddr(), (key, old) ->
            old == null || old.minute() != minute ? new Window(minute, new AtomicInteger()) : old);
        if (w.count().incrementAndGet() > perMinute) {
            res.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            res.setHeader("Retry-After", "60");
            return;
        }
        chain.doFilter(req, res);
    }

    @Scheduled(fixedDelay = 300_000)
    void forgetOldWindows() {
        long minute = System.currentTimeMillis() / 60_000;
        windows.values().removeIf(w -> w.minute() < minute);
    }
}
