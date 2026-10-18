package aula.sd.ecommerce.estoque;

import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class EstoqueServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(EstoqueServiceApplication.class, args);
    }

    // Se a tabela "produtos" estiver vazia na primeira execução, insere o catálogo inicial com preços reais no banco.
    @Bean
    CommandLineRunner inicializarEstoque(ProdutoRepository repository) {
        return args -> {
            if (repository.count() == 0) {
                repository.save(new Produto("notebook", 10, 4299.00));
                repository.save(new Produto("teclado", 20, 349.90));
                repository.save(new Produto("mouse", 30, 199.90));
                repository.save(new Produto("monitor", 8, 1499.00));
                repository.save(new Produto("headset", 15, 289.90));
                repository.save(new Produto("cadeira gamer", 6, 1199.00));
            }
        };
    }
}
