package aula.sd.ecommerce.estoque;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

// O Spring Data JPA implementa automaticamente save, findAll, count e a busca por item (Aula 6).
public interface ProdutoRepository extends JpaRepository<Produto, UUID> {

    Optional<Produto> findByItemIgnoreCase(String item);
}
