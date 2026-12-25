package com.lean.techgauge.common;

import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.media.StringSchema;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Describes the {@value RequestId#HEADER} header on every response of the API description (AUD A5). */
@Configuration
class RequestIdOpenApi {

    @Bean
    OpenApiCustomizer requestIdHeader() {
        Header header = new Header()
                .description("The request's ID, also in the log lines and the audit entries of the request.")
                .schema(new StringSchema());
        return openApi -> openApi.getPaths().values().forEach(path -> path.readOperations()
                .forEach(operation -> operation.getResponses().values()
                        .forEach(response -> response.addHeaderObject(RequestId.HEADER, header))));
    }
}
