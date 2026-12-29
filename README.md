# Saga orquestrada com microsserviços

Projeto de estudo: uma livraria online completa, da vitrine à entrega simulada, feita para resolver um problema comum em sistemas divididos em vários serviços: **o que fazer quando uma compra falha no meio do caminho**.

## Resumo

**O problema.** Uma compra passa por catálogo, estoque, pagamento e nota fiscal. Cada parte é um sistema separado, com o próprio banco de dados. Se o pagamento for recusado depois que o livro saiu do estoque, alguém precisa devolver esse livro. Sem isso, a loja perde venda, ou pior, cobra por algo que não vai entregar.

**A solução.** Um serviço central, o orquestrador, coordena a compra etapa por etapa. Se uma delas falha, ele manda desfazer as anteriores, na ordem inversa. Esse padrão se chama **Saga orquestrada**.

```mermaid
flowchart LR
    A[Pedido] --> B[Valida os livros] --> C[Baixa o estoque] --> D[Cobra o pagamento] --> E[Emite a nota] --> F([Pedido concluído])
    D -. recusado .-> G[Devolve ao estoque] -.-> H([Cliente pode pagar de novo])
```

**O que dá para fazer na loja**

- Buscar livros, montar o carrinho e escolher o endereço de entrega.
- Pagar com cartão, em parcelas, ou com Pix, pelo Mercado Pago em modo de teste.
- Acompanhar cada etapa do pedido na tela.
- Tentar outro pagamento quando o primeiro é recusado, sem refazer o pedido.
- Devolver um pedido entregue, o que estorna o pagamento e devolve os livros ao estoque.

**O que o projeto garante**

| Situação | O que acontece |
|---|---|
| Uma etapa falha | As anteriores são desfeitas automaticamente |
| Um serviço sai do ar | A mensagem espera na fila e é processada quando ele volta |
| A mesma mensagem chega duas vezes | O cliente não é cobrado duas vezes |
| O cliente digita o cartão | O número e o CVV vão direto ao Mercado Pago e nunca passam pela livraria |

