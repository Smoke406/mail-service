alter table if exists mail_messages add column if not exists size_bytes bigint;
update mail_messages set size_bytes = 0 where size_bytes is null;
alter table if exists mail_messages alter column size_bytes set default 0;
alter table if exists mail_messages alter column size_bytes set not null;

alter table if exists mail_messages add column if not exists priority varchar(16);
update mail_messages set priority = 'NORMAL' where priority is null or trim(priority) = '';
alter table if exists mail_messages alter column priority set default 'NORMAL';
alter table if exists mail_messages alter column priority set not null;

alter table if exists mail_messages add column if not exists delivery_receipt_requested boolean;
update mail_messages set delivery_receipt_requested = false where delivery_receipt_requested is null;
alter table if exists mail_messages alter column delivery_receipt_requested set default false;
alter table if exists mail_messages alter column delivery_receipt_requested set not null;

alter table if exists mail_messages add column if not exists read_receipt_requested boolean;
update mail_messages set read_receipt_requested = false where read_receipt_requested is null;
alter table if exists mail_messages alter column read_receipt_requested set default false;
alter table if exists mail_messages alter column read_receipt_requested set not null;

alter table if exists mail_messages add column if not exists reply_required boolean;
update mail_messages set reply_required = false where reply_required is null;
alter table if exists mail_messages alter column reply_required set default false;
alter table if exists mail_messages alter column reply_required set not null;

alter table if exists mail_messages add column if not exists pgp_signed boolean;
update mail_messages set pgp_signed = false where pgp_signed is null;
alter table if exists mail_messages alter column pgp_signed set default false;
alter table if exists mail_messages alter column pgp_signed set not null;

alter table if exists mail_messages add column if not exists pgp_encrypted boolean;
update mail_messages set pgp_encrypted = false where pgp_encrypted is null;
alter table if exists mail_messages alter column pgp_encrypted set default false;
alter table if exists mail_messages alter column pgp_encrypted set not null;

alter table if exists mail_messages add column if not exists body_compressed boolean;
update mail_messages set body_compressed = false where body_compressed is null;
alter table if exists mail_messages alter column body_compressed set default false;
alter table if exists mail_messages alter column body_compressed set not null;

alter table if exists mail_messages add column if not exists retention_archived boolean;
update mail_messages set retention_archived = false where retention_archived is null;
alter table if exists mail_messages alter column retention_archived set default false;
alter table if exists mail_messages alter column retention_archived set not null;

alter table if exists mail_messages add column if not exists retention_archived_at timestamptz;

alter table if exists mail_messages add column if not exists cc text;
alter table if exists mail_messages add column if not exists bcc text;

create table if not exists scheduled_mail (
  id bigserial primary key,
  actor varchar(255) not null,
  sender varchar(255) not null,
  recipient text not null,
  cc text,
  bcc text,
  subject varchar(255) not null,
  body text not null,
  send_at timestamptz not null,
  repeat_minutes integer,
  remaining_repeats integer not null default 0,
  status varchar(32) not null default 'PENDING'
);

create table if not exists mail_status_notifications (
  id bigserial primary key,
  mail_id bigint not null,
  sender varchar(255) not null,
  recipient varchar(255) not null,
  status varchar(64) not null,
  happened_at timestamptz not null,
  created_at timestamptz not null
);

create table if not exists mailbox_robot_settings (
  id bigserial primary key,
  mailbox varchar(255) not null unique,
  spam_filter_enabled boolean not null default true,
  auto_reply_enabled boolean not null default false,
  auto_reply_text text not null default 'Получено автоматически. Ваше письмо принято.',
  folder_rules_enabled boolean not null default false,
  folder_rules_json text not null default '[]',
  priority_rules_enabled boolean not null default false,
  priority_rules_json text not null default '[]'
);

alter table if exists mailbox_robot_settings add column if not exists folder_rules_enabled boolean;
update mailbox_robot_settings set folder_rules_enabled = false where folder_rules_enabled is null;
alter table if exists mailbox_robot_settings alter column folder_rules_enabled set default false;
alter table if exists mailbox_robot_settings alter column folder_rules_enabled set not null;

alter table if exists mailbox_robot_settings add column if not exists folder_rules_json text;
update mailbox_robot_settings set folder_rules_json = '[]' where folder_rules_json is null or trim(folder_rules_json) = '';
alter table if exists mailbox_robot_settings alter column folder_rules_json set default '[]';
alter table if exists mailbox_robot_settings alter column folder_rules_json set not null;

