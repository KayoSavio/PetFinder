-- PetFinder — Etapa 1: fotos de bichos de rua, mapa, XP, medalhas e perfil.
-- Já deixa tabelas prontas (e trancadas) para a Etapa 2 (pet perdido + IA) e Etapa 3 (comedouros).
-- Rodar no Supabase: SQL Editor > colar este arquivo > Run. (Ou `supabase db push` com a CLI.)

create extension if not exists postgis with schema extensions;
create extension if not exists vector with schema extensions;

-- ---------------------------------------------------------------------------
-- Tipos
-- ---------------------------------------------------------------------------
create type public.species as enum ('cao', 'gato', 'outro');
create type public.animal_condition as enum ('bem', 'magro', 'machucado', 'doente');
create type public.animal_status as enum ('rua', 'perdido', 'encontrado', 'em_casa', 'falecido');

-- ---------------------------------------------------------------------------
-- Perfis (1 por usuário do Auth)
-- ---------------------------------------------------------------------------
create table public.profiles (
  id uuid primary key references auth.users (id) on delete cascade,
  nickname text not null check (char_length(nickname) between 2 and 30),
  avatar_url text,
  xp integer not null default 0,
  sightings_count integer not null default 0,
  created_at timestamptz not null default now()
);

-- Nível: nível N exige 50*(N-1)^2 XP  (2 = 50, 3 = 200, 4 = 450, 5 = 800 ...). Igual ao app (Levels.kt).
create or replace function public.level_for_xp(p_xp integer)
returns integer language sql immutable as $$
  select floor(sqrt(greatest(p_xp, 0) / 50.0))::int + 1
$$;

create or replace function public.handle_new_user()
returns trigger language plpgsql security definer set search_path = public as $$
begin
  insert into public.profiles (id, nickname)
  values (
    new.id,
    coalesce(nullif(trim(new.raw_user_meta_data ->> 'nickname'), ''),
             'Anjo ' || substr(replace(new.id::text, '-', ''), 1, 5))
  );
  return new;
end $$;

create trigger on_auth_user_created
  after insert on auth.users
  for each row execute function public.handle_new_user();

-- ---------------------------------------------------------------------------
-- Animais (cadastro de bichos de rua; na Etapa 2 também pets com dono)
-- ---------------------------------------------------------------------------
create table public.animals (
  id uuid primary key default gen_random_uuid(),
  species public.species not null,
  status public.animal_status not null default 'rua',
  name text check (char_length(name) <= 40),
  description text check (char_length(description) <= 500),
  owner_id uuid references public.profiles (id) on delete set null, -- Etapa 2: pet com dono
  cover_photo_path text,
  last_seen_at timestamptz,
  last_seen_location extensions.geography(Point, 4326),
  sightings_count integer not null default 0,
  created_by uuid references public.profiles (id) on delete set null,
  created_at timestamptz not null default now()
);
create index animals_last_seen_location_idx on public.animals using gist (last_seen_location);

-- ---------------------------------------------------------------------------
-- Avistamentos (cada foto tirada na rua)
-- ---------------------------------------------------------------------------
create table public.sightings (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles (id) on delete cascade,
  animal_id uuid references public.animals (id) on delete set null,
  species public.species not null,
  condition public.animal_condition not null default 'bem',
  note text check (char_length(note) <= 280),
  photo_path text not null,
  location extensions.geography(Point, 4326) not null,
  accuracy_m real,
  taken_at timestamptz not null default now(),
  xp_awarded integer not null default 0,
  embedding extensions.vector(512), -- Etapa 2: vetor da IA para comparar fotos
  hidden boolean not null default false, -- moderação
  created_at timestamptz not null default now()
);
create index sightings_location_idx on public.sightings using gist (location);
create index sightings_user_created_idx on public.sightings (user_id, created_at desc);
create index sightings_animal_created_idx on public.sightings (animal_id, created_at desc);
create index sightings_created_idx on public.sightings (created_at desc);

-- ---------------------------------------------------------------------------
-- Medalhas
-- ---------------------------------------------------------------------------
create table public.medals (
  code text primary key,
  name text not null,
  description text not null,
  icon text not null, -- emoji
  sort_order integer not null default 0
);

create table public.user_medals (
  user_id uuid not null references public.profiles (id) on delete cascade,
  medal_code text not null references public.medals (code) on delete cascade,
  awarded_at timestamptz not null default now(),
  primary key (user_id, medal_code)
);

