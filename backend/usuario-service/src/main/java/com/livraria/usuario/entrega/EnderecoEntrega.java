package com.livraria.usuario.entrega;

import java.time.LocalDateTime;

import com.livraria.usuario.endereco.Endereco;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.EqualsAndHashCode;
import lombok.Getter;

@Entity
@Table(name = "endereco_entrega")
@Getter
@EqualsAndHashCode(of = "id")
public class EnderecoEntrega {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "usuario_id", nullable = false)
    private Long usuarioId;

    @Column(nullable = false)
    private String cep;

    private String rua;

    @Column(nullable = false)
    private String numero;

    private String complemento;

    private String bairro;

    @Column(nullable = false)
    private String cidade;

    @Column(nullable = false)
    private String estado;

    @Getter(AccessLevel.NONE)
    @Column(name = "criado_em", nullable = false)
    private LocalDateTime criadoEm;

    protected EnderecoEntrega() {
    }

    public EnderecoEntrega(Long usuarioId, Endereco endereco, LocalDateTime criadoEm) {
        this.usuarioId = usuarioId;
        this.criadoEm = criadoEm;
        alterar(endereco);
    }

    public void alterar(Endereco endereco) {
        this.cep = endereco.cep();
        this.rua = endereco.rua();
        this.numero = endereco.numero();
        this.complemento = endereco.complemento();
        this.bairro = endereco.bairro();
        this.cidade = endereco.cidade();
        this.estado = endereco.estado();
    }
}
