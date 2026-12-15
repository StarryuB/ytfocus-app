# Before/after evidence: hideHome and hideExplore (2026-12-13, ~12:31 +07)

## Measurement environment
- Browser: a real Chromium 154.0.8037.57 on the build machine rig (machine-rig-a), run headed (Xvfb), UA "Mozilla/5.0 (Linux; Android 14; Pixel 8) ... Chrome/131.0.0.0 Mobile Safari/537.36", viewport 412x915.
- Page: HTML served by YTFocus's own proxy (the harness rebuilt from tip 29abd8a4, port 8965, through relay 8970 adding the X-YTF-Auth header). Every image has style#ytf-css = 1.
- How the switch was applied: by adding and removing exactly the class the app uses on <html> (ytf-hide-home, ytf-hide-explore), with the scroll position kept. That is what the app does when the user moves a toggle, not a press inside the app on an Android phone.

## hideHome — https://m.youtube.com/
- While measuring, the page redirected itself to https://m.youtube.com/ (title "YouTube"), signed out.
- Cards in the feed frame: OFF = 0, ON = 0. The 0 is because this signed-out session builds no cards at home (the feed frame is empty), not because the toggle is broken.
- Images: hideHome-off.png (class removed: the empty YouTube feed frame is visible) and hideHome-on.png (class present: the feed frame is hidden, leaving a white page).
- The earlier quantitative numbers (same day, 21 toggles scanned on real pages): hideHome matched 4 elements, 4 visible, 0 after it was turned on.

## hideExplore — https://m.youtube.com/feed/trending
- /feed/trending redirected itself to https://m.youtube.com/ (YouTube redirects when signed out), so the screenshot is the home page, not the Trending page.
- Matched elements: 0 on this page; the Explore entry lives in the guide/pivot bar, so it is not present in this signed-out state.
- Images: hideExplore-off.png and hideExplore-on.png (identical, because the target element is not on the page).
- Earlier quantitative numbers: hideExplore 1 element visible, 0 after it was turned on, measured on /feed/trending while YouTube still served the Trending page (same day).

## Straight conclusion
- The image evidence is only good enough for hideHome (the visible difference: an empty feed frame versus a hidden one).
- hideExplore CANNOT be shown by images in this signed-out session; an image would only mean something if it were taken in a session with a real guide/Explore (signed in) or on desktop with a sidebar.
- Measuring "the toggle pressed inside the app" properly has to be done on an Android phone with the RC37 app; that was not done this time because the soak was running and the six functional tests were being prepared.
