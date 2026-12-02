package aula.sd.ecommerce.pedido;

import aula.sd.ecommerce.grpc.CriarPedidoRequest;
import aula.sd.ecommerce.grpc.CriarPedidoResponse;
import aula.sd.ecommerce.grpc.EstoqueServiceGrpc;
import aula.sd.ecommerce.grpc.ListarPedidosRequest;
import aula.sd.ecommerce.grpc.ListarPedidosResponse;
import aula.sd.ecommerce.grpc.PedidoProto;
import aula.sd.ecommerce.grpc.PedidoServiceGrpc;
import aula.sd.ecommerce.grpc.ReservarEstoqueRequest;
import aula.sd.ecommerce.grpc.ReservarEstoqueResponse;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.grpc.server.service.GrpcService;

import java.util.List;

// Servidor gRPC de pedidos que atua também como cliente gRPC resiliente do estoque-service.
@GrpcService
public class PedidoServiceImpl extends PedidoServiceGrpc.PedidoServiceImplBase {

    private static final Logger LOGGER = LoggerFactory.getLogger(PedidoServiceImpl.class);

    private final EstoqueServiceGrpc.EstoqueServiceBlockingStub estoque;
    private final PedidoRepository repository;
    private final int maxTentativas;
    private final long backoffInicialMs;

    public PedidoServiceImpl(EstoqueServiceGrpc.EstoqueServiceBlockingStub estoque,
                             PedidoRepository repository,
                             @Value("${app.resiliencia.max-tentativas:3}") int maxTentativas,
                             @Value("${app.resiliencia.backoff-ms:500}") long backoffInicialMs) {
        this.estoque = estoque;
        this.repository = repository;
        this.maxTentativas = Math.max(1, maxTentativas);
        this.backoffInicialMs = Math.max(100, backoffInicialMs);
    }

    @Override
    public void criarPedido(CriarPedidoRequest request, StreamObserver<CriarPedidoResponse> responseObserver) {
        String itemLimpo = request.getItem().trim().toLowerCase();
        LOGGER.info("[PEDIDOS] Criando pedido: item='{}', quantidade={}", itemLimpo, request.getQuantidade());

        ReservarEstoqueRequest reserva = ReservarEstoqueRequest.newBuilder()
                                                               .setItem(itemLimpo)
                                                               .setQuantidade(request.getQuantidade())
                                                               .build();

        ReservarEstoqueResponse respostaEstoque = chamarEstoqueComRetry(reserva);

        if (respostaEstoque == null) {
            // FALLBACK GRACIOSO: estoque-service caiu e falhou em todas as tentativas.
            // Em vez de derrubar a aplicação ou perder o pedido do cliente, registramos como PENDENTE_ESTOQUE.
            Pedido pedidoPendente = repository.save(new Pedido(
                    itemLimpo,
                    request.getQuantidade(),
                    "PENDENTE_ESTOQUE",
                    0.0
            ));

            String msgFallback = String.format(
                    "Estoque temporariamente indisponível após %d tentativas (retry/backoff). "
                            + "Pedido salvo em contingência (PENDENTE_ESTOQUE) para processamento posterior.",
                    maxTentativas
            );
            LOGGER.warn("[RESILIENCIA][FALLBACK] Pedido id={} salvo como PENDENTE_ESTOQUE no PostgreSQL.", pedidoPendente.getId());

            CriarPedidoResponse response = CriarPedidoResponse.newBuilder()
                                                              .setPedidoId(pedidoPendente.getId().toString())
                                                              .setStatus(pedidoPendente.getStatus())
                                                              .setMensagem(msgFallback)
                                                              .setValorTotal(0.0)
                                                              .build();
            responseObserver.onNext(response);
            responseObserver.onCompleted();
            return;
        }

        boolean aceito = respostaEstoque.getSucesso();
        double valorTotal = respostaEstoque.getPrecoUnitario() * request.getQuantidade();

        Pedido pedido = repository.save(new Pedido(
                itemLimpo,
                request.getQuantidade(),
                aceito ? "ACEITO" : "REJEITADO",
                valorTotal
        ));

        LOGGER.info("[PEDIDOS] Pedido salvo no banco: id={}, status={}, valorTotal={}",
                pedido.getId(), pedido.getStatus(), pedido.getValorTotal());

        CriarPedidoResponse response = CriarPedidoResponse.newBuilder()
                                                          .setPedidoId(pedido.getId().toString())
                                                          .setStatus(pedido.getStatus())
                                                          .setMensagem(respostaEstoque.getMensagem())
                                                          .setValorTotal(pedido.getValorTotal())
                                                          .build();

        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }

    // Executa chamada gRPC ao estoque-service com retries automáticos e backoff exponencial.
    private ReservarEstoqueResponse chamarEstoqueComRetry(ReservarEstoqueRequest reserva) {
        long esperaMs = backoffInicialMs;

        for (int tentativa = 1; tentativa <= maxTentativas; tentativa++) {
            try {
                if (tentativa > 1) {
                    LOGGER.info("[RESILIENCIA][RETRY] Executando tentativa {}/{} em estoque-service.ReservarEstoque...",
                            tentativa, maxTentativas);
                }
                return estoque.reservarEstoque(reserva);
            } catch (StatusRuntimeException ex) {
                Status.Code code = ex.getStatus().getCode();
                boolean transitorio = code == Status.Code.UNAVAILABLE
                        || code == Status.Code.DEADLINE_EXCEEDED
                        || code == Status.Code.UNKNOWN;

                if (!transitorio) {
                    LOGGER.error("[RESILIENCIA] Erro não transitório do estoque-service (code={}): {}", code, ex.getMessage());
                    throw ex;
                }

                LOGGER.warn("[RESILIENCIA][RETRY] Falha ao contatar estoque-service na tentativa {}/{} (codigo={}): {}",
                        tentativa, maxTentativas, code, ex.getStatus().getDescription());

                if (tentativa < maxTentativas) {
                    LOGGER.info("[RESILIENCIA][BACKOFF] Aguardando {}ms antes da próxima tentativa...", esperaMs);
                    try {
                        Thread.sleep(esperaMs);
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        break;
                    }
                    esperaMs *= 2; // Backoff exponencial: 500ms -> 1000ms -> 2000ms
                }
            }
        }

        LOGGER.error("[RESILIENCIA][QUEDA] estoque-service permaneceu indisponível após {} tentativas. Acionando fallback.",
                maxTentativas);
        return null;
    }

    @Override
    public void listarPedidos(ListarPedidosRequest request, StreamObserver<ListarPedidosResponse> responseObserver) {
        List<Pedido> pedidos = repository.findAll();
        LOGGER.info("[PEDIDOS] Listando {} pedido(s) do banco de dados", pedidos.size());

        ListarPedidosResponse.Builder builder = ListarPedidosResponse.newBuilder();
        for (Pedido p : pedidos) {
            builder.addPedidos(PedidoProto.newBuilder()
                                          .setId(p.getId().toString())
                                          .setItem(p.getItem())
                                          .setQuantidade(p.getQuantidade())
                                          .setStatus(p.getStatus())
                                          .setValorTotal(p.getValorTotal())
                                          .build());
        }

        responseObserver.onNext(builder.build());
        responseObserver.onCompleted();
    }
}
