create table axiom_private.owner_devices(fingerprint text primary key check(fingerprint ~ '^[0-9a-f]{64}$'),owner_id bigint not null default 7861390927 check(owner_id=7861390927),last_stamp bigint not null default 0,last_change timestamptz);
alter table axiom_private.owner_devices enable row level security;
revoke all on axiom_private.owner_devices from public,anon,authenticated;
create function public.axiom_device_assign(device text, stamp bigint, target bigint, choice integer) returns integer language plpgsql security definer set search_path='' as $$
begin
update axiom_private.owner_devices set last_stamp=stamp,last_change=clock_timestamp() where fingerprint=device and stamp>last_stamp and abs(extract(epoch from clock_timestamp())*1000-stamp)<120000 and (last_change is null or last_change<clock_timestamp()-interval '3 seconds');
if not found then raise insufficient_privilege; end if;
if target is null or target=7861390927 or target not between 1 and 4503599627370495 or choice is null or choice not in (0,2,3,4) then raise invalid_parameter_value; end if;
if choice=0 then delete from axiom_private.badges where uid=target;
else insert into axiom_private.badges values(target,choice) on conflict(uid) do update set badge=excluded.badge; end if;
return choice;
end $$;
revoke all on function public.axiom_device_assign(text,bigint,bigint,integer) from public,anon,authenticated;
grant execute on function public.axiom_device_assign(text,bigint,bigint,integer) to service_role;