package com.arvindand.mcp.maven.config;

import java.util.Map;
import org.springframework.ai.mcp.client.common.autoconfigure.McpClientAutoConfiguration;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.MapPropertySource;

/** Disable downstream clients before Spring AI can connect to them, including at startup. */
public class RepositoryOnlyInitializer
    implements ApplicationContextInitializer<ConfigurableApplicationContext> {
  @Override
  public void initialize(ConfigurableApplicationContext context) {
    var environment = context.getEnvironment();
    // A deployment lock must also cover a contradictory command-line property. Normalize
    // both spellings before any @Value binding so every client sees the same policy.
    if (!environment.getProperty("MAVEN_REPOSITORY_ONLY", Boolean.class, false)
        && !environment.getProperty("maven.repository-only", Boolean.class, false)) return;

    environment
        .getPropertySources()
        .addFirst(
            new MapPropertySource(
                "repositoryOnly",
                Map.of(
                    "maven.repository-only", true,
                    "spring.ai.mcp.client.enabled", false,
                    "spring.ai.mcp.client.toolcallback.enabled", false,
                    "context7.enabled", false)));

    // A native image may already have the client wired in at build time. Fail before any
    // singleton is created instead of relying on a runtime property to change the AOT graph.
    context.addBeanFactoryPostProcessor(
        factory -> {
          if (factory.getBeanNamesForType(McpClientAutoConfiguration.class, true, false).length
              > 0) {
            throw new IllegalStateException(
                "Repository-only mode requires the -noc7 native image or the JVM build");
          }
        });
  }
}
