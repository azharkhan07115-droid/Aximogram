begin;
do $$ declare f text:=encode(sha256(convert_to(gen_random_uuid()::text,'UTF8')),'hex'); t bigint:=(extract(epoch from clock_timestamp())*1000)::bigint; u bigint:=4000000000788999;
begin
insert into axiom_private.owner_devices(fingerprint) values(f);
perform public.axiom_device_assign(f,t,u,2);
update axiom_private.owner_devices set last_change=null where fingerprint=f;
perform public.axiom_device_assign(f,t+1,u,4);
if public.axiom_pins(u)<>10 or public.axiom_badge(u)<>4 then raise exception 'roles lost';end if;
update axiom_private.owner_devices set last_change=null where fingerprint=f;
perform public.axiom_pin_remove(f,t+2,u,14);
if public.axiom_pins(u)<>2 or public.axiom_badge(u)<>2 then raise exception 'wrong role removed';end if;
begin perform public.axiom_pin_remove(f,t+2,u,12);raise exception 'replay';exception when insufficient_privilege then null;end;
update axiom_private.owner_devices set last_change=null where fingerprint=f;
perform public.axiom_pin_remove(f,t+3,u,12);
if public.axiom_pins(u)<>0 then raise exception 'remove';end if;
end $$;
select public.axiom_pins(7861390927) as owner,has_function_privilege('anon','public.axiom_pin_remove(text,bigint,bigint,integer)','execute') anon_remove, count(*) filter(where role_bits=0) lost from axiom_private.badges;
rollback;