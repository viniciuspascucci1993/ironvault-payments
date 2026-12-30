package com.ironvault.payments.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.deser.std.StdDeserializer;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.module.SimpleModule;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/*
 * Configuração global do JSON. O tipo de retorno precisa ser JsonMapper:
 * com ObjectMapper, o Spring Boot 4 cria outro e ignora este.
 */
@Configuration
public class JacksonConfig {

    @Bean
    public JsonMapper jsonMapper() {
        SimpleModule module = new SimpleModule();

        // Aceita data com Z, com fuso ou sem fuso (formato antigo, lido como UTC)
        module.addDeserializer(Instant.class, new StdDeserializer<>(Instant.class) {
            @Override
            public Instant deserialize(JsonParser p, DeserializationContext ctx) {
                String text = p.getString();
                try {
                    return Instant.parse(text);
                } catch (Exception e) {
                    try {
                        return OffsetDateTime.parse(text).toInstant();
                    } catch (Exception e2) {
                        return LocalDateTime.parse(text).toInstant(ZoneOffset.UTC);
                    }
                }
            }
        });

        return JsonMapper.builder()
                .findAndAddModules()
                .addModule(module)
                // Campo boolean ou numerico ausente vira false ou 0, como no Jackson 2
                .disable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
                .build();
    }
}
