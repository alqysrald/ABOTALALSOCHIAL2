// Supabase Edge Function: livekit-token
// Issues short-lived HS256 LiveKit room tokens using server-side secrets.
// NEVER store LIVEKIT_API_SECRET in the Android APK!
//
// Deploy instructions:
//   supabase secrets set LIVEKIT_URL="wss://abotalal-jiwvr8he.livekit.cloud"
//   supabase secrets set LIVEKIT_API_KEY="YOUR_LIVEKIT_API_KEY"
//   supabase secrets set LIVEKIT_API_SECRET="YOUR_LIVEKIT_API_SECRET"
//   supabase functions deploy livekit-token

import { serve } from "https://deno.land/std@0.224.0/http/server.ts";
import { create, getNumericDate } from "https://deno.land/x/djwt@v3.0.2/mod.ts";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
};

serve(async (req) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }

  try {
    const authHeader = req.headers.get("Authorization");
    if (!authHeader) {
      return new Response(JSON.stringify({ error: "Unauthorized" }), {
        status: 401,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    const { roomName, identity, participantName, isPublisher = true } = await req.json();
    if (!roomName || !identity) {
      return new Response(JSON.stringify({ error: "roomName and identity are required" }), {
        status: 400,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    const apiKey = Deno.env.get("LIVEKIT_API_KEY") ?? "";
    const apiSecret = Deno.env.get("LIVEKIT_API_SECRET") ?? "";
    const livekitUrl = Deno.env.get("LIVEKIT_URL") ?? "";

    if (!apiKey || !apiSecret || !livekitUrl) {
      return new Response(JSON.stringify({ error: "LiveKit server secrets not configured" }), {
        status: 500,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    const key = await crypto.subtle.importKey(
      "raw",
      new TextEncoder().encode(apiSecret),
      { name: "HMAC", hash: "SHA-256" },
      false,
      ["sign"],
    );

    const token = await create(
      { alg: "HS256", typ: "JWT" },
      {
        iss: apiKey,
        sub: String(identity),
        name: String(participantName ?? identity),
        nbf: getNumericDate(-10),
        exp: getNumericDate(60 * 60), // 1 hour
        video: {
          room: String(roomName),
          roomJoin: true,
          canPublish: Boolean(isPublisher),
          canSubscribe: true,
          canPublishData: true,
        },
      },
      key,
    );

    return new Response(JSON.stringify({ token, url: livekitUrl }), {
      status: 200,
      headers: { ...corsHeaders, "Content-Type": "application/json" },
    });
  } catch (err) {
    return new Response(JSON.stringify({ error: String(err) }), {
      status: 500,
      headers: { ...corsHeaders, "Content-Type": "application/json" },
    });
  }
});
