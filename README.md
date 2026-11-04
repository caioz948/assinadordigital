# Assinador Digital de Documentos - UTFPR

Assinador digital de PDFs. Permite que um usuário:

- **faça login** com o usuário institucional da UTFPR (validado pela
  [Web API de Usuários da UTFPR](http://lds.td.utfpr.edu.br:8098/ldap-api/swagger-ui/index.html));
- **envie e valide** um arquivo PDF;
- **assine** o PDF com uma **assinatura digital criptográfica real**
  (CMS/PKCS#7, incorporada ao PDF) e uma **representação visual** (etiqueta)
  posicionada por ele, recebendo o PDF assinado para download.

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
- Apache PDFBox 3.0.8 - manipulação e assinatura de PDF (Apache License 2.0)
- Bouncy Castle (`bcprov-jdk18on` / `bcpkix-jdk18on` 1.86) - assinatura
  criptográfica CMS/PKCS#7 (Bouncy Castle License, permissiva)
- HTML/CSS/JavaScript puro (sem framework de frontend) servidos como recursos
  estáticos do próprio Spring Boot
- PDF.js (`pdfjs-dist` 6.3.289, Apache License 2.0) - renderiza a prévia da
  página no navegador para o usuário posicionar a etiqueta antes de assinar;
  vendorizado localmente em `static/vendor/pdfjs/` (sem depender de CDN em
  runtime)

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
│   ├── DocumentoController.java       # POST /api/v1/documentos/upload
│   ├── AssinaturaController.java      # POST /api/v1/assinaturas
│   └── UsuarioController.java         # GET  /api/v1/usuarios/logado
├── security/
│   ├── LdapApiClient.java             # chama POST /usuario/autenticar da LDAP-API
│   └── LdapApiAuthenticationProvider.java # AuthenticationProvider do Spring Security
├── service/
│   ├── DocumentoService.java          # recebe e valida o PDF (ponto único de validação)
│   ├── AssinaturaService.java         # orquestra a assinatura (valida via DocumentoService, chama os demais)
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
│   └── UsuarioDTO.java                # usuário retornado pela LDAP-API (principal da sessão)
├── config/
│   ├── AssinaturaKeystoreProperties.java  # signature.keystore.*
│   ├── BouncyCastleConfig.java            # registra o provedor criptográfico Bouncy Castle
│   ├── LdapApiProperties.java             # ldap-api.* (URL e timeouts)
│   ├── SecurityConfig.java                # regras de acesso, login/logout, CSRF
│   ├── PosicaoAssinaturaProperties.java   # assinatura.posicao.* (página/x/y/largura/altura)
│   └── UploadProperties.java              # assinatura.upload.*
└── exception/
    ├── ArquivoInvalidoException.java  # 400
    ├── PdfInvalidoException.java      # 422
    ├── CertificadoException.java      # 500
    ├── AssinaturaDigitalException.java# 500
    └── GlobalExceptionHandler.java    # @RestControllerAdvice centralizado

src/main/resources/
├── application.properties
├── certs/dev-keystore.p12             # certificado de DESENVOLVIMENTO (fake, sem valor jurídico)
└── static/
    ├── login.html                     # página de login (pública)
    ├── index.html                     # página inicial: envio, validação, preview e assinatura
    ├── css/index.css, css/login.css
    ├── js/login.js                    # envia as credenciais para POST /login
    ├── js/index.js                    # lógica da página inicial (upload, preview com PDF.js, assinatura)
    └── vendor/pdfjs/                  # PDF.js vendorizado


```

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

Como os dois fluxos validam pelo `DocumentoService`, um arquivo aceito no
envio é sempre aceito na assinatura, e vice-versa.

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

## 10. Limitações atuais

- O login identifica o usuário, mas a assinatura criptográfica ainda usa um
  **único certificado compartilhado** (o do servidor): o nome do usuário logado
  aparece na etiqueta e como signatário, porém o certificado não é pessoal.
- A LDAP-API está em modo de desenvolvimento (não verifica a senha).
- O editor visual de posicionamento (arrastar/redimensionar a etiqueta no
  preview, com navegação entre páginas) já existe na página inicial,
  mas ainda é por página única de cada vez - não há, por exemplo, múltiplas
  etiquetas na mesma assinatura.
- O certificado de desenvolvimento não possui validade jurídica; produção
  exige um certificado real (ICP-Brasil ou equivalente).

## 11. Próximos passos possíveis

- Suporte a múltiplos assinantes por documento.
- Integração com certificados ICP-Brasil (A1/A3, cartão/token).
- Carimbo de tempo (TSA, RFC 3161): hoje o horário da assinatura é o do
  relógio do servidor, e o Adobe Reader informa isso ("O horário de
  assinatura é o que consta no computador do signatário").
- Histórico/consulta de documentos assinados (persistência em banco de dados).
- Vínculo do documento assinado à conta do usuário (histórico por usuário).
- Autenticação institucional federada (CAFe) e certificado pessoal por
  usuário (em vez de um único certificado compartilhado), também nos moldes
  do ICPEdu - ficaria a critério de uma sprint futura, já que exigiria
  integração com identidade federada (SAML/OAuth) fora do escopo atual.
