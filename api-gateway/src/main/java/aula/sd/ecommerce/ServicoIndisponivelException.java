package aula.sd.ecommerce;

import io.grpc.Status;

// Exceção de domínio lançada quando um microsserviço gRPC permanece indisponível após todas as tentativas de retry.
public class ServicoIndisponivelException extends RuntimeException {

    private final String servico;
    private final int tentativas;
    private final Status.Code codigoGrpc;

    public ServicoIndisponivelException(String servico, int tentativas, Status.Code codigoGrpc, String detalhe) {
        super(detalhe);
        this.servico = servico;
        this.tentativas = tentativas;
        this.codigoGrpc = codigoGrpc;
    }

    public String getServico() {
        return servico;
    }

    public int getTentativas() {
        return tentativas;
    }

    public Status.Code getCodigoGrpc() {
        return codigoGrpc;
    }
}