alter table if exists mailbox_robot_settings add column if not exists priority_rules_enabled boolean;
update mailbox_robot_settings set priority_rules_enabled = false where priority_rules_enabled is null;
alter table if exists mailbox_robot_settings alter column priority_rules_enabled set default false;
alter table if exists mailbox_robot_settings alter column priority_rules_enabled set not null;

alter table if exists mailbox_robot_settings add column if not exists priority_rules_json text;
update mailbox_robot_settings set priority_rules_json = '[]' where priority_rules_json is null or trim(priority_rules_json) = '';
alter table if exists mailbox_robot_settings alter column priority_rules_json set default '[]';
alter table if exists mailbox_robot_settings alter column priority_rules_json set not null;

create table if not exists mailbox_ui_state (
  id bigserial primary key,
  actor varchar(255) not null,
  mailbox varchar(255) not null,
  custom_folders_json text not null default '[]',
  message_meta_json text not null default '{}'
);

alter table if exists mailbox_ui_state add column if not exists actor varchar(255);
alter table if exists mailbox_ui_state add column if not exists mailbox varchar(255);
update mailbox_ui_state
set actor = coalesce(nullif(actor, ''), nullif(mailbox, ''), 'unknown@mail.local')
where actor is null or trim(actor) = '';
update mailbox_ui_state
set mailbox = coalesce(nullif(mailbox, ''), nullif(actor, ''), 'unknown@mail.local')
where mailbox is null or trim(mailbox) = '';
alter table if exists mailbox_ui_state alter column actor set not null;
alter table if exists mailbox_ui_state alter column mailbox set not null;

alter table if exists mailbox_ui_state add column if not exists custom_folders_json text;
update mailbox_ui_state set custom_folders_json = '[]' where custom_folders_json is null or trim(custom_folders_json) = '';
alter table if exists mailbox_ui_state alter column custom_folders_json set default '[]';
alter table if exists mailbox_ui_state alter column custom_folders_json set not null;

alter table if exists mailbox_ui_state add column if not exists message_meta_json text;
update mailbox_ui_state set message_meta_json = '{}' where message_meta_json is null or trim(message_meta_json) = '';
alter table if exists mailbox_ui_state alter column message_meta_json set default '{}';
alter table if exists mailbox_ui_state alter column message_meta_json set not null;

create unique index if not exists uq_mailbox_ui_state_actor_mailbox on mailbox_ui_state(actor, mailbox);

create table if not exists mail_transport_hops (
  id bigserial primary key,
  mail_id bigint not null,
  sender varchar(255) not null,
  recipient varchar(255) not null,
  hop_index integer not null,
  total_hops integer not null,
  node_name varchar(255) not null,
  status varchar(32) not null,
  attempts integer not null default 0,
  max_attempts integer not null default 3,
  next_attempt_at timestamptz not null,
  last_error text,
  created_at timestamptz not null,
  started_at timestamptz,
  completed_at timestamptz
);
create index if not exists idx_mail_transport_hops_due on mail_transport_hops(status, next_attempt_at);
create unique index if not exists uq_mail_transport_hops_mail_hop on mail_transport_hops(mail_id, hop_index);

alter table if exists mailbox_access add column if not exists can_admin boolean;
update mailbox_access set can_admin = false where can_admin is null;
alter table if exists mailbox_access alter column can_admin set default false;
alter table if exists mailbox_access alter column can_admin set not null;

alter table if exists mailbox_access add column if not exists access_role varchar(32);
update mailbox_access
set access_role = case
  when coalesce(can_admin, false) then 'MANAGER'
  when coalesce(can_send, false) then 'SENDER'
  when coalesce(can_read, false) then 'VIEWER'
  else 'CUSTOM'
end
where access_role is null or trim(access_role) = '';
alter table if exists mailbox_access alter column access_role set default 'CUSTOM';
alter table if exists mailbox_access alter column access_role set not null;

alter table if exists mailbox_access add column if not exists retention_archive_after_days integer;
alter table if exists mailbox_access add column if not exists retention_purge_after_days integer;
alter table if exists mailbox_access add column if not exists retention_last_run_at timestamptz;
alter table if exists mailbox_access add column if not exists retention_last_archived_count bigint;
alter table if exists mailbox_access add column if not exists retention_last_purged_count bigint;

