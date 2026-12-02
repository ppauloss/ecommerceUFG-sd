package aula.sd.ecommerce;

import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
public class GrpcExceptionHandler {

    @ExceptionHandler(ServicoIndisponivelException.class)
    public ResponseEntity<Map<String, Object>> tratarIndisponibilidade(ServicoIndisponivelException ex) {
        HttpStatus statusHttp = ex.getCodigoGrpc() == Status.Code.DEADLINE_EXCEEDED
                ? HttpStatus.GATEWAY_TIMEOUT
                : HttpStatus.SERVICE_UNAVAILABLE;

        Map<String, Object> corpo = Map.of(
                "erro", statusHttp.name(),
                "servico", ex.getServico(),
                "tentativas", ex.getTentativas(),
                "codigoGrpc", ex.getCodigoGrpc().name(),
                "mensagem", String.format(
                        "O microsserviço '%s' está temporariamente indisponível após %d tentativas automáticas (retry/backoff).",
                        ex.getServico(), ex.getTentativas()
                )
        );

        return ResponseEntity.status(statusHttp).body(corpo);
    }

    @ExceptionHandler(StatusRuntimeException.class)
    public ResponseEntity<Map<String, Object>> tratar(StatusRuntimeException exception) {
        Status.Code code = exception.getStatus().getCode();
        if (code == Status.Code.UNAVAILABLE) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                                 .body(Map.of("erro", "SERVICE_UNAVAILABLE", "mensagem", "Microsserviço interno indisponível"));
        }
        if (code == Status.Code.DEADLINE_EXCEEDED) {
            return ResponseEntity.status(HttpStatus.GATEWAY_TIMEOUT)
                                 .body(Map.of("erro", "GATEWAY_TIMEOUT", "mensagem", "Tempo limite excedido na comunicação gRPC"));
        }

        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                             .body(Map.of("erro", "GRPC_ERROR", "mensagem", "Erro na comunicação gRPC: " + code));
    }
}
