# PetFinder 🐾

Um app sem fins lucrativos para cuidar dos bichos de rua e ajudar a encontrar animais perdidos.
Começando por Volta Redonda (RJ).

## Etapas

1. **Fotos + mapa (esta versão).** Qualquer pessoa fotografa os bichos que vê na rua. A foto vai para o mapa
   com local e hora, a pessoa ganha XP, sobe de nível e ganha medalhas. Os cães e gatos de rua ganham um cadastro.
2. **Pet perdido com IA.** O dono cadastra o pet perdido e a IA compara com as fotos da rua para mostrar onde
   ele foi visto por último. As tabelas já existem (`lost_reports`, `sighting_matches`, `sightings.embedding`).
3. **Comedouros com sensor.** Máquinas de ração e água com nível aparecendo no app. Tabela `feeders` já existe.

## O que a Etapa 1 faz

- Entrar só com um apelido (sem e-mail e sem senha, para começar rápido).
- Mapa de Volta Redonda com os avistamentos dos últimos 30 dias (laranja = ok, vermelho = machucado/doente).
- Fotografar um bicho: espécie, como ele está, observação e "é algum destes?" (bichos já cadastrados a até 150 m)
  ou "é um bicho novo".
- XP com anti-spam, tudo calculado no servidor (ninguém consegue se dar XP pelo app):
  - 10 XP por foto, +5 se avisar que o bicho está machucado/doente, +5 se cadastrar um bicho novo;
  - mesmo bicho pela mesma pessoa: XP só a cada 12 h;
  - sem bicho identificado: mesma espécie a até 50 m nas últimas 6 h não dá XP;
  - máximo de 200 XP por dia e 20 s entre fotos.
  - Para mudar esses números, edite a função `xp_rules()` no banco.
- Níveis (nível N exige 50×(N−1)² XP), medalhas e ranking.

## Custo: R$ 0 para começar

| Peça | Serviço | Custo |
|---|---|---|
| Banco, login e fotos | [Supabase](https://supabase.com) plano Free (500 MB de banco, 1 GB de fotos) | Grátis, sem cartão |
| Mapa | MapLibre + [OpenFreeMap](https://openfreemap.org) (OpenStreetMap) | Grátis, sem chave |
| Compilar o APK | GitHub Actions (repositório público) | Grátis |

As fotos são reduzidas para ~200 KB, então 1 GB guarda uns 5 mil avistamentos.
Atenção: no plano Free o Supabase pausa o projeto depois de 7 dias sem nenhum uso; é só entrar no painel e reativar.
Quando crescer, o plano Pro custa US$ 25/mês.

## Como colocar para rodar

### 1. Criar o backend (uns 10 minutos)

1. Crie uma conta em [supabase.com](https://supabase.com) e um projeto novo (região: São Paulo).
2. No painel, abra **SQL Editor**, cole todo o conteúdo de
   [`supabase/migrations/20261204000000_etapa1.sql`](supabase/migrations/20261204000000_etapa1.sql) e clique em **Run**.
3. Em **Authentication > Sign In / Providers**, ligue **Allow anonymous sign-ins**.
4. Em **Project Settings > API**, copie a **Project URL** e a chave **anon public**.

### 2. Gerar o APK

**Pelo GitHub (sem instalar nada):**

1. No GitHub, vá em **Settings > Secrets and variables > Actions** e crie dois secrets:
   `SUPABASE_URL` e `SUPABASE_ANON_KEY` com os valores do passo anterior.
2. Vá em **Actions > Android APK > Run workflow**.
3. Quando terminar, baixe o arquivo `petfinder-debug-apk` no fim da página da execução,
   descompacte e instale o `.apk` no celular (o Android vai pedir para permitir "fontes desconhecidas").

**Pelo Android Studio:**

1. Abra a pasta do projeto no Android Studio.
2. Crie (ou edite) o arquivo `local.properties` na raiz com:
   ```
   SUPABASE_URL=https://xxxx.supabase.co
   SUPABASE_ANON_KEY=eyJ...
   ```
3. Conecte o celular com depuração USB e clique em **Run**.

## Estrutura

```
app/src/main/java/io/github/kayosavio/petfinder/
  data/        Supabase, modelos e chamadas ao banco
  ui/map/      Mapa com os avistamentos
  ui/capture/  Tirar foto e enviar
  ui/profile/  Perfil, nível e medalhas
  ui/ranking/  Ranking por XP
  util/        Localização, compressão de foto, datas
supabase/migrations/  Banco de dados, regras de segurança e de XP
```

Tecnologia: Kotlin, Jetpack Compose, Supabase (Postgres + PostGIS), MapLibre.
