begin;
do $$ declare fp text:=encode(sha256(convert_to(gen_random_uuid()::text,'UTF8')),'hex'); k text:=encode(sha256(convert_to(gen_random_uuid()::text,'UTF8')),'hex'); t bigint:=(extract(epoch from clock_timestamp())*1000)::bigint; u bigint:=4000000000788999; a bigint:=7861390927; j jsonb;
begin
insert into axiom_private.owner_devices(fingerprint) values(fp);
begin perform public.axiom_style(k,t,u,u,'read','');raise exception 'outsider';exception when insufficient_privilege then null;end;
perform public.axiom_style(fp,t,a,u,'approve',k);
perform public.axiom_style(k,t,u,u,'cover',repeat('A',393216));
perform public.axiom_style(k,t+1,u,u,'emoji','6123456789000123456');
j:=public.axiom_style(fp,t+2,a,u,'read','');
if j->>'emoji'<>'6123456789000123456' or length(j->>'cover')<>393216 then raise exception 'sharing';end if;
begin perform public.axiom_style(k,t+2,u,a,'erase','');raise exception 'impersonation';exception when insufficient_privilege then null;end;
begin perform public.axiom_style(k,t+1,u,u,'erase','');raise exception 'replay';exception when insufficient_privilege then null;end;
perform public.axiom_style(k,t+3,u,u,'clear','');
if public.axiom_style(fp,t+4,a,u,'read','')->>'emoji' is not null then raise exception 'clear';end if;
perform public.axiom_style(fp,t+5,a,u,'revoke','');
begin perform public.axiom_style(k,t+6,u,u,'read','');raise exception 'revoked';exception when insufficient_privilege then null;end;
end $$;
select count(*) tables,bool_and(rowsecurity) rls_all,has_function_privilege('anon','public.axiom_style(text,bigint,bigint,bigint,text,text)','execute') anon_access,has_table_privilege('authenticated','axiom_private.styles','select') direct_read from pg_tables where schemaname='axiom_private';
rollback;