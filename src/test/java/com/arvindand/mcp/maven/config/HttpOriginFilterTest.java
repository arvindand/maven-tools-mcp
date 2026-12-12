package com.arvindand.mcp.maven.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class HttpOriginFilterTest {
  @Test
  void rejectsBrowserOriginsByDefault() throws Exception {
    var request = new MockHttpServletRequest("OPTIONS", "/mcp");
    request.addHeader("Origin", "https://client.example");
    var response = new MockHttpServletResponse();
    var chain = new MockFilterChain();
    new HttpOriginFilter("").doFilter(request, response, chain);
    assertThat(response.getStatus()).isEqualTo(403);
    assertThat(chain.getRequest()).isNull();
  }

  @Test
  void refusesAmbiguousConfiguration() {
    for (String invalid :
        new String[] {
          "*",
          "null",
          "https://example.org/",
          "http://user@host",
          "file:///tmp",
          "https://a.example?b",
          "https://a.example:65536"
        }) {
      assertThatIllegalArgumentException().isThrownBy(() -> new HttpOriginFilter(invalid));
    }
  }
}
