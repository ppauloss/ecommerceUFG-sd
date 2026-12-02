package aula.sd.ecommerce.estoque;

import aula.sd.ecommerce.grpc.CadastrarProdutoRequest;
import aula.sd.ecommerce.grpc.ConsultarEstoqueRequest;
import aula.sd.ecommerce.grpc.ConsultarEstoqueResponse;
import aula.sd.ecommerce.grpc.EstoqueServiceGrpc;
import aula.sd.ecommerce.grpc.ListarProdutosRequest;
import aula.sd.ecommerce.grpc.ListarProdutosResponse;
import aula.sd.ecommerce.grpc.ProdutoProto;
import aula.sd.ecommerce.grpc.ReservarEstoqueRequest;
import aula.sd.ecommerce.grpc.ReservarEstoqueResponse;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.grpc.server.service.GrpcService;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

// Implementa o servidor gRPC do estoque persistindo todos os produtos e preços no banco via Spring Data JPA.
@GrpcService
public class EstoqueServiceImpl extends EstoqueServiceGrpc.EstoqueServiceImplBase {

    private static final Logger LOGGER = LoggerFactory.getLogger(EstoqueServiceImpl.class);

    private final ProdutoRepository repository;
    private final boolean simularQueda;

    public EstoqueServiceImpl(ProdutoRepository repository,
                              @Value("${app.resiliencia.simular-queda:false}") boolean simularQueda) {
        this.repository = repository;
        this.simularQueda = simularQueda;
    }

    private boolean verificarQuedaSimulada(String operacao, StreamObserver<?> responseObserver) {
        if (simularQueda) {
            LOGGER.error("[RESILIENCIA][ESTOQUE] SIMULAR_QUEDA=true ativo — rejeitando '{}' com Status.UNAVAILABLE", operacao);
            responseObserver.onError(Status.UNAVAILABLE
                    .withDescription("estoque-service temporariamente indisponível (simulação de queda ativa)")
                    .asRuntimeException());
            return true;
        }
        return false;
    }

    @Override
    public void consultarEstoque(ConsultarEstoqueRequest request,
                                 StreamObserver<ConsultarEstoqueResponse> responseObserver) {
        if (verificarQuedaSimulada("ConsultarEstoque", responseObserver)) return;

        LOGGER.info("[ESTOQUE] Consultando estoque do item='{}'", request.getItem());
        Optional<Produto> opt = repository.findByItemIgnoreCase(request.getItem().trim());

        ConsultarEstoqueResponse response = ConsultarEstoqueResponse.newBuilder()
                                                                    .setQuantidadeDisponivel(opt.map(Produto::getQuantidade).orElse(0))
                                                                    .setPreco(opt.map(Produto::getPreco).orElse(0.0))
                                                                    .build();

        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }

    @Override
    @Transactional
    public void cadastrarProduto(CadastrarProdutoRequest request,
                                 StreamObserver<ProdutoProto> responseObserver) {
        if (verificarQuedaSimulada("CadastrarProduto", responseObserver)) return;

        String nomeItem = request.getItem().trim().toLowerCase();
        double precoInformado = request.getPreco() > 0 ? request.getPreco() : 299.90;
        Optional<Produto> existente = repository.findByItemIgnoreCase(nomeItem);

        Produto salvo;
        if (existente.isPresent()) {
            Produto produto = existente.get();
            produto.setQuantidade(produto.getQuantidade() + request.getQuantidade());
            if (request.getPreco() > 0) {
                produto.setPreco(request.getPreco());
            }
            salvo = repository.save(produto);
            LOGGER.info("[ESTOQUE] Estoque atualizado no banco: item='{}', novaQtd={}, preco={}",
                    salvo.getItem(), salvo.getQuantidade(), salvo.getPreco());
        } else {
            salvo = repository.save(new Produto(nomeItem, request.getQuantidade(), precoInformado));
            LOGGER.info("[ESTOQUE] Novo produto salvo no banco: id={}, item='{}', qtd={}, preco={}",
                    salvo.getId(), salvo.getItem(), salvo.getQuantidade(), salvo.getPreco());
        }

        ProdutoProto response = ProdutoProto.newBuilder()
                                            .setId(salvo.getId().toString())
                                            .setItem(salvo.getItem())
                                            .setQuantidade(salvo.getQuantidade())
                                            .setPreco(salvo.getPreco())
                                            .build();

        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }

