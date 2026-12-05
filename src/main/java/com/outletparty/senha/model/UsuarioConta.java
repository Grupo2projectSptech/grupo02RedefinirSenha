package com.outletparty.senha.model;

import jakarta.persistence.*;

/**
 * Visão MÍNIMA da tabela "usuarios", que pertence ao backend principal.
 * Este serviço só lê nome/e-mail e troca a senha; não cria nem apaga usuários
 * e nunca altera o esquema (spring.jpa.hibernate.ddl-auto=none).
 */
@Entity
@Table(name = "usuarios")
public class UsuarioConta {

    @Id
    private Long id;

    @Column(name = "name", insertable = false, updatable = false)
    private String nome;

    @Column(insertable = false, updatable = false)
    private String email;

    @Column(nullable = false)
    private String password;

    protected UsuarioConta() {
    }

    public UsuarioConta(Long id, String nome, String email, String password) {
        this.id = id;
        this.nome = nome;
        this.email = email;
        this.password = password;
    }

    public Long getId() { return id; }
    public String getNome() { return nome; }
    public String getEmail() { return email; }
    public String getPassword() { return password; }

    public void trocarSenha(String hashBcrypt) {
        this.password = hashBcrypt;
    }
}
