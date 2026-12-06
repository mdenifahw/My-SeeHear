-- ============================================================================
-- My SeeHear — Supabase Database Schema (OSIS & MPK SMA Negeri 15)
-- Jalankan seluruh script ini sekali saja di Supabase Dashboard -> SQL Editor
-- ============================================================================

-- 1. Tabel Akun Pengguna (Pimpinan, Wakil Rapat & Peserta)
create table if not exists public.app_users (
  id text primary key,
  username text unique not null,
  password text not null,
  name text not null,
  kelas text not null default '',
  jabatan text not null default 'Peserta Rapat',
  role text not null default 'PARTICIPANT',         -- LEADER | PARTICIPANT
  leader_position text,                              -- KETUA_UMUM | KETUA_1 | SEKRETARIS | null
  category text not null default 'SEKBID',           -- PIMPINAN | SEKBID | OSIS_FRAKSI | EKSKUL | MPK
  unit text not null default 'Sekbid 1',
  room_access boolean not null default true,
  created_at timestamptz not null default now()
);

-- 2. Tabel State Ruang Rapat Real-Time (Sesi, Dokumen PDF/Word, Komentar Sorotan, Izin, Kehadiran)
create table if not exists public.room_state_store (
  id text primary key default 'main',
  state_json jsonb not null,
  revision bigint not null default 0,
  updated_at timestamptz not null default now()
);

-- 3. Seed 1 Akun Admin Awal (Pimpinan Rapat / Ketua Umum)
-- Username: ketum | Password: 1234 (dapat diubah kapan saja)
insert into public.app_users (id, username, password, name, kelas, jabatan, role, leader_position, category, unit, room_access)
values ('u_admin_ketum', 'ketum', '1234', 'Ketua Umum OSIS', 'XI', 'Ketua Umum', 'LEADER', 'KETUA_UMUM', 'PIMPINAN', 'Pengurus Inti OSIS', true)
on conflict (username) do nothing;

-- 4. Aktifkan Row Level Security & kebijakan akses aplikasi My SeeHear
alter table public.app_users enable row level security;
alter table public.room_state_store enable row level security;

drop policy if exists "myseehear_users_all" on public.app_users;
create policy "myseehear_users_all" on public.app_users
  for all to anon, authenticated using (true) with check (true);

drop policy if exists "myseehear_room_all" on public.room_state_store;
create policy "myseehear_room_all" on public.room_state_store
  for all to anon, authenticated using (true) with check (true);

-- 5. Aktifkan Supabase Realtime agar perubahan ruang rapat & akun langsung terkirim ke seluruh HP
do $$
begin
  alter publication supabase_realtime add table public.room_state_store;
exception when duplicate_object then null;
end $$;

do $$
begin
  alter publication supabase_realtime add table public.app_users;
exception when duplicate_object then null;
end $$;