alter table if exists mailbox_groups add column if not exists can_admin boolean;
update mailbox_groups set can_admin = false where can_admin is null;
alter table if exists mailbox_groups alter column can_admin set default false;
alter table if exists mailbox_groups alter column can_admin set not null;

alter table if exists mailbox_groups add column if not exists access_role varchar(32);
update mailbox_groups
set access_role = case
  when coalesce(can_admin, false) then 'MANAGER'
  when coalesce(can_send, false) then 'SENDER'
  when coalesce(can_read, false) then 'VIEWER'
  else 'CUSTOM'
end
where access_role is null or trim(access_role) = '';
alter table if exists mailbox_groups alter column access_role set default 'CUSTOM';
alter table if exists mailbox_groups alter column access_role set not null;

create table if not exists mailbox_migration_jobs (
  id bigserial primary key,
  actor varchar(255) not null,
  source_mailbox varchar(255) not null,
  target_mailbox varchar(255) not null,
  status varchar(32) not null,
  job_type varchar(64) not null,
  current_step varchar(128),
  processed_count integer,
  total_count integer,
  source_config_json text,
  created_at timestamptz not null,
  started_at timestamptz,
  finished_at timestamptz,
  imported_count integer,
  error_message text,
  attempt_count integer not null default 0,
  max_attempts integer not null default 3,
  next_run_at timestamptz,
  last_attempt_at timestamptz,
  last_error_step varchar(128),
  last_error_details text,
  diagnostics_json text
);

alter table if exists mailbox_migration_jobs add column if not exists attempt_count integer;
update mailbox_migration_jobs set attempt_count = 0 where attempt_count is null;
alter table if exists mailbox_migration_jobs alter column attempt_count set default 0;
alter table if exists mailbox_migration_jobs alter column attempt_count set not null;

alter table if exists mailbox_migration_jobs add column if not exists max_attempts integer;
update mailbox_migration_jobs set max_attempts = 3 where max_attempts is null;
alter table if exists mailbox_migration_jobs alter column max_attempts set default 3;
alter table if exists mailbox_migration_jobs alter column max_attempts set not null;

alter table if exists mailbox_migration_jobs add column if not exists next_run_at timestamptz;
update mailbox_migration_jobs set next_run_at = coalesce(next_run_at, created_at, now()) where next_run_at is null;

alter table if exists mailbox_migration_jobs add column if not exists last_attempt_at timestamptz;
alter table if exists mailbox_migration_jobs add column if not exists last_error_step varchar(128);
alter table if exists mailbox_migration_jobs add column if not exists last_error_details text;
alter table if exists mailbox_migration_jobs add column if not exists diagnostics_json text;
update mailbox_migration_jobs set diagnostics_json = '[]' where diagnostics_json is null or trim(diagnostics_json) = '';

create index if not exists idx_mailbox_migration_jobs_due on mailbox_migration_jobs(status, next_run_at, created_at);

create table if not exists mailbox_linked_accounts (
  id bigserial primary key,
  mailbox varchar(255) not null,
  source_host varchar(255) not null,
  source_port integer not null,
  use_tls boolean not null default true,
  allow_insecure_tls boolean not null default false,
  username varchar(255) not null,
  password text not null,
  source_folder varchar(255) not null default 'INBOX',
  sync_limit integer not null default 200,
  sync_interval_minutes integer not null default 10,
  enabled boolean not null default true,
  last_sync_at timestamptz,
  last_error text,
  last_imported_count integer not null default 0,
  next_sync_at timestamptz not null default now(),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);
create index if not exists idx_mailbox_linked_accounts_due on mailbox_linked_accounts(enabled, next_sync_at);
create index if not exists idx_mailbox_linked_accounts_mailbox on mailbox_linked_accounts(mailbox);

create table if not exists mailbox_linked_message_refs (
  id bigserial primary key,
  account_id bigint not null,
  external_message_id text not null,
  mail_message_id bigint not null,
  created_at timestamptz not null default now()
);
create unique index if not exists uq_linked_refs_account_external on mailbox_linked_message_refs(account_id, external_message_id);
create index if not exists idx_linked_refs_account on mailbox_linked_message_refs(account_id);
