package br.com.biminspector.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class HttpClientConfig {

    /** Cliente HTTP com timeouts curtos, usado nas verificações de saúde. */
    @Bean
    RestClient healthRestClient(RestClient.Builder builder, IntegrationProperties properties) {
        var requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.healthTimeout());
        requestFactory.setReadTimeout(properties.healthTimeout());
        return builder.requestFactory(requestFactory).build();
    }
}