insert into public.medals (code, name, description, icon, sort_order) values
  ('primeira_foto',  'Primeiro clique',   'Fotografou o primeiro bicho na rua.',                          '📸', 10),
  ('dez_fotos',      'Olheiro',           '10 bichos fotografados.',                                       '👀', 20),
  ('cinquenta_fotos','Patrulha',          '50 bichos fotografados.',                                       '🚶', 30),
  ('cem_fotos',      'Guardião do bairro','100 bichos fotografados.',                                      '🛡️', 40),
  ('descobridor',    'Descobridor',       'Cadastrou um bicho de rua novo.',                               '🔎', 50),
  ('olho_de_anjo',   'Olho de anjo',      'Avisou sobre um bicho machucado ou doente.',                    '❤️‍🩹', 60),
  ('heroi',          'Herói',             'Uma foto sua ajudou um dono a achar o pet perdido. (Etapa 2)', '🦸', 70)
on conflict (code) do nothing;

-- ---------------------------------------------------------------------------
-- Etapa 2 (preparado, ainda sem uso): pet perdido + sugestões da IA
-- ---------------------------------------------------------------------------
create table public.lost_reports (
  id uuid primary key default gen_random_uuid(),
  animal_id uuid not null references public.animals (id) on delete cascade,
  owner_id uuid not null references public.profiles (id) on delete cascade,
  photo_paths text[] not null default '{}',
  last_seen_location extensions.geography(Point, 4326) not null,
  last_seen_at timestamptz not null,
  search_radius_m integer not null default 2000,
  status text not null default 'aberto' check (status in ('aberto', 'encontrado', 'cancelado')),
  contact_note text,
  created_at timestamptz not null default now()
);

create table public.sighting_matches (
  id uuid primary key default gen_random_uuid(),
  lost_report_id uuid not null references public.lost_reports (id) on delete cascade,
  sighting_id uuid not null references public.sightings (id) on delete cascade,
  score real not null,
  status text not null default 'sugerido' check (status in ('sugerido', 'confirmado', 'descartado')),
  created_at timestamptz not null default now(),
  unique (lost_report_id, sighting_id)
);

-- ---------------------------------------------------------------------------
-- Etapa 3 (preparado, ainda sem uso): comedouros com sensor
-- ---------------------------------------------------------------------------
create table public.feeders (
  id uuid primary key default gen_random_uuid(),
  name text not null,
  host_name text,
  location extensions.geography(Point, 4326) not null,
  food_level smallint check (food_level between 0 and 100),
  water_level smallint check (water_level between 0 and 100),
  last_reading_at timestamptz,
  active boolean not null default true,
  created_at timestamptz not null default now()
);

-- ---------------------------------------------------------------------------
-- Segurança (RLS). Regra geral: o app LÊ direto das tabelas, mas só ESCREVE
-- por funções do banco (assim ninguém consegue se dar XP na mão).
-- ---------------------------------------------------------------------------
alter table public.profiles enable row level security;
alter table public.animals enable row level security;
alter table public.sightings enable row level security;
alter table public.medals enable row level security;
alter table public.user_medals enable row level security;
alter table public.lost_reports enable row level security;
alter table public.sighting_matches enable row level security;
alter table public.feeders enable row level security;

create policy "perfis visíveis para usuários" on public.profiles
  for select to authenticated using (true);
create policy "usuário edita o próprio perfil" on public.profiles
  for update to authenticated using (id = auth.uid()) with check (id = auth.uid());
-- Só apelido e avatar podem ser alterados pelo app (XP não!).
revoke insert, update, delete on public.profiles from anon, authenticated;
grant update (nickname, avatar_url) on public.profiles to authenticated;

create policy "animais visíveis" on public.animals
  for select to authenticated using (true);
revoke insert, update, delete on public.animals from anon, authenticated;

create policy "avistamentos visíveis" on public.sightings
  for select to authenticated using (not hidden);
revoke insert, update, delete on public.sightings from anon, authenticated;

create policy "medalhas visíveis" on public.medals for select to authenticated using (true);
create policy "medalhas de usuários visíveis" on public.user_medals for select to authenticated using (true);
revoke insert, update, delete on public.medals, public.user_medals from anon, authenticated;

create policy "comedouros visíveis" on public.feeders for select to authenticated using (true);
-- lost_reports e sighting_matches: sem políticas = trancadas até a Etapa 2.

-- ---------------------------------------------------------------------------
-- Storage: fotos (bucket público para leitura; cada um só envia na própria pasta)
-- ---------------------------------------------------------------------------
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('sightings', 'sightings', true, 2097152, array['image/jpeg'])
on conflict (id) do nothing;

create policy "envia foto na própria pasta" on storage.objects
  for insert to authenticated
  with check (bucket_id = 'sightings' and (storage.foldername(name))[1] = auth.uid()::text);

