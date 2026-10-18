package aula.sd.ecommerce;

import aula.sd.ecommerce.grpc.EstoqueServiceGrpc;
import aula.sd.ecommerce.grpc.PedidoServiceGrpc;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.grpc.client.GrpcChannelFactory;

@SpringBootApplication
public class EcommerceApplication {

    public static void main(String[] args) {
        SpringApplication.run(EcommerceApplication.class, args);
    }

    // Canal gRPC para o microsserviço de pedidos (porta 9090).
    @Bean
    PedidoServiceGrpc.PedidoServiceBlockingStub pedidosService(GrpcChannelFactory channels) {
        return PedidoServiceGrpc.newBlockingStub(channels.createChannel("pedidos"));
    }

    // Canal gRPC para o microsserviço de estoque/catálogo (porta 9091).
    @Bean
    EstoqueServiceGrpc.EstoqueServiceBlockingStub estoqueService(GrpcChannelFactory channels) {
        return EstoqueServiceGrpc.newBlockingStub(channels.createChannel("estoque"));
    }
}
