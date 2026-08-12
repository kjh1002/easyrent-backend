package com.easyrent.backend.global.config;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Gemini API 호출용 듀얼 버킷 레이트리미터.
 *
 * <p>RPM(분당 요청 수)·TPM(분당 토큰 수) 두 축을 동시에 통과해야 호출이 허용된다. Tier1(300 RPM / 2M TPM)의 80% 마진 권장.
 */
@Configuration
public class GeminiRateLimiterConfig {

  @Bean(name = "geminiRpmBucket")
  public Bucket geminiRpmBucket(@Value("${gemini.bucket.rpm:240}") long rpm) {
    Bandwidth limit =
        Bandwidth.builder().capacity(rpm).refillGreedy(rpm, Duration.ofMinutes(1)).build();
    return Bucket.builder().addLimit(limit).build();
  }

  @Bean(name = "geminiTpmBucket")
  public Bucket geminiTpmBucket(@Value("${gemini.bucket.tpm:1600000}") long tpm) {
    Bandwidth limit =
        Bandwidth.builder().capacity(tpm).refillGreedy(tpm, Duration.ofMinutes(1)).build();
    return Bucket.builder().addLimit(limit).build();
  }
}
