package ua.fictionallibrary.digital_lib.security.config;

import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {
    @Bean
    public OpenAPI digitalLibOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Digital library API")
                        .description("API електронної бібліотеки: каталог оцифрованих і фізичних книг, замовлення на оцифрування, читацькі квитки, улюблене й закладки"))
                .addSecurityItem(new SecurityRequirement().addList("BearerAuth"))
                .components(new Components().addSecuritySchemes("BearerAuth",
                        new SecurityScheme()
                                .name("BearerAuth")
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")
                                .description("Введіть JWT токен авторизації у форматі Bearer <token>")));
    }
}
