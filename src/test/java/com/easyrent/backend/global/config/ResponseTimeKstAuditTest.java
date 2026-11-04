package com.easyrent.backend.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.RegexPatternTypeFilter;
import org.springframework.objenesis.ObjenesisStd;

@Tag("unit")
class ResponseTimeKstAuditTest {

  private static final Instant AT = Instant.parse("2026-11-03T06:15:26Z");
  private static final Pattern TIME =
      Pattern.compile("\"(\\d{4}-\\d{2}-\\d{2}[T ]\\d{2}:\\d{2}(:\\d{2})?[^\"]*)\"");

  private final ObjectMapper mapper = new JacksonConfig().objectMapper();

  @Test
  @DisplayName("모든 응답 DTO 의 시각 필드는 한국시간(15:15:26, UTC 표기 없음)으로 직렬화된다")
  void allResponseTimesAreKst() throws Exception {
    ClassPathScanningCandidateComponentProvider scanner =
        new ClassPathScanningCandidateComponentProvider(false) {
          @Override
          protected boolean isCandidateComponent(
              org.springframework.beans.factory.annotation.AnnotatedBeanDefinition d) {
            return d.getMetadata().isIndependent();
          }
        };
    scanner.addIncludeFilter(new RegexPatternTypeFilter(Pattern.compile(".*Response$")));

    ObjenesisStd objenesis = new ObjenesisStd();
    List<String> checked = new ArrayList<>();
    List<String> failures = new ArrayList<>();
    for (BeanDefinition bd : scanner.findCandidateComponents("com.easyrent.backend")) {
      Class<?> type = Class.forName(bd.getBeanClassName());
      if (type.isRecord() || type.isInterface() || Modifier.isAbstract(type.getModifiers())) {
        continue;
      }
      Object dto = objenesis.newInstance(type);
      boolean hasTime = false;
      for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
        for (Field f : c.getDeclaredFields()) {
          if (Modifier.isStatic(f.getModifiers()) || f.isAnnotationPresent(JsonIgnore.class)) {
            continue;
          }
          Object value = sample(f.getType());
          if (value == null) continue;
          f.setAccessible(true);
          f.set(dto, value);
          hasTime = true;
        }
      }
      if (!hasTime) continue;
      String json = mapper.writeValueAsString(dto);
      Matcher m = TIME.matcher(json);
      boolean found = false;
      while (m.find()) {
        found = true;
        String v = m.group(1);
        if (!v.contains("15:15:26") || v.endsWith("Z") || v.contains("+00:00")) {
          failures.add(type.getSimpleName() + " -> " + v);
        }
      }
      if (!found) failures.add(type.getSimpleName() + " -> 시각 문자열 없음: " + json);
      checked.add(type.getSimpleName());
    }
    assertThat(checked).isNotEmpty();
    assertThat(failures).as("checked=%s", checked).isEmpty();
  }

  private static Object sample(Class<?> t) {
    if (t == LocalDateTime.class) return LocalDateTime.ofInstant(AT, ZoneId.of("Asia/Seoul"));
    if (t == Date.class) return Date.from(AT);
    if (t == Instant.class) return AT;
    if (t == ZonedDateTime.class) return AT.atZone(ZoneId.of("Asia/Seoul"));
    if (t == OffsetDateTime.class) return AT.atZone(ZoneId.of("Asia/Seoul")).toOffsetDateTime();
    return null;
  }
}
