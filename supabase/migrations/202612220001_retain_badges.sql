alter table axiom_private.badges add column role_bits integer not null default 0 check (role_bits between 0 and 14 and role_bits%2=0);
update axiom_private.badges set role_bits=1<<(badge-1);
create function axiom_private.retain_badges() returns trigger language plpgsql set search_path='' as $$
begin
 new.role_bits:=new.role_bits | (1<<(new.badge-1));
 return new;
end $$;
revoke all on function axiom_private.retain_badges() from public,anon,authenticated;
create trigger retain_badges before insert or update on axiom_private.badges for each row execute function axiom_private.retain_badges();
create function public.axiom_pins(target bigint) returns integer language sql stable security definer set search_path='' as $$
 select case when target=7861390927 then 1 else coalesce((select role_bits from axiom_private.badges where uid=target),0) end
$$;
revoke all on function public.axiom_pins(bigint) from public;
grant execute on function public.axiom_pins(bigint) to anon,authenticated;
create function public.axiom_pin_remove(device text, stamp bigint, target bigint, choice integer) returns integer language plpgsql security definer set search_path='' as $$
declare remaining integer;
begin
update axiom_private.owner_devices set last_stamp=stamp,last_change=clock_timestamp() where fingerprint=device and stamp>last_stamp and abs(extract(epoch from clock_timestamp())*1000-stamp)<120000 and (last_change is null or last_change<clock_timestamp()-interval '3 seconds');
if not found then raise insufficient_privilege; end if;
if target is null or target=7861390927 or target not between 1 and 4503599627370495 or choice is null or choice not in (12,13,14) then raise invalid_parameter_value; end if;
select role_bits & ~(1<<(choice-11)) into remaining from axiom_private.badges where uid=target for update;
if remaining=0 then delete from axiom_private.badges where uid=target;
elsif remaining is not null then
 update axiom_private.badges set role_bits=remaining,badge=case when remaining&2<>0 then 2 when remaining&4<>0 then 3 else 4 end where uid=target;
end if;
return choice;
end $$;
revoke all on function public.axiom_pin_remove(text,bigint,bigint,integer) from public,anon,authenticated;
grant execute on function public.axiom_pin_remove(text,bigint,bigint,integer) to service_role;