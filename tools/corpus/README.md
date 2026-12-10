# Preset corpus
node tools/corpus/run.js . -v   prints recall and false-positive rate per preset (uses the real injection.js matcher and Presets.kt).
node tools/corpus/gen-kotlin.js <known-limit titles...>   regenerates PresetCorpusLargeTest.kt.
Labels are by topic, written by hand, not derived from keywords. The preset edits were tuned on this same corpus, so recall here is optimistic; add fresh titles before trusting it.
Known limit: no way to say "this title is about X but not Y" beyond " !word" exclusions; software hits a software-engineer lifestyle vlog.
Known limit: keyword matching reads the title node textContent, so a keyword inside nested script/style/hidden-span text within the title node would count (not seen in real YouTube title nodes). Title matching uses textContent; aria-label is only a fallback for an empty node, with the spoken duration stripped (real desktop aria is "<title> <duration>"; vi tiếng/phút/giây verified on a real vi capture).
