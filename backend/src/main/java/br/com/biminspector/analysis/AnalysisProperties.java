package br.com.biminspector.analysis;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Execução das análises. Os limites de memória e CPU de cada análise ficam no BIM Engine; aqui
 * ficam a concorrência e o prazo de espera pela resposta dele.
 *
 * @param engineTimeout prazo para o BIM Engine responder, maior que o tempo limite dele
 * @param concurrency análises enviadas ao mesmo tempo ao BIM Engine
 * @param queueCapacity análises aguardando vaga; acima disso o pedido é recusado com 503
 */
@ConfigurationProperties(prefix = "bim-inspector.analysis")
public record AnalysisProperties(
        @DefaultValue("15m") Duration engineTimeout,
        @DefaultValue("2") int concurrency,
        @DefaultValue("20") int queueCapacity) {
}