-- ---------------------------------------------------------------------------
-- Regras de XP (ajuste aqui sem mexer no app)
-- ---------------------------------------------------------------------------
create or replace function public.xp_rules()
returns table (
  base_xp integer, alert_bonus integer, new_animal_bonus integer, daily_cap integer,
  same_animal_cooldown interval, same_spot_cooldown interval, same_spot_radius_m integer,
  min_seconds_between integer
) language sql immutable as $$
  select 10, 5, 5, 200, interval '12 hours', interval '6 hours', 50, 20
$$;

-- ---------------------------------------------------------------------------
-- create_sighting: registra a foto, calcula XP com anti-spam e dá medalhas.
-- Anti-spam:
--   * mesmo bicho (animal_id) pelo mesmo usuário: XP só a cada 12 h;
--   * sem bicho identificado: mesma espécie a até 50 m nas últimas 6 h = sem XP;
--   * limite de 200 XP por dia e intervalo mínimo de 20 s entre fotos.
-- ---------------------------------------------------------------------------
create or replace function public.create_sighting(
  p_lat double precision,
  p_lng double precision,
  p_species public.species,
  p_photo_path text,
  p_condition public.animal_condition default 'bem',
  p_animal_id uuid default null,
  p_new_animal boolean default false,
  p_note text default null,
  p_accuracy_m real default null
)
returns table (
  sighting_id uuid,
  animal_id uuid,
  xp_awarded integer,
  total_xp integer,
  level integer,
  cooldown_until timestamptz,
  new_medals text[]
)
language plpgsql security definer set search_path = public, extensions as $$
#variable_conflict use_column
declare
  r record;
  v_uid uuid := auth.uid();
  v_point geography;
  v_animal uuid := p_animal_id;
  v_last timestamptz;
  v_cooldown interval;
  v_cooldown_until timestamptz;
  v_xp integer := 0;
  v_today_xp integer;
  v_sighting uuid;
  v_total integer;
  v_count integer;
  v_medals text[];
begin
  select * into r from public.xp_rules();

  if v_uid is null then
    raise exception 'Não autenticado';
  end if;
  if p_lat not between -90 and 90 or p_lng not between -180 and 180 then
    raise exception 'Localização inválida';
  end if;
  if p_photo_path is null or p_photo_path not like v_uid::text || '/%' then
    raise exception 'Caminho da foto inválido';
  end if;
  if not exists (select 1 from storage.objects o where o.bucket_id = 'sightings' and o.name = p_photo_path) then
    raise exception 'Foto não encontrada';
  end if;
  if exists (
    select 1 from public.sightings s
    where s.user_id = v_uid and s.created_at > now() - make_interval(secs => r.min_seconds_between)
  ) then
    raise exception 'Calma! Espere alguns segundos antes da próxima foto.';
  end if;

  v_point := ST_SetSRID(ST_MakePoint(p_lng, p_lat), 4326)::geography;

  -- Última foto "equivalente" deste usuário (para o timer anti-spam)
  if v_animal is not null then
    if not exists (select 1 from public.animals a where a.id = v_animal) then
      raise exception 'Bicho não encontrado';
    end if;
    v_cooldown := r.same_animal_cooldown;
    select max(s.created_at) into v_last
      from public.sightings s
     where s.user_id = v_uid and s.animal_id = v_animal and s.created_at > now() - v_cooldown;
  else
    v_cooldown := r.same_spot_cooldown;
    select max(s.created_at) into v_last
      from public.sightings s
     where s.user_id = v_uid and s.species = p_species
       and s.created_at > now() - v_cooldown
       and ST_DWithin(s.location, v_point, r.same_spot_radius_m);
  end if;

  if v_last is null then
    v_xp := r.base_xp
          + case when p_condition in ('machucado', 'doente') then r.alert_bonus else 0 end
          + case when p_new_animal and v_animal is null then r.new_animal_bonus else 0 end;
    select coalesce(sum(s.xp_awarded), 0) into v_today_xp
      from public.sightings s
     where s.user_id = v_uid and s.created_at >= date_trunc('day', now() at time zone 'America/Sao_Paulo') at time zone 'America/Sao_Paulo';
    v_xp := greatest(0, least(v_xp, r.daily_cap - v_today_xp));
  else
    v_cooldown_until := v_last + v_cooldown;
  end if;

  -- Bicho novo no cadastro de rua
  if p_new_animal and v_animal is null and p_species <> 'outro' then
    insert into public.animals (species, cover_photo_path, created_by, last_seen_at, last_seen_location)
    values (p_species, p_photo_path, v_uid, now(), v_point)
    returning id into v_animal;
  end if;

  insert into public.sightings (user_id, animal_id, species, condition, note, photo_path, location, accuracy_m, xp_awarded)
  values (v_uid, v_animal, p_species, p_condition, nullif(trim(p_note), ''), p_photo_path, v_point, p_accuracy_m, v_xp)
  returning id into v_sighting;

  if v_animal is not null then
    update public.animals a
       set last_seen_at = now(),
           last_seen_location = v_point,
           sightings_count = a.sightings_count + 1,
           cover_photo_path = coalesce(a.cover_photo_path, p_photo_path)
     where a.id = v_animal;
  end if;

  update public.profiles p
     set xp = p.xp + v_xp, sightings_count = p.sightings_count + 1
   where p.id = v_uid
  returning p.xp, p.sightings_count into v_total, v_count;

  -- Medalhas
  with earned(code) as (
    select 'primeira_foto' where v_count >= 1
    union all select 'dez_fotos' where v_count >= 10
    union all select 'cinquenta_fotos' where v_count >= 50
    union all select 'cem_fotos' where v_count >= 100
    union all select 'descobridor' where p_new_animal and p_animal_id is null and v_animal is not null
    union all select 'olho_de_anjo' where p_condition in ('machucado', 'doente')
  ), ins as (
    insert into public.user_medals (user_id, medal_code)
    select v_uid, e.code from earned e
    on conflict do nothing
    returning medal_code
  )
  select coalesce(array_agg(ins.medal_code), '{}') into v_medals from ins;

  return query select v_sighting, v_animal, v_xp, v_total, public.level_for_xp(v_total), v_cooldown_until, v_medals;
