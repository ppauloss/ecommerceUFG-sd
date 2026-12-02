package aula.sd.ecommerce;

import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.function.Supplier;

// Executor de resiliência do API Gateway: aplica retries automáticos com backoff exponencial
// em chamadas gRPC e registra cada tentativa no stdout (visível no Google Cloud Logging).
@Component
public class GrpcResilienceExecutor {

    private static final Logger LOGGER = LoggerFactory.getLogger(GrpcResilienceExecutor.class);

    private final int maxTentativas;
    private final long backoffInicialMs;

    public GrpcResilienceExecutor(@Value("${app.resiliencia.max-tentativas:3}") int maxTentativas,
                                  @Value("${app.resiliencia.backoff-ms:500}") long backoffInicialMs) {
        this.maxTentativas = Math.max(1, maxTentativas);
        this.backoffInicialMs = Math.max(100, backoffInicialMs);
    }

    public <T> T executarComRetry(String servico, String operacao, Supplier<T> chamadaGrpc) {
        long esperaMs = backoffInicialMs;
        Status.Code ultimoCodigo = Status.Code.UNAVAILABLE;
        String ultimoDetalhe = "Serviço indisponível";

        for (int tentativa = 1; tentativa <= maxTentativas; tentativa++) {
            try {
                if (tentativa > 1) {
                    LOGGER.info("[RESILIENCIA][GATEWAY] Tentativa {}/{} chamando {}.{}...",
                            tentativa, maxTentativas, servico, operacao);
                }
                return chamadaGrpc.get();
            } catch (StatusRuntimeException ex) {
                Status.Code code = ex.getStatus().getCode();
                boolean transitorio = code == Status.Code.UNAVAILABLE
                        || code == Status.Code.DEADLINE_EXCEEDED
                        || code == Status.Code.UNKNOWN;

                if (!transitorio) {
                    throw ex;
                }

                ultimoCodigo = code;
                ultimoDetalhe = ex.getStatus().getDescription() != null
                        ? ex.getStatus().getDescription()
                        : ex.getMessage();

                LOGGER.warn("[RESILIENCIA][GATEWAY] Falha em {}.{} na tentativa {}/{} (codigo={}): {}",
                        servico, operacao, tentativa, maxTentativas, code, ultimoDetalhe);

                if (tentativa < maxTentativas) {
                    LOGGER.info("[RESILIENCIA][GATEWAY] Backoff exponencial: aguardando {}ms...", esperaMs);
                    try {
                        Thread.sleep(esperaMs);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                    esperaMs *= 2;
                }
            }
        }

        LOGGER.error("[RESILIENCIA][GATEWAY] Serviço '{}' indisponível após {} tentativas em '{}'. Retornando erro tratado.",
                servico, maxTentativas, operacao);
        throw new ServicoIndisponivelException(servico, maxTentativas, ultimoCodigo, ultimoDetalhe);
    }
}
