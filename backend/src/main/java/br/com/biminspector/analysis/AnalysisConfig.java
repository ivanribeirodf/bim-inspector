package br.com.biminspector.analysis;

import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.web.client.RestClient;

import br.com.biminspector.config.IntegrationProperties;

@Configuration
class AnalysisConfig {

    /** Executa as análises fora da requisição HTTP, com concorrência e fila limitadas. */
    @Bean(destroyMethod = "shutdown")
    ThreadPoolTaskExecutor analysisExecutor(AnalysisProperties properties) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setThreadNamePrefix("analysis-");
        executor.setCorePoolSize(properties.concurrency());
        executor.setMaxPoolSize(properties.concurrency());
        executor.setQueueCapacity(properties.queueCapacity());
        executor.initialize();
        return executor;
    }

    /** Cliente do BIM Engine com prazo longo de leitura: a análise de um modelo grande demora. */
    @Bean
    RestClient bimEngineRestClient(RestClient.Builder builder, IntegrationProperties integrations,
            AnalysisProperties properties) {
        var requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(5));
        requestFactory.setReadTimeout(properties.engineTimeout());
        return builder.clone().baseUrl(integrations.bimEngineUrl()).requestFactory(requestFactory).build();
    }
}
