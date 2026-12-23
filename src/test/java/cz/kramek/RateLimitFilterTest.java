package cz.kramek;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RateLimitFilterTest {
    private final RateLimitFilter filter = new RateLimitFilter(20);

    private int call(String path, String address) throws Exception {
        var req = new MockHttpServletRequest("POST", path);
        req.setRemoteAddr(address);
        var res = new MockHttpServletResponse();
        filter.doFilter(req, res, new MockFilterChain());
        return res.getStatus();
    }

    @Test
    void blocksTheTwentyFirstCheckoutPerAddressOnly() throws Exception {
        for (int i = 0; i < 20; i++) assertThat(call("/api/checkout", "10.0.0.1")).isEqualTo(200);
        assertThat(call("/api/checkout", "10.0.0.1")).isEqualTo(429);
        assertThat(call("/api/checkout", "10.0.0.2")).isEqualTo(200);          // someone else
        assertThat(call("/api/admin/login", "10.0.0.1")).isEqualTo(200);       // counted separately
        assertThat(call("/api/products", "10.0.0.1")).isEqualTo(200);          // never limited
    }
}
