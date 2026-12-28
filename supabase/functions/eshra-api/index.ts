// ESHRA SAT license API. Configure SUPABASE_URL and SUPABASE_SERVICE_ROLE_KEY as Edge Function secrets.
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";
const cors = { "Access-Control-Allow-Origin": "*", "Access-Control-Allow-Headers": "authorization, apikey, content-type", "Access-Control-Allow-Methods": "POST, OPTIONS", "Content-Type": "application/json" };
const reply = (data: unknown, status = 200) => new Response(JSON.stringify(data), { status, headers: cors });
const hash = async (v: string) => Array.from(new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(v)))).map(x => x.toString(16).padStart(2,"0")).join("");
Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return reply({ ok:false, status:"method_not_allowed", message:"POST only" }, 405);
  try {
    const input = await req.json();
    const fingerprint = String(input.device_fingerprint || "").trim();
    const action = String(input.action || "status");
    if (fingerprint.length !== 64) return reply({ ok:false,status:"invalid_device",message:"معرّف الجهاز غير صالح" },400);
    const url = Deno.env.get("SUPABASE_URL")!;
    const key = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
    if (!url || !key) return reply({ok:false,status:"server_config",message:"خادم التفعيل غير مكتمل الإعداد"},500);
    const db = createClient(url,key,{auth:{persistSession:false}});
    let { data: device, error } = await db.from("eshra_devices").select("*").eq("device_fingerprint",fingerprint).maybeSingle();
    if (error) throw error;
    if (action === "register" && !device) {
      const trialDays = Math.max(1, Math.min(30, Number(Deno.env.get("ESHRA_TRIAL_DAYS") || 7)));
      const trialEnds = new Date(Date.now()+trialDays*86400000).toISOString();
      const inserted = await db.from("eshra_devices").insert({device_fingerprint:fingerprint,trial_ends_at:trialEnds,status:"trial",app_version:String(input.app_version||""),device_model:String(input.device_model||"")}).select("*").single();
      if (inserted.error) throw inserted.error;
      device = inserted.data;
    }
    if (!device) return reply({ok:false,status:"not_registered",message:"الجهاز غير مسجل؛ أعد المحاولة لبدء التجربة"},404);
    if (action === "redeem") {
      const code = String(input.activation_code || "").trim();
      if (!code) return reply({ok:false,status:"invalid_code",message:"أدخل كود التفعيل"},400);
      const codeHash = await hash(code.toUpperCase());
      const {data: license,error:le} = await db.from("eshra_licenses").select("*").eq("code_hash",codeHash).maybeSingle();
      if (le) throw le;
      if (!license || license.status !== "unused") return reply({ok:false,status:"invalid_code",message:"الكود غير صحيح أو مستخدم أو ملغي"},400);
      const expires = new Date(Date.now()+Number(license.duration_days)*86400000).toISOString();
      const upd = await db.from("eshra_licenses").update({status:"assigned",device_id:device.id,activated_at:new Date().toISOString(),expires_at:expires}).eq("id",license.id).eq("status","unused").select("id").maybeSingle();
      if (upd.error) throw upd.error;
      if (!upd.data) return reply({ok:false,status:"invalid_code",message:"تم استخدام الكود بالفعل"},409);
      const dev = await db.from("eshra_devices").update({status:"active",license_id:license.id,app_version:String(input.app_version||""),device_model:String(input.device_model||""),last_seen_at:new Date().toISOString()}).eq("id",device.id);
      if (dev.error) throw dev.error;
      device.status="active"; device.license_id=license.id;
    }
    const cfgRes = await db.from("eshra_app_config").select("*").eq("id",true).maybeSingle();
    if (cfgRes.error) throw cfgRes.error;
    const cfg = cfgRes.data || {};
    const now = Date.now();
    let status = device.status;
    let expiresAt = device.trial_ends_at;
    if (status === "active" && device.license_id) {
      const {data:lic,error:licError}=await db.from("eshra_licenses").select("expires_at,status").eq("id",device.license_id).maybeSingle();
      if (licError) throw licError;
      expiresAt=lic?.expires_at || null;
      if (!lic || lic.status !== "assigned" || !lic.expires_at || new Date(lic.expires_at).getTime()<=now) status="expired";
    } else if (status === "trial" && new Date(device.trial_ends_at).getTime()<=now) status="expired";
    if (status !== device.status) { const u=await db.from("eshra_devices").update({status,last_seen_at:new Date().toISOString()}).eq("id",device.id); if(u.error)throw u.error; }
    else { const u=await db.from("eshra_devices").update({last_seen_at:new Date().toISOString(),app_version:String(input.app_version||""),device_model:String(input.device_model||"")}).eq("id",device.id); if(u.error)throw u.error; }
    if (status === "blocked") return reply({ok:false,status,message:"تم حظر هذا الجهاز من الإدارة",support_message:cfg.support_message});
    if (status === "expired") return reply({ok:false,status,message:cfg.support_message||"انتهت التجربة أو صلاحية الاشتراك",trial_ends_at:device.trial_ends_at,expires_at:expiresAt});
    const versionCode=Number(input.version_code||0);
    const messagesRes=await db.from("eshra_messages").select("title,body").eq("active",true).or(`target_device_id.is.null,target_device_id.eq.${device.id}`).or(`expires_at.is.null,expires_at.gt.${new Date().toISOString()}`).order("created_at",{ascending:false}).limit(1);
    if(messagesRes.error) throw messagesRes.error;
    const adminMessage=messagesRes.data?.[0] ? `${messagesRes.data[0].title}\n${messagesRes.data[0].body}` : null;
    const required=Boolean(cfg.force_update) && versionCode < Number(cfg.minimum_version_code||0);
    return reply({ok:true,status,message:status==="trial"?"التجربة متاحة":"الترخيص فعال",trial_ends_at:device.trial_ends_at,expires_at:expiresAt,update_required:required,update_message:cfg.update_message,admin_message:adminMessage});
  } catch (e) { console.error(e); return reply({ok:false,status:"server_error",message:"حدث خطأ بالخادم أثناء التحقق"},500); }
});
