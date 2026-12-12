package com.arvindand.mcp.maven.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arvindand.mcp.maven.MavenMcpServerApplication;
import com.arvindand.mcp.maven.model.MavenCoordinate;
import com.arvindand.mcp.maven.model.PomUpgradeRecommendation;
import com.arvindand.mcp.maven.model.ToolResponse;
import com.arvindand.mcp.maven.model.security.SecurityAssessment;
import com.arvindand.mcp.maven.service.MavenDependencyTools;
import com.arvindand.mcp.maven.service.TransitiveDependencyTools;
import com.arvindand.mcp.maven.service.VulnerabilityService;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.ai.mcp.client.common.autoconfigure.McpClientAutoConfiguration;
import org.springframework.boot.SpringApplication;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;
import org.springframework.web.client.RestClient;

class RepositoryOnlyTest {
  private static final String POM =
      """
      <project>
        <modelVersion>4.0.0</modelVersion>
        <groupId>corp</groupId><artifactId>app</artifactId><version>1</version>
        <dependencies><dependency>
          <groupId>corp</groupId><artifactId>internal</artifactId><version>1.0</version>
        </dependency></dependencies>
      </project>
      """;

  @Test
  void onlyTheConfiguredMirrorReceivesRequests() throws IOException {
    List<String> paths = new CopyOnWriteArrayList<>();
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/",
        exchange -> {
          String path = exchange.getRequestURI().getPath();
          paths.add(path);
          String xml =
              path.endsWith("maven-metadata.xml")
                  ? "<metadata><versioning><versions><version>1.0</version><version>1.1</version></versions></versioning></metadata>"
                  : "<project><modelVersion>4.0.0</modelVersion></project>";
          byte[] body = xml.getBytes(StandardCharsets.UTF_8);
          exchange.sendResponseHeaders(200, body.length);
          exchange.getResponseBody().write(body);
          exchange.close();
        });
    server.start();
    String url = "http://127.0.0.1:" + server.getAddress().getPort();
    var env = new StandardEnvironment();
    env.getPropertySources()
        .addFirst(
            new SystemEnvironmentPropertySource(
                "systemEnvironment",
                Map.of(
                    "MAVEN_REPOSITORY_ONLY",
                    "TRUE",
                    "MAVEN_CENTRAL_REPOSITORY_BASE_URL",
                    url + "/repo")));
    var app = new SpringApplication(MavenMcpServerApplication.class);
    app.setEnvironment(env);
    try (var context =
        app.run(
            "--spring.ai.mcp.server.stdio=false",
            "--maven.repository-only=false",
            "--spring.ai.mcp.client.enabled=true",
            "--spring.ai.mcp.client.streamable-http.connections.context7.url=" + url + "/context7",
            "--context7.enabled=true")) {
      assertThat(context.getBeansOfType(McpClientAutoConfiguration.class)).isEmpty();
      assertThat(context.getBean(Context7Properties.class).enabled()).isFalse();
      assertThat(
              context
                  .getBean(VulnerabilityService.class)
                  .scan(MavenCoordinate.of("corp", "internal", "1.0"))
                  .status())
          .isEqualTo(SecurityAssessment.Status.UNKNOWN);
      ToolResponse response =
          context
              .getBean(MavenDependencyTools.class)
              .recommend_pom_upgrades(POM, null, null, null, null);
      var result = (PomUpgradeRecommendation) ((ToolResponse.Success<?>) response).data();
      assertThat(result.deterministicActions()).hasSize(1);
      assertThat(result.securitySummary().unknown()).isOne();
      assertThat(result.warnings()).contains("OSV disabled by repository-only mode");
      var failure =
          (ToolResponse.Error)
              context
                  .getBean(TransitiveDependencyTools.class)
                  .scan_transitive_vulnerabilities("corp:internal:1.0", null);
      assertThat(failure.error().data()).containsEntry("reason", "REPOSITORY_ONLY");
      assertThat(failure.error().retryAfter()).isNull();

      // Even a new client that skips the service-level policy check cannot use a second origin.
      var client = context.getBean(RestClient.Builder.class).clone().build();
      var request = client.get().uri(url.replace("127.0.0.1", "localhost") + "/blocked").retrieve();
      assertThatThrownBy(() -> request.body(String.class))
          .isInstanceOf(IllegalStateException.class);
      assertThat(paths)
          .contains("/repo/corp/internal/maven-metadata.xml")
          .allMatch(path -> path.startsWith("/repo/"));
    } finally {
      server.stop(0);
    }
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "",
        "https://repo1.maven.org/maven2",
        "https://repo.maven.apache.org/maven2",
        "https://Repo1.Maven.Org./maven2",
        "file:///tmp",
        "https://user:pass@company.com",
        "https://repo.example?secret=token",
        "https://repo.example:99999"
      })
  void requiresCustomRepository(String url) {
    var config = new HttpClientConfig();
    var props = new MavenCentralProperties(url, Duration.ofSeconds(1), 100, null);
    try (var client = config.mavenCentralHttpClient(props)) {
      assertThatThrownBy(() -> config.restClientBuilder(props, client, true))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }

  @Test
  void rejectsClientAlreadyIncludedInNativeImageBeforeInstantiation() {
    try (var context = new GenericApplicationContext()) {
      context
          .getEnvironment()
          .getPropertySources()
          .addFirst(
              new SystemEnvironmentPropertySource(
                  "systemEnvironment", Map.of("MAVEN_REPOSITORY_ONLY", "true")));
      new RepositoryOnlyInitializer().initialize(context);
      context.registerBean(
          McpClientAutoConfiguration.class,
          () -> {
            throw new AssertionError("MCP client configured");
          });
      assertThatThrownBy(context::refresh)
          .isInstanceOf(IllegalStateException.class)
          .hasMessageContaining("-noc7");
    }
  }
}
