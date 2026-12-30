import { Container, getContainer } from "@cloudflare/containers";
import { question, recordedAt } from "./question.ts";

/** Postgres and the Spring Boot API. It sleeps when nobody is looking and needs some seconds to wake up. */
export class Api extends Container<Env> {
  defaultPort = 8080;
  sleepAfter = "10m";
  enableInternet = false;
}

interface Env {
  API: DurableObjectNamespace<Api>;
  ASSETS: Fetcher;
  LIMIT: RateLimit;
  VERSION: WorkerVersionMetadata;
}

const problem = (status: number, detail: string) =>
  new Response(JSON.stringify({ status, detail }), { status, headers: { "content-type": "application/problem+json", "cache-control": "no-store" } });

function answer(body: BodyInit | null, from: string) {
  return new Response(body, { headers: { "content-type": "application/json", "cache-control": "public, max-age=300", "x-answered-by": from } });
}

async function ask(env: Env, q: string): Promise<Response> {
  // One instance for each deployed version. Otherwise the last one would go on answering for a while after a deploy,
  // and its answers would be kept as if they were new.
  const api = getContainer(env.API, env.VERSION.id);
  await api.startAndWaitForPorts({ ports: 8080, cancellationOptions: { portReadyTimeoutMS: 60_000 } });
  return api.fetch(new Request(`http://api${q}`));
}

export default {
  async fetch(request, env, ctx): Promise<Response> {
    const url = new URL(request.url);
    if (request.method !== "GET") return problem(405, "Only GET is supported.");
    const q = question(url);
    if (q === null) return problem(404, "There is nothing here.");

    // What was known on a day never changes, so an answer stays right until the next version is deployed.
    const cache = (caches as unknown as { default: Cache }).default;
    const key = new Request(`https://cache/${env.VERSION.id}${q}`);
    const kept = await cache.match(key);
    if (kept) return answer(kept.body, "cache");

    // The first screens are recorded from the same API when it is deployed. Meanwhile the container can wake up.
    const recorded = await env.ASSETS.fetch(new URL(recordedAt(q), url));
    if (recorded.ok && recorded.headers.get("content-type")?.includes("json")) {
      ctx.waitUntil(ask(env, "/api/cohorts").then((r) => r.body?.cancel()).catch(() => {}));
      return answer(recorded.body, "recording");
    }

    const { success } = await env.LIMIT.limit({ key: request.headers.get("cf-connecting-ip") ?? "" });
    if (!success) return problem(429, "That was a lot of questions. Please wait a minute.");
    try {
      const fresh = await ask(env, q);
      if (!fresh.ok) return new Response(fresh.body, { status: fresh.status, headers: { "content-type": fresh.headers.get("content-type") ?? "application/problem+json", "cache-control": "no-store" } });
      const body = await fresh.arrayBuffer();
      const keep = answer(body, "container");
      keep.headers.set("cache-control", "public, max-age=2592000");
      ctx.waitUntil(cache.put(key, keep));
      return answer(body, "container");
    } catch (e) {
      console.error("the container did not answer", e);
      return problem(503, "The server is still waking up. Please try again in a few seconds.");
    }
  },
} satisfies ExportedHandler<Env>;
