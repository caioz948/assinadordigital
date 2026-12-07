# Assinador Digital de Documentos - UTFPR

Assinador digital de PDFs. Permite que um usuário:

- **faça login** com o usuário institucional da UTFPR (validado pela
  [Web API de Usuários da UTFPR](http://lds.td.utfpr.edu.br:8098/ldap-api/swagger-ui/index.html));
- **envie e valide** um arquivo PDF;
- **assine** o PDF com uma **assinatura digital criptográfica real**
  (CMS/PKCS#7, incorporada ao PDF) e uma **representação visual** (etiqueta)
  posicionada por ele, recebendo o PDF assinado para download;
- **convide outras pessoas da UTFPR para assinar** o mesmo documento
  (múltiplas assinaturas), encontrando-as por um **autocompletar** ligado à Web
  API de Usuários da UTFPR;
- **acompanhe as assinaturas pendentes** em um painel de notificações e receba
  **avisos por e-mail** quando houver um documento esperando por você;
- **verifique** as assinaturas de um PDF já assinado (conferência
  criptográfica de cada assinatura, inclusive em documentos com vários
  signatários).

A documentação técnica completa (arquitetura, arquivos e segurança)
está em [`docs/Documentacao-Tecnica.pdf`](docs/Documentacao-Tecnica.pdf).

> ⚠️ **Importante**: o certificado de desenvolvimento incluído no projeto é
> **autoassinado** e serve apenas para testes locais. Ele **não possui o
> mesmo valor jurídico de um certificado ICP-Brasil**. Para uso em produção é
> necessário configurar um certificado digital válido (ICP-Brasil ou outra
> Autoridade Certificadora reconhecida).

## 1. Tecnologias utilizadas

- Java 21
- Apache Maven
- Spring Boot 4.0.8 (Spring Framework 7)
- Spring Security 7 - controle de acesso, integrado à LDAP-API da UTFPR
- Spring Boot Mail (`spring-boot-starter-mail`) - notificação dos usuários
  convidados a assinar (desligado por padrão; sem SMTP, as mensagens são
  apenas registradas no log)
- Apache PDFBox 3.0.8 - manipulação e assinatura de PDF (Apache License 2.0)
- Bouncy Castle (`bcprov-jdk18on` / `bcpkix-jdk18on` 1.86) - assinatura
  criptográfica CMS/PKCS#7 (Bouncy Castle License, permissiva)
- HTML/CSS/JavaScript puro (sem framework de frontend) servidos como recursos
  estáticos do próprio Spring Boot
- PDF.js (`pdfjs-dist` 6.3.289, Apache License 2.0) - renderiza a prévia da
  página no navegador para o usuário posicionar a etiqueta antes de assinar;
  vendorizado localmente em `static/vendor/pdfjs/` (sem depender de CDN em
  runtime)
- Fontes Oswald e Noto Sans (SIL Open Font License 1.1), servidas localmente
  em `static/css/fonts/`

## 2. Requisitos

- JDK 21
- Apache Maven 3.9+

O projeto foi validado nesta máquina com **Microsoft Build of OpenJDK 21**
(`21.0.12.1`) e **Apache Maven 3.9.16**: `mvn clean install` compila o
código, e `mvn spring-boot:run` sobe a aplicação normalmente servindo a
página do Assinador Digital em `http://localhost:8080`.

## 3. Estrutura do projeto

```
src/main/java/br/edu/utfpr/td/tsi/assinadordigital/
├── Main.java                          # ponto de entrada Spring Boot
├── controller/
│   ├── DocumentoController.java       # POST /api/v1/documentos/upload e /verificar
│   ├── AssinaturaController.java      # POST /api/v1/assinaturas
│   ├── SolicitacaoAssinaturaController.java # /api/v1/solicitacoes (múltiplas assinaturas)
│   └── UsuarioController.java         # GET  /api/v1/usuarios/logado e /buscar (autocompletar)
├── security/
│   ├── LdapApiClient.java             # POST /usuario/autenticar e GET /usuario da LDAP-API
│   └── LdapApiAuthenticationProvider.java # AuthenticationProvider do Spring Security
├── model/
│   ├── SolicitacaoAssinatura.java     # documento em coleta de assinaturas
│   ├── Signatario.java                # usuário convidado a assinar
│   ├── StatusSolicitacao.java         # PENDENTE / CONCLUIDA / CANCELADA
│   └── StatusSignatario.java          # PENDENTE / ASSINADO
├── repository/
│   ├── SolicitacaoAssinaturaRepository.java # armazenamento temporário (PDF + metadados em disco)
│   └── SolicitacaoArmazenada.java     # formato do solicitacao.json gravado em disco
├── service/
│   ├── DocumentoService.java          # recebe e valida o PDF (ponto único de validação)
│   ├── AssinaturaService.java         # orquestra a assinatura (valida via DocumentoService, chama os demais)
│   ├── SolicitacaoAssinaturaService.java # regras das múltiplas assinaturas e limpeza do armazenamento
│   ├── NotificacaoEmailService.java   # e-mails de convite, progresso, conclusão e cancelamento
│   ├── NomeCertificado.java           # extrai o nome (CN) do certificado para exibição
│   ├── PdfService.java                # valida o conteúdo/assina o PDF e monta a etiqueta visual
│   ├── CertificadoService.java        # carrega o certificado/keystore configurado
│   ├── PdfSignatureService.java       # assinatura criptográfica CMS/PKCS#7 (Bouncy Castle)
│   ├── MaterialAssinatura.java        # chave privada + cadeia de certificados
│   ├── PosicaoAssinatura.java         # posição efetiva (já resolvida) da etiqueta
│   ├── PosicaoAssinaturaRequest.java  # posição opcional vinda do formulário (override)
│   └── ResultadoAssinatura.java       # bytes do PDF assinado + nome de arquivo
├── dto/
│   ├── DocumentoDTO.java              # dados do PDF validado (resposta do upload)
│   ├── ErroResponse.java              # formato padrão de resposta de erro
│   ├── UsuarioDTO.java                # usuário retornado pela LDAP-API (principal da sessão)
│   ├── UsuarioBuscaDTO.java           # resultado do autocompletar de signatários
│   ├── NovaSolicitacaoRequest.java    # título, mensagem e signatários informados na criação
│   ├── SignatarioRequest.java         # signatário informado pela tela
│   ├── SignatarioDTO.java             # signatário e sua situação, para exibição
│   └── SolicitacaoAssinaturaDTO.java  # solicitação e seu andamento, para exibição
├── config/
│   ├── AssinaturaKeystoreProperties.java  # signature.keystore.*
│   ├── BouncyCastleConfig.java            # registra o provedor criptográfico Bouncy Castle
│   ├── LdapApiProperties.java             # ldap-api.* (URL e timeouts)
│   ├── SecurityConfig.java                # regras de acesso, login/logout, CSRF
│   ├── PosicaoAssinaturaProperties.java   # assinatura.posicao.* (página/x/y/largura/altura)
│   ├── ArmazenamentoProperties.java       # assinatura.armazenamento.* (pasta e prazos)
│   ├── NotificacaoProperties.java         # assinatura.notificacao.* (e-mail e URL base)
│   ├── TarefasConfig.java                 # @EnableScheduling + @EnableAsync
│   └── UploadProperties.java              # assinatura.upload.*
└── exception/
    ├── ArquivoInvalidoException.java  # 400
    ├── SolicitacaoInvalidaException.java   # 400
    ├── AcessoNegadoSolicitacaoException.java # 403
    ├── SolicitacaoNaoEncontradaException.java # 404
    ├── PdfInvalidoException.java      # 422
    ├── CertificadoException.java      # 500
    ├── AssinaturaDigitalException.java# 500
    ├── ArmazenamentoException.java    # 500
    ├── ServicoUsuariosIndisponivelException.java # 503
    └── GlobalExceptionHandler.java    # @RestControllerAdvice centralizado

src/main/resources/
├── application.properties
├── certs/dev-keystore.p12             # certificado de DESENVOLVIMENTO (fake, sem valor jurídico)
└── static/
    ├── login.html                     # página de login (pública)
    ├── index.html                     # página principal com menu lateral: início, assinar, solicitar,
    │                                  # pendentes, minhas solicitações e verificar assinatura
    ├── css/tema.css                   # identidade visual: paleta UTFPR/TSI, tipografia e componentes base
    ├── css/index.css, css/login.css   # estilos de cada página (usam os tokens de tema.css)
    ├── css/fonts/                     # Oswald e Noto Sans (woff2, sem depender de CDN)
    ├── img/logo-utfpr.png, img/ilustracao-assinatura.svg
    ├── js/login.js                    # envia as credenciais para POST /login
    ├── js/index.js                    # navegação, resumo do início, usuário, assinatura e verificação
    ├── js/api.js                      # chamadas à API (token CSRF, sessão expirada, download)
    ├── js/preview.js                  # editor visual de posicionamento da etiqueta (PDF.js)
    ├── js/signatarios.js              # "Gerenciamento de Signatários" + autocompletar
    ├── js/solicitacoes.js             # criação, painel de notificações e acompanhamento
    └── vendor/pdfjs/                  # PDF.js vendorizado
```

### Identidade visual

A paleta segue o site do curso de TSI da UTFPR-TD
(<https://tsi.td.utfpr.edu.br/docentes>) e fica centralizada em variáveis CSS
em `static/css/tema.css`:

| Cor | Hex | Uso |
|-----|-----|-----|
| Grafite | `#232323` | menu lateral, botões principais, rodapé |
| Amarelo UTFPR | `#FECB29` | faixa superior, item ativo do menu, botões de destaque |
| Texto | `#444444` | corpo do texto |
| Petróleo | `#5A8B9F` | links e ícones de apoio |
| Celeste | `#AEDAEC` | realces informativos |

Títulos e menu usam **Oswald** (caixa alta no menu), e o texto usa **Noto Sans**,
as mesmas fontes do site do curso.


Fluxos:

- **Autenticação**: `login.html` → `POST /login` (Spring Security) →
  `LdapApiAuthenticationProvider` → `LdapApiClient` → `POST
  {ldap-api.url}/usuario/autenticar` com `{ "username", "senha" }`. Se a API
  devolver o usuário, a sessão é criada e o `UsuarioDTO` vira o principal; se
  responder 4xx, o login é recusado ("Usuário ou senha inválidos"); se estiver
  fora do ar, o login responde 503. O campo "Usuário" da tela de login aceita:
  o **e-mail institucional** (`ivanlsalvadori@utfpr.edu.br` → `ivanlsalvadori`,
  vale para servidores/professores, cujo username é o início do e-mail), o
  **username** (qualquer pessoa) ou só o **RA** (`1234567` → `a1234567`, o
  username dos alunos). O e-mail `@alunos` não serve, pois não corresponde ao
  username e a LDAP-API não busca por e-mail.
- **Validação**: `DocumentoController` → `DocumentoService` (arquivo vazio,
  tamanho, extensão, Content-Type) → `PdfService.validarConteudo` (assinatura
  `%PDF-`, abertura com PDFBox, ao menos 1 página) → `DocumentoDTO`.
- **Assinatura**: `AssinaturaController` → `AssinaturaService` →
  `DocumentoService` (mesma validação acima) → `PdfService` (monta a etiqueta
  visual e o campo de assinatura) → `PdfSignatureService` (gera a assinatura
  CMS/PKCS#7 usando o material fornecido por `CertificadoService`).

- **Múltiplas assinaturas**: `SolicitacaoAssinaturaController` →
  `SolicitacaoAssinaturaService`. O solicitante envia o PDF e a lista de
  signatários (escolhidos pelo autocompletar, que consulta `GET /usuario?nome=`
  da LDAP-API). O documento é guardado no **armazenamento temporário**
  (`SolicitacaoAssinaturaRepository`) e cada convidado é avisado pelo painel de
  notificações e por e-mail (`NotificacaoEmailService`). Cada signatário assina
  o arquivo guardado; a assinatura é **acrescentada de forma incremental**, sem
  invalidar as anteriores. Quando o último assina, a solicitação é concluída e
  o PDF fica disponível para download.

Como os dois primeiros fluxos validam pelo `DocumentoService`, um arquivo
aceito no envio é sempre aceito na assinatura, e vice-versa.

### 3.1. Armazenamento temporário dos PDFs

Enquanto um documento está em coleta de assinaturas, ele precisa existir em
algum lugar do servidor. Cada solicitação ocupa uma pasta própria dentro de
`assinatura.armazenamento.diretorio` (por padrão, dentro da pasta temporária
do sistema operacional, **fora** do projeto e do classpath):

```
<diretorio>/<id-da-solicitacao>/documento.pdf     # PDF em coleta, reescrito a cada assinatura
<diretorio>/<id-da-solicitacao>/solicitacao.json  # signatários, status e datas
```

Decisões de projeto:

- **O disco é a fonte da verdade**: os metadados também ficam em memória para
  consulta rápida, mas são recarregados do disco quando a aplicação sobe, de
  modo que reiniciar o servidor não perde as coletas em andamento. O PDF nunca
  fica em memória entre requisições.
- **Gravação atômica**: PDF e metadados são escritos em um arquivo `.tmp` e
  renomeados por cima do anterior, para que uma queda no meio da gravação não
  deixe um documento truncado.
- **Uma assinatura por vez**: as assinaturas de uma mesma solicitação são
  serializadas (trava por solicitação), já que todas reescrevem o mesmo
  arquivo.
- **Nada fica para sempre**: a pasta é apagada assim que o solicitante cancela
  ou remove a solicitação, e uma rotina agendada
  (`assinatura.armazenamento.intervalo-limpeza`) apaga as solicitações
  pendentes há mais de `assinatura.armazenamento.validade` e as concluídas há
  mais de `assinatura.armazenamento.validade-concluida`.
- **Acesso restrito**: o PDF guardado só pode ser lido pelo solicitante e pelos
  signatários convidados (403 para qualquer outro usuário autenticado).

## 4. Como configurar o certificado de desenvolvimento

O projeto já inclui um certificado de teste em
`src/main/resources/certs/dev-keystore.p12` (PKCS#12, alias `assinador-dev`,
senha `changeit`), usado por padrão. Para gerar um novo, caso necessário:

```bash
keytool -genkeypair -v \
  -alias assinador-dev \
  -keyalg RSA -keysize 2048 -sigalg SHA256withRSA -validity 3650 \
  -keystore dev-keystore.p12 -storetype PKCS12 -storepass changeit -keypass changeit \
  -dname "CN=Assinador Digital UTFPR (Certificado de Desenvolvimento), OU=TSI, O=UTFPR, L=Medianeira, ST=PR, C=BR"
```

Novamente: este certificado autoassinado é **apenas para desenvolvimento e
testes** - leitores de PDF o exibirão como "assinatura não confiável" (não
possui cadeia até uma Autoridade Certificadora raiz confiável), o que é o
comportamento esperado.

## 5. Variáveis de ambiente

Nenhuma senha ou dado sensível está no código-fonte; tudo é resolvido via
`application.properties` + variáveis de ambiente (com defaults apontando para
o certificado de desenvolvimento):

| Variável | Descrição | Padrão |
|---|---|---|
| `SIGNATURE_KEYSTORE_PATH` | Caminho do keystore (`classpath:...` ou `file:...`) | `classpath:certs/dev-keystore.p12` |
| `SIGNATURE_KEYSTORE_PASSWORD` | Senha do keystore | `changeit` |
| `SIGNATURE_KEYSTORE_ALIAS` | Alias do certificado | `assinador-dev` |
| `SIGNATURE_KEYSTORE_TYPE` | Tipo do keystore | `PKCS12` |
| `ASSINATURA_POSICAO_PAGINA` | Página da etiqueta (-1 = última página) | `-1` |
| `ASSINATURA_POSICAO_X` / `_Y` / `_WIDTH` / `_HEIGHT` | Posição/tamanho padrão da etiqueta em pontos (pt). `x`/`y` são a distância a partir do canto **inferior esquerdo** da página até o canto inferior esquerdo da etiqueta (convenção padrão de PDF) | `350` / `100` / `200` / `80` |
| `ASSINATURA_UPLOAD_MAX_SIZE` | Limite de upload (Spring) | `10MB` |
| `ASSINATURA_UPLOAD_MAX_SIZE_BYTES` | Limite de upload (regra de negócio) | `10485760` (10MB) |
| `SERVER_PORT` | Porta HTTP | `8080` |
| `LDAP_API_URL` | URL base da Web API de Usuários da UTFPR | `http://lds.td.utfpr.edu.br:8098/ldap-api` |
| `LDAP_API_CONNECT_TIMEOUT` / `LDAP_API_READ_TIMEOUT` | Timeouts da chamada à LDAP-API | `5s` / `10s` |
| `ASSINATURA_URL_VALIDACAO` | Endereço exibido na linha "Validar em:" da etiqueta | `http://localhost:8080/validator` |
| `ASSINATURA_CPF_TESTE` | CPF **falso** exibido na etiqueta quando a LDAP-API não informa o CPF (deixar vazio em produção) | `123.456.789-09` |
| `SESSAO_TIMEOUT` | Tempo de inatividade até a sessão expirar | `30m` |
| `ASSINATURA_ARMAZENAMENTO_DIR` | Pasta do armazenamento temporário dos PDFs em coleta | `${java.io.tmpdir}/assinador-digital/solicitacoes` |
| `ASSINATURA_ARMAZENAMENTO_VALIDADE` | Prazo máximo de uma solicitação pendente antes de ser descartada | `30d` |
| `ASSINATURA_ARMAZENAMENTO_VALIDADE_CONCLUIDA` | Tempo que um documento concluído continua disponível para download | `7d` |
| `ASSINATURA_ARMAZENAMENTO_LIMPEZA` | Intervalo da rotina de limpeza do armazenamento | `1h` |
| `ASSINATURA_EMAIL_HABILITADO` | Liga o envio real de e-mail (exige SMTP configurado) | `false` |
| `ASSINATURA_EMAIL_REMETENTE` | Remetente das notificações | `assinador-digital@utfpr.edu.br` |
| `ASSINATURA_URL_BASE` | Endereço do sistema usado nos links das notificações | `http://localhost:8080` |
| `SPRING_MAIL_HOST` / `SPRING_MAIL_PORT` / `SPRING_MAIL_USERNAME` / `SPRING_MAIL_PASSWORD` | Servidor SMTP, quando o envio real estiver ligado | (não definido) |

> 📧 **Notificações por e-mail**: com `ASSINATURA_EMAIL_HABILITADO=false`
> (padrão) ou sem SMTP configurado, nenhuma mensagem é enviada - o conteúdo
> que *seria* enviado aparece no log com o prefixo `[E-MAIL SIMULADO]`. Isso
> permite executar e demonstrar o sistema sem depender de um servidor de
> e-mail. O envio é assíncrono: um SMTP lento ou fora do ar não atrasa nem
> derruba a criação da solicitação ou a assinatura.

## 6. Como executar

```bash
mvn clean install
mvn spring-boot:run
```

Acesse `http://localhost:8080`: sem sessão, o navegador é levado para a
página de login (`/login.html`). Após o login, abre a página do **Assinador
Digital**, com o nome do usuário e o botão **Sair** no topo.

> ⚠️ A LDAP-API está hoje em **modo de desenvolvimento**: não há verificação
> real de senha, então qualquer senha com um username válido é aceita. Ela
> contempla apenas a comunidade acadêmica (alunos, professores e servidores).

## 7. Como utilizar a API

Todos os endpoints `/api/**` exigem sessão autenticada (sem sessão: **401**).
Requisições `POST` também exigem o token CSRF: o valor do cookie
`XSRF-TOKEN` deve ser enviado no header `X-XSRF-TOKEN` (sem ele: **403**).

### 7.0. Login, usuário logado e logout

```
POST /login                    (application/x-www-form-urlencoded)
username=<e-mail institucional, username ou RA>&password=<senha>
  200 { "sucesso": true, "mensagem": "...", "redirecionar": "/" }
  401 { "sucesso": false, "mensagem": "Usuário ou senha inválidos." }
  503 { "sucesso": false, "mensagem": "Não foi possível conectar ao serviço de autenticação..." }

GET  /api/v1/usuarios/logado   → 200 { "username", "nome", "email", "papel", "unidadeOrganizacional", ... }
POST /logout                   → 204
```

### 7.1. Enviar e validar um PDF

```
POST /api/v1/documentos/upload
Content-Type: multipart/form-data

arquivo=<arquivo.pdf>                    (obrigatório)
```

- **Sucesso (200)**: corpo JSON com os dados do documento:
  ```json
  {
    "nomeArquivo": "documento.pdf",
    "tipoConteudo": "application/pdf",
    "tamanhoBytes": 26051,
    "quantidadePaginas": 11,
    "mensagem": "PDF carregado e validado com sucesso!"
  }
  ```
- **Erro (400/422)**: mesmo formato de erro da assinatura (ver abaixo).

### 7.2. Assinar um PDF

```
POST /api/v1/assinaturas
Content-Type: multipart/form-data

arquivo=<arquivo.pdf>                    (obrigatório)
pagina=<opcional>                        página onde a etiqueta é inserida (1-based)
x=<opcional>                             distância a partir da esquerda da página (pt)
y=<opcional>                             distância a partir de baixo da página (pt)
width=<opcional>                         largura da etiqueta (pt)
height=<opcional>                        altura da etiqueta (pt)
```

`pagina`/`x`/`y`/`width`/`height` são opcionais e, juntos, permitem
sobrescrever a posição padrão configurada no servidor (`assinatura.posicao.*`)
para uma assinatura específica - é o que a página "Assinar PDF" usa ao
enviar a posição escolhida pelo usuário ao arrastar/redimensionar a etiqueta
no preview. Se `x`/`y`/`width`/`height` não vierem todos preenchidos, o
servidor ignora o override e usa a posição padrão. Coordenadas fora dos
limites da página são ajustadas automaticamente pelo servidor.

A etiqueta visual traz o logo da UTFPR, o **nome** (em dourado), o **CPF**
(completo, formatado como `123.456.789-09`; enquanto a LDAP-API devolver o CPF vazio, usa o
CPF falso de teste `assinatura.etiqueta.cpf-teste`) e o **e-mail** do
usuário logado (nomes longos quebram em duas linhas), além da data/hora, do início do hash SHA-256 do PDF original e
do endereço de validação (`assinatura.etiqueta.url-validacao`). Os dados vêm
sempre da sessão; o antigo parâmetro `nomeAssinante` foi removido.

- **Sucesso (200)**: corpo é o PDF assinado (`Content-Type: application/pdf`,
  `Content-Disposition: attachment; filename="documento_assinado.pdf"`).
- **Erro (400/422/500)**: corpo JSON no formato:
  ```json
  { "sucesso": false, "mensagem": "Formato inválido. O arquivo enviado deve ser um PDF." }
  ```

| Status | Quando ocorre |
|---|---|
| 400 | arquivo ausente/vazio, extensão/Content-Type inválido, conteúdo que não é PDF, tamanho excedido |
| 422 | PDF com extensão válida mas corrompido/não processável |
| 500 | falha de certificado ou falha ao gerar a assinatura digital |

### 7.3. Buscar usuários (autocompletar de signatários)

```
GET /api/v1/usuarios/buscar?nome=<texto>&limite=<1..25, padrão 8>
```

Repassa a busca por nome para a Web API de Usuários da UTFPR
(`GET /usuario?nome=`). Termos com menos de **3 caracteres** devolvem uma lista
vazia sem consultar a API. Resultados sem e-mail são descartados, porque não
poderiam ser notificados.

```json
[
  {
    "username": "fabioe",
    "nome": "Fabio Engel de Camargo",
    "email": "fabioe@utfpr.edu.br",
    "papel": "Professor Do Magisterio Superior",
    "unidadeOrganizacional": "COTSI-TD"
  }
]
```

| Status | Quando ocorre |
|---|---|
| 200 | busca realizada (lista pode vir vazia) |
| 503 | a Web API de Usuários da UTFPR não respondeu |

### 7.4. Solicitações de assinatura (múltiplos signatários)

```
POST   /api/v1/solicitacoes                 cria a solicitação (PDF + signatários)
GET    /api/v1/solicitacoes/pendentes       documentos aguardando a minha assinatura
GET    /api/v1/solicitacoes/minhas          solicitações que eu criei
GET    /api/v1/solicitacoes/{id}            detalhes de uma solicitação
GET    /api/v1/solicitacoes/{id}/arquivo    PDF guardado (prévia antes de assinar)
POST   /api/v1/solicitacoes/{id}/assinar    registra a minha assinatura
GET    /api/v1/solicitacoes/{id}/download   PDF final, após todas as assinaturas
DELETE /api/v1/solicitacoes/{id}            cancela (pendente) ou descarta (concluída)
```

**Criar** (`multipart/form-data`):

```
arquivo=<arquivo.pdf>                    (obrigatório)
signatarios=<JSON>                       (obrigatório)
```

```json
{
  "titulo": "Ata da reunião de 03/11/2026",
  "mensagem": "Por favor, assinem até sexta-feira.",
  "signatarios": [
    { "username": "ivanlsalvadori", "nome": "Ivan Luiz Salvadori", "email": "ivanlsalvadori@utfpr.edu.br" },
    { "username": "fabioe", "nome": "Fabio Engel de Camargo", "email": "fabioe@utfpr.edu.br" }
  ]
}
```

O `username` é preenchido pelo autocompletar. Se vier vazio (dados digitados à
mão), o servidor tenta descobri-lo pela Web API de Usuários e, por último, usa
o início do e-mail institucional. São aceitos de 1 a 20 signatários, sem
repetições; o próprio solicitante pode ser um deles.

**Resposta** (também devolvida por `/pendentes`, `/minhas`, `/{id}` e
`/assinar`):

```json
{
  "id": "0b0b…",
  "nomeArquivo": "ata.pdf",
  "titulo": "Ata da reunião de 03/11/2026",
  "mensagem": "Por favor, assinem até sexta-feira.",
  "solicitanteNome": "Ivan Luiz Salvadori",
  "criadoEm": "03/11/2026 14:12",
  "status": "PENDENTE",
  "statusDescricao": "Aguardando assinaturas",
  "totalSignatarios": 2,
  "totalAssinados": 1,
  "aguardaMinhaAssinatura": true,
  "souSolicitante": false,
  "signatarios": [
    { "username": "ivanlsalvadori", "nome": "Ivan Luiz Salvadori", "email": "…", "status": "ASSINADO", "assinadoEm": "03/11/2026 14:15" },
    { "username": "fabioe", "nome": "Fabio Engel de Camargo", "email": "…", "status": "PENDENTE", "assinadoEm": null }
  ]
}
```

**Assinar** aceita os mesmos parâmetros opcionais de posição da etiqueta
(`pagina`, `x`, `y`, `width`, `height`) usados em `/api/v1/assinaturas`, de
modo que cada signatário escolhe onde a sua etiqueta aparece.

**Cancelar/descartar**: `DELETE /api/v1/solicitacoes/{id}` cancela a coleta e
apaga o documento; com `?concluida=true`, remove do servidor um documento já
concluído. Em ambos os casos, somente o solicitante pode fazê-lo.

| Status | Quando ocorre |
|---|---|
| 400 | sem signatários, signatário repetido, e-mail inválido, assinatura repetida, download antes de todos assinarem |
| 403 | usuário que não participa da solicitação, ou cancelamento por quem não a criou |
| 404 | solicitação inexistente, já removida ou expirada |
| 503 | a Web API de Usuários da UTFPR não respondeu ao resolver um signatário |

## 8. Como realizar um teste de assinatura manual

```bash
# 1. obtém o cookie CSRF e faz login (guardando a sessão em cookies.txt)
curl -s -c cookies.txt -b cookies.txt -o /dev/null http://localhost:8080/login.html
TOKEN=$(grep XSRF-TOKEN cookies.txt | awk '{print $7}')
curl -s -c cookies.txt -b cookies.txt -H "X-XSRF-TOKEN: $TOKEN" \
  -d "username=ivanlsalvadori&password=minhaSenha" http://localhost:8080/login

# 2. assina (o token CSRF é renovado após o login)
TOKEN=$(grep XSRF-TOKEN cookies.txt | awk '{print $7}')
curl -X POST -b cookies.txt -H "X-XSRF-TOKEN: $TOKEN" \
  http://localhost:8080/api/v1/assinaturas \
  -F "arquivo=@/caminho/para/documento.pdf" \
  -o documento_assinado.pdf
```

Ou pela interface web, em `http://localhost:8080`:

1. Selecione um PDF e clique em **"Enviar PDF"**: o servidor valida o arquivo
   e a página mostra nome, tipo, tamanho e quantidade de páginas.
2. Uma prévia da página é exibida com uma etiqueta que pode ser **arrastada e
   redimensionada** com o mouse (é possível navegar entre as páginas do
   documento).
3. Clique em **"Assinar PDF"**: o download do PDF assinado inicia
   automaticamente, com a etiqueta na posição escolhida.

Se a prévia não puder ser carregada (ex.: PDF protegido por senha), o botão
"Assinar PDF" continua disponível e a assinatura usa a posição padrão do
servidor.

### 8.1. Como coletar múltiplas assinaturas pela interface web

A página inicial é organizada em quatro abas:

1. **Assinar agora** - fluxo individual descrito acima (e o botão "Verificar
   Assinatura").
2. **Solicitar assinaturas** - escolha o PDF, dê um título e um recado
   opcionais e preencha o **Gerenciamento de Signatários**: digite o nome no
   campo "Nome" e, a partir de **3 letras**, uma lista de sugestões aparece com
   nome, e-mail e unidade de cada pessoa (dados vindos da Web API de Usuários
   da UTFPR). Ao escolher alguém, nome e e-mail são preenchidos
   automaticamente. Use **"+ Adicionar Signatário"** para incluir outras
   pessoas e **"Remover"** para tirar alguma. Em **"Salvar Signatários"**, o
   documento é guardado no servidor e os convidados são notificados.
3. **Pendentes** - painel de notificações: lista os documentos em que você foi
   convidado a assinar, com quem solicitou, o recado e quem já assinou. O sino
   no topo da página mostra a quantidade e é atualizado a cada minuto. Em
   **"Assinar documento"**, a prévia do PDF guardado é carregada, você posiciona
   a sua etiqueta e confirma.
4. **Minhas solicitações** - acompanhamento do que você enviou: quantas
   assinaturas já saíram, quem ainda falta, **cancelar** a coleta ou **baixar o
   documento assinado** quando todos tiverem assinado.

Cada assinatura é acrescentada ao mesmo arquivo de forma incremental, de modo
que todas permanecem válidas e verificáveis no documento final.

## 9. Como verificar a assinatura em um leitor compatível

1. Abra o `documento_assinado.pdf` no **Adobe Acrobat Reader** (ou outro
   leitor compatível com assinaturas PDF/CMS).
2. Vá até o painel de assinaturas (em geral, um aviso/ícone já aparece no
   topo do documento indicando que ele foi assinado digitalmente).
3. O leitor mostrará os detalhes do certificado utilizado. Como o certificado
   de desenvolvimento é autoassinado, o leitor indicará que a **identidade do
   assinante não pôde ser verificada** (cadeia de confiança desconhecida) -
   isso é esperado para um certificado de teste, mas o leitor deve confirmar
   que **o documento não foi alterado após a assinatura**.
4. Para testar a detecção de alterações: edite/salve o PDF assinado em
   qualquer editor e reabra-o - o leitor deve indicar que o documento foi
   modificado após a assinatura.
5. Em um documento com **vários signatários**, o leitor mostra uma assinatura
   para cada pessoa, todas válidas: cada uma cobre o documento como ele estava
   quando foi assinada (gravação incremental).

O botão **"Verificar Assinatura"** da própria aplicação faz a mesma conferência
sem depender de um leitor externo: para cada assinatura encontrada, recalcula o
resumo criptográfico sobre exatamente os bytes que ela cobre e o confere contra
o certificado embutido, e ainda avisa quando há conteúdo acrescentado depois da
última assinatura.

### 9.1. Como executar os testes automatizados

```bash
mvn test
```

Além do teste de autenticação já existente, a Sprint #4 inclui um teste de
integração que percorre o fluxo completo (criação da solicitação, painel de
pendências, as duas assinaturas sobre o mesmo arquivo, download final com as
**duas assinaturas verificadas como válidas**, detecção de documento
adulterado, controle de acesso, cancelamento e autocompletar) e testes das
notificações por e-mail.

## 10. Limitações atuais

- O login identifica o usuário, mas a assinatura criptográfica ainda usa um
  **único certificado compartilhado** (o do servidor): o nome do usuário logado
  aparece na etiqueta e como signatário, porém o certificado não é pessoal.
- A LDAP-API está em modo de desenvolvimento (não verifica a senha).
- O editor visual de posicionamento (arrastar/redimensionar a etiqueta no
  preview, com navegação entre páginas) já existe na página inicial,
  mas ainda é por página única de cada vez - não há, por exemplo, múltiplas
  etiquetas na mesma assinatura.
- As solicitações de assinatura são guardadas em **arquivos no disco do
  servidor**, não em banco de dados: funciona para um servidor único e
  sobrevive a reinicializações, mas não a vários servidores em paralelo.
- As assinaturas podem ser feitas em **qualquer ordem**; não há, por enquanto,
  fluxo com ordem obrigatória entre os signatários.
- O convite é enviado ao e-mail institucional devolvido pela Web API de
  Usuários; quem não tiver e-mail cadastrado não pode ser convidado.
- O certificado de desenvolvimento não possui validade jurídica; produção
  exige um certificado real (ICP-Brasil ou equivalente).

## 11. Próximos passos possíveis

- Integração com certificados ICP-Brasil (A1/A3, cartão/token).
- Ordem obrigatória entre os signatários (assinatura em cadeia) e prazo por
  solicitação.
- Lembretes automáticos para quem ainda não assinou.
- Carimbo de tempo (TSA, RFC 3161): hoje o horário da assinatura é o do
  relógio do servidor, e o Adobe Reader informa isso ("O horário de
  assinatura é o que consta no computador do signatário").
- Histórico/consulta de documentos assinados (persistência em banco de dados).
- Vínculo do documento assinado à conta do usuário (histórico por usuário).
- Autenticação institucional federada (CAFe) e certificado pessoal por
  usuário (em vez de um único certificado compartilhado), também nos moldes
  do ICPEdu - ficaria a critério de uma sprint futura, já que exigiria
  integração com identidade federada (SAML/OAuth) fora do escopo atual.
