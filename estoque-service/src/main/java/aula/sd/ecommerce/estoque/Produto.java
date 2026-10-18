package aula.sd.ecommerce.estoque;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

// Entidade JPA que representa uma linha na tabela "produtos" do banco (Aula 6).
@Entity
@Table(name = "produtos")
public class Produto {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true, columnDefinition = "text")
    private String item;

    @Column(nullable = false)
    private Integer quantidade;

    @Column(nullable = false, columnDefinition = "double precision default 299.90")
    private Double preco;

    protected Produto() {
    }

    public Produto(String item, Integer quantidade, Double preco) {
        this.item = item;
        this.quantidade = quantidade;
        this.preco = preco;
    }

    public UUID getId() {
        return id;
    }

    public String getItem() {
        return item;
    }

    public Integer getQuantidade() {
        return quantidade;
    }

    public void setQuantidade(Integer quantidade) {
        this.quantidade = quantidade;
    }

    public Double getPreco() {
        return preco != null ? preco : 299.90;
    }

    public void setPreco(Double preco) {
        this.preco = preco;
    }
}
