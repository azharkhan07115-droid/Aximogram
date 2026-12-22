import {createClient} from "npm:@supabase/supabase-js@2.49.8"
const db=createClient(Deno.env.get("SUPABASE_URL")!,Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!,{auth:{persistSession:false,autoRefreshToken:false}})
const bytes=(s:string)=>Uint8Array.from(atob(s),x=>x.charCodeAt(0))
Deno.serve(async req=>{
 const deny=()=>new Response("Denied",{status:403})
 try{
 if(req.method!=="POST" || Number(req.headers.get("content-length")??99999)>2048)return deny()
 const {pub,signature,stamp,target,choice}=await req.json()
 if(typeof pub!=="string"||pub.length>500||typeof signature!=="string"||signature.length>400||!Number.isSafeInteger(stamp)||Math.abs(Date.now()-stamp)>120000||!Number.isSafeInteger(target)||target<=0||target===7861390927||![0,2,3,4,12,13,14].includes(choice))return deny()
 const der=bytes(pub)
 const key=await crypto.subtle.importKey("spki",der,{name:"RSASSA-PKCS1-v1_5",hash:"SHA-256"},false,["verify"])
 const message=new TextEncoder().encode(["axiom-badge-v1",7861390927,stamp,target,choice].join("|"))
 if(!await crypto.subtle.verify("RSASSA-PKCS1-v1_5",key,bytes(signature),message))return deny()
 const device=Array.from(new Uint8Array(await crypto.subtle.digest("SHA-256",der)),n=>n.toString(16).padStart(2,"0")).join("")
 const {data,error}=await db.rpc(choice>10?"axiom_pin_remove":"axiom_device_assign",{device,stamp,target,choice})
 if(error||data!==choice)return deny()
 return new Response(String(data))
 }catch{return deny()}
})