**O que é simulado.** Nenhum dinheiro real circula: o Mercado Pago está em modo de teste. A emissão da nota fiscal e a entrega também são simuladas. As limitações conhecidas estão em [O que ainda falta](#o-que-ainda-falta).

**Por onde continuar:** para ver funcionando, vá em [Como rodar](#como-rodar). Para entender por dentro, em [Arquitetura](#arquitetura). Para ver o raciocínio, em [Decisões que tomei](#decisões-que-tomei) e [Desafios que me travaram](#desafios-que-me-travaram).

## Tecnologias

Java 21, Spring Boot 3.5, Apache Kafka, PostgreSQL 16 com Flyway, MongoDB 7 e Docker. O front é React 19 com TypeScript e Vite, e o pagamento usa a API do Mercado Pago. O login usa JWT criptografado (jjwt), gravado em cookie, e senha com BCrypt. O Redpanda Console sobe junto para ver as mensagens no Kafka. Os testes usam JUnit 5, Mockito e AssertJ, e os de integração usam Testcontainers para subir os bancos e o Kafka de verdade (precisam do Docker rodando).

## Como rodar

Precisa de Java 21 e Docker. Não precisa instalar Maven, cada serviço tem o wrapper (`mvnw`).

O jeito mais simples é o script da raiz, que precisa de Python 3 (no Windows o comando é `py`):

```bash
py build.py
```

Ele roda `docker compose up --build -d` e espera cada serviço iniciar. Os containers que já estão no ar e não mudaram continuam rodando; só o serviço cujo código mudou é reconstruído e reiniciado, então a partir da segunda vez sobe bem mais rápido. Também dá pra rodar `py build.py --testes` para rodar os testes antes de subir, `py build.py --recriar` para derrubar tudo e subir do zero, e `py build.py --parar` para derrubar tudo.

Sem o script:

```bash
docker compose up --build -d
```

A primeira vez demora alguns minutos porque o build das aplicações roda dentro das imagens.

Para desenvolver, prefiro subir só os bancos e o Kafka no Docker e rodar os serviços pela IDE:

```bash
docker compose up -d pedido-db validacao-livro-db pagamento-db estoque-db usuario-db kafka redpanda-console
```

Depois é rodar a classe `*Application` de cada serviço, ou `./mvnw spring-boot:run` dentro da pasta dele em `backend/`. O pagamento e o estoque precisam da variável `DB_PORT` (5433 e 5434), porque cada Postgres do compose está numa porta diferente. O usuario-service já vem com a porta 5435 como padrão.

Se os containers dos serviços estiverem rodando, não suba os mesmos serviços pelo `mvnw`, as portas já vão estar ocupadas.

### Chaves do Mercado Pago

O pagamento usa o Mercado Pago em modo de teste. As chaves não vão para o Git, então cada máquina precisa das suas. No painel do Mercado Pago Developers, entre com a conta do **vendedor de teste**, abra a aplicação e copie as credenciais de produção dela.

| Arquivo | Copie de | Variável | Chave |
|---|---|---|---|
| `backend/pagamento-service/.env` | `backend/pagamento-service/.env.example` | `MP_ACCESS_TOKEN` | Access Token (secreta) |
| `frontend/.env.local` | `frontend/.env.example` | `VITE_MP_PUBLIC_KEY` | Public Key |

Preencha antes de rodar o `build.py`. Sem as chaves tudo sobe, mas os pagamentos são recusados.

Para comprar pelo site, use o Mastercard de teste `5031 4332 1540 6351`, validade `11/30` e CVV `123`. O nome do titular define o resultado: `APRO` aprova e `OTHE` recusa. O Pix de teste é aprovado sozinho, e a loja confirma em cerca de 30 segundos.

### Vendo a saga funcionar

Com tudo no ar, o `demo.py` faz pedidos de exemplo e mostra cada etapa por onde o pedido passou, com o tempo de cada uma e o link do documento no MongoDB:

```bash
py demo.py
```

Ele roda seis cenários: compra aprovada, falha no estoque, falha no pagamento, NF-e rejeitada pela SEFAZ simulada, livro fora do catálogo e uma mensagem com JSON quebrado indo para a DLT. Dá pra rodar só um, por exemplo `py demo.py estoque`. Cada compra aprovada baixa o estoque de verdade, então depois de muitas execuções o livro acaba. Para voltar ao estoque inicial, rode `py build.py --recriar`, que derruba os containers e sobe os bancos do zero.

```
=== Falha no estoque ===
  3 x O Cortiço, que só tem 2. A validação passa, o estoque recusa e a validação é desfeita. O pagamento nem é chamado.
    +0.00s  Orquestrador         ok        Saga iniciada.
    +0.04s  Validação de livros  ok        Livros validados com sucesso.
    +0.17s  Estoque              falhou    Falha ao atualizar o estoque: Estoque insuficiente para o livro.
    +0.24s  Estoque              desfeito  Rollback executado no estoque.
    +0.60s  Validação de livros  desfeito  Rollback executado na validação dos livros.
    +0.64s  Orquestrador         desfeito  Saga finalizada com erros.
```

### Testando o fluxo na mão

O mais fácil é pelo Swagger: http://localhost:3000/swagger-ui.html

Ou pelo curl. O pedido exige login, então primeiro entre com o cliente de demonstração, que a migration já cadastra. O cookie da sessão fica no arquivo `sessao.txt`:

```bash
curl -c sessao.txt -X POST http://localhost:8093/api/usuarios/login \
  -H "Content-Type: application/json" \
  -d '{"email":"cliente@livraria.com","senha":"Cliente@123"}'
```

Depois faça o pedido no Pix. O preço cobrado é o do catálogo, mesmo que o `valorUnitario` enviado seja outro:

```bash
curl -b sessao.txt -X POST http://localhost:3000/api/pedidos \
  -H "Content-Type: application/json" \
  -d '{"formaPagamento":"PIX","itens":[{"livro":{"codigo":"DOM_CASMURRO","valorUnitario":39.90},"quantidade":2}]}'
```

Com o `id` que volta na resposta dá pra acompanhar a saga:

```bash
curl -b sessao.txt "http://localhost:3000/api/eventos?pedidoId=<id do pedido>"
```

Para ver um rollback acontecer, peça 3 unidades de `O_CORTICO`, que só tem 2 em estoque.

Os livros que as migrations já cadastram são `DOM_CASMURRO` (4 em estoque), `O_CORTICO` (2), `IRACEMA` (5) e `MEMORIAS_POSTUMAS` (9).

As mensagens trocadas no Kafka aparecem no Redpanda Console, em http://localhost:8081.

### Portas

| Serviço | Porta |
|---|---|
| pedido-service | 3000 |
| orquestrador-service | 8080 |
| validacao-livro-service | 8090 |
| pagamento-service | 8091 |
| estoque-service | 8092 |
| usuario-service | 8093 |
| fiscal-service | 8094 |
| Redpanda Console | 8081 |
| mongo-express (tela do MongoDB) | 8082 |
| Kafka | 9092 |
| MongoDB | 27017 |
| PostgreSQL (validação, pagamento, estoque, usuário, fiscal) | 5437, 5433, 5434, 5435, 5436 |

Usuário e senha dos bancos estão no `docker-compose.yml`. São só de desenvolvimento.

## Arquitetura

```mermaid
flowchart LR
    cliente([Site / Swagger])

    subgraph pedido [pedido-service :3000]
        api[API REST]
    end
    mongo[(MongoDB<br/>pedido-db)]

    kafka{{Apache Kafka}}

    orq[orquestrador-service<br/>sem banco]

    val[validacao-livro-service]
    pg1[(PostgreSQL<br/>validacao-livro-db)]

    pag[pagamento-service]
    pg2[(PostgreSQL<br/>pagamento-db)]

    est[estoque-service]
    pg3[(PostgreSQL<br/>estoque-db)]

    fis[fiscal-service<br/>SEFAZ simulada]
    pg5[(PostgreSQL<br/>fiscal-db)]
    mp([Mercado Pago])

    usu[usuario-service]
    pg4[(PostgreSQL<br/>usuario-db)]
    viacep([ViaCEP])

    cliente -- HTTP --> usu
    usu --- pg4
    usu -- HTTP --> viacep

    cliente -- HTTP --> api
    api --- mongo
    api -- inicio-saga --> kafka
    kafka -- notificar-fim --> api

    kafka <--> orq
    kafka <--> val
    kafka <--> pag
    kafka <--> est
    kafka <--> fis

    val --- pg1
    pag --- pg2
    pag -- HTTP --> mp
    cliente -- dados do cartão --> mp
    est --- pg3
    fis --- pg5
```

Na saga, quem recebe o pedido é o pedido-service. Ele grava o pedido no MongoDB e publica o evento em `inicio-saga`. Daí pra frente tudo acontece pelo Kafka, e o resultado final volta pra ele no tópico `notificar-fim`.

O orquestrador é o único que conhece a ordem das etapas. Os outros serviços só sabem fazer e desfazer a própria parte: cada um escuta um tópico para executar (`*-sucesso`) e outro para desfazer (`*-falha`), e sempre responde no tópico `orquestrador`. Se eu quiser mudar a ordem das etapas, mexo só no orquestrador.

Cada serviço tem o próprio banco e nenhum acessa o banco do outro. Tudo o que um serviço precisa saber do pedido vem dentro do evento.

O usuario-service fica fora da saga. Ele cuida do cadastro, do login e da recuperação de senha, e consulta o ViaCEP para preencher o endereço no cadastro. No login ele grava o JWT num cookie, e a ideia é que os outros serviços validem esse token por conta própria, sem chamar o usuario-service.

O fiscal-service emite e cancela a NF-e do pedido. Ele conversa com uma SEFAZ simulada, atrás da interface `Sefaz`: emitir de verdade exige certificado digital, CNPJ e credenciamento na SEFAZ, o que não faz sentido num projeto de estudo. A simulação gera a chave de acesso de 44 dígitos com o dígito verificador, rejeita com o código 778 os livros configurados como NCM inválido (por padrão, `O_GUARANI`) e registra o cancelamento com o evento 110111. A NF-e é a última etapa da saga: só é emitida depois que o pagamento foi aprovado. Se a SEFAZ rejeitar a nota, a compensação estorna o pagamento, devolve o livro ao estoque e o pedido termina em `FALHOU`, porque trocar o cartão não resolve uma nota rejeitada.

## Síncrono e assíncrono

A regra que segui: **o usuário fala com os serviços de forma síncrona (HTTP), e os serviços falam entre si de forma assíncrona (Kafka)**. As únicas chamadas síncronas a outros sistemas são a consulta de CEP no ViaCEP e a cobrança no Mercado Pago.

| Ação do usuário | Serviço | Como | O que volta na hora |
|---|---|---|---|
| Criar pedido | pedido-service | HTTP para registrar, Kafka para processar | `202` com o `id` do pedido e o status `PROCESSANDO` |
| Consultar o pedido | pedido-service | HTTP | Status, motivo da falha e as tentativas de pagamento |
| Pagar de novo com outro cartão ou Pix | pedido-service | HTTP para registrar, Kafka para processar | `202` com o pedido de volta em `PROCESSANDO` |
| Cadastrar livro no catálogo | validacao-livro-service | HTTP, e o estoque é avisado pelo Kafka (`livro-cadastrado`) | O livro cadastrado |
| Registrar entrada de estoque | estoque-service | HTTP | O estoque atualizado |
| Consultar CEP, cadastrar-se, login e logout | usuario-service | HTTP, e o CEP é consultado no ViaCEP também por HTTP | Endereço, usuário ou cookie de sessão |
| Consultar o pagamento | pagamento-service | HTTP | Status, parcelas, total pago e o QR Code do Pix |

**Por que a saga é assíncrona.** Se o pedido-service chamasse validação, estoque e pagamento por HTTP, o usuário esperaria os três e qualquer um fora do ar derrubaria a compra. Pelo Kafka, se o estoque cair, a mensagem espera na fila e é processada quando ele voltar. O custo é que o resultado não volta na resposta do `POST`: o cliente consulta depois no `GET /api/pedidos/{id}`.

**Login sem chamada a cada requisição**. O usuario-service gera o JWT e o grava num cookie `HttpOnly` com `SameSite=Strict`. O navegador envia o cookie sozinho, e cada serviço abre o token, que é criptografado, com o mesmo segredo, sem perguntar nada ao usuario-service. Se ele cair, quem já está logado continua comprando, só o login para. A contrapartida é que o logout só invalida o token no próprio usuario-service; nos outros ele vale até expirar, que hoje é 1 hora.

**Cartão sem passar pela livraria**. Os campos do cartão são do próprio Mercado Pago, dentro da página. O navegador recebe um token de uso único, e é só ele que o pedido leva, junto com a bandeira e as parcelas. O número e o CVV nunca chegam aos serviços nem ao Kafka. A cobrança é assíncrona: na etapa de pagamento da saga, o pagamento-service cria a ordem no Mercado Pago. Se for recusada, responde `ROLLBACK_PENDENTE` e a saga se desfaz como em qualquer outra falha.

**Pix com prazo**. O pagamento-service guarda o QR Code e a saga fica parada até o Mercado Pago confirmar. Ele consulta as ordens pendentes a cada 5 segundos. O cliente tem 6 minutos; depois disso, a ordem é cancelada e a saga volta.

## Como a saga funciona

No caminho feliz a ordem é validação, estoque, pagamento e NF-e. O estoque vem antes do pagamento para ninguém ser cobrado por um livro que acabou; se o pagamento for recusado, a compensação devolve o livro ao estoque. O `POST` responde `202` antes da saga terminar, com o pedido em `PROCESSANDO`. Quando a saga termina, o pedido-service muda o status para `CONCLUIDO`, `PAGAMENTO_RECUSADO` ou `FALHOU`, e o cliente acompanha pelo `GET /api/pedidos/{id}`.

**Status do pedido e status da saga são coisas diferentes.** O status da saga (`SUCESSO`, `ROLLBACK_PENDENTE`, `FALHA`) coordena os serviços e não é mostrado ao cliente. O status do pedido é o que o cliente vê, e só o pedido-service o guarda. Por isso ele não viaja no evento do Kafka.

**Pagar de novo sem refazer o pedido.** Se o pagamento for recusado, o cliente escolhe outro cartão ou o Pix e chama `POST /api/pedidos/{id}/tentativas`. O mesmo pedido ganha uma transação nova e uma saga nova, e cada tentativa fica registrada no pedido com o resultado e o motivo. Só um pedido em `PAGAMENTO_RECUSADO` aceita outra tentativa: um pedido sem estoque não se resolve trocando o cartão, e um pedido concluído seria cobrado duas vezes. Quando o fim de uma saga chega, o pedido-service confere se a transação é a da tentativa atual; uma mensagem atrasada de uma tentativa antiga fica registrada no histórico, mas não muda o status. Dois cliques ao mesmo tempo em "pagar" são barrados pelo `@Version` do pedido: o segundo recebe `409 TENTATIVA_EM_ANDAMENTO`.

**Devolver um pedido entregue.** O `POST /api/pedidos/{id}/devolucao` usa a mesma compensação da saga, na transação da compra: cancela a NF-e, estorna o pagamento e devolve os livros ao estoque. O pedido passa por `DEVOLVENDO` e termina em `DEVOLVIDO`, e a devolução fica registrada na coleção `devolucao`, com um evento separado do evento da venda. `DEVOLVIDO` quer dizer que a saga terminou; se o Mercado Pago demorar, o pagamento ainda fica em `ESTORNO_PENDENTE` até o estorno ser confirmado. A entrega é simulada: todo pedido concluído aparece como entregue.

Cada serviço responde com um status, e o orquestrador decide o próximo passo a partir dele:

- `SUCESSO`: a etapa terminou, segue para a próxima.
- `ROLLBACK_PENDENTE`: a etapa falhou. O orquestrador manda o mesmo serviço desfazer o que fez.
- `FALHA`: a etapa foi desfeita. O orquestrador volta para a etapa anterior, até chegar ao início.

Exemplo de um pedido com o cartão recusado:

```mermaid
sequenceDiagram
    participant O as orquestrador
    participant V as validacao-livro
    participant E as estoque
    participant G as pagamento
    participant P as pedido-service

    Note over V,E: validação e baixa de estoque já aprovadas
    O->>G: pagamento-sucesso
    G->>O: ROLLBACK_PENDENTE (cartão recusado)
    O->>G: pagamento-falha
    G->>O: FALHA (pagamento recusado, nada a estornar)
    O->>E: estoque-falha
    E->>O: FALHA (livro devolvido ao estoque)
    O->>V: validacao-livro-falha
    V->>O: FALHA (validação desfeita)
    O->>O: fim-falha
    O->>P: notificar-fim
```

Cada passo fica registrado no `historico` do evento, então dá pra ver no `GET /api/eventos` onde a saga parou e por quê.

As regras de para onde ir ficam no enum `TransicaoSaga`, no orquestrador:

| Origem | Status | Próximo tópico |
|---|---|---|
| ORQUESTRADOR | SUCESSO | validacao-livro-sucesso |
| ORQUESTRADOR | FALHA | fim-falha |
| VALIDACAO_LIVRO_SERVICE | SUCESSO | estoque-sucesso |
| VALIDACAO_LIVRO_SERVICE | ROLLBACK_PENDENTE | validacao-livro-falha |
| VALIDACAO_LIVRO_SERVICE | FALHA | fim-falha |
| ESTOQUE_SERVICE | SUCESSO | pagamento-sucesso |
| ESTOQUE_SERVICE | ROLLBACK_PENDENTE | estoque-falha |
| ESTOQUE_SERVICE | FALHA | validacao-livro-falha |
| PAGAMENTO_SERVICE | SUCESSO | nfe-sucesso |
| PAGAMENTO_SERVICE | ROLLBACK_PENDENTE | pagamento-falha |
| PAGAMENTO_SERVICE | FALHA | estoque-falha |
| FISCAL_SERVICE | SUCESSO | fim-sucesso |
| FISCAL_SERVICE | ROLLBACK_PENDENTE | nfe-falha |
| FISCAL_SERVICE | FALHA | pagamento-falha |

No projeto original isso era uma matriz `Object[][]` lida por índice e com cast. Troquei por enum para o compilador conferir os tipos.

## Por que MongoDB no pedido

O pedido-service guarda o evento da saga: o pedido, os itens, o status e o histórico de cada etapa. Esse dado sempre é gravado e lido inteiro, e a consulta é só por `pedidoId` ou `transacaoId`. Num banco relacional isso viraria quatro tabelas e um join só para remontar um JSON que já chega pronto do Kafka. No Mongo eu gravo o documento do jeito que ele chega, e um campo novo no evento não precisa de migration.

Nos outros três serviços usei PostgreSQL porque o dado tem regra: código de livro único, estoque ligado às movimentações por chave estrangeira, pagamento com status. São estruturas fixas, e o banco relacional garante a integridade sozinho.

## Modelo de dados

Cada serviço tem o próprio banco, então não existe chave estrangeira entre serviços. O que liga os dados de um serviço aos de outro é o `pedido_id` e o `transacao_id` que chegam no evento, e o código do livro, que é o mesmo no catálogo e no estoque.

### pedido-db (MongoDB)

```mermaid
erDiagram
    PEDIDO ||--o{ EVENTO : "acompanhado por"
    PEDIDO ||--o| DEVOLUCAO : "pode ter"
    PEDIDO {
        objectId _id PK
        array itens "livro e quantidade"
        string formaPagamento "CARTAO ou PIX"
        object enderecoEntrega "cópia do endereço escolhido"
        string status "o que o cliente vê"
        array tentativas "uma por pagamento"
        string transacaoId
        decimal128 valorTotal "o total final fica no evento"
        int quantidadeTotal
        date criadoEm
    }
    DEVOLUCAO {
        objectId _id PK
        string pedidoId UK "uma por pedido"
        string transacaoId "a mesma da compra"
        long usuarioId
        decimal128 valor
        string status "SOLICITADA ou CONCLUIDA"
        date solicitadaEm
        date concluidaEm
    }
    EVENTO {
        objectId _id PK
        int versao "versão do contrato"
        string pedidoId "referência ao pedido"
        string transacaoId
        object pedido "cópia do pedido com os totais"
        string origem "último serviço que respondeu"
        string status "SUCESSO, ROLLBACK_PENDENTE ou FALHA"
        array historico "uma entrada por etapa"
        date criadoEm
    }
```

### validacao-livro-db (PostgreSQL)

```mermaid
erDiagram
    LIVRO {
        bigint id PK
        varchar codigo UK "identificador do livro entre os serviços"
        varchar titulo
    }
    VALIDACAO {
        bigint id PK
        varchar pedido_id "vem do evento, único junto com transacao_id"
        varchar transacao_id "vem do evento"
        boolean sucesso
        timestamp criado_em
        timestamp atualizado_em
    }
```

### pagamento-db (PostgreSQL)

```mermaid
erDiagram
    PAGAMENTO {
        bigint id PK
        varchar pedido_id "vem do evento, único junto com transacao_id"
        varchar transacao_id "vem do evento"
        integer quantidade_total
        numeric valor_total "NUMERIC(10,2)"
        varchar status "PENDENTE, AGUARDANDO_PAGAMENTO, APROVADO, RECUSADO, EXPIRADO, ESTORNO_PENDENTE ou ESTORNADO"
        varchar forma "CARTAO ou PIX"
        varchar mp_ordem_id "ordem no Mercado Pago"
        varchar status_detalhe "motivo informado pelo Mercado Pago"
        integer parcelas
        numeric valor_pago
        text pix_copia_e_cola
        timestamp expira_em "prazo do Pix"
        bigint versao "controle de concorrência (@Version)"
        timestamp criado_em
        timestamp atualizado_em
    }
    MERCADO_PAGO_RESPOSTA {
        bigint id PK
        varchar transacao_id "liga ao pagamento, sem chave estrangeira"
        varchar ordem_id
        varchar operacao
        integer http_status
        varchar status
        varchar status_detalhe
        jsonb resposta "resposta do Mercado Pago"
        timestamp criado_em
    }
```

### estoque-db (PostgreSQL)

```mermaid
erDiagram
    ESTOQUE ||--o{ MOVIMENTACAO_ESTOQUE : "registra baixa"
    ESTOQUE {
        bigint id PK
        varchar codigo_livro UK "mesmo código do catálogo"
        integer disponivel
        bigint versao "controle de concorrência (@Version)"
    }
    MOVIMENTACAO_ESTOQUE {
        bigint id PK
        bigint estoque_id FK
        varchar pedido_id "vem do evento"
        varchar transacao_id "vem do evento"
        integer quantidade_pedida "devolvida no rollback"
        integer quantidade_anterior "só para auditoria"
        integer quantidade_nova
        timestamp criado_em
        timestamp estornado_em "preenchido no rollback"
    }
    BAIXA_ESTOQUE {
        bigint id PK
        varchar pedido_id "vem do evento, único junto com transacao_id"
        varchar transacao_id "vem do evento"
        boolean sucesso "false quando a baixa foi recusada"
        timestamp criado_em
    }
```

### usuario-db (PostgreSQL)

```mermaid
erDiagram
    USUARIO ||--o{ RECUPERACAO_SENHA : "pede"
    USUARIO ||--o{ ENDERECO_ENTREGA : "salva"
    USUARIO {
        bigint id PK
        varchar nome
        varchar sobrenome
        varchar email UK
        varchar senha "hash BCrypt"
        boolean ativo
        varchar cep
        varchar rua "vem do ViaCEP"
        varchar bairro "vem do ViaCEP"
        varchar cidade "vem do ViaCEP"
        varchar estado "vem do ViaCEP"
        varchar numero
        varchar complemento
    }
    RECUPERACAO_SENHA {
        bigint id PK
        bigint usuario_id FK
        varchar token UK
        timestamp expira_em
        timestamp usado_em "uso único"
    }
    ENDERECO_ENTREGA {
        bigint id PK
        bigint usuario_id FK
        varchar cep
        varchar rua
        varchar numero
        varchar complemento
        varchar bairro
        varchar cidade
        varchar estado
        timestamp criado_em
    }
```

```
Estoque (1) ──── (N) MovimentacaoEstoque
Pedido  (1) ──── (N) Evento                 referência pelo pedidoId, sem chave estrangeira
Pedido  (1) ──── (0..1) Devolucao           referência pelo pedidoId, sem chave estrangeira
Usuario (1) ──── (N) RecuperacaoSenha
Usuario (1) ──── (N) EnderecoEntrega
```

## Decisões que tomei

Dinheiro em `BigDecimal`. Com `double`, um pedido de 3 livros de R$ 29,90 dava `89.69999999999999`. No Postgres a coluna é `NUMERIC(10,2)` e no Mongo o valor é gravado como `Decimal128`.

O contrato do evento (`Evento`, `Pedido`, `ItemPedido`, `Livro`, `Historico`) fica copiado no pacote `saga/` de cada serviço. Não fiz uma biblioteca compartilhada para não amarrar o deploy de todos os serviços. Para um campo novo não se perder quando passa por um serviço que ainda não o conhece, o `Evento` e o `Pedido` guardam os campos desconhecidos e devolvem do jeito que receberam.

O evento tem versão (`"versao": 1`) e cada serviço recusa a versão que não conhece. A regra que segui: acrescentar campo não muda a versão; renomear, remover ou mudar o tipo de um campo cria uma versão nova. Cada serviço tem uma cópia do exemplo do evento em `src/test/resources/contrato/evento-v1.json`, e o `ContratoDoEventoTest` garante que o serviço lê esse JSON e o devolve sem perder nada.

Falha de negócio e falha técnica seguem caminhos diferentes. Estoque insuficiente ou valor abaixo do mínimo viram `ROLLBACK_PENDENTE` e a saga se desfaz. Já uma mensagem que o serviço não consegue processar (JSON quebrado, versão desconhecida, banco fora do ar) é tentada de novo duas vezes e, se continuar falhando, vai para um tópico `.DLT`, por exemplo `estoque-sucesso.DLT`. JSON quebrado e versão desconhecida vão direto, porque tentar de novo não resolve.

Como o Kafka pode entregar a mesma mensagem mais de uma vez, cada serviço confere se já processou aquele `pedidoId` + `transacaoId` antes de executar a etapa. Se já processou, ignora a mensagem e não responde nada, porque a primeira entrega já respondeu ao orquestrador. Na primeira versão a duplicata virava `ROLLBACK_PENDENTE`, e a saga estornava um pagamento que tinha dado certo. A conferência sozinha não cobre duas cópias processadas ao mesmo tempo, então o pagamento e a validação também têm `UNIQUE (pedido_id, transacao_id)` no banco, e a recusa do banco é tratada como duplicata. Duplicata não vai para a DLT, porque é comportamento normal do Kafka.

Nenhum serviço grava no banco e publica no Kafka como duas operações separadas. Quem grava algo registra a mensagem numa tabela `outbox` na mesma transação, e um relay agendado (`RelayOutbox`) publica em ordem, com o `pedidoId` como chave de partição, e só marca a linha como enviada depois que o Kafka confirma. Se o serviço cair entre gravar e publicar, a mensagem continua na outbox e sai no próximo ciclo. No pedido-service a outbox é uma coleção do MongoDB, e por isso o Mongo sobe como replica set no compose: transação no MongoDB só existe em replica set. O orquestrador não tem banco, então ele espera a confirmação do Kafka antes de terminar de processar a mensagem; se o envio falhar, a mensagem recebida é tentada de novo. A etapa que falha também deixa registro: o pagamento recusado fica gravado como `RECUSADO`, e a baixa recusada fica na tabela `baixa_estoque` com `sucesso = false`. Sem isso, uma cópia atrasada da mensagem, chegando depois de a saga ter sido desfeita, executaria a etapa de novo, por exemplo baixando o estoque depois de uma reposição.

A baixa do estoque roda numa transação só para todos os itens do pedido. Se o segundo livro não tiver estoque, o primeiro também não é baixado. O `Estoque` tem `@Version`, porque a saga e o `POST /api/estoques/entradas` podem alterar o mesmo livro ao mesmo tempo, e sem versão uma das alterações se perdia. Quando duas alterações se cruzam, a segunda é recusada: na saga, a mensagem volta para o Kafka e é tentada de novo; no HTTP, a resposta é `409 ESTOQUE_ALTERADO`. O pagamento não precisou de transação, porque passou a ser gravado uma vez só, já aprovado.

As regras ficam nas entidades: `Pagamento.aprovar()` recusa valor abaixo do mínimo, `Estoque.baixar()` recusa quantidade maior que a disponível e um `Pedido` não é criado sem itens. Cada regra tem a sua exceção com código e mensagem. No pedido-service ela vira resposta HTTP, e nos outros serviços a mensagem vai para o histórico da saga.

As datas vêm de um `Clock` injetado, o que deixa os testes previsíveis.

No usuario-service, as respostas não revelam se um e-mail tem conta, com uma exceção consciente. O login responde "E-mail ou senha incorretos" tanto para e-mail inexistente quanto para senha errada, o bloqueio depois de 5 tentativas conta também os e-mails que não existem, e o "esqueci a senha" sempre responde `204`. O cadastro é a exceção: ele responde `EMAIL_CADASTRADO` quando o e-mail já existe. Cheguei nisso revisando as mensagens de erro: essa resposta permite que um robô teste uma lista de e-mails e descubra quais têm conta (enumeração de usuários). Mantive a mensagem porque esconder a informação no cadastro só funciona confirmando a conta por e-mail, e o projeto ainda não envia e-mails; sem isso, quem já tem conta tentaria se cadastrar de novo e não entenderia o que aconteceu. O próximo passo é limitar as tentativas de cadastro por IP, no mesmo formato do bloqueio do login, para que o robô não consiga testar milhares de e-mails.

Enquanto digitava o `ControleDeTentativas`, percebi um caso que a regra de bloqueio do login não cobre. Depois de 5 senhas erradas o e-mail fica bloqueado por 60 segundos, mas quando o bloqueio vence a contagem recomeça do zero. Um robô paciente consegue 5 tentativas por minuto, sem fim: 7.200 por dia para cada e-mail. Também não resolvi trocando por um bloqueio longo, de um dia por exemplo, porque aí qualquer pessoa conseguiria travar a conta de outra só errando a senha de propósito. A saída que escolhi é o bloqueio progressivo: a espera dobra a cada novo bloqueio (1, 2, 4, 8 minutos...) até um teto de 24 horas, e um login certo zera tudo. Quem erra a senha algumas vezes quase não percebe, e o robô, ao chegar no teto, fica com 5 tentativas por dia em vez de 7.200. Para isso o `ControleDeTentativas` passou a guardar também quantas vezes o e-mail já foi bloqueado. Ainda falta o limite por IP, que fecha o ataque de testar a mesma senha em muitos e-mails diferentes.

## Desafios que me travaram

Algumas partes deste projeto levaram bem mais tempo do que eu esperava. Deixo aqui o que travou, por que travou e como saí, porque foi onde mais aprendi.

**O rollback do estoque apagava a venda de outro cliente.** A primeira versão do rollback voltava o estoque para a quantidade de antes da baixa. Com um pedido só, funcionava. Com dois pedidos se cruzando (A compra, B compra, A falha), o rollback de A apagava a venda de B. Demorei a ver porque meus testes só tinham um pedido. A correção foi devolver apenas o que aquele pedido baixou e marcar a movimentação como estornada, o que também evita devolver duas vezes se a mensagem de rollback chegar repetida.

**A proteção contra mensagem duplicada cancelava pedidos aprovados.** Cada serviço conferia se já tinha processado o pedido, mas a exception de duplicata caía no mesmo `catch` das falhas de negócio e virava `ROLLBACK_PENDENTE`. A segunda entrega da mensagem desfazia a primeira. O que mais me travou foi que o teste confirmava esse comportamento: ele estava fiel ao código, e o código estava errado para o negócio. Resolvi com um `catch` próprio para a duplicata, que só registra um aviso e não responde nada; com a conferência antes de qualquer outra regra; e com `UNIQUE (pedido_id, transacao_id)` no banco para o caso de duas cópias chegarem ao mesmo tempo. Também decidi não mandar duplicata para a DLT, porque ela é comportamento normal do Kafka.

**O `@Transactional` não desfazia nada.** Quando fui deixar a baixa de estoque atômica, coloquei `@Transactional` no método da etapa, e uma baixa pela metade continuava gravada. O motivo é que o método tem um `try/catch` que captura a exception antes de ela chegar à transação, então o Spring faz commit do que deu certo. A saída foi envolver só a parte que grava com um `TransactionTemplate`. Um segundo detalhe veio junto: a `DataIntegrityViolationException` do `UNIQUE` precisa ser capturada fora da transação, porque dentro dela o Spring já marcou tudo para desfazer e o commit falharia.

**Duas alterações no mesmo livro se perdiam.** A saga baixa o estoque pelo Kafka e o operador repõe pelo HTTP, e os dois leem, alteram e gravam o mesmo registro. Adicionei `@Version` no `Estoque`. A decisão difícil foi o que fazer no conflito: ele não é falta de estoque, então não pode desfazer a saga. Na saga, a exception sobe de propósito para o Kafka tentar a mensagem de novo; no HTTP, a resposta é `409 ESTOQUE_ALTERADO`.

**Uma correção minha criou outro bug.** Com a baixa atômica, uma baixa recusada não gravava nada, e com isso sumia a prova de que a mensagem tinha sido processada. Uma cópia atrasada, chegando depois de uma reposição, baixava o estoque de um pedido já cancelado. O pagamento tinha o mesmo problema com cartão recusado. Passei a gravar também a tentativa que falha: o pagamento ganhou o status `RECUSADO`, e o estoque ganhou a tabela `baixa_estoque`. Foi aí que entendi que cada correção muda as suposições das outras.

**Gravar e publicar não eram atômicos.** Se um serviço caísse entre gravar no banco e publicar no Kafka, a saga parava sem ninguém saber, e a nova entrega da mensagem seria ignorada como duplicata. Resolvi com o Transactional Outbox: a resposta é gravada numa tabela `outbox` na mesma transação do dado, e um relay publica depois. O relay publica em ordem e para na primeira falha, para não embaralhar as mensagens do mesmo pedido.

**Transação no MongoDB.** O pedido-service usa MongoDB, e o outbox dele não funcionava: transação no Mongo só existe em replica set. Com usuário e senha ligados, o replica set ainda exige um arquivo de chave. No compose, o container gera a chave ao subir, e o healthcheck inicia o replica set e só fica saudável quando o nó já é primário. Sem essa espera, o pedido-service podia subir antes da eleição e falhar na primeira transação. As conexões usam `directConnection=true`, para que rodar o serviço pela IDE continue funcionando.

**O CI estava verde com serviços que não subiam.** O filtro de autenticação lia `app.sessao-cookie-nome`, mas o `application.properties` definia `app.sessao.cookie-nome`. Por causa de um ponto no lugar de um hífen, o pedido-service e o pagamento-service não iniciavam. Nenhum teste unitário inicia a aplicação, então ninguém percebeu. Quem achou foi o primeiro teste de integração com Testcontainers, e desde então o pedido, o pagamento e o estoque têm testes que sobem PostgreSQL, MongoDB e Kafka de verdade.

**O preço vinha do cliente.** Percebi pelo meu próprio `demo.py`, que mandava um livro a R$ 0,05 para simular falha no pagamento. Funcionava bem demais: qualquer um podia escolher o preço. A etapa de validação, que já consultava o catálogo, passou a trocar o preço de cada item pelo cadastrado.

**A devolução apagava o rastro da venda.** Testando devoluções, percebi que o pedido tinha um documento só dele no MongoDB, mas a devolução não: ela aparecia apenas na coleção `evento`. Fui atrás e era pior do que parecia. A devolução reaproveitava o evento da compra e gravava por cima. Uma venda que deu certo passava de `SUCESSO` para `FALHA`, a data dela virava a data da devolução, e não existia lugar para consultar quem devolveu, quando e quanto.

Pensei em como isso ficaria com muitos pedidos feitos e devolvidos, e a resposta foi separar as duas coisas:

- A devolução ganhou a coleção `devolucao`, com pedido, cliente, valor, status e as datas de solicitação e conclusão. Um índice único garante uma devolução por pedido.
- Ela também ganhou o próprio evento. O da venda fica intacto, e cada um conta a sua história.
- O `transacaoId` continua sendo o da compra. É por ele que o pagamento, o estoque e a NF-e encontram o que desfazer, e é ele que liga a venda à devolução em todos os bancos.

Tecnicamente a devolução é um rollback de tudo que a compra fez, mas o significado é outro: no rollback a compra não deu certo; na devolução ela deu certo e depois foi desfeita. Misturar as duas estragaria qualquer relatório.

Essa revisão trouxe outros três problemas:

- **A tela mostrava a devolução como falha.** Ela começa com `ROLLBACK_PENDENTE`, o mesmo status de um erro, e o front traduzia sempre como "Falhou, desfazendo". Agora ele olha também quem originou a etapa.
- **O valor do pedido fica zerado no documento `pedido`**, porque quem calcula o total é o pagamento. O valor da devolução vem do evento da venda.
- **Nenhuma coleção do MongoDB tinha índice.** Criei para as buscas por pedido, transação e cliente, e para a `outbox`, que é consultada a cada 500 ms.

## Estrutura

```
├── backend/              um projeto Maven por serviço
│   ├── pedido-service/
│   ├── orquestrador-service/
│   ├── validacao-livro-service/
│   ├── pagamento-service/
│   ├── estoque-service/
│   ├── usuario-service/
│   └── fiscal-service/
├── frontend/             React + Vite + TypeScript
├── docker-compose.yml    sobe bancos, Kafka e serviços
├── build.py              testa e sobe tudo no Docker
└── demo.py               roda os cenários da saga
```

Cada serviço é organizado por domínio, no mesmo padrão do meu projeto de cadastro de cartões. Exemplo do pagamento:

```
backend/pagamento-service/src/main/java/com/livraria/pagamento/
├── pagamento/    entidade, service, consumer, repository e exceptions
├── saga/         contrato do evento, conversão de JSON e producer
└── shared/       configurações e tratamento de erros
```

O usuario-service segue o mesmo padrão, com os pacotes trazidos do projeto de cartões:

```
backend/usuario-service/src/main/java/com/livraria/usuario/
├── usuario/            cadastro, login, recuperação de senha e bloqueio de tentativas
├── endereco/           consulta de endereço pelo CEP
├── integracao/viacep/  cliente HTTP do ViaCEP e os erros de comunicação
├── seguranca/          JWT, cookie de sessão, filtro de autenticação e logout
└── shared/             configurações e tratamento de erros
```

As migrations ficam em `src/main/resources/db/migration` de cada serviço com banco relacional. O `ddl-auto` está em `validate`, então quem cria e altera tabela é só o Flyway.

O front-end segue a mesma ideia de organizar por domínio, em vez de por tipo de arquivo:

```
frontend/src/
├── usuario/          login, sessão e chamadas ao usuario-service
├── catalogo/         livros e estoque
├── carrinho/
├── checkout/
├── pagamento/        cartão e Pix com o Mercado Pago
├── pedido/           acompanhamento do pedido
└── compartilhado/    cliente HTTP, componentes e estilos usados por todos
```

Para rodar o front, com os serviços já de pé nas portas padrão:

```bash
cd frontend
npm ci
npm run dev
```

Ele abre em http://localhost:5173. O `vite.config.ts` repassa cada `/api/...` para o serviço certo, então o navegador fala com uma origem só e o cookie de sessão funciona sem configurar CORS.

## Endpoints

Cada serviço tem o próprio Swagger em `http://localhost:<porta>/swagger-ui.html`.

### pedido-service (3000)

| Método | Endpoint | O que faz |
|---|---|---|
| POST | `/api/pedidos` | Cria o pedido e inicia a saga |
| GET | `/api/pedidos/{id}` | Status do pedido, motivo da falha e tentativas de pagamento |
| POST | `/api/pedidos/{id}/tentativas` | Paga de novo um pedido com o pagamento recusado, trocando o cartão ou a forma: `{ "formaPagamento": "PIX" }` |
| POST | `/api/pedidos/{id}/devolucao` | Devolve um pedido concluído: cancela a NF-e, estorna o pagamento e repõe o estoque |
| GET | `/api/eventos?pedidoId=` | Último evento do pedido |
| GET | `/api/eventos?transacaoId=` | Último evento da transação |
| GET | `/api/eventos/todos` | Todos os eventos, do mais recente para o mais antigo |

Corpo do `POST /api/pedidos`:

```json
{
  "itens": [
    { "livro": { "codigo": "DOM_CASMURRO", "valorUnitario": 39.90 }, "quantidade": 2 },
    { "livro": { "codigo": "IRACEMA", "valorUnitario": 25.00 }, "quantidade": 1 }
  ],
  "formaPagamento": "CARTAO",
  "cartao": { "token": "<token do Mercado Pago>", "bandeira": "master", "tipo": "credit_card", "parcelas": 3 },
  "enderecoEntrega": {
    "cep": "01001000", "rua": "Praça da Sé", "numero": "100", "complemento": null,
    "bairro": "Sé", "cidade": "São Paulo", "estado": "SP"
  }
}
```

No Pix, mande `"formaPagamento": "PIX"` sem o `cartao`. O token só é gerado pelo formulário do site.

O pedido guarda uma cópia do endereço de entrega escolhido, como faz com o preço: se o cliente alterar ou apagar o endereço depois, o pedido continua com o endereço da compra. O endereço não viaja no evento da saga.

O `valorTotal` vem zerado na resposta do `POST`. Quem calcula é o pagamento, e o valor aparece no evento final.

### usuario-service (8093)

| Método | Endpoint | Login? | O que faz |
|---|---|---|---|
| POST | `/api/usuarios` | não | Cadastra o usuário e preenche o endereço pelo CEP |
| POST | `/api/usuarios/login` | não | Confere a senha e grava o JWT no cookie `livraria_sessao` |
| POST | `/api/usuarios/esqueci-senha` | não | Gera um token de recuperação; por enquanto ele sai no log, não por e-mail |
| POST | `/api/usuarios/redefinir-senha` | não | Troca a senha com o token de recuperação |
| GET | `/api/endereco/{cep}` | não | Consulta o endereço no ViaCEP |
| DELETE | `/api/sessao` | sim | Logout: invalida o token e apaga o cookie |
| GET | `/api/usuarios/me` | sim | Dados do usuário logado; o front usa para manter a sessão ao recarregar a página |
| GET | `/api/usuarios/me/enderecos` | sim | Endereços de entrega salvos (o do cadastro é o primeiro) |
| POST | `/api/usuarios/me/enderecos` | sim | Salva um endereço de entrega; no máximo 2 por usuário (`409 LIMITE_DE_ENDERECOS`) |
| PUT | `/api/usuarios/me/enderecos/{id}` | sim | Altera um endereço do próprio usuário |
| DELETE | `/api/usuarios/me/enderecos/{id}` | sim | Apaga um endereço do próprio usuário |

O cadastro e os endereços de entrega consultam o CEP no ViaCEP. Se ele estiver fora do ar ou demorar demais, aceitam o endereço digitado pelo cliente em `enderecoInformado` (rua, bairro, cidade e estado). Um CEP inexistente continua sendo recusado.

Corpo do cadastro e do login:

```json
{ "nome": "Carlos", "sobrenome": "Silva", "email": "carlos@teste.com", "senha": "Senha@123", "cep": "01001000", "numero": "100" }
```

```json
{ "email": "carlos@teste.com", "senha": "Senha@123" }
```

O login responde com `id`, `nome` e `email`. O token não vem no corpo, só no cabeçalho `Set-Cookie`, e o navegador passa a enviá-lo sozinho.

### validacao-livro-service (8090) e estoque-service (8092)

| Serviço | Método | Endpoint | O que faz |
|---|---|---|---|
| validacao-livro | POST | `/api/livros` | Cadastra o livro no catálogo e avisa o estoque pelo Kafka |
| validacao-livro | GET | `/api/livros` | Lista o catálogo com autor, categoria, descrição e capa (público) |
| validacao-livro | GET | `/api/livros/{codigo}` | Detalhe de um livro (público) |
| estoque | POST | `/api/estoques/entradas` | Soma uma entrada ao estoque de um livro |
| estoque | GET | `/api/estoques` | Lista a quantidade exata do estoque (operador e admin) |
| estoque | GET | `/api/estoques/disponibilidade` | Situação de cada livro para a vitrine: `DISPONIVEL`, `ULTIMAS_UNIDADES` ou `ESGOTADO` (público) |

As capas vêm da API pública de capas do Open Library (`covers.openlibrary.org`), pelo id da capa guardado no catálogo.

Os erros seguem sempre o mesmo formato:

```json
{ "code": "FILTRO_NAO_INFORMADO", "message": "Informe o pedidoId ou o transacaoId." }
```

## Configuração

As conexões vêm de variáveis de ambiente, com valores padrão para rodar local: `KAFKA_BROKER` em todos os serviços, `MONGO_DB_URI` no pedido, e `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USER` e `DB_PASSWORD` nos serviços com Postgres. No `docker-compose.yml` elas já apontam para os containers.

No usuario-service, `JWT_SECRET` é o segredo que criptografa os tokens (pelo menos 32 caracteres) e `SESSAO_COOKIE_SEGURO=true` faz o cookie só trafegar por https. Os dois têm valor padrão de desenvolvimento; em produção, o segredo tem que vir de fora do código.

No pagamento-service, o `.env` também aceita `MP_PIX_PRAZO` (prazo do Pix na loja, `PT6M`) e `MP_PIX_ESPERA_TESTE`, que adia a primeira consulta do Pix para dar tempo de ver o QR Code no modo de teste.

Em redes com proxy que inspeciona o HTTPS, o Java dentro do container não confia no certificado que o proxy coloca no lugar do certificado do site, e a consulta de CEP falha com `PKIX path building failed`. Para isso, a pasta `certificados/` é montada no usuario-service, que importa os `.crt` dela ao subir. Coloque ali o certificado raiz da sua rede; o passo a passo está em `certificados/README.md`. Os certificados não vão para o Git.

## O que ainda falta

- O relay da outbox lê as linhas pendentes sem travar nenhuma. Com uma instância por serviço, como no compose, está certo; com duas, as duas publicariam a mesma linha. A idempotência segura o efeito, mas a ordem pode embaralhar. A correção seria ler com `SELECT ... FOR UPDATE SKIP LOCKED`.
- As linhas enviadas da outbox nunca são apagadas. Falta uma limpeza agendada.
- O relay da outbox consulta a tabela a cada 500 ms, então cada etapa da saga ganha até meio segundo de espera. Num ambiente com mais volume, o caminho seria ler o log do banco com CDC (Debezium) em vez de consultar a tabela.
- O pedido-service só grava o evento no início e no fim, então enquanto a saga roda o `GET /api/eventos` não mostra as etapas já concluídas.
- Se o estorno do pagamento ou a devolução do estoque falharem por um erro de negócio, o serviço responde `FALHA` e a saga continua voltando como se a compensação tivesse dado certo.
- Não existe prazo para uma saga parada: se um serviço nunca responder, ninguém percebe.
- Os testes de integração cobrem o pedido, o pagamento, o estoque e a NF-e; a validação, o orquestrador e o usuário ainda só têm testes unitários.
- As mensagens que vão para a DLT ficam guardadas, mas ainda não tem como reenviar depois de corrigir o problema.
- Observabilidade (logs centralizados e rastreio da saga entre os serviços) fica para uma próxima versão, provavelmente com Elastic.
- O cadastro de usuário ainda não limita tentativas por IP, então um robô consegue testar quais e-mails têm conta. A correção completa é confirmar o cadastro por e-mail, que depende de o projeto passar a enviar e-mails.
- O bloqueio do login é por e-mail, então um robô ainda consegue testar a mesma senha em muitos e-mails diferentes. Falta o limite por IP. A contagem também fica na memória do serviço, então some num reinício e não é compartilhada entre instâncias; com mais de uma instância, ela teria que ir para o Redis.

## Autor

Carlos Emanuel, desenvolvedor back-end.
