import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const SUPABASE_URL = Deno.env.get("SUPABASE_URL")!;
const SERVICE_ROLE_KEY = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
const ANON_KEY = Deno.env.get("SUPABASE_ANON_KEY")!;

const db = createClient(SUPABASE_URL, SERVICE_ROLE_KEY);

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers":
    "authorization, x-client-info, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

function response(data: unknown, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      ...corsHeaders,
      "Content-Type": "application/json",
    },
  });
}

function getString(value: unknown): string {
  return String(value ?? "").trim();
}

function getBoolean(value: unknown, defaultValue = false): boolean {
  if (value === undefined || value === null) return defaultValue;
  return value === true || value === "true" || value === 1;
}

async function authenticateAdmin(token: string) {
  const userClient = createClient(SUPABASE_URL, ANON_KEY);

  const {
    data: { user },
    error,
  } = await userClient.auth.getUser(token);

  if (error || !user) return null;

  const { data: admin, error: adminError } = await db
    .from("admins")
    .select("id, auth_user_id, role, active")
    .eq("auth_user_id", user.id)
    .eq("active", true)
    .single();

  if (adminError || !admin) return null;

  if (!["owner", "admin"].includes(String(admin.role))) {
    return null;
  }

  return admin;
}

async function logAdminAction(
  adminId: string,
  action: string,
  targetType: string,
  targetId: string,
  details: Record<string, unknown> = {},
) {
  await db.from("admin_logs").insert({
    admin_id: adminId,
    action,
    target_type: targetType,
    target_id: targetId,
    details,
  });
}

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }

  if (req.method !== "POST") {
    return response({
      success: false,
      message: "Method not allowed",
    }, 405);
  }

  try {
    const contentType = req.headers.get("content-type") || "";
    if (!contentType.toLowerCase().includes("application/json")) {
      return response({ success: false, message: "Content-Type must be application/json" }, 415);
    }

    const contentLength = Number(req.headers.get("content-length") || 0);
    if (contentLength > 32_000) {
      return response({ success: false, message: "Request too large" }, 413);
    }

    const body = await req.json();

    if (!body || typeof body !== "object" || Array.isArray(body)) {
      return response({
        success: false,
        message: "Invalid request body",
      }, 400);
    }

    const action = getString(body.action);

    if (!action) {
      return response({
        success: false,
        message: "Action required",
      }, 400);
    }

    // =====================================
    // DEVICE REGISTRATION
    // =====================================

    if (action === "register_device") {
      const device_id = getString(body.device_id);

      if (!device_id || device_id.length > 200) {
        return response({
          success: false,
          message: "Invalid device ID",
        }, 400);
      }

      const { data: existing, error: existingError } = await db
        .from("devices")
        .select("*")
        .eq("device_id", device_id)
        .maybeSingle();

      if (existingError) {
        return response({
          success: false,
          message: "Database operation failed",
        }, 500);
      }

      if (existing) {
        const { data: updated, error: updateError } = await db
          .from("devices")
          .update({
            last_seen_at: new Date().toISOString(),
            app_version: body.app_version || existing.app_version,
            android_version:
              body.android_version || existing.android_version,
            device_name: body.device_name || existing.device_name,
          })
          .eq("device_id", device_id)
          .select()
          .single();

        if (updateError) {
          return response({
            success: false,
            message: "Database operation failed",
          }, 500);
        }

        return response({
          success: true,
          device: updated,
          trial_started_at: updated.trial_started_at,
          trial_ends_at: updated.trial_ends_at,
        });
      }

      const trialStart = new Date();

      const trialEnd = new Date(
        trialStart.getTime() + 14 * 24 * 60 * 60 * 1000,
      );

      const { data: device, error } = await db
        .from("devices")
        .insert({
          device_id,
          device_name: body.device_name || "Android Device",
          app_version: body.app_version || "unknown",
          android_version: body.android_version || "unknown",
          trial_started_at: trialStart.toISOString(),
          trial_ends_at: trialEnd.toISOString(),
          first_seen_at: trialStart.toISOString(),
          last_seen_at: trialStart.toISOString(),
          status: "active",
        })
        .select()
        .single();

      if (error) {
        return response({
          success: false,
          message: "Database operation failed",
        }, 500);
      }

      return response({
        success: true,
        device,
        trial_started_at: trialStart.toISOString(),
        trial_ends_at: trialEnd.toISOString(),
      });
    }

    // =====================================
    // CHECK SUBSCRIPTION
    // =====================================

    if (action === "check_subscription") {
      const device_id = getString(body.device_id);

      if (!device_id) {
        return response({
          success: false,
          status: "unregistered",
          message: "Device ID required",
        }, 400);
      }

      const { data: device, error: deviceError } = await db
        .from("devices")
        .select("*")
        .eq("device_id", device_id)
        .maybeSingle();

      if (deviceError) {
        return response({
          success: false,
          message: "Database operation failed",
        }, 500);
      }

      if (!device) {
        return response({
          success: false,
          status: "unregistered",
          message: "Device not registered",
        });
      }

      if (device.status === "blocked") {
        return response({
          success: false,
          status: "blocked",
          message: "This device is blocked",
        });
      }

      if (device.status === "disabled") {
        return response({
          success: false,
          status: "disabled",
          message: "This device is disabled",
        });
      }

      const now = new Date();

      const { data: subscription, error: subscriptionError } = await db
        .from("subscriptions")
        .select("*")
        .eq("device_id", device_id)
        .eq("status", "active")
        .gt("expires_at", now.toISOString())
        .order("expires_at", { ascending: false })
        .limit(1)
        .maybeSingle();

      if (subscriptionError) {
        return response({
          success: false,
          message: "Database operation failed",
        }, 500);
      }

      if (subscription) {
        return response({
          success: true,
          status: "subscribed",
          expires_at: subscription.expires_at,
          plan: subscription.plan_name,
        });
      }

      if (
        device.trial_ends_at &&
        new Date(device.trial_ends_at) > now
      ) {
        return response({
          success: true,
          status: "trial",
          trial_started_at: device.trial_started_at,
          trial_ends_at: device.trial_ends_at,
        });
      }

      return response({
        success: false,
        status: "expired",
        message: "Subscription or trial expired",
      });
    }

    // =====================================
    // GET MESSAGES
    // =====================================

    if (action === "get_messages") {
      const device_id = getString(body.device_id);
      const now = new Date().toISOString();

      let query = db
        .from("messages")
        .select(
          "id, title, body, type, mandatory, active, starts_at, ends_at, target, target_device_id",
        )
        .eq("active", true)
        .lte("starts_at", now)
        .or(`ends_at.is.null,ends_at.gt.${now}`);

      const { data: messages, error } = await query;

      if (error) {
        return response({
          success: false,
          message: "Database operation failed",
        }, 500);
      }

      let isSubscribed = false;
      let isTrial = false;
      const messageAuth = req.headers.get("Authorization") || "";
      if (messageAuth.startsWith("Bearer ")) {
        const messageToken = messageAuth.slice(7).trim();
        const messageAuthClient = createClient(SUPABASE_URL, ANON_KEY);
        const { data: { user: messageUser }, error: messageAuthError } = await messageAuthClient.auth.getUser(messageToken);
        if (!messageAuthError && messageUser) {
          const { data: accountSub } = await db.from("eshra_account_subscriptions").select("id")
            .eq("user_id",messageUser.id).eq("status","active").gt("expires_at",now).limit(1).maybeSingle();
          isSubscribed = !!accountSub;
        }
      }

      if (device_id && !isSubscribed) {
        const { data: subscription } = await db
          .from("subscriptions")
          .select("id")
          .eq("device_id", device_id)
          .eq("status", "active")
          .gt("expires_at", now)
          .limit(1)
          .maybeSingle();

        isSubscribed = !!subscription;

        if (!isSubscribed) {
          const { data: device } = await db
            .from("devices")
            .select("trial_ends_at, status")
            .eq("device_id", device_id)
            .maybeSingle();

          isTrial =
            !!device &&
            device.status === "active" &&
            !!device.trial_ends_at &&
            new Date(device.trial_ends_at) > new Date();
        }
      }

      const filtered = (messages || []).filter((message) => {
        const target = message.target || "all";

        if (target === "all") {
          return true;
        }

        if (
          target === "specific" &&
          message.target_device_id === device_id
        ) {
          return true;
        }

        if (target === "subscribers" && isSubscribed) {
          return true;
        }

        if (target === "trial" && isTrial) {
          return true;
        }

        return false;
      });

      return response({
        success: true,
        messages: filtered,
      });
    }

    // =====================================
    // CHECK APP UPDATE
    // =====================================

    if (action === "check_update") {
      const { data: update, error } = await db
        .from("app_updates")
        .select("*")
        .eq("active", true)
        .order("version_code", { ascending: false })
        .limit(1)
        .maybeSingle();

      if (error) {
        return response({
          success: false,
          message: "Database operation failed",
        }, 500);
      }

      if (!update) {
        return response({
          success: true,
          update_available: false,
        });
      }

      const currentVersion = Number(body.version_code || 0);

      const updateAvailable =
        currentVersion < Number(update.version_code);

      return response({
        success: true,
        update_available: updateAvailable,
        latest_version: update.latest_version,
        minimum_version: update.minimum_version,
        version_code: update.version_code,
        mandatory: update.mandatory,
        title: update.title,
        description: update.description,
        download_url: update.download_url,
      });
    }


    // =====================================
    // ACCOUNT-BOUND DEVICE REGISTRATION
    // Requires a valid Supabase Auth access token.
    // =====================================
    if (action === "account_register_device" || action === "account_check_subscription") {
      const authHeader = req.headers.get("Authorization") || "";
      if (!authHeader.startsWith("Bearer ")) return response({ success:false, message:"Sign in required", status:"unauthorized" }, 401);
      const token = authHeader.slice(7).trim();
      const authClient = createClient(SUPABASE_URL, ANON_KEY);
      const { data: { user }, error: authError } = await authClient.auth.getUser(token);
      if (authError || !user) return response({ success:false, message:"Invalid or expired account session", status:"unauthorized" }, 401);

      const device_id = getString(body.device_id);
      if (!device_id || device_id.length > 200) return response({ success:false, message:"Invalid device ID" }, 400);
      const now = new Date();

      if (action === "account_register_device") {
        const { data: activeSub, error: subErr } = await db.from("eshra_account_subscriptions")
          .select("id,max_devices,plan_name,expires_at,status")
          .eq("user_id", user.id).eq("status", "active").gt("expires_at", now.toISOString())
          .order("expires_at", { ascending:false }).limit(1).maybeSingle();
        if (subErr) return response({ success:false, message:"Database operation failed" }, 500);

        const { data: registered, error: listErr } = await db.from("eshra_account_devices")
          .select("id,device_fingerprint,revoked_at").eq("user_id", user.id).is("revoked_at", null);
        if (listErr) return response({ success:false, message:"Database operation failed" }, 500);
        const already = (registered || []).some((d:any) => d.device_fingerprint === device_id);
        const cap = Number(activeSub?.max_devices || 1);
        if (!already && (registered || []).length >= cap) return response({ success:false, status:"device_limit", message:`وصلت للحد الأقصى للأجهزة (${cap})` }, 403);

        const { data: device, error: upsertErr } = await db.from("eshra_account_devices").upsert({
          user_id:user.id, device_fingerprint:device_id,
          device_model:getString(body.device_name).slice(0,200),
          app_version:getString(body.app_version).slice(0,50), last_seen_at:now.toISOString(), revoked_at:null,
        }, { onConflict:"user_id,device_fingerprint" }).select().single();
        if (upsertErr) return response({ success:false, message:"Database operation failed" }, 500);
        await db.from("eshra_account_profiles").upsert({ user_id:user.id, display_name:getString(body.display_name).slice(0,120), updated_at:now.toISOString() }, { onConflict:"user_id" });
        // Maintain the existing device trial record so the account feature does not silently remove the 14-day trial.
        const { data: legacyDevice } = await db.from("devices").select("device_id").eq("device_id",device_id).maybeSingle();
        if (legacyDevice) {
          await db.from("devices").update({last_seen_at:now.toISOString(),app_version:getString(body.app_version).slice(0,50),android_version:getString(body.android_version).slice(0,50),device_name:getString(body.device_name).slice(0,200)}).eq("device_id",device_id);
        } else {
          const trialEnd = new Date(now.getTime() + 14*86400000);
          await db.from("devices").insert({device_id,device_name:getString(body.device_name)||"Android Device",app_version:getString(body.app_version)||"unknown",android_version:getString(body.android_version)||"unknown",trial_started_at:now.toISOString(),trial_ends_at:trialEnd.toISOString(),first_seen_at:now.toISOString(),last_seen_at:now.toISOString(),status:"active"});
        }
        return response({ success:true, status:activeSub ? "subscribed" : "account", device, user_id:user.id, max_devices:cap });
      }

      const { data: device, error: devErr } = await db.from("eshra_account_devices")
        .select("id,revoked_at").eq("user_id", user.id).eq("device_fingerprint", device_id).maybeSingle();
      if (devErr) return response({ success:false, message:"Database operation failed" }, 500);
      if (!device || device.revoked_at) return response({ success:false, status:"unregistered", message:"Device is not linked to this account" }, 403);
      await db.from("eshra_account_devices").update({ last_seen_at:now.toISOString() }).eq("id", device.id);
      const { data: subscription, error: subErr } = await db.from("eshra_account_subscriptions")
        .select("id,plan_name,expires_at,max_devices,status,starts_at")
        .eq("user_id",user.id).eq("status","active").gt("expires_at",now.toISOString())
        .lte("starts_at",now.toISOString()).order("expires_at",{ascending:false}).limit(1).maybeSingle();
      if (subErr) return response({ success:false, message:"Database operation failed" }, 500);
      if (subscription) return response({ success:true,status:"subscribed",subscription,expires_at:subscription.expires_at,plan:subscription.plan_name,user_id:user.id });
      const { data: legacyTrial, error: legacyErr } = await db.from("devices").select("trial_started_at,trial_ends_at,status").eq("device_id",device_id).maybeSingle();
      if (legacyErr) return response({success:false,message:"Database operation failed"},500);
      if (legacyTrial?.status === "blocked") return response({success:false,status:"blocked",message:"This device is blocked"});
      if (legacyTrial?.status === "disabled") return response({success:false,status:"disabled",message:"This device is disabled"});
      if (legacyTrial?.status === "active" && legacyTrial.trial_ends_at && new Date(legacyTrial.trial_ends_at) > now) return response({success:true,status:"trial",trial_started_at:legacyTrial.trial_started_at,trial_ends_at:legacyTrial.trial_ends_at,user_id:user.id});
      return response({ success:false,status:"expired",message:"No active subscription for this account" });
    }

    // =====================================
    // ADMIN AUTHENTICATION
    // =====================================

    if (action.startsWith("admin_")) {
      const authHeader = req.headers.get("Authorization");

      if (!authHeader || !authHeader.startsWith("Bearer ")) {
        return response({
          success: false,
          message: "Unauthorized",
        }, 401);
      }

      const token = authHeader.replace("Bearer ", "");

      const admin = await authenticateAdmin(token);

      if (!admin) {
        return response({
          success: false,
          message: "Admin access denied",
        }, 403);
      }

      // =====================================
      // ADMIN DASHBOARD
      // =====================================

      if (action === "admin_dashboard") {
        const now = new Date().toISOString();

        const [
          devicesResult,
          activeDevicesResult,
          blockedDevicesResult,
          subscriptionsResult,
          messagesResult,
          updatesResult,
        ] = await Promise.all([
          db.from("devices").select("*", {
            count: "exact",
            head: true,
          }),

          db.from("devices").select("*", {
            count: "exact",
            head: true,
          }).eq("status", "active"),

          db.from("devices").select("*", {
            count: "exact",
            head: true,
          }).eq("status", "blocked"),

          db.from("subscriptions").select("*", {
            count: "exact",
            head: true,
          }).eq("status", "active")
            .gt("expires_at", now),

          db.from("messages").select("*", {
            count: "exact",
            head: true,
          }),

          db.from("app_updates").select("*", {
            count: "exact",
            head: true,
          }),
        ]);

        return response({
          success: true,
          stats: {
            devices: devicesResult.count || 0,
            subscriptions: subscriptionsResult.count || 0,
            messages: messagesResult.count || 0,
            updates: updatesResult.count || 0,

            // أسماء متوافقة مع لوحة HTML
            total_devices: devicesResult.count || 0,
            active_devices: activeDevicesResult.count || 0,
            active_subscriptions: subscriptionsResult.count || 0,
            blocked_devices: blockedDevicesResult.count || 0,
          },
        });
      }

      // =====================================
      // ADMIN DEVICES
      // =====================================

      if (action === "admin_devices") {
        const { data, error } = await db
          .from("devices")
          .select("*")
          .order("first_seen_at", { ascending: false });

        if (error) {
          return response({
            success: false,
            message: "Database operation failed",
          }, 500);
        }

        return response({
          success: true,
          devices: data || [],
        });
      }

      // =====================================
      // BLOCK DEVICE
      // =====================================

      if (action === "admin_block_device") {
        const device_id = getString(body.device_id);

        if (!device_id) {
          return response({
            success: false,
            message: "Device ID required",
          }, 400);
        }

        const { data, error } = await db
          .from("devices")
          .update({ status: "blocked" })
          .eq("device_id", device_id)
          .select("device_id")
          .maybeSingle();

        if (error) {
          return response({
            success: false,
            message: "Database operation failed",
          }, 500);
        }

        if (!data) {
          return response({
            success: false,
            message: "Device not found",
          }, 404);
        }

        await logAdminAction(
          admin.id,
          "block_device",
          "device",
          device_id,
        );

        return response({
          success: true,
        });
      }

      // =====================================
      // UNBLOCK DEVICE
      // =====================================

      if (action === "admin_unblock_device") {
        const device_id = getString(body.device_id);

        if (!device_id) {
          return response({
            success: false,
            message: "Device ID required",
          }, 400);
        }

        const { data, error } = await db
          .from("devices")
          .update({ status: "active" })
          .eq("device_id", device_id)
          .select("device_id")
          .maybeSingle();

        if (error) {
          return response({
            success: false,
            message: "Database operation failed",
          }, 500);
        }

        if (!data) {
          return response({
            success: false,
            message: "Device not found",
          }, 404);
        }

        await logAdminAction(
          admin.id,
          "unblock_device",
          "device",
          device_id,
        );

        return response({
          success: true,
        });
      }

      // =====================================
      // CREATE SUBSCRIPTION
      // =====================================

      if (action === "admin_create_subscription") {
        const device_id = getString(body.device_id);
        const duration_days = Number(body.duration_days || 0);

        if (!device_id) {
          return response({
            success: false,
            message: "Device ID required",
          }, 400);
        }

        if (
          !Number.isInteger(duration_days) ||
          duration_days <= 0 ||
          duration_days > 36500
        ) {
          return response({
            success: false,
            message: "Invalid duration",
          }, 400);
        }

        const { data: device, error: deviceError } = await db
          .from("devices")
          .select("device_id, status")
          .eq("device_id", device_id)
          .maybeSingle();

        if (deviceError) {
          return response({
            success: false,
            message: "Database operation failed",
          }, 500);
        }

        if (!device) {
          return response({
            success: false,
            message: "Device not found",
          }, 404);
        }

        if (device.status === "blocked") {
          return response({
            success: false,
            message: "Device is blocked",
          }, 403);
        }

        const now = new Date();

        const { data: current, error: currentError } = await db
          .from("subscriptions")
          .select("expires_at")
          .eq("device_id", device_id)
          .eq("status", "active")
          .gt("expires_at", now.toISOString())
          .order("expires_at", { ascending: false })
          .limit(1)
          .maybeSingle();

        if (currentError) {
          return response({
            success: false,
            message: "Database operation failed",
          }, 500);
        }

        const startDate = current
          ? new Date(current.expires_at)
          : now;

        const expiresDate = new Date(
          startDate.getTime() +
            duration_days * 24 * 60 * 60 * 1000,
        );

        const { data: subscription, error } = await db
          .from("subscriptions")
          .insert({
            device_id,
            plan_name: body.plan_name || "custom",
            starts_at: startDate.toISOString(),
            expires_at: expiresDate.toISOString(),
            status: "active",
            created_by: admin.id,
            notes: body.notes || "",
          })
          .select()
          .single();

        if (error) {
          return response({
            success: false,
            message: "Database operation failed",
          }, 500);
        }

        await logAdminAction(
          admin.id,
          "create_subscription",
          "device",
          device_id,
          {
            duration_days,
            plan_name: body.plan_name || "custom",
            expires_at: expiresDate.toISOString(),
          },
        );

        return response({
          success: true,
          subscription,
          expires_at: expiresDate.toISOString(),
        });
      }

      // =====================================
      // CREATE MESSAGE
      // =====================================

      if (action === "admin_create_message") {
        const title = getString(body.title);

        // قبول body.body من لوحة الإدارة
        // وقبول body.message من التطبيقات القديمة
        const messageBody = getString(body.body || body.message);

        const type = getString(body.type) || "info";
        const target = getString(body.target) || "all";

        const target_device_id =
          target === "specific"
            ? getString(body.target_device_id)
            : null;

        if (title.length > 200 || messageBody.length > 8000) {
          return response({ success: false, message: "Message fields exceed allowed length" }, 400);
        }

        if (!title) {
          return response({
            success: false,
            message: "Message title is required",
          }, 400);
        }

        if (!messageBody) {
          return response({
            success: false,
            message: "Message body is required",
          }, 400);
        }

        if (
          !["all", "subscribers", "trial", "specific"].includes(target)
        ) {
          return response({
            success: false,
            message: "Invalid message target",
          }, 400);
        }

        if (target === "specific" && !target_device_id) {
          return response({
            success: false,
            message: "Target device ID is required",
          }, 400);
        }

        const ends_at = body.ends_at || null;

        if (ends_at && isNaN(Date.parse(ends_at))) {
          return response({
            success: false,
            message: "Invalid message expiration date",
          }, 400);
        }

        const { data: message, error } = await db
          .from("messages")
          .insert({
            title,
            body: messageBody,
            type,
            target,
            target_device_id,
            mandatory: getBoolean(body.mandatory),
            active: getBoolean(body.active, true),
            starts_at: new Date().toISOString(),
            ends_at,
            created_by: admin.id,
          })
          .select()
          .single();

        if (error) {
          return response({
            success: false,
            message: "Database operation failed",
          }, 500);
        }

        await logAdminAction(
          admin.id,
          "create_message",
          "message",
          String(message.id),
          {
            title,
            target,
            mandatory: getBoolean(body.mandatory),
          },
        );

        return response({
          success: true,
          message,
        });
      }

      // =====================================
      // CREATE APP UPDATE
      // =====================================

      if (action === "admin_create_update") {
        const latest_version = getString(body.latest_version);
        const minimum_version = getString(body.minimum_version);
        const version_code = Number(body.version_code);
        const title = getString(body.title);
        const description = getString(body.description);
        const download_url = getString(body.download_url);

        if (title.length > 200 || description.length > 8000 || latest_version.length > 50 || minimum_version.length > 50) {
          return response({ success: false, message: "Update fields exceed allowed length" }, 400);
        }

        if (
          !latest_version ||
          !minimum_version ||
          !Number.isInteger(version_code) ||
          version_code <= 0 ||
          !title ||
          !description ||
          !download_url
        ) {
          return response({
            success: false,
            message: "Invalid update information",
          }, 400);
        }

        try {
          const parsedUrl = new URL(download_url);

          if (parsedUrl.protocol !== "https:") {
            return response({
              success: false,
              message: "Download URL must use HTTPS",
            }, 400);
          }
        } catch {
          return response({
            success: false,
            message: "Invalid download URL",
          }, 400);
        }

        const { data: update, error } = await db
          .from("app_updates")
          .insert({
            latest_version,
            minimum_version,
            version_code,
            mandatory: getBoolean(body.mandatory),
            title,
            description,
            download_url,
            active: getBoolean(body.active, true),
            created_by: admin.id,
          })
          .select()
          .single();

        if (error) {
          return response({
            success: false,
            message: "Database operation failed",
          }, 500);
        }

        await logAdminAction(
          admin.id,
          "create_update",
          "app_update",
          String(update.id),
          {
            latest_version,
            version_code,
            mandatory: getBoolean(body.mandatory),
          },
        );

        return response({
          success: true,
          update,
        });
      }


      // ADMIN: create subscription for a Supabase account (not device-bound)
      if (action === "admin_create_account_subscription") {
        const user_id = getString(body.user_id);
        const duration_days = Number(body.duration_days || 0);
        const max_devices = Number(body.max_devices || 1);
        const plan_name = getString(body.plan_name) || "اشتراك";
        if (!user_id || !Number.isInteger(duration_days) || duration_days < 1 || duration_days > 36500 || !Number.isInteger(max_devices) || max_devices < 1 || max_devices > 100) {
          return response({success:false,message:"Invalid user, duration, or device limit"},400);
        }
        const { data: authUser, error: userErr } = await db.auth.admin.getUserById(user_id);
        if (userErr || !authUser?.user) return response({success:false,message:"Account not found"},404);
        const now = new Date();
        const { data: current, error: currentErr } = await db.from("eshra_account_subscriptions")
          .select("expires_at").eq("user_id",user_id).eq("status","active").gt("expires_at",now.toISOString())
          .order("expires_at",{ascending:false}).limit(1).maybeSingle();
        if (currentErr) return response({success:false,message:"Database operation failed"},500);
        const start = current ? new Date(current.expires_at) : now;
        const end = new Date(start.getTime() + duration_days*86400000);
        const { data: subscription, error: insertErr } = await db.from("eshra_account_subscriptions").insert({
          user_id,plan_name,status:"active",starts_at:start.toISOString(),expires_at:end.toISOString(),max_devices,source:"admin",created_by:admin.auth_user_id
        }).select().single();
        if (insertErr) return response({success:false,message:"Database operation failed"},500);
        await logAdminAction(admin.id,"create_account_subscription","account",user_id,{duration_days,max_devices,plan_name,expires_at:end.toISOString()});
        return response({success:true,subscription,expires_at:end.toISOString()});
      }

      if (action === "admin_account_subscriptions") {
        const user_id = getString(body.user_id);
        if (!user_id) return response({success:false,message:"User ID required"},400);
        const {data,error} = await db.from("eshra_account_subscriptions").select("*").eq("user_id",user_id).order("created_at",{ascending:false});
        if (error) return response({success:false,message:"Database operation failed"},500);
        return response({success:true,subscriptions:data || []});
      }


      if (action === "admin_account_devices") {
        const user_id = getString(body.user_id);
        if (!user_id) return response({success:false,message:"User ID required"},400);
        const {data,error} = await db.from("eshra_account_devices").select("*").eq("user_id",user_id).order("last_seen_at",{ascending:false});
        if (error) return response({success:false,message:"Database operation failed"},500);
        return response({success:true,devices:data || []});
      }

      if (action === "admin_revoke_account_device") {
        const device_row_id = getString(body.device_row_id);
        if (!device_row_id) return response({success:false,message:"Device row ID required"},400);
        const {data,error} = await db.from("eshra_account_devices").update({revoked_at:new Date().toISOString()}).eq("id",device_row_id).select("id,user_id,device_fingerprint").maybeSingle();
        if (error) return response({success:false,message:"Database operation failed"},500);
        if (!data) return response({success:false,message:"Device not found"},404);
        await logAdminAction(admin.id,"revoke_account_device","account_device",device_row_id,{user_id:data.user_id});
        return response({success:true,device:data});
      }

      if (action === "admin_revoke_account_subscription") {
        const subscription_id = getString(body.subscription_id);
        if (!subscription_id) return response({success:false,message:"Subscription ID required"},400);
        const {data,error} = await db.from("eshra_account_subscriptions").update({status:"revoked",updated_at:new Date().toISOString()}).eq("id",subscription_id).select("id,user_id").maybeSingle();
        if (error) return response({success:false,message:"Database operation failed"},500);
        if (!data) return response({success:false,message:"Subscription not found"},404);
        await logAdminAction(admin.id,"revoke_account_subscription","account_subscription",subscription_id,{user_id:data.user_id});
        return response({success:true,subscription:data});
      }

      // =====================================
      // UNKNOWN ADMIN ACTION
      // =====================================

      return response({
        success: false,
        message: "Unknown admin action",
      }, 400);
    }

    // =====================================
    // UNKNOWN ACTION
    // =====================================

    return response({
      success: false,
      message: "Unknown action",
    }, 400);

  } catch (error) {
    console.error("ESHRA SAT API ERROR:", error);

    return response({
      success: false,
      message: "Internal server error",
    }, 500);
  }
});