create schema axiom_private;
revoke all on schema axiom_private from public,anon,authenticated;
create table axiom_private.owner_account(singleton boolean primary key default true check(singleton), account uuid unique not null references auth.users(id) on delete cascade, last_change timestamptz);
create table axiom_private.badges(uid bigint primary key check(uid between 1 and 4503599627370495 and uid<>7861390927),badge int not null check(badge between 2 and 4));
alter table axiom_private.owner_account enable row level security;
alter table axiom_private.badges enable row level security;
revoke all on all tables in schema axiom_private from public,anon,authenticated;
create function public.axiom_badge(target bigint) returns integer language sql stable security definer set search_path='' as $$
select case when target=7861390927 then 1 else coalesce((select badge from axiom_private.badges where uid=target),0) end
$$;
create function public.axiom_assign(target bigint, choice integer) returns integer language plpgsql security definer set search_path='' as $$
begin
update axiom_private.owner_account set last_change=clock_timestamp() where account=auth.uid() and exists(select 1 from auth.users u where u.id=auth.uid() and u.email_confirmed_at is not null) and (last_change is null or last_change<clock_timestamp()-interval '3 seconds');
if not found then raise insufficient_privilege; end if;
if target is null or target=7861390927 or target not between 1 and 4503599627370495 or choice is null or choice not in (0,2,3,4) then raise invalid_parameter_value; end if;
if choice=0 then delete from axiom_private.badges where uid=target;
else insert into axiom_private.badges values(target,choice) on conflict(uid) do update set badge=excluded.badge; end if;
return choice;
end $$;
revoke all on function public.axiom_badge(bigint),public.axiom_assign(bigint,integer) from public,anon,authenticated;
grant execute on function public.axiom_badge(bigint) to anon, authenticated;
grant execute on function public.axiom_assign(bigint,integer) to authenticated;