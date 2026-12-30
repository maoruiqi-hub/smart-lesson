-- The Edge Function is the only caller. No course documents or model output are stored.
create schema if not exists wenshu_private;
revoke all on schema wenshu_private from public, anon, authenticated;
create table wenshu_private.calls (
  called_at timestamptz not null default clock_timestamp(),
  is_check boolean not null
);
revoke all on table wenshu_private.calls from public, anon, authenticated;
alter table wenshu_private.calls enable row level security;
create function wenshu_private.reserve(is_status boolean, per_minute int, per_day int, total_limit int)
returns boolean language plpgsql security invoker set search_path = '' as $$
declare
  at_time timestamptz;
  today timestamptz;
  number_total int;
  number_day int;
  number_minute int;
  checks int;
begin
  if is_status is null or not coalesce(per_minute between 1 and 3 and per_day between 1 and 50 and total_limit between 1 and 100,false)
  then return false; end if;
  perform pg_catalog.pg_advisory_xact_lock(41001,71022);
  at_time := clock_timestamp();
  today := date_trunc('day',at_time,'Asia/Shanghai');
  delete from wenshu_private.calls where is_check and called_at <= at_time-interval '1 minute';
  select count(*) filter (where not is_check),
         count(*) filter (where not is_check and called_at >= today),
         count(*) filter (where not is_check and called_at > at_time-interval '1 minute'),
         count(*) filter (where is_check)
    into number_total,number_day,number_minute,checks from wenshu_private.calls;
  if number_total >= total_limit or number_day >= per_day or
      (is_status and checks >= 20) or (not is_status and number_minute >= per_minute) then return false; end if;
  insert into wenshu_private.calls values (at_time, is_status);
  return true;
end;
$$;
revoke all on function wenshu_private.reserve(boolean, int, int, int) from public, anon, authenticated;
