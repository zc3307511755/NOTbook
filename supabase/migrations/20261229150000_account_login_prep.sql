-- Superbook 1.38.0: optional account login and empty per-user sync prep.
-- Notes stay on device. These tables hold profile and later sync metadata only.

create schema if not exists private;
revoke all on schema private from public, anon, authenticated;
grant usage on schema private to postgres, service_role;

create table if not exists public.profiles (
  id uuid primary key references auth.users (id) on delete cascade,
  email text,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table if not exists public.sync_metadata (
  user_id uuid primary key references auth.users (id) on delete cascade,
  last_synced_at timestamptz,
  schema_version integer not null default 1,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

comment on table public.profiles is 'One profile row per Superbook auth user. Notes are not stored here.';
comment on table public.sync_metadata is 'Private per-user cloud sync metadata. Empty until a later sync version.';

revoke all on table public.profiles from public, anon, authenticated;
revoke all on table public.sync_metadata from public, anon, authenticated;
grant select, update on table public.profiles to authenticated;
grant select, insert, update on table public.sync_metadata to authenticated;
grant select, insert, update, delete on table public.profiles to service_role;
grant select, insert, update, delete on table public.sync_metadata to service_role;

alter table public.profiles enable row level security;
alter table public.sync_metadata enable row level security;
alter table public.profiles force row level security;
alter table public.sync_metadata force row level security;

drop policy if exists profiles_select_own on public.profiles;
create policy profiles_select_own
  on public.profiles
  for select
  to authenticated
  using ((select auth.uid()) = id);

drop policy if exists profiles_update_own on public.profiles;
create policy profiles_update_own
  on public.profiles
  for update
  to authenticated
  using ((select auth.uid()) = id)
  with check ((select auth.uid()) = id);

drop policy if exists sync_metadata_select_own on public.sync_metadata;
create policy sync_metadata_select_own
  on public.sync_metadata
  for select
  to authenticated
  using ((select auth.uid()) = user_id);

drop policy if exists sync_metadata_insert_own on public.sync_metadata;
create policy sync_metadata_insert_own
  on public.sync_metadata
  for insert
  to authenticated
  with check ((select auth.uid()) = user_id);

drop policy if exists sync_metadata_update_own on public.sync_metadata;
create policy sync_metadata_update_own
  on public.sync_metadata
  for update
  to authenticated
  using ((select auth.uid()) = user_id)
  with check ((select auth.uid()) = user_id);

create or replace function private.set_updated_at()
returns trigger
language plpgsql
security invoker
set search_path = ''
as $$
begin
  new.updated_at := now();
  return new;
end;
$$;

drop trigger if exists profiles_set_updated_at on public.profiles;
create trigger profiles_set_updated_at
  before update on public.profiles
  for each row execute function private.set_updated_at();

drop trigger if exists sync_metadata_set_updated_at on public.sync_metadata;
create trigger sync_metadata_set_updated_at
  before update on public.sync_metadata
  for each row execute function private.set_updated_at();

-- Confirm email on signup so first login works without custom SMTP.
-- Hosted Auth currently requires confirmation (mailer_autoconfirm = false).
create or replace function private.confirm_email_on_signup()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  if new.email is not null and new.email_confirmed_at is null then
    new.email_confirmed_at := now();
  end if;
  return new;
end;
$$;

create or replace function private.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  insert into public.profiles (id, email)
  values (new.id, new.email)
  on conflict (id) do update
    set email = excluded.email,
        updated_at = now();

  insert into public.sync_metadata (user_id)
  values (new.id)
  on conflict (user_id) do nothing;

  return new;
end;
$$;

revoke all on function private.set_updated_at() from public, anon, authenticated;
revoke all on function private.confirm_email_on_signup() from public, anon, authenticated;
revoke all on function private.handle_new_user() from public, anon, authenticated;
grant execute on function private.set_updated_at() to postgres, service_role;
grant execute on function private.confirm_email_on_signup() to postgres, service_role;
grant execute on function private.handle_new_user() to postgres, service_role;

drop trigger if exists superbook_confirm_email_on_signup on auth.users;
create trigger superbook_confirm_email_on_signup
  before insert on auth.users
  for each row execute function private.confirm_email_on_signup();

drop trigger if exists superbook_on_auth_user_created on auth.users;
create trigger superbook_on_auth_user_created
  after insert on auth.users
  for each row execute function private.handle_new_user();
