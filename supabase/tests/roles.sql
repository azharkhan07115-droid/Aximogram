begin;
do $$ declare fp text:=encode(sha256(convert_to(gen_random_uuid()::text,'UTF8')),'hex'); t bigint:=(extract(epoch from clock_timestamp())*1000)::bigint; u bigint:=4000000000788999;
begin
begin perform public.axiom_device_assign(fp,t,u,2); raise exception 'unauthorized'; exception when insufficient_privilege then null;end;
insert into axiom_private.owner_devices(fingerprint) values(fp);
begin perform public.axiom_device_assign(fp,t,7861390927,3);raise exception 'owner';exception when invalid_parameter_value then null;end;
perform public.axiom_device_assign(fp,t,u,2);
if public.axiom_badge(u)<>2 then raise exception 'assign';end if;
begin perform public.axiom_device_assign(fp,t+1,u,3);raise exception 'limit';exception when insufficient_privilege then null;end;
update axiom_private.owner_devices set last_change=null where fingerprint=fp;
begin perform public.axiom_device_assign(fp,t,u,3);raise exception 'replay';exception when insufficient_privilege then null;end;
perform public.axiom_device_assign(fp,t+2,u,0);
if public.axiom_badge(u)<>0 then raise exception 'remove';end if;
end $$;
select has_function_privilege('anon','public.axiom_device_assign(text,bigint,bigint,integer)','execute') anon_write,has_function_privilege('authenticated','public.axiom_device_assign(text,bigint,bigint,integer)','execute') user_write;
rollback;