package com.ubique.prayer.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

	@Bean
	OpenAPI prayerOpenApi() {
		return new OpenAPI()
			.components(new Components().addSecuritySchemes("AdminBearer", new SecurityScheme()
				.type(SecurityScheme.Type.HTTP)
				.scheme("bearer")
				.bearerFormat("JWT")
				.description("관리자 로그인 응답의 accessToken을 입력합니다.")))
			.info(new Info()
			.title("Ubique Prayer API")
			.version("v1")
			.description("Ubique Prayer 백엔드 API 문서"));
	}

}
