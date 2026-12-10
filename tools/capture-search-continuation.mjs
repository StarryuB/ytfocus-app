#!/usr/bin/env node
/* RIG-SIDE PROPOSAL (not run from this lane): capture /youtubei/v1/search continuation batches on m.youtube.com
 * via CDP (Cromite 153), in the batch-NNN.response.json format ContinuationReplayTest/ContinuationAuditTest read.
 * Usage on the rig: node capture-search-continuation.mjs <search-url> <out-dir> [maxBatches]
 * Flow: attach CDP -> Network.enable -> open the search page -> scroll -> for every /youtubei/v1/search POST whose
 * request body has "continuation", save Network.getResponseBody at loadingFinished in arrival order -> manifest.json.
 * Stop at maxBatches (default 40) or when a response carries no continuation token (natural end). */
import CDP from "chrome-remote-interface";
import { writeFileSync, mkdirSync } from "node:fs";

const [url, outDir, maxBatchesArg] = process.argv.slice(2);
const maxBatches = +(maxBatchesArg || 40);
if (!url || !outDir) { console.error("usage: node capture-search-continuation.mjs <search-url> <out-dir> [maxBatches]"); process.exit(2); }
mkdirSync(outDir, { recursive: true });

const client = await CDP();
const { Network, Page, Runtime } = client;
await Network.enable(); await Page.enable();

const pending = new Map();   // requestId -> true when the POST body carries "continuation"
let saved = 0, sawTokenless = false;

Network.requestWillBeSent((e) => {
  if (e.request.method === "POST" && e.request.url.includes("/youtubei/v1/search") && (e.request.postData || "").includes("\"continuation\""))
    pending.set(e.requestId, true);
});
Network.loadingFinished(async (e) => {
  if (!pending.delete(e.requestId)) return;
  const { body, base64Encoded } = await Network.getResponseBody({ requestId: e.requestId });
  const text = base64Encoded ? Buffer.from(body, "base64").toString("utf8") : body;
  saved++;
  const n = String(saved).padStart(3, "0");
  writeFileSync(`${outDir}/batch-${n}.response.json`, text);
  if (!/continuationItem(Renderer|ViewModel)/.test(text)) sawTokenless = true;
  console.log(`batch-${n}: ${text.length} bytes${sawTokenless ? " (no token - natural end)" : ""}`);
  if (saved >= maxBatches || sawTokenless) { await finish(); }
});

async function finish() {
  writeFileSync(`${outDir}/manifest.json`, JSON.stringify({
    name: outDir.split("/").pop(), page: "search",
    expectTokenAlive: true, expectTokenCutAfterBatch: 0, minSurvivorBatches: 1,
    capturedFrom: url, note: "anonymous session, VPN off, Cromite CDP Network.getResponseBody",
  }, null, 1));
  console.log(`done: ${saved} batches -> ${outDir}`);
  await client.close(); process.exit(0);
}

await Page.navigate({ url }); await Page.loadEventFired();
const timer = setInterval(() => Runtime.evaluate({ expression: "scrollTo(0, document.body.scrollHeight)" }), 1200);
setTimeout(finish, 3 * 60 * 1000).unref();   // hard stop after 3 min per query
