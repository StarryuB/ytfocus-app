#!/usr/bin/env python3
"""Records the demo in Chrome on the runner (no emulator): the captured youtube.com shell with
YTFocus's own injection payload, driven through the same gestures, captured by Playwright's video
recorder at 25 fps. One clip per scene so the edit can place the app screens between them."""
import asyncio, os, sys
from playwright.async_api import async_playwright

BASE = "http://127.0.0.1:8080"
OUT = "out"
SHOTS = os.path.join(OUT, "shots")
CLIPS = os.path.join(OUT, "clips")
UA = ("Mozilla/5.0 (Linux; Android 13; Pixel 8 Build/TQ3A.230901.001) AppleWebKit/537.36 "
      "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")

async def shot(page, name):
    os.makedirs(SHOTS, exist_ok=True)
    await page.screenshot(path=os.path.join(SHOTS, name + ".png"))
    print("shot", name, flush=True)

async def new_page(pw):
    browser = await pw.chromium.launch(args=["--hide-scrollbars", "--force-device-scale-factor=1"])
    ctx = await browser.new_context(
        viewport={"width": 720, "height": 1280}, device_scale_factor=1, is_mobile=True,
        has_touch=True, user_agent=UA,
        record_video_dir=CLIPS, record_video_size={"width": 720, "height": 1280})
    page = await ctx.new_page()
    return browser, ctx, page

async def finish(page, ctx, browser, name):
    path = await page.video.path()
    await ctx.close(); await browser.close()
    dst = os.path.join(CLIPS, name + ".webm")
    if os.path.exists(dst):
        os.remove(dst)
    os.replace(path, dst)
    print("clip", dst, os.path.getsize(dst), flush=True)

async def scene_home(pw, mode, tag):
    browser, ctx, page = await new_page(pw)
    await page.goto("%s/%s/home.html" % (BASE, mode))
    await page.wait_for_timeout(3200)
    await shot(page, "m-home-%s-start" % tag)
    for _ in range(4):
        await page.mouse.wheel(0, 620)
        await page.wait_for_timeout(1500)
    await shot(page, "m-home-%s-end" % tag)
    await page.wait_for_timeout(1200)
    await finish(page, ctx, browser, "home_" + tag)

async def next_short(page):
    # the page's own Next button is off-screen for the visibility check: click it the way the
    # injection does (element.click() in the page), and fall back to the next URL if it is absent
    ok = await page.evaluate("""() => {
        const b = document.querySelector('button[aria-label="Next video"]');
        if (!b) return false;
        b.click();
        return true;
    }""")
    if not ok:
        await page.evaluate("""() => {
            const m = location.pathname.match(/shorts\\/([A-D])/);
            const order = ['A','B','C','D'];
            const i = m ? order.indexOf(m[1]) : 0;
            location.href = '/shorts/' + order[Math.min(i+1, 3)];
        }""")
    await page.wait_for_timeout(500)

async def scene_shorts_off(pw):
    browser, ctx, page = await new_page(pw)
    await ctx.clear_cookies()
    await page.goto("%s/off/shorts_A.html" % BASE)
    await page.wait_for_timeout(3200)
    await shot(page, "m-shorts-off-start")
    for _ in range(3):
        await next_short(page)
        await page.wait_for_timeout(2800)
    await shot(page, "m-shorts-off-end")
    await page.wait_for_timeout(1200)
    await finish(page, ctx, browser, "shorts_off")

async def scene_shorts_on(pw):
    browser, ctx, page = await new_page(pw)
    await ctx.clear_cookies()
    await page.goto("%s/on/shorts_A.html" % BASE)
    await page.wait_for_timeout(3600)
    await shot(page, "m-shorts-on-start")
    await next_short(page)
    trail = []
    for _ in range(24):
        await page.wait_for_timeout(500)
        trail.append(page.url.rsplit("/", 1)[-1])
    print("short url trail:", " -> ".join(trail), flush=True)
    await shot(page, "m-shorts-on-end")
    await page.wait_for_timeout(1200)
    await finish(page, ctx, browser, "shorts_on")

async def main():
    os.makedirs(CLIPS, exist_ok=True); os.makedirs(SHOTS, exist_ok=True)
    async with async_playwright() as pw:
        await scene_home(pw, "off", "off")
        await scene_shorts_off(pw)
        await scene_home(pw, "on", "on")
        await scene_shorts_on(pw)
    print("clips:", sorted(os.listdir(CLIPS)), flush=True)

if __name__ == "__main__":
    asyncio.run(main())
