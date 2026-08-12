package com.easyrent.backend.global.logging;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.joran.JoranConfigurator;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.MDC;

/**
 * logback-spring.xml 의 prod 블록(파일 JSON appender)이 실제로 기동되고, 한 줄에 유효한 JSON 이 떨어지는지 검증한다.
 *
 * <p>{@code <springProfile>} 은 Spring Boot 가 주입하는 확장 태그라 순수 Joran 으로는 못 읽으므로, prod 블록만 뽑아내 동일한 설정으로
 * 구동한다.
 */
class LogbackJsonConfigTest {

  @Test
  void prodProfileWritesOneJsonObjectPerLine(@TempDir Path tempDir) throws Exception {
    String xml = Files.readString(Path.of("src/main/resources/logback-spring.xml"));
    String prodBlock = extractProdBlock(xml);
    String header = xml.substring(0, xml.indexOf("<springProfile"));
    String config = header + prodBlock + "\n</configuration>\n";
    config = config.replace("${LOG_DIR:-/app/logs}", tempDir.toString());

    LoggerContext context = new LoggerContext();
    // 수동 생성한 LoggerContext 는 MDCAdapter 가 비어 있다. 정적 MDC 와 같은 어댑터를 붙여야
    // MDC 값이 이벤트에 실린다(운영에서는 Spring Boot 가 알아서 붙여준다).
    context.setMDCAdapter(MDC.getMDCAdapter());
    JoranConfigurator configurator = new JoranConfigurator();
    configurator.setContext(context);
    configurator.doConfigure(new ByteArrayInputStream(config.getBytes(StandardCharsets.UTF_8)));

    ch.qos.logback.classic.Logger app = context.getLogger("com.easyrent.backend.sample");
    MDC.put("traceId", "abcd1234");
    MDC.put("clientIp", "10.0.0.1");
    app.info("quote \" backslash \\ newline \n tab \t end");
    app.error("boom", new IllegalStateException("bang"));
    MDC.clear();

    ch.qos.logback.classic.Logger security = context.getLogger(SecurityAuditLogger.LOGGER_NAME);
    security.info("security_event eventType=test result=SUCCESS");
    context.stop();

    ObjectMapper mapper = new ObjectMapper();

    List<String> appLines =
        Files.readAllLines(tempDir.resolve("easyrent.jsonl"), StandardCharsets.UTF_8);
    assertThat(appLines).hasSize(2);
    JsonNode first = mapper.readTree(appLines.get(0));
    assertThat(first.get("level").asText()).isEqualTo("INFO");
    assertThat(first.get("logger").asText()).isEqualTo("com.easyrent.backend.sample");
    assertThat(first.get("traceId").asText()).isEqualTo("abcd1234");
    assertThat(first.get("clientIp").asText()).isEqualTo("10.0.0.1");
    assertThat(first.get("message").asText()).contains("quote \"", "backslash \\");
    assertThat(first.has("timestamp")).isTrue();
    assertThat(first.has("thread")).isTrue();

    JsonNode second = mapper.readTree(appLines.get(1));
    assertThat(second.get("level").asText()).isEqualTo("ERROR");
    assertThat(second.get("stackTrace").asText()).contains("IllegalStateException");

    // SECURITY 로거는 additivity=false 라 애플리케이션 파일이 아닌 전용 파일에만 남는다.
    List<String> securityLines =
        Files.readAllLines(tempDir.resolve("security.jsonl"), StandardCharsets.UTF_8);
    assertThat(securityLines).hasSize(1);
    assertThat(mapper.readTree(securityLines.get(0)).get("message").asText())
        .contains("eventType=test");
  }

  private String extractProdBlock(String xml) {
    int start = xml.indexOf("<springProfile name=\"prod\">");
    assertThat(start).isPositive();
    int end = xml.indexOf("</springProfile>", start);
    assertThat(end).isPositive();
    return xml.substring(start + "<springProfile name=\"prod\">".length(), end);
  }
}
