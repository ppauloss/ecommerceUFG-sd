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
import io.grpc.stub.StreamObserver;
import org.springframework.grpc.server.service.GrpcService;

import java.util.List;

// Servidor gRPC de pedidos (porta 9090) que atua também como cliente gRPC do estoque (porta 9091).
@GrpcService
public class PedidoServiceImpl extends PedidoServiceGrpc.PedidoServiceImplBase {

    private final EstoqueServiceGrpc.EstoqueServiceBlockingStub estoque;
    private final PedidoRepository repository;

    public PedidoServiceImpl(EstoqueServiceGrpc.EstoqueServiceBlockingStub estoque, PedidoRepository repository) {
        this.estoque = estoque;
        this.repository = repository;
    }

    @Override
    public void criarPedido(CriarPedidoRequest request, StreamObserver<CriarPedidoResponse> responseObserver) {
        ReservarEstoqueRequest reserva = ReservarEstoqueRequest.newBuilder()
                                                               .setItem(request.getItem().trim())
                                                               .setQuantidade(request.getQuantidade())
                                                               .build();
        ReservarEstoqueResponse respostaEstoque = estoque.reservarEstoque(reserva);

        boolean aceito = respostaEstoque.getSucesso();
        double valorTotal = respostaEstoque.getPrecoUnitario() * request.getQuantidade();

        Pedido pedido = repository.save(new Pedido(
                request.getItem().trim().toLowerCase(),
                request.getQuantidade(),
                aceito ? "ACEITO" : "REJEITADO",
                valorTotal
        ));

        CriarPedidoResponse response = CriarPedidoResponse.newBuilder()
                                                          .setPedidoId(pedido.getId().toString())
                                                          .setStatus(pedido.getStatus())
                                                          .setMensagem(respostaEstoque.getMensagem())
                                                          .setValorTotal(pedido.getValorTotal())
                                                          .build();

        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }

    @Override
    public void listarPedidos(ListarPedidosRequest request, StreamObserver<ListarPedidosResponse> responseObserver) {
        List<Pedido> pedidos = repository.findAll();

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
