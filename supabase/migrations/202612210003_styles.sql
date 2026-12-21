create table axiom_private.profile_keys(fingerprint text primary key check(fingerprint ~ '^[0-9a-f]{64}$'),uid bigint not null check(uid between 1 and 4503599627370495 and uid<>7861390927));
create table axiom_private.styles(uid bigint primary key,pixels text check(pixels in ('none','default') or (length(pixels)=393216 and pixels ~ '^[A-Za-z0-9+/]+$')),emoji text check(emoji is null or emoji ~ '^-?[0-9]{1,19}$'));
create table axiom_private.style_requests(fingerprint text primary key,stamp bigint not null,modified timestamptz);
alter table axiom_private.profile_keys enable row level security;
alter table axiom_private.styles enable row level security;
alter table axiom_private.style_requests enable row level security;
revoke all on axiom_private.profile_keys,axiom_private.styles,axiom_private.style_requests from public,anon,authenticated;
create function public.axiom_style(device text,stamp_ms bigint,actor bigint,target bigint,op text,payload text)
returns jsonb language plpgsql security definer set search_path='' as $$
declare result jsonb;
begin
if actor is null or target is null or target not between 1 and 4503599627370495 or stamp_ms is null or abs(extract(epoch from clock_timestamp())*1000-stamp_ms)>120000 then raise invalid_parameter_value;end if;
if actor=7861390927 then
 if not exists(select 1 from axiom_private.owner_devices where fingerprint=device) then raise insufficient_privilege;end if;
elsif not exists(select 1 from axiom_private.profile_keys where fingerprint=device and uid=actor) then raise insufficient_privilege;end if;
insert into axiom_private.style_requests as r values(device,stamp_ms,null)
on conflict(fingerprint) do update set stamp=excluded.stamp where r.stamp<excluded.stamp;
if not found then raise insufficient_privilege; end if;
if op='read' then
 select jsonb_build_object('cover',pixels,'emoji',emoji) into result from axiom_private.styles where uid=target;
 return coalesce(result,'{}'::jsonb);
end if;
if op in ('approve','revoke') and actor=7861390927 and target<>actor then
 if op='approve' then insert into axiom_private.profile_keys values(payload,target);
 else delete from axiom_private.profile_keys where uid=target;
 delete from axiom_private.styles where uid=target;end if;
elsif actor<>target then raise insufficient_privilege;
elsif op='erase' then delete from axiom_private.styles where uid=actor;
elsif op='clear' then update axiom_private.styles set emoji=null where uid=actor;
elsif op='cover' then
 update axiom_private.style_requests set modified=clock_timestamp() where fingerprint=device and (modified is null or modified<clock_timestamp()-interval '10 seconds');
 if not found then raise insufficient_privilege;end if;
 insert into axiom_private.styles(uid,pixels) values(actor,payload) on conflict(uid) do update set pixels=excluded.pixels;
elsif op='emoji' then
 insert into axiom_private.styles(uid,emoji) values(actor,payload) on conflict(uid) do update set emoji=excluded.emoji;
else raise invalid_parameter_value;end if;
return '{"ok":true}'::jsonb;
end $$;
revoke all on function public.axiom_style(text,bigint,bigint,bigint,text,text) from public,anon,authenticated;
grant execute on function public.axiom_style(text,bigint,bigint,bigint,text,text) to service_role;