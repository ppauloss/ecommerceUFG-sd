package aula.sd.ecommerce;

import aula.sd.ecommerce.grpc.CriarPedidoRequest;
import aula.sd.ecommerce.grpc.CriarPedidoResponse;
import aula.sd.ecommerce.grpc.ListarPedidosRequest;
import aula.sd.ecommerce.grpc.ListarPedidosResponse;
import aula.sd.ecommerce.grpc.PedidoServiceGrpc;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/pedidos")
public class PedidoController {

    private static final Logger LOGGER = LoggerFactory.getLogger(PedidoController.class);

    private final PedidoServiceGrpc.PedidoServiceBlockingStub pedidosService;
    private final GrpcResilienceExecutor resilience;

    public PedidoController(PedidoServiceGrpc.PedidoServiceBlockingStub pedidosService,
                            GrpcResilienceExecutor resilience) {
        this.pedidosService = pedidosService;
        this.resilience = resilience;
    }

    @GetMapping
    public ResponseEntity<List<Map<String, Object>>> listar() {
        ListarPedidosResponse resposta = resilience.executarComRetry(
                "pedido-service",
                "ListarPedidos",
                () -> pedidosService.listarPedidos(ListarPedidosRequest.getDefaultInstance())
        );

        List<Map<String, Object>> lista = resposta.getPedidosList().stream()
                .map(p -> Map.<String, Object>of(
                        "id", p.getId(),
                        "item", p.getItem(),
                        "quantidade", p.getQuantidade(),
                        "status", p.getStatus(),
                        "valorTotal", p.getValorTotal()
                ))
                .toList();

        return ResponseEntity.ok(lista);
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> criar(@Valid @RequestBody PedidoRequest pedido) {
        LOGGER.info("[GATEWAY] Pedido recebido: item={}, quantidade={}", pedido.item(), pedido.quantidade());

        CriarPedidoRequest request = CriarPedidoRequest.newBuilder()
                .setItem(pedido.item())
                .setQuantidade(pedido.quantidade())
                .build();

        CriarPedidoResponse resposta = resilience.executarComRetry(
                "pedido-service",
                "CriarPedido",
                () -> pedidosService.criarPedido(request)
        );

        Map<String, Object> corpo = Map.of(
                "id", resposta.getPedidoId(),
                "status", resposta.getStatus(),
                "mensagem", resposta.getMensagem(),
                "valorTotal", resposta.getValorTotal()
        );

        return ResponseEntity.status(HttpStatus.CREATED).body(corpo);
    }
}
