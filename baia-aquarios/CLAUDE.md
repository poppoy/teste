# CLAUDE.md

Este arquivo fornece orientações ao Claude Code (claude.ai/code) ao trabalhar com o código neste repositório.

## Comandos

```bash
# Executar a aplicação (inicia em http://localhost:8080)
mvn spring-boot:run

# Gerar o JAR executável
mvn clean package

# Rodar os testes
mvn test

# Executar o JAR gerado
java -jar target/baia-aquarios-1.0.0.jar
```

## Arquitetura

Aplicação MVC com Spring Boot 3.2.4 (Java 17) e renderização server-side via Thymeleaf. Não há REST API para consumidores externos — toda a UI é renderizada no servidor.

**Estrutura de camadas:**
- `controller/` — Tratamento de requisições HTTP (DashboardController, ProductController)
- `service/` — Lógica de negócio: busca de preços, importação de Excel, rastreamento de progresso
- `model/` — Entidades JPA (Product, Category, CompetitorPrice) + DTO ProductView
- `repository/` — Interfaces Spring Data JPA
- `scheduler/` — Job cron (`PriceUpdateScheduler`) dispara atualização diária de preços às 06:00
- `config/` — Spring Security (login por formulário, usuários em memória, CSRF exceto `/api/**`)
- `resources/templates/` — HTMLs Thymeleaf (dashboard, products, login, fragments/layout)

**Banco de dados:** H2 em arquivo em `./data/baiaaquarios`. DDL auto-update ativado — o Hibernate gerencia o schema. Console H2 disponível em `/h2-console`.

## Decisões de Design

**ProductView DTO** — O Thymeleaf não consegue iterar streams nem chamar lambdas nos templates. O `ProductView` encapsula um `Product` e pré-calcula os preços dos concorrentes por chave de enum, permitindo lookups diretos no template.

**Progresso em tempo real da atualização de preços** — As atualizações rodam em thread de background. O frontend faz polling em `GET /api/update-status` a cada 1,5s. O `UpdateTrackerService` usa `ConcurrentHashMap` + `AtomicInteger` para manter o estado de progresso de forma thread-safe.

**Lógica de status de preço** — Calculado como propriedade `@Transient` na entidade `Product`:
- `COMPETITIVO`: nosso preço ≤ menor preço dos concorrentes
- `IGUAL`: igual ao menor preço dos concorrentes
- `ATENCAO`: até 5% acima do menor concorrente
- `ALTO`: mais de 5% acima do menor concorrente
- `SEM_PRECO`: sem preço cadastrado
- `SEM_REFERENCIA`: nenhum preço de concorrente encontrado

**Fontes de preços dos concorrentes:**
- Mercado Livre — API REST pública (`MercadoLivreService`), com fallback removendo unidades (ml/g/kg) do nome do produto
- Petz, Cobasi, Amazon — scraping HTML via Jsoup com seletores CSS + fallback regex para padrões `R$` (`WebScraperService`)

**Formato de importação Excel** — Dois grupos de colunas (B-D e F-H). Detecção de categoria: linhas com texto mas sem valor numérico são tratadas como cabeçalhos de categoria. Os produtos são agrupados sob a última categoria detectada.

## Segurança

Usuários em memória: `admin/baiaaquarios@2024` (ADMIN) e `gerente/gerente@2024` (USER). CSRF desabilitado apenas para `/api/**`. Máximo de 1 sessão simultânea por usuário, timeout de 30 minutos.

## Configuração

Propriedades principais em `src/main/resources/application.properties`:
- `app.scraper.timeout-ms` — Timeout HTTP para scraping (padrão 8000ms)
- `app.scraper.schedule-cron` — Cron para atualização automática diária (padrão `0 0 6 * * *`)
- `app.excel.default-path` — Caminho padrão do arquivo Excel para importação
