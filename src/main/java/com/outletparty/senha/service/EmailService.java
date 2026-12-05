package com.outletparty.senha.service;

import com.outletparty.senha.config.SenhaProperties;
import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Monta e envia os e-mails com o template HTML nas cores do Outlet Party
 * (templates/email/*.html). O logo vai embutido (inline, cid:logo), então
 * aparece mesmo quando o cliente de e-mail bloqueia imagens externas.
 *
 * Os envios são assíncronos: a resposta da API sai no mesmo tempo exista ou
 * não o e-mail, e quem chama não fica esperando o SMTP.
 */
@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);
    private static final DateTimeFormatter DATA_HORA =
            DateTimeFormatter.ofPattern("dd/MM/yyyy 'às' HH:mm");

    private final JavaMailSender mailSender;
    private final TemplateEngine templateEngine;
    private final SenhaProperties props;

    public EmailService(JavaMailSender mailSender, TemplateEngine templateEngine, SenhaProperties props) {
        this.mailSender = mailSender;
        this.templateEngine = templateEngine;
        this.props = props;
    }

    @Async
    public void enviarCodigo(String para, String nome, String codigo) {
        Context ctx = new Context();
        ctx.setVariable("nome", primeiroNome(nome));
        ctx.setVariable("codigo", codigo);
        ctx.setVariable("minutos", props.codigoValidade().toMinutes());
        String texto = "Olá, " + primeiroNome(nome) + "!\n\nSeu código para redefinir a senha do Outlet Party é: "
                + codigo + "\nEle vale por " + props.codigoValidade().toMinutes() + " minutos.\n\n"
                + "Se você não pediu a troca de senha, ignore este e-mail. Sua senha continua a mesma.";
        enviar(para, "Seu código Outlet Party: " + codigo, "email/codigo-redefinicao", ctx, texto);
    }

    @Async
    public void enviarConfirmacao(String para, String nome) {
        String quando = ZonedDateTime.now(ZoneId.of("America/Sao_Paulo")).format(DATA_HORA);
        Context ctx = new Context();
        ctx.setVariable("nome", primeiroNome(nome));
        ctx.setVariable("quando", quando);
        ctx.setVariable("frontUrl", props.frontUrl());
        String texto = "Olá, " + primeiroNome(nome) + "!\n\nA senha da sua conta Outlet Party foi alterada em "
                + quando + ".\nSe não foi você, entre em contato com o administrador imediatamente.";
        enviar(para, "Sua senha do Outlet Party foi alterada", "email/senha-alterada", ctx, texto);
    }

    private void enviar(String para, String assunto, String template, Context ctx, String textoSimples) {
        try {
            String html = templateEngine.process(template, ctx);
            MimeMessage msg = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(msg, true, StandardCharsets.UTF_8.name());
            helper.setFrom(props.remetente(), props.remetenteNome());
            helper.setTo(para);
            helper.setSubject(assunto);
            helper.setText(textoSimples, html); // versão texto + versão HTML
            helper.addInline("logo", new ClassPathResource("static/email/logo.png"), "image/png");
            mailSender.send(msg);
            log.info("email_enviado template={} para={}", template, mascarar(para));
        } catch (Exception e) {
            // Não propaga: a API já respondeu. Fica no log para investigar o SMTP.
            log.error("email_falhou template={} para={} erro={}", template, mascarar(para), e.getMessage());
        }
    }

    static String primeiroNome(String nome) {
        if (nome == null || nome.isBlank()) return "tudo bem";
        return nome.trim().split("\\s+")[0];
    }

    /** fulano@gmail.com → fu***@gmail.com (não expõe o e-mail inteiro no log). */
    static String mascarar(String email) {
        int arroba = email.indexOf('@');
        if (arroba <= 2) return "***" + email.substring(Math.max(arroba, 0));
        return email.substring(0, 2) + "***" + email.substring(arroba);
    }
}
