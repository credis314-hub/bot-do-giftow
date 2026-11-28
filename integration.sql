begin;
create schema if not exists ana_private;
revoke all on schema ana_private from public, anon, authenticated;
create table if not exists ana_private.bot_secret (id boolean primary key default true check(id), secret text not null);
insert into ana_private.bot_secret(id,secret) values(true,replace(gen_random_uuid()::text,'-','')||replace(gen_random_uuid()::text,'-','')) on conflict do nothing;
create table if not exists public.ana_gift_inbox (
 gift_id text primary key, sender text not null, item_name text not null, quantity integer not null, dollars bigint not null, received_at timestamptz not null default now(), status text not null default 'pending' check(status in ('pending','reviewed'))
);
alter table public.ana_gift_inbox enable row level security;
revoke all on public.ana_gift_inbox from anon, authenticated;
create or replace function public.ana_receive_gift(p_secret text,p_id text,p_sender text,p_name text,p_count integer,p_money bigint) returns text
language plpgsql security definer set search_path = '' as $$
declare oldrow public.ana_gift_inbox%rowtype;
begin
 if p_secret is null or not exists(select 1 from ana_private.bot_secret where secret=p_secret) then raise exception 'Unauthorized' using errcode='42501'; end if;
 if p_id is null or p_id !~ '^[0-9]{1,20}$' or p_sender is null or p_sender !~ '^[A-Za-z0-9_]{1,16}$' or p_name is null or length(p_name) not between 1 and 200 or p_count is null or p_count not between 1 and 64 or p_money is null or p_money not between 0 and 1000000000000 or (p_money>0 and p_count<>1) then raise exception 'Invalid gift'; end if;
 insert into public.ana_gift_inbox(gift_id,sender,item_name,quantity,dollars) values(p_id,p_sender,p_name,p_count,p_money) on conflict do nothing;
 if found then return 'stored'; end if;
 select * into oldrow from public.ana_gift_inbox where gift_id=p_id;
 if (oldrow.sender,oldrow.item_name,oldrow.quantity,oldrow.dollars) is distinct from (p_sender,p_name,p_count,p_money) then raise exception 'Gift conflict'; end if;
 return 'duplicate';
end $$;
revoke all on function public.ana_receive_gift(text,text,text,text,integer,bigint) from public, authenticated;
grant execute on function public.ana_receive_gift(text,text,text,text,integer,bigint) to anon;
commit;
-- Uruchom osobno w SQL Editor: select secret from ana_private.bot_secret;
