package com.easyrent.backend.global.config;

import org.springframework.boot.Banner;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

public final class KmsPreflight {

  public static final String FLAG = "--kms-preflight";

  private KmsPreflight() {}

  public static int run() {
    try (ConfigurableApplicationContext context =
        new SpringApplicationBuilder(Config.class)
            .web(WebApplicationType.NONE)
            .bannerMode(Banner.Mode.OFF)
            .run()) {
      String result = context.getBean(KmsDataKey.class).verify();
      System.out.println("PREFLIGHT OK: " + result);
      return 0;
    } catch (Throwable e) {
      Throwable root = e;
      while (root.getCause() != null && root.getCause() != root) {
        root = root.getCause();
      }
      System.out.println("PREFLIGHT FAIL: " + root.getClass().getName() + ": " + root.getMessage());
      return 1;
    }
  }

  @Configuration(proxyBeanMethods = false)
  @Import({OciConfig.class, KmsDataKey.class})
  @ImportAutoConfiguration({DataSourceAutoConfiguration.class, JdbcTemplateAutoConfiguration.class})
  static class Config {}
}
