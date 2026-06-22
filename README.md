# Digital Signature Platform

Plataforma acadêmica para fluxos de assinatura eletrônica de documentos PDF com múltiplos signatários, verificação de identidade apoiada pela CNH Digital e validação criptográfica das assinaturas.

Academic platform for multi-signer electronic PDF workflows, identity verification supported by the Brazilian Digital Driver's License, and cryptographic signature validation.

[Português](#português) · [English](#english)

> **Status acadêmico / Academic status:** este projeto é um protótipo de pesquisa e não está pronto para uso em produção. Os certificados emitidos pela aplicação partem de uma autoridade certificadora local e **não equivalem a certificados qualificados ICP-Brasil**. / This is a research prototype and is not production-ready. Certificates issued by the application originate from a local certification authority and **are not equivalent to qualified ICP-Brasil certificates**.

---

## Português

### Visão geral

A **Digital Signature Platform** organiza a assinatura eletrônica como um ciclo de vida completo, e não apenas como a inserção de uma imagem em um PDF. Um usuário pode cadastrar um documento, convidar vários signatários, acompanhar pendências, aplicar assinaturas sucessivas sem invalidar as anteriores e validar posteriormente os blocos criptográficos presentes no arquivo.

O projeto combina:

- assinatura incremental de PDFs com **Apache PDFBox**;
- estruturas criptográficas **CMS/PKCS#7**, certificados X.509 e assinaturas RSA/SHA-256 com **Bouncy Castle**;
- cadastro, verificação de e-mail, recuperação de senha e autenticação de dois fatores TOTP;
- verificação criptográfica da CNH Digital contra a cadeia **ICP-Brasil**, com consulta não bloqueante a CRLs, análise de carimbo de tempo e extração de nome/CPF por OCR;
- gestão de documentos e versões no **MongoDB/GridFS**;
- convites individualizados por e-mail, tokens de acesso e acompanhamento do estado de cada assinatura;
- selo visual posicionável, renderizado com Thymeleaf e OpenHTML2PDF;
- validação posterior das assinaturas e registro de evidências técnicas de auditoria.

### Fluxo funcional

```mermaid
flowchart LR
    A[Proprietário envia o PDF] --> B[Plataforma armazena original no GridFS]
    B --> C[Convites individuais por e-mail]
    C --> D[Signatário autentica e valida identidade]
    D --> E[Posiciona o selo e confirma]
    E --> F[Certificado X.509 derivado para o evento]
    F --> G[Assinatura CMS e atualização incremental do PDF]
    G --> H{Todos assinaram?}
    H -- Não --> C
    H -- Sim --> I[Documento concluído e partes notificadas]
    I --> J[Download e validação posterior]
```

Cada convite é associado ao e-mail do signatário e a um token único. A aplicação mantém separadamente o PDF original e a versão corrente, aplica controle otimista de concorrência e remove versões intermediárias que deixaram de ser necessárias.

### Arquitetura

O sistema utiliza um monólito modular em camadas, com páginas renderizadas no servidor:

```mermaid
flowchart TB
    Browser[Navegador] --> Web[Controllers + Thymeleaf]
    Web --> App[Serviços de aplicação]
    App --> Auth[Usuários, sessão, e-mail e TOTP]
    App --> Docs[Documentos, convites e ciclo de vida]
    App --> Crypto[Assinatura e validação criptográfica]
    App --> Identity[Validação da CNH Digital]
    Docs --> Mongo[(MongoDB + GridFS)]
    Auth --> Mongo
    Auth --> SMTP[Servidor SMTP]
    Crypto --> PKCS12[PKCS#12 externo]
    Crypto --> PDF[PDFBox + Bouncy Castle + OpenHTML2PDF]
    Identity --> OCR[Tesseract OCR]
    Identity --> ICP[Certificados e CRLs ICP-Brasil]
```

| Camada | Tecnologias e responsabilidades |
|---|---|
| Interface web | Thymeleaf, HTML e CSS; formulários, painel, visualização e posicionamento do selo |
| Aplicação | Spring Boot 3.0, controllers e serviços de domínio |
| Segurança de conta | BCrypt, verificação por e-mail, redefinição de senha e TOTP/Google Authenticator |
| Documentos | PDFBox, atualizações incrementais, versões original/corrente e selo visual |
| Criptografia | Bouncy Castle, CMS, X.509, PKIX e RSA/SHA-256 |
| Identidade | Validação da assinatura da CNH Digital, cadeia ICP-Brasil, CRL, TSA e Tess4J/Tesseract |
| Persistência | Spring Data MongoDB e GridFS |
| Infraestrutura | Maven, Docker Compose, MongoDB e SMTP |

### Pré-requisitos

Para Docker, são necessários Docker Engine e Docker Compose. Para execução local, use:

- Java 17;
- Maven 3.9 ou compatível;
- MongoDB;
- Tesseract OCR com o pacote de idioma português;
- um servidor SMTP para os fluxos de e-mail;
- uma autoridade certificadora de desenvolvimento em PKCS#12 para assinar e validar documentos.

### Configuração segura

Nenhum certificado ou senha deve ser versionado. As propriedades sensíveis são recebidas por variáveis de ambiente. Comece pelo modelo:

```bash
cp .env.example .env
mkdir -p secrets
```

Coloque a autoridade certificadora local em `secrets/certificado.p12`. O diretório `secrets/`, arquivos PKCS#12 e o `.env` estão ignorados pelo Git e pelo contexto de build do Docker.

Para gerar uma autoridade **exclusivamente de desenvolvimento**, é possível usar OpenSSL:

```bash
openssl req -x509 -newkey rsa:4096 -sha256 -days 3650 -nodes \
  -keyout secrets/ca.key \
  -out secrets/ca.crt \
  -subj "/C=BR/O=Development/CN=Digital Signature Platform Development CA" \
  -addext "basicConstraints=critical,CA:TRUE" \
  -addext "keyUsage=critical,keyCertSign,cRLSign,digitalSignature"

openssl pkcs12 -export \
  -out secrets/certificado.p12 \
  -inkey secrets/ca.key \
  -in secrets/ca.crt \
  -name digital-signature-development-ca
```

Use a mesma senha informada no segundo comando como `CERTIFICATE_PASSWORD`. Essa autoridade local serve apenas para desenvolvimento e demonstração acadêmica.

Principais variáveis:

| Variável | Finalidade | Padrão de desenvolvimento |
|---|---|---|
| `CERTIFICATE_PATH` | Caminho externo do PKCS#12 | `./secrets/certificado.p12` |
| `CERTIFICATE_PASSWORD` | Senha do PKCS#12 | sem valor |
| `CERTIFICATE_COMMON_NAME` | Nome da autoridade local | `Digital Signature Platform` |
| `CERTIFICATE_VALIDITY_TIME` | Validade do certificado derivado, em minutos | `1440` |
| `MONGODB_HOST` / `MONGODB_PORT` | Conexão com o MongoDB | `localhost` / `27017` |
| `MONGODB_DATABASE` | Banco da aplicação | `digital-signature` |
| `MONGODB_USERNAME` / `MONGODB_PASSWORD` | Credenciais do banco | `root` / `root` |
| `MAIL_HOST` / `MAIL_PORT` | Servidor SMTP | `smtp.example.com` / `587` |
| `MAIL_USERNAME` / `MAIL_PASSWORD` | Credenciais SMTP | sem valor |
| `MAIL_FROM` | Remetente das mensagens | `noreply@example.com` |
| `APP_BASE_URL` | URL usada em links enviados por e-mail | `http://localhost:8080` |
| `ICP_BRASIL_CACHE_DIR` | Cache do conjunto de certificados ICP-Brasil | `.cache/icp-brasil` |

Substitua todos os padrões de senha fora de um ambiente local e use um gerenciador de segredos em qualquer implantação real.

### Execução com Docker

Depois de configurar `.env` e `secrets/certificado.p12`:

```bash
docker compose up --build
```

A aplicação estará em <http://localhost:8080> e o MongoDB em `localhost:27017`. Para encerrar:

```bash
docker compose down
```

Use `docker compose down -v` somente quando também desejar apagar os volumes locais do MongoDB e do repositório Maven.

### Execução local

Inicie o MongoDB, instale o Tesseract com o idioma português e carregue as variáveis do arquivo `.env`:

```bash
set -a
source .env
set +a
mvn spring-boot:run
```

No Linux baseado em Debian/Ubuntu, as dependências de OCR podem ser instaladas com `tesseract-ocr`, `tesseract-ocr-por`, `libtesseract-dev` e `libleptonica-dev`.

### Testes

```bash
mvn test
```

Os testes atuais cobrem regras críticas do fluxo de convites, incluindo vínculo entre convite e e-mail autenticado, expiração, rejeição e conflitos otimistas durante assinaturas concorrentes.

### Estrutura do repositório

```text
src/main/java/.../projeto_assinador/
├── config/       # Segurança, interceptadores e configuração web
├── controller/   # Autenticação, documentos, assinatura, perfil e validação
├── dto/          # Objetos de entrada e saída
├── model/        # Usuários, documentos, convites, auditoria e estados
├── repository/   # Repositórios MongoDB
├── scheduler/    # Expiração e limpeza de documentos
├── service/      # Contratos e serviços criptográficos/identidade
└── validation/   # Validação de CPF

src/main/resources/
├── static/       # CSS e imagens
├── templates/    # Páginas e fragmentos Thymeleaf
└── ssl/          # Certificado público intermediário usado no acesso à ICP-Brasil
```

### Origem acadêmica e evolução do projeto

O repositório nasceu em um **projeto de extensão da Universidade Tecnológica Federal do Paraná (UTFPR)**. A base colaborativa foi desenvolvida por Eduardo Maciel, Fellipe Altran Fernandes e Carlos Eduardo Nishi. O encerramento dessa fase está preservado pela tag [`extension-project-completion`](../../tree/extension-project-completion), datada de 16 de dezembro de 2025.

Na etapa de extensão, a equipe estabeleceu a aplicação Spring Boot, as telas iniciais, cadastro e autenticação, integração com MongoDB, autenticação de dois fatores, assinatura e pré-visualização de PDFs, selo visual posicionável e validação inicial de documentos.

Após o encerramento formal da extensão, **Eduardo Maciel assumiu individualmente a evolução do software como artefato associado ao seu Trabalho de Conclusão de Curso**. Entre abril e junho de 2026, essa evolução transformou a demonstração inicial em uma plataforma voltada ao ciclo completo de assinatura:

- criação de documentos com vários signatários e convites individualizados;
- armazenamento do original e das versões assinadas no GridFS;
- controle de estados, cancelamento, rejeição, expiração e limpeza programada;
- controle otimista de concorrência para assinaturas simultâneas;
- verificação de identidade apoiada pela CNH Digital, com PKIX, CRL, TSA e OCR;
- emissão de um certificado X.509 derivado para cada evento de assinatura;
- assinatura incremental, preservação das assinaturas anteriores e download do original;
- reestruturação das telas, responsividade e gestão da conta;
- Docker Compose, cache dos certificados ICP-Brasil e testes de regras críticas;
- endurecimento do fluxo de convites, validação e tratamento de erros.

Essa separação histórica é importante: o protótipo inicial é resultado do trabalho dos três autores; a arquitetura de gestão documental e a análise acadêmica posteriores correspondem à evolução individual realizada por Eduardo Maciel para o TCC.

### Autores

| Autor | Participação | Contato |
|---|---|---|
| **Eduardo Maciel** | Base do projeto de extensão; backend, autenticação, 2FA e assinatura. Responsável pela evolução pós-extensão e pelo TCC. | [GitHub](https://github.com/DuMaciel) · `edumaciel1221@gmail.com` |
| **Fellipe Altran Fernandes** | Estrutura inicial, interface, fluxos de cadastro/login, assinatura visual e componentes de validação. | [GitHub](https://github.com/FellipeAltran) · `altranfellipe@gmail.com` |
| **Carlos Eduardo Nishi** | Evolução do serviço de assinatura, geração de certificados e ajustes de segurança criptográfica. | [GitHub](https://github.com/IshinSolarc) · `carlosnishi3528@gmail.com` |

### Limitações conhecidas

- A autoridade certificadora usada para assinar documentos é local; as assinaturas resultantes não são qualificadas ICP-Brasil.
- A validação criptográfica da CNH confirma a integridade e a cadeia do documento, mas não prova biometricamente que quem o apresentou é seu titular.
- A consulta a CRLs opera em modo tolerante a falhas de rede; indisponibilidade externa pode impedir uma confirmação completa de revogação.
- O controle de acesso HTTP usa sessão e interceptadores próprios; a configuração atual do Spring Security permite todas as requisições e desabilita CSRF.
- Segredos TOTP são armazenados sem criptografia em repouso.
- A implantação de produção ainda exigiria HTTPS, gestão externa de chaves e segredos, políticas de backup, monitoramento, auditoria reforçada e uma revisão de segurança independente.

### Referência acadêmica

Este repositório é o artefato de software associado ao TCC de Eduardo Maciel. Depois de publicar o repositório, substitua a URL abaixo pelo endereço definitivo:

```bibtex
@software{maciel_digital_signature_platform_2026,
  author  = {Maciel, Eduardo and Fernandes, Fellipe Altran and Nishi, Carlos Eduardo},
  title   = {Digital Signature Platform},
  year    = {2026},
  url     = {https://github.com/OWNER/digital-signature-platform},
  note    = {Software associado a trabalho de conclusão de curso}
}
```

### Licença

Distribuído sob a licença MIT. Consulte [Licence](Licence).

---

## English

### Overview

**Digital Signature Platform** treats electronic signing as a complete document lifecycle rather than the placement of an image on a PDF. A user can register a document, invite multiple signers, track pending actions, apply successive signatures without invalidating previous ones, and later validate the cryptographic signature blocks embedded in the file.

The project combines:

- incremental PDF signing with **Apache PDFBox**;
- **CMS/PKCS#7**, X.509 certificates, and RSA/SHA-256 signatures with **Bouncy Castle**;
- account registration, email verification, password recovery, and TOTP two-factor authentication;
- cryptographic validation of the Brazilian Digital Driver's License against **ICP-Brasil**, including non-blocking CRL checks, timestamp analysis, and OCR extraction of the holder's name and tax identifier;
- document and version management with **MongoDB/GridFS**;
- email invitations, individual access tokens, and per-signer status tracking;
- a positionable visual signature stamp rendered with Thymeleaf and OpenHTML2PDF;
- subsequent signature validation and technical audit evidence.

### Functional flow

```mermaid
flowchart LR
    A[Owner uploads a PDF] --> B[Platform stores the original in GridFS]
    B --> C[Individual email invitations]
    C --> D[Signer authenticates and verifies identity]
    D --> E[Positions the stamp and confirms]
    E --> F[Event-specific derived X.509 certificate]
    F --> G[CMS signature and incremental PDF update]
    G --> H{Has everyone signed?}
    H -- No --> C
    H -- Yes --> I[Document completed and parties notified]
    I --> J[Download and later validation]
```

Each invitation is bound to the signer's email address and a unique token. The application keeps the original and current PDF versions separately, uses optimistic concurrency control, and deletes intermediate files that are no longer required.

### Architecture

The application is a layered modular monolith with server-rendered pages:

```mermaid
flowchart TB
    Browser --> Web[Controllers + Thymeleaf]
    Web --> App[Application services]
    App --> Auth[Users, sessions, email and TOTP]
    App --> Docs[Documents, invitations and lifecycle]
    App --> Crypto[Cryptographic signing and validation]
    App --> Identity[Digital Driver's License validation]
    Docs --> Mongo[(MongoDB + GridFS)]
    Auth --> Mongo
    Auth --> SMTP[SMTP server]
    Crypto --> PKCS12[External PKCS#12]
    Crypto --> PDF[PDFBox + Bouncy Castle + OpenHTML2PDF]
    Identity --> OCR[Tesseract OCR]
    Identity --> ICP[ICP-Brasil certificates and CRLs]
```

| Layer | Technologies and responsibilities |
|---|---|
| Web interface | Thymeleaf, HTML, and CSS; forms, dashboard, viewing, and stamp positioning |
| Application | Spring Boot 3.0, controllers, and domain services |
| Account security | BCrypt, email verification, password reset, and TOTP |
| Documents | PDFBox, incremental updates, original/current versions, and visual stamp |
| Cryptography | Bouncy Castle, CMS, X.509, PKIX, and RSA/SHA-256 |
| Identity | Digital Driver's License signature validation, ICP-Brasil chain, CRLs, TSA, and Tess4J/Tesseract |
| Persistence | Spring Data MongoDB and GridFS |
| Infrastructure | Maven, Docker Compose, MongoDB, and SMTP |

### Requirements

Docker users need Docker Engine and Docker Compose. A local setup requires:

- Java 17;
- Maven 3.9 or compatible;
- MongoDB;
- Tesseract OCR with Portuguese language data;
- an SMTP server for email workflows;
- a development PKCS#12 certification authority for document signing and validation.

### Secure configuration

Certificates and passwords must never be committed. Sensitive properties are supplied through environment variables:

```bash
cp .env.example .env
mkdir -p secrets
```

Place the local certification authority at `secrets/certificado.p12`. The `secrets/` directory, PKCS#12 files, and `.env` are excluded from Git and the Docker build context.

The OpenSSL commands in the [Portuguese configuration section](#configuração-segura) create a development-only authority. Use its export password as `CERTIFICATE_PASSWORD`. A locally generated authority is suitable only for development and academic demonstrations.

| Variable | Purpose | Development default |
|---|---|---|
| `CERTIFICATE_PATH` | External PKCS#12 path | `./secrets/certificado.p12` |
| `CERTIFICATE_PASSWORD` | PKCS#12 password | empty |
| `CERTIFICATE_COMMON_NAME` | Local authority name | `Digital Signature Platform` |
| `CERTIFICATE_VALIDITY_TIME` | Derived-certificate validity in minutes | `1440` |
| `MONGODB_HOST` / `MONGODB_PORT` | MongoDB connection | `localhost` / `27017` |
| `MONGODB_DATABASE` | Application database | `digital-signature` |
| `MONGODB_USERNAME` / `MONGODB_PASSWORD` | Database credentials | `root` / `root` |
| `MAIL_HOST` / `MAIL_PORT` | SMTP server | `smtp.example.com` / `587` |
| `MAIL_USERNAME` / `MAIL_PASSWORD` | SMTP credentials | empty |
| `MAIL_FROM` | Message sender | `noreply@example.com` |
| `APP_BASE_URL` | Base URL used in emailed links | `http://localhost:8080` |
| `ICP_BRASIL_CACHE_DIR` | ICP-Brasil certificate-bundle cache | `.cache/icp-brasil` |

Replace every password default outside a local environment and use a secrets manager for any real deployment.

### Running with Docker

After configuring `.env` and `secrets/certificado.p12`:

```bash
docker compose up --build
```

The application will be available at <http://localhost:8080>, with MongoDB exposed at `localhost:27017`. Stop the stack with:

```bash
docker compose down
```

Use `docker compose down -v` only when you also intend to delete the local MongoDB and Maven volumes.

### Running locally

Start MongoDB, install Tesseract with Portuguese language data, and load the environment file:

```bash
set -a
source .env
set +a
mvn spring-boot:run
```

On Debian/Ubuntu-based Linux distributions, the OCR dependencies are provided by `tesseract-ocr`, `tesseract-ocr-por`, `libtesseract-dev`, and `libleptonica-dev`.

### Tests

```bash
mvn test
```

The current tests cover critical invitation rules, including the binding between an invitation and the authenticated email address, expiration, rejection, and optimistic conflicts during concurrent signing attempts.

### Repository structure

```text
src/main/java/.../projeto_assinador/
├── config/       # Security, interceptors, and web configuration
├── controller/   # Authentication, documents, signing, profile, and validation
├── dto/          # Input and output objects
├── model/        # Users, documents, invitations, audit records, and states
├── repository/   # MongoDB repositories
├── scheduler/    # Document expiration and cleanup
├── service/      # Domain, cryptographic, and identity services
└── validation/   # Brazilian CPF validation

src/main/resources/
├── static/       # CSS and images
├── templates/    # Thymeleaf pages and fragments
└── ssl/          # Public intermediate certificate used to access ICP-Brasil
```

### Academic origin and project evolution

The repository originated in an **extension project at the Federal University of Technology – Paraná (UTFPR)**. Eduardo Maciel, Fellipe Altran Fernandes, and Carlos Eduardo Nishi jointly developed the collaborative baseline. The end of this phase is preserved by the [`extension-project-completion`](../../tree/extension-project-completion) tag, dated December 16, 2025.

During the extension project, the team established the Spring Boot application, initial interface, registration and authentication flows, MongoDB integration, two-factor authentication, PDF signing and preview, a positionable visual stamp, and initial document validation.

After the formal end of the extension project, **Eduardo Maciel independently continued the software as the artifact associated with his undergraduate thesis**. Between April and June 2026, this work evolved the initial demonstration into a platform centered on the complete signing lifecycle:

- multi-signer documents and individual invitations;
- original and signed-version storage in GridFS;
- state management, cancellation, rejection, expiration, and scheduled cleanup;
- optimistic concurrency control for simultaneous signing attempts;
- identity verification supported by the Digital Driver's License, PKIX, CRLs, TSA, and OCR;
- one derived X.509 certificate for each signing event;
- incremental signing, preservation of previous signatures, and original-file download;
- redesigned responsive screens and account management;
- Docker Compose, ICP-Brasil certificate caching, and critical-rule tests;
- hardened invitation ownership, validation, and error handling.

This distinction matters: the initial prototype is the work of all three authors, while the document-management architecture and subsequent academic analysis are Eduardo Maciel's individual post-extension evolution for the thesis.

### Authors

| Author | Participation | Contact |
|---|---|---|
| **Eduardo Maciel** | Extension-project baseline; backend, authentication, 2FA, and signing. Responsible for post-extension development and the thesis. | [GitHub](https://github.com/DuMaciel) · `edumaciel1221@gmail.com` |
| **Fellipe Altran Fernandes** | Initial structure, user interface, registration/login flows, visual signing, and validation components. | [GitHub](https://github.com/FellipeAltran) · `altranfellipe@gmail.com` |
| **Carlos Eduardo Nishi** | Signature-service evolution, certificate generation, and cryptographic security adjustments. | [GitHub](https://github.com/IshinSolarc) · `carlosnishi3528@gmail.com` |

### Known limitations

- The document-signing authority is local; resulting signatures are not qualified ICP-Brasil signatures.
- Cryptographic validation of a Digital Driver's License confirms its integrity and certificate chain, but does not biometrically prove that the presenter is the document holder.
- CRL checks tolerate network failures; external unavailability can prevent complete revocation confirmation.
- HTTP access control relies on custom sessions and interceptors; the current Spring Security configuration permits all requests and disables CSRF.
- TOTP secrets are stored without encryption at rest.
- Production deployment would still require HTTPS, external key and secret management, backup policies, monitoring, stronger auditing, and an independent security review.

### Academic citation

This repository is the software artifact associated with Eduardo Maciel's undergraduate thesis. Replace the URL below with the final public repository address:

```bibtex
@software{maciel_digital_signature_platform_2026,
  author  = {Maciel, Eduardo and Fernandes, Fellipe Altran and Nishi, Carlos Eduardo},
  title   = {Digital Signature Platform},
  year    = {2026},
  url     = {https://github.com/OWNER/digital-signature-platform},
  note    = {Software artifact associated with an undergraduate thesis}
}
```

### License

Distributed under the MIT License. See [Licence](Licence).
