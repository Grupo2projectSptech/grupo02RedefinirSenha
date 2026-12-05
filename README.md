# outletparty-senha-service

Microsserviço de **redefinição de senha** do Outlet Party. É um projeto separado do
backend principal (`grupo02Backend`): tem seu próprio `pom.xml`, `Dockerfile`, porta
(8081) e pipeline. Envia por e-mail um código de 6 dígitos com um template HTML nas
cores do projeto (azul-marinho `#14213D`, laranja `#FCA311`, âmbar `#FFBA42`) e o logo.

| E-mail com o código | E-mail de confirmação |
|---|---|
| ![](docs/email-codigo.png) | ![](docs/email-senha-alterada.png) |

## Como funciona

```
Front ──► Nginx ──► /api/senha/*  ──► senha-service (8081) ──► MySQL (tabela usuarios)
                 │                                         ├─► Redis (códigos com TTL)
                 │                                         └─► SMTP (Mailpit / Gmail)
                 └► /api/*        ──► backend app1/app2 (8080)
```

1. `POST /api/senha/esqueci` `{ "email": "..." }` → **202**. Gera o código, guarda só o
   HMAC dele no Redis (vale 15 min) e manda o e-mail. A resposta é a mesma exista ou não
   o e-mail, para não revelar quem tem conta.
2. `POST /api/senha/validar-codigo` `{ "email", "codigo" }` → **200** se o código está certo
   (opcional: o front usa para liberar o campo de nova senha).
3. `POST /api/senha/redefinir` `{ "email", "codigo", "novaSenha" }` → **200**. Grava a senha
   com BCrypt custo 12 (o mesmo do backend, então o `/api/auth/login` aceita na hora),
   apaga o código e manda o e-mail "sua senha foi alterada".

Erros seguem o formato do backend: `{ "message": "..." }`.

| Situação | Status |
|---|---|
| E-mail/código/senha fora da regra | 400 |
| Código errado, expirado ou já usado | 400 |
| 5 erros no mesmo código (código descartado) | 429 |
| Pedir outro código antes de 60 s | 429 |
| Mais de 10 pedidos por IP em 1 hora | 429 |
| Nginx: mais de 5 req/min por IP em `/api/senha/` | 429 |

Regra da nova senha = regra do cadastro: 8 a 72 caracteres, com letras e números.

## Segurança (OWASP)

- **Sem enumeração de usuários**: `/esqueci` sempre responde igual e o e-mail sai de forma assíncrona (o tempo de resposta também não muda).
- **Código forte e de uso único**: `SecureRandom`, 6 dígitos, 15 min, no máximo 5 tentativas; no Redis fica só o HMAC-SHA256 (com `SENHA_CODIGO_SEGREDO`), nunca o código. Comparação em tempo constante.
- **Limites** por e-mail (60 s), por IP (10/h) e no Nginx (5/min).
- **Menor privilégio no banco**: a entidade `UsuarioConta` só enxerga `id`, `name`, `email` e `password`, só altera `password`, e `ddl-auto=none` (o serviço nunca mexe no esquema).
- **Logs de segurança** no logger `SEGURANCA` (igual ao backend), com e-mail mascarado (`jo***@gmail.com`).

## Rodando local (IDE)

1. Suba a infraestrutura do backend (`grupo02Backend/backend/docker-compose.yaml`: MySQL 3306 e Redis 6379) e rode o backend uma vez para criar a tabela `usuarios`.
2. Nesta pasta: `docker compose up -d` (sobe o Mailpit).
3. Rode `SenhaServiceApplication` (porta 8081).
4. Teste:
   ```bash
   curl -X POST localhost:8081/api/senha/esqueci -H "Content-Type: application/json" -d '{"email":"gerente@..."}'
   ```
   Abra http://localhost:8025 para ver o e-mail com o código.
5. Swagger: http://localhost:8081/swagger-ui.html

## Rodando com o ambiente completo (Nginx + 2 instâncias)

Deixe as duas pastas lado a lado:

```
projetos/
├── grupo02Backend/
└── outletparty-senha-service/
```

No `grupo02Backend`, aplique `senha_deploy.patch` (adiciona o serviço e o Mailpit no
`deploy/docker-compose.yml`, a rota `/api/senha/` no Nginx e as variáveis no `.env.example`):

```bash
cd grupo02Backend
git apply ../senha_deploy.patch      # ou: patch -p1 < ../senha_deploy.patch
cd deploy
cp .env.example .env                 # defina SENHA_CODIGO_SEGREDO (openssl rand -base64 32)
docker compose up -d --build
```

- API: http://localhost/api/senha/esqueci
- E-mails (Mailpit): http://localhost:8025

## Enviando e-mail de verdade (Gmail)

1. Na conta Google: ative a verificação em 2 etapas e crie uma **senha de app** (https://myaccount.google.com/apppasswords).
2. No `.env`:
   ```
   MAIL_HOST=smtp.gmail.com
   MAIL_PORT=587
   MAIL_USERNAME=suaconta@gmail.com
   MAIL_PASSWORD=<senha de app de 16 letras>
   MAIL_AUTH=true
   MAIL_STARTTLS=true
   MAIL_FROM=suaconta@gmail.com
   ```

## Variáveis de ambiente

| Variável | Padrão | Para quê |
|---|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | MySQL local do backend | Mesmo banco do backend |
| `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD` | localhost:6379 | Códigos e limites |
| `SENHA_CODIGO_SEGREDO` | aleatório (só dev) | Segredo do HMAC do código |
| `SENHA_CODIGO_VALIDADE` | `15m` | Validade do código |
| `SENHA_MAX_TENTATIVAS` | `5` | Erros antes de descartar o código |
| `SENHA_INTERVALO_REENVIO` | `60s` | Intervalo entre envios por e-mail |
| `SENHA_MAX_PEDIDOS_IP_HORA` | `10` | Limite por IP |
| `MAIL_*` | Mailpit em localhost:1025 | SMTP |
| `FRONT_URL` | `http://localhost:5173/login` | Botão "Ir para o login" do e-mail |
| `CORS_ORIGINS` | portas do Vite | Mesmo valor do backend |

## Limitações conhecidas

- Tokens JWT emitidos **antes** da troca continuam válidos até expirar (1 h), porque o backend é stateless. Para derrubar na hora seria preciso o backend checar uma "versão da senha" no token.
- Compartilhar o banco com o backend é uma simplificação: o serviço depende da tabela `usuarios`. A evolução natural é o backend expor um endpoint interno ou consumir um evento no RabbitMQ para trocar a senha.

## Testes

`mvn test`: 11 testes do fluxo (envio, e-mail inexistente, limites, código errado,
5º erro descarta, reuso, BCrypt compatível com o login).

## Frontend (tela "Esqueci minha senha")

`frontend_esqueci_senha.patch` (no repositório do front: `git apply frontend_esqueci_senha.patch`) adiciona:

- link **Esqueci minha senha** na tela de login;
- rota `/esqueci-senha` com 3 passos (e-mail → código de 6 dígitos → nova senha), reenviar com contador de 60 s, colar o código, medidor de força da senha, tema claro/escuro;
- `src/services/senhaService.js`, que chama o microsserviço em `VITE_SENHA_API_URL` (padrão `http://localhost:8081`; atrás do Nginx use `VITE_SENHA_API_URL=http://localhost`).
