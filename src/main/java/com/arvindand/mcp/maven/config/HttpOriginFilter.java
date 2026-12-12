package com.arvindand.mcp.maven.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Check browser origins before the transport handles any HTTP method, including preflight. */
@Component
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Order(Ordered.HIGHEST_PRECEDENCE)
final class HttpOriginFilter extends OncePerRequestFilter {
  private final Set<String> allowedOrigins;

  HttpOriginFilter(@Value("${maven.tools.http.allowed-origins:}") String configuredOrigins) {
    allowedOrigins =
        Arrays.stream(configuredOrigins.split(","))
            .map(String::strip)
            .filter(origin -> !origin.isEmpty())
            .map(HttpOriginFilter::validateOrigin)
            .collect(Collectors.toUnmodifiableSet());
  }

  private static String validateOrigin(String origin) {
    URI uri = URI.create(origin);
    if (!("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))
        || uri.getHost() == null
        || uri.getUserInfo() != null
        || !uri.getRawPath().isEmpty()
        || uri.getRawQuery() != null
        || uri.getRawFragment() != null
        || uri.getPort() > 65535
        || origin.endsWith(":")) {
      throw new IllegalArgumentException(
          "Expected an exact HTTP(S) origin in maven.tools.http.allowed-origins");
    }
    return origin;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    var origins = request.getHeaders("Origin");
    if (origins.hasMoreElements()
        && (!allowedOrigins.contains(origins.nextElement()) || origins.hasMoreElements())) {
      response.setStatus(HttpServletResponse.SC_FORBIDDEN);
      return;
    }
    chain.doFilter(request, response);
  }
}
