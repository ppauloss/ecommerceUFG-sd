package aula.sd.ecommerce;

import aula.sd.ecommerce.grpc.CadastrarProdutoRequest;
import aula.sd.ecommerce.grpc.EstoqueServiceGrpc;
import aula.sd.ecommerce.grpc.ListarProdutosRequest;
import aula.sd.ecommerce.grpc.ListarProdutosResponse;
import aula.sd.ecommerce.grpc.ProdutoProto;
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

// Controller REST no API Gateway que traduz JSON <-> Protobuf e chama o estoque-service via gRPC com retry.
@RestController
@RequestMapping("/produtos")
public class ProdutoController {

    private static final Logger LOGGER = LoggerFactory.getLogger(ProdutoController.class);

    private final EstoqueServiceGrpc.EstoqueServiceBlockingStub estoqueService;
    private final GrpcResilienceExecutor resilience;

    public ProdutoController(EstoqueServiceGrpc.EstoqueServiceBlockingStub estoqueService,
                             GrpcResilienceExecutor resilience) {
        this.estoqueService = estoqueService;
        this.resilience = resilience;
    }

    @GetMapping
    public ResponseEntity<List<Map<String, Object>>> listar() {
        ListarProdutosResponse resposta = resilience.executarComRetry(
                "estoque-service",
                "ListarProdutos",
                () -> estoqueService.listarProdutos(ListarProdutosRequest.getDefaultInstance())
        );

        List<Map<String, Object>> lista = resposta.getProdutosList().stream()
                .map(p -> Map.<String, Object>of(
                        "id", p.getId(),
                        "item", p.getItem(),
                        "quantidade", p.getQuantidade(),
                        "preco", p.getPreco()
                ))
                .toList();

        return ResponseEntity.ok(lista);
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> cadastrar(@Valid @RequestBody ProdutoRequest request) {
        double preco = request.preco() != null ? request.preco() : 299.90;
        LOGGER.info("[GATEWAY] Cadastro de produto recebido: item={}, quantidade={}, preco={}",
                request.item(), request.quantidade(), preco);

        CadastrarProdutoRequest grpcRequest = CadastrarProdutoRequest.newBuilder()
                .setItem(request.item())
                .setQuantidade(request.quantidade())
                .setPreco(preco)
                .build();

        ProdutoProto salvo = resilience.executarComRetry(
                "estoque-service",
                "CadastrarProduto",
                () -> estoqueService.cadastrarProduto(grpcRequest)
        );

        Map<String, Object> corpo = Map.of(
                "id", salvo.getId(),
                "item", salvo.getItem(),
                "quantidade", salvo.getQuantidade(),
                "preco", salvo.getPreco(),
                "mensagem", "Produto cadastrado/atualizado no estoque com sucesso"
        );

        return ResponseEntity.status(HttpStatus.CREATED).body(corpo);
    }
}