    @Override
    public void listarProdutos(ListarProdutosRequest request,
                               StreamObserver<ListarProdutosResponse> responseObserver) {
        if (verificarQuedaSimulada("ListarProdutos", responseObserver)) return;

        List<Produto> produtos = repository.findAll();
        LOGGER.info("[ESTOQUE] Listando {} produto(s) persistidos no banco", produtos.size());

        ListarProdutosResponse.Builder builder = ListarProdutosResponse.newBuilder();
        for (Produto p : produtos) {
            builder.addProdutos(ProdutoProto.newBuilder()
                                            .setId(p.getId().toString())
                                            .setItem(p.getItem())
                                            .setQuantidade(p.getQuantidade())
                                            .setPreco(p.getPreco())
                                            .build());
        }

        responseObserver.onNext(builder.build());
        responseObserver.onCompleted();
    }

    @Override
    @Transactional
    public void reservarEstoque(ReservarEstoqueRequest request,
                                StreamObserver<ReservarEstoqueResponse> responseObserver) {
        if (verificarQuedaSimulada("ReservarEstoque", responseObserver)) return;

        LOGGER.info("[ESTOQUE] Solicitacao de reserva: item='{}', qtd={}", request.getItem(), request.getQuantidade());
        Optional<Produto> opt = repository.findByItemIgnoreCase(request.getItem().trim());

        if (opt.isEmpty()) {
            ReservarEstoqueResponse response = ReservarEstoqueResponse.newBuilder()
                                                                      .setSucesso(false)
                                                                      .setQuantidadeRestante(0)
                                                                      .setMensagem("Produto não encontrado no catálogo.")
                                                                      .setPrecoUnitario(0.0)
                                                                      .build();
            responseObserver.onNext(response);
            responseObserver.onCompleted();
            return;
        }

        Produto produto = opt.get();
        if (produto.getQuantidade() < request.getQuantidade()) {
            LOGGER.warn("[ESTOQUE] Estoque insuficiente para item='{}': pedido={}, disponivel={}",
                    produto.getItem(), request.getQuantidade(), produto.getQuantidade());
            ReservarEstoqueResponse response = ReservarEstoqueResponse.newBuilder()
                                                                      .setSucesso(false)
                                                                      .setQuantidadeRestante(produto.getQuantidade())
                                                                      .setMensagem("Estoque insuficiente (disponível: " + produto.getQuantidade() + ").")
                                                                      .setPrecoUnitario(produto.getPreco())
                                                                      .build();
            responseObserver.onNext(response);
            responseObserver.onCompleted();
            return;
        }

        // Dá baixa (altera a quantidade) diretamente na linha da tabela produtos no banco de dados.
        produto.setQuantidade(produto.getQuantidade() - request.getQuantidade());
        Produto atualizado = repository.save(produto);
        LOGGER.info("[ESTOQUE] Baixa concluida no banco: item='{}', restante={}", atualizado.getItem(), atualizado.getQuantidade());

        ReservarEstoqueResponse response = ReservarEstoqueResponse.newBuilder()
                                                                  .setSucesso(true)
                                                                  .setQuantidadeRestante(atualizado.getQuantidade())
                                                                  .setMensagem("Compra confirmada e estoque atualizado.")
                                                                  .setPrecoUnitario(atualizado.getPreco())
                                                                  .build();

        responseObserver.onNext(response);
        responseObserver.onCompleted();
    }
}
