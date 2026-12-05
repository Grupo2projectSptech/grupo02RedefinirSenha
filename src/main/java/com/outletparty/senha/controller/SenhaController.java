package com.outletparty.senha.controller;

import com.outletparty.senha.dto.EsqueciSenhaRequest;
import com.outletparty.senha.dto.MensagemResponse;
import com.outletparty.senha.dto.RedefinirSenhaRequest;
import com.outletparty.senha.dto.ValidarCodigoRequest;
import com.outletparty.senha.service.RedefinicaoSenhaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/senha")
@Tag(name = "Redefinição de senha", description = "Esqueci minha senha: código por e-mail e troca de senha")
public class SenhaController {

    private final RedefinicaoSenhaService service;

    public SenhaController(RedefinicaoSenhaService service) {
        this.service = service;
    }

    @PostMapping("/esqueci")
    @Operation(summary = "Envia o código de 6 dígitos para o e-mail",
            description = "Responde 202 com a mesma mensagem exista ou não o e-mail (evita enumeração de usuários).")
    @ApiResponses({
            @ApiResponse(responseCode = "202", description = "Pedido aceito"),
            @ApiResponse(responseCode = "400", description = "E-mail inválido"),
            @ApiResponse(responseCode = "429", description = "Pediu de novo antes do intervalo ou excesso de pedidos do IP")
    })
    public ResponseEntity<MensagemResponse> esqueci(@Valid @RequestBody EsqueciSenhaRequest dto,
                                                    HttpServletRequest request) {
        service.solicitarCodigo(dto.email(), request.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(new MensagemResponse(
                "Se o e-mail estiver cadastrado, você vai receber um código em instantes."));
    }

    @PostMapping("/validar-codigo")
    @Operation(summary = "Confere o código (sem trocar a senha)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Código válido"),
            @ApiResponse(responseCode = "400", description = "Código inválido ou expirado"),
            @ApiResponse(responseCode = "429", description = "Tentativas esgotadas; o código foi descartado")
    })
    public ResponseEntity<MensagemResponse> validar(@Valid @RequestBody ValidarCodigoRequest dto) {
        service.validarCodigo(dto.email(), dto.codigo());
        return ResponseEntity.ok(new MensagemResponse("Código válido"));
    }

    @PostMapping("/redefinir")
    @Operation(summary = "Troca a senha usando o código recebido")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Senha alterada"),
            @ApiResponse(responseCode = "400", description = "Código inválido/expirado ou senha fora da regra"),
            @ApiResponse(responseCode = "429", description = "Tentativas esgotadas; o código foi descartado")
    })
    public ResponseEntity<MensagemResponse> redefinir(@Valid @RequestBody RedefinirSenhaRequest dto,
                                                      HttpServletRequest request) {
        service.redefinirSenha(dto.email(), dto.codigo(), dto.novaSenha(), request.getRemoteAddr());
        return ResponseEntity.ok(new MensagemResponse("Senha alterada com sucesso. Faça login com a nova senha."));
    }
}
