package com.growthon.shimpyogi.global.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class SwaggerConfig {

    @Bean
    public OpenAPI shimpyogilOpenAPI() {
        return new OpenAPI()
            .info(new Info()
                .title("쉼표길 백엔드 API 명세서")
                .description("어르신 배려 도보·대중교통 길찾기 및 OCR 목적지 인식 API")
                .version("v1.0.0"))
            .servers(List.of(
                new Server().url("https://shimpyogil-api.duckdns.org").description("운영 서버 (HTTPS)"),
                new Server().url("http://localhost:8080").description("로컬 개발 서버")
            ));
    }
}
