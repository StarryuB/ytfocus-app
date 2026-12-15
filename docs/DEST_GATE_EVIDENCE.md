# Dest gate (Http1.DEST_GATE): rig evidence

Status: the gate is NOT enabled and NOT merged (patches r51a/b/c). The decision is the owner's. This page records the one measurement that exists.

Question: may a page script read the user's keywords by fetching a YouTube HTML page (`fetch("/")`), which the proxy injects like a document? The gate would inject an HTML answer only for Sec-Fetch-Dest document, iframe, frame or no header.

Measurement (z15: redroid14 container, Cromite 153, not a physical phone; anonymous, one session, 7 steps):
- 8 HTML answers: Sec-Fetch-Dest document 4, empty 4.
- All 4 empty ones were `/establish_zw` and answered 204 with an empty body. No HTML page that needs the injection was fetched with dest=empty.
- SPA navigation on m.youtube.com called only JSON (`/youtubei`).

Limits: the step that opens a video hit a bot check, so it was not measured. Only one anonymous session. Signed-in use, desktop layout and other browsers were not measured. This does not show the gate is safe to enable. It shows no counter-example in this run.