end $$;

revoke execute on function public.create_sighting from public, anon;
grant execute on function public.create_sighting to authenticated;

-- ---------------------------------------------------------------------------
-- Leituras para o app
-- ---------------------------------------------------------------------------

-- Avistamentos dentro da área visível do mapa
create or replace function public.sightings_in_area(
  p_min_lat double precision, p_min_lng double precision,
  p_max_lat double precision, p_max_lng double precision,
  p_days integer default 30, p_limit integer default 500
)
returns table (
  id uuid, species public.species, condition public.animal_condition,
  lat double precision, lng double precision, photo_path text, taken_at timestamptz,
  animal_id uuid, nickname text
)
language sql stable set search_path = public, extensions as $$
  select s.id, s.species, s.condition,
         ST_Y(s.location::geometry), ST_X(s.location::geometry),
         s.photo_path, s.taken_at, s.animal_id, p.nickname
    from public.sightings s
    join public.profiles p on p.id = s.user_id
   where s.location && ST_MakeEnvelope(p_min_lng, p_min_lat, p_max_lng, p_max_lat, 4326)::geography
     and s.created_at > now() - make_interval(days => least(greatest(p_days, 1), 365))
     and not s.hidden
   order by s.created_at desc
   limit least(greatest(p_limit, 1), 1000)
$$;

-- Bichos de rua já cadastrados perto de um ponto ("é algum destes?")
create or replace function public.nearby_animals(
  p_lat double precision, p_lng double precision, p_radius_m integer default 150
)
returns table (
  id uuid, species public.species, name text, cover_photo_path text,
  last_seen_at timestamptz, sightings_count integer, distance_m double precision
)
language sql stable set search_path = public, extensions as $$
  select a.id, a.species, a.name, a.cover_photo_path, a.last_seen_at, a.sightings_count,
         ST_Distance(a.last_seen_location, ST_SetSRID(ST_MakePoint(p_lng, p_lat), 4326)::geography)
    from public.animals a
   where a.status = 'rua'
     and a.last_seen_at > now() - interval '60 days'
     and ST_DWithin(a.last_seen_location, ST_SetSRID(ST_MakePoint(p_lng, p_lat), 4326)::geography,
                    least(greatest(p_radius_m, 10), 1000))
   order by 7
   limit 12
$$;

-- Todas as medalhas, com a data em que o usuário ganhou (null = ainda bloqueada)
create or replace function public.medals_for(p_user uuid)
returns table (code text, name text, description text, icon text, awarded_at timestamptz)
language sql stable set search_path = public as $$
  select m.code, m.name, m.description, m.icon, um.awarded_at
    from public.medals m
    left join public.user_medals um on um.medal_code = m.code and um.user_id = p_user
   order by m.sort_order
$$;

-- Ranking por XP
create or replace function public.leaderboard(p_limit integer default 50)
returns table (id uuid, nickname text, xp integer, level integer, sightings_count integer)
language sql stable set search_path = public as $$
  select p.id, p.nickname, p.xp, public.level_for_xp(p.xp), p.sightings_count
    from public.profiles p
   order by p.xp desc, p.created_at
   limit least(greatest(p_limit, 1), 100)
$$;

revoke execute on function public.sightings_in_area, public.nearby_animals, public.medals_for, public.leaderboard from public, anon;
grant execute on function public.sightings_in_area, public.nearby_animals, public.medals_for, public.leaderboard to authenticated;
