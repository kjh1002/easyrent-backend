package com.easyrent.backend.global.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** OpenAPI(Swagger) 설정 - 서버 URL, JWT 인증 스키마 */
@Configuration
public class SwaggerConfig {

  @Bean
  public OpenAPI openAPI() {
    String jwt = "JWT";
    SecurityRequirement securityRequirement = new SecurityRequirement().addList(jwt);
    Components components =
        new Components()
            .addSecuritySchemes(
                jwt,
                new SecurityScheme()
                    .name(jwt)
                    .type(SecurityScheme.Type.HTTP)
                    .scheme("bearer")
                    .bearerFormat("JWT"));

    return new OpenAPI()
        .servers(
            List.of(
                new Server().url("http://localhost:8080").description("로컬"),
                new Server().url("https://easyrent.example.com").description("운영 (develop 브랜치 배포)"),
                new Server().url("http://localhost:8080").description("로컬")))
        .components(components)
        .addSecurityItem(securityRequirement)
        .info(
            new Info()
                .title("Easyrent API")
                .description(
                    "월세 결제 서비스 API 문서\n\n"
                        + "**로컬 테스트 (토큰 없이)**\n"
                        + "`./gradlew bootRun --args='--spring.profiles.active=dev'` 로 실행 시 "
                        + "토큰 없이 API 테스트 가능\n\n"
                        + "**API 서버**\n"
                        
                        
                        + "token: JWT_EXAMPLE_REMOVED\n\n")
                .version("v1"));
  }
}
